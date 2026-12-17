"""ver/* ブランチの前の段(access、shim、hand、shim-skip.txt)を、全バージョン共通にまとめる。

    python tools/rules/migrate_pre.py <出力の patches> <出力の versions> <版>...

<版> は古い順。ブランチ ver/<版> の patches を git から読む。narrow は書式 B なので migrate.py で
まとめる(--stages narrow)。

まとめ方は書式 A、B と同じで、全部の版で同じものは 1 つ、違うものは version range で並べる。
  - access(書式 C)は、ファイル(members.rules など)ごとに、規則を (対象, 種類, 宣言の行, count) で
    隣り合う版と対応づける(difflib の対応。並びは元の版と同じに保つ)。続けて、同じ対象・種類・宣言の
    名前で版が重ならない規則を 1 つにまとめ、違う欄(line、count)を version range の variant にする
  - shim と hand(書式 D)は、.add のパスごとに、塊を (目印, 本体) で対応づける。本体が違えば
    別の塊として並べ、目印の後に ` @<範囲>` を付ける。塊の並びは、どの版でも元の並びと同じになる
  - shim-skip.txt は行ごとに対応づけ、一部の版にしか無い行の後に ` @<範囲>` を付ける
範囲は、その版の集まりが続いていないときは続いている区間ごとに分ける。範囲の端は、調べた版の
最古と最新なら開いておく。置き場所は新しい版のファイル。

hand の「読んだ位置」のコメント(`// 読んだ位置` で始まる行と、同じ字下げで `//` の後に空白が 2 つ以上
続く行)は、読んだものを Paper の作業場(version.toml の paper)で確かめられたら本体から外して
versions/<版>/sources.lock に移す。確かめられないもの(パスが作業場の git に無い、commit が無い、
読んだ位置以外の説明が混ざっている)は本体に残し、標準出力に並べる。
"""

import difflib
import io
import os
import re
import subprocess
import sys
import tarfile
import tomllib
from collections import defaultdict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import prestage  # noqa: E402
import rulefile  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def git(repo, *args, check=True):
    return subprocess.run(["git", "--no-optional-locks", "-C", repo] + list(args),
                          capture_output=True, check=check)


def read_branch(version):
    """ブランチの patches/access、shim、hand と shim-skip.txt。{パス: 中身}(patches からの相対)。"""
    names = git(REPO, "ls-tree", "--name-only", f"ver/{version}", "patches/access", "patches/shim",
                "patches/hand", "patches/shim-skip.txt").stdout.decode().split()
    out = {}

    if not names:
        return out

    data = git(REPO, "archive", "--format=tar", f"ver/{version}", *names).stdout

    with tarfile.open(fileobj=io.BytesIO(data)) as archive:
        for member in archive.getmembers():
            if member.isfile():
                out[member.name[len("patches/"):]] = archive.extractfile(member).read().decode("utf-8")

    return out


def runs(members, versions):
    """版の集まりを、versions の並びで続いている区間に分ける。"""
    out = []

    for version in versions:
        if version in members:
            if out and versions.index(out[-1][-1]) == versions.index(version) - 1:
                out[-1].append(version)
            else:
                out.append([version])

    return out


def range_of(run, versions, within=None):
    """続いた版の並びの範囲。端が within(既定は versions)の端なら開く。全部なら None。"""
    within = within or versions
    low = None if run[0] == within[0] else run[0]
    high = None if run[-1] == within[-1] else run[-1]

    if low is None and high is None:
        return None

    return f"{low or ''}..{high or ''}"


def merge(sequences):
    """版ごとの並び [(版, [(鍵, 中身)])] を 1 つの並び [(鍵, {版: 中身})] にまとめる。

    並べる順は新しい版から。どの版でも、その版の要素の並びは元の並びのまま残る。
    """
    unified = []

    for version, sequence in sequences:
        keys = [key for key, _ in unified]
        matcher = difflib.SequenceMatcher(None, keys, [key for key, _ in sequence], autojunk=False)
        out = []
        i = j = 0

        for a, b, size in matcher.get_matching_blocks():
            out.extend(unified[i:a])
            out.extend((key, {version: item}) for key, item in sequence[j:b])

            for k in range(size):
                unified[a + k][1][version] = sequence[b + k][1]
                out.append(unified[a + k])

            i, j = a + size, b + size

        unified = out

    return unified


