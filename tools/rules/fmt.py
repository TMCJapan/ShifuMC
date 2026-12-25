"""patches の .rules と .java.add の書き方をそろえる(tools/shifu.py fmt)。

.rules で直すもの: rule の間の空行(1 つ)、フィールドの順(ORDER)、variant の順(バージョンの古い順)、同じ中身の variant
(1 つにまとめる)、version range の書き方、anchor / replace / with の余分なインデント、行末の空白、ファイルの前後の空行。
rule の順は変えない(id がファイルの中の番号)。コメントは後に続くフィールドと一緒に動かし、rule の頭のコメントは頭に残す。

insert / insert-after のインデントは、そのままツリーに入るインデントなので変えない(anchor の行のインデントに足される)。
書式 C(line / unfinal / implements)のインデントは照合に使うので変えない。
method は 1 つのバージョンに何行でも当たるので、並べ替えもまとめもしない。

.java.add で直すもの: 目印の行と、ブロックの間の空行(続いていれば 1 つ、無ければ足す)。ブロックの順は変えない。
ブロックの後ろの空行はツリーに入るので、ブロックの間の空行が変わると、そのバージョンの lock を resolve し直すことになる。

書き直す前と後を読み比べ、どれかのバージョンで rule の id か中身が変わるなら ValueError。
"""

import rulefile

ORDER = ("versions", "file", "vars", "method", "anchor", "replace", "line", "unfinal", "insert", "insert-after",
         "with", "implements", "count")
# rule の頭(照合するフィールド)より前に書くフィールド
BEFORE = ("versions", "file", "vars", "method")
DEDENT = ("anchor", "replace", "with")


class Field:
    def __init__(self, key, range_, value, notes):
        self.key = key
        self.range = range_
        self.value = value
        self.body = []
        # フィールドの前のコメントの行と、その間の空行
        self.notes = notes


def join(parts, versions):
    """区間を古い順に並べ、間に versions のバージョンが無い区間どうしをつないだ Range。全部のバージョンなら None。"""
    def low_of(part):
        return rulefile.version_key(part[0]) if part[0] else ()

    out = []

    for low, high in sorted(parts, key=low_of):
        if out and not (out[-1][1] and any(rulefile.version_key(out[-1][1]) < rulefile.version_key(one)
                                          < rulefile.version_key(low) for one in versions)):
            out[-1] = (out[-1][0], high)
        else:
            out.append((low, high))

    return None if out == [(None, None)] else rulefile.Range(parts=out)


def squeeze(lines):
    """続いた空行を 1 つにし、頭の空行を落とす。"""
    return [line.rstrip() for at, line in enumerate(lines) if line.strip() or at > 0 and lines[at - 1].strip()]


def read_rules(text, source):
    """(rule ごとのフィールドの並び, 終わりのコメント)。フィールドと rule の区切り方は rulefile.parse と同じ。"""
    rules = []
    notes = []
    body = None
    last = None

    for number, raw in enumerate(text.split("\n"), 1):
        line = raw.rstrip()

        if body is not None and (line.startswith("    ") or not line):
            body.append(line[4:])
            continue

        body = None
        stripped = line.strip()

        if not stripped or stripped.startswith("#"):
            notes.append(stripped)
            continue

        key, range_, value = rulefile.split_key(stripped, source, number)
        field = Field(key, range_, value, notes)
        notes = []

        if last is None or last not in BEFORE and (key in BEFORE or key in rulefile.FORMS and key != last):
            rules.append([])

        rules[-1].append(field)
        last = key

        if key in rulefile.BODY_KEYS:
            body = field.body

    return rules, rulefile.trim(notes)


