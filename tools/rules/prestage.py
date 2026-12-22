"""前の段(access、narrow、shim、hand)を lock で当てる。

当てる順は closure.sh と同じで access -> narrow -> shim -> hand。照合する木は、vanilla の基点に
add_new_files と make_shim(classic は make_classic_shim と、その出力を当てたもの)まで済ませた木
(tools/rules/pretree.py の base)。各段は前の段を当てた後の木で照合する。lock は versions/<バージョン>/pretree.lock。

access(書式 C)の照合と書き換えは tools/widen_access.py と同じ。宣言の行をまず字下げ込みで探し、
無ければ前後の空白と final を落として探す。見つかった数が count(既定 1)と違えば止める。
narrow(書式 B)は tools/patch_adapter.py と同じ(anchors.apply_replace_stage)。

shim と hand(書式 D)の当て方は tools/apply_shim_adds.py と同じ。塊を目印の型の本体の閉じ括弧の
直前に入れる。shim は hand に同じ (ファイル, 名前) の塊があるものと、access が広げる名前(line: の規則)を
足さない(譲る)。どちらの段も、型の直下に同じ名前と引数の型の宣言が既にあれば足さない。

lock には、規則・塊ごとに照合先のファイル、そのファイルの段の前の中身の sha1 と、access は当たった行、
shim と hand は入れた閉じ括弧の行か、入れなかった理由(yield = 譲った、exists = 既にある、
no-body = 型の本体が無い、no-file = ファイルが無い)を書く。apply は同じ照合をやり直し、lock と
一つでも違えば止める。

hand の「読んだ位置」のコメントは .add から外して versions/<バージョン>/sources.lock に置いてある。
読むときに塊の元の位置へ戻す(戻した行は木に入る。.add に書いてあったときと同じ)。
"""

import hashlib
import os
import re
import sys

import anchors
import rulefile

sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "shim"))

import make_shim as ms  # noqa: E402

fs = ms.fs
STAGES = ("access", "narrow", "shim", "hand")
ADDS = ("shim", "hand")
# lock で宣言の行を書く見出し。規則の line: は lock の line:(行番号)と重なるので名前を変える
LOCK_HEAD = {"line": "widen", "unfinal": "unfinal"}
SKIPS = ("yield", "exists", "no-body", "no-file")
HEADER = """\
# Shifu pretree.lock {version}
# tools/shifu.py resolve {version} が書く。手で直さない。
# 規則・塊ごとに、照合先のファイル、そのファイルの段を当てる前の中身の sha1(改行を LF にそろえた中身)。
# access と narrow は当たった行(1 始まり)と、照合した宣言の行(widen / unfinal)か replace。
# shim と hand は、入れた閉じ括弧の行(at)か、入れなかった理由(skip: yield は譲った、exists は既にある、
# no-body は型の本体が無い、no-file はファイルが無い)。
# 照合した木: access は make_shim まで当てた木(tools/rules/pretree.py の base)、narrow は access の後、
# shim は narrow の後、hand は shim の後。
"""


def sha1_of(text):
    return hashlib.sha1(text.encode("utf-8")).hexdigest()


# 書式 C ---------------------------------------------------------------------------------------

NARROW = re.compile(r"^(\s*)(private|protected)(\s)")
PUBLIC = re.compile(r"^\s*public\s")
# 修飾子を足してよいのは宣言の行だけ。文の途中に public は書けない。
DECL_TAIL = re.compile(r"[;{]\s*$")
# 引数や局所変数の final は逆コンパイラのバージョンで付いたり付かなかったりする。照合のときだけ落とす。
FINAL = re.compile(r"\bfinal\b\s*")
DECLARATION = re.compile(r"^\s*(?:public\s+|protected\s+|private\s+)?(?:abstract\s+|final\s+|static\s+)*"
                         r"(?:class|record|enum|interface)\s.*\{\s*$")


def locate(lines, text):
    """宣言の行の行番号(0 始まり)。まず完全一致で探し、無ければ final を落として探す。"""
    hits = [number for number, line in enumerate(lines) if line.rstrip() == text]

    if hits:
        return hits

    want = FINAL.sub("", text.strip())

    return [number for number, line in enumerate(lines) if FINAL.sub("", line.strip()) == want]