# 書式 C -------------------------------------------------------------------------------------


class Access:
    """ブランチの access の規則 1 つ。"""

    def __init__(self, target, head, line, lead):
        self.target = target
        self.head = head
        self.line = line
        self.count = 1
        self.implements = None
        self.lead = lead

    def key(self):
        return (self.target, self.head, self.line, self.count, self.implements)


def read_access(text):
    """widen_access.py の parse と同じ読み方。(規則の並び, 最後の規則の後のコメント)。"""
    rules = []
    target = None
    pending = None
    lead = []

    for raw in text.split("\n"):
        stripped = raw.strip()

        if pending:
            if not stripped:
                continue

            if pending == "implements":
                rules[-1].implements = stripped
            else:
                rules.append(Access(target, pending, raw.rstrip(), lead))
                lead = []

            pending = None
            continue

        if stripped.startswith("#") or (not stripped and lead):
            lead.append(raw.rstrip())
        elif stripped.startswith("file:"):
            target = stripped[len("file:"):].strip()
        elif stripped in ("line:", "unfinal:", "implements:"):
            pending = stripped[:-1]
        elif stripped.startswith("count:"):
            rules[-1].count = int(stripped[len("count:"):])
        elif stripped:
            raise SystemExit(f"access の読めない行: {stripped}")

    # 最初の規則の前のコメントのうち、最後の段落より前はファイルの見出し
    head = []

    if rules and "" in rules[0].lead:
        cut = len(rules[0].lead) - rules[0].lead[::-1].index("")
        head, rules[0].lead = rulefile.trim(rules[0].lead[:cut]), rules[0].lead[cut:]

    return head, rules, rulefile.trim(lead)


ACCESS_NAME = re.compile(r"[\w$]+(?=\s*[;=(])")


def decl_key(rule):
    """同じ宣言かを見る鍵。名前と引数の数。名前が取れない(型の宣言)なら修飾子を落とした行。"""
    text = rule.line.strip()
    hit = ACCESS_NAME.search(text)

    if not hit:
        return re.sub(r"\b(?:public|protected|private|final|static|abstract)\s+", "", text)

    arity = text[hit.end():].split(")")[0].count(",") if "(" in text[hit.end():hit.end() + 2] else -1

    return (hit.group(0), arity)


def unify_access(per_version, versions):
    """{ファイル名: (見出し, 規則の並び [{版: Access}], 末尾のコメント)}。"""
    out = {}
    names = sorted({name for files in per_version.values() for name in files})

    for name in names:
        sequences = [(v, [(rule.key(), rule) for rule in per_version[v].get(name, ([], [], []))[1]])
                     for v in reversed(versions)]
        unified = [members for _, members in merge(sequences)]
        # 同じ宣言で版が重ならないものを 1 つにまとめる。間に同じ対象の規則があれば動かさない
        done = []

        for members in unified:
            one = next(iter(members.values()))
            ident = (one.target, one.head, decl_key(one))
            absorbed = False

            for earlier in reversed(done):
                first = next(iter(earlier.values()))

                if ((first.target, first.head, decl_key(first)) == ident and not set(earlier) & set(members)
                        and len(runs(set(earlier) | set(members), versions)) == 1):
                    earlier.update(members)
                    absorbed = True
                    break

                if first.target == one.target:
                    break

            if not absorbed:
                done.append(members)

        rules = [{v: members[v] for v in run} for members in done for run in runs(members, versions)]
        newest = next(per_version[v][name] for v in reversed(versions) if name in per_version[v])
        out[name] = (newest[0], rules, newest[2])

    return out


