"""anchor をバージョンごとの木で照合して lock に書き(resolve)、lock を使って規則を当てる(apply)。

当てる段は closure.sh と同じ順で adapter -> anon -> wire -> events -> decompile -> expr。
adapter は Paper の src/main/java(アダプタ層の木)に、ほかは vanilla の木に当てる。各段の anchor は、
前の段を当てた後の木で照合する。resolve も apply も同じ関数で段を当てるので、lock の sha1 と行番号は
apply がその段で見るファイルの中身と一致する。

書式 A(anon、wire、events)の照合は tools/apply_events.py と同じ。行の前後の空白を落として比べ、
count 個(既定 1)に定まらなければ止める。差し込みの字下げと `// Shifu - <label>` の行も同じ。

書式 B(adapter、decompile、expr)の照合と書き換えは tools/patch_adapter.py と同じ。replace が 1 行なら
行の一部として照合し(当たった行の数を count と比べる)、with も 1 行以下なら行の中の文字を置き換える。
それ以外は行の並びで照合し、行ごと差し替える。同じファイルの規則は並び順に 1 つずつ当てるので、
後の規則は前の規則を当てた後の中身で照合する。
"""

import hashlib
import os
import re

import rulefile

# (段, 差し込みの印の言葉)。印の言葉は書式 A だけ。書式 B の段は None
STAGES = (("adapter", None), ("anon", "無名クラスへの追加"), ("wire", "配線"), ("events", "イベント発火"),
          ("decompile", None), ("expr", None))
# アダプタ層の木に当てる段
ADAPTER = "adapter"
HEADER = """\
# Shifu anchors.lock {version}
# tools/shifu.py resolve {version} が書く。手で直さない。
# 規則ごとに、照合先のファイル、anchor(書式 B は replace)の先頭の行番号(1 始まり、count が 2 以上なら全部)、
# placeholder に入った名前、名前を入れた anchor / replace、照合先ファイルの sha1(改行を LF にそろえた中身)。
# 照合した木: adapter は Paper の src/main/java(HEAD)。anon は書式 A の前の段まで当てた木、wire は anon の後、
# events は wire の後、decompile は events の後、expr は decompile の後。
# sha1 はその段を当てる前の中身。書式 B の行番号は、同じファイルで前に並ぶ規則を当てた後の中身での位置。
"""


def load_rules(patches):
    """段ごとの規則の並び。並びは apply_events.py の os.walk と同じ(ファイル名順、下のフォルダは後)。"""
    out = {}

    for stage, _ in STAGES:
        rules = []
        root = os.path.join(patches, stage)

        for base, dirs, files in os.walk(root):
            dirs.sort()

            for name in sorted(files):
                if not name.endswith(".rules"):
                    continue

                path = os.path.join(base, name)
                source = os.path.relpath(path, patches).replace(os.sep, "/")

                with open(path, encoding="utf-8") as handle:
                    rules.extend(rulefile.parse(handle.read(), source))

        out[stage] = rules

    return out


class Entry:
    """lock の 1 件。書式 B では anchor に replace が入り、head が replace。"""

    def __init__(self, id, target, sha1, lines, bind, anchor, head="anchor"):
        self.id = id
        self.target = target
        self.sha1 = sha1
        self.lines = lines
        self.bind = bind
        self.anchor = anchor
        self.head = head


def sha1_of(text):
    return hashlib.sha1(text.encode("utf-8")).hexdigest()


def compile_line(line, names, partial=False):
    """anchor の 1 行。placeholder が無ければ None、あれば (正規表現, 名前の並び)。

    partial は行の一部として探すとき。placeholder には識別子の全体だけが入る。
    """
    text = line.strip()
    group = "(" + rulefile.IDENT + ")"

    if partial:
        group = r"(?<![\w$])" + group + r"(?![\w$])"

    marks = []

    for name in names:
        for match in rulefile.placeholder(name).finditer(text):
            marks.append((match.start(), match.end(), name))

    if not marks:
        return None

    marks.sort()
    pattern = ""
    order = []
    at = 0

    for start, end, name in marks:
        pattern += re.escape(text[at:start]) + group
        order.append(name)
        at = end

    pattern += re.escape(text[at:])

    return re.compile(pattern), order


