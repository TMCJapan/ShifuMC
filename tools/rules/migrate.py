"""ver/* ブランチの規則を、全バージョン共通の規則にまとめる。

    python tools/rules/migrate.py <出力の patches> <バージョン>... [--stages <段>,...] [--tree [<段>:]<バージョン>=<木>]...

<バージョン> は古い順。ブランチ ver/<バージョン> の patches を git から読む。--stages を省くと書式 A の段
(anon、wire、events)。書式 B の段(adapter、decompile、expr、narrow)は --stages adapter,decompile,expr や
--stages narrow で選ぶ。
--tree はそのバージョンでその段の規則を照合する木。<段>: を省くと書式 A の段の木(書式 A の前の段の木)。
書式 B の段の木は、adapter が Paper の src/main/java、decompile が events まで当てた木、expr が
decompile まで当てた木、narrow が access まで当てた木。木は次の 3 つに使う。
  - placeholder にしようとした名前がフィールドでないか(木に this.<名前> が無いか)
  - placeholder にした anchor が木で 1 つの名前の組に定まるか。複数か所になるものは placeholder にしない
  - 同じ行に差し込む 2 つの規則の順が、元のブランチとまとめた後で入れ替わらないか。
    入れ替わるなら、そのバージョンの対応を切って元のファイルに残す(差し込む順が出力の違いになる)。
    書式 B は同じファイルの規則を順に当てるので、同じファイルの 2 つの規則の順が入れ替わるものは全部切る

隣り合うバージョンの間で規則を対応づける。対応づけるのは次のどれかで、相手が 1 つに決まるものだけ。
  1. file、anchor、insert、insert-after、count が全部同じ
  2. 同じ file で、違いが局所変数の名前だけ(全体、または anchor だけ)
  3. 同じ file で、anchor が同じ
  4. 同じ file で、insert と insert-after が同じ
  5. file だけが違う
  6. 同じ file で、本体が呼ぶ dev.shifu のメソッドの組が同じ
決まらないものは対応させず、別の規則として version range で分ける。

まとめ方は、中身が全部のバージョンで同じならそのまま 1 つ。違いが局所変数の名前の置き換えだけなら
placeholder(名前は新しいバージョンの名前)。それ以外は違う欄に version range を付けて並べる。
anchor の一部のバージョンだけが名前の置き換えで揃うときは、そのバージョンの variant だけ placeholder にする。
一部のバージョンにしか無い規則は、規則の前に versions: を付ける。
置き場所は新しいバージョンのファイル(26.2 の構成)。範囲の端は、調べたバージョンの最古と最新なら開いておく。

書式 B の replace は anchor、with は insert と同じに扱う。replace は前後の空白を落として比べる
(patch_adapter.py の照合と同じ)。with は当てたときに同じ行になる形にそろえて比べる。
replace も with も 1 行なら前後の空白を落とし、それ以外は共通の字下げを落とす。
ただし with に空行があると patch_adapter.py は字下げを落とさないので、そのまま残す。
method: はバージョンごとの並びが同じものを 1 つの variant にする。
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
STAGES_B = ("adapter", "decompile", "expr", "narrow")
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
        # 書式 B の method: の並び。書式 A は空
        self.methods = ()

    def akey(self):
        return tuple(line.strip() for line in self.anchor)

    def full(self):
        return (self.target, self.akey(), tuple(self.before), tuple(self.after), self.count, self.methods)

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


def dedent(lines):
    """共通の字下げを落とす。空行は数えない。"""
    base = min((len(line) - len(line.lstrip()) for line in lines if line.strip()), default=0)

    return [line[base:] if line.strip() else "" for line in lines]


def canonical_with(old, new):
    """with を、patch_adapter.apply で同じ行になる形にそろえる。"""
    if len(old) == 1 and len(new) <= 1:
        return [new[0].strip()] if new else []

    # 空行があると base は 0(字下げを落とさない)
    base = min(len(text) - len(text.lstrip()) for text in new) if new else 0

    return [text[base:] if text.strip() else "" for text in new]


def read_old_b(text, version, source):
    """書式 B。(規則の並び, ファイルの終わりのコメント)。tools/patch_adapter.py の parse と同じ読み方。

    塊の中のコメントの行は patch_adapter.py では読み飛ばされる。次の file / method / count / replace の
    前にあるものは次の規則の前のコメントにする。with の前にあるものは読めないので止める。
    """
    rules = []
    target = None
    count = 1
    methods = []
    rule = None
    section = None
    lead = []
    pending = []

    def blank():
        if pending and pending[-1]:
            pending.append("")

    for number, raw in enumerate(text.split("\n"), 1):
        stripped = raw.strip()
        key = next((k for k in ("file:", "count:", "method:") if stripped.startswith(k)), None)

        if stripped in ("replace:", "with:"):
            key = stripped

        if key == "with:" and any(pending):
            raise ValueError(f"{version} {source}:{number}: with の前のコメントは置き場所が無い")

        if key and key != "with:":
            lead.extend(pending)
            pending = []

        if key == "file:":
            target = stripped[len("file:"):].strip()
            section = None
        elif key == "count:":
            count = int(stripped[len("count:"):].strip())
        elif key == "method:":
            methods.append(stripped[len("method:"):].strip())
            section = None
        elif key == "replace:":
            rule = Old(version, source, len(rules) + 1, target)
            rule.count = count
            rule.methods = tuple(methods)
            rule.lead = rulefile.trim(lead)
            rules.append(rule)
            count = 1
            methods = []
            lead = []
            section = rule.anchor
        elif key == "with:":
            pending = []
            section = rule.before
        elif section is None:
            if stripped and not stripped.startswith("#"):
                raise ValueError(f"{version} {source}:{number}: 読めない行: {stripped}")

            if stripped:
                pending.append(raw.rstrip())
            else:
                blank()
        elif stripped.startswith("#"):
            pending.append(raw.rstrip())
        else:
            if stripped and any(pending):
                raise ValueError(f"{version} {source}:{number}: 塊の途中のコメントは置き場所が無い")

            if not stripped:
                blank()
            else:
                pending = []

            section.append(raw.rstrip())

    for one in rules:
        rulefile.trim(one.anchor)
        rulefile.trim(one.before)

        if not one.anchor:
            raise ValueError(f"{version} {source}#{one.index}: replace の中身が無い")

        one.before = canonical_with(one.anchor, one.before)
        one.anchor = dedent(one.anchor)

    return rules, rulefile.trim(pending)


def git(repo, *args):
    return subprocess.run(["git", "-C", repo] + list(args), capture_output=True, check=True).stdout.decode("utf-8")


def load_version(repo, version, stage_names=STAGES):
    """段ごとの規則の並び(apply_events.py の os.walk と同じ順)と、ファイルごとの情報。"""
    names = git(repo, "ls-tree", "-r", "--name-only", f"ver/{version}",
                *[f"patches/{s}" for s in stage_names]).split()
    stages = {stage: [] for stage in stage_names}
    files = {}

    def order(path):
        parts = path.split("/")
        # 同じフォルダのファイルが先、下のフォルダは後(os.walk の順)
        return [(1, p) if i < len(parts) - 1 else (0, p) for i, p in enumerate(parts)]

    for path in sorted((n for n in names if n.endswith(".rules")), key=order):
        source = path[len("patches/"):]
        read = read_old_b if source.split("/")[0] in STAGES_B else read_old
        rules, tail = read(git(repo, "show", f"ver/{version}:{path}"), version, source)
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
    """そのバージョンの木のファイルに this.<name> があればフィールド。"""
    lines = tree_lines(trees, version, target)

    if lines is None:
        return False

    pattern = re.compile(r"\bthis\." + re.escape(name) + r"\b(?!\s*\()")

    return any(pattern.search(line) for line in lines)


def make_vars(members, latest, trees):
    """anchor の違いが局所変数の名前だけなら (名前の並び, バージョンごとの bind, anchor の雛形)。違えば None。"""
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
    """隣り合うバージョンの対応。{newer の番号: older の番号}"""
    left = set(range(len(older)))
    right = set(range(len(newer)))
    out = {}

    def unique(test, same_file=True):
        cand = defaultdict(list)
        back = defaultdict(list)
        by_target = defaultdict(list)

        for j in sorted(right):
            by_target[newer[j].target if same_file else None].append(j)

        for i in sorted(left):
            for j in by_target[older[i].target if same_file else None]:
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

    # 2〜6。5 以外は同じ file の中だけで探す
    unique(lambda a, b: renames_only(a, b, trees) == "all")
    unique(lambda a, b: a.akey() == b.akey())
    unique(lambda a, b: renames_only(a, b, trees) == "anchor")
    unique(lambda a, b: any(a.body()) and a.body() == b.body())
    unique(lambda a, b: a.target != b.target and a.full()[1:] == b.full()[1:], same_file=False)
    unique(lambda a, b: label(a) and label(a) == label(b))

    return out


LABEL = re.compile(r"dev\.shifu\.[\w.]*?([A-Z]\w*)\.(\w+)\s*\(")


def label(rule):
    """本体が呼ぶ Shifu のメソッドの集合。"""
    return frozenset(LABEL.findall("\n".join(rule.before + rule.after)))


class Chain:
    """バージョンをまたいで同じ規則。members は古い順。"""

    def __init__(self, stage):
        self.stage = stage
        self.members = []


def is_comment(line):
    """空白を除くと // で始まる行と、/* 〜 */ だけの行。"""
    text = line.strip()

    return text.startswith("//") or (text.startswith("/*") and text.endswith("*/"))


