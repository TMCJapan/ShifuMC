"""新しい Minecraft のバージョンへ rule を移すときの道具。

    python tools/shifu.py port new <新> --from <旧> [--commit <sha>]
    python tools/shifu.py port check <新> --from <旧>
    python tools/shifu.py port split <rule の id> <新> [<欄> ...]

new は versions/<新>/ を <旧> から作る。paper_commit は PaperMC の API の最新の build の commit(--commit で指定
できる)。extra-locals-allowed.txt は <旧> の写し。載っている場所が出なくなったら
tools/make/check_extra_locals.py が知らせる。lock と sources.lock は作らない。

check は <新> に当たる rule を全段、止まらずに照合し、build/<新>/port/port.md に一覧を書く。作業場
(tools/make/setup.sh)が要る。<旧> の木は resolve と同じく versions/<旧>/local.toml で探す。
要求(required-members.txt)は build/<新>/ のものを使い、closure.sh を回す前で空なら build/<旧>/ のものを使う。
一覧に書くのは次の 3 つ。
  - 当たらない rule と、<新> の木での候補。候補を見せるだけで、anchor は書き換えない(発火が別の場所に
    付いても気づけなくなる)
  - 当たるが、囲むメソッドの中身が <旧> と違う rule
  - Paper の patch に増えた発火のうち、Shifu の rule が出していないもの。発火はファイルとメソッドで <旧> と比べ、
    同じファイルの中で移っただけのものは増えたと見ない。rule が出しているかは、発火層とアダプタ層のメソッドの
    呼び出しをたどって、作っているイベントで見る。たどれないものは一覧に残る
行番号は build/<新>/port/vanilla(書式 A の前の段まで当てた木)のもの。patches/adapter は build/<新>/port/adapter。

split は rule の variant のうち <新> を含むものを <新> の直前のバージョンで閉じ、同じ中身の `@<新>..` を後ろに足す。
欄を省くと照合する欄(anchor、replace、line、unfinal)を分ける。`versions:` は変えず、その範囲を欄の範囲に使う。
file を分けると、その file を引き継ぐ後ろの rule も同じ variant を見る。書式 D は塊の目印を分ける。足す塊は同じ
目印の最後の塊の後ろに置く。目印が 1 つだけだった塊は id に #1 が付くので、versions/*/ の lock の id も直す。
"""

import collections
import difflib
import json
import os
import re
import shutil
import subprocess
import sys
import tomllib
import urllib.request

import anchors
import prestage
import pretree
import rulefile
import srctree

ROOT = pretree.ROOT
PATCHES = pretree.PATCHES
BUILDS = "https://fill.papermc.io/v3/projects/paper/versions/{version}/builds"


def versions():
    return sorted(os.listdir(os.path.join(ROOT, "versions")), key=rulefile.version_key)


def read(path):
    with open(path, encoding="utf-8") as handle:
        return handle.read()


def write(path, text):
    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write(text)


# new ------------------------------------------------------------------------------------------


def latest_commit(version):
    request = urllib.request.Request(BUILDS.format(version=version), headers={"User-Agent": "port-tool/1.0"})

    with urllib.request.urlopen(request) as answer:
        builds = json.load(answer)

    # 1 つの build に commit が 2 つ以上あるときは時刻が最後のもの
    newest = max(builds, key=lambda one: one["id"])

    return max(newest["commits"], key=lambda one: one["time"])["sha"]


def new(version, old, commit=None):
    rulefile.version_key(version)
    source = pretree.version_dir(old)
    dest = pretree.version_dir(version)

    if os.path.exists(dest):
        raise SystemExit(f"versions/{version} がもうある")

    commit = commit or latest_commit(version)

    if not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise SystemExit(f"commit は 40 桁で渡す: {commit}")

    text = read(os.path.join(source, "version.toml"))
    text = text.replace(f"# Minecraft {old}。", f"# Minecraft {version}。")
    text = re.sub(r'^mc = .*$', f'mc = "{version}"', text, flags=re.M)
    text = re.sub(r'^paper_commit = .*$', f'paper_commit = "{commit}"', text, flags=re.M)
    os.makedirs(dest)
    write(os.path.join(dest, "version.toml"), text)
    allowed = os.path.join(source, "extra-locals-allowed.txt")

    if os.path.isfile(allowed):
        shutil.copyfile(allowed, os.path.join(dest, "extra-locals-allowed.txt"))

    local = os.path.join(source, "local.toml")

    if os.path.isfile(local):
        write(os.path.join(dest, "local.toml"), read(local).replace(f"/build/{old}/", f"/build/{version}/"))

    print(f"versions/{version}: paper_commit {commit}")
    print(f"次: SHIFU_VERSION={version} sh tools/make/setup.sh")

    return 0


# 木に当てて、当たった行をたどる ------------------------------------------------------------------


class Hit:
    """当たった rule 1 件。at は段の前の木(before)での行(0 始まり)。Shifu が入れた行に当たったら None。"""

    def __init__(self, rule, stage, at, text):
        self.rule = rule
        self.stage = stage
        self.at = at
        # 名前を入れた anchor
        self.text = text


class Trace:
    """1 つのバージョンの rule を、止まらずに全段照合した結果。"""

    def __init__(self):
        self.hits = {}
        # (段, rule の id, rule か None, 理由)
        self.problems = []
        # 塊の id -> (塊, 入れなかった理由か None)
        self.adds = {}
        # 書式 A の前の段まで当てた木と、アダプタ層の木の、ファイルの中身
        self.before = None
        self.adapter = None
        self.files = {}

    def tree(self, stage):
        return self.adapter if stage == anchors.ADAPTER else self.before

    def file(self, stage, target):
        """before の File。ファイルが無ければ None。"""
        key = (stage == anchors.ADAPTER, target)

        if key not in self.files:
            try:
                self.files[key] = File(self.tree(stage).get(target).split("\n"))
            except LookupError:
                self.files[key] = None

        return self.files[key]


class Origins:
    """ファイルの行ごとに、元の木での行。入れた行は None。"""

    def __init__(self):
        self.of = {}

    def get(self, tree, target):
        if target not in self.of:
            self.of[target] = list(range(tree.get(target).count("\n") + 1))

        return self.of[target]

    def insert(self, tree, target, inserts):
        """inserts は {行: 入れる行の数}。行の前に入れる。tree を書き換える前に呼ぶ。"""
        out = []
        old = self.get(tree, target)

        for number, one in enumerate(old + [None]):
            out.extend([None] * inserts.get(number, 0))
            out.append(one)

        self.of[target] = out[:-1]


