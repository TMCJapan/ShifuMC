"""全バージョン共通の規則を読む。書式 A(差し込み)、書式 B(書き換え)、書式 C(可視性)、書式 D(.add)。

書式 A は tools/apply_events.py の書式、書式 B は tools/patch_adapter.py の書式に、次の 3 つを
足したもの。書式 B の規則は replace: で始まり、with: が本体、count: は with: の後に書く。
method: は replace: の前に書き、次の規則に付く(1 つの規則に何行でも書ける)。

欄の version range。欄名の後に `@<下限>..<上限>` を書く。両端を含む。片側は省略できる。
1 つのバージョンだけなら `@1.19.4` と書ける。飛び飛びのバージョンには、区間をカンマで古い順に並べる
(`@1.19.4,1.20.4..`)。区間が重なると誤り。versions: と vars: 以外のどの欄にも付けられる。

    anchor @..1.20.6:
        BlockState blockState = level.getBlockState(pos);
    anchor @1.21.11..:
        BlockState state = level.getBlockState(pos);

同じ欄の variant は続けて書く。1 つのバージョンに当たる variant は 1 つまで(method はそのバージョンに当たる行を全部使う)。
anchor / replace と file はそのバージョンに当たる variant が無いと resolve で止まる。
insert / insert-after / with は無ければ空、count は無ければ 1。

規則全体の version range。`versions: 1.21.11..` を規則の前に書く。範囲の外のバージョンでは規則ごと無い。

placeholder。バージョンで名前が変わる局所変数を規則ごとに `vars: state pos` で宣言し、
本体では `$state` と書く。宣言していない `$x` は Java の文字のまま扱う。
直前が識別子の文字(英数字、_、$)の `$x` は Java の識別子の一部(`adventure$locale`)なので置き換えない。
名前は anchor(書式 B は replace)の照合で決まる(tools/shifu.py resolve)。insert / with で使う
placeholder は anchor / replace にも要る。Paper のコードには `$this` という引数がある。vars に宣言して
いない予約語の `$this` などは Java の識別子として扱い、Linter も宣言漏れとしない。

書式 C(patches/access)は tools/widen_access.py の書式に version range を足したもの。line: か unfinal: で
始まり、本体は宣言の行 1 行。字下げも照合に使うので、宣言の行の字下げに 4 つ足して書く(本体は 4 つ落として
読む)。count: と implements: は line: の後に書く。implements: は足す interface を 1 行で書く。

    file: net/minecraft/server/level/ServerPlayer.java
    line @..1.20.6:
            private int containerCounter;
    unfinal:
            private final RecipeBookMenu<?> menu;

書式 D(patches/shim、patches/hand の .add)は tools/apply_shim_adds.py の書式。`// <所有クラス>.<名前>` の
目印から次の目印までが 1 つの塊。目印の後に ` @<範囲>`(書き方は欄の version range と同じ)を書くと、
その塊は範囲のバージョンにだけある。
同じ目印の塊を範囲を分けて並べると variant になる。範囲の無い塊は全部のバージョンにある。
1 文字目から `//` で始まる行は塊に入らない(説明)。parse_add が読む。

規則の区切り。anchor、replace、line、unfinal の欄が来ると新しい規則が始まる。ただし直前の欄も同じ欄なら、同じ規則の
variant になる。file は次に file が来るまで後の規則に引き継がれる。
続けて書いた file の欄は 1 つの variant の並びになる。versions、vars、method は次の規則に付く。
"""

import re

KEYS = ("versions", "file", "vars", "method", "anchor", "insert", "insert-after", "replace", "with", "count",
        "line", "unfinal", "implements")
BODY_KEYS = ("anchor", "insert", "insert-after", "replace", "with", "line", "unfinal", "implements")
# 書式ごとの規則の頭(照合する欄)と本体の欄
FORMS = {"anchor": ("insert", "insert-after"), "replace": ("with",), "line": ("implements",), "unfinal": ()}
# 書式 C の欄。どれも 1 行
ACCESS = ("line", "unfinal", "implements")
NAME = re.compile(r"[A-Za-z_][\w]*")
IDENT = r"[A-Za-z_$][\w$]*"
JAVA_KEYWORDS = set("""abstract assert boolean break byte case catch char class const continue default do double
else enum extends final finally float for goto if implements import instanceof int interface long native new package
private protected public return short static strictfp super switch synchronized this throw throws transient try
void volatile while true false null""".split())


def version_key(text):
    """'1.21.11' -> (1, 21, 11)。数値の並びで比べる。"""
    parts = text.split(".")

    if not all(part.isdigit() for part in parts):
        raise ValueError(f"バージョンの書き方が違う: {text!r}")

    return tuple(int(part) for part in parts)