def range_of(versions, present):
    """present(連続したバージョンの並び)を version range に。調べたバージョンの端は開いておく。"""
    low = None if present[0] == versions[0] else present[0]
    high = None if present[-1] == versions[-1] else present[-1]

    return rulefile.Range(low, high)


LINES = {}


def tree_lines(trees, version, target):
    """そのバージョンの木のファイルの行。木が無ければ None。"""
    key = (trees.get(version), target)

    if key not in LINES:
        path = os.path.join(trees.get(version) or "", target.replace("/", os.sep))
        LINES[key] = None

        if trees.get(version) and os.path.isfile(path):
            with open(path, encoding="utf-8") as handle:
                LINES[key] = handle.read().split("\n")

    return LINES[key]


SPANS = {}


def spans(trees, rule):
    """書式 A の前の木での、anchor の (先頭, 末尾) の並び。見つからなければ空。"""
    if id(rule) not in SPANS:
        SPANS[id(rule)] = find_spans(trees, rule)

    return SPANS[id(rule)]


def find_spans(trees, rule):
    lines = tree_lines(trees, rule.version, rule.target)

    if lines is None:
        return []

    want = list(rule.akey())
    stripped = [line.strip() for line in lines]

    return [(start, start + len(want) - 1) for start in range(len(stripped) - len(want) + 1)
            if stripped[start] == want[0] and stripped[start:start + len(want)] == want]


