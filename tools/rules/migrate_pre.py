"""ver/* ブランチの前の段(access、shim、hand、shim-skip.txt)を、全バージョン共通にまとめる。

    python tools/rules/migrate_pre.py <出力の patches> <出力の versions> <バージョン>...

<バージョン> は古い順。ブランチ ver/<バージョン> の patches を git から読む。narrow は書式 B なので
migrate.py でまとめる(--stages narrow)。

まとめ方は書式 A、B と同じで、全部のバージョンで同じものは 1 つ、違うものは version range で並べる。
  - access(書式 C)は、ファイル(members.rules など)ごとに、rule を (対象, 種類, 宣言の行, count) で
    隣り合うバージョンと対応づける(difflib の対応。並びは元のバージョンと同じに保つ)。続けて、同じ対象・
    種類・宣言の名前でバージョンが重ならない rule を 1 つにまとめ、違う欄(line、count)を version range の
    variant にする
  - shim と hand(書式 D)は、.add のパスごとに、塊を (目印, コード, 残した読んだ位置) で対応づける。
    コードはコメントの行と空行を除いた行。コードが違えば別の塊として並べ、目印の後に ` @<範囲>` を付ける。
    塊の並びは、どのバージョンでも元の並びと同じになる。説明のコメントは、同じメンバーの variant のうち
    一番新しいものにそろえる(align_comments)
  - shim-skip.txt は行ごとに対応づけ、一部のバージョンにしか無い行の後に ` @<範囲>` を付ける
中身が同じで飛び飛びのバージョンにあるものは、1 つの rule・塊・variant にまとめ、範囲は続いている区間を
カンマで並べる(`@1.19.4,1.20.4..`)。範囲の端は、調べたバージョンの最古と最新なら開いておく。置き場所は
新しいバージョンのファイル。

hand の「読んだ位置」のコメント(`// 読んだ位置` で始まる行と、同じ字下げで `//` の後に空白が 2 つ以上
続く行)は、読んだものを Paper の作業場(version.toml の paper)で確かめられたら本体から外して
versions/<バージョン>/sources.lock に移す(convert)。確かめられないもの(パスが作業場に無い、commit が無い、
Paper の作業場の外のものを読んだ、など)は本体に残し、理由と一緒に標準出力に並べる。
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
    """バージョンの集まりを、versions の並びで続いている区間に分ける。"""
    out = []

    for version in versions:
        if version in members:
            if out and versions.index(out[-1][-1]) == versions.index(version) - 1:
                out[-1].append(version)
            else:
                out.append([version])

    return out


def merge(sequences):
    """バージョンごとの並び [(バージョン, [(鍵, 中身)])] を 1 つの並び [(鍵, {バージョン: 中身})] にまとめる。

    並べる順は新しいバージョンから。どのバージョンでも、そのバージョンの要素の並びは元の並びのまま残る。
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
    """ブランチの access の rule 1 つ。"""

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
    """access の rule を読む。(rule の並び, 最後の rule の後のコメント)。"""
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

    # 最初の rule の前のコメントのうち、最後の段落より前はファイルの見出し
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
    """{ファイル名: (見出し, rule の並び [{バージョン: Access}], 末尾のコメント)}。"""
    out = {}
    names = sorted({name for files in per_version.values() for name in files})

    for name in names:
        sequences = [(v, [(rule.key(), rule) for rule in per_version[v].get(name, ([], [], []))[1]])
                     for v in reversed(versions)]
        unified = [members for _, members in merge(sequences)]
        # 同じ宣言でバージョンが重ならないものを 1 つにまとめる(飛び飛びでもよい)。間に同じ対象の rule があれば
        # 動かさない
        done = []

        for members in unified:
            one = next(iter(members.values()))
            ident = (one.target, one.head, decl_key(one))
            absorbed = False

            for earlier in reversed(done):
                first = next(iter(earlier.values()))

                if (first.target, first.head, decl_key(first)) == ident and not set(earlier) & set(members):
                    earlier.update(members)
                    absorbed = True
                    break

                if first.target == one.target:
                    break

            if not absorbed:
                done.append(members)

        newest = next(per_version[v][name] for v in reversed(versions) if name in per_version[v])
        out[name] = (newest[0], done, newest[2])

    return out


