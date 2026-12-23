"""全バージョン共通の規則をバージョンごとに当てる。

    python tools/shifu.py resolve <バージョン> [--tree <木>] [--adapter-tree <木>] [--base-tree <木>] [--check]
    python tools/shifu.py apply <バージョン> <木> [--adapter <木>]
    python tools/shifu.py lint
    python tools/shifu.py fmt [--check] [<ファイル> ...]
    python tools/shifu.py pretree <バージョン> <出力の木> [--base] [--work <作業場所>]
    python tools/shifu.py src <バージョン> <出力の木>
    python tools/shifu.py javac <バージョン> <出力> [--base-tree <木>] [--adapter-tree <木>]
    python tools/shifu.py tree <バージョン> <出力の木> --paper <作業場> --adapter <木> --required <ファイル>
        --work <作業場所> [--locked]
    python tools/shifu.py env <バージョン>
    python tools/shifu.py methods <バージョン> <出力>
    python tools/shifu.py port new <新> --from <旧> [--commit <sha>]
    python tools/shifu.py port check <新> --from <旧>
    python tools/shifu.py port split <rule の id> <新> [<欄> ...]

resolve は <木> で anchor を照合して versions/<バージョン>/anchors.lock を書き、--base-tree の木で前の段
(patches/access、narrow、shim、hand)を照合して versions/<バージョン>/pretree.lock を書く。--check は書かずに
差だけ出し、違えば 1 で終わる。<木> は書式 A の前の段(access、narrow、shim、hand)まで当てた木。
--tree を省くと versions/<バージョン>/local.toml(git 管理外)の input_tree を使う。
--base-tree は pretree --base で作る木で、省くと local.toml の base_tree を使う。
patches/adapter の replace は --adapter-tree(省くと local.toml の adapter_tree)で照合する。
アダプタ層の木は Paper の src/main/java(HEAD。classic は alternate を除く)。

apply は lock の anchor で規則を当てる。<木> には patches/anon、wire、events、decompile、expr を、
--adapter の木には patches/adapter を当てる。--adapter を省くと patches/adapter は当てない。
<木> は resolve に渡したのと同じ段の木。

pretree は書式 A の前の段まで当てた木を作る(tools/rules/pretree.py)。
src は src/event、src/paper、shifu-bootstrap、shifu-events から、そのバージョンのソースの木を <出力の木> に書く
(tools/rules/srctree.py)。
javac は src/event と、規則と hand を当てた vanilla の木のうち dev.shifu を参照するか書き換えたファイルと、
patches/adapter で書き換えたアダプタ層のファイルを javac でコンパイルし、エラーを <出力>/errors.txt に書く
(tools/rules/javacheck.py)。--base-tree と --adapter-tree は resolve と同じく local.toml で省ける。
JDK は local.toml の jdk か環境変数 SHIFU_JDK17 / SHIFU_JDK21 / SHIFU_JDK25 で渡す。
tree は tools/make/closure.sh が 1 周ごとに呼ぶ。pretree で書式 A の前の段まで当てた木を <出力の木> に作り、
patches/anon、wire、events、decompile、expr を当てる。patches/adapter は --adapter の木(Paper の作業場の
src/main/java。closure.sh が素に戻してから渡す)にその場で当てる。--required は closure が育てている
required-members.txt。--locked が無ければ lock と照合せずに照合し直して当てる(要求が揃う前の回は make_shim の
出力が lock を作ったときと違う)。--locked なら pretree.lock と anchors.lock で当て、違えば止まる。
env は versions/<バージョン>/version.toml の値を sh の代入の形で書く(tools/make/env.sh が読む)。
methods は patches/decompile/exprs.rules のうちそのバージョンに当たる規則の method: を <出力> に書く
(tools/make/postcompile.sh の SemDiff に渡す)。
port は新しい Minecraft のバージョンへ rule を移すときに使う(tools/rules/port.py)。new は versions/<新> を作り、
check は当たらない rule などの一覧を build/<新>/port/port.md に書き、split は rule の variant を <新> で分ける。
fmt は patches の .rules と .java.add の書き方をそろえる(tools/rules/fmt.py)。ファイルを省くと全部。規則の中身が
変わるファイルは書かずに理由を出して 1 で終わる。--check は書かずに、差のあるファイルを並べて 1 で終わる。
anchor / replace の字下げが変わると anchors.lock の anchor の字下げも変わるので、当て直す前に resolve する。
lint は patches の規則の書き方と、src/event などの目印の書き方と、versions/<バージョン>/sources.lock が塊に
戻せるかを見る。続けて、どのバージョンにも当たらない規則と variant、versions/ に無いバージョンを端に書いた range、
同じ中身の variant、with が一部のバージョンに無い規則、コメントが指すこのリポジトリのファイルが無いものを見る
(tools/rules/rulelint.py)。誤りがあれば 1 で終わる。書き方のそろい方は fmt --check で見る。
"""