def widen(lines, rule, hits):
    """hits の行を広げる(implements は interface を足す)。合わなければ LookupError。"""
    text = rule.anchor[0]

    if rule.before:
        number = hits[0]
        line = lines[number].rstrip()

        if not DECLARATION.match(line):
            raise LookupError(f"型の宣言ではない: {text.strip()}")

        head = line[:-1].rstrip()

        if re.search(r"\binterface\b", head.split("(")[0]):
            joint = ", " if " extends " in head else " extends "
        else:
            joint = ", " if " implements " in head else " implements "

        lines[number] = head + joint + rule.before[0].strip() + " {"
        return

    for number in hits:
        if rule.head == "unfinal":
            if not re.search(r"\bfinal\s+", lines[number]):
                raise LookupError(f"final が無い: {text.strip()}")

            lines[number] = re.sub(r"\bfinal\s+", "", lines[number], count=1)

            if PUBLIC.match(lines[number]):
                continue

        if NARROW.match(lines[number]):
            lines[number] = NARROW.sub(r"\1public\3", lines[number], count=1)
            continue

        # 修飾子が無い(同じパッケージからしか見えない)宣言。アダプタ層は別のパッケージなので届かない
        line = lines[number]
        body = line.lstrip()

        if PUBLIC.match(line):
            raise LookupError(f"もう public になっている: {text.strip()}")

        if not DECL_TAIL.search(line):
            raise LookupError(f"宣言の行ではない: {text.strip()}")

        lines[number] = line[:len(line) - len(body)] + "public " + body


ACCESS_NAME = re.compile(r"[\w$]+(?=\s*[;=(])")


def widened(selected):
    """access で可視性を広げる要素の (対象, 名前)。line: の規則だけ(apply_shim_adds.widened と同じ)。"""
    found = set()

    for rule in selected:
        if rule.head != "line":
            continue

        hit = ACCESS_NAME.search(rule.anchor[0].strip())

        if hit:
            found.add((rule.target, hit.group(0)))

    return found


# 書式 D ---------------------------------------------------------------------------------------


def existing(lines, body, name):
    """その型の直下に既にある、その名前の宣言の鍵(make_shim.key_of と同じ名前 + 引数の型)。"""
    start, end, depth = body
    out = set()

    for number in range(start, end + 1):
        line = lines[number]

        if ms.indent(line) != depth or not line.strip():
            continue

        for pattern in (fs.DECL, fs.FIELD, fs.TYPE_NAME, fs.IFACE, fs.PLAIN_FIELD):
            match = pattern.match(line)

            if match and match.group(1) == name:
                out.add(ms.key_of(name, lines[number:number + 4]))
                break

    return out


NAMED = re.compile(r"\b(?:class|interface|enum|record|@interface)\s+([\w$]+)")


def named_as(lines, body, owner):
    """その本体を開いている型の名前が owner か。前の行から続く宣言は最後の宣言を見る。"""
    head = body[0]

    while head > 0 and not lines[head - 1].rstrip().endswith((";", "{", "}")):
        head -= 1

    found = NAMED.findall(" ".join(lines[head:body[0] + 1]))

    return bool(found) and found[-1] == owner


def body_for(lines, owner, old=False):
    """その所有クラスの本体。名前で探し、無ければ語で探し、それも無ければ一番外側。old は名前で探さない。"""
    bodies = fs.type_bodies(lines)

    for body in bodies if not old else ():
        if named_as(lines, body, owner):
            return body

    for body in bodies:
        if ms.is_type(lines, body, (owner,)):
            return body

    outer = [b for b in bodies if b[2] == 1]

    return outer[0] if outer else None


def inserted(block):
    """木に入れる行。目印の代わりの 2 行と、初期化子の無い final を外した塊。"""
    lines = ["", f"    // Shifu - {block.name}"] + block.lines

    return [line for text in lines for line in ms.unfinal([text])]


# 26.1.1 から 26.3 のブランチの apply_shim_adds.py は古い形のまま。所有クラスの本体を名前で探さず、
# 既にあるかを、塊の宣言の行(初期化子の無い final を外した形も)がファイルのどこかにあるかで見る
OLD_ADDS = rulefile.Range.parse("26.1.1..26.3")


def place_adds(lines, blocks, yields, old=False):
    """塊ごとの (入れる閉じ括弧の行 0 始まり, 入れない理由) と、入れた後の行。理由が None なら入れる。

    old は OLD_ADDS のバージョンの見方。
    """
    out = []
    inserts = {}

    for block in blocks:
        if (block.target, block.name) in yields:
            out.append((None, "yield"))
            continue

        body = body_for(lines, block.owner, old)

        if body is None:
            out.append((None, "no-body"))
            continue

        full = ["", f"    // Shifu - {block.name}"] + block.lines
        head = next((text.strip() for text in full
                     if text.strip() and not text.strip().startswith("//")
                     and not text.strip().startswith("@")), None)

        if old:
            heads = {head, ms.unfinal([head])[0].strip()} if head else set()

            if heads and any(text.strip() in heads for text in lines):
                out.append((None, "exists"))
                continue
        elif head and ms.key_of(block.name, full) in existing(lines, body, block.name):
            out.append((None, "exists"))
            continue

        inserts.setdefault(body[1], []).extend(inserted(block))
        out.append((body[1], None))

    merged = []

    for number, line in enumerate(lines):
        merged.extend(inserts.get(number, []))
        merged.append(line)

    return out, merged