def select(rules, version, stage, trace):
    """version に当たる rule。file か anchor の variant が無いものは trace.problems に入れる。"""
    out = []

    for rule in rules:
        if not rule.applies(version):
            continue

        try:
            out.append(rule.select(version))
        except LookupError as problem:
            trace.problems.append((stage, rule.id, None, str(problem)))

    return out


def reason(problem, rule):
    """LookupError の文から、前置きの id とファイル名を落とす。"""
    text = str(problem)

    for head in (f"{rule.id}: ", f"{rule.target}: ", f"{rule.target} で "):
        text = text.removeprefix(head)

    return text


def trace_replace(tree, selected, stage, trace, origins):
    """書式 B の段。当たらない rule を飛ばして、同じファイルの残りを当てる。"""
    pending = selected
    entries = {}

    while pending:
        # 止まったファイルは書き換わらない。止まった rule を除いて当て直す
        for target in {rule.target for rule in pending}:
            if os.path.isfile(tree.path(target)):
                origins.get(tree, target)

        done, problems = anchors.apply_replace_stage(tree, pending, entries, resolving=True)
        stopped = {}

        for problem in problems:
            id_, _, text = problem.partition(": ")
            stopped[id_] = text

        for rule in pending:
            if rule.id in stopped:
                trace.problems.append((stage, rule.id, rule, reason(stopped[rule.id], rule)))
            elif rule.target in done:
                entry = entries[rule.id]
                of = origins.of[rule.target]
                hits = [number - 1 for number in entry.lines]
                trace.hits[rule.id] = Hit(rule, stage, [of[number] for number in hits], entry.anchor)

                if len(rule.anchor) > 1 or len(rule.before) > 1:
                    for number in reversed(hits):
                        of[number:number + len(rule.anchor)] = [of[number]] * len(rule.before)

        pending = [rule for rule in pending if rule.target not in done and rule.id not in stopped]


def trace_insert(tree, selected, stage, label, trace, origins):
    """書式 A の段。"""
    for target, group in anchors.by_target(selected).items():
        found = {}

        try:
            text = tree.get(target)
        except LookupError as problem:
            trace.problems.extend((stage, rule.id, rule, reason(problem, rule)) for rule in group)
            continue

        lines = text.split("\n")
        of = origins.get(tree, target)

        for rule in group:
            try:
                hits, bind = anchors.match_anchor(lines, rule.anchor, rule.vars, rule.count)
            except LookupError as problem:
                trace.problems.append((stage, rule.id, rule, str(problem)))
                continue

            anchor = rulefile.substitute(rule.anchor, bind)
            found[rule.id] = anchors.Entry(rule.id, target, anchors.sha1_of(text), [n + 1 for n in hits], bind, anchor)
            trace.hits[rule.id] = Hit(rule, stage, [of[number] for number in hits], anchor)

        applied = [rule for rule in group if rule.id in found]

        try:
            anchors.apply_stage(tree, applied, found, label)
        except LookupError as problem:
            # 囲む形の片方だけが当たると中括弧が合わない。そのファイルのこの段は入れずに進む
            if len(applied) == len(group):
                trace.problems.append((stage, target, None, str(problem)))

            continue

        inserts = collections.Counter()

        for rule in applied:
            for number in found[rule.id].lines:
                if rule.before:
                    inserts[number - 1] += len(rule.before) + 1

                if rule.after:
                    inserts[number - 1 + len(rule.anchor)] += len(rule.after)

        # 元の行は変わらないので、書き換えた後の木から数え直さずに入れた行だけを足す
        origins.insert(tree, target, inserts)


def choose(version):
    """前の段と anon 以降の、version に当たる rule。(前の段の {段: 並び}, {段: 並び}, 選べなかった分の Trace)。"""
    trace = Trace()
    pre = prestage.load_rules(PATCHES)
    path = prestage.sources_path(pretree.version_dir(version))
    sources = []

    if os.path.isfile(path):
        sources = [one for one in prestage.parse_sources(read(path), path) if not srctree.is_src(one)]

    chosen = prestage.selected({**pre, "access": [], "narrow": []}, version, sources)

    for stage in ("access", "narrow"):
        chosen[stage] = select(pre[stage], version, stage, trace)

    rules = anchors.load_rules(PATCHES)

    return chosen, {stage: select(rules[stage], version, stage, trace) for stage, _ in anchors.STAGES}, trace


def run(base, adapter, chosen, selected, trace, save=False):
    """base と adapter の木で全段を照合する。save なら、書式 A の前の段まで当てた中身を base に書く。"""
    tree = anchors.Tree(base)
    origins = Origins()
    pre_hits = []

    for rule in sorted(chosen["access"], key=lambda one: one.target):
        found = []

        try:
            prestage.run_access(tree, [rule], found)
        except LookupError as problem:
            trace.problems.append(("access", rule.id, rule, reason(problem, rule)))
            continue

        trace.hits[rule.id] = Hit(rule, "access", [number - 1 for number in found[0].lines], rule.anchor)
        pre_hits.append(trace.hits[rule.id])

    trace_replace(tree, chosen["narrow"], "narrow", trace, origins)
    pre_hits.extend(trace.hits[rule.id] for rule in chosen["narrow"] if rule.id in trace.hits)
    old = chosen["version"] in prestage.OLD_ADDS

    for stage in prestage.ADDS:
        yields = prestage.yields_for(chosen) if stage == "shim" else set()

        for target, group in prestage.groups_by_target(chosen[stage]).items():
            found = []

            if os.path.isfile(tree.path(target)):
                origins.get(tree, target)

            prestage.run_adds(tree, group, yields, found, old)
            inserts = collections.Counter()

            for block, entry in zip(group, found):
                trace.adds[block.id] = (block, entry.skip)

                if entry.at is not None:
                    inserts[entry.at - 1] += len(prestage.inserted(block))

            if inserts:
                origins.insert(tree, target, inserts)

    # access と narrow の行を、前の段まで当てた木の行に直す
    back = {target: {one: number for number, one in reversed(list(enumerate(of))) if one is not None}
            for target, of in origins.of.items()}

    for hit in pre_hits:
        if hit.rule.target in back:
            hit.at = [back[hit.rule.target].get(number) for number in hit.at]

    if save:
        prestage.write(tree)

    trace.before = anchors.Tree(base)
    trace.before.text = dict(tree.text)
    trace.adapter = anchors.Tree(adapter)
    trees = {True: anchors.Tree(adapter), False: tree}
    marks = {True: Origins(), False: Origins()}

    for stage, label in anchors.STAGES:
        side = stage == anchors.ADAPTER

        if label is None:
            trace_replace(trees[side], selected[stage], stage, trace, marks[side])
        else:
            trace_insert(trees[side], selected[stage], stage, label, trace, marks[side])

    return trace


