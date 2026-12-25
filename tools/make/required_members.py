"""アダプタ層が vanilla の NMS に要求しているものを列挙する。

素の vanilla に対して `org.bukkit.craftbukkit.*` をコンパイルすると、
足りないものが全部エラーとして出る。それを NMS のクラスごとにまとめる。
これが自前で埋める作業リストになる。

    python tools/make/required_members.py <vanilla-gap.txt> > <required-members.txt>
"""

import os
import re
import sys

WHERE = re.compile(r"^(?:minecraft|main)[\\/]java[\\/](.+?\.java):(\d+): error:")
SYMBOL = re.compile(r"^\s*symbol:\s+(class|method|variable) ([\w$]+)")
LOCATION = re.compile(r"^\s*location: (?:class|interface|variable \w+ of type|record component \w+ of type|@?interface) ([\w.<>]+)")
MEMBER = re.compile(r"(?:method|constructor) ([\w$]+) in (?:class|interface|record|enum) ([\w.]+(?:<[^>]*>)?) cannot be applied")
ACCESS = re.compile(r"([\w$]+) has (?:private|protected) access in ([\w.]+)")
# 総称メソッドは `<T>getEntitiesByClass(` の形で出る。型引数を飛ばす
ABSTRACT = re.compile(r"does not override abstract method (?:<[^>]+>\s*)?(\w+)\(")
# `@Override` の付いたメソッドが上の型に無い。javac は名前を出さないので、エラーの位置から下のソースを読む
# (1.19.3 の FlatLevelSource.createState。CraftBukkit が引数を足したメソッドの上書き)
NO_SUPER = "error: method does not override or implement a method from a supertype"
DECLARED = re.compile(r"^\s*(?:(?:public|protected|private|static|final|synchronized|default)\s+)*"
                      r"(?:<[^>]+>\s*)?[\w.$<>\[\], ?]+\s+(\w+)\s*\(")
# 引数違いは 2 つの形で出る。片方だけ見ていると、Paper が足した多重定義
# (disconnect(Component, Cause) など)が要求に入らない。
NO_METHOD = re.compile(r"no suitable (?:method|constructor) found for ([\w$]+)\(")
# `cannot infer type arguments for PalettedContainer<>` はコンストラクタの引数違い
INFER = re.compile(r"cannot infer type arguments for ([\w$]+)<>")
# `location: record component value of type T` の T は型変数。javac は続けて
# `T extends Recipe<?> declared in record RecipeHolder` と書くので、上限の型に読み替える。
# 型変数のままだとツリーに無い名前になって、要求元の型が分からなくなる。
BOUND = re.compile(r"^\s+([A-Z]\w*) extends ([\w.$]+)[\w.<>,?$ ]* declared in ")


def bound_of(lines, number, name):
    """型変数なら、その直後の `where` が書いている上限の型。そうでなければそのまま。

    型変数の名前はエラーごとに違うので、そのエラーの後ろだけを見る。
    ファイル全体で 1 つの辞書にすると、別のエラーの T で上書きされる。
    """
    if not re.fullmatch(r"[A-Z]\w?", name):
        return name

    for line in lines[number:number + 8]:
        hit = BOUND.match(line)

        if hit and hit.group(1) == name:
            return hit.group(2)

    return name


STRING = re.compile(r'"(?:\\.|[^"\\])*"')
# 無名クラスの始まり(`new Container() {`)
ANONYMOUS = re.compile(r"\bnew\s+([\w.]+)\s*(?:<[^{]*>)?\s*\([^{]*\)\s*\{\s*$")


def enclosing_anonymous(source, number):
    """`@Override` の行(1 から数える)を囲む型が無名クラスなら、その親の型の単純名。そうでなければ None。

    上へ波括弧を数え、閉じていない `{` の行を囲みの始まりとみる。文字列と行末の注釈の中の括弧は数えない
    """
    depth = 0

    for line in reversed(source[:number - 1]):
        code = STRING.sub('""', line).split("//")[0]
        depth += code.count("}") - code.count("{")

        if depth < 0:
            hit = ANONYMOUS.search(code)
            return hit.group(1).rsplit(".", 1)[-1] if hit else None

    return None


