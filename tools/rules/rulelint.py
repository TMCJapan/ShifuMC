"""rule、.java.add、src の目印を、versions/ のバージョンの並びと突き合わせる(tools/shifu.py lint)。

どの関数も誤りの文の並びを返す。書き方そのもの(読めるか、placeholder の宣言)は rulefile.lint と srctree.read_source が見る。
"""

import os
import re

import fmt
import rulefile

# コメントが指す、このリポジトリのファイル。前に / が付くもの(paper-server/patches/...)は外のリポジトリ
PATH = re.compile(r"(?<![\w/.$@-])(?:tools|docs|patches|src)/[\w./+-]+", re.ASCII)
# Paper の作業ディレクトリのパス。patches/ と src/ で始まるが、このリポジトリには無い
OUTSIDE = ("patches/sources/", "patches/features/", "patches/server/", "patches/api/", "src/main/", "src/minecraft/",
           "src/vanilla/")
JAVA_COMMENT = re.compile(r"//.*|/\*.*|^\s*\*.*")


def range_ends(range_, versions):
    """range の端のうち versions に無いもの。"""
    return [end for part in (range_.parts if range_ else ()) for end in dict.fromkeys(part) if end and end not in versions]


def rules(found, versions):
    """書式 A、B、C の rule。"""
    problems = []
    used = set()
    variants = {}

    for rule in found:
        applied = [version for version in versions if rule.applies(version)]
        problems.extend(f"{rule.id}: versions の {end} が versions/ に無い" for end in range_ends(rule.versions, versions))

        if not applied:
            problems.append(f"{rule.id}: どのバージョンにも当たらない")

        for key, fields in rule.fields.items():
            seen = {}

            for one in fields:
                # file の variant は後の rule と共有しているので、全部の rule を見てから決める
                variants[one.where] = (key, one)

                if any(one.covers(version) for version in applied):
                    used.add(one.where)

                if key == "method":
                    continue

                same = str(rulefile.dedent(one.value) if key in fmt.DEDENT else one.value)

                if same in seen:
                    problems.append(f"{one.where}: {key} が {seen[same]} と同じ中身(shifu.py fmt でまとまる)")

                seen.setdefault(same, one.where)

        # with が 1 つも無い rule は削除。一部のバージョンで削除するなら空の with を書く
        if rule.fields["with"]:
            missing = [version for version in applied
                       if rule.pick("replace", version) and rule.pick("with", version) is None]

            if missing:
                problems.append(f"{rule.where}: with の無いバージョンがある(削除なら空の with を書く): {' '.join(missing)}")

    for where, (key, one) in variants.items():
        problems.extend(f"{where}: {key} の {end} が versions/ に無い" for end in range_ends(one.range, versions))

        if where not in used:
            problems.append(f"{where}: {key} がどのバージョンでも使われない")

    return problems


def marks(where, range_, versions):
    """目印の範囲 1 つ。"""
    problems = [f"{where}: 目印の {end} が versions/ に無い" for end in range_ends(range_, versions)]

    if range_ and not any(version in range_ for version in versions):
        problems.append(f"{where}: どのバージョンにも当たらない")

    return problems


def adds(blocks, versions):
    """書式 D のブロック。"""
    return [line for block in blocks for line in marks(block.where, block.range, versions)]


def sources(found, versions):
    """srctree.load_sources の結果。"""
    problems = []

    for path, source in found.items():
        problems += marks(path, source.range, versions)

        for block in source.blocks:
            name = f"{path}#{block.owner}.{block.name}" if block.name else f"{path} の @{block.range}"
            problems += marks(name, block.range, versions)

    return problems


def paths(root):
    """patches と src/event のコメントが指す、このリポジトリのファイルが無いもの。"""
    problems = []

    for top in ("patches", "src/event"):
        for base, dirs, names in os.walk(os.path.join(root, top)):
            dirs.sort()

            for name in sorted(names):
                path = os.path.join(base, name)
                shown = os.path.relpath(path, root).replace(os.sep, "/")

                with open(path, encoding="utf-8") as handle:
                    lines = handle.read().split("\n")

                for number, line in enumerate(lines, 1):
                    if not line.startswith("#"):
                        comment = JAVA_COMMENT.search(line)
                        line = comment.group() if comment else ""

                    for one in PATH.findall(line):
                        one = one.rstrip(".")

                        if not (one + "/").startswith(OUTSIDE) and not os.path.exists(os.path.join(root, one)):
                            problems.append(f"{shown}:{number}: {one} が無い")

    return problems