def walk_key(source):
    """apply_events.py の os.walk の順: 同じフォルダのファイルが先、下のフォルダは後。"""
    parts = source.split("/")

    return [(1, p) if i < len(parts) - 1 else (0, p) for i, p in enumerate(parts)]


def same_result(lines, first, second):
    """書式 B の規則を first の順と second の順で当てて、どちらも当たり、同じ中身になるか。"""
    def run(order):
        for rule in order:
            hits = anchors.find_replace(lines_now[0], rule.anchor)

            if len(hits) != rule.count:
                return None

            lines_now[0] = anchors.replace_at(lines_now[0], rule.anchor, rule.before, hits)

        return lines_now[0]

    lines_now = [lines]
    one = run(first)
    lines_now = [lines]

    return one is not None and one == run(second)


def order_conflicts(versions, per_version, chains, layout, trees, stages=STAGES):
    """同じ行に差し込む 2 つの規則の順が、元のブランチとまとめた後で入れ替わるもの。(Chain, バージョン) の並び。

    trees は {段: {バージョン: 木}}。書式 B の段は、同じファイルの規則の順が入れ替わり、そのバージョンの木で
    入れ替えた順に当てると結果が変わる(または確かめられない)ものの、順が入れ替わる組の全部。
    """
    rank = {}

    for source, placed in layout.items():
        for index, chain in enumerate(placed):
            rank[id(chain)] = (walk_key(source), index)

    owner = {id(m): chain for chain in chains for m in chain.members}
    out = []

    for version in versions:
        for stage in stages:
            groups = defaultdict(list)

            for position, rule in enumerate(per_version[version][stage]):
                groups[rule.target].append((position, rule))

            for target, group in groups.items():
                if len(group) < 2:
                    continue

                if stage in STAGES_B:
                    placed = [r for _, r in sorted(group, key=lambda pr: rank[id(owner[id(pr[1])])])]
                    lines = tree_lines(trees[stage], version, target)

                    if placed == [r for _, r in group] or                             (lines is not None and same_result(lines, [r for _, r in group], placed)):
                        continue

                where = [(p, r, [] if stage in STAGES_B else spans(trees[stage], r)) for p, r in group]

                for k, (p1, r1, s1) in enumerate(where):
                    for p2, r2, s2 in where[k + 1:]:
                        same_start = r1.before and r2.before and {a for a, _ in s1} & {a for a, _ in s2}
                        same_end = r1.after and r2.after and {b for _, b in s1} & {b for _, b in s2}

                        if stage not in STAGES_B and not (same_start or same_end):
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


