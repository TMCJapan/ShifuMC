"""ver/* ブランチの書式 A の規則(patches/anon、wire、events)を、全バージョン共通の規則にまとめる。

    python tools/rules/migrate.py <出力の patches> <版>... [--tree <版>=<木>]...

<版> は古い順。ブランチ ver/<版> の patches を git から読む。--tree はその版の書式 A の前の段の木で、
次の 3 つに使う。
  - placeholder にしようとした名前がフィールドでないか(木に this.<名前> が無いか)
  - placeholder にした anchor が木で 1 つの名前の組に定まるか。複数か所になるものは placeholder にしない
  - 同じ行に差し込む 2 つの規則の順が、元のブランチとまとめた後で入れ替わらないか。
    入れ替わるなら、その版の対応を切って元のファイルに残す(差し込む順が出力の違いになる)

隣り合う版の間で規則を対応づける。対応づけるのは次のどれかで、相手が 1 つに決まるものだけ。
  1. file、anchor、insert、insert-after、count が全部同じ
  2. 同じ file で、違いが局所変数の名前だけ(全体、または anchor だけ)
  3. 同じ file で、anchor が同じ
  4. 同じ file で、insert と insert-after が同じ
  5. file だけが違う
  6. 同じ file で、本体が呼ぶ dev.shifu のメソッドの組が同じ
決まらないものは対応させず、別の規則として version range で分ける。

まとめ方は、中身が全部の版で同じならそのまま 1 つ。違いが局所変数の名前の置き換えだけなら
placeholder(名前は新しい版の名前)。それ以外は違う欄に version range を付けて並べる。
anchor の一部の版だけが名前の置き換えで揃うときは、その版の variant だけ placeholder にする。
一部の版にしか無い規則は、規則の前に versions: を付ける。
置き場所は新しい版のファイル(26.2 の構成)。範囲の端は、調べた版の最古と最新なら開いておく。
"""

import os
import re
import subprocess
import sys
from collections import defaultdict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import anchors  # noqa: E402
import rulefile  # noqa: E402

STAGES = ("anon", "wire", "events")
KEYWORDS = set("""abstract assert boolean break byte case catch char class const continue default do double else
enum extends final finally float for goto if implements import instanceof int interface long native new package
private protected public return short static strictfp super switch synchronized this throw throws transient try
void volatile while true false null var yield record sealed permits when""".split())
TOKEN = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//.*|/\*.*?(?:\*/|$)'
                   r'|[A-Za-z_$][\w$]*|\d[\w.]*|::|->|\s+|.')


class Old:
    """既存の書式 A の規則 1 つ。tools/apply_events.py の parse と同じ読み方。"""

    def __init__(self, version, source, index, target):
        self.version = version
        self.source = source
        self.index = index
        self.target = target
        self.anchor = []
        self.before = []
        self.after = []
        self.count = 1
        self.lead = []

    def akey(self):
        return tuple(line.strip() for line in self.anchor)

    def full(self):
        return (self.target, self.akey(), tuple(self.before), tuple(self.after), self.count)

    def body(self):
        return (tuple(self.before), tuple(self.after))


def read_old(text, version, source):
    """(規則の並び, ファイルの終わりのコメント)。"""
    rules = []
    target = None
    rule = None
    body = None
    lead = []

    for raw in text.split("\n"):
        line = raw.rstrip()

        if body is not None and (line.startswith("    ") or not line):
            body.append(line[4:] if line else "")
            continue

        body = None
        stripped = line.strip()

        if not stripped:
            # コメントの段落の間の空行は残す
            if lead and lead[-1]:
                lead.append("")

            continue

        if stripped.startswith("#"):
            lead.append(line)
            continue

        rulefile.trim(lead)
        key, _, value = stripped.partition(":")

        if key == "file":
            target = value.strip()
        elif key == "anchor":
            rule = Old(version, source, len(rules) + 1, target)
            rule.lead = lead
            lead = []
            rules.append(rule)
            body = rule.anchor
        elif key == "insert":
            body = rule.before
        elif key == "insert-after":
            body = rule.after
        elif key == "count":
            rule.count = int(value.strip())
        else:
            raise ValueError(f"{version} {source}: 知らない見出し {key!r}")

        if lead and rule is not None and key != "anchor" and key != "file":
            # 規則の途中に書いたコメント。規則の前へ寄せる
            rule.lead.extend(lead)
            lead = []

    for one in rules:
        for lines in (one.anchor, one.before, one.after):
            rulefile.trim(lines)

    return rules, rulefile.trim(lead)