# 候補を探す -----------------------------------------------------------------------------------


class Member:
    """メソッド、欄など。start と end は行(0 始まり、end は含まない)。"""

    def __init__(self, name, start, end):
        self.name = name
        self.start = start
        self.end = end


def members(lines):
    """メンバーの並び。入れ子の型は、中のメンバーまで分ける。読めない型は 1 つのメンバーのまま。"""
    out = []

    def walk(part, at, owner):
        for one in srctree.parse_java(part):
            if isinstance(one, srctree.Member) and one.kind == "member":
                name = f"{owner or one.owner}.{one.name}"
                code = " ".join(srctree.scan(one.lines))
                kind = srctree.TYPE_KEYWORD.search(code)

                # `new Foo() {` や本体の中の class ではなく、メンバーそのものが型の宣言
                if kind and kind.group(1) == one.name and not re.search(r"[=(;{]", code[:kind.start()].split(")")[-1]):
                    inner = len(out)

                    try:
                        walk(one.lines, at, name)
                    except ValueError:
                        del out[inner:]
                        out.append(Member(name, at, at + len(one.lines)))
                else:
                    out.append(Member(name, at, at + len(one.lines)))

            at += len(one.lines)

    try:
        walk(lines, 0, None)
    except ValueError:
        return []

    return out


def tokens(line):
    return collections.Counter(re.findall(r"[A-Za-z_$][\w$]*|\d+|[^\w\s]", line))


def dice(one, other):
    total = sum(one.values()) + sum(other.values())

    return 2 * sum((one & other).values()) / total if total else 0.0


class File:
    """候補を探すファイル 1 つ。"""

    def __init__(self, lines):
        self.lines = lines
        self.stripped = [line.strip() for line in lines]
        self.members = members(lines)
        self.tokens = [tokens(line) for line in self.stripped]
        # 行の並びを比べるときの鍵。`}` のような行は前の行と組にする(どれにも合ってしまう)
        self.keys = []
        last = ""

        for line in self.stripped:
            if re.search(r"\w", line):
                last = line
                self.keys.append(line)
            else:
                self.keys.append((last, line))

    def member(self, at):
        return next((one for one in self.members if one.start <= at < one.end), None)

    def body(self, member):
        return [line for line in self.stripped[member.start:member.end] if line]


def aligned(old, new, at):
    """old の at 行に当たる new の行の範囲 (最初, 最後の次)。"""
    if not hasattr(old, "blocks") or old.blocks[0] is not new:
        matcher = difflib.SequenceMatcher(None, old.keys, new.keys, autojunk=False)
        old.blocks = (new, matcher.get_opcodes())

    for tag, i1, i2, j1, j2 in old.blocks[1]:
        if i1 <= at < i2:
            return (j1 + at - i1, j1 + at - i1 + 1) if tag == "equal" else (j1, max(j2, j1 + 1))

    return len(new.lines), len(new.lines)


class Candidate:
    def __init__(self, at, size, ratio, score):
        self.at = at
        # 行の数。1 行が何行かに分かれた(つながった)ものは、もとの anchor と違う
        self.size = size
        self.ratio = ratio
        self.score = score


# 行の数を変えて探すのは、対応する場所の前後のこの行数と、anchor の行数との差のこの範囲
NEAR = 40
RESIZE = range(-3, 10)


def candidates(want, new, old=None, at=None):
    """new の中で want(行の並び)に似た並び。old の at 行にあったものなら、前後の行の対応とメソッドの名前も見る。"""
    size = len(want)
    text = " ".join(line.strip() for line in want)
    counts = tokens(text)
    low, high = aligned(old, new, at) if old else (0, 0)
    home = old.member(at) if old else None
    rough = []

    for start in range(len(new.lines)):
        bonus = 0.0

        if old:
            away = max(low - start, start - high + 1, 0)
            bonus += 0.3 / (1 + away / 10)
            here = new.member(start)

            if home and here and here.name == home.name:
                bonus += 0.15

        for step in RESIZE if old and away < NEAR else (0,):
            end = start + size + step

            if start < end <= len(new.lines) and new.stripped[start] and (not step or new.stripped[end - 1]):
                near = dice(counts, sum(new.tokens[start:end], collections.Counter()))

                if near + bonus >= 0.5:
                    rough.append((near + bonus, start, end - start, bonus))

    rough.sort(key=lambda one: (-one[0], one[1], abs(one[2] - size)))
    out = []

    for _, start, lines, bonus in rough[:40]:
        have = " ".join(new.stripped[start:start + lines])
        ratio = difflib.SequenceMatcher(None, text, have, autojunk=False).ratio()

        if ratio == 1:
            bonus += 0.1

        if ratio + bonus >= 0.6:
            out.append(Candidate(start, lines, ratio, ratio + bonus))

    best = []

    # ずれただけの重なる候補は、良い方だけを残す
    for one in sorted(out, key=lambda one: (-one.score, abs(one.size - size), one.at)):
        if all(one.at + one.size <= other.at or other.at + other.size <= one.at for other in best):
            best.append(one)

    return best[:1] + [one for one in best[1:3] if one.ratio >= 0.4]


class Places:
    """<旧> の木のファイルが、<新> の木でどこにあるか。"""

    def __init__(self, old, new):
        self.old, self.new = old, new
        self.by_name = file_index(new.root)
        self.real = {path.lower(): path for paths in self.by_name.values() for path in paths}
        self.found = {}

    def find(self, target):
        """同じ場所のファイル(大文字と小文字だけの違いも見る)、同じ名前の 1 つだけのファイル、同じ行が一番多い
        新しいファイルの順。無ければ None。"""
        if target.lower() in self.real:
            return self.real[target.lower()]

        same = self.by_name.get(os.path.basename(target), ())

        if len(same) == 1:
            return same[0]

        if target not in self.found:
            self.found[target] = self.alike(target)

        return self.found[target]

    def alike(self, target):
        """名前の変わったファイル。<旧> に無いファイルのうち、<旧> の行の半分以上がある一番近いもの。"""
        if not os.path.isfile(self.old.path(target)):
            return None

        want = self.words(self.old.get(target))
        best = (0.5, None)

        for path in self.real.values():
            if os.path.dirname(path) == os.path.dirname(target) and not os.path.isfile(self.old.path(path)):
                share = len(want & self.words(self.new.get(path))) / len(want)
                best = max(best, (share, path), key=lambda one: one[0])

        return best[1]

    @staticmethod
    def words(text):
        return {line.strip() for line in text.split("\n") if len(line.strip()) > 1 and not line.startswith("import ")}


