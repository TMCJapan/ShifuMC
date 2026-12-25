# -*- coding: utf-8 -*-
"""mojang の名前に写した 1.16.5 以前の Paper-Server から、元の宣言と重なった OBFHELPER を外す。

    python tools/make/drop_colliding_obfhelpers.py <Paper-Server の src/main/java> [--write]

1.16.5 以前の Paper は、難読化名のメソッドやフィールドに読める名前の別名を足している(`// Paper - OBFHELPER`)。

    private int a;public final void setX(final int x) { this.a = x; } // Paper - OBFHELPER
    public void o(int i) { // Paper - protected -> public

mojang の名前に写すと、別名と元の宣言が同じ名前になる(上の 2 つはどちらも setX(int))。
1.16.5 の Paper-Server で「method setX(int) is already defined」が 60 件出た。ここでは 3 つを直す。

* OBFHELPER の印がある行の 1 行で閉じたメソッドのうち、同じファイルに同じ名前と引数の型の宣言
  (抽象メソッドを含む)がもう 1 つあるもの。消す。別名はどちらも同じ本体へ渡すだけなので、
  呼ぶ側は元の宣言に結び付き直す。1 行で閉じない宣言(元の宣言)は消さない
* フィールドの別名(`pos = new MutableBlockPos(); ... pos = this.pos;`)。同じ行から消す
* 1 行で閉じた別名のうしろに元の宣言が続く行(`calculateDestination(...) { ... } public final Path createPath(...) {`)。
  元の宣言を次の行へ分ける。make_classic_shim.py は行の頭の宣言のブロックとして行ごと取るので、
  別名を写すと元の宣言まで二重になっていた(PathNavigation.createPath)。行末に次の宣言の注釈
  (`} @Nullable // Paper - OBFHELPER`)があれば次の行へ移す
"""

import io
import os
import re
import sys

HEAD = r"(?:(?:@[\w.]+\s+)|(?:public|protected|private|static|final|synchronized|abstract|default|native)\s+)*" \
       r"(?:<[^>]*>\s+)?[\w$.<>\[\], ?]+?\s+([A-Za-z_$][\w$]*)\s*\(([^()]*)\)\s*(?:throws\s+[\w$., ]+)?\s*"
DECL = re.compile(HEAD + r"\{")
# 本体の無い宣言(抽象メソッド、interface のメソッド)。呼び出しの文と取り違えないよう、行の頭が修飾子か、
# 型と名前だけの行(interface の `float getSpawnAngle();`)。代入と return / new / throw の文は外す
ABSTRACT = re.compile(r"^\s*(?:@[\w.]+\s+)*(?:(?:public|protected|private|abstract|static|default)\b[^=]*?)?"
                      r"(?!(?:return|new|throw|else)\b)" + HEAD + r";\s*(?://.*)?$")
# 複数行の別名の本体: 自分と同じ名前を、受けた引数のまま呼ぶだけの 1 文(写したあとは自分を呼び続ける)
FORWARD = re.compile(r"^\s*(?:return\s+)?(?:this\.)?([A-Za-z_$][\w$]*)\s*\(([^;()]*)\)\s*;\s*(?://.*)?$")


def param_names(text):
    return [one.strip().rsplit(None, 1)[-1] for one in text.split(",") if one.strip()]
FIELD_ALIAS = re.compile(r";\s*((?:public|protected|private|static|final|\s)+[\w$.<>\[\], ?]+?\s+([A-Za-z_$][\w$]*)\s*="
                         r"\s*this\.\2\s*;)")


def arg_types(text):
    out = []

    for one in text.split(","):
        one = re.sub(r"@[\w.]+(?:\([^)]*\))?\s*", "", one.strip())
        one = re.sub(r"\bfinal\s+", "", one)

        if not one:
            continue

        out.append(re.sub(r"\s+", "", one.rsplit(None, 1)[0]) if " " in one else one)

    return tuple(re.sub(r"<.*>", "", t) for t in out)


def closing(line, start):
    """line[start] の `{` に対応する `}` の位置。行の中で閉じなければ None。"""
    depth = 0

    for at in range(start, len(line)):
        depth += (line[at] == "{") - (line[at] == "}")

        if depth == 0:
            return at

    return None


