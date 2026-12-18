# -*- coding: utf-8 -*-
"""Paper が NMS に足したメンバーを、宣言だけ取り出して `.add` に書き出す。

tools/rules/pretree.py が run(<Paper のソース>, <vanilla の木>, <出力先>, <required-members.txt>, <shim-skip>, <版>,
<moonrise>) を呼ぶ。

`make_shim.py` は `patches/sources` の hunk を読む。1.21.4 より前(classic)には
それが無く、作っても **CraftBukkit が触る 550 件は逆コンパイラの方言が違う**ので、
追加行と方言の差が混ざって取り出せない。

こちらは差分を見ない。vanilla と Paper のクラスを**それぞれ読んで、型の直下にある
宣言だけを並べ、Paper にしか無いものを取る**。方言の差は本体と局所変数の名前に
出るので、宣言の並びには効かない。

鍵は「名前 + 引数の型」。引数の名前と `final` は落とす(版で変わるため)。

`make_shim.py` と同じく、**要求されているメンバーだけを足す**。
Paper が持っている宣言は 2614 件あるが、アダプタ層が要るのはその一部。
全部足すと vanilla ではなく Paper の NMS になる。

**元の行は 1 行も取らない。** 取るのは宣言と、その宣言に属する本体だけ。

宣言は Paper が書いたままなので、**Paper の側にしか無い import も要る**
(`CraftInventoryView`、`HumanEntity` など)。塊の中に出てくる名前に絞って、
vanilla のファイルの import の並びに足す。import を足しても既にある行の意味は
変わらない。同じ名前が二重に入れば javac が弾くので、黙って挙動が変わることはない。
"""

import collections
import importlib.util
import io
import os
import re
import sys
import threading

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(os.path.dirname(HERE), "rules"))

import rulefile  # noqa: E402

# バージョンで変わる読み方。run が決める。ブランチごとに中身が違った make_classic_shim.py を
# 1 つにしたもの。1 つのプロセスで 1 つのバージョンずつ回す
MODE = {"keep_length": False, "blank_comments": False, "record": None, "moonrise": False}
spec = importlib.util.spec_from_file_location("ms", os.path.join(HERE, "make_shim.py"))
ms = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ms)
fs = ms.fs

# 宣言の行から名前を取る。make_shim が使っているものと同じ。
# 型引数で始まるメソッドの形(ms.GENERIC)は、祖先の宣言を読む側でも使う。
PATTERNS = (fs.DECL, fs.FIELD, fs.TYPE_NAME, fs.IFACE, fs.PLAIN_FIELD, ms.GENERIC)
# 型だけを残す。`final ItemStack stack` -> `ItemStack`
ARG = re.compile(r"^(.*?[\w\]>])\s+\w+$")


def tail(line):
    """1 行に並んだ 2 つめ以降の宣言。字下げを揃えて返す。

    区切りは波括弧の外の `;` だけ。中まで切ると
    `... byType = Maps.newHashMap(); public Map<...> getData() { return this.byType; }`
    のような「欄と読み出しを 1 行に並べた」書き方が壊れる。

    1.16.5 までは文字列の長さを保ったまま中身を空ける。`""` に縮めると、そこより後ろの `;` の位置が
    元の行とずれて、1.16.5 の Registry の `createRegistryKey("dimension"); public static ... getWorldRegistry() {`
    の 2 つめを途中から切っていた(宣言に見えず、写されなかった)。1.17 から後は `""` に縮める
    (ver/1.17〜ver/1.21.11 の make_classic_shim.py と同じ)。
    """
    if MODE["keep_length"]:
        text = fs.STRING.sub(lambda hit: hit.group(0)[0] + " " * (len(hit.group(0)) - 2) + hit.group(0)[-1], line)
    else:
        text = fs.STRING.sub('""', line)

    text = text.split("//")[0]
    lead = line[:len(line) - len(line.lstrip())]
    cuts = []
    depth = 0

    for at, char in enumerate(text):
        if char in "{([":
            depth += 1
        elif char in "})]":
            depth -= 1
        elif char == ";" and depth == 0:
            cuts.append(at)

    if not cuts:
        return []

    out = []
    bounds = cuts + [len(line)]

    for n, at in enumerate(cuts):
        piece = line[at + 1:bounds[n + 1] + 1].strip()
        piece = piece.split("//")[0].strip()

        if piece:
            out.append(lead + piece)

    return out