def match_anchor(lines, anchor, names, count):
    """placeholder 込みの anchor を照合する。(先頭の行番号 0 始まりの並び, bind)。

    0 か所、count と違う数、同じ placeholder に別々の名前が入る、のどれかで LookupError。
    """
    stripped = [line.strip() for line in lines]
    want = [compile_line(line, names) or line.strip() for line in anchor]
    hits = []
    bind = None

    for start in range(len(stripped) - len(want) + 1):
        got = {}
        clash = None

        for offset, one in enumerate(want):
            line = stripped[start + offset]

            if isinstance(one, str):
                if line != one:
                    break

                continue

            pattern, order = one
            match = pattern.fullmatch(line)

            if not match:
                break

            for name, value in zip(order, match.groups()):
                if got.setdefault(name, value) != value:
                    clash = (name, got[name], value)
        else:
            if clash:
                raise LookupError(f"{start + 1} 行目で ${clash[0]} に {clash[1]} と {clash[2]} が入る")

            if bind is not None and got != bind:
                raise LookupError(f"当たった場所ごとに placeholder の名前が違う: {bind} と {got}")

            bind = got
            hits.append(start)

    if not hits:
        raise LookupError("0 か所")

    if len(hits) != count:
        raise LookupError(f"{len(hits)} か所にある({count} か所のはず)")

    return hits, bind


def find_exact(lines, anchor, count):
    """apply_events.find_all と同じ厳密な照合。先頭の行番号(0 始まり)の並び。"""
    want = [text.strip() for text in anchor]
    hits = []

    for start in range(len(lines) - len(want) + 1):
        if [text.strip() for text in lines[start:start + len(want)]] == want:
            hits.append(start)

    if not hits:
        raise LookupError("見つからない")

    if len(hits) != count:
        raise LookupError(f"{len(hits)} 箇所にある" + (f"({count} 箇所のはず)" if count != 1 else ""))

    return hits


STRING = re.compile(r'"(?:[^"\\]|\\.)*"' + r"|'(?:[^'\\]|\\.)*'")


def brace_delta(lines):
    """差し込む行の中括弧の差(26.2 の apply_events.py と同じ)。囲む形の片方だけが当たると 0 にならない。"""
    total = 0

    for line in lines:
        text = STRING.sub('""', line).split("//")[0]
        total += text.count("{") - text.count("}")

    return total


def pad_of(line):
    return " " * (len(line) - len(line.lstrip()))


class Tree:
    """木のファイルを読み、書き換えた中身を持つ。"""

    def __init__(self, root):
        self.root = root
        self.text = {}

    def path(self, target):
        return os.path.join(self.root, target.replace("/", os.sep))

    def get(self, target):
        if target not in self.text:
            path = self.path(target)

            if not os.path.isfile(path):
                raise LookupError(f"{target}: このファイルが無い")

            with open(path, encoding="utf-8") as handle:
                self.text[target] = handle.read()

        return self.text[target]


def find_replace(lines, old):
    """patch_adapter.find と同じ。1 行なら部分一致、複数行なら行の並び。当たった行(0 始まり)の並び。"""
    if len(old) == 1:
        needle = old[0].strip()

        return [number for number, line in enumerate(lines) if needle in line]

    want = [text.strip() for text in old]

    return [number for number in range(len(lines) - len(want) + 1)
            if [line.strip() for line in lines[number:number + len(want)]] == want]


def replace_at(lines, old, new, hits):
    """patch_adapter.apply の書き換えと同じ。新しい行の並びを返す。"""
    lines = list(lines)

    if len(old) == 1 and len(new) <= 1:
        needle = old[0].strip()
        replacement = new[0].strip() if new else ""

        for number in hits:
            lines[number] = lines[number].replace(needle, replacement)

        return lines

    # 空行があると base は 0 になる(patch_adapter.py と同じ)
    base = min(len(text) - len(text.lstrip()) for text in new) if new else 0

    for number in sorted(hits, reverse=True):
        pad = pad_of(lines[number])
        lines[number:number + len(old)] = [pad + text[base:] if text.strip() else "" for text in new]

    return lines


def match_replace(lines, old, names, count):
    """placeholder 込みの replace を照合する。(当たった行 0 始まりの並び, bind)。

    0 か所、count と違う数、同じ placeholder に別々の名前が入る、のどれかで LookupError。
    名前を入れた replace を patch_adapter.find と同じ照合で探し直し、当たる行が違っても止める。
    """
    names = [name for name in names if rulefile.used(old, [name])]
    bind = {}

    if names and len(old) == 1:
        pattern, order = compile_line(old[0], names, partial=True)
        hits = []
        bind = None

        for number, line in enumerate(lines):
            for match in pattern.finditer(line):
                got = {}

                for name, value in zip(order, match.groups()):
                    if got.setdefault(name, value) != value:
                        raise LookupError(f"{number + 1} 行目で ${name} に {got[name]} と {value} が入る")

                if bind is not None and got != bind:
                    raise LookupError(f"当たった場所ごとに placeholder の名前が違う: {bind} と {got}")

                bind = got

                if not hits or hits[-1] != number:
                    hits.append(number)

        bind = bind or {}
    elif names:
        hits, bind = match_anchor(lines, old, names, count)
    else:
        hits = find_replace(lines, old)

    if not hits:
        raise LookupError("0 か所")

    if len(hits) != count:
        raise LookupError(f"{len(hits)} か所にある({count} か所のはず)")

    if find_replace(lines, rulefile.substitute(old, bind)) != hits:
        raise LookupError("名前を入れた replace が別の行にも当たる")

    return hits, bind