def aligned(a, b, strip):
    """2 つの節の違いが局所変数の名前だけなら、局所変数の位置で揃う (a の名前, b の名前) の並び。"""
    if strip:
        a = [line.strip() for line in a]
        b = [line.strip() for line in b]

    if len(a) != len(b):
        return None

    places = local_positions(a)
    pairs = []

    for n, (x, y) in enumerate(zip(a, b)):
        tx, ty = tokens(x.strip()), tokens(y.strip())

        # 字下げは字句に入らないので別に比べる
        if len(tx) != len(ty) or (not strip and x[:len(x) - len(x.lstrip())] != y[:len(y) - len(y.lstrip())]):
            return None

        for i, (p, q) in enumerate(zip(tx, ty)):
            if (n, i) in places and re.match(r"[A-Za-z_]", q):
                pairs.append((p, q))
            elif p != q:
                return None

    return pairs


SECTIONS = (("anchor", True), ("before", False), ("after", False))


def name_classes(members, trees):
    """バージョンごとの局所変数の名前を、隣のバージョンの節と字句で揃うところでつなぐ。

    {(バージョン, 名前): placeholder の名前}。バージョンによって名前が違う組だけを返す。名前は組の中で一番新しいバージョンの名前。
    1 つのバージョンで 2 つの名前が同じ組に入るもの、フィールドの名前が入るものは返さない。
    """
    parent = {}

    def root(node):
        while parent.setdefault(node, node) != node:
            parent[node] = parent[parent[node]]
            node = parent[node]

        return node

    for a, b in zip(members, members[1:]):
        for attr, strip in SECTIONS:
            pairs = aligned(getattr(a, attr), getattr(b, attr), strip)

            for p, q in pairs or ():
                parent[root((a.version, p))] = root((b.version, q))

    order = {m.version: k for k, m in enumerate(members)}
    target = {m.version: m.target for m in members}
    groups = defaultdict(list)

    for node in list(parent):
        groups[root(node)].append(node)

    text = "\n".join(line for m in members for line in m.anchor + m.before + m.after)
    out = {}
    taken = set()

    for nodes in sorted(groups.values(), key=lambda ns: -max(order[v] for v, _ in ns)):
        versions = [v for v, _ in nodes]

        if len({name for _, name in nodes}) < 2 or len(set(versions)) != len(versions):
            continue

        if any(is_field(trees, v, target[v], name) for v, name in nodes):
            continue

        canon = max(nodes, key=lambda node: order[node[0]])[1]
        name, n = canon, 1

        while name in taken or re.search(r"(?<![\w$])\$" + re.escape(name) + r"(?![\w$])", text):
            n += 1
            name = f"{canon}{n}"

        taken.add(name)

        for node in nodes:
            out[node] = name

    return out