def deep(work, lines, rel):
    """`members` を呼ぶ。正規表現の再帰で落ちたら、広いスタックで読み直す。"""
    try:
        return work(lines)
    except RuntimeError as problem:
        print(f"  読み直す: {rel} ({problem})", file=sys.stderr)

    out = []

    def again():
        out.append(work(lines))

    # 大きすぎる値は環境が受け取らない(Windows で 256 MiB は ValueError)。
    # 通る大きさまで落とす。
    before = threading.stack_size()

    for size in (64 * 1024 * 1024, 16 * 1024 * 1024, 4 * 1024 * 1024):
        try:
            threading.stack_size(size)
            break
        except (ValueError, RuntimeError):
            continue

    worker = threading.Thread(target=again)
    worker.start()
    worker.join()
    threading.stack_size(before)

    if not out:
        raise RuntimeError(f"{rel} を読めなかった")

    return out[0]


def blank_block_comments(text):
    """`/* ... */` の中身を空ける(改行は残して行の番号を変えない)。

    Paper は使わなくなった上書きを注記で囲んで残している(1.16.5 の BlockPos.MutableBlockPos の
    `/* // Paper start - comment out useless overrides ... */`)。行を見るだけの宣言の読み取りは
    その中の `public void o(int i) {` も宣言として拾い、写すと vanilla に無い `super.o(i)` を呼んでいた。
    文字列の中の `/*` は見分けない(1.16.5 の Paper-Server の net/minecraft には無い)。
    """
    return re.sub(r"/\*.*?\*/", lambda m: re.sub(r"[^\n]", " ", m.group(0)), text, flags=re.S)


def members(lines):
    """(所有する型の名前, 鍵) -> 宣言の塊。型の直下にあるものだけ。

    3 つめに、そのファイルにある型の名前を返す。
    """
    bodies = fs.type_bodies(lines)
    out = {}
    order = []
    owners = set()

    for start, end, depth in bodies:
        owner = type_name(lines, start)
        owners.add(owner)
        number = start + 1

        while number <= end:
            line = lines[number]

            if ms.indent(line) != depth or not line.strip():
                number += 1
                continue

            name = None

            # 宣言が折り返していると 1 行では `;` `=` `(` `{` まで届かない。
            # 引数の途中で改行するもの(`..., List<? super T> into,` で終わる)もある。
            # `;` か `{` が出るまで繋いでから見る。
            joined = line.rstrip()

            for more in lines[number + 1:number + 8]:
                if ";" in joined or "{" in joined:
                    break

                joined += " " + more.strip()

            for probe in (line, joined):
                for pattern in PATTERNS:
                    hit = pattern.match(probe)

                    if hit:
                        name = hit.group(1)
                        break

                if name:
                    break

            if name is None:
                number += 1
                continue

            block = ms.capture(lines[number:], 0)

            if not block:
                number += 1
                continue

            # 1 行に複数あるときは、先頭の宣言もそこで切る。
            # 行ごと足すと 2 つめ以降と二重になる
            extras = tail(block[0]) if len(block) == 1 else []
            head = block

            if extras:
                cut = block[0].split(";")[0] + ";"
                head = [cut]

            key = (owner, ms.key_of(name, head))

            if key not in out:
                out[key] = (name, head)
                order.append(key)

            # **Paper は同じ行に宣言を並べる。** 差分を小さくするために
            # vanilla の宣言の後ろに足す
            # (`protected final ChunkPos chunkPos; public final long coordinateKey; ...`)。
            # 1 行 1 宣言で見ると、先頭の vanilla の宣言しか拾えない。
            if extras:
                for extra in extras:
                    hit = next((p.match(extra) for p in PATTERNS if p.match(extra)), None)

                    if not hit:
                        continue

                    more = (owner, ms.key_of(hit.group(1), [extra]))

                    if more not in out:
                        out[more] = (hit.group(1), [extra])
                        order.append(more)

            number += len(block)

    return out, order, owners