def apply_replace_stage(tree, selected, entries, resolving=False):
    """書式 B の段を当てる。resolving なら照合して entries({規則: Entry})を作る。

    (書き換えたファイルの名前の並び, 止まった理由の並び)。resolve では止まったファイルの残りの規則を飛ばす。
    apply では最初の理由で LookupError。
    """
    done = []
    problems = []

    for target, rules in by_target(selected).items():
        try:
            text = tree.get(target)
        except LookupError as problem:
            if not resolving:
                raise

            problems.extend(f"{one.id}: {problem}" for one in rules)
            continue

        lines = text.split("\n")
        sha1 = sha1_of(text)

        for rule in rules:
            if resolving:
                try:
                    hits, bind = match_replace(lines, rule.anchor, rule.vars, rule.count)
                except LookupError as problem:
                    problems.append(f"{rule.id}: {target}: replace が{problem}")
                    break

                bind = {name: bind[name] for name in rule.vars if name in bind}
                entry = Entry(rule.id, target, sha1, [start + 1 for start in hits], bind,
                              rulefile.substitute(rule.anchor, bind), "replace")
                entries[rule.id] = entry
            else:
                entry = check_entry(entries, rule, target, sha1)
                hits = find_replace(lines, entry.anchor)

                if len(hits) != rule.count:
                    raise LookupError(f"{target}: {rule.id}: replace が {len(hits)} 件見つかった({rule.count} 件のはず)")

                if [start + 1 for start in hits] != entry.lines:
                    raise LookupError(f"{rule.id}: lock の行 {entry.lines} と違う場所に当たる")

            lines = replace_at(lines, entry.anchor, rulefile.substitute(rule.before, entry.bind), hits)
        else:
            tree.text[target] = "\n".join(lines)
            done.append(target)

    return done, problems


def check_entry(entries, rule, target, sha1):
    """lock の 1 件が規則と木に合うか。合わなければ LookupError。"""
    entry = entries.get(rule.id)

    if entry is None:
        raise LookupError(f"{rule.id}: lock に無い(resolve し直す)")

    if entry.target != target:
        raise LookupError(f"{rule.id}: lock の file は {entry.target}、規則は {target}(resolve し直す)")

    if entry.sha1 != sha1:
        raise LookupError(f"{target}: lock を作ったときと中身が違う(sha1 {entry.sha1[:12]} -> {sha1[:12]})")

    if entry.head != rule.head or rulefile.substitute(rule.anchor, entry.bind) != entry.anchor:
        raise LookupError(f"{rule.id}: 規則の {rule.head} が lock と違う(resolve し直す)")

    return entry


def by_target(selected):
    groups = {}

    for one in selected:
        groups.setdefault(one.target, []).append(one)

    return groups


def apply_stage(tree, selected, entries, label):
    """1 つの段を当てる。selected は規則の並び順。書き換えたファイルの名前の並びを返す。"""
    done = []

    for target, rules in by_target(selected).items():
        text = tree.get(target)
        lines = text.split("\n")
        sha1 = sha1_of(text)
        before = {}
        after = {}
        delta = 0

        for rule in rules:
            entry = check_entry(entries, rule, target, sha1)

            try:
                hits = find_exact(lines, entry.anchor, rule.count)
            except LookupError as problem:
                raise LookupError(f"{target}: {rule.id}: アンカーが{problem}")

            if [start + 1 for start in hits] != entry.lines:
                raise LookupError(f"{rule.id}: lock の行 {entry.lines} と違う場所に当たる")

            insert = rulefile.substitute(rule.before, entry.bind)
            insert_after = rulefile.substitute(rule.after, entry.bind)
            delta += brace_delta(insert) + brace_delta(insert_after)

            for start in hits:
                end = start + len(entry.anchor) - 1
                pad = pad_of(lines[start])

                if insert:
                    before.setdefault(start, []).extend(
                        [pad + f"// Shifu - {label}"]
                        + [pad + text if text else "" for text in insert])

                if insert_after:
                    after.setdefault(end, []).extend(
                        pad + text if text else "" for text in insert_after)

        if delta != 0:
            raise LookupError(f"{target}: 中括弧が {delta:+d} 釣り合わない")

        out = []

        for number, line in enumerate(lines):
            out.extend(before.get(number, []))
            out.append(line)
            out.extend(after.get(number, []))

        tree.text[target] = "\n".join(out)
        done.append(target)

    return done