def git(repo, *args):
    return subprocess.run(["git", "-C", repo] + list(args), capture_output=True, check=True).stdout.decode("utf-8")


def load_version(repo, version):
    """段ごとの規則の並び(apply_events.py の os.walk と同じ順)と、ファイルごとの情報。"""
    names = git(repo, "ls-tree", "-r", "--name-only", f"ver/{version}", *[f"patches/{s}" for s in STAGES]).split()
    stages = {stage: [] for stage in STAGES}
    files = {}

    def order(path):
        parts = path.split("/")
        # 同じフォルダのファイルが先、下のフォルダは後(os.walk の順)
        return [(1, p) if i < len(parts) - 1 else (0, p) for i, p in enumerate(parts)]

    for path in sorted((n for n in names if n.endswith(".rules")), key=order):
        source = path[len("patches/"):]
        rules, tail = read_old(git(repo, "show", f"ver/{version}:{path}"), version, source)
        stages[source.split("/")[0]].extend(rules)
        files[source] = (rules, tail)

    return stages, files


def tokens(line):
    return TOKEN.findall(line)


def context(stream, k):
    """stream の k 番目の識別子が局所変数の位置か。"""
    word = stream[k]

    if not (word[0].islower() or word[0] == "_") or word in KEYWORDS or "$" in word:
        return False

    prev = stream[k - 1] if k else ""
    nxt = stream[k + 1] if k + 1 < len(stream) else ""

    if prev in (".", "::") or nxt in ("(", "::", "->"):
        return False

    # パッケージ名: 小文字の名前が . でつながり、大文字の名前で終わる
    if nxt == ".":
        chain = [word]
        at = k + 2

        while at < len(stream) and re.match(r"[A-Za-z_]", stream[at]):
            chain.append(stream[at])

            if at + 1 < len(stream) and stream[at + 1] == ".":
                at += 2
                continue

            break

        if len(chain) >= 3 and chain[-1][0].isupper():
            return False

    # ラムダの引数: ( a, b ) -> の括弧の中
    depth = 0

    for at in range(k + 1, len(stream)):
        if stream[at] == "(":
            depth += 1
        elif stream[at] == ")":
            if depth == 0:
                return not (at + 1 < len(stream) and stream[at + 1] == "->")

            depth -= 1
        elif stream[at] in (";", "{", "}"):
            break

    return True


def local_positions(lines):
    """各行の、局所変数の位置にある識別子のトークン番号の集合。"""
    flat = []

    for n, line in enumerate(lines):
        for i, tok in enumerate(tokens(line)):
            if tok.isspace() or tok.startswith("//") or tok.startswith("/*"):
                continue

            flat.append((n, i, tok))

    stream = [tok for _, _, tok in flat]
    out = set()

    for k, (n, i, tok) in enumerate(flat):
        if re.match(r"[A-Za-z_$]", tok) and context(stream, k):
            out.add((n, i))

    return out


def is_field(trees, version, target, name):
    root = trees.get(version)

    if not root:
        return False

    path = os.path.join(root, target.replace("/", os.sep))

    if not os.path.isfile(path):
        return False

    with open(path, encoding="utf-8") as handle:
        text = handle.read()

    return re.search(r"\bthis\." + re.escape(name) + r"\b(?!\s*\()", text) is not None


def make_vars(members, latest, trees):
    """anchor の違いが局所変数の名前だけなら (名前の並び, 版ごとの bind, anchor の雛形)。違えば None。"""
    texts = {m.version: [line.strip() for line in m.anchor] for m in members}
    base = [tokens(line) for line in texts[latest.version]]

    if len({len(lines) for lines in texts.values()}) != 1:
        return None

    places = local_positions(texts[latest.version])
    names = set()

    for m in members:
        for n, line in enumerate(texts[m.version]):
            toks = tokens(line)

            if len(toks) != len(base[n]):
                return None

            for i, (a, b) in enumerate(zip(base[n], toks)):
                if a == b:
                    continue

                if (n, i) not in places or not re.match(r"[A-Za-z_]", b):
                    return None

                names.add(a)

    if not names:
        return None

    text = "\n".join(line for m in members for line in m.anchor + m.before + m.after)

    for name in names:
        if re.search(r"(?<![\w$])\$" + re.escape(name) + r"(?![\w$])", text):
            return None

    order = sorted(names, key=lambda name: min((n, i) for n, line in enumerate(base)
                                               for i, tok in enumerate(line) if tok == name))
    template = template_of(latest.anchor, {name: name for name in order})
    binds = {}

    for m in members:
        bind = {}

        for n, line in enumerate(texts[m.version]):
            for i, tok in enumerate(tokens(line)):
                if (n, i) in places and base[n][i] in names and bind.setdefault(base[n][i], tok) != tok:
                    return None

        if len(set(bind.values())) != len(bind):
            return None

        for name in bind.values():
            if is_field(trees, m.version, m.target, name):
                return None

        if [line.strip() for line in rulefile.substitute(template, bind)] != texts[m.version]:
            return None

        binds[m.version] = bind

    return order, binds, template