class Miss:
    """当たらない rule 1 件の、一覧に書く中身。"""

    def __init__(self, stage, id_, target, why):
        self.stage = stage
        self.id = id_
        self.target = target
        self.why = why
        # 移動先のファイル
        self.moved = None
        self.old_target = None
        # [(旧の行 0 始まりか None, 旧の行の並び, 候補の並び)]
        self.places = []
        self.note = None
        # 旧には無く、新しい木で同じ行が入った別のファイル [(対象, 行 0 始まり)]
        self.elsewhere = []


def file_index(root):
    out = collections.defaultdict(list)

    for base, _, names in os.walk(root):
        for name in names:
            out[name].append(os.path.relpath(os.path.join(base, name), root).replace(os.sep, "/"))

    return out


def base_of(version):
    conf = pretree.config(version)
    tree = os.path.join(pretree.workspace(version), conf["tree"])

    return tree, pretree.base_commit(tree, conf["base_subject"])


class Vanilla:
    """<旧> の作業場の vanilla の基点のファイル。now は <新> の (木の git, 基点の commit)。"""

    def __init__(self, version, new):
        self.tree, self.base = base_of(version)
        self.now = base_of(new)
        self.names = set(pretree.git_out(self.tree, "ls-tree", "-r", "--name-only", self.base).splitlines())
        self.known = {}

    def lines(self, target):
        if target not in self.names:
            return None

        if target not in self.known:
            text = pretree.git_out(self.tree, "show", f"{self.base}:{target}")
            self.known[target] = [line.strip() for line in text.splitlines()]

        return self.known[target]


def misses(old, new, vanilla):
    """当たらない rule の並び。"""
    out = []
    index = {}

    for stage, id_, rule, why in new.problems:
        hit = old.hits.get(id_)
        target = rule.target if rule else hit.rule.target if hit else id_
        miss = Miss(stage, id_, target, why)
        out.append(miss)

        if rule is None and hit is None:
            continue

        side = stage == anchors.ADAPTER

        if side not in index:
            index[side] = Places(old.tree(stage), new.tree(stage))

        where = index[side].find(target)
        miss.moved = where if where != target else None

        goal = new.file(stage, where) if where else None

        if hit is None:
            miss.places = [(None, rule.anchor, candidates(rule.anchor, goal) if goal else [])]
            continue

        miss.old_target = hit.rule.target
        source = old.file(stage, hit.rule.target)

        for at in hit.at:
            if stage in prestage.STAGES:
                # before はこの段を当てた後の木なので、行は rule のものを使う
                miss.places.append((at, hit.text, candidates(hit.text, goal, source, at) if goal else []))
                continue

            if at is None or not anchors.find_replace(source.lines[at:at + len(hit.text)], hit.text):
                miss.places.append((at, hit.text, []))
                miss.note = "旧では、前に並ぶ rule が入れた行に当たる"
                continue

            text = source.lines[at:at + len(hit.text)]
            miss.places.append((at, text, candidates(text, goal, source, at) if goal else []))

            if stage != anchors.ADAPTER:
                official = vanilla.lines(hit.rule.target)

                if official is None:
                    miss.note = "旧の対象は Paper が足したファイル"
                elif not contains(official, text):
                    miss.note = "旧の行は vanilla に無い(shim か hand が足した宣言)。要求が揃うと当たることがある"

    elsewhere([one for one in out if one.stage != anchors.ADAPTER], old, new, *vanilla.now)

    return out


def elsewhere(group, old, new, repo, commit):
    """vanilla のメソッドがほかのファイルへ移ったもの。anchor と同じ行の並びが増えたファイルが 3 つまでなら miss に
    入れる。repo と commit は <新> の vanilla の基点。"""
    wanted = collections.defaultdict(list)

    for miss in group:
        for _, text, found in miss.places[:1]:
            want = [line.strip() for line in text]
            longest = max(want, key=len)

            if not (found and found[0].ratio == 1) and len(longest) >= 20:
                wanted[longest].append((miss, want, want.index(longest)))

    if not wanted:
        return

    found = subprocess.run(["git", "-C", repo, "grep", "-l", "-F", "-f", "-", commit], capture_output=True,
                           input="\n".join(wanted).encode("utf-8")).stdout.decode("utf-8")

    for target in (line.split(":", 1)[1] for line in found.splitlines()):
        lines = [line.strip() for line in new.before.get(target).split("\n")]
        was = None

        for number, line in enumerate(lines):
            for miss, want, offset in wanted.get(line, ()):
                start = number - offset

                if target == (miss.moved or miss.target) or lines[max(start, 0):start + len(want)] != want:
                    continue

                if was is None:
                    exists = os.path.isfile(old.before.path(target))
                    was = {one.strip() for one in old.before.get(target).split("\n")} if exists else set()

                if line not in was:
                    miss.elsewhere.append((target, start))

    for miss in group:
        if len(miss.elsewhere) > 3:
            miss.elsewhere = []


def contains(lines, text):
    """access で広げた分の修飾子は見ない。"""
    want = [re.sub(r"^(public|protected|private)\s+", "", line.strip()) for line in text]
    have = [re.sub(r"^(public|protected|private)\s+", "", line) for line in lines]
    loose = [re.sub(r"\bfinal\s+", "", line) for line in have]

    return any(some[at:at + len(want)] == want for some in (have, loose) for at in range(len(some) - len(want) + 1))


def changes(old, new):
    """当たるが、囲むメソッドの中身が違うもの。[(段の組, 対象, 旧のメンバー, 新のメンバー, id の並び, 差)]。

    access は宣言の行だけを変えるので見ない。<新> 向けに中身を分けた rule も見ない。
    """
    groups = {}

    for id_, hit in new.hits.items():
        was = old.hits.get(id_)

        if hit.stage == "access" or was is None or not same_rule(was.rule, hit.rule):
            continue

        for one, two in zip(was.at, hit.at):
            if one is None or two is None:
                continue

            before = old.file(hit.stage, was.rule.target)
            after = new.file(hit.stage, hit.rule.target)
            left, right = before.member(one), after.member(two)

            if left is None or right is None:
                continue

            if left.name == right.name and before.body(left) == after.body(right):
                continue

            key = (hit.stage == anchors.ADAPTER, hit.rule.target, left.start, right.start)

            if key not in groups:
                groups[key] = (hit.rule.target, left, right, [],
                               diff(before.lines[left.start:left.end], after.lines[right.start:right.end]))

            if (id_, two) not in groups[key][3]:
                groups[key][3].append((id_, two))

    return [groups[key] for key in sorted(groups)]


