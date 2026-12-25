# -*- coding: utf-8 -*-
"""Mojang がサーバーの対応表を配っていないバージョン(1.14.3 以前)の対応表を、1.14.4 の公式の対応表から作る。

    python tools/make/borrow_mappings.py <バージョン> <サーバーの jar> <出力の proguard>

Mojang の公式の対応表は 1.14.4 から。1.14.3 以前のバージョンの manifest には downloads.server_mappings が無い。
Fabric の intermediary はバージョンをまたいで同じ要素に同じ名前を付けるので、それを軸に 1.14.4 の名前を写す。

    そのバージョンの難読化名 -> intermediary -> 1.14.4 の難読化名 -> 1.14.4 の Mojang の名前

1.14.4 に無い要素(1.14.3 のサーバーの jar でクラス 1、メンバー 62)は intermediary の名前のままにする。
起動側(shifu-bootstrap の Namespace)も同じ入力から同じ決め方で作るので、名前が食い違わない。

出力は手元の写し(paperweight の downloadMappings の代わり)にだけ使い、配らない。
Mojang の対応表は「完全なまま再配布してはならない」とされている。

記述子はそのバージョンの intermediary の記述子から作る。1.14.4 で引数の型が変わったメソッドでも、
そのバージョンの jar のメソッドに当たる。

intermediary は上書きしたメソッドを宣言したクラスにしか書かない(tiny-remapper が継承をたどる前提)。
Mojang の対応表は上書きした側にも 1 行ずつ書き、paperweight と逆コンパイルの写しは継承をたどらない。
そのままだと Level.getSharedSpawnPos のような上書きが難読化名(o_)で残るので、jar のクラスの継承を読んで、
上書きしたメソッドにも先祖と同じ名前の行を足す。起動側(Borrow.java)は tiny-remapper が継承をたどるので足さない。
"""

import io
import json
import os
import re
import struct
import sys
import tomllib
import urllib.request
import zipfile

BASE = "1.14.4"
MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
INTERMEDIARY = "https://maven.fabricmc.net/net/fabricmc/intermediary/{0}/intermediary-{0}-v2.jar"

PRIMITIVES = {"V": "void", "Z": "boolean", "B": "byte", "C": "char", "S": "short",
              "I": "int", "J": "long", "F": "float", "D": "double"}
DESCRIPTORS = {name: code for code, name in PRIMITIVES.items()}


def fetch(url):
    with urllib.request.urlopen(url) as r:
        return r.read()


def server_mappings_url(version):
    manifest = json.loads(fetch(MANIFEST))

    for entry in manifest["versions"]:
        if entry["id"] == version:
            return json.loads(fetch(entry["url"]))["downloads"]["server_mappings"]["url"]

    raise SystemExit(f"Mojang のバージョン一覧に {version} が無い")


def read_intermediary(version):
    """{難読化のクラス: (intermediary のクラス, {(種類, 難読化の記述子, 難読化名): intermediary の名前})}"""
    with zipfile.ZipFile(io.BytesIO(fetch(INTERMEDIARY.format(version)))) as z:
        lines = z.read("mappings/mappings.tiny").decode("utf-8").split("\n")

    assert lines[0].split("\t")[3:5] == ["official", "intermediary"], lines[0]
    classes = {}
    members = None

    for line in lines[1:]:
        parts = line.rstrip("\r").split("\t")

        if parts[0] == "c":
            members = {}
            classes[parts[1]] = (parts[2], members)
        elif len(parts) > 4 and parts[0] == "" and parts[1] in ("f", "m"):
            members[(parts[1], parts[2], parts[3])] = parts[4]

    return classes


def java_type(name, classes):
    """Java の型の書き方(proguard)を記述子にする。classes は名前 -> 難読化名。"""
    dims = 0

    while name.endswith("[]"):
        name, dims = name[:-2], dims + 1

    if name in DESCRIPTORS:
        return "[" * dims + DESCRIPTORS[name]

    return "[" * dims + "L" + classes.get(name, name).replace(".", "/") + ";"


def read_class(data):
    """class ファイルの (名前, 親, interface, [(名前, 記述子, access)])。メソッドだけを読む。"""
    count = struct.unpack(">H", data[8:10])[0]
    pool, i, k = [None] * count, 10, 1

    while k < count:
        tag, i = data[i], i + 1

        if tag == 1:
            n = struct.unpack(">H", data[i:i + 2])[0]
            pool[k], i = data[i + 2:i + 2 + n].decode("utf-8", "replace"), i + 2 + n
        elif tag == 7:
            pool[k], i = struct.unpack(">H", data[i:i + 2])[0], i + 2
        elif tag in (5, 6):
            i, k = i + 8, k + 1
        else:
            i += {3: 4, 4: 4, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}[tag]

        k += 1

    def class_at(index):
        return pool[pool[index]] if index else None

    this, parent, n = struct.unpack(">HHH", data[i + 2:i + 8])
    i += 8
    interfaces = [class_at(struct.unpack(">H", data[i + 2 * j:i + 2 * j + 2])[0]) for j in range(n)]
    i += 2 * n
    members = []

    for _ in range(2):
        n, i = struct.unpack(">H", data[i:i + 2])[0], i + 2
        members = []

        for _ in range(n):
            access, name, desc, attrs = struct.unpack(">HHHH", data[i:i + 8])
            i += 8

            for _ in range(attrs):
                i += 6 + struct.unpack(">I", data[i + 2:i + 6])[0]

            members.append((pool[name], pool[desc], access))

    return class_at(this), class_at(parent), interfaces, members


