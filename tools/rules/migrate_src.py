"""ver/* ブランチの Java のソース(src/event、src/paper、shifu-bootstrap、shifu-events)を、全バージョン共通の 1 つに
まとめる。書き方は tools/rules/srctree.py。

    python tools/rules/migrate_src.py <出力の木> <出力の versions> <バージョン>...

<バージョン> は古い順。ブランチ ver/<バージョン> の git 管理下のファイルを git の object から読む。

まとめ方は前の段(migrate_pre.py の書式 D)と同じで、全部のバージョンで同じものは 1 つ、違うものは version range を
付けて並べる。
  - Java のファイルは、型の頭(説明のコメントから型の宣言の `{` の行まで)と、クラスの直下のメンバーを単位にする。
    単位を (名前, コード) で隣り合うバージョンと対応づけ(difflib。並びは元のバージョンと同じに保つ)、
    コードはコメントの行と空行を除いた行。コードが同じでコメントや空行が違うものは、次の「コメントの違い」で
    1 つにするか、variant に分ける
  - それ以外の行(package、import、型の閉じ括弧、Java でないファイル)は行ごとに対応づける
  - 置く場所は新しいバージョンのもの。中身が同じで飛び飛びのバージョンにあるものは 1 つにまとめ、範囲は
    続いている区間をカンマで並べる

コメントの違い。コードが同じ単位で、コメントの違いがそのバージョンの名前だけ(`1.14 の Paper は` と
`1.14.1 の Paper は`)のものは、バージョンの名前を消して 1 つにする(rephrase。消し方は SELF の rule)。
rule に合わない言い方なら variant に分けたままにする。ほかの違い(意味の違うコメント、空行)も variant に分ける。

「読んだ位置」のコメントは、前の段の hand と同じく、読んだものを Paper の作業場(version.toml の paper)で確かめ
られたら本体から外して versions/<バージョン>/sources.lock に移す(migrate_pre.read_wide)。対象は行の頭から
書いた `// 読んだ位置`、`* 読んだ位置`、`* <p>読んだ位置` と、その続きの行。確かめられないもの、文の途中にあるもの、
前置きと後ろの行にあるものは本体に残し、理由と一緒に標準出力に並べる。
"""

import collections
import difflib
import os
import re
import subprocess
import sys
import tomllib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import migrate_pre  # noqa: E402
import prestage  # noqa: E402
import rulefile  # noqa: E402
import srctree  # noqa: E402

REPO = migrate_pre.REPO


def read_branch(version):
    """{パス: 中身}。ブランチ ver/<version> の DIRS の下の、git 管理下のファイル。"""
    listing = subprocess.run(["git", "--no-optional-locks", "-C", REPO, "ls-tree", "-r", "-z", f"ver/{version}", "--",
                              *srctree.DIRS], capture_output=True, check=True).stdout.decode("utf-8")
    entries = []

    for line in listing.split("\0"):
        if line:
            meta, path = line.split("\t", 1)
            entries.append((path, meta.split()[2]))

    data = subprocess.run(["git", "--no-optional-locks", "-C", REPO, "cat-file", "--batch"], capture_output=True,
                          check=True, input="".join(sha + "\n" for _, sha in entries).encode()).stdout
    out = {}
    at = 0

    for path, _ in entries:
        newline = data.index(b"\n", at)
        size = int(data[at:newline].split()[2])
        out[path] = data[newline + 1:newline + 1 + size].decode("utf-8")
        at = newline + 1 + size + 1

    return out


# 読んだ位置 ----------------------------------------------------------------------------------

READ_START = re.compile(r"^(?P<lead>\s*)(?P<mark>//|\*)\s?(?P<p><p>)?\s*読んだ位置")
JAVADOC = re.compile(r"^(\s*)\*(?!/)\s?(.*)$")
LINE_COMMENT = re.compile(r"^(\s*)//(.*)$")
CJK = migrate_pre.CJK