def format_rule(fields, versions):
    """rule 1 つの行の並び。"""
    lead = fields[0].notes
    fields[0].notes = []
    variants = {}
    out = []

    for field in fields:
        rulefile.trim(field.body)

        if field.key in DEDENT:
            field.body = rulefile.dedent(field.body)

        if field.key == "versions":
            field.value = str(join(rulefile.Range.parse(field.value).parts, versions) or "..")

        parts = field.range.parts if field.range else [(None, None)]
        same = variants.get((field.key, field.value, tuple(field.body))) if field.key != "method" else None

        if same:
            same.range = join((same.range.parts if same.range else [(None, None)]) + parts, versions)
            same.notes += field.notes
            continue

        field.range = join(parts, versions)
        variants[(field.key, field.value, tuple(field.body))] = field
        out.append(field)

    def order(field):
        low = field.range.low if field.range and field.key != "method" else None

        return ORDER.index(field.key), rulefile.version_key(low) if low else ()

    lines = list(lead)

    for field in sorted(out, key=order):
        lines += rulefile.trim(field.notes)
        lines.append(f"{field.key}{f' @{field.range}' if field.range else ''}: {field.value}".rstrip())
        lines += ["    " + line if line else "" for line in field.body]

    return lines


def format_rules(text, source, versions):
    rules, tail = read_rules(text, source)
    blocks = [format_rule(fields, versions) for fields in rules] + ([tail] if tail else [])
    lines = []

    for block in blocks:
        # コメントの行は空行の数だけそろえる。本体の空行は変えない
        head = next((at for at, line in enumerate(block) if line and not line.startswith("#")), len(block))
        lines += ([""] if lines else []) + squeeze(block[:head]) + block[head:]

    return "\n".join(lines) + "\n"


def format_add(text, versions):
    out = []
    # ブロックの終わりかもしれない行(空行と、1 文字目からの説明)
    gap = []

    for line in text.split("\n"):
        mark = rulefile.ADD_MARK.match(line.strip())

        if mark:
            range_ = join(rulefile.Range.parse(mark.group(3)).parts, versions) if mark.group(3) else None
            out += ([""] if out else []) + squeeze(gap)
            out.append(f"// {mark.group(1)}.{mark.group(2)}" + (f" @{range_}" if range_ else ""))
            gap = []
        elif not line.strip() or line.startswith("//"):
            gap.append(line)
        else:
            out += gap + [line]
            gap = []

    out += [""] + squeeze(gap)

    return "\n".join(rulefile.trim(out)) + "\n"


def view_rules(text, source, versions):
    """{(id, バージョン): そのバージョンでの中身}。中身は照合と差し込みの結果が決まる形。"""
    out = {}

    for rule in rulefile.parse(text, source):
        for version in versions:
            try:
                one = rule.select(version)
            except LookupError as problem:
                out[rule.id, version] = str(problem)
                continue

            if one is None:
                out[rule.id, version] = None
                continue

            anchor = one.anchor if one.head in rulefile.ACCESS else [line.strip() for line in one.anchor]
            before = rulefile.dedent(one.before) if one.head == "replace" else one.before
            out[rule.id, version] = (one.target, one.vars, one.methods, one.head, anchor, before, one.after, one.count)

    return out


def view_add(text, source, versions):
    """view_rules と同じ。ブロックの後ろの空行は見ない。"""
    return {(block.id, version): rulefile.trim(block.lines[:]) if block.covers(version) else None
            for block in rulefile.parse_add(text, source) for version in versions}


def format_text(text, source, versions):
    """書き直した中身。source は patches からの相対パス。rule の中身が変わるなら ValueError。"""
    if source.endswith(".rules"):
        new = format_rules(text, source, versions)
        view = view_rules
    else:
        new = format_add(text, versions)
        view = view_add

    old = view(text, source, versions)
    got = view(new, source, versions)

    if list(old) != list(got):
        raise ValueError(f"{source}: 整形すると rule の id が変わる")

    for (id_, version), one in old.items():
        if got[id_, version] != one:
            raise ValueError(f"{source}: 整形すると {id_} の {version} の中身が変わる")

    return new