def write_access(head, rules, tail, versions):
    out = list(head)

    for members in rules:
        mine = [v for v in versions if v in members]
        newest = members[mine[-1]]

        if out:
            out.append("")

        out.extend(rulefile.trim(list(newest.lead)))
        whole = rulefile.covering(mine, versions)

        if whole:
            out.append(f"versions: {whole}")

        out.append(f"file: {newest.target}")

        for key, value, default in (("line", lambda r: r.line, object()), ("count", lambda r: r.count, 1),
                                    ("implements", lambda r: r.implements, None)):
            groups = group_by(mine, lambda v: value(members[v]))

            for group in groups:
                got = value(members[group[0]])

                if got == default:
                    continue

                # rule の無いバージョンは間に挟まっていても続いているとみなす
                at = rulefile.covering(group, mine) if len(groups) > 1 else None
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


def group_by(versions, value):
    """value が同じバージョンの並び。並びは最初に出たバージョンの順。"""
    out = {}

    for version in versions:
        out.setdefault(value(version), []).append(version)

    return list(out.values())


# 書式 D -------------------------------------------------------------------------------------

READ_HEAD = re.compile(r"^(\s+)// 読んだ位置")
COMMENT = re.compile(r"^(\s*)//(.*)$")


def is_comment(line):
    """比べるときに落とすコメントの行か。空白を除くと // で始まる行と、/* 〜 */ だけの行。"""
    text = line.strip()

    return text.startswith("//") or (text.startswith("/*") and text.endswith("*/"))


def code_of(lines):
    """コメントの行と空行を除いた行。"""
    return tuple(line for line in lines if line.strip() and not is_comment(line))


def position(lines, k):
    """lines の k 番目(0 始まり)のコードの行の位置。k がコードの行の数なら最後のコードの行の次。"""
    seen = 0
    last = 0

    for number, line in enumerate(lines):
        if line.strip() and not is_comment(line):
            if seen == k:
                return number

            seen += 1
            last = number + 1

    return last


class Raw:
    """ブランチの .add の塊 1 つ。span は目印の次の行から次の目印の前までの行(1 文字目の // も含む)。"""

    def __init__(self, owner, name, span):
        self.owner = owner
        self.name = name
        self.span = span
        # 外した「読んだ位置」: [(前にあるコードの行の数, 元の行, 読んだものの並び)]
        self.units = []
        # 外せなかった「読んだ位置」: [(前にあるコードの行の数, 元の行)]。本体に残す
        self.kept = []

    def body(self):
        return [line for line in self.span if not line.startswith("//")]

    def key(self):
        """塊を対応づける鍵。説明のコメントと空行は入れない(コメントは新しいバージョンのものにそろえる)。"""
        return (self.owner, self.name, code_of(self.body()), tuple((k, tuple(lines)) for k, lines in self.kept))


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


# git に無いファイル(作業場の中身をそのまま読んだもの)の commit の欄
WORKTREE = "worktree"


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

    def content(self, repo, commit, rel):
        """ファイルの行。無ければ None。commit が WORKTREE なら作業場のファイルをそのまま読む。"""
        key = ("content", repo, commit, rel)

        if key not in self.cache:
            self.cache[key] = None

            if commit == WORKTREE:
                path = os.path.join(self.root, repo, rel)

                if os.path.isfile(path):
                    with open(path, encoding="utf-8", errors="replace") as handle:
                        self.cache[key] = handle.read().split("\n")
            elif self.exists(repo, commit, rel):
                got = git(os.path.join(self.root, repo), "show", f"{commit}:{rel}", check=False)
                self.cache[key] = got.stdout.decode("utf-8", errors="replace").split("\n")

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


# 読んだ位置を、convert の読み方(parse_unit と Workspace.read)より広く読む -------------------------------
#
# convert の読み方で外せなかったものを、次の読み方で読み直す。
#   - 行の中のパス(拡張子 .java、.patch、.java.patch、.java.patch.cb)を全部拾い、パスの前の語から読んだ木
#     (vanilla、Paper-Server、Paper の作業場そのもの)、commit、HEAD、バージョンを読む。前の語に何も無い
#     パスは、同じ「読んだ位置」の前のパスのものを引き継ぐ(続きの行)
#   - パスの無い行は、コードに見える行(日本語を含まず、; { ( = のどれかがある)を書き写したコードとみなす
# 読んだ場所の決め方。commit があれば、その commit のある作業場。バージョンが書いてあれば(`(Paper 1.21.1)`、
# `vanilla 26.3`)そのバージョンの作業場。どちらも無ければ自分のバージョンの作業場。そこにパスが無ければ、
# そのコメントを足した commit の件名の頭のバージョン(`1.21.11: ...`)の作業場。
# 移す条件(根拠)。パスがその commit にあり、行番号がファイルの中にあり、書き写したコードが書かれた行の
# 近く(前後 30 行。行番号が無ければファイルのどこか)にあり、注記の識別子(`closeContainer(Reason)` の
# closeContainer など)がファイルにあること。vanilla の木と Paper-Server の両方に当てはまるものは移さない。