def ref_like(text):
    """続きの行らしいか。括弧と {@code} の外に日本語が無い。"""
    outside = re.sub(r"[(（][^)）]*[)）]?|\{@\w+[^}]*\}?", "", text)

    return bool(text) and not CJK.search(outside)


def read_spans(lines):
    """lines の中の「読んだ位置」の塊。[(先頭, 末尾の次, 残す理由か None)]。"""
    out = []
    i = 0

    while i < len(lines):
        start = READ_START.match(lines[i])

        if not start:
            i += 1
            continue

        javadoc = start.group("mark") == "*"
        j = i + 1

        while j < len(lines):
            if javadoc:
                match = JAVADOC.match(lines[j])
                body = match.group(2).strip() if match else None
            else:
                match = LINE_COMMENT.match(lines[j])
                body = match.group(2) if match and match.group(1) == start.group("lead") else None

                if body is not None and not re.match(r"^\s{2,}\S", body):
                    body = None

                body = body.strip() if body is not None else None

            if body is None or not body or READ_START.match(lines[j]) or body.startswith(("@", "<p>")):
                break

            # javadoc の続きは読んだものらしい行だけ。// の続きは字下げで決まる(migrate_pre.units_in と同じ)
            if javadoc and not ref_like(body):
                break

            j += 1

        reason = None

        if j < len(lines):
            follow = JAVADOC.match(lines[j]) if javadoc else None

            if javadoc and follow and follow.group(2).strip() and not READ_START.match(lines[j]) \
                    and not follow.group(2).strip().startswith(("@", "<p>")):
                reason = "次の行の文に続く"

        out.append((i, j, reason))
        i = j

    return out


def as_line_comments(lines):
    """javadoc の「読んだ位置」の行を、migrate_pre.read_wide が読む `//` の書き方に直す。"""
    out = []

    for number, line in enumerate(lines):
        body = re.sub(r"^\s*(?://|\*)\s?", "", line)
        body = re.sub(r"^<p>\s*", "", body)
        out.append("// " + body if number == 0 else "//   " + body.strip())

    return out


class History:
    """migrate_pre.History と同じく、コメントの行を足した commit の件名の頭のバージョン。

    行ごとに git log -S を回すと 1 回 4 秒かかるので、DIRS の履歴を 1 回だけ読み、足した行(前後の空白を
    落としたもの)ごとに一番古い commit を覚える。
    """

    def __init__(self):
        self.first = None

    def version(self, line):
        if self.first is None:
            self.first = {}
            log = subprocess.run(["git", "--no-optional-locks", "-C", REPO, "log", "--all", "-p",
                                  "--format=commit-of-history %ct %s", "--", *srctree.DIRS],
                                 capture_output=True, check=True).stdout.decode("utf-8", "replace")
            commit = None

            for row in log.splitlines():
                if row.startswith("commit-of-history "):
                    stamp, _, subject = row[len("commit-of-history "):].partition(" ")
                    commit = (int(stamp), subject)
                elif row.startswith("+") and not row.startswith("+++") and commit:
                    text = row[1:].strip()

                    if text not in self.first or commit < self.first[text]:
                        self.first[text] = commit

        found = self.first.get(line.strip())
        hit = re.match(r"^(\d+(?:\.\d+)+)\s*[:：]", found[1]) if found else None

        return hit.group(1) if hit else None


class Reads:
    """読んだ位置を確かめる。結果はコメントの行の並びごとに覚える。"""

    def __init__(self, versions):
        self.workspaces = {}

        for version in versions:
            with open(os.path.join(REPO, "versions", version, "version.toml"), "rb") as handle:
                self.workspaces[version] = migrate_pre.Workspace(tomllib.load(handle))

        self.history = History()
        self.cache = {}

    def check(self, version, lines):
        key = (version, tuple(lines))

        if key not in self.cache:
            others = {v: w for v, w in self.workspaces.items() if v != version}
            self.cache[key] = migrate_pre.read_wide(as_line_comments(lines), self.workspaces[version], others,
                                                    self.history)

        return self.cache[key]


