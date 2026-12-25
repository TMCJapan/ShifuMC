# 1.17.1 以前の vanilla のツリーを作る。paperweight 1.2.0 が取った vanilla(filterVanillaJar.jar、
# net/minecraft と com/mojang/math だけ)に codebook で mojang の名前と yarn の引数名、局所変数名を付け、
# Vineflower で戻して <Paper>/vanilla-src/minecraft/java に 1 コミット(paper Imports)で置く。
#
#     powershell -File tools\make\vanilla-tree.ps1 -Paper <Paper の作業ディレクトリ> -Tools <ツールの jar の置き場>
#
# tools/make/setup-spigot.sh と、version.toml に vanilla_tree = "codebook" と書いたバージョンの tools/make/setup-classic.sh が呼ぶ。
# 1.18.2 からの paperweight は jars/minecraft を maven の形(com/mojang/... の下)に置くので、下まで探す。
# ツールの jar(codebook、AutoRenamingTool、Vineflower)は -Tools に無ければ落とす。
#
# 1.18.2 のツリーと同じ名前の付け方になる(局所変数が _boolean、d1、blockPos1 の形)。paperweight の
# decompileJar(ForgeFlower)のツリーは局所変数が var1 の形で、1.18.2 から写した rule のアンカーが当たらない。
#
# * codebook は引数名を parchment の JSON でしか読まず、引数名が無いと局所変数の名前付け(LvtNamer)も飛ばす。
#   parchment の無いバージョンもあるので、paperweight が作った official-mojang+yarn.tiny から
#   tools/make/yarn_to_parchment.py で作る(1.18.2 のツリーも引数名は yarn)
# * codebook-cli 1.0.18 は Java 21 向けにビルドされている(17 では LinkageError)
# * Vineflower の -e= のパスが見つからないと黙って捨てられ、ライブラリ無しの出力(raw 型だらけ)になる。
#   区切りは / に揃える
# * 出力は @Override を 2 行重ねて出すことがあるので 1 つにする
# このファイルは BOM 付き UTF-8 で保存する(PowerShell 5.1 は BOM 無しを ANSI として読む)。
param(
    [Parameter(Mandatory = $true)][string] $Paper,
    [string] $JavaHome = "C:\Program Files\Java\jdk-17",
    [string] $CodebookJava = "C:\Program Files\Java\jdk-22",
    [Parameter(Mandatory = $true)][string] $Tools,
    # codebook: 上に書いた作り方。vineflower: codebook を通さず、paperweight の copyResources.jar を戻す。
    # codebook-joml: codebook と同じだが、Vineflower に org/ の下のライブラリは joml だけを渡す(log4j、commons-lang3、
    # slf4j は渡さない)。1.19.4 の paper の作業ディレクトリのツリーはこの形で、3538 ファイルがすべて一致した。
    # 全部渡すと 95 ファイル、joml も渡さないと CrossbowItem の setAngleAxis の cast が落ちて 1 ファイルが違った
    [string] $Mode = "codebook"
)
$ErrorActionPreference = "Stop"
$tools = $Tools
New-Item -ItemType Directory -Force $tools | Out-Null

$jars = @{
    "codebook-cli-1.0.18-all.jar" = "https://repo.papermc.io/repository/maven-public/io/papermc/codebook/codebook-cli/1.0.18/codebook-cli-1.0.18-all.jar"
    "AutoRenamingTool-2.0.5-all.jar" = "https://maven.neoforged.net/releases/net/neoforged/AutoRenamingTool/2.0.5/AutoRenamingTool-2.0.5-all.jar"
    "vineflower-1.11.1.jar" = "https://repo1.maven.org/maven2/org/vineflower/vineflower/1.11.1/vineflower-1.11.1.jar"
    "vineflower-1.10.1.jar" = "https://repo1.maven.org/maven2/org/vineflower/vineflower/1.10.1/vineflower-1.10.1.jar"
}
foreach ($name in $jars.Keys) {
    $path = Join-Path $tools $name
    if (-not (Test-Path $path)) {
        Invoke-WebRequest -UseBasicParsing $jars[$name] -OutFile $path
    }
}

$cache = Join-Path $Paper ".gradle\caches\paperweight"
$dec = Join-Path $Paper "vanilla-decompiled"
$log = Join-Path $Paper "vanilla-decompiled.log"