PATH_ANY = re.compile(r"(?<![\w/.$*-])(?P<path>(?:[\w$.-]+/)+[\w$.-]+?\.(?:java\.patch\.cb|java\.patch|java|patch))"
                      r"(?::(?P<lines>\d+(?:-\d+)?(?:\s*[,、]\s*\d+(?:-\d+)?)*))?")
HEAD_TEXT = re.compile(r"^\s*//\s*読んだ位置\s*(?:[(（](?P<paren>[^)）]*)[)）])?\s*[:：]?")
VERSION_IN = re.compile(r"(?:^|[(（\s])(?:(?:Paper|vanilla)\s+)?(\d+\.\d+(?:\.\d+)?)(?=$|[)）、,\s])")
CJK = re.compile(r"[　-ヿ一-鿿＀-￯]")
EXTERNAL = re.compile(r"fabric|brigadier|javap|mixin", re.I)
HEX = re.compile(r"(?<![0-9A-Za-z])([0-9a-f]{7,40})(?![0-9A-Za-z])")
NEAR = 30


class Ref:
    """読んだもの 1 つ。"""

    def __init__(self, path, lines, note, label, sha, head, named):
        self.path = path
        self.lines = lines
        self.note = note
        self.label = label
        self.sha = sha
        self.head = head
        self.named = named
        self.quotes = []

    def numbers(self):
        out = []

        for piece in re.split(r"\s*[,、]\s*", self.lines or ""):
            if piece:
                out.extend(int(n) for n in piece.split("-"))

        return out


def balanced(text):
    """text の頭の括弧の中身(入れ子の括弧も数える)と、括弧の後ろ。括弧で始まらなければ (None, text)。"""
    if not text or text[0] not in "(（":
        return None, text

    depth = 0

    for at, char in enumerate(text):
        if char in "(（":
            depth += 1
        elif char in ")）":
            depth -= 1

            if depth == 0:
                return text[1:at], text[at + 1:]

    return None, text


def context_of(prefix):
    """パスの前の語から (label, sha, head, named)。label は vanilla、server、paper のどれかか None。"""
    label = None

    if re.search(r"vanilla-src|paper-server/src/minecraft/java|\bvanilla\b", prefix):
        label = "vanilla"
    elif "Paper-Server" in prefix:
        label = "server"
    elif re.search(r"\bpaper-server\b|\b[Pp]aper\b|\bHEAD\b", prefix):
        label = "paper"

    sha = HEX.search(prefix)
    named = re.search(r"\b(?:vanilla|Paper)\s+(\d+\.\d+(?:\.\d+)?)\b", prefix)

    return label, sha.group(1) if sha else None, bool(re.search(r"\bHEAD\b", prefix)), \
        named.group(1) if named else None


def read_refs(lines):
    """(Ref の並び, 読めない理由)。"""
    refs = []
    paren = None
    current = (None, None, False, None)

    for number, line in enumerate(lines):
        text = line.strip()[2:]

        if number == 0:
            head = HEAD_TEXT.match(line)

            if not head:
                return None, "読んだ位置の頭が読めない"

            paren = head.group("paren")
            text = line[head.end():]

        found = list(PATH_ANY.finditer(text))

        if not found:
            body = text.strip()

            if "/*" in body or re.search(r"/\*|\w/\*", text):
                return None, "* で複数のファイルを指している"

            if body and refs and not CJK.search(body) and re.search(r"[;{(=]", body):
                refs[-1].quotes.append(body)

            continue

        end = 0

        for match in found:
            prefix = text[end:match.start()]
            label, sha, head, named = context_of(prefix)

            if label or sha or named:
                current = (label, sha, head, named)

            note, after = balanced(text[match.end():].lstrip())
            refs.append(Ref(match.group("path"), match.group("lines"), note, *current))
            end = match.end() + (len(text[match.end():]) - len(after) if note is not None else 0)

        if re.search(r"\w/\*", text):
            return None, "* で複数のファイルを指している"

    if not refs:
        return None, "パスが書いていない"

    named = None

    if paren:
        hit = re.search(r"(\d+\.\d+(?:\.\d+)?)", paren)
        named = hit.group(1) if hit else None

        if paren.strip().startswith("vanilla"):
            for ref in refs:
                ref.label = ref.label or "vanilla"

    for ref in refs:
        if ref.note:
            hit = VERSION_IN.search("(" + ref.note)

            if hit and not ref.named:
                ref.named = hit.group(1)

        ref.named = ref.named or named

    return refs, None