def take_reads(lines, version, reads, report, where):
    """lines から確かめられた「読んだ位置」を外す。(残りの行, [(at, 元の行, 読んだもの)])。"""
    keep = list(lines)
    moved = []

    for start, end, reason in reversed(read_spans(lines)):
        unit = lines[start:end]

        if reason is None and reads is not None:
            got, reason = reads.check(version, unit)
        else:
            got = None
            reason = reason or "確かめていない"

        if got is None:
            report.append((where, version, unit, reason))
            continue

        del keep[start:end]
        moved.append((start, unit, got))

    moved.reverse()
    shift = 0
    out = []

    for start, unit, got in moved:
        out.append((start - shift, unit, got))
        shift += len(unit)

    return keep, out


# 単位 ---------------------------------------------------------------------------------------


def code_of(lines):
    code = srctree.scan(lines)

    return tuple(line for line, text in zip(lines, code) if text.strip())


class Unit:
    """1 つのバージョンの、メンバー 1 つか型の頭。"""

    def __init__(self, segment, lines, version):
        self.kind = segment.kind
        self.owner = segment.owner
        self.name = segment.name
        self.lines = lines
        self.version = version
        self.reads = []
        self.key = ("H", self.owner, self.name) if self.kind == "header" else \
            ("M", self.owner, self.name, code_of(lines))


class Line:
    """1 つのバージョンの、メンバーの外の行 1 つ。"""

    def __init__(self, text, version):
        self.text = text
        self.version = version
        self.key = ("L", text)


def placeholder(lines, version):
    """コードの行の文字列 "<mc>" を "$mc" にする(Main の DEFAULT_MINECRAFT_VERSION)。"""
    code = srctree.scan(lines)
    quoted = '"' + version + '"'

    return [line.replace(quoted, '"$mc"') if text.strip() and quoted in line else line
            for line, text in zip(lines, code)]


def items_of(path, text, version, reads, report, stats):
    """1 つのバージョンのファイルを、Line と Unit の並びにする。"""
    out = []

    for segment in srctree.segments(path, placeholder(text.split("\n"), version)):
        if isinstance(segment, srctree.Lines):
            for start, end, _ in read_spans(segment.lines):
                report.append((path, version, segment.lines[start:end], "メンバーの外の行にある"))

            out.extend(Line(line, version) for line in segment.lines)
            continue

        keep, moved = take_reads(segment.lines, version, reads, report,
                                 f"{path} {segment.owner}.{segment.name}")
        unit = Unit(segment, keep, version)
        unit.reads = moved
        stats["読んだ位置を移した"] += len(moved)
        out.append(unit)

    return out


def gather(entries):
    """同じ名前の単位を寄せる(migrate_pre.gather と同じ。どのバージョンでも並びは変わらない)。"""
    out = []

    for run, members in entries:
        item = members[run[0]]
        mine = set(run)
        at = len(out)

        if isinstance(item, Unit):
            for k in range(len(out) - 1, -1, -1):
                other = out[k][1][out[k][0][0]]

                if isinstance(other, Unit) and (other.kind, other.owner, other.name) == (item.kind, item.owner,
                                                                                         item.name):
                    at = k + 1
                    break

                if mine & set(out[k][0]):
                    break

        out.insert(at, (run, members))

    return out


def absorb(entries):
    """鍵が同じでバージョンが重ならない並びの要素を 1 つにまとめる(migrate_pre.absorb と同じ)。"""
    out = list(entries)
    changed = True

    while changed:
        changed = False

        for i in range(len(out)):
            for j in range(i + 1, len(out)):
                (one, first), (two, second) = out[i], out[j]

                if first[one[0]].key != second[two[0]].key or set(one) & set(two):
                    continue

                between = out[i + 1:j]
                merged = (sorted(set(one) | set(two), key=rulefile.version_key), {**first, **second})

                if not any(set(other) & set(two) for other, _ in between):
                    out[i] = merged
                    del out[j]
                elif not any(set(other) & set(one) for other, _ in between):
                    out[j] = merged
                    del out[i]
                else:
                    continue

                changed = True
                break

            if changed:
                break

    return out