def overridden(adapter, where, number):
    """エラーの位置(`@Override` の行)から下で、最初に宣言されているメソッドの名前と、それを持つべき型。

    型はエラーの出たファイルの型にする(生成器が継承をたどって上の型に足す)。`(supertype)` の abstract にすると、
    同じ名前の宣言をツリーのすべての型に足してしまう(1.19.3 で inactiveTick が FireworkRocketEntity にまで入り、
    rule のアンカーが増えた)。無名クラスの中なら、その親の型にする。外の型にすると、shim が外の型に足して
    @Override が上書きにならないまま残り、止まった(1.14 の LecternBlockEntity.bookAccess の getContents。
    親の Container に Paper が足したもの)
    """
    try:
        with open(os.path.join(adapter, where), encoding="utf-8", errors="replace") as handle:
            source = handle.read().split("\n")
    except OSError:
        return None

    for line in source[number:number + 4]:
        hit = DECLARED.match(line)

        if hit:
            owner = enclosing_anonymous(source, number) or where.rsplit("/", 1)[-1][:-len(".java")]
            return owner, hit.group(1)

    return None


def main():
    lines = open(sys.argv[1], encoding="utf-8", errors="replace").read().split("\n")
    # 3 つめの引数はコンパイルしたソースの置き場(tools/make/closure.sh の ADAPTER)
    adapter = sys.argv[3] if len(sys.argv) > 3 else None
    wanted = {}
    where = None

    def add(owner, kind, name):
        owner = owner.split("<")[0]
        wanted.setdefault(owner, {}).setdefault((kind, name), set()).add(where)

    for number, line in enumerate(lines):
        spot = WHERE.match(line)

        if spot:
            where = spot.group(1).replace("\\", "/")

            if adapter and NO_SUPER in line:
                found = overridden(adapter, where, int(spot.group(2)))

                if found:
                    add(found[0], "method", found[1])

        for name, owner in MEMBER.findall(line):
            add(owner, "method", name)

        for name in NO_METHOD.findall(line):
            add("(unqualified)", "method", name)

        for name in INFER.findall(line):
            add(name, "method", name)

        for name, owner in ACCESS.findall(line):
            add(owner, "access", name)

        for name in ABSTRACT.findall(line):
            add("(supertype)", "abstract", name)

        match = SYMBOL.match(line)

        if not match or number + 1 >= len(lines):
            continue

        place = LOCATION.match(lines[number + 1])

        if place:
            add(bound_of(lines, number, place.group(1)), match.group(1), match.group(2))
        elif where:
            # javac が location を出さないことがある(`this.player` のような
            # 自分の型の要素)。そのときはエラーの出たファイルの型を owner にする。
            # `(unqualified)` にすると、その名前を要求している型が分からなくなり、
            # 生成器が「無関係な型の同名の宣言」と区別できない。
            add(where.rsplit("/", 1)[-1][:-len(".java")], match.group(1), match.group(2))
        else:
            add("(unqualified)", match.group(1), match.group(2))

    total = sum(len(members) for members in wanted.values())
    print(f"# アダプタ層が vanilla NMS に要求しているもの: {total} 件 / {len(wanted)} クラス")
    print("# 種別 method=引数違い variable=フィールドかメソッド class=型 access=可視性")
    print()

    for owner in sorted(wanted, key=lambda o: (-len(wanted[o]), o)):
        members = wanted[owner]
        print(f"{owner}  ({len(members)})")

        for kind, name in sorted(members):
            print(f"    {kind:9} {name}")

        print()


if __name__ == "__main__":
    main()
