# tools/make/*.sh が最初に読む。バージョン、パス、JDK をここで決める。
#
#     SHIFU_VERSION=<バージョン> . "$(dirname "$0")/env.sh"
#
# バージョンで違うところは versions/<バージョン>/version.toml の
# 値(python tools/shifu.py env が sh の代入にして渡す)で分ける。
# 変えたいときは環境変数か tools/env.local.sh(git 管理外)で上書きする。
#
#   SHIFU_VERSION  ビルドするバージョン(versions/ の下の名前)。必須
#   SHIFU_PAPER    Paper の作業ディレクトリ        既定: リポジトリの親の shifu-pw/<バージョン>
#   SHIFU_JDK17 / SHIFU_JDK21 / SHIFU_JDK25
#                  そのバージョンの JDK。無ければ JAVA_HOME
#   SHIFU_JDK8 / SHIFU_JDK22
#                  1.16.5 以前の作業ディレクトリを作るときだけ使う(setup-spigot.sh)
#   SHIFU_PAPER_ORIGIN
#                  Paper の clone 元        既定: GitHub の PaperMC/Paper
#   SHIFU_SUBMODULES_FROM
#                  classic の work/ の submodule の取り元(既存の作業ディレクトリ)。既定: .gitmodules の URL
#   SHIFU_BASE     vanilla の基点コミット  既定: 作業ディレクトリの履歴の「paper Imports」
#
# 読める変数: SHIFU PW BUILD TREE SOURCES ADAPTER RESOURCES LAYOUT JAVA GRADLEW MC_VERSION
#             PAPER_COMMIT MOONRISE SETUP JDK_MIN JDK_MAX PLUGIN_MAPPINGS TOUCHED_ONLY BUNDLER_JAR SERVER_JAR
#             GRADLE_SKIP

# 呼び出し元の位置からリポジトリのルートを探す。tools/make/ の直下でも
# tools/make/<ツール>/ の下でも同じように効くように、目印が見つかるまで上へ辿る。
SHIFU=$(cd "$(dirname "$0")" && pwd)

while [ "$SHIFU" != "/" ] && { [ ! -f "$SHIFU/settings.gradle.kts" ] || [ ! -d "$SHIFU/patches" ]; }; do
    SHIFU=$(dirname "$SHIFU")
done

# $0 は呼び出し側のスクリプトなので、tools/make/*.sh 以外から読むと別の場所を指す。
# 黙って進むと Paper の作業ディレクトリを別の場所に作りにいくので、ここで止める。
if [ ! -f "$SHIFU/settings.gradle.kts" ] || [ ! -d "$SHIFU/patches" ]; then
    echo "リポジトリのルートを決められなかった: $(dirname "$0")" >&2
    echo "  tools/make の中のスクリプトとして呼ぶ(sh tools/make/<名前>.sh)。" >&2
    exit 1
fi

if [ -z "${SHIFU_VERSION:-}" ] || [ ! -f "$SHIFU/versions/$SHIFU_VERSION/version.toml" ]; then
    echo "SHIFU_VERSION が versions/ の下のバージョンを指していない: '${SHIFU_VERSION:-}'" >&2
    exit 1
fi

export PYTHONIOENCODING=utf-8
eval "$(python "$SHIFU/tools/shifu.py" env "$SHIFU_VERSION")"
export SHIFU_VERSION MC_VERSION LAYOUT MOONRISE

# 中間物の置き場(git 管理外)。required-members.txt、vanilla-gap.txt、後処理の一覧、配布物
BUILD=$SHIFU/build/$SHIFU_VERSION
SHIFU_BUILD=$BUILD
mkdir -p "$BUILD"
export SHIFU_BUILD
export SHIFU_EXTRA_LOCALS="$SHIFU/versions/$SHIFU_VERSION/extra-locals-allowed.txt"

# 個人の設定。JDK の置き場や作業ディレクトリの場所を書く。
if [ -f "$SHIFU/tools/env.local.sh" ]; then
    . "$SHIFU/tools/env.local.sh"
fi

PW=${SHIFU_PAPER:-$(cd "$SHIFU/.." && pwd)/shifu-pw/$SHIFU_VERSION}

# tools/make/paths.py が同じ値を使えるように渡す。
SHIFU_PAPER=$PW
export SHIFU_PAPER

