#!/bin/sh
# 要求されるメンバーを不動点まで広げて、Paper の作業場でコンパイルが通る木にする。
#
#     SHIFU_VERSION=<バージョン> sh tools/make/closure.sh
#
# 足したメンバー自身が別の追加メンバーを参照するので、1 回では閉じない。
# コンパイル -> 足りないものを要求に足す -> やり直す、を繰り返す。
#
# 各ブランチの tools/closure.sh(と 1.21.1 以前の closure.ps1)を 1 つにしたもの。規則を当てるところは
# python tools/shifu.py tree 1 回にまとめた(書式 A の前の段まで当てた木を作り、patches/anon 以降を当てる。
# patches/adapter は作業場の src/main/java にその場で当てる)。要求(required-members.txt)が揃うまでの回は
# lock と照合せずに当て、不動点まで回したあとに --locked で当て直す。lock と違えばそこで止まる。
# ブランチの最後にあった tools/verify_additive.py は、ブランチの書式の patches/ を読むので移していない。
#
# 出るもの(build/<バージョン>/): required-members.txt、vanilla-gap.txt(コンパイルの出力)、
# vanilla(当てた vanilla の木)、src(tools/shifu.py src の出力)
set -e
set -o pipefail

. "$(dirname "$0")/env.sh"
REQ=$BUILD/required-members.txt
GAP=$BUILD/vanilla-gap.txt
INIT=$(cygpath -w "$SHIFU/tools/make/maxerrs.gradle")

# gradle はエラーを Windows のパスで出す。読みやすくするために前置きを落とす。
# 区切りは / と \ が混ざるので、正規表現の . で受ける。
SRC_PREFIX=$(cygpath -m "$(dirname "$(dirname "$ADAPTER")")/" | tr '/' '.')

if [ -z "$SHIFU_BASE" ]; then
    echo "vanilla の基点(paper Imports)が $TREE の履歴に無い。先に setup を回す" >&2
    exit 1
fi

# 要求リストが無い状態から始めると、不動点まで回して組み直す。
touch "$REQ"

# そのバージョンの Java のソース(src/event、src/paper、shifu-bootstrap、shifu-events)
rm -rf "$BUILD/src"
python "$SHIFU/tools/shifu.py" src "$SHIFU_VERSION" "$BUILD/src"

# 1 回分。作業場を素に戻して、規則を当てた木を置く。$1 が --locked なら lock で当てる。
shifu_patch() {
    cd "$TREE"
    git reset --hard "$SHIFU_BASE" -q
    git clean -fdq

    # Paper 側を素の状態に戻す。アダプタ層の書き換えと、vanilla の挙動が変わるデータ。
    shifu_reset_paper

    # Paper が丸ごと足すファイル、要求されたメンバー、可視性、自前の追加(access、narrow、shim、hand)、
    # アダプタ層の書き換え(adapter)、vanilla への差し込み(anon、wire、events)、逆コンパイルで変わった
    # ところの書き換え(decompile、expr)。中身は tools/shifu.py の tree。
    rm -rf "$BUILD/vanilla" "$BUILD/work"
    python "$SHIFU/tools/shifu.py" tree "$SHIFU_VERSION" "$BUILD/vanilla" --paper "$PW" --adapter "$ADAPTER" \
        --required "$REQ" --work "$BUILD/work" "$@" || return 1
    python "$SHIFU/tools/make/sync_tree.py" "$BUILD/vanilla" "$TREE"

    # イベント発火層。自前のコードをアダプタ層に置く。
    for _dir in "$BUILD/src/src/event/java/dev/shifu/"*/; do
        _name=$(basename "$_dir")
        mkdir -p "$ADAPTER/dev/shifu/$_name"
        cp "$_dir"*.java "$ADAPTER/dev/shifu/$_name/"
    done

    unset _dir _name

    # Spigot 向けのプラグインを写す表(1.19.4 まで。tools/shifu.py env の PLUGIN_MAPPINGS)
    if [ -n "$PLUGIN_MAPPINGS" ]; then
        python "$SHIFU/tools/make/make_plugin_mappings.py" "$PW" \
            "$PW/Paper-Server/src/main/resources/META-INF/mappings/shifu-plugin-remap.txt" | tail -1
    fi

    # classic は NMS もアダプタ層と同じソースセットなので、当て終わった木を写す。
    shifu_stage_tree
    cd "$SHIFU"
}