import difflib
import os
import sys
import tomllib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools", "rules"))

import anchors  # noqa: E402
import fmt  # noqa: E402
import javacheck  # noqa: E402
import port  # noqa: E402
import prestage  # noqa: E402
import pretree  # noqa: E402
import rulefile  # noqa: E402
import rulelint  # noqa: E402
import srctree  # noqa: E402

PATCHES = os.path.join(ROOT, "patches")


def version_dir(version):
    path = os.path.join(ROOT, "versions", version)

    if not os.path.isfile(os.path.join(path, "version.toml")):
        raise SystemExit(f"versions/{version}/version.toml が無い")

    return path


def lock_path(version):
    return os.path.join(version_dir(version), "anchors.lock")


def input_tree(version, given, key="input_tree", option="--tree"):
    if given:
        return given

    local = os.path.join(version_dir(version), "local.toml")

    if os.path.isfile(local):
        with open(local, "rb") as handle:
            tree = tomllib.load(handle).get(key)

        if tree:
            return tree

    raise SystemExit(f"照合する木が決まらない。{option} か versions/{version}/local.toml の {key} で渡す")


def take(args, option):
    """args から `option <値>` を抜く。無ければ None。"""
    if option not in args:
        return None

    at = args.index(option)
    value = args[at + 1]
    del args[at:at + 2]

    return value


def load():
    rules = anchors.load_rules(PATCHES)
    problems = rulefile.lint([rule for stage in rules.values() for rule in stage])

    if problems:
        for line in problems:
            print(line, file=sys.stderr)

        raise SystemExit(f"規則の誤り {len(problems)} 件")

    return rules


def load_pre():
    """前の段の規則(patches/access、narrow、shim、hand)と、全部のバージョンの sources.lock を読めるか見る。"""
    rules = prestage.load_rules(PATCHES)
    problems = rulefile.lint(rules["access"] + rules["narrow"])

    for version in sorted(os.listdir(os.path.join(ROOT, "versions")), key=rulefile.version_key):
        try:
            pretree.load(version)
        except ValueError as problem:
            problems.append(f"versions/{version}/sources.lock: {problem}")

    if problems:
        for line in problems:
            print(line, file=sys.stderr)

        raise SystemExit(f"前の段の規則の誤り {len(problems)} 件")

    return rules


def save(text, path, name, version, count, check):
    """lock を書く。check なら書かずに比べ、違えば差を出して 1。"""
    old = ""

    if os.path.isfile(path):
        with open(path, encoding="utf-8") as handle:
            old = handle.read()

    if check:
        if old == text:
            print(f"{name} {version}: 変わらない({count} 件)")
            return 0

        sys.stdout.writelines(difflib.unified_diff(old.splitlines(True), text.splitlines(True), name, "resolve"))
        return 1

    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write(text)

    print(f"{name} {version}: {count} 件")
    return 0


def cmd_resolve(args):
    check = "--check" in args
    args = [arg for arg in args if arg != "--check"]
    tree = take(args, "--tree")
    adapter = take(args, "--adapter-tree")
    base = take(args, "--base-tree")
    (version,) = args
    load_pre()
    rules = load()

    try:
        found, _ = prestage.run(input_tree(version, base, "base_tree", "--base-tree"), pretree.load(version))
    except LookupError as problem:
        print(problem, file=sys.stderr)
        return 1

    code = save(prestage.format_lock(version, found), pretree.lock_path(version), "pretree.lock", version,
                len(found), check)
    entries, problems = anchors.resolve(input_tree(version, tree), rules, version,
                                        input_tree(version, adapter, "adapter_tree", "--adapter-tree"))

    if problems:
        for line in problems:
            print(line, file=sys.stderr)

        print(f"止まった: {len(problems)} 件", file=sys.stderr)
        return 1

    return save(anchors.format_lock(version, entries), lock_path(version), "anchors.lock", version,
                len(entries), check) or code