def template_of(lines, names):
    """局所変数の位置にある識別子を $名前 に置き換える。names は {木の中の名前: placeholder の名前}。"""
    places = local_positions([line.strip() for line in lines])
    out = []

    for n, line in enumerate(lines):
        pad = line[:len(line) - len(line.lstrip())]
        toks = tokens(line.strip())
        out.append(pad + "".join("$" + names[tok] if (n, i) in places and tok in names else tok
                                 for i, tok in enumerate(toks)))

    return out


def body_template(members, base, key, binds):
    """本体を雛形 1 つで書けるか。書けるならその行、書けなければ None。雛形は base の本体から作る。"""
    texts = {m.version: getattr(m, key) for m in members}

    if len({tuple(lines) for lines in texts.values()}) == 1:
        return texts[base.version]

    if any(m.version not in binds for m in members):
        return None

    names = {value: name for name, value in binds[base.version].items()}
    template = template_of(texts[base.version], names)

    for m in members:
        if rulefile.substitute(template, binds[m.version]) != texts[m.version]:
            return None

    return template


def renames_only(a, b, trees):
    """a と b の違いが局所変数の名前だけか。anchor だけなら 'anchor'、本体もなら 'all'。"""
    if a.target != b.target or a.count != b.count:
        return None

    found = make_vars([a, b], b, trees)

    if not found:
        return None

    _, binds, _ = found

    if all(body_template([a, b], b, key, binds) is not None for key in ("before", "after")):
        return "all"

    return "anchor"


def pair(older, newer, trees):
    """隣り合う版の対応。{newer の番号: older の番号}"""
    left = set(range(len(older)))
    right = set(range(len(newer)))
    out = {}

    def unique(test):
        cand = defaultdict(list)
        back = defaultdict(list)

        for i in sorted(left):
            for j in sorted(right):
                if test(older[i], newer[j]):
                    cand[i].append(j)
                    back[j].append(i)

        for i, js in cand.items():
            if len(js) == 1 and len(back[js[0]]) == 1:
                out[js[0]] = i
                left.discard(i)
                right.discard(js[0])

    # 1. 全部同じ。同じものが複数あれば順に
    index = defaultdict(list)

    for j in sorted(right):
        index[newer[j].full()].append(j)

    for i in sorted(left):
        hits = index.get(older[i].full())

        if hits:
            j = hits.pop(0)
            out[j] = i
            left.discard(i)
            right.discard(j)

    def same_target(test):
        return lambda a, b: a.target == b.target and test(a, b)

    # 2〜5。比べる前に file で絞る(全部の組を試すと遅い)
    unique(same_target(lambda a, b: renames_only(a, b, trees) == "all"))
    unique(same_target(lambda a, b: a.akey() == b.akey()))
    unique(same_target(lambda a, b: renames_only(a, b, trees) == "anchor"))
    unique(same_target(lambda a, b: any(a.body()) and a.body() == b.body()))
    unique(lambda a, b: a.target != b.target and a.full()[1:] == b.full()[1:])
    unique(same_target(lambda a, b: label(a) and label(a) == label(b)))

    return out


LABEL = re.compile(r"dev\.shifu\.[\w.]*?([A-Z]\w*)\.(\w+)\s*\(")


def label(rule):
    """本体が呼ぶ Shifu のメソッドの集合。"""
    return frozenset(LABEL.findall("\n".join(rule.before + rule.after)))


class Chain:
    """版をまたいで同じ規則。members は古い順。"""

    def __init__(self, stage):
        self.stage = stage
        self.members = []