def selected_for(rules, version):
    return [rule.select(version) for rule in rules if rule.applies(version)]


def trees_of(root, adapter_root):
    vanilla = Tree(root)

    return {stage: Tree(adapter_root) if stage == ADAPTER else vanilla for stage, _ in STAGES}


def resolve(root, rules, version, adapter_root=None):
    """lock の Entry の並びと、止まった理由の並び。止まった段より後は照合しない。

    adapter_root はアダプタ層の木。そのバージョンに adapter の規則があれば要る。
    """
    trees = trees_of(root, adapter_root)
    entries = []
    problems = []

    for stage, label in STAGES:
        tree = trees[stage]

        try:
            selected = selected_for(rules[stage], version)
        except (LookupError, ValueError) as problem:
            problems.append(str(problem))
            break

        found = {}

        if label is None:
            if selected and tree.root is None:
                problems.append(f"{stage} の規則を照合するアダプタ層の木が無い")
                break

            _, stopped = apply_replace_stage(tree, selected, found, resolving=True)
            entries.extend(found[one.id] for one in selected if one.id in found)
            problems.extend(stopped)

            if problems:
                break

            continue

        for target, group in by_target(selected).items():
            try:
                text = tree.get(target)
            except LookupError as problem:
                problems.extend(f"{one.id}: {problem}" for one in group)
                continue

            lines = text.split("\n")
            sha1 = sha1_of(text)

            for one in group:
                try:
                    hits, bind = match_anchor(lines, one.anchor, one.vars, one.count)
                except LookupError as problem:
                    problems.append(f"{one.id}: {target}: anchor が{problem}")
                    continue

                bind = {name: bind[name] for name in one.vars if name in bind}
                entry = Entry(one.id, target, sha1, [start + 1 for start in hits], bind,
                              rulefile.substitute(one.anchor, bind))
                found[one.id] = entry
                entries.append(entry)

        if problems:
            break

        try:
            apply_stage(tree, selected, found, label)
        except LookupError as problem:
            problems.append(str(problem))
            break

    return entries, problems


def apply(root, rules, entries, version, adapter_root=None):
    """lock を使って段を当て、木に書く。書いたファイルの数。

    adapter_root を省くと adapter の段は当てない(lock の adapter の分は確かめない)。
    """
    trees = trees_of(root, adapter_root)
    by_id = {entry.id: entry for entry in entries}
    wanted = set()
    written = set()

    for stage, label in STAGES:
        tree = trees[stage]
        selected = selected_for(rules[stage], version)
        wanted.update(one.id for one in selected)

        if tree.root is None:
            continue

        if label is None:
            done, _ = apply_replace_stage(tree, selected, by_id)
        else:
            done = apply_stage(tree, selected, by_id, label)

        written.update((id(tree), target) for target in done)

    extra = sorted(set(by_id) - wanted)

    if extra:
        raise LookupError(f"lock にあって規則に無いもの {len(extra)} 件(resolve し直す): {extra[0]} ...")

    for tree in {id(one): one for one in trees.values()}.values():
        for target in sorted(target for key, target in written if key == id(tree)):
            with open(tree.path(target), "w", encoding="utf-8", newline="\n") as handle:
                handle.write(tree.text[target])

    return len(written)


def format_lock(version, entries):
    out = [HEADER.format(version=version)]

    for entry in entries:
        out.append(f"[{entry.id}]")
        out.append(f"file: {entry.target}")
        out.append(f"sha1: {entry.sha1}")
        out.append("line: " + " ".join(str(n) for n in entry.lines))

        if entry.bind:
            out.append("bind: " + " ".join(f"{k}={v}" for k, v in entry.bind.items()))

        out.append(f"{entry.head}:")
        out.extend("    " + line if line else "" for line in entry.anchor)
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
            entry = Entry(line[1:-1], None, None, [], {}, [])
            entries.append(entry)
            continue

        key, _, value = line.partition(":")
        value = value.strip()

        if entry is None:
            raise ValueError(f"anchors.lock:{number}: [規則] の前に欄がある")

        if key == "file":
            entry.target = value
        elif key == "sha1":
            entry.sha1 = value
        elif key == "line":
            entry.lines = [int(n) for n in value.split()]
        elif key == "bind":
            entry.bind = dict(pair.split("=", 1) for pair in value.split())
        elif key in ("anchor", "replace"):
            entry.head = key
            body = entry.anchor
        else:
            raise ValueError(f"anchors.lock:{number}: 知らない欄 {key!r}")

    for entry in entries:
        rulefile.trim(entry.anchor)

    return entries
