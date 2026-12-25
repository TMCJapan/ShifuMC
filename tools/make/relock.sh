#!/bin/sh
# versions/<バージョン>/pretree.lock と anchors.lock を、closure.sh が作った required-members.txt で作り直す。
#
#     SHIFU_VERSION=<バージョン> sh tools/make/relock.sh
#
# closure.sh の最後の --locked の当て直しは、required-members.txt が lock を作ったときと違って
# shim が足す宣言が変わると、lock と合わずに止まる。そのときにこれを回して、差分を確かめてから commit する。
# 作るツリー(build/<バージョン>/relock/ の base、pre、adapter)は git 管理外。
#   base: pretree --base(書式 A の前の段の照合に使う)
#   pre: pretree(patches/anon 以降の照合に使う)
#   adapter: 素の作業ディレクトリの src/main/java(patches/adapter の照合に使う)
set -e
set -o pipefail

. "$(dirname "$0")/env.sh"
REQ=$(cygpath -m "$BUILD/required-members.txt")
OUT=$(cygpath -m "$BUILD/relock")

if [ ! -s "$REQ" ]; then
    echo "required-members.txt が無い。先に closure.sh を回す: $REQ" >&2
    exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT"
shifu_reset_paper
python -c "import shutil, sys; shutil.copytree(sys.argv[1], sys.argv[2])" "$(cygpath -m "$ADAPTER")" "$OUT/adapter"

cd "$SHIFU"
python tools/shifu.py pretree "$SHIFU_VERSION" "$OUT/base" --base --paper "$(cygpath -m "$PW")" --required "$REQ"

# pre のツリーは pretree.lock で当てるので、先に pretree.lock だけを base のツリーで作り直す。
# anchors.lock はこの時点では古いツリーで照合して止まることがあるので、ここの失敗は見ない。
python tools/shifu.py resolve "$SHIFU_VERSION" --base-tree "$OUT/base" --tree "$OUT/base" \
    --adapter-tree "$OUT/adapter" > /dev/null 2>&1 || true
python tools/shifu.py pretree "$SHIFU_VERSION" "$OUT/pre" --paper "$(cygpath -m "$PW")" --required "$REQ"
python tools/shifu.py resolve "$SHIFU_VERSION" --base-tree "$OUT/base" --tree "$OUT/pre" --adapter-tree "$OUT/adapter"