def cmd_apply(args):
    adapter = take(args, "--adapter")
    version, tree = args
    rules = load()

    with open(lock_path(version), encoding="utf-8") as handle:
        entries = anchors.parse_lock(handle.read())

    try:
        files = anchors.apply(tree, rules, entries, version, adapter)
    except LookupError as problem:
        print(problem, file=sys.stderr)
        return 1

    print(f"当てた規則: {len(entries)} 件 / {files} ファイル")
    return 0


def src_entries(version):
    """versions/<バージョン>/sources.lock の、Java のソースの分。"""
    path = prestage.sources_path(version_dir(version))

    if not os.path.isfile(path):
        return []

    with open(path, encoding="utf-8") as handle:
        return [one for one in prestage.parse_sources(handle.read(), path) if srctree.is_src(one)]


def load_src():
    """Java のソースの目印と、全部のバージョンの sources.lock の src の分を戻せるか見る。"""
    versions = sorted(os.listdir(os.path.join(ROOT, "versions")), key=rulefile.version_key)
    problems = srctree.lint(ROOT, {version: src_entries(version) for version in versions})

    if problems:
        for line in problems:
            print(line, file=sys.stderr)

        raise SystemExit(f"Java のソースの誤り {len(problems)} 件")


def cmd_lint(args):
    rules = load()
    pre = load_pre()
    load_src()
    known = versions()
    problems = rulelint.rules([one for stage in rules.values() for one in stage] + pre["access"] + pre["narrow"], known)
    problems += rulelint.adds(pre["shim"] + pre["hand"], known)
    problems += rulelint.sources(srctree.load_sources(ROOT), known)
    problems += rulelint.paths(ROOT)

    if problems:
        for line in problems:
            print(line, file=sys.stderr)

        print(f"誤り {len(problems)} 件", file=sys.stderr)
        return 1

    print("誤りなし")
    return 0


def versions():
    return sorted(os.listdir(os.path.join(ROOT, "versions")), key=rulefile.version_key)


def rule_files():
    return [os.path.join(base, name) for base, _, names in sorted(os.walk(PATCHES)) for name in sorted(names)
            if name.endswith((".rules", ".java.add"))]