if ($Mode -eq "vineflower") {
    # 1.20.4 の paperweight(1.5.15)が decompileJar で Vineflower 1.10.1 に渡したのと同じ引数で、
    # paperweight の copyResources.jar(mojang の名前、AT 済み)を戻す。1.20〜1.20.2 の作業ディレクトリのツリーはこれで作ってあった
    # (paperweight 1.5.5〜1.5.10 の decompileJar は ForgeFlower)。引数は 1.20.4 の decompileJar.log の 1 行目
    $cfg = Join-Path $Paper "build\tmp\vineflower-libraries.txt"
    New-Item -ItemType Directory -Force (Split-Path $cfg) | Out-Null
    $e = [string[]](Get-ChildItem (Join-Path $cache "jars\minecraft") -Recurse -Filter *.jar | ForEach-Object { "-e=" + $_.FullName })
    [IO.File]::WriteAllLines($cfg, $e)
    if (Test-Path $dec) { Remove-Item -Recurse -Force $dec }
    New-Item -ItemType Directory -Force $dec | Out-Null
    & (Join-Path $JavaHome "bin\java.exe") -Xmx4G -classpath (Join-Path $tools "vineflower-1.10.1.jar") `
        org.jetbrains.java.decompiler.main.decompiler.ConsoleDecompiler `
        --synthetic-not-set=true --ternary-constant-simplification=true --include-runtime=current `
        --decompile-complex-constant-dynamic=true "--indent-string=    " --decompile-inner=true --remove-bridge=true `
        --decompile-generics=true --ascii-strings=false --remove-synthetic=true --include-classpath=true `
        --inline-simple-lambdas=true --ignore-invalid-bytecode=false --bytecode-source-mapping=true `
        --dump-code-lines=true --override-annotation=false -cfg $cfg `
        (Join-Path $cache "taskCache\copyResources.jar") $dec *> $log
    "vineflower exit $LASTEXITCODE, libraries: $($e.Count)"
    if ($LASTEXITCODE -ne 0) { throw "Vineflower が失敗した($log)" }
} else {
    $inJar = Join-Path $cache "taskCache\filterVanillaJar.jar"
    $mappings = Join-Path $cache "mappings\server_mappings.txt"
    $libs = (Get-ChildItem (Join-Path $cache "jars\minecraft") -Recurse -Filter *.jar | ForEach-Object { $_.FullName }) -join ":"
    $params = Join-Path $tools ("yarn-params-" + (Split-Path -Leaf $Paper) + ".zip")
    $env:PYTHONIOENCODING = "utf-8"
    & python (Join-Path $PSScriptRoot "yarn_to_parchment.py") (Join-Path $cache "mappings\official-mojang+yarn.tiny") $params
    if ($LASTEXITCODE -ne 0) { throw "yarn_to_parchment.py が失敗した" }

    $out = Join-Path $cache "taskCache\codebook-minecraft.jar"
    $tmp = Join-Path $Paper "build\tmp\codebook"
    New-Item -ItemType Directory -Force $tmp | Out-Null
    $argv = @("-Xmx4G", "-classpath", (Join-Path $tools "codebook-cli-1.0.18-all.jar"), "io.papermc.codebook.cli.Main",
        "--temp-dir=$tmp", "--remapper-file=$(Join-Path $tools 'AutoRenamingTool-2.0.5-all.jar')",
        "--mappings-file=$mappings", "--params-file=$params",
        "--output=$out", "--input=$inJar", "--input-classpath=$libs", "--hypo-parallelism=1")
    # このマシンでは子プロセスが起動の直後に 0xC0000005 で落ちることがある(1.14.4 の codebook で 1 回)
    for ($try = 1; $try -le 3; $try++) {
        if (Test-Path $out) { Remove-Item -Force $out }
        & (Join-Path $CodebookJava "bin\java.exe") @argv *> (Join-Path $Paper "codebook.log")
        "codebook exit $LASTEXITCODE"
        if (Test-Path $out) { break }
    }
    if (-not (Test-Path $out)) { throw "codebook の出力が無い(codebook.log)" }

    $vf = Join-Path $tools "vineflower-1.11.1.jar"
    $vlibs = Get-ChildItem (Join-Path $cache "jars\minecraft") -Recurse -Filter *.jar |
        Where-Object { $Mode -ne "codebook-joml" -or -not $_.FullName.Contains("\org\") -or $_.FullName.Contains("\org\joml\") } |
        ForEach-Object { "-e=" + $_.FullName.Replace("\", "/") }
    if (Test-Path $dec) { Remove-Item -Recurse -Force $dec }
    New-Item -ItemType Directory -Force $dec | Out-Null
    & (Join-Path $JavaHome "bin\java.exe") -Xmx6G -jar $vf -dgs=1 -hdc=0 -asc=1 -udv=1 -rsy=1 -aoa=1 -jvn=0 -bsm=1 -iec=1 -iib=1 -jpr=1 "-ind=    " @vlibs $out.Replace("\", "/") $dec.Replace("\", "/") *> $log
    "vineflower exit $LASTEXITCODE, missing libraries: " + @(Select-String -Path $log -Pattern "missing '").Count

    $utf8 = New-Object System.Text.UTF8Encoding($false)
    $n = 0
    foreach ($f in Get-ChildItem $dec -Recurse -Filter *.java) {
        $t = [IO.File]::ReadAllText($f.FullName)
        $u = [regex]::Replace($t, "(?m)^(\s*)@Override\r?\n(?=\s*@Override\r?\n)", "")
        if ($u -ne $t) { [IO.File]::WriteAllText($f.FullName, $u, $utf8); $n++ }
    }
    "folded @Override: $n files"
}

$tree = Join-Path $Paper "vanilla-src\minecraft\java"
if (Test-Path $tree) { Remove-Item -Recurse -Force $tree }
New-Item -ItemType Directory -Force $tree | Out-Null
foreach ($top in "com", "net") { if (Test-Path (Join-Path $dec $top)) { Copy-Item -Recurse (Join-Path $dec $top) $tree } }
$env:GIT_CONFIG_COUNT = "2"
$env:GIT_CONFIG_KEY_0 = "core.autocrlf"; $env:GIT_CONFIG_VALUE_0 = "false"
$env:GIT_CONFIG_KEY_1 = "core.eol"; $env:GIT_CONFIG_VALUE_1 = "lf"
git -C $tree init -q
git -C $tree config core.autocrlf false
git -C $tree add -A
git -C $tree -c user.name=shifu -c user.email=shifu@local commit -qm "paper Imports"
"tree: $(git -C $tree log --oneline -1) files=$(@(git -C $tree ls-files).Count)"
