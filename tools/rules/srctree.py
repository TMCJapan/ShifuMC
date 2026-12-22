"""全バージョン共通の Java のソース(src/event、src/paper、shifu-bootstrap、shifu-events)から、バージョンごとの木を書き出す。

    python tools/shifu.py src <バージョン> <出力>

置き場所は unify の src/event、src/paper、shifu-bootstrap、shifu-events。どのファイルも 1 つにまとめてあり、
バージョンで違うところに目印を付ける。目印は書式 D(.add)と同じく `// <所有クラス>.<名前> @<範囲>` の形で、
範囲の書き方は欄の version range と同じ(tools/rules/rulefile.py の Range)。

ファイルの読み方。Java のファイルは、クラスの直下のメンバー(メソッド、欄、コンストラクタ、初期化子、入れ子の
クラス)と、それ以外の行に分ける。メンバーは、すぐ前の空行と、空行を挟まずに続く説明のコメントから、宣言の
終わり(中括弧と丸括弧が閉じ、行末が `;` か `}` の行)まで。一番外の型の説明のコメント(型の宣言の行のすぐ前の
コメント)は「型の頭」として別に扱う。

メンバーの目印。メンバーの最初の空でない行(説明のコメントの前)に書く。目印の範囲のバージョンにだけ、その
メンバー(すぐ前の空行も含む)がある。同じ名前のメンバーを範囲を分けて並べると variant になる。目印の無い
メンバーは全部のバージョンにある。

        // PlayerEvents.jump @..1.20.4
        /** ... */
        public static boolean jump(...) {
        }

        // PlayerEvents.jump @1.20.5..
        public static boolean jump(...) {
        }

型の頭の目印は `// <パッケージ>.<型の名前> @<範囲>` で、次の目印か型の宣言の行までのコメントが範囲のバージョンに
だけある。型の宣言の行は全部のバージョンで同じ。

それ以外の行(package、import、型の宣言の行と閉じ括弧、メンバーの間のコメント、Java でないファイル)の目印。
`// @<範囲>` から次の目印までの行は範囲のバージョンにだけある。`// @end` から後ろは全部のバージョンにある。
メンバーと型の頭も、その前の `// @<範囲>` を閉じる。

        import net.minecraft.world.level.Level;
        // @..1.20.4
        import net.minecraft.world.level.storage.LevelData;
        // @end

ファイル単位の範囲。1 行目に `// <ファイル名> @<範囲>` を書くと、範囲のバージョンにだけファイルがある。

placeholder。`$mc` は version.toml の mc に置き換える(書式 A の `$name` と同じ書き方)。直前が識別子の文字
(英数字、_、$)の `$mc` は置き換えない。

「読んだ位置」のコメントの一部は本体から外して versions/<バージョン>/sources.lock に置いてある。id は
`<パス>#<所有クラス>.<名前>` で、同じファイルに同じ名前の塊が 2 つ以上あれば後ろに `#<何番目>`(1 始まり)。
at は目印の行を除いた塊の何行目の前か(0 始まり)。書き出すときに元の位置へ戻す。
"""

import os
import re

import rulefile

DIRS = ("src/event", "src/paper", "shifu-bootstrap", "shifu-events")
MEMBER_MARK = re.compile(r"^// (\S+)\.([\w$]+) @(\S+)$")
LINE_MARK = re.compile(r"^// @(\S+)$")
FILE_MARK = re.compile(r"^// (\S+) @(\S+)$")
PLACEHOLDER = re.compile(r"(?<![\w$])\$mc(?![\w$])")
TYPE_KEYWORD = re.compile(r"\b(?:class|interface|enum|record)\s+([\w$]+)")
IMPORT = re.compile(r"\s*(?:package|import)\s")


# Java を読む ----------------------------------------------------------------------------------


