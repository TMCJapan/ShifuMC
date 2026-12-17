"""anchor を版ごとの木で照合して lock に書き(resolve)、lock を使って規則を当てる(apply)。

当てる段は closure.sh と同じ順で anon -> wire -> events。各段の anchor は、前の段を当てた後の
木で照合する。resolve も apply も同じ apply_stage を通るので、lock の sha1 と行番号は
apply がその段で見るファイルの中身と一致する。

照合は tools/apply_events.py と同じ。行の前後の空白を落として比べ、count 個(既定 1)に
定まらなければ止める。差し込みの字下げと `// Shifu - <label>` の行も同じ。
"""

import hashlib
import os
import re

import rulefile

STAGES = (("anon", "無名クラスへの追加"), ("wire", "配線"), ("events", "イベント発火"))
HEADER = """\
# Shifu anchors.lock {version}
# tools/shifu.py resolve {version} が書く。手で直さない。
# 規則ごとに、照合先のファイル、anchor の先頭の行番号(1 始まり、count が 2 以上なら全部)、
# placeholder に入った名前、名前を入れた anchor、照合先ファイルの sha1(改行を LF にそろえた中身)。
# 照合した木: anon は書式 A の前の段まで当てた木、wire は anon の後、events は wire の後。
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
    """lock の 1 件。"""

    def __init__(self, id, target, sha1, lines, bind, anchor):
        self.id = id
        self.target = target
        self.sha1 = sha1
        self.lines = lines
        self.bind = bind
        self.anchor = anchor


def sha1_of(text):
    return hashlib.sha1(text.encode("utf-8")).hexdigest()


def compile_line(line, names):
    """anchor の 1 行。placeholder が無ければ None、あれば (正規表現, 名前の並び)。"""
    text = line.strip()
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
        pattern += re.escape(text[at:start]) + "(" + rulefile.IDENT + ")"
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
            entry = entries.get(rule.id)

            if entry is None:
                raise LookupError(f"{rule.id}: lock に無い(resolve し直す)")

            if entry.target != target:
                raise LookupError(f"{rule.id}: lock の file は {entry.target}、規則は {target}(resolve し直す)")

            if entry.sha1 != sha1:
                raise LookupError(f"{target}: lock を作ったときと中身が違う(sha1 {entry.sha1[:12]} -> {sha1[:12]})")

            if rulefile.substitute(rule.anchor, entry.bind) != entry.anchor:
                raise LookupError(f"{rule.id}: 規則の anchor が lock と違う(resolve し直す)")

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


def resolve(root, rules, version):
    """lock の Entry の並びと、止まった理由の並び。止まった段より後は照合しない。"""
    tree = Tree(root)
    entries = []
    problems = []

    for stage, label in STAGES:
        try:
            selected = selected_for(rules[stage], version)
        except (LookupError, ValueError) as problem:
            problems.append(str(problem))
            break

        found = {}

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


def apply(root, rules, entries, version):
    """lock を使って 3 つの段を当て、木に書く。書いたファイルの数。"""
    tree = Tree(root)
    by_id = {entry.id: entry for entry in entries}
    wanted = set()
    written = set()

    for stage, label in STAGES:
        selected = selected_for(rules[stage], version)
        wanted.update(one.id for one in selected)
        written.update(apply_stage(tree, selected, by_id, label))

    extra = sorted(set(by_id) - wanted)

    if extra:
        raise LookupError(f"lock にあって規則に無いもの {len(extra)} 件(resolve し直す): {extra[0]} ...")

    for target in sorted(written):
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

        out.append("anchor:")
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
        elif key == "anchor":
            body = entry.anchor
        else:
            raise ValueError(f"anchors.lock:{number}: 知らない欄 {key!r}")

    for entry in entries:
        rulefile.trim(entry.anchor)

    return entries