def places(workspace, ref):
    """(repo, repo の中のパス) の候補。repo は作業場からの相対('' は作業場そのもの)。"""
    classic = workspace.layout == "classic"
    server = ("Paper-Server", "src/main/java/") if classic else ("", "paper-server/src/main/java/")
    path = ref.path

    for root in ("vanilla-src/minecraft/java/", "paper-server/src/minecraft/java/"):
        if path.startswith(root):
            return [(workspace.tree, path[len(root):])]

    if path.startswith("paper-server/"):
        return [] if classic else [("", path)]

    if path.startswith("patches/sources/"):
        return [] if classic else [("", "paper-server/" + path)]

    if path.startswith(("patches/server/", "patches/api/", "Spigot-Server-Patches/", "Spigot-API-Patches/")):
        return [("", path)]

    if path.startswith("sources/"):
        return [("", path)] if classic else []

    if path.startswith("src/main/java/"):
        return [(server[0], server[1] + path[len("src/main/java/"):])]

    if path.startswith(("net/", "com/", "org/", "io/", "ca/")):
        out = []

        if ref.label in ("vanilla", None):
            out.append((workspace.tree, path))

        if ref.label in ("server", "paper", None):
            out.append((server[0], server[1] + path))

        return out

    return []


def evidence(content, ref):
    """content(ファイルの行)が ref の書いたことに合うか。合わなければ理由。"""
    numbers = ref.numbers()

    if numbers and max(numbers) > len(content):
        return "行番号がファイルの外"

    flat = [" ".join(line.split()) for line in content]
    windows = [range(max(0, n - 1 - NEAR), min(len(flat), n + NEAR)) for n in numbers] or [range(len(flat))]

    for quote in ref.quotes:
        want = " ".join(quote.split())

        if not any(want in flat[at] for window in windows for at in window):
            return "書き写したコードが書かれた行の近くに無い"

    for word in re.findall(r"([A-Za-z_]\w*)\s*\(", ref.note or "") + re.findall(r"\b[a-z]+[A-Z]\w*\b", ref.note or ""):
        if not any(word in line for line in content):
            return "注記の識別子がファイルに無い"

    return None


def locate(workspace, ref):
    """ref を workspace で探す。('<commit> <作業場からのパス>', None) か (None, 理由)。"""
    found = []
    reason = "パスが作業場に無い"

    for repo, rel in places(workspace, ref):
        if repo == "" and rel.startswith("sources/"):
            commit = WORKTREE
        elif ref.sha:
            commit = workspace.commit(repo, ref.sha)
        elif repo == workspace.tree and not ref.head:
            commit = workspace.base()
        else:
            commit = workspace.commit(repo, "HEAD")

        if commit is None:
            reason = "commit が作業場に無い"
            continue

        content = workspace.content(repo, commit, rel)

        if content is None:
            continue

        problem = evidence(content, ref)

        if problem:
            reason = problem
            continue

        found.append(f"{commit} {repo + '/' if repo else ''}{rel}")

    if len(found) > 1:
        return None, "vanilla の木と Paper-Server の両方に当てはまる"

    return (found[0], None) if found else (None, reason)


class History:
    """コメントの行を足した commit の件名の頭のバージョン(`1.21.11: ...`)。ブランチは読むだけ。"""

    def __init__(self):
        self.cache = {}

    def version(self, line):
        text = line.strip()

        if text not in self.cache:
            log = git(REPO, "log", "--all", "--format=%ct %s", "-S" + text, check=False).stdout.decode("utf-8")
            first = min((entry.split(" ", 1) for entry in log.splitlines() if " " in entry),
                        key=lambda pair: int(pair[0]), default=None)
            hit = re.match(r"^(\d+(?:\.\d+)+)\s*[:：]", first[1]) if first else None
            self.cache[text] = hit.group(1) if hit else None

        return self.cache[text]