def scan(lines):
    """行ごとのコード。コメントを落とし、文字列と文字の中身を "" にする。テキストブロックも数える。"""
    out = []
    block = False
    text = False

    for line in lines:
        # コメントも文字列も無い行はそのまま
        if not block and not text and not any(char in line for char in "\"'/"):
            out.append(line)
            continue

        code = []
        i = 0

        while i < len(line):
            if block:
                end = line.find("*/", i)
                block = end < 0
                i = len(line) if block else end + 2
                continue

            if text:
                end = line.find('"""', i)

                while end > 0 and line[end - 1] == "\\":
                    end = line.find('"""', end + 1)

                text = end < 0
                i = len(line) if text else end + 3

                if not text:
                    code.append('""')

                continue

            if line.startswith("//", i):
                break

            if line.startswith("/*", i):
                block = True
                i += 2
                continue

            if line.startswith('"""', i):
                text = True
                i += 3
                continue

            char = line[i]

            if char in "\"'":
                j = i + 1

                while j < len(line) and line[j] != char:
                    j += 2 if line[j] == "\\" else 1

                code.append('""')
                i = j + 1
                continue

            code.append(char)
            i += 1

        out.append("".join(code))

    return out


class Lines:
    """メンバーと型の頭の外の行。"""

    def __init__(self, lines):
        self.lines = lines


class Member:
    """クラスの直下のメンバー 1 つか、型の頭(kind が header。所有クラスはパッケージ、名前は型の名前)。"""

    def __init__(self, owner, name, lines, kind="member"):
        self.owner = owner
        self.name = name
        self.lines = lines
        self.kind = kind


def member_name(code):
    """宣言のコード(行をつないだもの)からメンバーの名前。"""
    text = code.strip()

    while text.startswith("@"):
        text = text[re.match(r"@[\w$.]+\s*", text).end():]

        if text.startswith("("):
            depth = 0

            for at, char in enumerate(text):
                depth += {"(": 1, ")": -1}.get(char, 0)

                if depth == 0:
                    text = text[at + 1:].lstrip()
                    break

    stops = [at for at in (text.find("("), text.find("="), text.find("{"), text.find(";")) if at >= 0]
    first = min(stops, default=len(text))
    kind = TYPE_KEYWORD.search(text)

    if kind and kind.start() < first:
        return kind.group(1)

    if text.startswith("{") or re.match(r"static\s*\{", text):
        return "static" if text.startswith("static") else "init"

    head = re.sub(r"\[\s*\]", " ", text[:first])

    while re.search(r"<[^<>]*>", head):
        head = re.sub(r"<[^<>]*>", " ", head)

    if first < len(text) and text[first] != "(":
        head = head.split(",")[0]

    names = re.findall(r"[\w$]+", head)

    if not names:
        raise ValueError(f"メンバーの名前が読めない: {code.strip()[:80]!r}")

    return names[-1]


def attached(lines, code, start, low):
    """start の行(宣言の最初の行)のすぐ前に空行を挟まずに続くコメントの最初の行。目印 `// @...` は入れない。"""
    at = start

    while at > low and lines[at - 1].strip() and not code[at - 1].strip() and not LINE_MARK.match(lines[at - 1].strip()):
        at -= 1

    return at


def parse_java(lines, code=None):
    """lines を Lines、型の頭、メンバーの並びに分ける。つなぐと lines に戻る。型が無ければ全部が Lines。"""
    code = code if code is not None else scan(lines)
    depth = 0
    seen = None
    i = 0

    while i < len(lines):
        before = depth
        depth += code[i].count("{") - code[i].count("}")
        kind = TYPE_KEYWORD.search(code[i])
        seen = seen or (kind.group(1) if kind else None)
        i += 1

        if seen and before == 0 and depth == 1:
            break
    else:
        return [Lines(list(lines))]

    package = next((re.match(r"\s*package\s+([\w.]+)", c).group(1) for c in code[:i]
                    if re.match(r"\s*package\s", c)), "")
    low = max((k + 1 for k in range(i) if IMPORT.match(code[k])), default=0)
    decl = next(k for k in range(low, i) if code[k].strip())
    top = attached(lines, code, decl, low)
    out = [Lines(list(lines[:top]))]

    if top < decl:
        out.append(Member(package, seen, list(lines[top:decl]), "header"))

    out.append(Lines(list(lines[decl:i])))
    end = i

    while i < len(lines):
        while i < len(lines) and not code[i].strip():
            i += 1

        if i == len(lines) or code[i].strip().startswith("}"):
            break

        start = i
        braces = parens = 0
        decl = []

        while i < len(lines):
            braces += code[i].count("{") - code[i].count("}")
            parens += code[i].count("(") - code[i].count(")")
            decl.append(code[i])
            i += 1

            if braces < 0:
                raise ValueError(f"{i} 行目: メンバーの中括弧が閉じすぎている")

            if braces == 0 and parens == 0 and code[i - 1].rstrip().endswith((";", "}")):
                break
        else:
            raise ValueError(f"{start + 1} 行目からのメンバーが終わらない")

        first = attached(lines, code, start, end)

        while first > end and not lines[first - 1].strip():
            first -= 1

        out.append(Lines(list(lines[end:first])))
        out.append(Member(seen, member_name(" ".join(decl)), list(lines[first:i])))
        end = i

    out.append(Lines(list(lines[end:])))
    merged = []

    for one in out:
        if isinstance(one, Lines) and merged and isinstance(merged[-1], Lines):
            merged[-1].lines.extend(one.lines)
        elif not isinstance(one, Lines) or one.lines:
            merged.append(one)

    return merged