def align(sequences, versions):
    """[(バージョン, [item])](新しい順) を [(バージョンの並び, {バージョン: item})] に。"""
    merged = migrate_pre.merge([(version, [(item.key, item) for item in items]) for version, items in sequences])

    return [([v for v in versions if v in members], members) for _, members in merged]


# コメントの違い ------------------------------------------------------------------------------

SELF = "\0"
# バージョンの名前の消し方。上から順に当てる。SELF はそのバージョンの名前
REPHRASE = [
    (re.compile(r"[(（]Paper \0[)）]"), ""),
    (re.compile(r"([(（])Paper \0、\s*"), r"\1"),
    (re.compile(r"(Paper-API|Paper-Server|Paper|vanilla) \0(?= ?[^\s\w])"), r"\1"),
    (re.compile(r"(Paper-API|Paper-Server|Paper|vanilla) \0 "), r"\1 "),
    (re.compile(r"\0 の "), ""),
    (re.compile(r"\0 では\s*"), ""),
]


def self_pattern(version):
    return re.compile(r"(?<![\w.])" + re.escape(version) + r"(?![\w]|\.\d)")


def self_keys(lines, versions):
    """lines の中のバージョンの名前を SELF に置いたもの。versions のうち lines に名前が出るものごとに 1 つ。"""
    out = set()

    for version in versions:
        pattern = self_pattern(version)

        if any(pattern.search(line) for line in lines):
            out.add(tuple(pattern.sub(SELF, line) for line in lines))

    return out


def rephrase(lines):
    """SELF を消した行。消し方の決まりに合わない SELF が残れば None。"""
    out = []

    for line in lines:
        for pattern, repl in REPHRASE:
            line = pattern.sub(repl, line)

        if SELF in line:
            return None

        out.append(line)

    return out


def resolve_unit(run, members, stats, notes):
    """単位の 1 つの並び(コードが同じ)を variant に分ける。[(バージョンの並び, 行, {バージョン: Unit})]。

    コメントの違いがバージョンの名前だけなら rephrase で 1 つにする。そうでなければ variant に分ける。
    """
    groups = {}

    for version in run:
        groups.setdefault(tuple(members[version].lines), []).append(version)

    if len(groups) == 1:
        lines, versions = next(iter(groups.items()))
        return [(versions, list(lines), {v: members[v] for v in versions})]

    texts = list(groups)
    keys = [self_keys(text, groups[text]) for text in texts]
    parent = list(range(len(texts)))

    def find(k):
        while parent[k] != k:
            k = parent[k]

        return k

    for a in range(len(texts)):
        for b in range(a + 1, len(texts)):
            if keys[a] & keys[b]:
                parent[find(b)] = find(a)

    components = collections.defaultdict(list)

    for k in range(len(texts)):
        components[find(k)].append(k)

    out = []

    for indexes in components.values():
        done = None

        if len(indexes) > 1:
            results = set()

            for k in indexes:
                shared = [key for key in keys[k] if any(key in keys[o] for o in indexes if o != k)]
                result = rephrase(shared[0]) if shared else None
                results.add(tuple(result) if result is not None else None)

            if len(results) == 1 and None not in results:
                done = list(next(iter(results)))
                stats["コメント: バージョンの名前を消して 1 つにした塊"] += 1
                stats["コメント: そのとき 1 つにした variant"] += len(indexes)
                notes["rephrase"].append((members[run[0]], [texts[k] for k in indexes], done))
            else:
                stats["コメント: バージョンの名前だけの違いで、言い換えの決まりに合わず分けたまま"] += 1
                notes["kept-self"].append((members[run[0]], [texts[k] for k in indexes]))

        if done is not None:
            versions = sorted((v for k in indexes for v in groups[texts[k]]), key=rulefile.version_key)
            out.append((versions, done, {v: members[v] for v in versions}))
        else:
            for k in indexes:
                out.append((groups[texts[k]], list(texts[k]), {v: members[v] for v in groups[texts[k]]}))

    if len(out) > 1:
        stats["コメント: 意味が違う(か空行が違う)ので variant に分けた単位"] += 1
        stats["コメント: そのときの variant"] += len(out)
        notes["split"].append((members[run[0]], [lines for _, lines, _ in out]))

    return sorted(out, key=lambda one: rulefile.version_key(one[0][0]))