def write_access(head, rules, tail, versions):
    out = list(head)

    for members in rules:
        mine = [v for v in versions if v in members]
        newest = members[mine[-1]]

        if out:
            out.append("")

        out.extend(rulefile.trim(list(newest.lead)))
        whole = range_of(mine, versions)

        if whole:
            out.append(f"versions: {whole}")

        out.append(f"file: {newest.target}")

        for key, value, default in (("line", lambda r: r.line, object()), ("count", lambda r: r.count, 1),
                                    ("implements", lambda r: r.implements, None)):
            groups = split_by(mine, lambda v: value(members[v]))

            for run in groups:
                got = value(members[run[0]])

                if got == default:
                    continue

                at = range_of(run, versions, mine) if len(groups) > 1 else None
                label = newest.head if key == "line" else key
                field = f"{label} @{at}:" if at else f"{label}:"

                if key == "count":
                    out.append(f"{field} {got}")
                else:
                    out.append(field)
                    out.append("    " + got)

    if tail:
        out.append("")
        out.extend(tail)

    return "\n".join(out) + "\n"


def split_by(versions, value):
    """続いた版のうち、value が同じ区間ごとの並び。"""
    out = []

    for version in versions:
        if out and value(out[-1][-1]) == value(version):
            out[-1].append(version)
        else:
            out.append([version])

    return out


# 書式 D -------------------------------------------------------------------------------------

READ_HEAD = re.compile(r"^(\s+)// 読んだ位置")
COMMENT = re.compile(r"^(\s*)//(.*)$")


class Raw:
    """ブランチの .add の塊 1 つ。span は目印の次の行から次の目印の前までの行(1 文字目の // も含む)。"""

    def __init__(self, owner, name, span):
        self.owner = owner
        self.name = name
        self.span = span
        # 外した「読んだ位置」: [(本体での位置, 元の行, 読んだものの並び)]
        self.units = []
        self.kept = []

    def body(self):
        return [line for line in self.span if not line.startswith("//")]

    def key(self):
        return (self.owner, self.name, tuple(self.body()))


def read_add(text):
    """(先頭の行, 塊の並び)。目印は rulefile.parse_add と同じに見る。"""
    head = []
    blocks = []

    for line in text.split("\n"):
        mark = rulefile.ADD_MARK.match(line.strip())

        if mark:
            blocks.append(Raw(mark.group(1), mark.group(2), []))
        elif blocks:
            blocks[-1].span.append(line)
        else:
            head.append(line)

    return head, blocks


def units_in(span):
    """span の中の「読んだ位置」の塊。(先頭の行, 末尾の次の行) の並び。"""
    out = []
    i = 0

    while i < len(span):
        head = READ_HEAD.match(span[i])

        if not head:
            i += 1
            continue

        j = i + 1

        while j < len(span):
            match = COMMENT.match(span[j])

            if not match or match.group(1) != head.group(1):
                break

            if not (READ_HEAD.match(span[j]) or re.match(r"^\s{2,}\S", match.group(2))):
                break

            j += 1

        out.append((i, j))
        i = j

    return out


SHA = r"[0-9a-f]{7,40}"
LABEL = re.compile(
    r"^(?:(?:Paper\s+)?(?P<root>vanilla-src/minecraft/java|paper-server/src/minecraft/java)\s+(?P<sha4>" + SHA + r")\s+"
    r"|(?P<label>Paper-Server|paper-server|Paper|vanilla-src|vanilla)"
    r"(?:\s*\(\s*(?:HEAD|Initial)?\s*(?P<sha1>" + SHA + r")?\s*\)\s*"
    r"|\s+(?:HEAD\s+)?(?P<sha2>" + SHA + r")(?:\s*\((?:Initial|HEAD)\))?\s*"
    r"|@(?P<sha3>" + SHA + r")\s+"
    r"|\s+の\s+(?:HEAD:)?"
    r"|\s+HEAD:"
    r"|\s+HEAD\s+"
    r"|\s+\d+(?:\.\d+)+\s+"
    r"|\s+))?")
PATH = re.compile(r"^(?P<path>[\w$./-]+?\.(?:java\.patch\.cb|java\.patch|java))"
                  r"(?::(?P<lines>\d+(?:-\d+)?(?:(?:,|、)\s*\d+(?:-\d+)?)*))?"
                  r"(?:\s*[(（](?P<note>[^)）]*)[)）])?")