def range_of(versions, present):
    """present(連続した版の並び)を version range に。調べた版の端は開いておく。"""
    low = None if present[0] == versions[0] else present[0]
    high = None if present[-1] == versions[-1] else present[-1]

    return rulefile.Range(low, high)


def runs(versions, members, value):
    """value(m) が同じ版の連続ごとに (Range, 値, その版の member の並び)。"""
    out = []

    for m in members:
        if out and out[-1][1] == value(m) and versions.index(m.version) == versions.index(out[-1][2][-1].version) + 1:
            out[-1][2].append(m)
        else:
            out.append([None, value(m), [m]])

    for one in out:
        one[0] = range_of(versions, [m.version for m in one[2]])

    return out


LINES = {}


def tree_lines(trees, version, target):
    """その版の木のファイルの行。木が無ければ None。"""
    key = (version, target)

    if key not in LINES:
        path = os.path.join(trees.get(version) or "", target.replace("/", os.sep))
        LINES[key] = None

        if trees.get(version) and os.path.isfile(path):
            with open(path, encoding="utf-8") as handle:
                LINES[key] = handle.read().split("\n")

    return LINES[key]


def vars_resolve(members, found, trees):
    """placeholder の anchor が、各版の木で 1 つの名前の組に定まるか(複数か所にならないか)。"""
    names, _, template = found

    for m in members:
        lines = tree_lines(trees, m.version, m.target)

        if lines is None:
            continue

        try:
            anchors.match_anchor(lines, template, names, m.count)
        except LookupError as problem:
            # 書式 A の前の木に無い行(前の段が足す行)なら、木では確かめられない
            if str(problem) != "0 か所":
                return False

    return True


def spans(trees, rule):
    """書式 A の前の木での、anchor の (先頭, 末尾) の並び。見つからなければ空。"""
    lines = tree_lines(trees, rule.version, rule.target)

    if lines is None:
        return []

    want = list(rule.akey())
    stripped = [line.strip() for line in lines]

    return [(start, start + len(want) - 1) for start in range(len(stripped) - len(want) + 1)
            if stripped[start:start + len(want)] == want]


def walk_key(source):
    """apply_events.py の os.walk の順: 同じフォルダのファイルが先、下のフォルダは後。"""
    parts = source.split("/")

    return [(1, p) if i < len(parts) - 1 else (0, p) for i, p in enumerate(parts)]


def order_conflicts(versions, per_version, chains, layout, trees):
    """同じ行に差し込む 2 つの規則の順が、元のブランチとまとめた後で入れ替わるもの。(Chain, 版) の並び。"""
    rank = {}

    for source, placed in layout.items():
        for index, chain in enumerate(placed):
            rank[id(chain)] = (walk_key(source), index)

    owner = {id(m): chain for chain in chains for m in chain.members}
    out = []

    for version in versions:
        for stage in STAGES:
            groups = defaultdict(list)

            for position, rule in enumerate(per_version[version][stage]):
                groups[rule.target].append((position, rule))

            for group in groups.values():
                if len(group) < 2:
                    continue

                where = [(p, r, spans(trees, r)) for p, r in group]

                for k, (p1, r1, s1) in enumerate(where):
                    for p2, r2, s2 in where[k + 1:]:
                        same_start = r1.before and r2.before and {a for a, _ in s1} & {a for a, _ in s2}
                        same_end = r1.after and r2.after and {b for _, b in s1} & {b for _, b in s2}

                        if not (same_start or same_end):
                            continue

                        c1, c2 = owner[id(r1)], owner[id(r2)]

                        if (p1 < p2) == (rank[id(c1)] < rank[id(c2)]):
                            continue

                        # 元のファイルから動いた方を切り離す
                        moved = [(c, r) for c, r in ((c2, r2), (c1, r1)) if c.members[-1].source != r.source]
                        out.append(moved[0] if moved else (c2, r2))

    return out


def split(chains, chain, version):
    """chain を version の前後で切る。"""
    at = [m.version for m in chain.members].index(version)
    parts = [chain.members[:at], chain.members[at:at + 1], chain.members[at + 1:]]
    index = chains.index(chain)
    new = []

    for members in parts:
        if members:
            one = Chain(chain.stage)
            one.members = members
            new.append(one)

    chains[index:index + 1] = new


