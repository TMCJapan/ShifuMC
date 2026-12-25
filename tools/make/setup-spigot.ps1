# 1.16.5 以前の Paper から、Shifu が使う mojang 名の Paper-API / Paper-Server を作る。
#
#     powershell -File tools\make\setup-spigot.ps1 -Paper <Paper の作業ディレクトリ> -Jdk8 "<JDK 8 のフォルダ>" -Template <雛形>
#
# tools/make/setup-spigot.sh が呼ぶ。雛形は tools/make/paperweight-spigot の dependencies を versions/<バージョン>/version.toml で埋めたもの。
#
# 前提: -Paper にそのバージョンの最後の Paper のクローンがあり、work/BuildData と work/Bukkit などの submodule が取れていること。
#
# 1. tools/make/setup_spigot.py が Paper のスクリプトと同じ順で spigot 名のツリー(spigot/Paper-API、spigot/Paper-Server)を作り、
#    雛形の gradle を置いて、paperweight 1.2.0 が読む並べ方にする
# 2. paperweight 1.2.0 の applyApiPatches / applyServerPatches で mojang の名前に写す。Spigot の段は
#    setup_spigot.py が作ったものを使うので飛ばす。対応表のフィールドは tools/make/fix_spigot_fields.py で直してから写す
#
# vanilla のツリーはこのあと tools\make\vanilla-tree.ps1 で作る。rule を書くときの材料(sources)は、vanilla のツリーができてから
# tools/make/make_classic_sources.py で作る(tools/make/setup-classic.sh の 4. と同じ)。
# このファイルは BOM 付き UTF-8 で保存する(PowerShell 5.1 は BOM 無しを ANSI として読む)。
param(
    [Parameter(Mandatory = $true)][string] $Paper,
    [Parameter(Mandatory = $true)][string] $Jdk8,
    [string] $JavaHome = "C:\Program Files\Java\jdk-17",
    [string] $Template = (Join-Path $PSScriptRoot "paperweight-spigot"),
    [int] $Tries = 6
)
$env:PYTHONIOENCODING = "utf-8"
$env:JAVA_HOME = $JavaHome
$env:SPIGOT_JAVA_HOME = $Jdk8
# パッチは LF。作業ツリーが CRLF になると 1 件目から当たらない
$env:GIT_CONFIG_COUNT = "2"
$env:GIT_CONFIG_KEY_0 = "core.autocrlf"; $env:GIT_CONFIG_VALUE_0 = "false"
$env:GIT_CONFIG_KEY_1 = "core.eol"; $env:GIT_CONFIG_VALUE_1 = "lf"
$template = $Template
$skip = @("-x", "patchSpigotApiPatches", "-x", "patchSpigotApi", "-x", "patchCraftBukkitPatches", "-x", "patchCraftBukkit",
    "-x", "patchSpigotServerPatches", "-x", "patchSpigotServer", "-x", "spigotDecompileJar")
$logs = Join-Path $Paper "build\shifu-setup"
New-Item -ItemType Directory -Force $logs | Out-Null