def renamed(trace):
    """名前の大文字と小文字だけが変わったファイル。Windows では元の名前でも開けるので、当たらないものに入らない。
    [(rule の対象, 木にあるファイル, id の並び)]。"""
    groups = collections.defaultdict(list)

    for id_, target, side in ([(id_, hit.rule.target, hit.stage == anchors.ADAPTER) for id_, hit in trace.hits.items()]
                              + [(id_, block.target, False) for id_, (block, skip) in trace.adds.items() if skip is None]):
        groups[(side, target)].append(id_)

    out = []

    for side, tree in ((False, trace.before), (True, trace.adapter)):
        real = {path.lower(): path for paths in file_index(tree.root).values() for path in paths}
        out += [(target, real[target.lower()], ids) for (where, target), ids in sorted(groups.items())
                if where == side and real.get(target.lower(), target) != target]

    return out


def same_rule(one, other):
    return ((one.target, one.anchor, one.before, one.after, one.count)
            == (other.target, other.anchor, other.before, other.after, other.count))


def diff(one, other):
    """行の差。字下げの違いは見ない。"""
    out = list(difflib.unified_diff([line.strip() for line in one if line.strip()],
                                    [line.strip() for line in other if line.strip()], lineterm="", n=3))

    return out[2:]


# Paper のイベント -----------------------------------------------------------------------------

NEW_EVENT = re.compile(r"\bnew\s+(?:[\w.]*\.)?([A-Z]\w*Event)\s*\(")
FACTORY = "org.bukkit.craftbukkit.event.CraftEventFactory"
FACTORY_CALL = re.compile(r"\bCraftEventFactory\.(\w+)\s*\(")
# (パッケージか変数, 型, 名前)
CALL = re.compile(r"(?<![\w.])((?:[a-z]\w*\.)*)((?:[A-Z]\w*\.)*)(\w+)\s*\(")
IMPORT = re.compile(r"^import (?:static )?([\w.]+?)\.([A-Z]\w*)\b", re.M)
HUNK = re.compile(r"@@ -(\d+)")


def simple(name):
    return name.rsplit(".", 1)[-1]


class Calls:
    """発火層(src/event)とアダプタ層のメソッドが、呼び出しの先まで含めて作るイベント。

    たどるのは同じクラスのメソッドと `型.メソッド(` の呼び出し。変数を通した呼び出しはたどらない。同じ名前の
    メソッドは引数が違っても 1 つに数える。
    """

    def __init__(self, sources, adapter):
        # {クラスの完全な名前: 中身}。無ければ adapter の木のファイルを読む
        self.sources = sources
        self.adapter = adapter
        self.known = {}

    def methods(self, owner):
        """{メソッドの名前: (作るイベント, 呼ぶ (クラス, メソッド))}。ソースが無ければ空。"""
        if owner not in self.known:
            path = os.path.join(self.adapter, *owner.split(".")) + ".java"
            text = self.sources.get(owner) or (read(path) if os.path.isfile(path) else "")
            imports = {name: f"{package}.{name}" for package, name in IMPORT.findall(text)}
            table = self.known[owner] = collections.defaultdict(lambda: (set(), set()))
            lines = text.split("\n")

            for one in members(lines):
                body = "\n".join(srctree.scan(lines[one.start:one.end]))
                made, calls = table[simple(one.name)]
                made.update(NEW_EVENT.findall(body))
                calls.update(self.calls(body, owner, imports))

        return self.known[owner]

    @staticmethod
    def calls(text, owner=None, imports=None):
        """text が呼ぶ (クラスの完全な名前, メソッド)。owner は text のあるクラスで、rule の行なら None。"""
        for package, types, method in CALL.findall(text):
            name = types.split(".")[0]

            if name and package:
                yield package + name, method
            elif name and owner is None:
                yield FACTORY if name == simple(FACTORY) else f"dev.shifu.event.{name}", method
            elif name and name != simple(owner):
                yield imports.get(name, f"{owner.rpartition('.')[0]}.{name}"), method
            elif owner and (name or package in ("", "this.")):
                yield owner, method

    def events(self, text):
        """rule の行か patch の行が作るイベント。CraftEventFactory は、通ったメソッドも `CraftEventFactory.名前` で入れる。"""
        out = set(NEW_EVENT.findall(text))
        todo = list(self.calls(text))
        seen = set()

        while todo:
            one = todo.pop()

            if one in seen:
                continue

            seen.add(one)
            owner, method = one

            if owner == FACTORY:
                out.add(f"CraftEventFactory.{method}")

            if method in self.methods(owner):
                made, calls = self.methods(owner)[method]
                out |= made
                todo.extend(calls)

        return out


def patch_sections(text):
    """patch 1 つの [(対象, @@ からの行)]。"""
    out = []

    for line in text.split("\n"):
        if line.startswith("+++ "):
            out.append((line[4:].removeprefix("b/").strip(), []))
        elif line.startswith("diff --git "):
            out.append((None, []))
        elif out:
            out[-1][1].append(line)

    return [(target, lines) for target, lines in out if target]


def apply_section(lines, section):
    """(当てた中身, {section での + の行: 当てた中身での行})。前後の行が合わなければ ValueError。"""
    out = []
    marks = {}
    at = 0

    for number, line in enumerate(section):
        hunk = HUNK.match(line)

        if hunk:
            start = max(int(hunk[1]) - 1, 0)
            out += lines[at:start]
            at = start
        elif line.startswith("+"):
            marks[number] = len(out)
            out.append(line[1:])
        elif line.startswith((" ", "-")):
            if lines[at:at + 1] != [line[1:]]:
                raise ValueError(f"合わない行: {line}")

            out += lines[at:at + 1] if line[0] == " " else []
            at += 1

    return out + lines[at:], marks


class Fire:
    """Paper の patch の発火 1 行。"""

    def __init__(self, target, line, run_, section, number):
        self.target = target
        # 後ろのコメントは見ない
        self.line = line.split("//")[0].strip()
        # 続けて足した行の並び
        self.run = run_
        # sections[target] の何番目の、何行目か
        self.section = section
        self.number = number