class Unified:
    def __init__(self, chain, versions, trees):
        self.dropped_vars = False
        members = chain.members
        latest = members[-1]
        self.lead = latest.lead
        present = [m.version for m in members]
        self.versions = None if len(present) == len(versions) else range_of(versions, present)
        self.fields = {}
        self.vars = []

        if len(members) == 1:
            self.kind = "single"
        elif len({m.full() for m in members}) == 1:
            self.kind = "same"
        else:
            self.kind = "range"

        # anchor を、名前の置き換えだけで 1 つの雛形にできる版の連続に分ける
        groups = []
        found = {}

        # 新しい版から古い方へ伸ばす。雛形の名前は連続の中で一番新しい版の名前になる
        for m in reversed(members):
            if groups:
                run = [m] + groups[0]
                one = self.template(run, trees)

                if one is not False:
                    del found[id(groups[0][0])]
                    groups[0] = run
                    found[id(m)] = one
                    continue

            groups.insert(0, [m])
            found[id(m)] = None

        binds = {}
        names = []
        anchors_ = []

        for run in groups:
            one = found[id(run[0])]

            if one:
                run_names, run_binds, template = one
                binds.update(run_binds)
                names += [name for name in run_names if name not in names]
                anchors_.append((run, template))
            else:
                anchors_.append((run, run[-1].anchor))

        def ranged(parts):
            if len(parts) == 1:
                return [(None, parts[0][1])]

            return [(range_of(versions, [m.version for m in run]), value) for run, value in parts]

        self.fields["anchor"] = ranged(anchors_)
        self.fields["file"] = ranged([(ms, ms[-1].target) for _, _, ms in runs(versions, members, lambda m: m.target)])
        self.fields["count"] = ranged([(ms, ms[-1].count) for _, _, ms in runs(versions, members, lambda m: m.count)])
        group_of = {id(m): k for k, run in enumerate(groups) for m in run}

        for key, attr in (("insert", "before"), ("insert-after", "after")):
            parts = []

            # anchor と同じく新しい版から伸ばす
            for m in reversed(members):
                if parts:
                    run = [m] + parts[0][0]

                    if len({tuple(getattr(x, attr)) for x in run}) == 1:
                        parts[0] = (run, parts[0][1])
                        continue

                    if len({group_of[id(x)] for x in run}) == 1:
                        body = body_template(run, run[-1], attr, binds)

                        if body is not None:
                            parts[0] = (run, body)
                            continue

                parts.insert(0, ([m], getattr(m, attr)))

            self.fields[key] = ranged(parts)

        used = set()

        for key in ("anchor", "insert", "insert-after"):
            for _, lines in self.fields[key]:
                used |= rulefile.used(lines, names)

        self.vars = [name for name in names if name in used]

        if self.vars:
            self.kind = "vars+range" if self.has_range() else "vars"
        elif self.kind == "range" and not self.has_range():
            self.kind = "same"

        # 無い insert は空、無い count は 1 と同じなので書かない
        for key in ("insert", "insert-after"):
            self.fields[key] = [(r, v) for r, v in self.fields[key] if v]

        self.fields["count"] = [(r, v) for r, v in self.fields["count"] if v != 1]

    def template(self, run, trees):
        """run の anchor を 1 つにまとめられるか。同じなら None、雛形なら (名前, bind, 雛形)、無理なら False。"""
        if len({m.target for m in run}) != 1 or len({m.count for m in run}) != 1:
            return False

        if len({m.akey() for m in run}) == 1:
            return None

        found = make_vars(run, run[-1], trees)

        if not found:
            return False

        if not vars_resolve(run, found, trees):
            self.dropped_vars = True
            return False

        return found

    def has_range(self):
        return any(r is not None for key in self.fields for r, _ in self.fields[key])


def link(versions, per_version, trees):
    """段ごとの Chain の並び。"""
    chains = []

    for stage in STAGES:
        previous = None

        for version in versions:
            rules = per_version[version][stage]

            if previous is None:
                now = []

                for rule in rules:
                    chain = Chain(stage)
                    chain.members.append(rule)
                    chains.append(chain)
                    now.append(chain)
            else:
                older, old_chains = previous
                match = pair(older, rules, trees)
                now = []

                for j, rule in enumerate(rules):
                    if j in match:
                        chain = old_chains[match[j]]
                    else:
                        chain = Chain(stage)
                        chains.append(chain)

                    chain.members.append(rule)
                    now.append(chain)

            previous = (rules, now)

    return chains