TYPE_HEAD = re.compile(r"\b(?:class|interface|enum|record|@interface)\s+([\w$]+)")


WORD = re.compile(r"[A-Za-z_$][\w$]*")


def qualify(blocks, name, full):
    """塊の中の単純名を完全修飾に置き換える。直前が `.` の語は触らない。"""
    where = re.compile(r"(?<![\w$.])" + re.escape(name) + r"(?![\w$])")

    return [(owner, member, [where.sub(full, line) for line in block])
            for owner, member, block in blocks]


def imports_for(old, new, blocks):
    """足す塊が使っていて、vanilla のファイルに無い import。

    宣言は Paper が書いたままなので、Paper の側にしか無い型がそのまま出てくる
    (`CraftInventoryView`、`HumanEntity` など)。

    **その単純名が vanilla のファイルに既にあるときは import しない。**
    `Player` は Paper のファイルでは `org.bukkit.entity.Player`、vanilla では
    `net.minecraft.world.entity.player.Player` を指す。import を足すと
    **既にある行の意味が変わる**(`reference to Player is ambiguous`)。
    そこは塊の側を完全修飾に直す。

    返すのは (足す import, 直した塊)。
    """
    have = {line.strip() for line in old if ms.IMPORT.match(line.strip())}
    body = "\n".join(line for line in old if not ms.IMPORT.match(line.strip()))
    known = set(WORD.findall(body)) | {text.rstrip(";").rsplit(".", 1)[-1] for text in have}
    used = set()

    for _, _, block in blocks:
        for line in block:
            used.update(WORD.findall(fs.STRING.sub('""', line).split("//")[0]))

    out = []

    for line in new:
        text = line.strip()

        if not ms.IMPORT.match(text) or text in have:
            continue

        # `import a.b.C; // Paper` の C。Paper は import に注記を付ける
        head = text.split("//")[0].strip().rstrip(";")
        name = head.rsplit(".", 1)[-1]

        if name not in used or name == "*":
            continue

        if name in known:
            blocks = qualify(blocks, name, head.split()[-1])
            continue

        if text not in out:
            out.append(text)

    return out, blocks


def imports_asked(old, new, rel, asked):
    """要求に出た単純名のうち、Paper のファイルが import していて vanilla のファイルに無いもの。

    規則が差し込む行は Paper の書き方のまま単純名を使うことがある(1.21.3 の LivingEntity の
    `EntityPotionEffectEvent`、`CraftEventFactory`)。宣言を足さないファイルでは imports_for が
    走らないので、要求(エラーの出たファイルの型が owner)から拾う。
    vanilla のファイルに同じ単純名が既にあれば足さない(意味が変わる。imports_for と同じ)。
    """
    me = rel.rsplit("/", 1)[-1][:-len(".java")]
    have = {line.strip() for line in old if ms.IMPORT.match(line.strip())}
    body = "\n".join(line for line in old if not ms.IMPORT.match(line.strip()))
    known = set(WORD.findall(body)) | {text.split("//")[0].strip().rstrip(";").rsplit(".", 1)[-1] for text in have}
    out = []

    for line in new:
        text = line.strip()

        if not ms.IMPORT.match(text) or text in have or text.startswith("import static"):
            continue

        name = text.split("//")[0].strip().rstrip(";").rsplit(".", 1)[-1]

        if me in asked.get(name, ()) and name not in known and text not in out:
            out.append(text)

    return out


OWNER = re.compile(r"^([\w$.<>()]+)\s+\(\d+\)$")
ENTRY = re.compile(r"^    (\w+)\s+([\w$]+)$")
EXTENDS = re.compile(r"\b(?:class|interface|enum|record)\s+[\w$]+(?:<[^{]*?>)?\s*"
                     r"(?:extends\s+([\w$.<>,\s]+?))?\s*(?:implements\s+([\w$.<>,\s]+?))?\s*\{")