def interval_overlaps(one, other):
    """区間 (下限, 上限) が 2 つ重なるか。None は端が無い。"""
    low = max((version_key(x) for x in (one[0], other[0]) if x), default=None)
    high = min((version_key(x) for x in (one[1], other[1]) if x), default=None)

    return low is None or high is None or low <= high


class Range:
    """バージョンの範囲。両端を含む区間 (下限, 上限) の並びで、None は端が無い。

    `1.19.4,1.20.4..` のように区間をカンマで並べる。区間は `<下限>..<上限>` か、1 つのバージョンだけなら
    `<バージョン>`。区間は古い順に、重ならないように書く。
    """

    def __init__(self, low=None, high=None, parts=None):
        self.parts = list(parts) if parts is not None else [(low, high)]

    @property
    def low(self):
        return self.parts[0][0]

    @property
    def high(self):
        return self.parts[-1][1]

    @classmethod
    def parse(cls, text):
        text = text.strip()
        parts = []

        for piece in text.split(","):
            piece = piece.strip()

            if not piece:
                raise ValueError(f"version range の区間が空: {text!r}")

            if ".." in piece:
                low, _, high = piece.partition("..")
                low = low.strip() or None
                high = high.strip() or None
            else:
                low = high = piece

            for one in (low, high):
                if one is not None:
                    version_key(one)

            if low and high and version_key(low) > version_key(high):
                raise ValueError(f"下限が上限より後: {text!r}")

            if parts and (parts[-1][1] is None or low is None or version_key(parts[-1][1]) >= version_key(low)):
                raise ValueError(f"version range の区間が重なるか、古い順になっていない: {text!r}")

            parts.append((low, high))

        return cls(parts=parts)

    def __contains__(self, version):
        key = version_key(version)

        for low, high in self.parts:
            if (low is None or key >= version_key(low)) and (high is None or key <= version_key(high)):
                return True

        return False

    def overlaps(self, other):
        return any(interval_overlaps(one, two) for one in self.parts for two in other.parts)

    def __str__(self):
        return ",".join(low if low is not None and low == high else f"{low or ''}..{high or ''}"
                        for low, high in self.parts)

    def __eq__(self, other):
        return isinstance(other, Range) and self.parts == other.parts

    def __repr__(self):
        return f"Range({self})"


def covering(present, versions, within=None):
    """present(versions の一部)を覆う Range。versions の並びで続いているところごとに区間を作り、端が
    within(既定は versions)の端なら開いておく。全部なら None。"""
    within = within or versions
    runs = []

    for version in versions:
        if version in present:
            if runs and versions.index(runs[-1][-1]) == versions.index(version) - 1:
                runs[-1].append(version)
            else:
                runs.append([version])

    parts = [(None if run[0] == within[0] else run[0], None if run[-1] == within[-1] else run[-1]) for run in runs]

    if parts == [(None, None)]:
        return None

    return Range(parts=parts)


class Variant:
    """欄の中身 1 つ。range が None なら全部のバージョン。"""

    def __init__(self, value, range_=None, where=""):
        self.value = value
        self.range = range_
        self.where = where

    def covers(self, version):
        return self.range is None or version in self.range


class Rule:
    def __init__(self, source, index, where):
        # 規則の識別子は <patches からの相対パス>#<ファイルの中で何番目か>
        self.source = source
        self.index = index
        self.where = where
        self.versions = None
        self.vars = []
        self.fields = {key: [] for key in ("file", "method") + BODY_KEYS + ("count",)}
        self.lead = []
        # 照合する欄。書式 A は anchor、書式 B は replace
        self.head = "anchor"

    @property
    def id(self):
        return f"{self.source}#{self.index}"

    def applies(self, version):
        return self.versions is None or version in self.versions

    def pick(self, key, version):
        """version に当たる variant の値。無ければ None。2 つ以上なら例外。"""
        hits = [one for one in self.fields[key] if one.covers(version)]

        if len(hits) > 1:
            raise ValueError(f"{self.id}: {key} の variant が {version} に {len(hits)} つ当たる")

        return hits[0].value if hits else None

    def select(self, version):
        """version での具体的な規則。範囲の外なら None。"""
        if not self.applies(version):
            return None

        target = self.pick("file", version)
        anchor = self.pick(self.head, version)

        if target is None:
            raise LookupError(f"{self.id}: {version} の file が無い")

        if anchor is None:
            raise LookupError(f"{self.id}: {version} の {self.head} が無い")

        if self.head == "replace":
            before, after = self.pick("with", version) or [], []
        elif self.head in ACCESS:
            before, after = self.pick("implements", version) or [], []
        else:
            before, after = self.pick("insert", version) or [], self.pick("insert-after", version) or []

        selected = Selected(self, version, target, anchor, before, after, self.pick("count", version) or 1)
        selected.methods = [one.value for one in self.fields["method"] if one.covers(version)]

        return selected

    def __repr__(self):
        return f"Rule({self.id})"


