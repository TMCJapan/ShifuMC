# -*- coding: utf-8 -*-
"""paperweight 1.2.0 が作った spigot → mojang の対応表に、1.16.5 以前の spigot のフィールドの名前を入れる。

    python tools/make/fix_spigot_fields.py <Paper のクローン>

paperweight 1.2.0 の generateSpigotMappings は、フィールドの spigot の名前に mojang の名前を入れる
(1.17 の Spigot はフィールドに mojang の名前を使う)。1.16.5 以前の Spigot の jar のフィールドは、
BuildData の members.csrg が名前を付けたものだけが spigot の名前で、残りは難読化名のまま
(SpecialSource の --auto-member LOGGER と TOKENS が付け直すものを除く)。CraftBukkit と Paper の
ソースもその名前で書いてある(Util.NIL_UUID は SystemUtils.b)。対応表に spigot の名前のフィールドが
無いので、remapSpigotSources(Mercury)はフィールドを付け直さずに通し、1.16.5 の Paper-Server に
難読化名のフィールドの参照が 400 件ほど残った。

ここでは generateSpigotMappings の 2 つの出力のフィールドを、spigot の jar と同じ名前で書き直す。

* official-spigot.tiny: 難読化名 → spigot の名前
* spigot-mojang+yarn.tiny: spigot の名前 → mojang の名前(フィールドを 1 つも持たないクラスの行も足す)

書き直したあとは generateSpigotMappings を飛ばして(-x generateSpigotMappings)回す。
下流の cleanupMappings から先は入力が変わったので回り直す。
読んだ位置: PaperMC/paperweight@v1.2.0 paperweight-lib/src/main/kotlin/tasks/GenerateSpigotMappings.kt
(SpigotMappingsMergerHandler.addLeftFieldMapping が spigot のフィールドを捨て、右の mojang のフィールドがそのまま入る)、
paperweight-lib/src/main/kotlin/tasks/SpigotRemapJar.kt(フィールドの mojang の対応を渡すのは 1.17 だけ)
"""

import io
import json
import os
import re
import sys

# SpecialSource の --auto-member TOKENS が付け直す名前。paperweight の extractFieldMappings と同じ
TOKENS = ("if", "do")


def read_tiny(path):
    """tiny v2 を (見出し, [(クラスの行, [フィールドの行の列]) ...], その他の行) に分ける。"""
    lines = io.open(path, encoding="utf-8").read().split("\n")
    header = lines[0]
    classes = []

    for line in lines[1:]:
        if not line:
            continue

        if line.startswith("c\t"):
            classes.append([line.split("\t"), []])
        else:
            classes[-1][1].append(line)

    return header, classes


def write_tiny(path, header, classes):
    out = [header]

    for cls, body in classes:
        out.append("\t".join(cls))
        out.extend(body)

    io.open(path, "w", encoding="utf-8", newline="\n").write("\n".join(out) + "\n")


def main():
    pw = os.path.abspath(sys.argv[1])
    cache = os.path.join(pw, ".gradle", "caches", "paperweight")
    maps = os.path.join(cache, "mappings")
    info = json.load(io.open(os.path.join(pw, "work", "BuildData", "info.json"), encoding="utf-8"))
    members = os.path.join(cache, "taskCache", "addAdditionalSpigotMappings.member.csrg")

    if not os.path.exists(members):
        members = os.path.join(pw, "work", "BuildData", "mappings", info["memberMappings"])

    # spigot のクラス名と難読化名のフィールド → spigot のフィールドの名前
    spigot_fields = {}

    for line in io.open(members, encoding="utf-8"):
        parts = line.split()

        if len(parts) == 3 and not line.startswith("#"):
            spigot_fields[(parts[0], parts[1])] = parts[2]

    loggers = set()

    for line in io.open(os.path.join(cache, "taskCache", "inspectVanillaJar-loggerFields.txt"), encoding="utf-8"):
        parts = line.split()

        if len(parts) == 2:
            loggers.add((parts[0], parts[1]))

    notch_spigot = os.path.join(maps, "official-spigot.tiny")
    header, classes = read_tiny(notch_spigot)
    to_spigot = {cls[1]: cls[2] for cls, _ in classes}

    def spigot_desc(desc):
        return re.sub(r"L([^;]+);", lambda m: "L" + to_spigot.get(m.group(1), m.group(1)) + ";", desc)

    def spigot_name(notch_class, notch):
        hit = spigot_fields.get((to_spigot.get(notch_class, notch_class), notch))

        if hit:
            return hit

        if (notch_class, notch) in loggers:
            return "LOGGER"

        if notch in TOKENS:
            return notch + "_"

        return notch

    # 難読化名 → mojang の名前(フィールドの型は難読化名で書いてある)
    _, mojang_classes = read_tiny(os.path.join(maps, "official-mojang+yarn.tiny"))
    mojang = {}

    for cls, body in mojang_classes:
        fields = mojang.setdefault(cls[1], {})

        for line in body:
            parts = line.split("\t")

            if len(parts) == 5 and parts[1] == "f":
                fields[(parts[3], parts[2])] = (parts[4], cls[2])

    changed = 0

    for cls, body in classes:
        for i, line in enumerate(body):
            parts = line.split("\t")

            if len(parts) == 5 and parts[1] == "f":
                name = spigot_name(cls[1], parts[3])

                if parts[4] != name:
                    parts[4] = name
                    body[i] = "\t".join(parts)
                    changed += 1

    write_tiny(notch_spigot, header, classes)
    print(f"official-spigot.tiny: フィールド {changed} 件を spigot の jar の名前にした")

    spigot_named = os.path.join(maps, "spigot-mojang+yarn.tiny")
    header, named = read_tiny(spigot_named)
    blocks = {cls[1]: (cls, body) for cls, body in named}
    added = 0

    for notch_class, fields in sorted(mojang.items()):
        if not fields:
            continue

        spigot_class = to_spigot.get(notch_class, notch_class)
        mojang_class = next(iter(fields.values()))[1]

        if spigot_class not in blocks:
            block = (["c", spigot_class, mojang_class], [])
            named.append(block)
            blocks[spigot_class] = block

        body = blocks[spigot_class][1]
        # 元のフィールドの行は spigot の名前に mojang の名前が入っているので、全部作り直す
        body[:] = [line for line in body if not line.startswith("\tf\t")]

        for (notch, desc), (name, _) in sorted(fields.items()):
            body.append("\t".join(["", "f", spigot_desc(desc), spigot_name(notch_class, notch), name]))
            added += 1

    write_tiny(spigot_named, header, named)
    print(f"spigot-mojang+yarn.tiny: フィールド {added} 件を spigot の jar の名前で書いた")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