def apply_adds(tree, groups, yields):
    """lock を使わずに書式 D を当てる(make_classic_shim の出力を当てるときに使う)。groups は [(対象, 塊の並び)]。"""
    for target, blocks in groups:
        path = os.path.join(tree, target.replace("/", os.sep))

        if not os.path.exists(path):
            print(f"{target}: 元のファイルが無い", file=sys.stderr)
            continue

        with open(path, encoding="utf-8") as handle:
            lines = handle.read().split("\n")

        places, merged = place_adds(lines, blocks, yields)

        if any(at is not None for at, _ in places):
            with open(path, "w", encoding="utf-8", newline="\n") as handle:
                handle.write("\n".join(merged))


# 規則を読む -----------------------------------------------------------------------------------


def walk(root, suffix):
    """root の下のファイル(patches からの相対パス, 中身)。並びは os.walk の名前順。"""
    out = []

    if not os.path.isdir(root):
        return out

    for base, dirs, files in os.walk(root):
        dirs.sort()

        for name in sorted(files):
            if name.endswith(suffix):
                path = os.path.join(base, name)

                with open(path, encoding="utf-8") as handle:
                    out.append((os.path.relpath(path, os.path.dirname(root)).replace(os.sep, "/"), handle.read()))

    return out


def load_rules(patches):
    """{段: 規則か塊の並び}。access と narrow は rulefile.Rule、shim と hand は rulefile.Block。"""
    out = {}

    for stage in ("access", "narrow"):
        out[stage] = [rule for source, text in walk(os.path.join(patches, stage), ".rules")
                      for rule in rulefile.parse(text, source)]

    for stage in ADDS:
        out[stage] = [block for source, text in walk(os.path.join(patches, stage), ".add")
                      for block in rulefile.parse_add(text, source)]

    return out


class Source:
    """sources.lock の 1 件。塊の本体の at 行目(コメントを外した本体で 0 始まり)の前に text を戻す。"""

    def __init__(self, id, at, reads, text):
        self.id = id
        self.at = at
        # 「<commit> <Paper の作業場からのパス>[:<行>]」の並び
        self.reads = reads
        self.text = text


SOURCES_HEADER = """\
# Shifu sources.lock {version}
# patches/hand の塊と、Java のソース(src/event など)の塊に書いてあった「読んだ位置」のコメント。[塊の id] ごとに、
# コメントを外した本体の何行目(0 始まり)の前にあったか(at)、読んだもの(read: <commit> <Paper の作業場からの
# パス>[:<行>])、元のコメントの行(text)。塊を読むときに text を at の位置へ戻す(hand は tools/rules/prestage.py、
# Java のソースは tools/rules/srctree.py)。
# commit はコメントに書いてあった commit。HEAD としか書いていないものは、移したときの作業場の HEAD
# (vanilla の木は基点 commit)。ほかのバージョンの作業場で確かめたものは、後ろに @<そのバージョン>。
"""


def format_sources(version, sources):
    out = [SOURCES_HEADER.format(version=version)]
    last = None

    for one in sources:
        if one.id != last:
            if last is not None:
                out.append("")

            out.append(f"[{one.id}]")
            last = one.id

        out.append(f"at: {one.at}")
        out.extend(f"read: {read}" for read in one.reads)
        out.append("text:")
        out.extend("    " + line for line in one.text)

    return "\n".join(out) + "\n"


def parse_sources(text, where="sources.lock"):
    sources = []
    current = None
    body = None

    for number, line in enumerate(text.split("\n"), 1):
        if body is not None and line.startswith("    "):
            body.append(line[4:])
            continue

        body = None

        if not line or line.startswith("#"):
            continue

        if line.startswith("[") and line.endswith("]"):
            current = line[1:-1]
            continue

        key, _, value = line.partition(":")
        value = value.strip()

        if current is None:
            raise ValueError(f"{where}:{number}: [塊の id] の前に欄がある")

        if key == "at":
            sources.append(Source(current, int(value), [], []))
        elif key == "read" and sources and sources[-1].id == current:
            sources[-1].reads.append(value)
        elif key == "text" and sources and sources[-1].id == current:
            body = sources[-1].text
        else:
            raise ValueError(f"{where}:{number}: 読めない行 {line!r}")

    return sources