def place(versions, chains, files_by_version):
    """出力のファイルごとの規則の並び。置き場所は一番新しい版のファイル。

    並びは新しい版の並びを基にし、新しい版に無い規則は、その版の並びで直前にある規則の後に入れる。
    """
    owner = {}

    for chain in chains:
        for m in chain.members:
            owner[(m.version, m.source, m.index)] = chain

    out = defaultdict(list)

    for version in reversed(versions):
        for source, (rules, _) in files_by_version[version].items():
            for rule in rules:
                chain = owner[(version, source, rule.index)]

                if chain.members[-1] is not rule:
                    continue

                target = out[source]
                at = len(target)

                # 直前の規則で、もう置いてあるもの
                for back in range(rule.index - 2, -1, -1):
                    previous = owner[(version, source, rules[back].index)]

                    if previous in target:
                        at = target.index(previous) + 1
                        # 同じ場所に入れた規則の後ろへ
                        while at < len(target) and target[at].members[-1].version == version \
                                and target[at].members[-1].source == source \
                                and target[at].members[-1].index < rule.index:
                            at += 1
                        break
                else:
                    at = 0 if version != versions[-1] else len(target)

                    while at < len(target) and target[at].members[-1].version == version \
                            and target[at].members[-1].index < rule.index:
                        at += 1

                target.insert(at, chain)

    return out


def write_body(out, key, range_, lines):
    out.append(f"{key}{' @' + str(range_) if range_ else ''}:")
    out.extend("    " + line if line else "" for line in lines)


def write_file(rules, tail):
    out = []

    for rule in rules:
        if out:
            out.append("")

        out.extend(rule.lead)

        if rule.versions:
            out.append(f"versions: {rule.versions}")

        for range_, target in rule.fields["file"]:
            out.append(f"file{' @' + str(range_) if range_ else ''}: {target}")

        if rule.vars:
            out.append("vars: " + " ".join(rule.vars))

        for key in ("anchor", "insert", "insert-after"):
            for range_, lines in rule.fields[key]:
                write_body(out, key, range_, lines)

        for range_, value in rule.fields["count"]:
            out.append(f"count{' @' + str(range_) if range_ else ''}: {value}")

    if tail:
        out.append("")
        out.extend(tail)

    return "\n".join(out) + "\n"


def main():
    args = sys.argv[1:]
    trees = {}

    while "--tree" in args:
        at = args.index("--tree")
        version, _, root = args[at + 1].partition("=")
        trees[version] = root
        del args[at:at + 2]

    out_root = args[0]
    versions = args[1:]
    repo = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    per_version = {}
    files_by_version = {}
    stats = defaultdict(int)

    for version in versions:
        per_version[version], files_by_version[version] = load_version(repo, version)

    chains = link(versions, per_version, trees)
    layout = place(versions, chains, files_by_version)

    # 同じ行に差し込む規則の順が元と入れ替わるなら、その版の対応を切る(順が出力の違いになる)
    while True:
        conflicts = order_conflicts(versions, per_version, chains, layout, trees)

        if not conflicts:
            break

        chain, rule = conflicts[0]
        print(f"順が入れ替わるので対応を切る: {rule.version} {rule.source}#{rule.index}")
        split(chains, chain, rule.version)
        stats["split"] += 1
        layout = place(versions, chains, files_by_version)

    tails = {}

    for version in versions:
        for source, (_, tail) in files_by_version[version].items():
            tails[source] = tail

    sources = sorted(set(layout) | {s for s, (r, t) in files_by_version[versions[-1]].items() if not r})

    for source in sources:
        unified = []

        for chain in layout.get(source, []):
            one = Unified(chain, versions, trees)
            unified.append(one)
            stats["rules"] += 1
            stats[one.kind] += 1

            if one.versions:
                stats["partial"] += 1
                stats["versions: " + " ".join(m.version for m in chain.members)] += 1

            if one.dropped_vars:
                stats["dropped-vars"] += 1

            if one.kind in ("range", "vars+range"):
                stats["field-range"] += 1

        path = os.path.join(out_root, source.replace("/", os.sep))
        os.makedirs(os.path.dirname(path), exist_ok=True)

        with open(path, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(write_file(unified, tails.get(source, [])))

    for version in versions:
        stats["before " + version] = sum(len(rules) for rules in per_version[version].values())

    for key in sorted(stats):
        print(f"{key}: {stats[key]}")


if __name__ == "__main__":
    main()