def is_java(path):
    return path.endswith(".java")


def segments(path, lines):
    return parse_java(lines) if is_java(path) else [Lines(list(lines))]


# 統合したファイルを読む ------------------------------------------------------------------------


class Block:
    """統合したファイルの塊 1 つ。range が None なら全部のバージョン。lines は目印の行を除いた行。"""

    def __init__(self, kind, lines, range_=None, owner=None, name=None):
        # kind は member、header、line
        self.kind = kind
        self.lines = lines
        self.range = range_
        self.owner = owner
        self.name = name
        self.index = None

    def covers(self, version):
        return self.range is None or version in self.range


class Source:
    """統合したファイル 1 つ。blocks はファイルの並び。"""

    def __init__(self, path, range_, blocks):
        self.path = path
        self.range = range_
        self.blocks = blocks

    def covers(self, version):
        return self.range is None or version in self.range

    def ids(self):
        return {f"{self.path}#{block.owner}.{block.name}" + (f"#{block.index}" if block.index else ""): block
                for block in self.blocks if block.kind != "line"}


def split_lines(lines, where):
    """メンバーの外の行を、`// @<範囲>` と `// @end` で塊に分ける。"""
    blocks = [Block("line", [])]

    for line in lines:
        mark = LINE_MARK.match(line.strip())

        if mark:
            range_ = None if mark.group(1) == "end" else parse_range(mark.group(1), where)
            blocks.append(Block("line", [], range_))
        else:
            blocks[-1].lines.append(line)

    return [block for block in blocks if block.lines]


def parse_range(text, where):
    try:
        return rulefile.Range.parse(text)
    except ValueError as problem:
        raise ValueError(f"{where}: {problem}") from None