# このマシンでは gradle の中の git が起動の途中で落ちることがあり、1 回で通らない。
# 落ちたところから掛け直す(paperweight はできた段を飛ばす)
function Gradle([string] $name, [string] $done, [string[]] $tasks) {
    Push-Location $Paper
    # 作り直すときは前の回の出力が残っている。この段を始めたあとに書かれたものだけを、できた印にする
    # (1.15.2 の作り直しで applyServerPatches が「You must have git installed」で落ちたのに、前の回の
    # MinecraftServer.java を見て通ったことにし、古い対応表で写した Paper-Server のまま先へ進んだ)
    # 印が新しくても、段の中の git で落ちると作業ツリーが途中のまま残る(1.15 の applyServerPatches は最後の tag base で、
    # 1.14.1 の applyApiPatches / applyServerPatches は checkoutRepoFromUpstream で落ちた)。ログに BUILD SUCCESSFUL が
    # あるときだけ印を認める
    $start = Get-Date
    try {
        for ($i = 1; $i -le $Tries; $i++) {
            $log = Join-Path $logs "$name.$i.log"
            & .\gradlew.bat --no-daemon @tasks @skip -x initSubmodules "-Dorg.gradle.jvmargs=-Xmx6G" *> $log
            "${name}: try $i exit $LASTEXITCODE"
            if ($LASTEXITCODE -eq 0 -or ((Test-Path $done) -and (Get-Item $done).LastWriteTime -gt $start `
                    -and (Select-String -Path $log -Pattern "BUILD SUCCESSFUL" -Quiet))) { return }
        }
        throw "$name が $Tries 回とも通らない。$logs を見る"
    } finally {
        Pop-Location
    }
}

python -u (Join-Path $PSScriptRoot "setup_spigot.py") $Paper $template
if ($LASTEXITCODE -ne 0) { throw "setup_spigot.py exit $LASTEXITCODE" }

if (-not (Test-Path (Join-Path $Paper "Paper-API\.git"))) {
    Gradle "api" (Join-Path $Paper "Paper-API\src") @("applyApiPatches", "--stacktrace")
    # Paper-MojangAPI を Spigot-API の作業ツリーに重ねるのは、Paper-API ができてから
    python -u (Join-Path $PSScriptRoot "setup_spigot.py") $Paper $template
    if ($LASTEXITCODE -ne 0) { throw "setup_spigot.py exit $LASTEXITCODE" }
}

# paperweight 1.2.0 はフィールドの spigot の名前に mojang の名前を入れる(1.17 の Spigot の形)。1.16.5 以前の
# spigot の名前に書き直してから、generateSpigotMappings を飛ばして名前を付け直す(理由は fix_spigot_fields.py)
Gradle "mappings" (Join-Path $Paper ".gradle\caches\paperweight\mappings\spigot-mojang+yarn.tiny") @("generateSpigotMappings", "--stacktrace")
python -u (Join-Path $PSScriptRoot "fix_spigot_fields.py") $Paper
if ($LASTEXITCODE -ne 0) { throw "fix_spigot_fields.py exit $LASTEXITCODE" }
Gradle "server" (Join-Path $Paper "Paper-Server\src\main\java\net\minecraft\server\MinecraftServer.java") `
    @("applyServerPatches", "--stacktrace", "-x", "applyApiPatches", "-x", "generateSpigotMappings")

# OBFHELPER(難読化名に読める名前を付けた別名)は、mojang の名前に写すと元の宣言と重なる
# (理由は drop_colliding_obfhelpers.py)。外して Paper-Server に 1 コミット足す
$server = Join-Path $Paper "Paper-Server"
python -u (Join-Path $PSScriptRoot "drop_colliding_obfhelpers.py") (Join-Path $server "src\main\java") --write
if ($LASTEXITCODE -ne 0) { throw "drop_colliding_obfhelpers.py exit $LASTEXITCODE" }
git -C $server add -- src/main/java
git -C $server -c user.name=shifu -c user.email=shifu@local commit -q -m "Shifu: 写したあとに元の宣言と重なった OBFHELPER を外す"
# CraftBukkit が足した名前のうち、mojang の名前に写すと vanilla の名前と重なるもの(Level.getServer() など)を
# Paper 1.17 の名前にする(理由は rename_remap_collisions.py)
python -u (Join-Path $PSScriptRoot "rename_remap_collisions.py") (Join-Path $server "src\main\java") --write
if ($LASTEXITCODE -ne 0) { throw "rename_remap_collisions.py exit $LASTEXITCODE" }
git -C $server add -- src/main/java
git -C $server -c user.name=shifu -c user.email=shifu@local commit -q -m "Shifu: 写したあとに CraftBukkit の名前と vanilla の名前が重なったところを Paper 1.17 の名前にする"
"Paper-Server のファイル: $((Get-ChildItem (Join-Path $server "src\main\java") -Recurse -File | Measure-Object).Count)"
# 最後まで通った印。setup-spigot.sh はこれを見て飛ばす。Paper-Server\.git は途中で落ちても残るので印にならない
Set-Content -Path (Join-Path $logs "done") -Value (Get-Date -Format o)