class Fires:
    """Paper の patch が vanilla に入れる発火。"""

    def __init__(self, version, adapter):
        root = pretree.workspace(version)
        sources = os.path.join(root, pretree.config(version)["sources"])
        self.calls = Calls({}, adapter)
        self.version = version
        # 対象 -> patch の並び(当てる順)
        self.sections = collections.defaultdict(list)
        # (小文字にしたファイルの名前, イベント) -> [Fire]。移動したファイルを同じものと見る
        self.fired = collections.defaultdict(list)
        self.known = {}
        self.vanilla = None

        for folder in (sources, os.path.join(os.path.dirname(sources), "features")):
            for path, text in prestage.walk(folder, ".patch"):
                self.scan(text)

        api = os.path.join(root, "paper-api", "src", "main", "java")
        self.api = {name[:-len(".java")]: paths for name, paths in file_index(api).items()
                    if name.endswith("Event.java")}

    def events_in(self, line):
        names = set(NEW_EVENT.findall(line))

        for method in FACTORY_CALL.findall(line):
            made = self.calls.events(f"CraftEventFactory.{method}(")
            names |= {one for one in made if "." not in one} or {f"CraftEventFactory.{method}"}

        return names

    def scan(self, text):
        for target, section in patch_sections(text):
            self.sections[target].append(section)
            run_ = []

            for number, line in enumerate(section):
                if line.startswith("+"):
                    run_.append(line[1:])

                    for name in self.events_in(line[1:]):
                        fire = Fire(target, line[1:], run_, len(self.sections[target]) - 1, number)
                        self.fired[(os.path.basename(target).lower(), name)].append(fire)
                elif not line.startswith("-"):
                    run_ = []

    def load(self):
        """発火のあるファイルの、vanilla の基点の中身。"""
        tree, base = base_of(self.version)
        targets = sorted({fire.target for fires in self.fired.values() for fire in fires})
        out = subprocess.run(["git", "-C", tree, "cat-file", "--batch"], capture_output=True, check=True,
                             input="".join(f"{base}:{target}\n" for target in targets).encode("utf-8")).stdout
        self.vanilla = {}
        at = 0

        for target in targets:
            end = out.index(b"\n", at)
            head = out[at:end].split()
            at = end + 1

            if head[-1] == b"missing":
                self.vanilla[target] = []
            else:
                self.vanilla[target] = out[at:at + int(head[-1])].decode("utf-8").split("\n")
                at += int(head[-1]) + 1

    def method(self, fire):
        """発火を囲むメソッドの名前。patch を当てた中身で見る。分からなければ None。"""
        if self.vanilla is None:
            self.load()

        if fire.target not in self.known:
            lines = self.vanilla[fire.target]
            found = self.known[fire.target] = []

            for section in self.sections[fire.target]:
                try:
                    lines, marks = apply_section(lines, section)
                except ValueError:
                    break

                found.append((members(lines), marks))

        found = self.known[fire.target]

        if fire.section >= len(found):
            return None

        inside, marks = found[fire.section]
        at = marks[fire.number]

        return next((simple(one.name) for one in inside if one.start <= at < one.end), None)


def shifu_events(version, chosen, selected, trace, adapter):
    """当たった Shifu の rule と、shim と hand の塊が出すイベント。{(小文字にしたファイルの名前, イベント):
    {メソッドの名前: 数}}。Shifu が入れた行に当たる rule は、囲むメソッドが分からないので None に数える。"""
    sources = {}

    for path, source in srctree.load_sources(ROOT).items():
        if path.startswith("src/event/") and srctree.is_java(path):
            text = srctree.render(source, version, version)

            if text is not None:
                sources[path[len("src/event/java/"):-len(".java")].replace("/", ".")] = text

    calls = Calls(sources, adapter)
    out = collections.defaultdict(collections.Counter)

    def add(target, lines, methods):
        for event in calls.events("\n".join(srctree.scan(lines))):
            out[(os.path.basename(target).lower(), event)].update(methods)

    for stage, rules in selected.items():
        for rule in rules:
            if rule.id in trace.hits:
                inside = [at is not None and trace.file(stage, rule.target).member(at)
                          for at in trace.hits[rule.id].at]
                add(rule.target, rule.before + rule.after, [simple(one.name) if one else None for one in inside])

    for stage in prestage.ADDS:
        for block in chosen[stage]:
            add(block.target, block.lines, [block.name])

    return out


def added_fires(old, new, key):
    """new.fired[key] のうち、<旧> の同じファイルの発火と組にならないもの。

    同じ行(メソッドの名前が変わったか、別のメソッドへ移ったもの)と、同じメソッドの発火(行が書き換わったもの)を
    1 つずつ組にする。
    """
    left, was = list(new.fired[key]), list(old.fired.get(key, ()))
    lines = collections.Counter(fire.line for fire in left)

    # メソッドを調べるには patch を当てる。行だけで全部が組になるなら調べない
    if not was or not lines - collections.Counter(fire.line for fire in was):
        return [] if was else left

    for same in (lambda one, other: one.line == other.line and new.method(one) == old.method(other),
                 lambda one, other: one.line == other.line,
                 lambda one, other: new.method(one) and new.method(one) == old.method(other)):
        for fire in list(left):
            pair = next((other for other in was if same(fire, other)), None)

            if pair:
                left.remove(fire)
                was.remove(pair)

    return left


def uncovered(old, new, key, fires, shifu):
    """fires(added_fires の並び)のうち、Shifu が出していないもの。

    Shifu が同じメソッドで出していれば除く。<旧> にも発火のあったメソッドなら、Shifu の rule が Paper の発火の数だけ
    要る。Shifu は呼ぶ側など別のメソッドで出すこともあるので、Paper の発火の無いメソッドの rule が、残った Paper の発火の
    数だけあれば、それも除く。
    """
    paper = collections.Counter(new.method(fire) for fire in new.fired[key])
    before = {old.method(fire) for fire in old.fired.get(key, ())}
    bare = {method for method, count in paper.items()
            if method is None or shifu[method] < (count if method in before else 1)}

    spare = sum(count for method, count in shifu.items() if method and method not in paper)

    if sum(paper[method] for method in bare) <= spare:
        return []

    return [fire for fire in fires if new.method(fire) in bare]