SEP = re.compile(r"^(?:\s*(?:、|,|/)\s*|\s+)")


def parse_unit(lines):
    """「読んだ位置」の行から、読んだものの並び [(label, sha, path, 行, 注記)]。読めなければ None。"""
    text = []

    for number, line in enumerate(lines):
        body = line.strip()[2:]
        match = re.match(r"^ 読んだ位置(?:[(（][^)）]*[)）])?\s*[:：]\s*", body)

        if match:
            body = body[match.end():]
        elif number == 0:
            return None

        text.append(body.strip())

    rest = " ".join(text).strip()
    out = []

    while rest:
        label = LABEL.match(rest)
        tail = rest[label.end():]
        path = PATH.match(tail)

        if not path:
            return None

        sha = label.group("sha1") or label.group("sha2") or label.group("sha3") or label.group("sha4")
        where = (label.group("root") + "/" if label.group("root") else "") + path.group("path")
        out.append((label.group("label"), sha, where, path.group("lines"), path.group("note")))
        rest = tail[path.end():]
        sep = SEP.match(rest)
        rest = rest[sep.end():] if sep else rest

        if rest and not (LABEL.match(rest).end() or PATH.match(rest)):
            return None

    return out or None


class Workspace:
    """Paper の作業場(読むだけ)。読んだものを (commit, 作業場からのパス) に直す。"""

    def __init__(self, conf):
        self.version = conf["mc"]
        self.root = conf["paper"]
        self.layout = conf["layout"]
        self.tree = conf["tree"]
        self.subject = conf["base_subject"]
        self.cache = {}

    def base(self):
        """vanilla の基点 commit(tools/rules/pretree.py と同じ見つけ方)。"""
        if "base" not in self.cache:
            log = git(os.path.join(self.root, self.tree), "log", "--format=%H %s").stdout.decode("utf-8")
            self.cache["base"] = next((line.split(" ", 1)[0] for line in log.splitlines()
                                       if line.endswith(self.subject)), None)

        return self.cache["base"]

    def commit(self, repo, sha):
        key = (repo, sha)

        if key not in self.cache:
            got = git(os.path.join(self.root, repo), "rev-parse", "--verify", "--quiet", f"{sha}^{{commit}}",
                      check=False)
            self.cache[key] = got.stdout.decode().strip() if got.returncode == 0 else None

        return self.cache[key]

    def exists(self, repo, commit, rel):
        key = (repo, commit, rel)

        if key not in self.cache:
            got = git(os.path.join(self.root, repo), "cat-file", "-e", f"{commit}:{rel}", check=False)
            self.cache[key] = got.returncode == 0

        return self.cache[key]

    def where(self, label, path):
        """(repo, repo の中のパス) の候補。repo は作業場からの相対('' は作業場そのもの)。"""
        if self.layout == "classic":
            server, vanilla = "Paper-Server", self.tree
        else:
            server, vanilla = "", self.tree

        out = []

        if path.startswith("vanilla-src/minecraft/java/"):
            out.append((vanilla, path[len("vanilla-src/minecraft/java/"):]))
        elif path.startswith("paper-server/src/minecraft/java/"):
            out.append((vanilla, path[len("paper-server/src/minecraft/java/"):]))
        elif path.startswith("paper-server/"):
            out.append(("", path))
        elif path.startswith("patches/sources/"):
            out.append(("", "paper-server/" + path))
        elif label in ("vanilla", "vanilla-src") and path.startswith("net/"):
            out.append((vanilla, path))
        elif label in ("Paper-Server", "paper-server", "Paper") and path.startswith("src/main/java/"):
            out.append((server, path if self.layout == "classic" else "paper-server/" + path))
        elif label in ("Paper-Server",) and path.startswith(("net/", "org/", "io/", "com/")):
            out.append((server, "src/main/java/" + path if self.layout == "classic" else "paper-server/src/main/java/" + path))

        return out

    def read(self, label, sha, path):
        """'<commit> <作業場からのパス>' か None。"""
        for repo, rel in self.where(label, path):
            # vanilla の木の HEAD は Paper のパッチを当てた後なので、commit の無い vanilla は基点で読む
            commit = self.commit(repo, sha) if sha else self.base() if repo == self.tree else self.commit(repo, "HEAD")

            if commit and self.exists(repo, commit, rel):
                return f"{commit} {repo + '/' if repo else ''}{rel}"

        return None