def read_wide(lines, workspace, others, history):
    """広い読み方。(読んだものの並び, None) か (None, 理由)。"""
    if EXTERNAL.search(" ".join(lines)):
        return None, "Paper の作業場の外のもの(Fabric API、brigadier など)を読んだ"

    refs, reason = read_refs(lines)

    if refs is None:
        return None, reason

    reads = []

    for ref in refs:
        if ref.named:
            if ref.named != workspace.version and ref.named not in others:
                return None, "書いてあるバージョンの作業場が無い"

            order = [workspace if ref.named == workspace.version else others[ref.named]]
        elif ref.sha:
            order = [workspace] + list(others.values())
        else:
            order = [workspace]

        got = None

        for one in order:
            got, reason = locate(one, ref)

            if got:
                break

        if got is None and not ref.sha and not ref.named:
            written = history.version(lines[0])

            if written in others:
                one = others[written]
                got, why = locate(one, ref)
                reason = why if got is None else reason
            elif written is None:
                reason += "(コメントを足した commit のバージョンが分からない)"

        if got is None:
            return None, reason

        elsewhere = f" @{one.version}" if one is not workspace else ""
        numbers = re.sub(r"\s", "", (ref.lines or "").replace("、", ","))
        reads.append(got + (f":{numbers}" if numbers else "") + elsewhere + (f" ({ref.note})" if ref.note else ""))

    return reads, None


def code_count(lines):
    return sum(1 for line in lines if line.strip() and not is_comment(line))


def convert(raw, workspace, report, where, others, history):
    """raw の span から確かめられた「読んだ位置」を raw.units に、確かめられないものを raw.kept に移す。

    まず parse_unit と Workspace.read で読み(前からの読み方)、読めなければ read_wide で読み直す。
    """
    removed = set()

    for start, end in units_in(raw.span):
        lines = raw.span[start:end]
        parsed = parse_unit(lines)
        reads = []

        for label, sha, path, numbers, note in parsed or []:
            got = workspace.read(label, sha, path)
            elsewhere = ""

            # ほかのバージョンから写したコメントは、括弧で書いてあるバージョンか、commit のあるバージョンの
            # 作業場で確かめる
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
            reads, reason = read_wide(lines, workspace, others, history)

            if reads is None:
                report.append((where, lines, reason))
                raw.kept.append((code_count(raw.span[:start]), lines))
                removed.update(range(start, end))
                continue

        raw.units.append((code_count(raw.span[:start]), lines, reads))
        removed.update(range(start, end))

    raw.span = [line for k, line in enumerate(raw.span) if k not in removed]


def unify_adds(stage, per_version, versions, workspaces, history=None):
    """{パス: (先頭の行, [(塊のバージョンの並び, {バージョン: Raw}, 書く行)])}、外せなかった読んだ位置の並び、
    コメントをそろえた記録。"""
    report = []
    notes = defaultdict(list)
    out = {}
    history = history or History()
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
                            {v: w for v, w in workspaces.items() if v != version}, history)

            sequences.append((version, [(raw.key(), raw) for raw in blocks]))

        unified = [members for _, members in merge(sequences)]

        if not unified:
            continue

        head = next(read_add(per_version[v][path])[0] for v in reversed(versions) if path in per_version[v])
        entries = absorb(gather([([v for v in versions if v in members], members) for members in unified]))
        out[path] = (head, align_comments(entries, versions, notes, path))

    return out, report, notes


def gather(entries):
    """同じ目印の塊を寄せる。間にある塊とバージョンが重ならないときだけ動かす(どのバージョンでも並びは
    変わらない)。"""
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


def absorb(entries):
    """鍵(目印、コード、残した読んだ位置)が同じでバージョンが重ならない塊を 1 つにまとめる。

    後ろの塊を前へ(間の塊とバージョンが重ならないとき)か、前の塊を後ろへ寄せる。どちらもできなければ
    まとめない。
    """
    out = list(entries)
    changed = True

    while changed:
        changed = False

        for i in range(len(out)):
            for j in range(i + 1, len(out)):
                (one, first), (two, second) = out[i], out[j]

                if first[one[0]].key() != second[two[0]].key() or set(one) & set(two):
                    continue

                between = out[i + 1:j]
                merged = (sorted(set(one) | set(two), key=rulefile.version_key),
                          {**first, **second})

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


