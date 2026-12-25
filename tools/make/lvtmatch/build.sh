#!/bin/sh
# 局所変数の番号を公式に合わせるツールをビルドする。出力は build/<バージョン>/lvtmatch。
#
#     SHIFU_VERSION=<バージョン> sh tools/make/lvtmatch/build.sh
set -e

. "$(dirname "$0")/../env.sh"
OUT=$BUILD/lvtmatch

# asm の jar は build/<バージョン>/asm に取ってくる
ASM=$BUILD/asm
mkdir -p "$ASM"
CP=""
while read -r sum name; do
    jar=$ASM/$name-9.10.1.jar
    [ -f "$jar" ] || curl -fsSL --retry 5 -o "$jar" "https://repo1.maven.org/maven2/org/ow2/asm/$name/9.10.1/$name-9.10.1.jar"
    echo "$sum *$jar" | sha256sum -c --quiet
    CP="$CP;$(cygpath -w "$jar")"
done <<EOF
ed825d10ab1399c8c0cb669e688cf0c8c82629b4c8399b58352b68e92ca10fcb asm
3dfb0d5b6a106cd40b5b250e39935fbf2f927f4477546a5369a3ac609cf0506b asm-tree
dede75a21306b65974ecd8f87114ff6970f09fb794157a4ca09ab25c888c2bfc asm-analysis
EOF

rm -rf "$OUT"
mkdir -p "$OUT"

# 後処理は gradle と同じ JDK で走る。バージョンが変わっても載るように合わせる
"$JAVA_HOME/bin/javac" -encoding UTF-8 -nowarn -proc:none --release "$JDK_MIN" \
    -cp "$CP" -d "$(cygpath -w "$OUT")" \
    "$SHIFU"/tools/make/lvtmatch/src/dev/shifu/lvtmatch/*.java

printf '%s' "$CP" > "$OUT/asm.cp"
echo "ビルドした: $OUT"
