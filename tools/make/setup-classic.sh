#!/bin/sh
# 1.21.4 より前(classic)の Paper から、Shifu が使うツリーを用意する。
#
#     SHIFU_VERSION=<バージョン> sh tools/make/setup-classic.sh
#
# 作業ディレクトリ($PW)が無ければ、version.toml の paper_commit で clone する(env.sh の shifu_clone_paper)。
# JDK はそのバージョンの gradle が動くもの(1.20.5 以降は 21、それより前は 17)。
#
# paperweight の applyPatches は classic のパッチを当てられない(積み順が無い)。
# ここでは paperweight には API と NMS の逆コンパイルまでをやらせ、パッチは
# tools/make/apply_classic_by_file.py で当てる。出来上がるもの:
#
#   Paper-API/       Initial -> paper Patched
#   Paper-Server/    Initial -> paper Patched   (アダプタ層と、Paper が触った NMS)
#   vanilla-src/minecraft/java/   paper Imports  (decompileJar.jar そのまま。Shifu の基点)
#   sources/         make_classic_sources.py の出力(tools/rules/pretree.py が Paper が丸ごと足すファイルを読む)
#
# 1.20.6 で手で踏んだ手順をそのまま並べたもの。
set -e

. "$(dirname "$0")/env.sh"

say() {
    printf '%s\n' "$*"
}

# パッチは LF、作業ツリーは autocrlf で CRLF になると 1 件目から当たらない。
# git の設定は触らず、この中だけ環境変数で渡す。
# 1.17 の Paper の .gitattributes は「* text=auto」だけ(eol=lf が無い)で、autocrlf を切っても
# core.eol の既定(native)で build-data が CRLF になり、patchCraftBukkitPatches が当たらなかった。
export GIT_CONFIG_COUNT=2 GIT_CONFIG_KEY_0=core.autocrlf GIT_CONFIG_VALUE_0=false
export GIT_CONFIG_KEY_1=core.eol GIT_CONFIG_VALUE_1=lf

shifu_clone_paper

# そのバージョンの Paper の作業ディレクトリで手で直してあった組み立ての設定(versions/<バージョン>/<名前>)を $1 に当てる。
# 当て終わっていれば何もしない。
shifu_apply_version_patch() {
    _patch=$SHIFU/versions/$SHIFU_VERSION/$2
    if [ -f "$_patch" ] && ! git -C "$1" apply --reverse --check "$_patch" 2>/dev/null; then
        git -C "$1" apply "$_patch"
        say "$2 を当てた"
    fi
}

# papermc.io/repo は 403、1.17 の quilt の yarn は 404 で、commit のままではコンパイルできない(paper.patch)。
# 1.18.2 の Paper-Server は build.gradle.kts の hunk がファイルごとの当て方で外れる(paper-server.patch)。
# 1.20.5 の Paper-API は adventure 4.17.0-SNAPSHOT がもう取れない(paper-api.patch)。
shifu_apply_version_patch "$PW" paper.patch

say "Paper: $(git -C "$PW" log --oneline -1)"

if [ "$LAYOUT" != classic ]; then
    say "この Paper は mache(patches/server が無い)。tools/make/setup.sh を使う" >&2
    exit 1
fi