def restore(blocks, sources):
    """sources.lock のコメントを塊の本体に戻す。戻し先の塊が無い、at が本体の外なら ValueError。"""
    by_id = {block.id: block for block in blocks}
    shifted = {}

    for one in sources:
        block = by_id.get(one.id)

        if block is None:
            raise ValueError(f"sources.lock の {one.id} に当たる塊が無い")

        offset = shifted.get(one.id, 0)

        if not 0 <= one.at <= len(block.lines) - offset:
            raise ValueError(f"sources.lock の {one.id} の at {one.at} が本体の外")

        block.lines[one.at + offset:one.at + offset] = one.text
        shifted[one.id] = offset + len(one.text)


def sources_path(version_dir):
    return os.path.join(version_dir, "sources.lock")


def selected(rules, version, sources=()):
    """version で当てる {段: 並び}。access と narrow は Selected、shim と hand は塊(hand はコメントを戻したもの)。"""
    out = {}

    for stage in ("access", "narrow"):
        out[stage] = [rule.select(version) for rule in rules[stage] if rule.applies(version)]

    for stage in ADDS:
        blocks = []

        for block in rules[stage]:
            if block.covers(version):
                copy = rulefile.Block(block.source, block.owner, block.name, block.range, block.where)
                copy.index = block.index
                copy.lines = list(block.lines)
                blocks.append(copy)

        out[stage] = blocks

    restore(out["hand"], sources)
    out["version"] = version

    return out


def yields_for(chosen):
    """shim が譲る (対象, 名前)。hand の塊と access の line: の規則。"""
    return {(block.target, block.name) for block in chosen["hand"]} | widened(chosen["access"])


# 段を当てる -----------------------------------------------------------------------------------


class Entry:
    def __init__(self, id, target, sha1=None, lines=(), text=(), head=None, at=None, skip=None, bind=None):
        self.id = id
        self.target = target
        self.sha1 = sha1
        self.lines = list(lines)
        self.text = list(text)
        self.head = head
        self.at = at
        self.skip = skip
        self.bind = bind or {}

    def key(self):
        return (self.id, self.target, self.sha1, tuple(self.lines), tuple(self.text), self.head, self.at, self.skip,
                tuple(sorted(self.bind.items())))


def groups_by_target(items, target=lambda one: one.target):
    out = {}

    for one in items:
        out.setdefault(target(one), []).append(one)

    return out


def run_access(tree, rules, found):
    """access を木に当て、found に Entry を足す。止まれば LookupError。"""
    for target, group in sorted(groups_by_target(rules).items()):
        text = tree.get(target)
        sha1 = sha1_of(text)
        lines = text.split("\n")

        for rule in group:
            hits = locate(lines, rule.anchor[0])
            want = 1 if rule.before else rule.count

            if len(hits) != want:
                raise LookupError(f"{rule.id}: {target} で {len(hits)} 件見つかった"
                                  + (f"({want} 件のはず)" if want != 1 else "") + f": {rule.anchor[0].strip()}")

            try:
                widen(lines, rule, hits)
            except LookupError as problem:
                raise LookupError(f"{rule.id}: {target}: {problem}")

            found.append(Entry(rule.id, target, sha1, [n + 1 for n in hits], rule.anchor, LOCK_HEAD[rule.head]))

        tree.text[target] = "\n".join(lines)


def run_narrow(tree, rules, found, resolving, entries, lenient=False):
    """narrow(書式 B)を当てる。anchors の照合をそのまま使う。

    lenient なら当たらない規則を飛ばす(closure の途中の回。shim が写す本体がまだ無い規則がある)。
    """
    by_id = {}

    if resolving:
        pending = list(rules)

        while pending:
            done, problems = anchors.apply_replace_stage(tree, pending, by_id, resolving=True)

            if problems and not lenient:
                raise LookupError(problems[0])

            # 止まったファイルは書き換わっていないので、止まった規則を除いて当て直す
            stopped = {problem.split(": ", 1)[0] for problem in problems}
            pending = [rule for rule in pending if rule.target not in done and rule.id not in stopped]

            for rule in pending:
                by_id.pop(rule.id, None)

        rules = [rule for rule in rules if rule.id in by_id]
    else:
        by_id = {e.id: anchors.Entry(e.id, e.target, e.sha1, e.lines, e.bind, e.text, "replace")
                 for e in entries if e.head == "replace"}
        anchors.apply_replace_stage(tree, rules, by_id)

    for rule in rules:
        one = by_id[rule.id]
        found.append(Entry(one.id, one.target, one.sha1, one.lines, one.anchor, "replace", bind=one.bind))