def template_lines(lines, bind):
    """bind({placeholder: 名前})の名前で、局所変数の位置にあるものを $placeholder に。使った名前の集合も返す。"""
    inverse = {value: key for key, value in bind.items()}
    out = template_of(lines, inverse)

    return out, rulefile.used(out, bind)


class Unified:
    def __init__(self, chain, versions, trees):
        self.dropped_vars = False
        members = chain.members
        latest = members[-1]
        self.form = "B" if chain.stage in STAGES_B else "A"
        self.lead = latest.lead
        self.members = members
        present = [m.version for m in members]
        self.versions = None if len(present) == len(versions) else range_of(versions, present)
        self.fields = {}

        classes = name_classes(members, trees)
        per = {}

        for m in members:
            bind = {name: ident for (v, ident), name in classes.items() if v == m.version}
            anchor, names = template_lines(m.anchor, bind)

            if names and not self.resolves(m, anchor, names, trees, self.form):
                self.dropped_vars = True
                anchor, names = m.anchor, set()

            bind = {name: bind[name] for name in names}
            per[m.version] = {
                "file": m.target,
                "anchor": anchor,
                "insert": template_lines(m.before, bind)[0],
                "insert-after": template_lines(m.after, bind)[0],
                "count": m.count,
                "method": m.methods,
            }

        names = sorted(set(classes.values()))

        for key in ("file", "method", "anchor", "insert", "insert-after", "count"):
            # anchor は前後の空白を落として比べる(照合と同じ)。insert はコメントの行と空行を除いて比べる。
            # 書くのは同じものの中で一番新しいバージョンの形。同じものが飛び飛びのバージョンにあれば 1 つの variant
            if key == "anchor":
                same = lambda x: tuple(line.strip() for line in x)  # noqa: E731
            elif key in ("insert", "insert-after"):
                same = lambda x: tuple(line for line in x if line.strip() and not is_comment(line))  # noqa: E731
            else:
                same = lambda x: tuple(x) if isinstance(x, list) else x  # noqa: E731
            parts = {}

            for m in members:
                value = per[m.version][key]
                parts.setdefault(same(value), []).append((m, value))

            if len(parts) == 1:
                self.fields[key] = [(None, value)]
            else:
                self.fields[key] = [(rulefile.covering([m.version for m, _ in part], versions), part[-1][1])
                                    for part in parts.values()]

        used = set()

        for key in ("anchor", "insert", "insert-after"):
            for _, lines in self.fields[key]:
                used |= rulefile.used(lines, names)

        # 名前は anchor に最初に出る順
        first = "\n".join(line for _, lines in self.fields["anchor"] for line in lines)
        self.vars = sorted(used, key=lambda name: first.find("$" + name))

        # 無い insert / method は空、無い count は 1 と同じなので書かない
        for key in ("insert", "insert-after", "method"):
            self.fields[key] = [(r, v) for r, v in self.fields[key] if v]

        self.fields["count"] = [(r, v) for r, v in self.fields["count"] if v != 1]

        if len(members) == 1:
            self.kind = "single"
        elif self.has_range():
            self.kind = "vars+range" if self.vars else "range"
        else:
            self.kind = "vars" if self.vars else "same"

    @staticmethod
    def resolves(m, anchor, names, trees, form="A"):
        """placeholder にした anchor が、そのバージョンの木で 1 つの名前の組に定まるか(複数か所にならないか)。"""
        lines = tree_lines(trees, m.version, m.target)

        if lines is None:
            return True

        try:
            if form == "B":
                anchors.match_replace(lines, anchor, names, m.count)
            else:
                anchors.match_anchor(lines, anchor, names, m.count)
        except LookupError as problem:
            # 書式 A の前の木に無い行(前の段が足す行)なら、木では確かめられない
            return str(problem) == "0 か所"

        return True

    def has_range(self):
        return any(r is not None for key in self.fields for r, _ in self.fields[key])