# Paper のクローンの Minecraft のバージョン。1.17.1 の gradle.properties は `mcVersion = 1.17.1` と
# 等号の前後に空白を置き、worktree では行末が CRLF になる。
shifu_mc_version() {
    # 無いファイルを sed に渡すと、pipefail で呼び出し側の set -e が止める
    [ -f "$PW/gradle.properties" ] || return 0
    sed -n 's/^mcVersion *= *//p' "$PW/gradle.properties" 2>/dev/null | tr -d '\r' | head -1
}

# 作業ディレクトリとビルドするバージョンが合っているか。別のバージョンの作業ディレクトリに rule を当てないように止める。
# 作業ディレクトリを作る前(setup を回す前)は gradle.properties がまだ無い。そのときは見ない。
# 1.16.5 以前の Paper の gradle.properties には mcVersion が無い。
_have=$(shifu_mc_version)

if [ -n "$_have" ] && [ "$_have" != "$MC_VERSION" ]; then
    echo "$PW は Minecraft $_have の作業ディレクトリだが、$SHIFU_VERSION は $MC_VERSION でビルドする。" >&2
    exit 1
fi

unset _have

# 要る JDK(shifu.py env の JDK_MIN / JDK_MAX)。mache は逆コンパイルしたソースが class file 69 になるので 25。
# classic の gradle ラッパーは 8.7 で、動くのは Java 21 まで。1.20.5 より前の Paper は Java 17 でビルドする。
eval "_jdk=\${SHIFU_JDK$JDK_MIN:-}"

if [ -n "$_jdk" ]; then
    JAVA_HOME=$_jdk
fi

unset _jdk

if [ -z "${JAVA_HOME:-}" ]; then
    echo "JAVA_HOME が設定されていない。JDK $JDK_MIN を SHIFU_JDK$JDK_MIN か JAVA_HOME で渡す。" >&2
    exit 1
fi

# JDK の release ファイルからバージョンを見る(java を起動しない)。
if [ -f "$JAVA_HOME/release" ]; then
    _jver=$(sed -n 's/^JAVA_VERSION="\([0-9]*\).*/\1/p' "$JAVA_HOME/release")

    if [ -n "$_jver" ] && { [ "$_jver" -lt "$JDK_MIN" ] || [ "$_jver" -gt "$JDK_MAX" ]; }; then
        echo "JAVA_HOME が JDK $_jver を指している。$JDK_MIN 以上 $JDK_MAX 以下が要る: $JAVA_HOME" >&2
        exit 1
    fi

    unset _jver
fi

JAVA="$JAVA_HOME/bin/java"
export JAVA_HOME

# JDK 21 以上の置き場を返す。:shifu-bootstrap は options.release = 21 なので、
# JDK 17 を使うバージョンでは「release version 21 not supported」でビルドできない。
# $JAVA_HOME(そのバージョンの JDK。26.x のサーバーは 25 でないと起動しない)、SHIFU_JDK21、その隣に入っている JDK の順に探す。
shifu_jdk21() {
    for _home in "$JAVA_HOME" "${SHIFU_JDK21:-}" "$(dirname "$JAVA_HOME")"/*; do
        [ -f "$_home/release" ] || continue
        _v=$(sed -n 's/^JAVA_VERSION="\([0-9]*\).*/\1/p' "$_home/release")

        if [ -n "$_v" ] && [ "$_v" -ge 21 ]; then
            printf '%s' "$_home"
            unset _home _v

            return 0
        fi
    done

    unset _home _v

    return 1
}

# Gradle ラッパー。cd した先からの相対で呼ぶ。
case "$(uname -s)" in
    MINGW*|MSYS*|CYGWIN*) GRADLEW=./gradlew.bat ;;
    *)                    GRADLEW=./gradlew ;;
esac

# tools/make/setup-spigot.ps1 で作った 1.16.5 以前の作業ディレクトリ(spigot/Paper-Server がある)は、Spigot の段と
# 写しの段がもう済んでいる。gradle はそれを自分の出力ではないので古いとみなし、compileJava の依存を
# たどって回し直そうとする(submodule の initSubmodules が exit 127 で落ちた。1.16.5)ので、まとめて飛ばす。
# tools/make/fix_spigot_fields.py が書き直した対応表を、generateSpigotMappings が作り直さないようにもする。
# 引用符で囲まずに渡す。
GRADLE_SKIP=
if [ -d "$PW/spigot/Paper-Server/.git" ]; then
    GRADLE_SKIP="-x initSubmodules -x patchCraftBukkitPatches -x patchCraftBukkit -x patchSpigotServerPatches"
    GRADLE_SKIP="$GRADLE_SKIP -x patchSpigotServer -x patchSpigotApiPatches -x patchSpigotApi -x spigotDecompileJar"
    GRADLE_SKIP="$GRADLE_SKIP -x remapSpigotSources -x generateSpigotMappings"