class Selected:
    """あるバージョンで使う規則の中身。anchor と本体は placeholder を含んだまま。

    書式 B では anchor が replace、before が with。after は空。
    書式 C では anchor が宣言の行(line / unfinal)、before が implements。after は空。
    """

    def __init__(self, rule, version, target, anchor, before, after, count):
        self.rule = rule
        self.version = version
        self.target = target
        self.anchor = anchor
        self.before = before
        self.after = after
        self.count = count

    @property
    def id(self):
        return self.rule.id

    @property
    def vars(self):
        return self.rule.vars

    @property
    def head(self):
        return self.rule.head


def split_key(stripped, source, number):
    """'anchor @1.14..1.21.3:' -> ('anchor', Range, value)"""
    head, colon, value = stripped.partition(":")

    if not colon:
        raise ValueError(f"{source}:{number}: 欄の見出しが無い: {stripped!r}")

    words = head.split()
    key = words[0] if words else ""

    if key not in KEYS:
        raise ValueError(f"{source}:{number}: 知らない見出し {key!r}")

    range_ = None

    if len(words) == 2 and words[1].startswith("@") and key != "versions":
        range_ = Range.parse(words[1][1:])
    elif len(words) != 1:
        raise ValueError(f"{source}:{number}: 見出しの書き方が違う: {head!r}")

    return key, range_, value.strip()


def parse(text, source="<rules>"):
    """規則の並びを読む。source は規則の識別子に入る(patches からの相対パス)。"""
    rules = []
    files = []
    pending_versions = None
    pending_vars = None
    methods = []
    rule = None
    body = None
    last = None
    lead = []

    def check(variants, range_, key, number):
        for one in variants:
            if one.range is None or range_ is None or one.range.overlaps(range_):
                raise ValueError(f"{source}:{number}: {key} の variant の範囲が重なる")

    for number, raw in enumerate(text.split("\n"), 1):
        line = raw.rstrip()

        if body is not None and (line.startswith("    ") or not line):
            body.append(line[4:] if line else "")
            continue

        body = None
        stripped = line.strip()

        if not stripped:
            continue

        if stripped.startswith("#"):
            lead.append(line)
            continue

        key, range_, value = split_key(stripped, source, number)

        if key == "versions":
            pending_versions = Range.parse(value)
        elif key == "vars":
            names = value.split()

            for name in names:
                if not NAME.fullmatch(name):
                    raise ValueError(f"{source}:{number}: placeholder の名前が違う: {name!r}")

            if len(set(names)) != len(names):
                raise ValueError(f"{source}:{number}: placeholder の名前が重なる")

            pending_vars = names
        elif key == "method":
            methods.append(Variant(value, range_, f"{source}:{number}"))
        elif key == "file":
            if last != "file":
                files = []

            check(files, range_, key, number)
            files.append(Variant(value, range_, f"{source}:{number}"))
        elif key in FORMS:
            if last != key:
                if not files:
                    raise ValueError(f"{source}:{number}: file が先に要る")

                rule = Rule(source, len(rules) + 1, f"{source}:{number}")
                rule.head = key
                rule.fields["file"] = list(files)
                rule.fields["method"] = methods
                rule.versions = pending_versions
                rule.vars = pending_vars or []
                rule.lead = lead
                rules.append(rule)
                pending_versions = None
                pending_vars = None
                methods = []

            lead = []
            check(rule.fields[key], range_, key, number)
            variant = Variant([], range_, f"{source}:{number}")
            rule.fields[key].append(variant)
            body = variant.value
        else:
            if rule is None or last in ("versions", "vars", "file", "method"):
                raise ValueError(f"{source}:{number}: anchor か replace が先に要る")

            if key != "count" and key not in FORMS[rule.head]:
                raise ValueError(f"{source}:{number}: {rule.head} の規則に {key} は書けない")

            check(rule.fields[key], range_, key, number)

            if key == "count":
                rule.fields[key].append(Variant(int(value), range_, f"{source}:{number}"))
            else:
                variant = Variant([], range_, f"{source}:{number}")
                rule.fields[key].append(variant)
                body = variant.value

        last = key

    if pending_versions is not None or pending_vars is not None or methods:
        raise ValueError(f"{source}: 最後の versions / vars / method の後に規則が無い")

    for one in rules:
        for key in BODY_KEYS:
            for variant in one.fields[key]:
                trim(variant.value)

        for variant in one.fields[one.head]:
            if not variant.value:
                raise ValueError(f"{variant.where}: {one.head} が空")

    return rules


def trim(lines):
    """前後の空行を落とす。"""
    while lines and not lines[0]:
        lines.pop(0)

    while lines and not lines[-1]:
        lines.pop()

    return lines


