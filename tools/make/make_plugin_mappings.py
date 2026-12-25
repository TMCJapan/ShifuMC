"""spigot 名 → mojang 名の対応表を作る(実行時にプラグインのバイトコードを写すための表)。

    python tools/make/make_plugin_mappings.py <Paper の置き場> <出力ファイル>

Spigot 向けにビルドしたプラグインのバイトコードは、クラスは Spigot の名前
(BuildData の bukkit-<バージョン>-cl.csrg)、フィールドとメソッドは難読化名(official)のままで書かれている
(1.18.2 の BuildData に members.csrg は無い)。Shifu は mojang 名で動く。
official をキーに、cl.csrg と paperweight の official-mojang+yarn.tiny を合わせて
spigot 名 → mojang 名の表にする。

読むもの:
  <Paper>/work/BuildData/info.json の classMappings          official → spigot(クラスだけ)
  <Paper>/.gradle/caches/paperweight/mappings/official-mojang+yarn.tiny  official → mojang
cl.csrg に無いクラスは official のまま(内部クラスは外側の名前から導く)。

1.17.1 以前は次も読む。
  info.json の memberMappings(members.csrg)  フィールドとメソッドの spigot 名。載っているものは
      プラグインのバイトコードも spigot 名で書かれている(載っていないものは official のまま)
  info.json の packageMappings(package.srg の `./ <package>`)  既定パッケージのクラスを
      その package に移す(1.16.5 以前。cl.csrg に無い難読化名のクラスもそこに入る)
  work/Spigot/Spigot-Server/pom.xml の relocation  Spigot はビルドするときに NMS をバージョン付きの
      package へ移す。1.16.5 は net/minecraft/(.+/)*(.*) を net/minecraft/server/v1_16_R3/$2 に
      (package を潰す)、1.15.2 以前は net.minecraft.server を net.minecraft.server.v1_15_R1 に。
      プラグインはその名前で書かれている。1.17.1 からは移さない

BuildData の .exclude にあるクラス(data ジェネレータ、gametest、package-info など)は
cl.csrg に無いので、spigot 側は既定パッケージの難読化名(`a`、`jh$1`)のまま残る。
Spigot はその .exclude のクラスを server jar から外すのでプラグインは呼べない。
一方、難読化したプラグインは既定パッケージに `a`、`b` を持つ。表に残すと
プラグイン自身の `a` を com/mojang/math/Constants に書き換えて NoClassDefFoundError に
なるので、所有クラスがパッケージに入っていない行と .exclude のクラスの行は書かない。

出力(tab 区切り。名前が同じものは書かない):
  c  <spigot クラス>  <mojang クラス>
  f  <spigot 所有クラス>  <spigot フィールド名>  <spigot 記述子>  <mojang フィールド名>
  m  <spigot 所有クラス>  <spigot メソッド名>  <spigot 記述子>  <mojang メソッド名>
記述子は spigot 名で書く(プラグインの呼び出し箇所と同じ形)。
読むのは dev.shifu.remap.PluginRemapper。

CRAFTBUKKIT_METHODS の行も足す。CraftBukkit が戻り値の型を変えた vanilla のメソッドで、
Shifu では同じ名前・同じ引数で型だけ違うメソッドを Java で宣言できないので、
patches/hand の別名へ向ける。記述子で引くので vanilla のメソッド(型が違う)の呼び出しは写らない。
"""
import glob
import json
import os
import re
import sys

CLASS_IN_DESC = re.compile(r"L([^;]+);")

# (mojang 所有クラス, CraftBukkit のメソッド名, mojang 記述子, patches/hand の名前)
# nextContainerCounter: vanilla は ()V、CraftBukkit は ()I に変えて番号を返す。
# InvSee++ の impl_1_18_2_R2 / impl_1_19_4_R3 が ()I のメソッドを呼び、NoSuchMethodError になっていた。
CRAFTBUKKIT_METHODS = [
    ("net/minecraft/server/level/ServerPlayer", "nextContainerCounter", "()I", "shifuNextContainerCounter"),
]


def read_tiny(path):
    """tiny v2(official が先頭)を {official クラス: (名前, {(フィールド名, 記述子): 名前}, {(メソッド名, 記述子): 名前})} に読む。"""
    classes = {}
    current = None
    with open(path, encoding="utf-8") as f:
        header = f.readline().rstrip("\n").split("\t")
        if header[0] != "tiny" or header[3] != "official":
            raise SystemExit(f"{path}: official を先頭に置いた tiny v2 ではない: {header}")
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if parts[0] == "c":
                current = parts[1]
                classes[current] = (parts[2] or parts[1], {}, {})
            elif parts[0] == "" and parts[1] == "f":
                classes[current][1][(parts[3], parts[2])] = parts[4] or parts[3]
            elif parts[0] == "" and parts[1] == "m":
                classes[current][2][(parts[3], parts[2])] = parts[4] or parts[3]
    return classes


def read_csrg(path):
    classes = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            official, spigot = line.split()
            classes[official] = spigot
    return classes


def read_members(path):
    """members.csrg を {(spigot 所有クラス, official 名, spigot 記述子 か None): spigot 名} に読む。
    フィールドの行は記述子を持たない(所有クラス 名前 spigot 名)。"""
    members = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.split()
            if len(parts) == 3:
                members[(parts[0], parts[1], None)] = parts[2]
            elif len(parts) == 4:
                members[(parts[0], parts[1], parts[2])] = parts[3]
    return members