fi

if [ "$LAYOUT" = classic ]; then
    # classic は vanilla のソースを配らない。setup-classic.sh / vanilla-tree.ps1 が作って置く。
    TREE=$PW/vanilla-src/minecraft/java
    # ファイルごとの差分は tools/make/make_classic_sources.py で作る。
    SOURCES=$PW/sources
    # アダプタ層。classic は NMS と同じソースセットに入っている。
    ADAPTER=$PW/Paper-Server/src/main/java
    RESOURCES=
else
    TREE=$PW/paper-server/src/minecraft/java
    SOURCES=$PW/paper-server/patches/sources
    ADAPTER=$PW/paper-server/src/main/java
    RESOURCES=$PW/paper-server/src/minecraft/resources
fi

export SHIFU_TREE=$TREE
export SHIFU_SOURCES=$SOURCES

# vanilla の基点。作業ディレクトリの履歴から拾う。
if [ -z "${SHIFU_BASE:-}" ] && [ -d "$TREE" ]; then
    SHIFU_BASE=$(git -C "$TREE" log --format='%H %s' 2>/dev/null | awk '$0 ~ /paper Imports$/ { print $1; exit }' || true)
fi

export SHIFU_BASE

# resources 側の基点。java と同じくパッチが当たる前。
if [ -z "${SHIFU_BASE_RESOURCES:-}" ] && [ -n "$RESOURCES" ] && [ -d "$RESOURCES" ]; then
    SHIFU_BASE_RESOURCES=$(git -C "$RESOURCES" log --format='%H %s' 2>/dev/null | awk '$0 ~ /Vanilla$/ { print $1; exit }' || true)
fi

export SHIFU_BASE_RESOURCES

# classic の Paper-Server の基点。CraftBukkit と Spigot までが当たった状態。
if [ "$LAYOUT" = classic ] && [ -z "${SHIFU_BASE_PAPER:-}" ] && [ -d "$PW/Paper-Server" ]; then
    SHIFU_BASE_PAPER=$(git -C "$PW/Paper-Server" log --format='%H %s' 2>/dev/null | awk '$0 ~ / Initial$/ { print $1; exit }' || true)
fi

export SHIFU_BASE_PAPER

# Paper 側を素の状態に戻す。前の回の書き換えが残っていると当て直せない。
shifu_reset_paper() {
    if [ "$LAYOUT" = classic ]; then
        # 前の回に shifu_stage_tree が写した vanilla が残る。Paper が持たない
        # 2974 件は checkout では戻らないので、消してから戻す。
        # 残すと make_classic_shim が Shifu 自身の出力を「Paper の宣言」と読む。
        git -C "$PW/Paper-Server" clean -qfd -- src/main/java
        git -C "$PW/Paper-Server" checkout -q -- src/main/java
        # Paper は岩盤生成を paper:optionally_flat_bedrock_condition_source に差し替える。
        # vanilla の挙動が変わるので、当たる前の中身に戻す。
        # 1.19.4 にはこの差し替えが無い(resources に data/ が無い)ので、あるときだけ。
        if git -C "$PW/Paper-Server" ls-tree -d "$SHIFU_BASE_PAPER" -- \
                src/main/resources/data/minecraft/worldgen 2>/dev/null | grep -q .; then
            git -C "$PW/Paper-Server" checkout -q "$SHIFU_BASE_PAPER" -- \
                src/main/resources/data/minecraft/worldgen
        fi
        # Paper が同梱している Alternate Current(別のレッドストーン実装)を外す。
        # vanilla の挙動を変えるものなので Shifu は使わず、NMS からの参照も無い。
        # 残すと、同じパッケージ名の Fabric MOD(alternate-current)がサーバー側の
        # クラスに隠され、WireHandler のコンストラクタが見つからずに世界の読み込みで落ちる。
        rm -rf "$PW/Paper-Server/src/main/java/alternate"
        # Paper が完全一致の材料(ExactChoice)を数えるための部品。Paper は vanilla の
        # StackedItemContents の中でこれを使い、Shifu は vanilla のままコンパイルするので誰も使わない。
        # 1.21.3 の vanilla の StackedContents には Paper が足した IngredientInfo.isExact が無く、コンパイルできない
        rm -f "$PW/Paper-Server/src/main/java/io/papermc/paper/inventory/recipe/StackedContentsExtrasMap.java"
        # moonrise(Paper のチャンクの仕組み。version.toml の moonrise)。1.21.4 の Paper は NMS に interface を
        # 足す部分を機能パッチに分けていて、Shifu はそれを当てずにコンパイルする(機能パッチ前の PaperHooks と
        # FeatureHooks が vanilla のチャンクの仕組みに繋ぐ)。classic の 1.21.x は全部が本体に
        # あるので消し、1.21.4 の機能パッチ前のもの(src/paper/java)を置く。チャンクの仕組みに
        # だけ使うファイル(PoiAccess と、/paper chunkinfo・fixlight の命令)も消す。
        if [ -n "$MOONRISE" ]; then
            rm -rf "$PW/Paper-Server/src/main/java/ca/spottedleaf/moonrise"
            rm -f "$PW/Paper-Server/src/main/java/io/papermc/paper/util/PoiAccess.java" \
                "$PW/Paper-Server/src/main/java/io/papermc/paper/command/subcommands/ChunkDebugCommand.java" \
                "$PW/Paper-Server/src/main/java/io/papermc/paper/command/subcommands/FixLightCommand.java"
            cp -r "$BUILD/src/src/paper/java/." "$PW/Paper-Server/src/main/java/"
        fi
    else
        git -C "$PW" checkout -- paper-server/src/main/java
        # 岩盤生成に加えて、戦利品表から set_damage を 1 件落としている。
        git -C "$RESOURCES" reset --hard "$SHIFU_BASE_RESOURCES" -q
    fi
}