VERSION_SPAN = re.compile(r"(?<![\w.])(\d+\.\d+(?:\.\d+)?)(?:\s*〜\s*(\d+\.\d+(?:\.\d+)?)|\s*(から|以降|より前|まで))?")


def mentioned(text, versions):
    """text に書いてあるバージョン。`1.14〜1.15.2` は間の全部、`1.16.1 から`(以降)はそれから後ろ、
    `1.21.9 より前` はその前、`1.21.9 まで` はそれまで。"""
    out = set()
    key = rulefile.version_key

    for low, high, word in VERSION_SPAN.findall(text):
        if high:
            out.update(v for v in versions if key(low) <= key(v) <= key(high))
        elif word in ("から", "以降"):
            out.update(v for v in versions if key(v) >= key(low))
        elif word == "より前":
            out.update(v for v in versions if key(v) < key(low))
        elif word == "まで":
            out.update(v for v in versions if key(v) <= key(low))
        else:
            out.add(low)

    return out


def split_head(span):
    """span を、最初のコードの行より前(説明のコメントと空行)と、それから後ろに分ける。"""
    at = position(span, 0) if code_count(span) else len(span)

    return span[:at], span[at:]


def chunks(lines):
    """コメントの行を文ごとのまとまりに分ける。行末が「。」の行か空行で切る。"""
    out = [[]]

    for line in lines:
        if not line.strip():
            if out[-1]:
                out.append([])

            continue

        out[-1].append(line)

        if line.rstrip().endswith("。"):
            out.append([])

    return [one for one in out if one]


def chains(entries):
    """同じ目印の塊を、同じメンバーの variant の組に分ける。{塊の番号: 組の鍵}。

    同じ目印でバージョンが重なる塊があれば(overload)、最初のコードの行が同じものを同じ組にする。
    """
    by_name = defaultdict(list)

    for index, (run, members) in enumerate(entries):
        raw = members[run[0]]
        by_name[(raw.owner, raw.name)].append(index)

    out = {}

    for name, indexes in by_name.items():
        overlap = any(set(entries[a][0]) & set(entries[b][0]) for a in indexes for b in indexes if a < b)
        groups = []

        for index in sorted(indexes, key=lambda i: [-k for k in rulefile.version_key(entries[i][0][-1])]):
            run, members = entries[index]
            code = code_of(members[run[-1]].body())
            sign = (code[0].strip() if code else "") if overlap else None

            for group in groups:
                if group[0] == sign and not any(set(entries[other][0]) & set(run) for other in group[1]):
                    group[1].append(index)
                    break
            else:
                groups.append((sign, [index]))

        for number, (_, members) in enumerate(groups):
            for index in members:
                out[index] = (name, number)

    return out


def align_comments(entries, versions, notes, path):
    """説明のコメントを、同じメンバーの variant のうち一番新しいものにそろえる。

    同じメンバーの variant が続いて並ぶところは新しい順に並べ替え(バージョンが重ならないので、どの
    バージョンでも並びは変わらない)、先頭の塊だけに一番新しい variant の説明(最初のコードの行より前の
    コメント)を書く。ほかの塊の説明は落とす。ただし落とす説明のうち、その塊のバージョンを書いた文は残す。
    コードの行の間のコメントは、まとめた塊のうち一番新しいバージョンのもの。
    返すのは [(バージョンの並び, {バージョン: Raw}, 書く行)]。
    """
    group = chains(entries)
    order = list(range(len(entries)))
    out = []
    at = 0

    # 続いて並ぶ同じ組の塊を新しい順に並べ替える
    while at < len(order):
        end = at + 1

        while end < len(order) and group[order[end]] == group[order[at]]:
            end += 1

        order[at:end] = sorted(order[at:end], key=lambda i: [-k for k in rulefile.version_key(entries[i][0][-1])])
        at = end

    newest = {}

    for index in order:
        key = group[index]

        if key not in newest or rulefile.version_key(entries[index][0][-1]) > rulefile.version_key(
                entries[newest[key]][0][-1]):
            newest[key] = index

    previous = None

    for index in order:
        run, members = entries[index]
        raw = members[run[-1]]
        head, rest = split_head(raw.span)
        top = entries[newest[group[index]]]
        shared = rulefile.trim(list(split_head(top[1][top[0][-1]].span)[0]))
        holder = group[index] != previous
        previous = group[index]
        mine = set(run)
        kept = []

        for chunk in chunks(head) if index != newest[group[index]] else ():
            if all(line in shared for line in chunk):
                continue

            words = mentioned(" ".join(chunk), versions)
            note = (path, raw.owner, raw.name, str(rulefile.covering(run, versions)), [line.strip() for line in chunk])

            if words & mine:
                kept.append(chunk)
                notes["kept"].append(note)
            elif words & set(versions):
                notes["dropped-version"].append(note)
            else:
                notes["dropped"].append(note)

        lines = (shared if holder else []) + [line for chunk in kept for line in chunk] + list(rest)

        # まとめた塊のうち新しくないものの、コードの行の間のコメントで落ちるもの
        for version in run[:-1]:
            mine_rest = split_head(members[version].span)[1]
            gone = [line.strip() for line in mine_rest if is_comment(line) and line not in rest]

            if gone:
                notes["inner"].append((path, raw.owner, raw.name, version, gone))

        while lines and not lines[-1].strip():
            lines.pop()

        for k, unit in raw.kept:
            spot = position(lines, k)
            lines[spot:spot] = list(unit)

        out.append((run, members, lines + [""]))

    return out