def read_hierarchy(jar):
    """{クラス: (親, interface, {(名前, 記述子): access})}"""
    out = {}

    with zipfile.ZipFile(jar) as z:
        for entry in z.namelist():
            if entry.endswith(".class"):
                name, parent, interfaces, methods = read_class(z.read(entry))
                out[name] = (parent, interfaces, {(m, d): a for m, d, a in methods})

    return out


# 総称の上書き(Comparable.compareTo など)の本体は難読化名になり、元の名前は synthetic の橋渡し(compareTo(Object))に
# だけ残る。intermediary はその本体を 1.14.4 で別のものになった要素と結ぶことがある(1.14.1 の TickNextTickData の
# compareTo の本体 a は、1.14.4 の lambda$createTimeComparator$0 と同じ intermediary)。借りた名前のままだと
# 逆コンパイルしたツリーで compareTo が無くなり、Comparable を実装していないことになる
WORD = re.compile(r"^[a-z][a-zA-Z]{3,}$")


def arity(desc):
    i, n = 1, 0

    while desc[i] != ")":
        while desc[i] == "[":
            i += 1

        i = desc.index(";", i) + 1 if desc[i] == "L" else i + 1
        n += 1

    return n


def returns(desc):
    kind = desc[desc.index(")") + 1]
    return "L" if kind in "L[" else kind


def bridges(hierarchy):
    """{クラス: {(本体の難読化名, 記述子): 橋渡しの名前}}。

    名前の付いた synthetic の橋渡しがあり、同じ名前の本体が無く、引数の数と戻り値の種類が同じ難読化名の本体が
    1 つだけのとき、その本体に橋渡しの名前を付ける。"""
    out = {}

    for obf, (_, _, methods) in hierarchy.items():
        real = {name for (name, _), access in methods.items() if not access & 0x1000}

        for (name, desc), access in methods.items():
            if not access & 0x1000 or not WORD.match(name) or name.startswith(("lambda", "access")) or name in real:
                continue

            found = [(n, d) for (n, d), a in methods.items() if not a & 0x1000 and not WORD.match(n)
                     and not n.startswith("<") and arity(d) == arity(desc) and returns(d) == returns(desc)]

            if len(found) == 1:
                out.setdefault(obf, {})[found[0]] = name

    return out


def read_proguard(text):
    """{Mojang の名前のクラス: (難読化のクラス, [(種類, 名前, 型, 引数, 難読化名)])}"""
    classes = {}
    members = None

    for line in text.split("\n"):
        line = line.rstrip("\r")

        if not line or line.startswith("#"):
            continue

        if not line.startswith(" "):
            named, obf = line.rstrip(":").split(" -> ")
            members = []
            classes[named] = (obf, members)
            continue

        left, obf = line.strip().split(" -> ")
        left = left.rsplit(":", 1)[-1] if left[:1].isdigit() else left
        kind_type, name = left.split(" ", 1)

        if "(" in name:
            name, args = name[:-1].split("(")
            members.append(("m", name, kind_type, [a for a in args.split(",") if a], obf))
        else:
            members.append(("f", name, kind_type, None, obf))

    return classes


def base_names(base_text, base_intermediary):
    """intermediary の名前 -> 1.14.4 の Mojang の名前(クラスとメンバー)"""
    proguard = read_proguard(base_text)
    to_obf = {named: obf for named, (obf, _) in proguard.items()}
    cls_names, member_names = {}, {}

    for named, (obf, members) in proguard.items():
        obf = obf.replace(".", "/")
        hit = base_intermediary.get(obf)

        if not hit:
            continue

        inter_cls, inter_members = hit
        cls_names[inter_cls] = named.replace(".", "/")

        for kind, name, typ, args, obf_name in members:
            if kind == "m":
                desc = "(" + "".join(java_type(a, to_obf) for a in args) + ")" + java_type(typ, to_obf)
            else:
                desc = java_type(typ, to_obf)

            inter = inter_members.get((kind, desc, obf_name))

            # 難読化されていない名前(<init>、toString、Runnable.run など)は intermediary に無い
            if inter:
                member_names[inter] = name

    return cls_names, member_names