NAMED = re.compile(r"[(（](?:Paper\s+)?(\d+(?:\.\d+)+)[)）]")


def convert(raw, workspace, report, where, others):
    """raw の span から確かめられた「読んだ位置」を外し、raw.units に移す。"""
    spans = units_in(raw.span)
    removed = set()

    for start, end in spans:
        lines = raw.span[start:end]
        parsed = parse_unit(lines)
        reads = []

        for label, sha, path, numbers, note in parsed or []:
            got = workspace.read(label, sha, path)
            elsewhere = ""

            # ほかの版から写したコメントは、括弧で書いてある版か、commit のある版の作業場で確かめる
            named = [others[v] for v in NAMED.findall(" ".join(lines)) if v in others]
            rest = [w for v, w in others.items() if sha and w not in named]

            for other in ([] if got else named + rest):
                got = other.read(label, sha, path)

                if got:
                    elsewhere = f" @{other.version}"
                    break

            if got is None:
                reads = None
                break

            reads.append(got + (f":{numbers.replace('、', ',').replace(' ', '')}" if numbers else "")
                         + elsewhere + (f" ({note})" if note else ""))

        if not parsed or reads is None:
            report.append((where, lines))
            continue

        # 本体での位置: span のうち本体に入る行(1 文字目の // でない行)で、外した行を除いて数える
        at = sum(1 for k, line in enumerate(raw.span[:start])
                 if not line.startswith("//") and k not in removed)
        raw.units.append((at, lines, reads))
        removed.update(range(start, end))

    raw.span = [line for k, line in enumerate(raw.span) if k not in removed]


def unify_adds(stage, per_version, versions, workspaces):
    """{パス: (先頭の行, [(塊の版の並び, {版: Raw})])}、外せなかった読んだ位置の並び。"""
    report = []
    out = {}
    paths = sorted({p for files in per_version.values() for p in files if p.startswith(stage + "/")})

    for path in paths:
        sequences = []

        for version in reversed(versions):
            text = per_version[version].get(path)

            if text is None:
                continue

            _, blocks = read_add(text)

            if stage == "hand":
                for raw in blocks:
                    convert(raw, workspaces[version], report, f"{version} {path} {raw.owner}.{raw.name}",
                            {v: w for v, w in workspaces.items() if v != version})

            sequences.append((version, [(raw.key(), raw) for raw in blocks]))

        unified = [members for _, members in merge(sequences)]

        if not unified:
            continue

        head = next(read_add(per_version[v][path])[0] for v in reversed(versions) if path in per_version[v])
        entries = [(run, members) for members in unified for run in runs(members, versions)]
        out[path] = (head, gather(entries))

    return out, report


def gather(entries):
    """同じ目印の塊を寄せる。間にある塊の版が重ならないときだけ動かす(どの版でも並びは変わらない)。"""
    out = []

    for run, members in entries:
        raw = members[run[0]]
        mine = set(run)
        at = len(out)

        for k in range(len(out) - 1, -1, -1):
            other = out[k][1][out[k][0][0]]

            if (other.owner, other.name) == (raw.owner, raw.name):
                at = k + 1
                break

            if mine & set(out[k][0]):
                break

        out.insert(at, (run, members))

    return out


def write_add(head, entries, versions):
    out = list(head)

    for run, members in entries:
        raw = members[run[-1]]
        at = range_of(run, versions)
        out.append(f"// {raw.owner}.{raw.name}" + (f" @{at}" if at else ""))
        out.extend(raw.span)

    return "\n".join(out)


# shim-skip.txt ------------------------------------------------------------------------------