def new_events(old, new, shifu, adapter):
    """(増えた発火で Shifu が出していないもの [(対象, [イベント], [メソッド], API に増えたイベント, 旧で同じ行があった
    対象, 足した行)], API に増えたのに patch に発火が無いもの [(イベント, API のパス, アダプタ層で作る場所)],
    出しているものの数)。"""
    missing = {}
    covered = 0
    # 発火の行 -> 旧の対象。ファイルをまたいで移っただけのものに印を付ける
    was = {fire.line: fire.target for fires in old.fired.values() for fire in fires}
    added = set(new.api) - set(old.api)

    for key in sorted(new.fired):
        fires = added_fires(old, new, key)
        left = uncovered(old, new, key, fires, shifu.get(key, collections.Counter())) if fires else []
        covered += bool(fires) and not left
        event = key[1]

        for fire in left:
            one = (fire.target, tuple(fire.run))

            if one not in missing:
                from_ = {was.get(line.split("//")[0].strip()) for line in fire.run if new.events_in(line)}
                missing[one] = (fire.target, [], [], [], None if None in from_ else sorted(from_)[0], fire.run)

            _, events, methods, fresh, _, _ = missing[one]
            method = new.method(fire)

            if event not in events:
                events.append(event)
                fresh.extend([event] if event in added else [])

            if method and method not in methods:
                methods.append(method)

    fired = {event for _, event in new.fired}
    rest = sorted(added - fired)
    made = collections.defaultdict(list)

    if rest:
        for path, text in prestage.walk(adapter, ".java"):
            for number, line in enumerate(text.split("\n"), 1):
                for event in NEW_EVENT.findall(line):
                    if event in rest:
                        made[event].append(f"{path.split('/', 1)[1]}:{number}")

    return list(missing.values()), [(event, new.api[event][0], made[event]) for event in rest], covered


# 一覧を書く -----------------------------------------------------------------------------------


def fence(lines, kind=""):
    return ["```" + kind, *lines, "```", ""]


def place_name(trace, stage, target, at):
    one = trace.file(stage, target)
    member = one.member(at) if one else None

    return f"`{target}:{at + 1}`" + (f"(`{member.name}`)" if member else "")


def report(version, old_version, required, old, new, missed, changed, adds, cases, events):
    out = [f"# {old_version} の rule を {version} に当てた結果", "",
           f"- 要求されるメンバー: `{required}`",
           f"- 行番号の木: {version} は `build/{version}/port/vanilla`(書式 A の前の段まで当てた木)、"
           f"patches/adapter は `build/{version}/port/adapter`",
           "- 一致度は行の文字の一致。候補の順は、前後の行の対応とメソッドの名前も見て決めている", "",
           f"## 当たらない rule({len(missed)} 件)", ""]

    for stage in prestage.STAGES[:2] + tuple(stage for stage, _ in anchors.STAGES):
        group = [one for one in missed if one.stage == stage]

        if not group:
            continue

        out += [f"### {stage}({len(group)} 件)", ""]

        for miss in group:
            out += [f"#### {miss.id}", "", f"- 対象: `{miss.target}`", f"- 理由: {miss.why}"]

            if miss.moved:
                out.append(f"- 移動先: `{miss.moved}`")

            if miss.note:
                out.append(f"- {miss.note}")

            for target, at in miss.elsewhere:
                out.append(f"- 同じ行が増えたファイル: {place_name(new, stage, target, at)}")

            for at, text, found in miss.places:
                if at is None:
                    out += ["- anchor", ""]
                else:
                    out += [f"- {old_version}: {place_name(old, stage, miss.old_target, at)}", ""]

                out += fence(text, "java")

                for number, one in enumerate(found, 1):
                    where = miss.moved or miss.target
                    lines = new.file(stage, where).lines[one.at:one.at + one.size]
                    out += [f"- 候補 {number}: {place_name(new, stage, where, one.at)} 一致度 {one.ratio:.2f}", ""]
                    out += fence([line for line in difflib.ndiff([x.strip() for x in text], [x.strip() for x in lines])
                                  if not line.startswith("?")], "diff")

                if not found:
                    out += ["- 候補なし", ""]

    out += [f"## shim と hand の塊({len(adds)} 件)", "",
            f"{old_version} と入り方が変わった塊。", ""]
    out += [f"- {id_}: {was or '入る'} から {now or '入る'}" for id_, was, now in adds] + [""]
    out += [f"## 名前の大文字と小文字だけが変わったファイル({len(cases)} 件)", ""]
    out += [f"- `{target}` から `{real}`: {'、'.join(ids)}" for target, real, ids in cases] + [""]
    count = len({id_ for group in changed for id_, _ in group[3]})
    out += [f"## 当たるが、メソッドの中身が変わった rule({count} 件、メソッド {len(changed)} 個)", ""]

    for target, left, right, ids, lines in changed:
        name = left.name if left.name == right.name else f"{left.name} から {right.name}"
        out += [f"### {target} {name}", ""]
        out += [f"- {id_}(行 {at + 1})" for id_, at in ids] + [""]
        out += fence(lines, "diff") if lines else []

    missing, silent, covered = events
    out += [f"## Paper が足した発火で、Shifu が出していないもの({len(missing)} か所)", "",
            f"Shifu の rule が出しているもの {covered} 件は除いた。", ""]

    for target, names, methods, fresh, from_, lines in missing:
        out += [f"### {'、'.join(names)} {target} {'、'.join(methods)}".rstrip(), ""]
        out += [f"API に増えたイベント: {'、'.join(fresh)}", ""] if fresh else []
        out += [f"{old_version} の patch では {from_} に同じ行がある。", ""] if from_ else []
        out += fence(lines, "java")

    if silent:
        out += [f"### API に増えたイベントで、patch に発火が無いもの({len(silent)} 件)", ""]
        out += [f"- {event} `{path}`: " + (", ".join(f"`{one}`" for one in made) if made else "作る場所が見つからない")
                for event, path, made in silent] + [""]

    return "\n".join(out)