# 当て終わった vanilla のツリーを、コンパイルするソースセットに置く。
# mache は src/minecraft/java が別のソースセットなのでそのままでよい。
# classic はソースセットが 1 つしかないので、写さないと Paper の NMS が使われる。
shifu_stage_tree() {
    [ "$LAYOUT" = classic ] || return 0

    # 写すのは 2 つ。**4029 件を全部ではない。**
    #
    #   1. Paper が持っている NMS のファイル。Paper のパッチが当たった中身なので、
    #      vanilla に戻さないと挙動が変わる
    #   2. Shifu が手を入れたファイル
    #
    # 残りは vanilla の jar から取る(Paper 自身がそうしている)。全部組み直すと
    # 逆コンパイラの出力がそのままでは通らないファイルで止まる(1.20.6 で 173 件)。
    #
    # 写すのは python 1 回で行う。ファイルごとに mkdir と cp を起こすと 1 周に 3000 回ほど fork し、
    # このマシンでは子が 0xC0000005 で落ちて「cp: Permission denied」で止まる(1.21 で 2 回続けて止まった)。
    #
    # 1.19.4 までは Shifu が触ったファイルだけを写す(tools/shifu.py env の TOUCHED_ONLY)。
    # Paper が持つだけのファイルは Paper のファイルのままコンパイルする。逆コンパイルしたツリーは
    # そのままでは通らないファイルが多い(1.16.5 の MenuType.MenuSupplier は中身の無い interface)。
    # 触っていないクラスは postcompile で公式のバイトコードに戻る。versions/<バージョン>/vanilla-files.txt に
    # 書いたものは、触っていなくても vanilla のツリーから写す。
    (
        if [ -z "$TOUCHED_ONLY" ]; then
            git -C "$PW/Paper-Server" ls-files -- src/main/java/net src/main/java/com \
                src/main/java/ca | sed 's|^src/main/java/||'
        elif [ -f "$SHIFU/versions/$SHIFU_VERSION/vanilla-files.txt" ]; then
            grep -v '^#' "$SHIFU/versions/$SHIFU_VERSION/vanilla-files.txt"
        fi
        git -C "$TREE" status --porcelain | sed 's/^...//'
    ) | python -c '
import os, shutil, sys
tree, adapter = sys.argv[1], sys.argv[2]
for rel in sorted({line.strip() for line in sys.stdin if line.strip()}):
    src = os.path.join(tree, rel)
    if not os.path.isfile(src):
        continue
    dst = os.path.join(adapter, rel)
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    shutil.copyfile(src, dst)
' "$TREE" "$ADAPTER"
}

