#!/bin/sh
# 1.21.4 より前(classic)の Paper から、Shifu が使う木を用意する。
#
#     SHIFU_PAPER=/d/.pw194 JAVA_HOME=... sh tools/setup-classic.sh <Paper のコミット>
#
# 前提: $SHIFU_PAPER に Paper の worktree があること(無ければ作る。
# リポジトリの隣の .pw に Paper の履歴が要る)。JDK はその版の gradle が動くもの
# (1.20.5 以降は 21、それより前は 17)。
#
# paperweight の applyPatches は classic のパッチを当てられない(積み順が無い)。
# ここでは paperweight には API と NMS の逆コンパイルまでをやらせ、パッチは
# tools/apply_classic_by_file.py で当てる。出来上がるもの:
#
#   Paper-API/       Initial -> paper Patched
#   Paper-Server/    Initial -> paper Patched   (アダプタ層と、Paper が触った NMS)
#   vanilla-src/minecraft/java/   paper Imports  (decompileJar.jar そのまま。Shifu の基点)
#   sources/         make_classic_sources.py の出力(規則を書くときの材料)
#
# 1.20.6 で手で踏んだ手順をそのまま並べたもの。
set -e

. "$(dirname "$0")/env.sh"
COMMIT=${1:-}

say() {
    printf '%s\n' "$*"
}

# パッチは LF、作業ツリーは autocrlf で CRLF になると 1 件目から当たらない。
# git の設定は触らず、この中だけ環境変数で渡す。
# 1.17.1 の Paper は .gitattributes が `* text=auto` なので、autocrlf を外しても core.eol の既定
# (Windows では crlf)で展開される。build-data の .patch.patch が CRLF になり、
# patchCraftBukkitPatches が BehaviorWorkComposter で落ちた。eol も lf に決める。
export GIT_CONFIG_COUNT=2 GIT_CONFIG_KEY_0=core.autocrlf GIT_CONFIG_VALUE_0=false \
    GIT_CONFIG_KEY_1=core.eol GIT_CONFIG_VALUE_1=lf

if [ ! -e "$PW/.git" ]; then
    if [ -z "$COMMIT" ]; then
        say "Paper の worktree が無い: $PW。作るにはコミットを渡す" >&2
        exit 1
    fi

    MAIN=$(cd "$SHIFU/.." && pwd)/.pw
    git -C "$MAIN" fetch --no-tags --depth=1 origin "$COMMIT" 2>/dev/null || true
    git -C "$MAIN" worktree add "$PW" "$COMMIT"
fi

say "Paper: $(git -C "$PW" log --oneline -1)"

if [ "$LAYOUT" != classic ]; then
    say "この Paper は mache(patches/server が無い)。tools/setup.sh を使う" >&2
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

    # 1.17.1 のパッチは番号付きで、paperweight の git am が最後まで通る。そのときは当て直さない
    # (ファイルごとに割ると、git am が 3-way で通したものを取りこぼすことがある)。
    _count=$(ls "$_patches"/*.patch 2>/dev/null | wc -l)
    _done=$(git -C "$_repo" rev-list --count "$_init..HEAD")

    if [ "$_count" -gt 0 ] && [ "$_done" -eq "$_count" ]; then
        git -C "$_repo" -c user.name=shifu -c user.email=shifu@local commit -q --allow-empty -m "paper Patched"
        say "$_repo: git am で $_done 件が当たっている"
        return
    fi

    git -C "$_repo" am --abort 2>/dev/null || true
    git -C "$_repo" reset --hard -q "$_init"
    git -C "$_repo" clean -fdq
    python -u "$SHIFU/tools/apply_classic_by_file.py" "$_patches" "$_repo" || true
    git -C "$_repo" add -A
    git -C "$_repo" -c user.name=shifu -c user.email=shifu@local commit -qm "paper Patched"
    say "$_repo: $(git -C "$_repo" log --oneline -1)"
}

cd "$PW"

# 0. work/ の submodule(BuildData、Bukkit、CraftBukkit、Spigot)。
#    .pw の設定が update=none なので、paperweight の initSubmodules は「Skipping submodule」で
#    空のまま進む(1.17.1)。指定のコミットを自分で取る。shallow で取ると paperweight の
#    fetch が「shallow roots are not allowed to be updated」で upstream を作れず、
#    patchSpigotApi が reset --hard upstream/upstream で落ちるので、履歴ごと取る。
git -C "$PW" ls-tree HEAD work/ | while read -r _mode _type _sha _path; do
    [ "$_type" = commit ] || continue
    [ -e "$PW/$_path/.git" ] && continue
    _url=$(git -C "$PW" config -f .gitmodules --get "submodule.$_path.url")
    say "submodule: $_path ($_sha)"
    mkdir -p "$PW/$_path"
    git -C "$PW/$_path" init -q
    git -C "$PW/$_path" remote add origin "$_url"
    git -C "$PW/$_path" fetch -q origin
    git -C "$PW/$_path" checkout -q "$_sha"
done

# 1. API。paperweight は Initial を作ったあと git am で落ちる。落ちてよい。
if [ ! -d "$PW/Paper-API/.git" ]; then
    "$GRADLEW" --no-daemon applyApiPatches -x initSubmodules "-Dorg.gradle.jvmargs=-Xmx6G" || true
fi

patch_repo "$PW/Paper-API" "$PW/patches/api"

# 2. NMS の逆コンパイルと Paper-Server の Initial。ここも git am で落ちてよい。
#    git の起動が WinError 5 で落ちて「git が PATH に無い」と言われることがある。掛け直す。
#    patchCraftBukkit は git apply を 1 件ずつ(1.17.1 で 486 回)起動し、1 回でも起動で落ちると
#    タスクごと失敗する。tools/apply_cb_patches.py で掛け直しながら同じものを作ってから飛ばす。
if [ ! -d "$PW/Paper-Server/.git" ]; then
    "$GRADLEW" --no-daemon patchCraftBukkitPatches spigotDecompileJar -x initSubmodules "-Dorg.gradle.jvmargs=-Xmx6G"
    python -u "$SHIFU/tools/apply_cb_patches.py" "$PW"

    for _try in 1 2 3; do
        "$GRADLEW" --no-daemon applyServerPatches -x applyApiPatches -x initSubmodules -x patchCraftBukkit \
            "-Dorg.gradle.jvmargs=-Xmx6G" && break
    done
fi

patch_repo "$PW/Paper-Server" "$PW/patches/server"

# 3. vanilla の木。decompileJar.jar の Java だけを取り出して 1 コミットにする。
if [ ! -d "$TREE/.git" ]; then
    mkdir -p "$TREE"
    unzip -qo "$PW/.gradle/caches/paperweight/taskCache/decompileJar.jar" -d "$TREE"
    (cd "$TREE" && rm -rf assets data flightrecorder-config.jfc version.json \
        && git init -q && git config core.autocrlf false && git add -A \
        && git -c user.name=shifu -c user.email=shifu@local commit -qm "paper Imports")
fi

say "vanilla: $(git -C "$TREE" log --oneline -1)"

# 4. 規則を書くときの材料。mache の patches/sources と同じ形。
if [ ! -d "$SOURCES" ]; then
    python "$SHIFU/tools/make_classic_sources.py" "$TREE" "$PW/Paper-Server/src/main/java" "$SOURCES"
fi

say ""
say "次: sh tools/closure.sh(不動点まで回してコンパイル) -> sh tools/run-server.sh"