def fix(lines):
    keys = {}

    for number, line in enumerate(lines):
        for hit in DECL.finditer(line):
            keys.setdefault((hit.group(1), arg_types(hit.group(2))), []).append((number, hit.start()))

        hit = ABSTRACT.match(line)

        if hit:
            keys.setdefault((hit.group(1), arg_types(hit.group(2))), []).append((number, -1))

    dropped = []
    out = []
    # 複数行で書いた別名(印が無いこともある)。本体が自分と同じ名前を呼ぶだけの 1 文で、
    # 同じ名前と引数の型の宣言がもう 1 つあるもの(EntityGetter.getPlayerByUUID、IdMapper.getId)。
    # 宣言の上の注釈の行ごと消す
    drop = set()

    for number, line in enumerate(lines):
        hit = DECL.search(line)

        if not hit or not line.rstrip().endswith("{") or closing(line, hit.end() - 1) is not None \
                or number + 2 >= len(lines):
            continue

        key = (hit.group(1), arg_types(hit.group(2)))
        # 本体の前後の注記の行(`// Paper start - allow WorldServer to override`)は飛ばして見る
        at = number + 1

        while at < len(lines) and re.fullmatch(r"\s*//.*", lines[at]):
            at += 1

        body = FORWARD.match(lines[at]) if at < len(lines) else None
        close = at + 1

        while close < len(lines) and re.fullmatch(r"\s*//.*", lines[close]):
            close += 1

        if len(keys.get(key, [])) < 2 or not body or body.group(1) != key[0] \
                or close >= len(lines) or lines[close].strip() != "}" \
                or [a.strip() for a in body.group(2).split(",") if a.strip()] != param_names(hit.group(2)):
            continue

        start = number

        while start > 0 and re.fullmatch(r"\s*@[\w.]+\s*", lines[start - 1]):
            start -= 1

        drop.update(range(start, close + 1))
        keys[key] = [spot for spot in keys[key] if spot[0] != number]
        dropped.append(f"{number + 1}: {key[0]}{key[1]}(複数行の別名)")

    for number, line in enumerate(lines):
        if number in drop:
            continue

        if "OBFHELPER" in line:
            closed = []

            for hit in DECL.finditer(line):
                key = (hit.group(1), arg_types(hit.group(2)))
                end = closing(line, hit.end() - 1)

                if end is not None and len(keys.get(key, [])) >= 2:
                    closed.append((hit, key, end))

            # 同じ行に同じキーの 1 行の宣言が 2 つあるとき(`start() { this.start(); } public void start() {}`)は
            # 片方だけ消す。写したあとに自分を呼ぶ方が別名(元は難読化名の本体へ渡していた)。
            # どちらも呼ばなければ先の方(Paper は別名を前に置く)
            chosen = []

            for hit, key, end in closed:
                same = [one for one in closed if one[1] == key]

                if len(same) == 1:
                    chosen.append((hit, key, end))
                    continue

                calls = [one for one in same if re.search(r"\b" + re.escape(key[0]) + r"\s*\(",
                                                          line[one[0].end():one[2]])]
                pick = (calls or same)[0]

                if pick[0] is hit:
                    chosen.append((hit, key, end))

            for hit, key, end in reversed(chosen):
                dropped.append(f"{number + 1}: {key[0]}{key[1]}")
                # 型の文字の並びは空白も取るので、一致の頭はインデントの前になる。インデントは残す
                start = hit.start() + len(hit.group(0)) - len(hit.group(0).lstrip())
                rest = line[end + 1:]

                if not line[:start].strip():
                    rest = rest.lstrip(" ")

                line = line[:start] + rest
                keys[key] = [spot for spot in keys[key] if spot != (number, hit.start())]

        hit = FIELD_ALIAS.search(line)

        if hit:
            dropped.append(f"{number + 1}: {hit.group(2)} = this.{hit.group(2)}")
            line = line[:hit.start(1)] + line[hit.end(1):]

        # 1 行で閉じた別名のうしろに、行の中で閉じない宣言が続くもの。印の無い行もある
        # (PathNavigation の `calculateDestination(Entity) { ... }  public Path createPath(Entity entity, int distance) {`)
        hits = list(DECL.finditer(line))

        if len(hits) >= 2 and closing(line, hits[0].end() - 1) is not None \
                and closing(line, hits[-1].end() - 1) is None:
            indent = line[:len(line) - len(line.lstrip())]
            cut = hits[-1].start() + len(hits[-1].group(0)) - len(hits[-1].group(0).lstrip())
            dropped.append(f"{number + 1}: {hits[-1].group(1)} を次の行へ分けた")
            out.append(line[:cut].rstrip())
            line = indent + line[cut:]

        # 1 行で閉じた別名の行末に、次の行の宣言の注釈が付いているもの
        # (`getPathEntity() { return this.getPath(); } @Nullable // Paper - OBFHELPER` の次の行が getPath())
        trailing = re.search(r"\}\s*(@[\w.]+)\s*(//.*)?$", line)

        if trailing and hits and number + 1 < len(lines) and lines[number + 1].strip():
            dropped.append(f"{number + 1}: 行末の {trailing.group(1)} を次の行へ移した")
            line = line[:trailing.start(1)].rstrip() + (" " + trailing.group(2) if trailing.group(2) else "")
            nxt = lines[number + 1]
            lines[number + 1] = nxt[:len(nxt) - len(nxt.lstrip())] + trailing.group(1) + " " + nxt.lstrip()

        # 別名だけの行は、消すと印の注記だけが残る。行ごと落とす
        if re.fullmatch(r"\s*//\s*(Paper - )?OBFHELPER\s*", line):
            continue

        out.append(line)

    return out, dropped


def main():
    root = sys.argv[1]
    write = "--write" in sys.argv
    total = 0
    files = 0

    for top, _, names in os.walk(os.path.join(root, "net", "minecraft")):
        for name in names:
            if not name.endswith(".java"):
                continue

            path = os.path.join(top, name)
            text = io.open(path, encoding="utf-8", newline="").read()

            lines, dropped = fix(text.split("\n"))

            if not dropped:
                continue

            files += 1
            total += len(dropped)

            for one in dropped:
                print(f"  {os.path.relpath(path, root)}:{one}")

            if write:
                io.open(path, "w", encoding="utf-8", newline="").write("\n".join(lines))

    print(f"直した OBFHELPER: {total} 件 / {files} ファイル" + ("" if write else "(--write でまだ書いていない)"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
