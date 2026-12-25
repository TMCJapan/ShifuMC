#!/bin/sh
# 1 つのバージョンのサーバーの jar を、unify だけでビルドする。
#
#     sh tools/make/build.sh <バージョン>            # 作業ディレクトリの用意 -> 不動点まで回す -> jar -> 起動して Done を見る
#     sh tools/make/build.sh <バージョン> --build    # 起動は見ない
#
# 段は次の順。
#   1. Paper の作業ディレクトリを作る(version.toml の paper_commit を checkout して、vanilla のツリーまで)。
#      mache は setup.sh、classic は setup-classic.sh、1.16.5 以前は setup-spigot.sh(setup-spigot.ps1 と vanilla-tree.ps1 を呼ぶ)
#      (どれを使うかは tools/shifu.py env の SETUP)。作業ディレクトリがあれば足りないところだけ作る
#   2. closure.sh: rule を当ててコンパイルし、required-members.txt を不動点まで広げる
#   3. dist.sh: 起動側の jar、後処理、paperclip の jar。--build が無ければ空の場所で起動して Done を見る
#
# 作業ディレクトリの既定はリポジトリの親の shifu-pw/<バージョン>、中間物と jar は build/<バージョン>/(git 管理外)。
# JDK と clone 元は tools/env.local.sh(git 管理外)か環境変数で渡す。名前は tools/make/env.sh の頭に書いてある。
# 1.16.5 以前は JDK 8(SHIFU_JDK8)と、codebook を走らせる JDK 21 以上(SHIFU_JDK22 か SHIFU_JDK21)も要る。
set -e

SHIFU_VERSION=${1:?バージョンを渡す}
export SHIFU_VERSION
shift

. "$(dirname "$0")/env.sh"

sh "$SHIFU/tools/make/$SETUP"

sh "$SHIFU/tools/make/closure.sh"
sh "$SHIFU/tools/make/dist.sh" "$@"