def read_source(path, text):
    """統合したファイルを読む。目印の書き方の誤りは ValueError。"""
    lines = text.split("\n")
    range_ = None
    first = FILE_MARK.match(lines[0].strip())

    if first and first.group(1) == os.path.basename(path):
        range_ = parse_range(first.group(2), path)
        lines = lines[1:]

    blocks = []

    for segment in segments(path, lines):
        if isinstance(segment, Lines):
            blocks.extend(split_lines(segment.lines, path))
            continue

        where = f"{path}: {segment.owner}.{segment.name}"
        body = segment.lines
        marks = [k for k, line in enumerate(body) if MEMBER_MARK.match(line.strip())]

        if segment.kind == "header":
            # 型の頭は目印ごとに塊にする。目印が無ければ全部のバージョン
            if marks and marks[0] != 0:
                raise ValueError(f"{where}: 型の頭の目印は、型の説明のコメントの最初の行に書く")

            for k, at in enumerate(marks or [None]):
                end = marks[k + 1] if k + 1 < len(marks) else len(body)
                block = Block("header", body[0 if at is None else at + 1:end], None, segment.owner, segment.name)

                if at is not None:
                    mark = MEMBER_MARK.match(body[at].strip())

                    if (mark.group(1), mark.group(2)) != (segment.owner, segment.name):
                        raise ValueError(f"{where}: 目印は {mark.group(1)}.{mark.group(2)}")

                    block.range = parse_range(mark.group(3), where)

                blocks.append(block)

            continue

        mrange = None

        if marks:
            at = marks[0]

            if len(marks) > 1 or any(line.strip() for line in body[:at]):
                raise ValueError(f"{where}: メンバーの目印は、メンバーの最初の空でない行に 1 つだけ書く")

            mark = MEMBER_MARK.match(body[at].strip())

            if (mark.group(1), mark.group(2)) != (segment.owner, segment.name):
                raise ValueError(f"{where}: 目印 {mark.group(1)}.{mark.group(2)} の後のメンバーは "
                                 f"{segment.owner}.{segment.name}")

            mrange = parse_range(mark.group(3), where)
            body = body[:at] + body[at + 1:]

        if any(LINE_MARK.match(line.strip()) for line in body):
            raise ValueError(f"{where}: メンバーの中に `// @<範囲>` がある")

        blocks.append(Block("member", body, mrange, segment.owner, segment.name))

    counts = {}

    for block in blocks:
        counts[(block.owner, block.name)] = counts.get((block.owner, block.name), 0) + 1

    seen = {}

    for block in blocks:
        key = (block.owner, block.name)

        if block.kind != "line" and counts[key] > 1:
            seen[key] = seen.get(key, 0) + 1
            block.index = seen[key]

    return Source(path, range_, blocks)


def load_sources(root):
    """root(unify の作業ツリー)の DIRS の下のファイル。{パス: Source}。"""
    out = {}

    for top in DIRS:
        for folder, _, names in os.walk(os.path.join(root, top)):
            for name in sorted(names):
                full = os.path.join(folder, name)
                path = os.path.relpath(full, root).replace(os.sep, "/")

                with open(full, encoding="utf-8", newline="") as handle:
                    out[path] = read_source(path, handle.read())

    return out


# バージョンの木を書き出す ----------------------------------------------------------------------


def is_src(entry):
    """sources.lock の 1 件が src の分か(id が DIRS のどれかで始まる)。"""
    return entry.id.startswith(tuple(top + "/" for top in DIRS))


def restore(sources, entries, apply=True):
    """sources.lock の src の分(prestage.Source)を塊に戻す。戻し先が無い、at が外なら ValueError。
    apply が偽なら戻さずに確かめるだけ。"""
    ids = {}

    for source in sources.values():
        ids.update(source.ids())

    shifted = {}

    for one in entries:
        block = ids.get(one.id)

        if block is None:
            raise ValueError(f"sources.lock の {one.id} に当たる塊が無い")

        offset = shifted.get(one.id, 0)

        if not 0 <= one.at <= len(block.lines):
            raise ValueError(f"sources.lock の {one.id} の at {one.at} が本体の外")

        if apply:
            block.lines[one.at + offset:one.at + offset] = one.text

        shifted[one.id] = offset + len(one.text)


def render(source, version, mc):
    """version の中身。そのバージョンに無いファイルは None。"""
    if not source.covers(version):
        return None

    lines = [line for block in source.blocks if block.covers(version) for line in block.lines]

    return "\n".join(PLACEHOLDER.sub(mc, line) for line in lines)


def write_tree(root, version, mc, entries, out):
    """version のソースの木を out に書く。entries は sources.lock の src の分。書いたファイルの数。"""
    sources = load_sources(root)
    restore(sources, entries)
    count = 0

    for path, source in sorted(sources.items()):
        text = render(source, version, mc)

        if text is None:
            continue

        target = os.path.join(out, path.replace("/", os.sep))
        os.makedirs(os.path.dirname(target), exist_ok=True)

        with open(target, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text)

        count += 1

    return count


def lint(root, versions):
    """統合したソースの目印と、各バージョンの sources.lock の src の分が戻せるか。versions は
    {バージョン: sources.lock の src の分}。誤りの並び。"""
    try:
        sources = load_sources(root)
    except ValueError as problem:
        return [str(problem)]

    problems = []

    for version, entries in versions.items():
        try:
            restore(sources, entries, apply=False)
        except ValueError as problem:
            problems.append(f"versions/{version}/sources.lock: {problem}")

    return problems
