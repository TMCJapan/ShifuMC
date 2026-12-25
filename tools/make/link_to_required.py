"""LinkCheck の出力(公式に戻したクラスに無いフィールド・メソッド)を required-members.txt の項目にする。

    python tools/make/link_to_required.py <link-missing.txt> <required-members.txt> <vanilla のツリー>

tools/make/closure.sh が、Shifu が触ったファイルだけをコンパイルするバージョン(tools/shifu.py env の TOUCHED_ONLY)で
コンパイルが通ったあとに呼ぶ。触っていないクラスは Paper のソースでコンパイルして公式のバイトコードに戻すので、
Paper がそのクラスに足したメンバーを別のクラスが参照していると、compile は通るのに実行時に
NoSuchFieldError / NoSuchMethodError になる(1.16.5 の Advancement.bukkit を PlayerAdvancements.award が読む)。
要求に足すと、次の周で shim が Paper の宣言を vanilla のツリーに写し、そのクラスは触った側に回る。

LinkCheck は 1 行 1 件 `<持ち主> <名前> <記述子> <参照元> <missing|access>` を出す。
required-members.txt と同じキー(持ち主の単純名、フィールドは variable、メソッドは method、
コンストラクタは型の名前)で、まだ無いものを末尾に足す。
vanilla のツリーに無い型(authlib や DataFixerUpper など)は shim が写せないので足さない。
名前だけの要求は同じ名前の宣言を全部足す(tools/shim/make_classic_shim.py の required_owners)ので、
ツリーの外の型の名前を入れると関係の無い型に宣言が増える。
access(宣言はあって見えないだけのもの)は数だけ出す。可視性は patches/access で広げる。
足した数を最後の行に数だけで出す。
"""

import io
import os
import re
import sys

OWNER = re.compile(r"^([\w$.<>()]+)\s+\(\d+\)$")
ENTRY = re.compile(r"^    (\w+)\s+([\w$]+)$")


def load(path):
    """(持ち主の単純名, 種別, 名前) の集合。"""
    have = set()
    owner = None

    if not os.path.isfile(path):
        return have

    for line in io.open(path, encoding="utf-8"):
        text = line.rstrip("\n")
        hit = OWNER.match(text)

        if hit:
            owner = hit.group(1)
            continue

        hit = ENTRY.match(text)

        if hit and owner is not None:
            have.add((owner, hit.group(1), hit.group(2)))

    return have


def main():
    missing, required, tree = sys.argv[1:4]
    have = load(required)
    owners = {}
    order = []
    access = 0

    for line in io.open(missing, encoding="utf-8"):
        parts = line.split()

        if len(parts) < 5:
            continue

        owner, name, desc, kind = parts[0], parts[1], parts[2], parts[4]

        if kind == "access":
            access += 1
            continue

        if not os.path.isfile(os.path.join(tree, owner.split("$")[0] + ".java")):
            continue

        simple = owner.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
        entry = ("method" if desc.startswith("(") else "variable", simple if name == "<init>" else name)

        if (simple,) + entry in have:
            continue

        if simple not in owners:
            owners[simple] = []
            order.append(simple)

        if entry not in owners[simple]:
            owners[simple].append(entry)

    added = sum(len(entries) for entries in owners.values())

    if added:
        with io.open(required, "a", encoding="utf-8", newline="\n") as out:
            out.write("\n# LinkCheck から(公式に戻したクラスに無いもの)\n")

            for owner in order:
                entries = owners[owner]
                out.write(f"\n{owner}  ({len(entries)})\n")

                for kind, name in sorted(entries, key=lambda one: (one[1], one[0])):
                    out.write(f"    {kind:<9} {name}\n")

    if access:
        print(f"見えないだけのもの: {access} 件(patches/access で広げる)")

    print(added)


if __name__ == "__main__":
    main()