def dedent(lines):
    """共通の字下げを落とす。空行は数えない。"""
    base = min((len(line) - len(line.lstrip()) for line in lines if line.strip()), default=0)

    return [line[base:] if line.strip() else "" for line in lines]


def placeholder(name):
    """本体の中の $name。前後が識別子の文字なら別の識別子の一部。"""
    return re.compile(r"(?<![\w$])\$" + re.escape(name) + r"(?![\w$])")


def used(lines, names):
    """lines の中で使われている placeholder の名前。"""
    text = "\n".join(lines)

    return {name for name in names if placeholder(name).search(text)}


def substitute(lines, bind):
    """placeholder を bind の名前に置き換える。"""
    out = []

    for line in lines:
        for name, value in bind.items():
            line = placeholder(name).sub(lambda _m, v=value: v, line)

        out.append(line)

    return out


def lint(rules):
    """placeholder の宣言と使い方の食い違い。エラーの文の並びを返す。"""
    problems = []

    for rule in rules:
        for key in ACCESS:
            for variant in rule.fields[key]:
                if len(variant.value) != 1:
                    problems.append(f"{variant.where}: {key} は 1 行で書く({len(variant.value)} 行ある)")

        declared = set(rule.vars)
        head = rule.head
        anchor_variants = rule.fields[head]
        body_variants = [v for key in FORMS[head] for v in rule.fields[key]]
        anchors = [v.value for v in anchor_variants]
        bodies = [v.value for v in body_variants]
        in_all = set().union(set(), *(used(lines, declared) for lines in anchors + bodies))

        for name in sorted(declared - in_all):
            problems.append(f"{rule.where}: 宣言した placeholder ${name} を使っていない")

        # 名前は anchor の照合で決まる。同じバージョンに当たる anchor の variant に無い名前は決まらない
        for body in body_variants:
            for anchor in anchor_variants:
                if body.range and anchor.range and not body.range.overlaps(anchor.range):
                    continue

                for name in sorted(used(body.value, declared) - used(anchor.value, declared)):
                    problems.append(f"{body.where}: ${name} を使っているが、"
                                    f"同じバージョンの {head}({anchor.where})に無い(名前が決まらない)")

        # 宣言していない $x。Java の識別子として正しい書き方か(前が識別子の文字か)を見る。
        # 宣言していない予約語($this)は Java の識別子
        for lines in anchors + bodies:
            for line in lines:
                for match in re.finditer(r"(?<![\w$])\$([A-Za-z_]\w*)", line):
                    if match.group(1) not in declared and match.group(1) not in JAVA_KEYWORDS:
                        problems.append(f"{rule.where}: ${match.group(1)} を使っているが vars に宣言が無い")

    return problems


ADD_MARK = re.compile(r"^// (\S+)\.([\w$]+)(?: @(\S+))?$")


class Block:
    """書式 D の塊 1 つ。lines は目印の次の行から次の目印の前までのうち、塊に入る行。"""

    def __init__(self, source, owner, name, range_, where):
        # source は patches からの相対パス(hand/net/.../Foo.java.add)
        self.source = source
        self.owner = owner
        self.name = name
        self.range = range_
        self.where = where
        self.lines = []
        # 同じファイルに同じ目印が 2 つ以上あるときの何番目か(1 始まり)。1 つだけなら None
        self.index = None

    @property
    def target(self):
        return self.source.split("/", 1)[1][:-len(".add")]

    @property
    def id(self):
        return f"{self.source}#{self.owner}.{self.name}" + (f"#{self.index}" if self.index else "")

    def covers(self, version):
        return self.range is None or version in self.range

    def __repr__(self):
        return f"Block({self.id})"


def parse_add(text, source="<add>"):
    """.add の塊の並び。tools/apply_shim_adds.py の parse と同じ読み方に、目印の範囲を足したもの。

    目印は前後の空白を落とした行で見る。最初の目印より前の行と、1 文字目から `//` で始まる行は塊に入らない。
    """
    blocks = []
    block = None

    for number, line in enumerate(text.split("\n"), 1):
        mark = ADD_MARK.match(line.strip())

        if mark:
            range_ = Range.parse(mark.group(3)) if mark.group(3) else None
            block = Block(source, mark.group(1), mark.group(2), range_, f"{source}:{number}")
            blocks.append(block)
            continue

        if block is None or line.startswith("//"):
            continue

        block.lines.append(line)

    counts = {}

    for one in blocks:
        counts[(one.owner, one.name)] = counts.get((one.owner, one.name), 0) + 1

    seen = {}

    for one in blocks:
        key = (one.owner, one.name)

        if counts[key] > 1:
            seen[key] = seen.get(key, 0) + 1
            one.index = seen[key]

    return blocks
