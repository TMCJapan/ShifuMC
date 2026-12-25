#!/bin/sh
# 1.16.5 以前(./paper の bash と maven でビルドする Paper)の作業ディレクトリを 1 から用意する。
#
#     SHIFU_VERSION=<バージョン> sh tools/make/setup-spigot.sh
#
# 次の 3 つを続けて回す。できているところは飛ばす。
#   1. Paper を clone して paper_commit と work/ の submodule を取る(env.sh の shifu_clone_paper)
#   2. tools/make/setup-spigot.ps1: mojang の名前の Paper-API / Paper-Server。雛形は tools/make/paperweight-spigot を
#      build/<バージョン>/paperweight-spigot に写し、Paper-API と Paper-Server の build.gradle.kts の dependencies を
#      versions/<バージョン>/version.toml の spigot_api_dependencies と spigot_server_dependencies で埋めたもの
#   3. tools/make/vanilla-tree.ps1: vanilla のツリー(vanilla-src/minecraft/java、paper Imports)。ツールの jar は
#      build/<バージョン>/vanilla-tree に置く
#   4. tools/make/make_classic_sources.py: Paper が丸ごと足すファイル(sources)
#
# 要るもの: JDK 17(SHIFU_JDK17)、JDK 8(SHIFU_JDK8)、codebook を走らせる JDK 21 以上(SHIFU_JDK22 か SHIFU_JDK21)。
set -e

. "$(dirname "$0")/env.sh"

# パッチは LF。作業ツリーが CRLF になると 1 件目から当たらない(setup-spigot.ps1 と同じ)。
export GIT_CONFIG_COUNT=2 GIT_CONFIG_KEY_0=core.autocrlf GIT_CONFIG_VALUE_0=false \
    GIT_CONFIG_KEY_1=core.eol GIT_CONFIG_VALUE_1=lf

shifu_clone_paper
echo "Paper: $(git -C "$PW" log --oneline -1)"

# setup-spigot.ps1 は最後まで通ると $PW/build/shifu-setup/done を書く。Paper-Server/.git は途中で落ちても残るので、
# それを見て飛ばすと落ちた作業ディレクトリを作り直せない
SETUP_DONE=$PW/build/shifu-setup/done

if [ ! -f "$SETUP_DONE" ]; then
    TEMPLATE=$BUILD/paperweight-spigot
    rm -rf "$TEMPLATE"
    cp -r "$SHIFU/tools/make/paperweight-spigot" "$TEMPLATE"
    python "$SHIFU/tools/make/fill_spigot_template.py" "$SHIFU/versions/$SHIFU_VERSION/version.toml" "$TEMPLATE"
    # 雛形の gradle-wrapper.jar は git に入っていない(*.jar を無視している)。リポジトリの直下のものを使う。
    # 落とす gradle のバージョンは雛形の gradle-wrapper.properties(7.3)で決まる
    cp "$SHIFU/gradle/wrapper/gradle-wrapper.jar" "$TEMPLATE/gradle/wrapper/"
    powershell -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "$SHIFU/tools/make/setup-spigot.ps1")" \
        -Paper "$(cygpath -w "$PW")" -Jdk8 "$(cygpath -w "${SHIFU_JDK8:?JDK 8 を SHIFU_JDK8 で渡す}")" \
        -JavaHome "$(cygpath -w "$JAVA_HOME")" -Template "$(cygpath -w "$TEMPLATE")"
fi

if [ ! -f "$SETUP_DONE" ]; then
    echo "Paper-Server ができていない: $PW/build/shifu-setup のログを見る" >&2
    exit 1
fi

if [ ! -d "$TREE/.git" ]; then
    CODEBOOK_JDK=${SHIFU_JDK22:-${SHIFU_JDK21:?codebook を走らせる JDK 21 以上を SHIFU_JDK22 か SHIFU_JDK21 で渡す}}
    powershell -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "$SHIFU/tools/make/vanilla-tree.ps1")" \
        -Paper "$(cygpath -w "$PW")" -JavaHome "$(cygpath -w "$JAVA_HOME")" \
        -CodebookJava "$(cygpath -w "$CODEBOOK_JDK")" -Tools "$(cygpath -w "$BUILD/vanilla-tree")"
fi

echo "vanilla: $(git -C "$TREE" log --oneline -1)"

if [ ! -d "$SOURCES" ]; then
    python "$SHIFU/tools/make/make_classic_sources.py" "$TREE" "$PW/Paper-Server/src/main/java" "$SOURCES"
fi