def compose(target_intermediary, cls_names, member_names, only=None, hierarchy=None, use_bridges=False):
    """そのバージョンの難読化名 -> 名前 の proguard の行。1.14.4 に無いものは intermediary の名前。

    1.14.4 に無い入れ子のクラスは、外側の名前の下に intermediary の短い名前で置く
    (外側と別の package に出すと、入れ子の関係が崩れる)。
    """
    named = {}

    def class_name(obf):
        if obf not in named:
            inter = target_intermediary[obf][0]

            if inter in cls_names:
                named[obf] = cls_names[inter]
            elif "$" in obf and obf.rsplit("$", 1)[0] in target_intermediary:
                named[obf] = class_name(obf.rsplit("$", 1)[0]) + "$" + inter.rsplit("$", 1)[1]
            else:
                named[obf] = inter

        return named[obf]

    for obf in target_intermediary:
        class_name(obf)

    def to_java(desc, i=0):
        dims = 0

        while desc[i] == "[":
            dims, i = dims + 1, i + 1

        if desc[i] == "L":
            j = desc.index(";", i)
            name = desc[i + 1:j]
            return named.get(name, name).replace("/", ".") + "[]" * dims, j + 1

        return PRIMITIVES[desc[i]] + "[]" * dims, i + 1

    def member_name(inter_name):
        return member_names.get(inter_name, inter_name)

    # クラスごとの、intermediary が書いているメソッド (難読化名, 記述子) -> 名前
    methods = {obf: {(name, desc): member_name(inter_name) for (kind, desc, name), inter_name in members.items()
                     if kind == "m"}
               for obf, (_, members) in target_intermediary.items()}
    renamed = bridges(hierarchy) if hierarchy is not None and use_bridges else {}

    for obf, names in renamed.items():
        for key, name in names.items():
            if key in methods.get(obf, {}):
                methods[obf][key] = name

    def inherited(obf, key):
        """先祖のうち、key のメソッドに名前を付けているもの(private と static は上書きされない)。

        intermediary はクライアントとサーバーを合わせた jar から作るので、サーバーの jar では消された
        先祖のメソッド(1.14.4 の LevelAccessor.o_)にも名前が付いている。jar に無い先祖のメソッドも引く。
        """
        seen, queue = set(), list(hierarchy[obf][:1]) + list(hierarchy[obf][1])

        while queue:
            up = queue.pop(0)

            if up is None or up in seen:
                continue

            seen.add(up)
            access = hierarchy[up][2].get(key) if up in hierarchy else None

            if key in methods.get(up, {}) and (access is None or not access & 0x000A):
                return methods[up][key]

            # サーバーの jar から丸ごと消された先祖(1.14.4 の ItemSupplier)は、その先をたどれない
            if up not in hierarchy:
                continue

            queue += [hierarchy[up][0]] + list(hierarchy[up][1])

        return None

    out, borrowed, fallback, overrides = [], 0, 0, 0

    for obf, (inter, members) in sorted(target_intermediary.items()):
        if only is not None and obf not in only:
            continue

        out.append(f"{named[obf].replace('/', '.')} -> {obf.replace('/', '.')}:")
        lines = []

        for (kind, desc, name), inter_name in sorted(members.items()):
            if inter_name in member_names:
                borrowed += 1
            else:
                fallback += 1

            lines.append((kind, desc, name, renamed.get(obf, {}).get((name, desc)) if kind == "m" and (name, desc)
                          in renamed.get(obf, {}) else member_name(inter_name)))

        if hierarchy is not None and obf in hierarchy:
            for (name, desc), access in sorted(hierarchy[obf][2].items()):
                if name.startswith("<") or access & 0x000A or (name, desc) in methods.get(obf, {}):
                    continue

                up = inherited(obf, (name, desc))

                if up is not None:
                    lines.append(("m", desc, name, up))
                    overrides += 1

        for kind, desc, name, member in lines:
            if kind == "f":
                out.append(f"    {to_java(desc)[0]} {member} -> {name}")
                continue

            args, i = [], 1

            while desc[i] != ")":
                arg, i = to_java(desc, i)
                args.append(arg)

            out.append(f"    {to_java(desc, i + 1)[0]} {member}({','.join(args)}) -> {name}")

    return out, borrowed, fallback, overrides


def main():
    version, jar, dest = sys.argv[1:4]

    with zipfile.ZipFile(jar) as z:
        only = {n[:-len(".class")] for n in z.namelist() if n.endswith(".class")}

    cls_names, member_names = base_names(fetch(server_mappings_url(BASE)).decode("utf-8"), read_intermediary(BASE))
    # 橋渡しの名前を本体に付けるのは version.toml の borrow_bridges のバージョンだけ(1.14 と 1.14.1)
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "versions", version, "version.toml"),
              "rb") as handle:
        use_bridges = tomllib.load(handle).get("borrow_bridges", False)

    lines, borrowed, fallback, overrides = compose(read_intermediary(version), cls_names, member_names, only,
                                                   read_hierarchy(jar), use_bridges)
    header = [f"# Shifu: {version} の対応表。{BASE} の Mojang の対応表を intermediary で写したもの(tools/borrow_mappings.py)。",
              f"# {BASE} に無い要素は intermediary の名前。配らない。"]
    io.open(dest, "w", encoding="utf-8", newline="\n").write("\n".join(header + lines) + "\n")
    print(f"{version} の対応表: クラス {sum(1 for l in lines if not l.startswith(' '))}、"
          f"{BASE} の名前のメンバー {borrowed}、intermediary の名前のまま {fallback}、上書きに足した行 {overrides}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