def required_owners(path):
    """要素の名前 -> それを要求している型の名前。

    `make_shim.load_required` は型を捨てる(エラーに出る型は呼び出し側の静的な型で、
    宣言している型とは限らないため)。**classic の生成器は Paper のソース全体から
    宣言を拾うので、型を捨てると同じ名前の無関係な宣言まで足してしまう。**
    型は残して、継承をたどって照合する。
    """
    out = collections.defaultdict(set)
    owner = None

    for line in io.open(path, encoding="utf-8"):
        text = line.rstrip("\n")
        hit = OWNER.match(text)

        if hit:
            owner = hit.group(1)
            continue

        hit = ENTRY.match(text)

        if hit and owner:
            out[hit.group(2)].add(owner)

    return out


def abstract_names(path):
    """`abstract` として要求されている名前。

    「X is not abstract and does not override abstract method Y」は、
    **実装しているすべての型**に足して直る。どれか 1 つの型との継承関係で
    絞ると、他の実装が漏れる。
    """
    out = set()

    for line in io.open(path, encoding="utf-8"):
        hit = ENTRY.match(line.rstrip("\n"))

        if hit and hit.group(1) == "abstract":
            out.add(hit.group(2))

    return out


def ancestors(tree):
    """型の単純名 -> 自分と、その上にある型の単純名。"""
    head = {}

    for base, _, names in os.walk(tree):
        for name in names:
            if not name.endswith(".java"):
                continue

            text = io.open(os.path.join(base, name), encoding="utf-8",
                           errors="replace").read()
            match = EXTENDS.search(text)
            up = set()

            for part in (match.group(1), match.group(2)) if match else ():
                for one in (part or "").split(","):
                    one = one.split("<")[0].strip().rsplit(".", 1)[-1]

                    if one:
                        up.add(one)

            head[name[:-len(".java")]] = up

    def walk(name, seen):
        if name in seen:
            return seen

        seen.add(name)

        for up in head.get(name, ()):
            walk(up, seen)

        return seen

    return {name: walk(name, set()) for name in head}


MOONRISE_GONE = re.compile(r"ca\.spottedleaf\.moonrise\.(?:patches|paper)\.|moonrise\$|starlight\$")


ASSIGN = re.compile(r"^\s*this\.([\w$]+)\s*=[^=]")
# **final で初期化子が付いた欄**だけ。構築子で代入し直せないのはこれだけで、
# メソッドの中の局所変数を数えると足せる構築子まで弾く
INITIALISED = re.compile(r"^\s+(?:@[\w.]+\s+)*(?:(?:public|protected|private|static|transient|volatile)\s+)*final\s+[\w$<>\[\],.?@]+\s+([\w$]+)\s*=")


def buildable(block, old):
    """その構築子を足せるか。

    `AABB(double, ..., boolean)` のように多重定義を足すだけなら足せる。
    **vanilla が宣言のところで値を入れている欄に代入する構築子は足せない。**
    Paper が引数を足して中身を書き直した構築子がそれで、そのまま足すと
    `cannot assign a value to final variable` になる(1.20.6 の ServerLevel で 15 件)。
    そこは patches/hand の担当。
    """
    ready = {match.group(1) for line in old for match in [INITIALISED.match(line)] if match}

    return not any(match.group(1) in ready
                   for line in block for match in [ASSIGN.match(line)] if match)


def type_name(lines, start):
    """本体を開いている型の名前。"""
    head = start

    while head > 0 and not lines[head - 1].rstrip().endswith((";", "{", "}")):
        head -= 1

    match = TYPE_HEAD.search(" ".join(lines[head:start + 1]))

    return match.group(1) if match else "(supertype)"