def resolve_lines(entries, present, stats, notes):
    """行の並びで、バージョンの名前だけが違う行(どれも 1 つのバージョンにだけある)を 1 つにする。"""
    out = list(entries)
    i = 0

    while i < len(out):
        run, members = out[i]
        item = members[run[0]]

        if not isinstance(item, Line) or len(run) != 1:
            i += 1
            continue

        keys = self_keys([item.text], run)
        merged = [i]
        j = i + 1

        # 全部のバージョンにある要素の手前までを見る(それより後ろの行は、その要素を越えて前へ動かせない)
        while keys and j < len(out) and len(out[j][0]) < len(present):
            other_run, other = out[j]

            if len(other_run) == 1 and isinstance(other[other_run[0]], Line) \
                    and keys & self_keys([other[other_run[0]].text], other_run) \
                    and not any(set(other_run) & set(out[k][0]) for k in range(i, j)):
                merged.append(j)

            j += 1

        if len(merged) > 1:
            key = next(iter(keys & self_keys([out[merged[1]][1][out[merged[1]][0][0]].text], out[merged[1]][0])))
            text = rephrase(key)

            if text is None:
                stats["コメント: バージョンの名前だけの違いで、言い換えの決まりに合わず分けたまま"] += 1
                notes["kept-self"].append((None, [[out[k][1][out[k][0][0]].text] for k in merged]))
            else:
                stats["コメント: バージョンの名前を消して 1 つにした塊"] += 1
                stats["コメント: そのとき 1 つにした variant"] += len(merged)
                notes["rephrase"].append((None, [[out[k][1][out[k][0][0]].text] for k in merged], text))
                versions = sorted((out[k][0][0] for k in merged), key=rulefile.version_key)
                line = {v: Line(text[0], v) for v in versions}

                for k in reversed(merged[1:]):
                    del out[k]

                out[i] = (versions, line)

        i += 1

    return out


# 書き出す -----------------------------------------------------------------------------------


def write_file(path, entries, present, versions, stats):
    """(中身, [(id, {バージョン: Unit})])。"""
    out = []
    blocks = []

    if present != versions:
        out.append(f"// {os.path.basename(path)} @{rulefile.covering(present, versions)}")

    def range_of(run):
        return None if run == present else rulefile.covering(run, versions)

    current = None
    last_line = False

    for run, members in entries:
        item = members[run[0]]

        if isinstance(item, Line):
            want = range_of(run)

            if str(want) != str(current):
                out.append("// @end" if want is None else f"// @{want}")
                current = want

            out.append(item.text)
            last_line = True
            continue

        for versions_, lines, units in item.variants:
            # 前の行がメンバーの外のコメントで塊が空行で始まらないと、そのコメントが塊に付く。前の行が
            # メンバーの外の空行だと、読むときにその空行が塊の側に入る。どちらも `// @end` で切る
            first_blank = bool(lines) and not lines[0].strip()
            loose = last_line and out[-1].strip() and not srctree.scan([out[-1]])[0].strip()
            blank = last_line and not out[-1].strip()

            if current is not None or (loose and not first_blank) or (blank and item.kind == "member"):
                out.append("// @end")
                current = None

            want = range_of(versions_)
            body = list(lines)

            if want is not None:
                at = next((k for k, line in enumerate(body) if line.strip()), 0) if item.kind == "member" else 0
                body.insert(at, f"// {item.owner}.{item.name} @{want}")

            out.extend(body)
            blocks.append((item, versions_, units))
            last_line = False

    counts = collections.Counter((item.kind, item.owner, item.name) for item, _, _ in blocks)
    seen = collections.Counter()
    ids = []

    for item, _, units in blocks:
        key = (item.kind, item.owner, item.name)
        seen[key] += 1
        ids.append((f"{path}#{item.owner}.{item.name}" + (f"#{seen[key]}" if counts[key] > 1 else ""), units))

    return "\n".join(out), ids