# 素の状態(Initial)に戻して、ファイルごとに割って当てる。
patch_repo() {
    _repo=$1
    _patches=$2
    _init=$(git -C "$_repo" log --format='%H %s' | awk '$0 ~ / Initial$/ { print $1; exit }')

    if [ -z "$_init" ]; then
        say "$_repo に Initial が無い" >&2
        exit 1
    fi

    if git -C "$_repo" log --format='%s' -1 | grep -q '^paper Patched$'; then
        say "$_repo は当て終わっている"
        return
    fi

    # git am が最後まで通ったら、その結果をそのまま使う。素の状態からファイルごとに当て直すと、hunk が別の場所に
    # 入ることがある(1.18.1、1.19、1.19.1 の Level.java、1.20、1.20.1、1.20.2 の ServerLevel.java)。入る場所は git の
    # バージョンでも変わり、2.56 では 1.20.1 の WatchdogThread.java がコンパイルできない形になった。
    # 途中で止まったバージョンは、素の状態(Initial)からファイルごとに当てる。1.18.2、1.19.4、1.20.6 はパッチに番号が
    # 無く、1 件目で止まる。
    # PAPER_APPLY = am(version.toml の paper_apply)のバージョンは、通ったところまでを使い、止まったパッチから後ろだけを
    # ファイルごとに当てる(1.17.1 は 848 件中 847 件が通った)。
    _done=$(git -C "$_repo" rev-list --count "$_init..HEAD")
    _all=$(ls "$_patches" | grep -c '[.]patch$')

    git -C "$_repo" am --quit 2>/dev/null || true
    if [ "$PAPER_APPLY" = am ] || [ "$_done" -eq "$_all" ]; then
        git -C "$_repo" reset --hard -q HEAD
    else
        _done=0
        git -C "$_repo" reset --hard -q "$_init"
    fi
    git -C "$_repo" clean -fdq

    if [ "$_done" -eq 0 ]; then
        python -u "$SHIFU/tools/make/apply_classic_by_file.py" "$_patches" "$_repo" || true
    elif [ "$_done" -lt "$_all" ]; then
        _rest=$BUILD/patches-rest/$(basename "$_repo")
        rm -rf "$_rest"
        mkdir -p "$_rest"
        for _name in $(ls "$_patches" | grep '[.]patch$' | sort | tail -n "+$((_done + 1))"); do
            cp "$_patches/$_name" "$_rest/"
        done
        say "$_repo: git am で $_done / $_all 件。残りをファイルごとに当てる"
        python -u "$SHIFU/tools/make/apply_classic_by_file.py" "$_rest" "$_repo" || true
    else
        say "$_repo: git am で $_all 件すべて当たっている"
    fi
    git -C "$_repo" add -A
    git -C "$_repo" -c user.name=shifu -c user.email=shifu@local commit -q --allow-empty -m "paper Patched"
    say "$_repo: $(git -C "$_repo" log --oneline -1)"
}

cd "$PW"

# 1. API。paperweight は Initial を作ったあと git am で落ちる。落ちてよい。
if [ ! -d "$PW/Paper-API/.git" ]; then
    "$GRADLEW" --no-daemon applyApiPatches "-Dorg.gradle.jvmargs=-Xmx6G" || true
fi

patch_repo "$PW/Paper-API" "$PW/patches/api"
shifu_apply_version_patch "$PW/Paper-API" paper-api.patch

# 2. NMS の逆コンパイルと Paper-Server の Initial。ここも git am で落ちてよい。
#    git の起動が WinError 5 で落ちて「git が PATH に無い」と言われることがある。掛け直す。
if [ ! -d "$PW/Paper-Server/.git" ]; then
    "$GRADLEW" --no-daemon applyServerPatches -x applyApiPatches "-Dorg.gradle.jvmargs=-Xmx6G" || true

    if [ ! -d "$PW/Paper-Server/.git" ]; then
        "$GRADLEW" --no-daemon applyServerPatches -x applyApiPatches "-Dorg.gradle.jvmargs=-Xmx6G" || true
    fi
fi

patch_repo "$PW/Paper-Server" "$PW/patches/server"
shifu_apply_version_patch "$PW/Paper-Server" paper-server.patch

# 3. vanilla のツリー。decompileJar.jar の Java だけを取り出して 1 コミットにする。
#    VANILLA_TREE(version.toml の vanilla_tree)があるバージョンは tools/make/vanilla-tree.ps1 で作る。
#    paper の作業ディレクトリのツリーがその作り方で作ってあり、rule のアンカーと lock はそのツリーに合わせてある。
if [ ! -d "$TREE/.git" ] && [ -n "$VANILLA_TREE" ]; then
    CODEBOOK_JDK=${SHIFU_JDK22:-${SHIFU_JDK21:?codebook を走らせる JDK 21 以上を SHIFU_JDK22 か SHIFU_JDK21 で渡す}}
    powershell -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "$SHIFU/tools/make/vanilla-tree.ps1")" \
        -Paper "$(cygpath -w "$PW")" -JavaHome "$(cygpath -w "$JAVA_HOME")" \
        -CodebookJava "$(cygpath -w "$CODEBOOK_JDK")" -Tools "$(cygpath -w "$BUILD/vanilla-tree")" -Mode "$VANILLA_TREE"
fi

if [ ! -d "$TREE/.git" ]; then
    mkdir -p "$TREE"
    python -m zipfile -e "$PW/.gradle/caches/paperweight/taskCache/decompileJar.jar" "$TREE"
    (cd "$TREE" && rm -rf assets data flightrecorder-config.jfc version.json \
        && git init -q && git config core.autocrlf false && git add -A \
        && git -c user.name=shifu -c user.email=shifu@local commit -qm "paper Imports")
fi

say "vanilla: $(git -C "$TREE" log --oneline -1)"

# 4. rule を書くときの材料。mache の patches/sources と同じ形。
if [ ! -d "$SOURCES" ]; then
    python "$SHIFU/tools/make/make_classic_sources.py" "$TREE" "$PW/Paper-Server/src/main/java" "$SOURCES"
fi