def write_add(head, entries, versions):
    out = list(head)

    for run, members, lines in entries:
        raw = members[run[-1]]
        at = rulefile.covering(run, versions)
        out.append(f"// {raw.owner}.{raw.name}" + (f" @{at}" if at else ""))
        out.extend(lines)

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
            at = rulefile.covering(members, versions)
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
    notes = defaultdict(list)
    history = History()

    for stage in prestage.ADDS:
        unified, missed, aligned = unify_adds(stage, per_version, versions, workspaces, history)
        report.extend(missed)
        sources = defaultdict(list)

        for key, items in aligned.items():
            notes[key].extend((stage,) + item for item in items)

        for path, (head, entries) in unified.items():
            text = write_add(head, entries, versions)
            target = os.path.join(out_patches, path.replace("/", os.sep))
            os.makedirs(os.path.dirname(target), exist_ok=True)

            with open(target, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(text)

            blocks = rulefile.parse_add(text, path)
            assert len(blocks) == len(entries), path

            for block, (run, members, _) in zip(blocks, entries):
                for version in run:
                    for k, lines, reads in members[version].units:
                        sources[version].append(prestage.Source(block.id, position(block.lines, k), reads, lines))

            count(stats, stage, [set(run) for run, _, _ in entries], versions,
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

    for reason, total in sorted(defaultdict(int, {r: sum(1 for x in report if x[2] == r)
                                                  for r in {x[2] for x in report}}).items(), key=lambda kv: -kv[1]):
        print(f"  {total} {reason}")

    for where, lines, reason in report:
        print(f"  {where}: {reason}")

        for line in lines:
            print(f"    {line.strip()}")

    # 説明のコメントをそろえたときに残した文と落とした文
    for key, title in (("kept", "残した(その塊のバージョンを書いた文)"),
                       ("dropped-version", "落とした(ほかのバージョンを書いた文)"),
                       ("dropped", "落とした(バージョンを書いていない文)"),
                       ("inner", "まとめた塊のコードの間で落としたコメント")):
        print(f"{title}: {len(notes[key])}")

        for stage, path, *rest in notes[key]:
            print(f"  {stage} {path} {' '.join(str(x) for x in rest[:-1])}")

            for line in rest[-1]:
                print(f"    {line}")


def count(stats, stage, sets, versions, ids=None):
    stats[f"{stage} 統合後"] += len(sets)
    stats[f"{stage} 全部のバージョンで同じ"] += sum(1 for s in sets if len(s) == len(versions))
    stats[f"{stage} version range を使った"] += sum(1 for s in sets if len(s) != len(versions))
    stats[f"{stage} 飛び飛びのバージョン"] += sum(1 for s in sets if len(runs(s, versions)) > 1)
    stats[f"{stage} 1 バージョンだけ"] += sum(1 for s in sets if len(s) == 1)

    for one in ids or ():
        stats.setdefault("variants", defaultdict(int))[one] += 1


if __name__ == "__main__":
    main()