def link(versions, per_version, trees, stages=STAGES):
    """段ごとの Chain の並び。"""
    chains = []

    for stage in stages:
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
    """出力のファイルごとの規則の並び。置き場所は一番新しいバージョンのファイル。

    並びは新しいバージョンの並びを基にし、新しいバージョンに無い規則は、そのバージョンの並びで直前にある規則の後に入れる。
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

    # 大文字小文字だけ違う名前は Windows では同じファイルになる。新しいバージョンの名前に寄せ、古い方の規則を前に置く
    newest = {}

    for version in versions:
        for source in files_by_version[version]:
            newest[source.lower()] = source

    merged = defaultdict(list)

    for source in sorted(out, key=lambda name: name != newest.get(name.lower(), name)):
        merged[newest.get(source.lower(), source)][:0] = out[source]

    return merged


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

        for range_, methods in rule.fields.get("method", []):
            out.extend(f"method{' @' + str(range_) if range_ else ''}: {one}" for one in methods)

        names = {"anchor": "replace", "insert": "with"} if getattr(rule, "form", "A") == "B" else {}

        for key in ("anchor", "insert", "insert-after"):
            for range_, lines in rule.fields[key]:
                write_body(out, names.get(key, key), range_, lines)

        for range_, value in rule.fields["count"]:
            out.append(f"count{' @' + str(range_) if range_ else ''}: {value}")

    if tail:
        out.append("")
        out.extend(tail)

    return "\n".join(out) + "\n"


def main():
    args = sys.argv[1:]
    stages = STAGES
    by_stage = defaultdict(dict)

    while "--tree" in args:
        at = args.index("--tree")
        head, _, root = args[at + 1].partition("=")
        stage, _, version = head.rpartition(":")

        for one in [stage] if stage else STAGES:
            by_stage[one][version] = root

        del args[at:at + 2]

    if "--stages" in args:
        at = args.index("--stages")
        stages = tuple(args[at + 1].split(","))
        del args[at:at + 2]

    out_root = args[0]
    versions = args[1:]
    repo = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    per_version = {}
    files_by_version = {}
    stats = defaultdict(int)
    stats["top"] = []

    for version in versions:
        per_version[version], files_by_version[version] = load_version(repo, version, stages)

    chains = [chain for stage in stages for chain in link(versions, per_version, by_stage[stage], (stage,))]
    layout = place(versions, chains, files_by_version)

    # 同じ行に差し込む規則の順が元と入れ替わるなら、そのバージョンの対応を切る(順が出力の違いになる)
    while True:
        conflicts = order_conflicts(versions, per_version, chains, layout, by_stage, stages)

        if not conflicts:
            break

        done = set()

        for chain, rule in conflicts:
            if (id(chain), rule.version) in done or chain not in chains:
                continue

            done.add((id(chain), rule.version))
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
            one = Unified(chain, versions, by_stage[chain.stage])
            unified.append(one)
            count(stats, one, versions, f"{source}#{len(unified)}")

        path = os.path.join(out_root, source.replace("/", os.sep))
        os.makedirs(os.path.dirname(path), exist_ok=True)

        with open(path, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(write_file(unified, tails.get(source, [])))

    stats["統合前の延べ数"] = sum(len(rules) for v in versions for rules in per_version[v].values())
    top = stats.pop("top")

    for key in sorted(stats):
        print(f"{key}: {stats[key]}")

    print("variant の多い規則:")

    for total, rule_id in sorted(top, reverse=True)[:10]:
        print(f"  {total} {rule_id}")


def count(stats, one, versions, rule_id):
    """統計を数える。"""
    members = one.members
    stats["規則"] += 1
    stats["種類 " + one.kind] += 1

    if len(members) == len(versions) and one.kind == "same":
        stats["全部のバージョンにあって中身が同じ"] += 1

    if one.versions:
        stats["versions: を付けた"] += 1

    if one.dropped_vars:
        stats["placeholder をやめた(複数か所)"] += 1

    for key in ("anchor", "insert", "insert-after", "method", "file", "count"):
        stats[f"variant 数 {key} {len(one.fields[key]):2d}"] += 1

    total = sum(len(one.fields[key]) for key in ("anchor", "insert", "insert-after", "method", "file", "count"))
    stats.setdefault("top", []).append((total, rule_id))


if __name__ == "__main__":
    main()