def cmd_fmt(args):
    check = "--check" in args
    paths = [arg for arg in args if arg != "--check"] or rule_files()
    known = versions()
    changed = failed = 0

    for path in paths:
        source = os.path.abspath(path).removeprefix(PATCHES + os.sep).replace(os.sep, "/")

        with open(path, encoding="utf-8") as handle:
            text = handle.read()

        try:
            new = fmt.format_text(text, source, known)
        except ValueError as problem:
            print(problem, file=sys.stderr)
            failed += 1
            continue

        if new == text:
            continue

        changed += 1
        print(source)

        if not check:
            with open(path, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(new)

    print(f"{len(paths)} ファイルのうち、{'差がある' if check else '書き直した'}もの {changed}、整形できないもの {failed}")
    return 1 if failed or check and changed else 0


def cmd_src(args):
    version, out = args

    with open(os.path.join(version_dir(version), "version.toml"), "rb") as handle:
        mc = tomllib.load(handle)["mc"]

    try:
        count = srctree.write_tree(ROOT, version, mc, src_entries(version), out)
    except ValueError as problem:
        print(problem, file=sys.stderr)
        return 1

    print(f"{version}: {count} ファイル")
    return 0


def local_toml(version):
    path = os.path.join(version_dir(version), "local.toml")

    if not os.path.isfile(path):
        return {}

    with open(path, "rb") as handle:
        return tomllib.load(handle)


def cmd_javac(args):
    base = take(args, "--base-tree")
    adapter = take(args, "--adapter-tree")
    version, out = args
    load()

    try:
        return javacheck.run(version, out, input_tree(version, base, "base_tree", "--base-tree"),
                             input_tree(version, adapter, "adapter_tree", "--adapter-tree"), local_toml(version),
                             src_entries(version))
    except (LookupError, ValueError) as problem:
        print(problem, file=sys.stderr)
        return 1


def cmd_tree(args):
    locked = "--locked" in args
    args = [arg for arg in args if arg != "--locked"]
    paper = take(args, "--paper")
    adapter = take(args, "--adapter")
    required = take(args, "--required")
    work = take(args, "--work")
    version, out = args
    rules = load()

    try:
        pretree.build(version, out, work=work, paper=paper, required=required, locked=locked)
    except LookupError as problem:
        print(f"pretree.lock: {problem}", file=sys.stderr)
        return 1

    if locked:
        with open(lock_path(version), encoding="utf-8") as handle:
            entries = anchors.parse_lock(handle.read())
    else:
        entries, problems = anchors.resolve(out, rules, version, adapter)

        if problems:
            for line in problems:
                print(line, file=sys.stderr)

            print(f"止まった: {len(problems)} 件", file=sys.stderr)
            return 1

    try:
        files = anchors.apply(out, rules, entries, version, adapter)
    except LookupError as problem:
        print(f"anchors.lock: {problem}", file=sys.stderr)
        return 1

    print(f"{version}: 当てた規則 {len(entries)} 件 / {files} ファイル{'(lock で照合)' if locked else ''}")
    return 0


def cmd_env(args):
    """sh の代入。値は単一引用符で囲む。"""
    (version,) = args

    with open(os.path.join(version_dir(version), "version.toml"), "rb") as handle:
        conf = tomllib.load(handle)

    low, high = javacheck.jdk_major(version)
    key = rulefile.version_key(version)
    values = {
        "MC_VERSION": conf["mc"],
        "LAYOUT": conf["layout"],
        "PAPER_COMMIT": conf["paper_commit"],
        "MOONRISE": "1" if conf.get("moonrise") else "",
        # paperweight の版を Paper の build.gradle.kts の書いたものから差し替える(tools/make/setup.sh)。
        # 空なら差し替えない
        "PAPERWEIGHT": conf.get("paperweight", ""),
        # classic の vanilla の木の作り方。空なら paperweight の decompileJar.jar、codebook なら
        # tools/make/vanilla-tree.ps1(tools/make/setup-classic.sh)
        "VANILLA_TREE": conf.get("vanilla_tree", ""),
        # classic の Paper のパッチの当て方(tools/make/setup-classic.sh)。空ならファイルごと、am なら
        # paperweight の git am が通ったところまで使う
        "PAPER_APPLY": conf.get("paper_apply", ""),
        # 1.16.5 以前の Paper は ./paper の bash と maven で組む版で、tools/make/setup-spigot.sh で作業場を作る
        "SETUP": "setup.sh" if conf["layout"] != "classic" else (
            "setup-spigot.sh" if key < (1, 17) else "setup-classic.sh"),
        "JDK_MIN": str(low),
        "JDK_MAX": str(high or 99),
        # Spigot 向けのプラグインを写す表(tools/make/make_plugin_mappings.py)を作るか。
        # ブランチの closure.sh で作っていたのは 1.14〜1.19.4
        "PLUGIN_MAPPINGS": "1" if key <= (1, 19, 4) else "",
        # Shifu が触ったファイルだけを Paper-Server に写すか(tools/make/env.sh の shifu_stage_tree)。
        # ブランチで closure.ps1 -TouchedOnly で組んでいたのは 1.14〜1.19.4
        "TOUCHED_ONLY": "1" if key <= (1, 19, 4) else "",
    }

    for name, value in values.items():
        print(f"{name}='{value}'")

    return 0


def cmd_methods(args):
    version, out = args
    rules = load()["decompile"]
    lines = [f"method: {method}" for one in anchors.selected_for(rules, version)
             if one.rule.source == "decompile/exprs.rules" for method in one.methods]

    with open(out, "w", encoding="utf-8", newline="\n") as handle:
        handle.writelines(line + "\n" for line in lines)

    print(f"{version}: method {len(lines)} 件")
    return 0


def cmd_port(args):
    old = take(args, "--from")
    commit = take(args, "--commit")
    command, *rest = args

    if command == "split":
        return port.split(rest[0], rest[1], rest[2:])

    (version,) = rest

    if old is None:
        raise SystemExit("--from <旧> が要る")

    version_dir(old)

    if command == "new":
        return port.new(version, old, commit)

    if command != "check":
        raise SystemExit(f"知らない port の命令: {command}")

    version_dir(version)
    load()
    port.check(version, old, (input_tree(old, None, "base_tree", "--base-tree"),
                              input_tree(old, None, "adapter_tree", "--adapter-tree")))

    return 0


def main():
    commands = {"resolve": cmd_resolve, "apply": cmd_apply, "lint": cmd_lint, "fmt": cmd_fmt, "pretree": pretree.main,
                "src": cmd_src, "javac": cmd_javac, "tree": cmd_tree, "env": cmd_env, "methods": cmd_methods,
                "port": cmd_port}

    if len(sys.argv) < 2 or sys.argv[1] not in commands:
        print(__doc__, file=sys.stderr)
        return 2

    return commands[sys.argv[1]](sys.argv[2:])


if __name__ == "__main__":
    sys.exit(main())