def relocation(paper):
    """Spigot-Server の pom から NMS の移し方を読む。(種類, バージョンの package) か None。"""
    pom = os.path.join(paper, "work", "Spigot", "Spigot-Server", "pom.xml")
    if not os.path.isfile(pom):
        return None
    text = open(pom, encoding="utf-8").read()
    version = re.search(r"<minecraft_version>(\w+)</minecraft_version>", text)
    if not version:
        return None
    if "<pattern>net/minecraft/(.+/)*(.*)</pattern>" in text:
        return "flatten", "net/minecraft/server/v" + version.group(1) + "/"
    if re.search(r"<pattern>net\.minecraft\.server</pattern>", text):
        return "prefix", "net/minecraft/server/v" + version.group(1) + "/"
    return None


def main():
    paper, out = sys.argv[1], sys.argv[2]
    maps = os.path.join(paper, "work", "BuildData", "mappings")
    info_path = os.path.join(paper, "work", "BuildData", "info.json")
    info = json.load(open(info_path, encoding="utf-8")) if os.path.isfile(info_path) else {}
    if info.get("classMappings"):
        cl_path = os.path.join(maps, info["classMappings"])
    else:
        csrgs = glob.glob(os.path.join(maps, "bukkit-*-cl.csrg"))
        if len(csrgs) != 1:
            raise SystemExit(f"bukkit-*-cl.csrg が 1 つでない: {csrgs}")
        cl_path = csrgs[0]
    csrg = read_csrg(cl_path)
    members = {}
    if info.get("memberMappings") and os.path.isfile(os.path.join(maps, info["memberMappings"])):
        members = read_members(os.path.join(maps, info["memberMappings"]))
    package = None
    if info.get("packageMappings") and os.path.isfile(os.path.join(maps, info["packageMappings"])):
        for line in open(os.path.join(maps, info["packageMappings"]), encoding="utf-8"):
            parts = line.split()
            if len(parts) == 2 and parts[0] == "./":
                package = parts[1]
    excluded = set()
    for path in glob.glob(os.path.join(maps, "*.exclude")):
        excluded |= {l.strip() for l in open(path, encoding="utf-8") if l.strip() and not l.startswith("#")}
    reloc = relocation(paper)
    mojang = read_tiny(os.path.join(paper, ".gradle", "caches", "paperweight", "mappings", "official-mojang+yarn.tiny"))

    def raw_class(official):
        """BuildData の名前(移す前)。members.csrg の所有クラスと記述子はこの名前。"""
        if official in csrg:
            return csrg[official]
        if "$" in official:
            outer, inner = official.rsplit("$", 1)
            return raw_class(outer) + "$" + inner
        if package and "/" not in official and official not in excluded:
            return package + official
        return official

    def plugin_class(raw):
        """プラグインが見る名前(Spigot がビルドするときに移したあと)。"""
        if reloc and raw.startswith("net/minecraft/"):
            kind, prefix = reloc
            if kind == "flatten":
                return prefix + raw.rsplit("/", 1)[1]
            if raw.startswith("net/minecraft/server/"):
                return prefix + raw[len("net/minecraft/server/"):]
        return raw

    def raw_desc(desc):
        return CLASS_IN_DESC.sub(lambda m: "L" + raw_class(m.group(1)) + ";", desc)

    def plugin_desc(desc):
        return CLASS_IN_DESC.sub(lambda m: "L" + plugin_class(raw_class(m.group(1))) + ";", desc)

    lines = []
    counts = {"c": 0, "f": 0, "m": 0}
    skipped = 0
    for official, (mojang_name, fields, methods) in mojang.items():
        raw = raw_class(official)
        if "/" not in raw or official.split("$")[0] in excluded:
            skipped += 1
            continue
        spigot_name = plugin_class(raw)
        if spigot_name != mojang_name:
            lines.append(f"c\t{spigot_name}\t{mojang_name}")
            counts["c"] += 1
        for (name, desc), mapped in fields.items():
            spigot_member = members.get((raw, name, None), name)
            if spigot_member != mapped:
                lines.append(f"f\t{spigot_name}\t{spigot_member}\t{plugin_desc(desc)}\t{mapped}")
                counts["f"] += 1
        for (name, desc), mapped in methods.items():
            spigot_member = members.get((raw, name, raw_desc(desc)), name)
            if spigot_member != mapped:
                lines.append(f"m\t{spigot_name}\t{spigot_member}\t{plugin_desc(desc)}\t{mapped}")
                counts["m"] += 1

    to_spigot = {mojang_name: plugin_class(raw_class(official)) for official, (mojang_name, _, _) in mojang.items()}
    for owner, name, desc, mapped in CRAFTBUKKIT_METHODS:
        if owner not in to_spigot:
            continue
        spigot_desc_ = CLASS_IN_DESC.sub(lambda m: "L" + to_spigot.get(m.group(1), m.group(1)) + ";", desc)
        lines.append(f"m	{to_spigot[owner]}	{name}	{spigot_desc_}	{mapped}")
        counts["m"] += 1

    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print(f"{out}: {counts['c']} classes, {counts['f']} fields, {counts['m']} methods"
          f" ({skipped} classes outside a package skipped, {len(members)} spigot member names,"
          f" relocation {reloc[0] if reloc else 'none'})")


if __name__ == "__main__":
    main()