def run_adds(tree, blocks, yields, found, old=False):
    """shim か hand を当てる。ファイルの並びは塊の並び順(ファイルごとに別々に当たる)。"""
    for target, group in groups_by_target(blocks).items():
        try:
            text = tree.get(target)
        except LookupError:
            found.extend(Entry(block.id, target, skip="no-file") for block in group)
            continue

        sha1 = sha1_of(text)
        places, merged = place_adds(text.split("\n"), group, yields, old)

        for block, (at, why) in zip(group, places):
            found.append(Entry(block.id, target, sha1, at=None if at is None else at + 1, skip=why))

        if any(at is not None for at, _ in places):
            tree.text[target] = "\n".join(merged)


def run(root, chosen, entries=None, lenient=False):
    """前の段を当てる。entries(lock)を渡すと lock と照合する。(Entry の並び, 書き換えたファイルの名前)。

    lock と違えば LookupError。
    """
    tree = anchors.Tree(root)
    found = []
    yields = yields_for(chosen)
    run_access(tree, chosen["access"], found)
    run_narrow(tree, chosen["narrow"], found, entries is None, entries or [], lenient)
    old = chosen["version"] in OLD_ADDS
    run_adds(tree, chosen["shim"], yields, found, old)
    run_adds(tree, chosen["hand"], set(), found, old)

    if entries is not None:
        want = {entry.id: entry for entry in entries}
        got = {entry.id: entry for entry in found}

        for id in list(want) + list(got):
            if id not in got:
                raise LookupError(f"{id}: lock にあって規則に無い(resolve し直す)")

            if id not in want:
                raise LookupError(f"{id}: lock に無い(resolve し直す)")

            if want[id].key() != got[id].key():
                raise LookupError(f"{id}: lock と違う(resolve し直す): {describe(want[id])} -> {describe(got[id])}")

    return found, tree


def describe(entry):
    if entry.skip:
        return f"{entry.target} skip {entry.skip}"

    where = f"at {entry.at}" if entry.at else f"line {entry.lines}"

    return f"{entry.target} {(entry.sha1 or '')[:12]} {where}"


def write(tree):
    """run で書き換えた中身を木に書く。書いたファイルの数。"""
    for target, text in tree.text.items():
        with open(tree.path(target), "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)

    return len(tree.text)


def format_lock(version, entries):
    out = [HEADER.format(version=version)]

    for entry in entries:
        out.append(f"[{entry.id}]")
        out.append(f"file: {entry.target}")

        if entry.sha1:
            out.append(f"sha1: {entry.sha1}")

        if entry.lines:
            out.append("line: " + " ".join(str(n) for n in entry.lines))

        if entry.bind:
            out.append("bind: " + " ".join(f"{k}={v}" for k, v in entry.bind.items()))

        if entry.at is not None:
            out.append(f"at: {entry.at}")

        if entry.skip:
            out.append(f"skip: {entry.skip}")

        if entry.head:
            out.append(f"{entry.head}:")
            out.extend("    " + line if line else "" for line in entry.text)

        out.append("")

    return "\n".join(out)


def parse_lock(text):
    entries = []
    entry = None
    body = None

    for number, line in enumerate(text.split("\n"), 1):
        if body is not None and (line.startswith("    ") or not line):
            body.append(line[4:])
            continue

        body = None

        if not line or line.startswith("#"):
            continue

        if line.startswith("[") and line.endswith("]"):
            entry = Entry(line[1:-1], None)
            entries.append(entry)
            continue

        key, _, value = line.partition(":")
        value = value.strip()

        if entry is None:
            raise ValueError(f"pretree.lock:{number}: [id] の前に欄がある")

        if key == "file":
            entry.target = value
        elif key == "sha1":
            entry.sha1 = value
        elif key == "line":
            entry.lines = [int(n) for n in value.split()]
        elif key == "bind":
            entry.bind = dict(pair.split("=", 1) for pair in value.split())
        elif key == "at":
            entry.at = int(value)
        elif key == "skip":
            if value not in SKIPS:
                raise ValueError(f"pretree.lock:{number}: 知らない skip {value!r}")

            entry.skip = value
        elif key in ("widen", "unfinal", "replace"):
            entry.head = key
            body = entry.text
        else:
            raise ValueError(f"pretree.lock:{number}: 知らない欄 {key!r}")

    for entry in entries:
        rulefile.trim(entry.text)

    return entries
