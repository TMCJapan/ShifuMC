"""全バージョン共通の規則を版ごとに当てる。

    python tools/shifu.py resolve <版> [--tree <木>] [--adapter-tree <木>] [--check]
    python tools/shifu.py apply <版> <木> [--adapter <木>]
    python tools/shifu.py lint
    python tools/shifu.py pretree <版> <出力の木> [--old <木>] [--work <作業場所>]

resolve は <木> で anchor を照合して versions/<版>/anchors.lock を書く。--check は書かずに
差だけ出し、違えば 1 で終わる。<木> は書式 A の前の段(access、shim、hand)まで当てた木。
--tree を省くと versions/<版>/local.toml(git 管理外)の input_tree を使う。
patches/adapter の replace は --adapter-tree(省くと local.toml の adapter_tree)で照合する。
アダプタ層の木は Paper の src/main/java(HEAD。classic は alternate を除く)。

apply は lock の anchor で規則を当てる。<木> には patches/anon、wire、events、decompile、expr を、
--adapter の木には patches/adapter を当てる。--adapter を省くと patches/adapter は当てない。
<木> は resolve に渡したのと同じ段の木。

pretree は書式 A の前の段まで当てた木を作る(tools/rules/pretree.py)。
"""

import difflib
import os
import sys
import tomllib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools", "rules"))

import anchors  # noqa: E402
import pretree  # noqa: E402
import rulefile  # noqa: E402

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


def cmd_resolve(args):
    check = "--check" in args
    args = [arg for arg in args if arg != "--check"]
    tree = take(args, "--tree")
    adapter = take(args, "--adapter-tree")
    (version,) = args
    rules = load()
    entries, problems = anchors.resolve(input_tree(version, tree), rules, version,
                                        input_tree(version, adapter, "adapter_tree", "--adapter-tree"))

    if problems:
        for line in problems:
            print(line, file=sys.stderr)

        print(f"止まった: {len(problems)} 件", file=sys.stderr)
        return 1

    text = anchors.format_lock(version, entries)
    path = lock_path(version)
    old = ""

    if os.path.isfile(path):
        with open(path, encoding="utf-8") as handle:
            old = handle.read()

    if check:
        if old == text:
            print(f"anchors.lock {version}: 変わらない({len(entries)} 件)")
            return 0

        sys.stdout.writelines(difflib.unified_diff(
            old.splitlines(True), text.splitlines(True), "anchors.lock", "resolve"))
        return 1

    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write(text)

    print(f"anchors.lock {version}: {len(entries)} 件")
    return 0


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


def cmd_lint(args):
    load()
    print("誤りなし")
    return 0


def main():
    commands = {"resolve": cmd_resolve, "apply": cmd_apply, "lint": cmd_lint, "pretree": pretree.main}

    if len(sys.argv) < 2 or sys.argv[1] not in commands:
        print(__doc__, file=sys.stderr)
        return 2

    return commands[sys.argv[1]](sys.argv[2:])


if __name__ == "__main__":
    sys.exit(main())