def check(version, old, trees):
    """trees は <旧> の (base の木, アダプタ層の木)。"""
    paper = pretree.workspace(version)
    work = os.path.join(ROOT, "build", version, "port")
    base, adapter = os.path.join(work, "vanilla"), os.path.join(work, "adapter")
    required = pretree.required_path(version)

    if not os.path.isfile(required) or not os.path.getsize(required):
        required = pretree.required_path(old)

    for path in (base, adapter, os.path.join(work, "work")):
        if os.path.exists(path):
            shutil.rmtree(path)

    chosen, selected, trace = choose(version)
    pretree.build_base(version, base, chosen, os.path.join(work, "work"), paper, required)
    pretree.extract(paper, "HEAD:paper-server/src/main/java", adapter)
    now = run(base, adapter, chosen, selected, trace, save=True)
    was = run(*trees, *choose(old))

    for stage, id_, _, why in was.problems:
        raise SystemExit(f"{old} の木で当たらない rule がある({stage} {id_}: {why})。先に resolve {old} --check を通す")

    missed = misses(was, now, Vanilla(old, version))
    changed = changes(was, now)
    adds = [(id_, was.adds[id_][1], skip) for id_, (_, skip) in now.adds.items()
            if id_ in was.adds and was.adds[id_][1] != skip]
    adds += [(id_, None, skip) for id_, (_, skip) in now.adds.items()
             if id_ not in was.adds and skip in ("no-file", "no-body")]
    cases = renamed(now)
    fires = Fires(version, adapter)
    events = new_events(Fires(old, trees[1]), fires, shifu_events(version, chosen, selected, now, adapter), adapter)
    out = os.path.join(work, "port.md")
    write(out, report(version, old, os.path.relpath(required, ROOT).replace(os.sep, "/"), was, now, missed, changed,
                      adds, cases, events))
    counts = collections.Counter(one.stage for one in missed)
    total = len(now.hits) + len(now.problems)
    print(f"{old} から {version}: rule {total} 件")
    print(f"当たらない: {len(missed)} 件(" + "、".join(f"{stage} {count}" for stage, count in counts.items()) + ")")
    print(f"shim と hand の塊で入り方が変わった: {len(adds)} 件")
    print(f"名前の大文字と小文字だけが変わったファイル: {len(cases)} 件")
    print(f"当たるがメソッドの中身が変わった: {len({one for group in changed for one, _ in group[3]})} 件")
    print(f"Paper が足した発火で Shifu が出していない: {len(events[0])} か所、API に増えて patch に無い: {len(events[1])} 件")
    print(out)

    return was, now, missed, changed, events


# split ----------------------------------------------------------------------------------------


def split_range(range_, before, version):
    """range_ を version の前で 2 つに分ける。(閉じた範囲, version からの範囲)。分けるところが無ければ None。"""
    range_ = range_ or rulefile.Range()
    key = rulefile.version_key(version)
    left, right = [], []

    for low, high in range_.parts:
        if high is not None and rulefile.version_key(high) < key:
            left.append((low, high))
        elif low is not None and rulefile.version_key(low) >= key:
            right.append((low, high))
        else:
            left.append((low, before))
            right.append((version, high))

    if not left or not right or version not in rulefile.Range(parts=right):
        return None

    return rulefile.Range(parts=left), rulefile.Range(parts=right)


def split_rules(text, source, id_, before, version, fields):
    """書式 A、B、C のファイルの中身を分けて返す。"""
    rule = next((one for one in rulefile.parse(text, source) if one.id == id_), None)

    if rule is None:
        raise SystemExit(f"{id_} が無い")

    if not rule.applies(version):
        raise SystemExit(f"{id_} は versions: {rule.versions} で、{version} に当たらない")

    lines = text.split("\n")
    edits = []

    for field in fields or [rule.head]:
        if field not in rule.fields:
            raise SystemExit(f"知らない欄: {field}")

        hits = [one for one in rule.fields[field] if one.covers(version)]

        if not hits:
            raise SystemExit(f"{id_}: {version} に当たる {field} が無い")

        for one in hits:
            # file は後ろの rule も使うので、この rule の versions では狭めない
            got = split_range(one.range or (None if field == "file" else rule.versions), before, version)

            if got is None:
                raise SystemExit(f"{id_}: {field} はもう {version} で分かれている({one.range or rule.versions})")

            edits.append((int(one.where.rsplit(":", 1)[1]) - 1, field, *got))

    for at, field, left, right in sorted(edits, reverse=True, key=lambda one: one[0]):
        value = lines[at].split(":", 1)[1]
        end = at + 1

        if field in rulefile.BODY_KEYS:
            while end < len(lines) and (lines[end].startswith("    ") or not lines[end].strip()):
                end += 1

            while not lines[end - 1].strip():
                end -= 1

        body = lines[at + 1:end]
        lines[at:end] = [f"{field} @{left}:{value}", *body, f"{field} @{right}:{value}", *body]

    return "\n".join(lines)


def split_add(text, source, id_, before, version):
    """書式 D。(分けた中身, 新しく #1 が付く id か None)。"""
    blocks = rulefile.parse_add(text, source)
    block = next((one for one in blocks if one.id == id_), None)

    if block is None:
        raise SystemExit(f"{id_} が無い")

    got = split_range(block.range, before, version) if block.covers(version) else None

    if got is None:
        raise SystemExit(f"{id_}(範囲 {block.range})を {version} で分けられない")

    lines = text.split("\n")
    starts = [int(one.where.rsplit(":", 1)[1]) - 1 for one in blocks] + [len(lines)]

    def end_of(one):
        """塊の終わり。後ろの空行と、次の塊の説明(1 文字目からの //)は入れない。"""
        at = blocks.index(one)
        end = starts[at + 1]

        while end > starts[at] + 1 and (not lines[end - 1].strip() or lines[end - 1].startswith("//")):
            end -= 1

        return end

    at = starts[blocks.index(block)]
    last = [one for one in blocks if (one.owner, one.name) == (block.owner, block.name)][-1]
    pad = lines[at][:len(lines[at]) - len(lines[at].lstrip())]
    mark = f"{pad}// {block.owner}.{block.name} @"
    body = [line for line in lines[at + 1:end_of(block)] if not line.startswith("//")]
    end = end_of(last)
    # 塊の後ろの空行も木に入る。前からあった塊の空行の数を変えない
    blank = lines[end:starts[blocks.index(last) + 1]].count("")
    lines[end:end] = [""] * blank + [f"{mark}{got[1]}", *body]
    lines[at] = f"{mark}{got[0]}"

    return "\n".join(lines), None if block.index else id_


def split(id_, version, fields=()):
    source, _, _ = id_.partition("#")
    path = os.path.join(PATCHES, source.replace("/", os.sep))
    older = [one for one in versions() if rulefile.version_key(one) < rulefile.version_key(version)]

    if not os.path.isfile(path):
        raise SystemExit(f"patches/{source} が無い")

    with open(path, encoding="utf-8", newline="") as handle:
        text = handle.read()

    if not source.endswith(".add"):
        write(path, split_rules(text, source, id_, older[-1], version, fields))
        print(f"{id_}: {version} で分けた({', '.join(fields) or '照合する欄'})")
        return 0

    text, alone = split_add(text, source, id_, older[-1], version)
    write(path, text)
    print(f"{id_}: {version} で分けた")

    if alone:
        for one in versions():
            for name in ("pretree.lock", "sources.lock"):
                lock = os.path.join(pretree.version_dir(one), name)

                if os.path.isfile(lock) and f"\n[{alone}]\n" in read(lock):
                    write(lock, read(lock).replace(f"\n[{alone}]\n", f"\n[{alone}#1]\n"))

        print(f"versions/*/ の lock の id を {alone}#1 に直した")

    return 0
