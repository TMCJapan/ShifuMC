#!/bin/sh
# mache(1.21.4 以降)の Paper の作業ディレクトリを 1 から用意する。Paper のクローンと、逆コンパイルした vanilla のソースまで。
#
#     SHIFU_VERSION=<バージョン> sh tools/make/setup.sh            # 無ければ用意する。あれば状態だけ見る
#     SHIFU_VERSION=<バージョン> sh tools/make/setup.sh --check    # 用意はせず、状態だけ見る
#
# やること:
#   1. Paper を $PW(既定はリポジトリの親の shifu-pw/<バージョン>)に clone して、version.toml の
#      paper_commit を checkout する。clone 元は SHIFU_PAPER_ORIGIN(既定は GitHub の PaperMC/Paper)
#   2. paperweight の applyAllPatches(1.21.x では applyPatches)を回す。これで
#      paper-server/src/minecraft/java に逆コンパイルした vanilla が出て、
#      git の履歴が Vanilla → Mache → paper ATs → paper Imports → (file patches) になる
#   3. その履歴から「paper Imports」のハッシュを拾い、基点として build/<バージョン>/base-commit.txt に書き出す
#      (Shifu はここへ reset してから追加を当てる)
#
# 要るもの: JDK 25、git、ネット。逆コンパイルは 10〜30 分かかる。
set -e
# 下の gradle | tee で gradle の失敗を拾う(無いと tee の 0 で通ってしまい、applyPatches へ移らない)
set -o pipefail

. "$(dirname "$0")/env.sh"
CHECK=${1:-}

say() {
    printf '%s\n' "$*"
}

if [ "$CHECK" = "--check" ]; then
    if [ "$(git -C "$PW" rev-parse HEAD 2>/dev/null)" != "$PAPER_COMMIT" ]; then
        say "Paper のクローンが無いか、version.toml の paper_commit($PAPER_COMMIT)に無い: $PW"
        exit 1
    fi
else
    shifu_clone_paper

    # version.toml の paperweight(26.1.1)。Paper の commit が引く SNAPSHOT がいまは解決できないとき、バージョンを固定する
    if [ -n "$PAPERWEIGHT" ]; then
        sed -i 's/id("io.papermc.paperweight.core") version "[^"]*"/id("io.papermc.paperweight.core") version "'"$PAPERWEIGHT"'"/' "$PW/build.gradle.kts"
        say "paperweight: $(grep -o 'paperweight.core") version "[^"]*"' "$PW/build.gradle.kts")"
    fi
fi

say "Paper: $(git -C "$PW" log --oneline -1)"

if [ ! -d "$TREE/net/minecraft" ]; then
    if [ "$CHECK" = "--check" ]; then
        say "逆コンパイルした vanilla が無い: $TREE"
        exit 1
    fi

    # タスク名は paperweight のバージョンで違う。1.21.x が使う 2.0.0-beta は applyPatches、
    # 26.x は applyAllPatches。名前が無いときだけもう一方を試す。
    say "パッチを当てて逆コンパイルする(10〜30 分)"
    LOG=$BUILD/apply.log

    if ! (cd "$PW" && "$GRADLEW" --no-daemon applyAllPatches) 2>&1 | tee "$LOG"; then
        if grep -q "Task 'applyAllPatches' not found" "$LOG"; then
            say "applyAllPatches が無い。applyPatches で回す"
            (cd "$PW" && "$GRADLEW" --no-daemon applyPatches)
        else
            say "パッチ当てに失敗した。$LOG を見ること"
            exit 1
        fi
    fi
fi

# 「paper Imports」= file patches を当てる直前。Shifu の vanilla の基点
BASE=$(git -C "$TREE" log --format='%H %s' | awk '$0 ~ /paper Imports$/ { print $1; exit }')

if [ -z "$BASE" ]; then
    say "vanilla の基点(paper Imports)が履歴に無い。パッチ当てが途中で止まっていないか見ること"
    exit 1
fi

say "vanilla の基点: $(git -C "$TREE" log --oneline -1 "$BASE")"
say "$BASE" > "$BUILD/base-commit.txt"