def run(paper, tree, dest, required, skip, version, moonrise=False):
    """Paper にしか無い宣言のうち要求されたものを dest に .add で書き、足りない import を tree に足す。

    skip は足してはいけない (相対パス, 所有クラス, 名前) の集合(patches/shim-skip.txt のその
    バージョンの分)。moonrise は version.toml の moonrise。
    """
    old_only = version in rulefile.Range.parse("..1.16.5")
    MODE["keep_length"] = MODE["blank_comments"] = old_only
    MODE["record"] = "record" if old_only else "letter" if version in rulefile.Range.parse("1.17..1.18.2") else None
    MODE["moonrise"] = moonrise
    wanted = ms.load_required(required)
    asked = required_owners(required)
    everywhere = abstract_names(required)
    above = ancestors(tree)
    files = 0
    total = 0
    skipped = 0
    imports = 0
    dropped = []

    def paper_keys(at):
        """Paper がその相対パスのファイルに宣言しているものの鍵。"""
        return {mark for _, mark in ms.declared_in(paper, at)}

    for base, _, names in os.walk(tree):
        for name in sorted(names):
            if not name.endswith(".java"):
                continue

            rel = os.path.relpath(os.path.join(base, name), tree).replace(os.sep, "/")
            other = os.path.join(paper, rel.replace("/", os.sep))

            if not os.path.exists(other):
                continue

            old = io.open(os.path.join(base, name), encoding="utf-8", errors="replace").read().split("\n")
            new = io.open(other, encoding="utf-8", errors="replace").read()

            # 1.16.5 までだけ(ver/1.17 から後の make_classic_shim.py には無い)
            if MODE["blank_comments"]:
                new = blank_block_comments(new)

            new = new.split("\n")

            if old == new:
                continue

            # 正規表現の再帰が深くなりすぎるファイルがある。走るたびに変わるので、
            # スタックを広げた別スレッドで読み直す。
            #
            # **読めなかったファイルを飛ばしてはいけない。** 2026-09-09、MinecraftServer が
            # 飛ばされたまま先へ進み、shim が 21 メンバー足りない木で 204 件の
            # 「cannot find symbol」になった。原因が規則側に見えるので追いにくい。
            have, _, mine = deep(members, old, rel)
            theirs, order, _ = deep(members, new, rel)

            blocks = []

            for key in order:
                if key in have:
                    continue

                owner, _ = key
                member, block = theirs[key]

                # Paper が足した入れ子の型の中身。型ごと足すので、
                # 中の宣言を別に足すと外側の型に入って壊れる
                if owner not in mine:
                    continue

                if member not in wanted:
                    skipped += 1
                    continue

                # 要求している型か、その上にある型に足す。名前だけで見ると
                # 同じ名前の無関係な宣言まで足して、かえってエラーが増える
                # 型が分かっているものが 1 つでもあれば、それで絞る。
                # `(unqualified)`(型が読めなかったエラー)が混ざったときに
                # 絞りを外すと、同じ名前の宣言を全部足して 402 <-> 448 で振動する。
                #
                # ただし**要求元が NMS の型でないときは絞りに使えない**。
                # `CraftBlock` が `AABB` を要求していても、AABB は CraftBlock の
                # 上にはいない。木にある型だけを手掛かりにする。
                # 構築子は必ず自分の型に属するので、名前が型と同じなら通す。
                #
                # 照合は**両向き**。`CommandSource.getBukkitSender` が足りないという
                # エラーは、実装している `Entity` の側に足して直る。要求元が上にいる
                # ことも下にいることもある(1.20.6 で 145 件がこれだった)。
                who = set() if member in everywhere else {
                    one for one in asked.get(member, set()) if one in above}

                # 入れ子の型(BlockStateBase など)は木の索引に無い。
                # 継承をたどれないので、そこは絞らない
                if (member != owner and who and owner in above and not any(
                        owner in above[one] or one in above.get(owner, {owner}) for one in who)):
                    skipped += 1
                    continue

                # 中に文脈が要るもの(内部クラスなど)は塊で取れない。
                # 宣言だけを足しても意味が無いので飛ばす
                if not ms.sound(block):
                    continue

                if member == owner and not buildable(block, old):
                    continue

                if (rel, owner, member) in skip:
                    continue

                # paperweight 1.3(1.18.2)の Paper の木は record の中に、写し損ねた
                # 難読化名の欄と構築子(`private final SoundEffect small; public a(SoundEffect ...)`)を
                # 残している。record に欄は足せないし、そこの 1 文字の名前は本物ではない。
                # 1.16.5 までは record の外の 1 文字の名前は飛ばさない。1.16.5 の CraftBukkit は vanilla の
                # メソッドの多重定義を spigot の名前(難読化名)で足していて(Commands.a(CommandSourceStack, String,
                # String, boolean))、mojang の名前に写したあとも 1 文字のまま残る。
                # 1.17〜1.18.2 は 1 文字の名前を record の内外を問わず飛ばす。1.19 から後はこの絞りが無い
                # (ブランチの make_classic_shim.py がそうなっていた)
                if MODE["record"]:
                    _old_text = "\n".join(old) if isinstance(old, list) else old
                    _in_record = re.search(r"\brecord\s+" + re.escape(owner) + r"\b", _old_text)

                    if re.fullmatch(r"[a-z]", member) and (_in_record or MODE["record"] == "letter"):
                        continue

                    if _in_record and "{" not in "".join(block):
                        continue

                # moonrise を 1.21.4 の機能パッチ前の版に入れ替えた木(version.toml の moonrise)では、
                # 消した部分(patches 以下と starlight / moonrise$ の interface の実装)を使う宣言は足さない。
                # 1.21.4 の Paper はこれらを機能パッチに持ち、Shifu は当てずに組む
                if MODE["moonrise"] and MOONRISE_GONE.search(chr(10).join(block)):
                    continue

                # 祖先の vanilla の宣言を上書きするもの、vanilla の呼び出しが
                # 結び付き直す多重定義は足さない。プラグインが 0 個でも
                # vanilla の処理が変わる(make_shim.shadowing の見出しに 3 件)。
                mark = ms.key_of(member, block)
                why = (ms.shadowing(tree, rel, owner, mark, ms.annotated(block), paper_keys)
                       or ms.rebinding(tree, rel, owner, mark))

                if why:
                    dropped.append(f"{rel} {owner}.{mark}: {why}")
                    continue

                blocks.append((owner, member, ms.unfinal(block)))

            asked_imports = imports_asked(old, new, rel, asked)

            if not blocks:
                if asked_imports:
                    imports += len(asked_imports)
                    spot = ms.import_spot(old)
                    io.open(os.path.join(base, name), "w", encoding="utf-8", newline="\n").write(
                        "\n".join(old[:spot] + asked_imports + old[spot:]))
                continue

            files += 1
            total += len(blocks)
            adds, blocks = imports_for(old, new, blocks)
            adds += [one for one in asked_imports if one not in adds]
            imports += len(adds)

            if adds:
                spot = ms.import_spot(old)
                io.open(os.path.join(base, name), "w", encoding="utf-8", newline="\n").write(
                    "\n".join(old[:spot] + adds + old[spot:]))

            out = os.path.join(dest, rel.replace("/", os.sep)) + ".add"
            os.makedirs(os.path.dirname(out), exist_ok=True)
            body = ["// Paper のソースから宣言だけを取ったもの。追加のみで、元の行は触らない。"]

            for owner, member, block in blocks:
                body.append("")
                body.append(f"// {owner}.{member}")
                body.extend(block)

            io.open(out, "w", encoding="utf-8", newline="\n").write("\n".join(body) + "\n")

    # 何を外したかは出力に残らないので、その場で書き出す。
    # 外れたものをアダプタ層が要るなら patches/hand に自前で書く。
    for line in dropped:
        print(f"  上書きになるので置かない: {line}", file=sys.stderr)

    print(f"Paper にしか無い宣言: {total} 件 / {files} ファイル"
          f"(要求されていないので置かなかった分 {skipped} 件、足した import {imports} 件、"
          f"上書きになるので置かなかった分 {len(dropped)} 件)")