before=999999
rm -f "$GAP.prev"

for round in 1 2 3 4 5 6 7 8 9 10; do
    shifu_patch

    # javac まで届かずに落ちた回は掛け直す。paperweight は設定の段で git を起動して有無を確かめ、
    # その起動が落ちると「You must have git installed」で止まる(closure.ps1 と同じ)。
    for try in 1 2 3; do
        # shellcheck disable=SC2086
        (cd "$PW" && "$GRADLEW" --no-daemon $GRADLE_SKIP -I "$INIT" ":paper-server:compileJava" \
            "-Dorg.gradle.jvmargs=-Xmx6G -Duser.language=en -Duser.country=US") 2>&1 \
            | sed "s|$SRC_PREFIX||" > "$GAP" || true

        if grep -q "compileJava" "$GAP"; then
            break
        fi

        echo "gradle が javac まで届かなかった(try $try)"
    done

    count=$(grep -c "error:" "$GAP" || true)
    echo "round $round: $count errors"

    # javac まで行かずに止まると error: は 0 件のまま。gradlew そのものが起動で落ちると BUILD FAILED も出ない
    # (1.19.1 と 26.3 で「./gradlew.bat: Permission denied」の 1 行だけの回を COMPILED と出した)ので、
    # BUILD SUCCESSFUL があるかで見る。
    if [ "$count" = "0" ] && ! grep -q "BUILD SUCCESSFUL" "$GAP"; then
        grep -m 5 "What went wrong\|Could not\|Permission denied" "$GAP" || true
        echo "BUILD FAILED(コンパイルの前で止まった。$GAP)"
        exit 1
    fi

    if [ "$count" = "0" ]; then
        echo "COMPILED"
        break
    fi

    # javac は宣言の段でエラーがあると本体の段まで進まない。空の required-members.txt から始めると、
    # 1.16.5 は 1 周目が宣言の段の 10 件で、2 周目で本体の段の 1987 件が出た。
    # 前の回のエラー(ファイルと symbol。行番号は除く)が減っていれば、段が進んだとみなして続ける。
    awk '/: error: /{ if (k) print k; sub(/:[0-9]+: error: /, ": error: "); k = $0; next }
         /^ *symbol:/{ k = k " |" $0 } END { if (k) print k }' "$GAP" | sort -u > "$GAP.keys"
    advanced=
    if [ -f "$GAP.prev" ] && [ "$(comm -12 "$GAP.prev" "$GAP.keys" | wc -l)" -lt "$(wc -l < "$GAP.prev")" ]; then
        advanced=1
    fi
    mv "$GAP.keys" "$GAP.prev"

    if [ "$count" -ge "$before" ] && [ -z "$advanced" ]; then
        # 直前の回で足した要求が悪さをしている。戻して止める。
        # 要求はクラスではなく名前だけで突き合わせるので、`set` `close` `fill` のような
        # ありふれた名前が入ると、関係の無い型にも宣言が足されてエラーが増える。
        if [ -f "$REQ.bak" ]; then
            mv "$REQ.bak" "$REQ"
            echo "要求を 1 つ前に戻した"
        fi

        echo "STALLED"
        exit 1
    fi

    before=$count

    cp "$REQ" "$REQ.bak"
    python "$SHIFU/tools/make/required_members.py" "$GAP" "$TREE" "$ADAPTER" >> "$REQ"
    echo "round $round: required now $(grep -cE '^    (method|variable|class|access|abstract) ' "$REQ")"
done

if [ "$count" != "0" ]; then
    echo "10 回で閉じなかった" >&2
    exit 1
fi

# 要求が揃った木を、lock と照合しながら当て直す。
# lock はブランチの required-members.txt(作業の履歴で増えた分を含む)で作った木に合わせてある。
# ここで作った required-members.txt はコンパイルに要る分だけなので、shim が足す宣言が減って lock と合わない
# バージョンがある(1.21.1)。そのときは最後の回と同じく lock 無しで当てた木で進め、そう書き残す。
if shifu_patch --locked; then
    echo "LOCKED"
else
    echo "lock と合わない。lock 無しで当てた木で進める" >&2
    shifu_patch
    echo "UNLOCKED"
fi
