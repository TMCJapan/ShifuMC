# -*- coding: utf-8 -*-
"""paperweight の official-mojang+yarn.tiny(引数名は yarn)を parchment の JSON(1.1.0)の zip にする。

    python tools/make/yarn_to_parchment.py <official-mojang+yarn.tiny> <出力.zip>

tools/make/vanilla-tree.ps1 が呼ぶ。

codebook は引数名を parchment の形でしか読まず、引数名が無いと局所変数の名前付け(LvtNamer)も
飛ばす。1.18.2 のツリーは引数名が yarn、局所変数が codebook の形(_boolean、d1)なので、同じ形にする。
parchment の index も tiny v2 の p の番号も、局所変数表の番号(インスタンスメソッドは this が 0)。
"""

import io
import json
import re
import sys
import zipfile

DESC = re.compile(r"L([^;]+);")


def main():
    src, out = sys.argv[1:3]
    lines = io.open(src, encoding="utf-8").read().split("\n")
    header = lines[0].split("\t")

    if header[:3] != ["tiny", "2", "0"] or header[3:5] != ["official", "mojang+yarn"]:
        raise SystemExit(f"見出しが違う: {lines[0]}")

    # 1 周目: クラスの名前の表(記述子の書き換えに使う)
    classes = {}

    for line in lines[1:]:
        if line.startswith("c\t"):
            _, obf, named = line.split("\t")[:3]
            classes[obf] = named

    def remap(desc):
        return DESC.sub(lambda m: "L" + classes.get(m.group(1), m.group(1)) + ";", desc)

    out_classes = []
    cls = None
    method = None

    for line in lines[1:]:
        if not line.strip():
            continue

        depth = len(line) - len(line.lstrip("\t"))
        parts = line.strip("\t").split("\t")

        if depth == 0 and parts[0] == "c":
            cls = {"name": parts[2], "methods": []}
            out_classes.append(cls)
            method = None
        elif depth == 1 and parts[0] == "m":
            method = {"name": parts[3], "descriptor": remap(parts[1]), "parameters": []}
            cls["methods"].append(method)
        elif depth == 1:
            method = None
        elif depth == 2 and parts[0] == "p" and method is not None:
            name = parts[3] if len(parts) > 3 else ""

            if name:
                method["parameters"].append({"index": int(parts[1]), "name": name})

    for c in out_classes:
        c["methods"] = [m for m in c["methods"] if m["parameters"]]

    out_classes = [c for c in out_classes if c["methods"]]
    doc = {"version": "1.1.0", "classes": out_classes}

    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("parchment.json", json.dumps(doc))

    print(f"クラス {len(out_classes)}、メソッド {sum(len(c['methods']) for c in out_classes)}、"
          f"引数 {sum(len(m['parameters']) for c in out_classes for m in c['methods'])}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
