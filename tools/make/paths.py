# -*- coding: utf-8 -*-
"""ツールが使うパス。tools/make/env.sh が決めた値を読む。

    SHIFU_PAPER  Paper の作業ディレクトリ。必須
    SHIFU_TREE   vanilla のソースツリー    既定: クローンの paper-server/src/minecraft/java
    SHIFU_SOURCES  Paper のファイルごとの差分  既定: クローンの paper-server/patches/sources
    SHIFU_BASE   vanilla の基点コミット  既定: クローンの履歴から探す

1.21.4 より前(classic)の Paper は `paper-server` も `patches/sources` も持たない。
Windows では `paper-server` が Paper 自身の `Paper-Server` と同じ場所になるので、
その 2 つは `SHIFU_TREE` / `SHIFU_SOURCES` で別の場所を指す。
"""

import os
import subprocess

SHIFU = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PAPER = os.environ["SHIFU_PAPER"]

TREE = os.environ.get("SHIFU_TREE") or os.path.join(PAPER, "paper-server", "src", "minecraft", "java")
SOURCES = os.environ.get("SHIFU_SOURCES") or os.path.join(PAPER, "paper-server", "patches", "sources")
RUN = os.path.join(os.environ["SHIFU_BUILD"], "run")


def _base():
    """vanilla のインポートのコミット。

    paperweight は「デコンパイルした vanilla を入れる」コミットと
    「Paper のパッチを当てる」コミットを分けて積む。前者が基点。
    バージョンによってハッシュが変わるので、履歴から題名で探す。
    """
    if os.environ.get("SHIFU_BASE"):
        return os.environ["SHIFU_BASE"]

    try:
        log = subprocess.run(["git", "-C", TREE, "log", "--format=%H %s"],
                             capture_output=True, text=True, encoding="utf-8").stdout
    except OSError:
        return ""

    for line in log.split("\n"):
        if line.endswith("paper Imports"):
            return line.split(" ", 1)[0]

    return ""


BASE = _base()