# Paper を $PW に clone して、version.toml の paper_commit を checkout する。setup.sh、setup-classic.sh、
# setup-spigot.sh が最初に呼ぶ。clone 元は SHIFU_PAPER_ORIGIN(既定は GitHub の PaperMC/Paper)。
# classic の work/ の submodule(BuildData、Bukkit、CraftBukkit、Spigot など)も、記録された commit で取る。
# 取り元は SHIFU_SUBMODULES_FROM/<パス>(既存の作業ディレクトリなど。無ければ .gitmodules の url)。
# shallow で取ると paperweight の fetch が「shallow roots are not allowed to be updated」で upstream を作れず、
# patchSpigotApi が reset --hard upstream/upstream で落ちる(1.17.1)ので、履歴ごと取る。
shifu_clone_paper() {
    _origin=${SHIFU_PAPER_ORIGIN:-https://github.com/PaperMC/Paper.git}

    if [ ! -e "$PW/.git" ]; then
        echo "Paper を clone する: $_origin -> $PW"
        mkdir -p "$(dirname "$PW")"
        git clone --no-checkout --no-hardlinks "$_origin" "$PW"
        git -C "$PW" remote set-url origin https://github.com/PaperMC/Paper.git
        _fresh=1
    fi

    shifu_fetch_commit "$PW" "$_origin" "$PAPER_COMMIT"

    # --no-checkout で clone した直後は、元の HEAD が PAPER_COMMIT と同じでもファイルが無い
    # (1.21.4、作業ディレクトリの HEAD から clone した)ので、checkout では戻らない。reset で置く。
    if [ -n "${_fresh:-}" ]; then
        git -C "$PW" reset -q --hard "$PAPER_COMMIT"
    elif [ "$(git -C "$PW" rev-parse HEAD 2>/dev/null)" != "$PAPER_COMMIT" ]; then
        git -C "$PW" checkout -q "$PAPER_COMMIT"
    fi

    git -C "$PW" ls-tree HEAD work/ | while read -r _mode _type _sha _path; do
        [ "$_type" = commit ] || continue
        [ -e "$PW/$_path/.git" ] && continue
        _url=$(git -C "$PW" config -f .gitmodules --get "submodule.$_path.url")
        _from=$_url

        if [ -n "${SHIFU_SUBMODULES_FROM:-}" ] && [ -e "$SHIFU_SUBMODULES_FROM/$_path/.git" ]; then
            _from=$SHIFU_SUBMODULES_FROM/$_path
        fi

        echo "submodule: $_path ($_sha) <- $_from"
        rm -rf "${PW:?}/$_path"
        git clone -q --no-checkout --no-hardlinks "$_from" "$PW/$_path"
        git -C "$PW/$_path" remote set-url origin "$_url"
        shifu_fetch_commit "$PW/$_path" "$_from" "$_sha"
        git -C "$PW/$_path" checkout -q "$_sha"
    done

    unset _origin _fresh _mode _type _sha _path _url _from
}

# 手元の作業ディレクトリは commit を detached HEAD で持っていて、ref が無いと clone に入らない。
# sha を名指しして取る(取り元の設定は変えず、upload-pack の側にだけ許可を渡す)。
shifu_fetch_commit() {
    if ! git -C "$1" cat-file -e "$3^{commit}" 2>/dev/null; then
        git -C "$1" fetch -q --upload-pack="git -c uploadpack.allowAnySHA1InWant=true upload-pack" "$2" "$3"
    fi

    # 取り元の作業ディレクトリは shallow で、commit の親が無いことがある(1.21.1)。親が無ければ shallow の印を付ける
    # (無いと git log が「Failed to traverse parents」で落ちる)。
    if ! git -C "$1" log -1 --format=%H "$3" >/dev/null 2>&1; then
        echo "$3" >> "$(git -C "$1" rev-parse --absolute-git-dir)/shallow"
    fi
}

# Fabric Loader のバージョン。MOD が要求する下限がバージョンで違う
# (1.20.6 の fabric-language-kotlin 1.14.1 は 0.19.5 以上)。
FABRIC_LOADER=${SHIFU_FABRIC_LOADER:-0.19.5}
export FABRIC_LOADER

# ビルドした bundler の jar。名前にバージョンが入り、1.21.x は mojmap と reobf に分かれる。
# classic はタスクが根のプロジェクトにあるので出力先も根の build/libs。
# まだコンパイルしていなければ空。set -e で止まらないように受ける。
if [ "$LAYOUT" = classic ]; then
    BUNDLER_JAR=$(ls "$PW"/build/libs/*bundler*.jar 2>/dev/null | grep -v reobf | head -1 || true)
else
    BUNDLER_JAR=$(ls "$PW"/paper-server/build/libs/*bundler*.jar 2>/dev/null | grep -v reobf | head -1 || true)
fi

# bundler が起動時に展開するサーバー本体。プラグインをビルドするときのクラスパス。
SERVER_JAR=$BUILD/run/versions/$MC_VERSION/paper-$MC_VERSION.jar
export MC_VERSION SERVER_JAR BUNDLER_JAR
