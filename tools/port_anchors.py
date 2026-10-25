# -*- coding: utf-8 -*-
"""前の版の規則のアンカーを、古い版の vanilla の書き方に直して当て直す。

    python tools/port_anchors.py [patches/events patches/wire ...] [--write]

`tools/reanchor.py` は局所変数の名前と `final` の違いしか直さない。1.17 から 1.16 へ下ると、
同じ行が決まった形で書き換わっているものが多い(1.17 で足された getter が欄のまま、
呼び出しの改行の位置が違う)。ここでは下の置き換えを当てたアンカーが、木の中でちょうど
count 箇所に定まるときだけ当て直す。定まらなければ触らない。

* `getYRot()` / `getXRot()` → 欄の `yRot` / `xRot`(1.17 で getter になった)
* `getAbilities()` → `abilities`、`getInventory()` → `inventory`(Player の欄。1.17 で getter になった)
* 改行の位置だけが違う(Vineflower は 1.16.5 の長い呼び出しを短く折る)。空白を除いた中身で並びを探す
* `level.gameEvent(...)` の行(1.17 から)を落とす

アンカーを当て直した規則は、差し込む本体にも同じ置き換え(改行以外)を当てる。
本体が 1.16 に無いものを呼んでいれば、コンパイルの段で見つかる。
"""
import glob
import io
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import apply_events

import paths

SUBSTITUTIONS = [
    (re.compile(r"\.getYRot\(\)"), ".yRot"),
    (re.compile(r"\.getXRot\(\)"), ".xRot"),
    (re.compile(r"\.getAbilities\(\)"), ".abilities"),
    (re.compile(r"\.getInventory\(\)"), ".inventory"),
]
SPACE = re.compile(r"\s+")


def base_lines(path, cache={}):
    if path not in cache:
        cache[path] = None

        # 負荷が高いと Windows がプロセスの生成を拒む(WinError 5)、git が起動の直後に落ちることがある
        for _ in range(4):
            try:
                done = subprocess.run(["git", "show", "%s:%s" % (paths.BASE, path)], cwd=paths.TREE,
                                      capture_output=True)
            except OSError:
                time.sleep(0.5)
                continue

            if done.returncode == 0:
                cache[path] = done.stdout.decode("utf-8").split("\n")
                break

            if b"does not exist" in done.stderr or b"exists on disk" in done.stderr:
                break

    return cache[path]


def substitute(line):
    for pattern, replacement in SUBSTITUTIONS:
        line = pattern.sub(replacement, line)

    return line


def drop_effect_source(line):
    """`.addEffect(効果, 元)` の 2 つめの引数を落とす(元の実体は 1.17 で足された)。"""
    at = line.find(".addEffect(")

    if at < 0:
        return line

    start = at + len(".addEffect(")
    depth = 0
    comma = None

    for index in range(start, len(line)):
        c = line[index]

        if c in "([{":
            depth += 1
        elif c in ")]}":
            if depth == 0:
                return line[:comma] + line[index:] if comma is not None else line

            depth -= 1
        elif c == "," and depth == 0:
            comma = index

    return line


# 置き換えだけで当たらないときに足して試すもの。本体には当てない
EXTRA = [
    (re.compile(r"\b(?:world|level)\.getRandom\(\)"), "random"),  # Item の static な乱数(1.16)
]


def extra(line):
    for pattern, replacement in EXTRA:
        line = pattern.sub(replacement, line)

    return drop_effect_source(line)


def candidates(anchor):
    """試すアンカー。置き換えだけのもの、gameEvent の行を落としたもの、EXTRA も当てたもの。"""
    subbed = [substitute(line) for line in anchor]
    yield subbed

    dropped = [line for line in subbed if ".gameEvent(" not in line]

    if dropped and dropped != subbed:
        yield dropped

    more = [extra(line) for line in dropped]

    if more != dropped:
        yield more


def reflow(lines, anchor, count):
    """空白を除いた中身が anchor と同じ連続した行の並び。count 箇所に定まればその並び。"""
    want = SPACE.sub("", "".join(anchor))
    flat = [SPACE.sub("", line) for line in lines]
    hits = []

    for start in range(len(lines)):
        if not flat[start] or not want.startswith(flat[start]):
            continue

        joined = ""

        for end in range(start, min(len(lines), start + 16)):
            joined += flat[end]

            if joined == want:
                hits.append((start, end))
                break

            if not want.startswith(joined):
                break

    return hits if len(hits) == count else None


def new_anchor_for(rule):
    lines = base_lines(rule.target)

    if lines is None:
        return None

    try:
        apply_events.find_all(lines, rule.anchor, rule.count)
        return None
    except LookupError:
        pass

    for anchor in candidates(rule.anchor):
        try:
            apply_events.find_all(lines, anchor, rule.count)
            return [line.strip() for line in anchor]
        except LookupError:
            hits = reflow(lines, anchor, rule.count)

            if hits:
                start, end = hits[0]
                return [line.strip() for line in lines[start:end + 1]]

    return None


def port_file(f):
    """f の規則を当て直す。(新しい中身, 直した件数)"""
    text = io.open(f, encoding="utf-8", newline="").read()
    fixed = 0
    skip = set()

    while True:
        file_lines = text.split("\n")
        rules = apply_events.parse(text, f)
        target = None

        for rule in rules:
            if rule.where in skip:
                continue

            anchor = new_anchor_for(rule)

            if anchor is not None:
                target = (rule, anchor)
                break

        if target is None:
            return text, fixed

        rule, anchor = target
        print(f"{rule.where}: {rule.target}")

        for line in rule.anchor:
            print("    - " + line.strip())

        for line in anchor:
            print("    + " + line)

        first = int(rule.where.rsplit(":", 1)[1])  # "anchor:" の行の次(0 始まりの添字)
        last = first

        while last < len(file_lines) and (file_lines[last].startswith("    ") or not file_lines[last].strip()):
            last += 1

        while last > first and not file_lines[last - 1].strip():
            last -= 1

        file_lines[first:last] = ["    " + line for line in anchor]
        end = first + len(anchor)

        while end < len(file_lines) and not file_lines[end].startswith("file:") \
                and not file_lines[end].startswith("anchor:"):
            if file_lines[end].startswith("    "):
                file_lines[end] = substitute(file_lines[end])

            end += 1

        text = "\n".join(file_lines)
        fixed += 1
        # 当て直したあとの位置を飛ばす(同じ規則をもう一度見ない)
        skip.add(rule.where)


def main():
    write = "--write" in sys.argv
    dirs = [a for a in sys.argv[1:] if not a.startswith("--")] or ["patches/events", "patches/wire"]
    total = 0

    for d in dirs:
        for f in sorted(glob.glob(os.path.join(d, "*.rules"))):
            text, fixed = port_file(f)
            total += fixed

            if fixed and write:
                io.open(f, "w", encoding="utf-8", newline="").write(text)

    print(f"当て直した: {total}")


if __name__ == "__main__":
    main()