def unify_skips(per_version, versions):
    have = [v for v in versions if "shim-skip.txt" in per_version[v]]
    sequences = [(v, [(line, line) for line in per_version[v]["shim-skip.txt"].split("\n")])
                 for v in reversed(have)]
    out = []

    for key, members in merge(sequences):
        text = key.strip()

        if text and not text.startswith("#"):
            for run in runs(members, versions):
                at = range_of(run, versions)
                out.append(key + (f" @{at}" if at else ""))
        elif not (text == "" and out and out[-1].strip() == ""):
            out.append(key)

    return "\n".join(rulefile.trim(out)) + "\n"


# 本体 ---------------------------------------------------------------------------------------


def main():
    out_patches, out_versions, *versions = sys.argv[1:]
    per_version = {}
    workspaces = {}

    for version in versions:
        per_version[version] = read_branch(version)

        with open(os.path.join(REPO, "versions", version, "version.toml"), "rb") as handle:
            workspaces[version] = Workspace(tomllib.load(handle))

    stats = defaultdict(int)

    # access
    access = {v: {} for v in versions}

    for version in versions:
        for path, text in per_version[version].items():
            if path.startswith("access/") and path.endswith(".rules"):
                access[version][path] = read_access(text)

    for path, (head, rules, tail) in unify_access(access, versions).items():
        target = os.path.join(out_patches, path.replace("/", os.sep))
        os.makedirs(os.path.dirname(target), exist_ok=True)

        with open(target, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(write_access(head, rules, tail, versions))

        count(stats, "access", [set(members) for members in rules], versions)

    stats["access 延べ"] = sum(len(r) for v in versions for _, r, _ in access[v].values())

    # shim と hand
    report = []

    for stage in prestage.ADDS:
        unified, missed = unify_adds(stage, per_version, versions, workspaces)
        report.extend(missed)
        sources = defaultdict(list)

        for path, (head, entries) in unified.items():
            text = write_add(head, entries, versions)
            target = os.path.join(out_patches, path.replace("/", os.sep))
            os.makedirs(os.path.dirname(target), exist_ok=True)

            with open(target, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(text)

            blocks = rulefile.parse_add(text, path)
            assert len(blocks) == len(entries), path

            for block, (run, members) in zip(blocks, entries):
                for version in run:
                    for at, lines, reads in members[version].units:
                        sources[version].append(prestage.Source(block.id, at, reads, lines))

            count(stats, stage, [set(run) for run, _ in entries], versions,
                  [f"{b.source}#{b.owner}.{b.name}" for b in blocks])

        stats[f"{stage} 延べ"] = sum(len(read_add(t)[1]) for v in versions
                                     for p, t in per_version[v].items() if p.startswith(stage + "/"))

        if stage == "hand":
            for version in versions:
                with open(prestage.sources_path(os.path.join(out_versions, version)), "w",
                          encoding="utf-8", newline="\n") as handle:
                    handle.write(prestage.format_sources(version, sources[version]))

            stats["sources.lock に移した読んだ位置"] = sum(len(s) for s in sources.values())

    with open(os.path.join(out_patches, "shim-skip.txt"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write(unify_skips(per_version, versions))

    variants = stats.pop("variants", {})

    for key in sorted(stats):
        print(f"{key}: {stats[key]}")

    print("variant の多い塊:")

    for one, total in sorted(variants.items(), key=lambda kv: -kv[1])[:5]:
        print(f"  {total} {one}")

    print(f"外せなかった読んだ位置: {len(report)}")

    for where, lines in report:
        print(f"  {where}")

        for line in lines:
            print(f"    {line.strip()}")


def count(stats, stage, sets, versions, ids=None):
    stats[f"{stage} 統合後"] += len(sets)
    stats[f"{stage} 全部の版で同じ"] += sum(1 for s in sets if len(s) == len(versions))
    stats[f"{stage} version range を使った"] += sum(1 for s in sets if len(s) != len(versions))
    stats[f"{stage} 1 版だけ"] += sum(1 for s in sets if len(s) == 1)

    for one in ids or ():
        stats.setdefault("variants", defaultdict(int))[one] += 1


if __name__ == "__main__":
    main()