def unify_file(path, texts, versions, reads, report, stats, notes):
    """texts は {バージョン: 中身}(古い順)。(中身, ids, 書き出しで期待する中身 {バージョン: 行})。"""
    present = [v for v in versions if v in texts]
    sequences = [(v, items_of(path, texts[v], v, reads, report, stats)) for v in reversed(present)]
    entries = absorb(gather(align(sequences, present)))

    for run, members in entries:
        item = members[run[0]]

        if isinstance(item, Unit):
            item.variants = resolve_unit(run, members, stats, notes)

    entries = resolve_lines(entries, present, stats, notes)

    return write_file(path, entries, present, versions, stats)


# 本体 ---------------------------------------------------------------------------------------


def main():
    out_tree, out_versions, *versions = sys.argv[1:]
    per_version = {version: read_branch(version) for version in versions}
    reads = Reads(versions)
    report = []
    stats = collections.Counter()
    notes = collections.defaultdict(list)
    sources = collections.defaultdict(list)
    paths = sorted({path for files in per_version.values() for path in files})

    for path in paths:
        texts = {v: per_version[v][path] for v in versions if path in per_version[v]}
        text, ids = unify_file(path, texts, versions, reads, report, stats, notes)
        target = os.path.join(out_tree, path.replace("/", os.sep))
        os.makedirs(os.path.dirname(target), exist_ok=True)

        with open(target, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)

        for id_, units in ids:
            for version, unit in units.items():
                for at, lines, got in unit.reads:
                    sources[version].append(prestage.Source(id_, at, got, lines))

    for version in versions:
        path = prestage.sources_path(os.path.join(out_versions, version))
        old = []

        if os.path.isfile(path):
            with open(path, encoding="utf-8") as handle:
                old = [one for one in prestage.parse_sources(handle.read(), path) if not srctree.is_src(one)]

        with open(path, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(prestage.format_sources(version, old + sources[version]))

    stats["sources.lock に移した読んだ位置"] = sum(len(one) for one in sources.values())

    for key in sorted(stats):
        print(f"{key}: {stats[key]}")

    print(f"本体に残した読んだ位置: {len(report)}")

    for reason, total in collections.Counter(one[3] for one in report).most_common():
        print(f"  {total} {reason}")

    for where, version, lines, reason in report:
        print(f"  {version} {where}: {reason}")

        for line in lines:
            print(f"    {line.strip()}")

    for key, title in (("rephrase", "バージョンの名前を消して 1 つにしたコメント"),
                       ("kept-self", "バージョンの名前だけの違いで、言い換えの決まりに合わず分けたまま"),
                       ("split", "意味が違う(か空行が違う)ので variant に分けた単位")):
        print(f"{title}: {len(notes[key])}")

        for one in notes[key]:
            unit = one[0]
            print(f"  {unit.owner + '.' + unit.name if unit else '(行)'}")

            for lines in one[1]:
                changed = [line.strip() for line in lines if not all(line in other for other in one[1])]
                print("    - " + " / ".join(changed[:3])[:300])

            if key == "rephrase":
                print("    = " + " / ".join(line.strip() for line in one[2] if line not in one[1][0])[:300])


if __name__ == "__main__":
    main()
