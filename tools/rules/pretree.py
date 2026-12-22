"""書式 A の前の段まで当てた木(resolve と apply に渡す木)を作る。

    python tools/shifu.py pretree <バージョン> <出力の木> [--base] [--work <作業場所>] [--paper <作業場>]
        [--required <required-members.txt>]

手順は各ブランチの tools/closure.sh の 1 周目の前半と同じ。使うのは unify の tools と patches と
versions/<バージョン>/ だけで、Paper の作業場(--paper、省くとリポジトリの親の shifu-pw/<バージョン>)は
読むだけ。required-members.txt は --required で渡す。省くと build/<バージョン>/required-members.txt
(tools/make/closure.sh が作る)を読む。

  1. vanilla の基点 commit(tree の履歴で件名が base_subject で終わる最初の commit)を取り出す
  2. tools/shim/add_new_files.py で、Paper が丸ごと足すファイルを置く
  3. mache: tools/shim/make_shim.py で、要求されたメンバーを Paper のパッチから足す
     classic: Paper-Server の src/main/java(HEAD。closure.sh は checkout -- で index に戻すので、
     index に src/main/java の差分があれば止める)から alternate を除いたものを読み、
     tools/shim/make_classic_shim.py の出力(.add)を、hand と access に譲りながら当てる
  4. --base ならここで止める。この木で versions/<バージョン>/pretree.lock を resolve する
  5. versions/<バージョン>/pretree.lock で access、narrow、shim、hand を当てる(tools/rules/prestage.py)

make_shim と make_classic_shim の出力が譲る先(hand の塊と access の line: の規則)と、make_classic_shim が
足さないもの(patches/shim-skip.txt)は、統合した規則のそのバージョンの分を使う。

version.toml の moonrise が true のバージョン(1.21〜1.21.3)は、ブランチの env.sh の shifu_reset_paper と同じく
Paper-Server から moonrise(ca/spottedleaf/moonrise)、PoiAccess、ChunkDebugCommand、FixLightCommand、
StackedContentsExtrasMap を除いて読み、make_classic_shim に moonrise を渡す。shifu_reset_paper は除いた後に
ブランチの src/paper/java を重ねるが、重ねても重ねなくても 3 バージョンとも木は同じだった(2026-12-18)ので重ねない。
"""

import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
import tomllib

import prestage
import rulefile
import srctree

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PATCHES = os.path.join(ROOT, "patches")
sys.path.insert(0, os.path.join(ROOT, "tools", "shim"))

import add_new_files  # noqa: E402
import make_classic_shim  # noqa: E402
import make_shim  # noqa: E402

MOONRISE = ("ca/spottedleaf/moonrise", "io/papermc/paper/util/PoiAccess.java",
            "io/papermc/paper/command/subcommands/ChunkDebugCommand.java",
            "io/papermc/paper/command/subcommands/FixLightCommand.java",
            "io/papermc/paper/inventory/recipe/StackedContentsExtrasMap.java")


def version_dir(version):
    return os.path.join(ROOT, "versions", version)


def config(version):
    with open(os.path.join(version_dir(version), "version.toml"), "rb") as handle:
        return tomllib.load(handle)


def workspace(version):
    """Paper の作業場。tools/make/env.sh の既定と同じ場所。"""
    return os.path.join(os.path.dirname(ROOT), "shifu-pw", version)


def required_path(version):
    return os.path.join(ROOT, "build", version, "required-members.txt")


def extract(repo, ref, dest, *paths):
    """git archive の中身を dest に広げる。repo は読むだけ。"""
    os.makedirs(dest, exist_ok=True)
    proc = subprocess.Popen(["git", "-C", repo, "archive", "--format=tar", ref, *paths], stdout=subprocess.PIPE)

    with tarfile.open(fileobj=proc.stdout, mode="r|") as archive:
        archive.extractall(dest, filter="data")

    # tar の末尾の詰め物を読み残すと git が書き込みで止まる
    proc.stdout.read()

    if proc.wait() != 0:
        raise SystemExit(f"git archive が失敗した: {repo} {ref}")


def git_out(repo, *args):
    return subprocess.run(["git", "-C", repo, *args], capture_output=True, check=True).stdout.decode("utf-8")


def base_commit(tree, subject):
    for line in git_out(tree, "log", "--format=%H %s").splitlines():
        sha, _, rest = line.partition(" ")

        if rest.endswith(subject):
            return sha

    raise SystemExit(f"{tree} の履歴に「{subject}」の commit が無い")


def shim_skips(version):
    """patches/shim-skip.txt のうち version の分。(相対パス, 所有クラス, 名前) の集合。

    1 行に `<相対パス> <所有クラス>.<名前>`。一部のバージョンだけのものは後ろに ` @<下限>..<上限>`。
    """
    out = set()

    with open(os.path.join(PATCHES, "shim-skip.txt"), encoding="utf-8") as handle:
        for line in handle:
            words = line.split("#")[0].split()

            if not words:
                continue

            if len(words) == 3 and words[2].startswith("@"):
                if version not in rulefile.Range.parse(words[2][1:]):
                    continue
            elif len(words) != 2:
                raise SystemExit(f"shim-skip.txt の読めない行: {line.strip()}")

            owner, _, name = words[1].rpartition(".")
            out.add((words[0], owner, name))

    return out


def load(version):
    """version で当てる前の段の規則(prestage.selected)。"""
    rules = prestage.load_rules(PATCHES)
    path = prestage.sources_path(version_dir(version))
    sources = []

    if os.path.isfile(path):
        with open(path, encoding="utf-8") as handle:
            sources = [one for one in prestage.parse_sources(handle.read(), path) if not srctree.is_src(one)]

    return prestage.selected(rules, version, sources)


def lock_path(version):
    return os.path.join(version_dir(version), "pretree.lock")


def build_base(version, out, chosen, work, paper=None, required=None):
    """手順 1〜3。"""
    conf = config(version)
    paper = paper or workspace(version)
    tree = os.path.join(paper, conf["tree"])
    sources = os.path.join(paper, conf["sources"])
    required = required or required_path(version)
    yields = prestage.yields_for(chosen)

    extract(tree, base_commit(tree, conf["base_subject"]), out)
    add_new_files.run(sources, out)

    if conf["layout"] != "classic":
        make_shim.run(sources, out, required, yields, version)
        return

    server = os.path.join(paper, "Paper-Server")

    if git_out(server, "--no-optional-locks", "diff", "--cached", "--name-only", "--", "src/main/java"):
        raise SystemExit(f"{server} の index に src/main/java の差分がある(HEAD と違う)")

    adapter = os.path.join(work, "adapter")
    shutil.rmtree(adapter, ignore_errors=True)
    extract(server, "HEAD", adapter, "src/main/java")
    java = os.path.join(adapter, "src", "main", "java")

    for rel in ("alternate",) + (MOONRISE if conf.get("moonrise") else ()):
        path = os.path.join(java, rel.replace("/", os.sep))

        if os.path.isdir(path):
            shutil.rmtree(path)
        elif os.path.isfile(path):
            os.remove(path)

    shim = os.path.join(work, "classic-shim")
    shutil.rmtree(shim, ignore_errors=True)
    here = os.getcwd()

    # make_classic_shim は木の中で呼ばれる前提(closure.sh と同じ)
    try:
        os.chdir(out)
        make_classic_shim.run(java, ".", shim, required, shim_skips(version), version, bool(conf.get("moonrise")))
    finally:
        os.chdir(here)

    groups = [(source.split("/", 1)[1][:-len(".add")], rulefile.parse_add(text, source))
              for source, text in prestage.walk(shim, ".add")]
    prestage.apply_adds(out, groups, yields)


def build(version, out, base_only=False, work=None, paper=None, required=None, locked=True):
    """locked が False なら pretree.lock と照合せずに当てる(closure の途中の回。要求がまだ揃っていない)。"""
    if os.path.exists(out):
        raise SystemExit(f"{out} がもうある")

    chosen = load(version)
    own = work is None
    work = work or tempfile.mkdtemp(prefix=f"pretree-{version}-")

    try:
        build_base(version, out, chosen, work, paper, required)
    finally:
        if own:
            shutil.rmtree(work, ignore_errors=True)

    if base_only:
        return

    entries = None

    if locked:
        with open(lock_path(version), encoding="utf-8") as handle:
            entries = prestage.parse_lock(handle.read())

    _, tree = prestage.run(out, chosen, entries, lenient=not locked)
    prestage.write(tree)


def main(args):
    base_only = "--base" in args
    args = [arg for arg in args if arg != "--base"]
    options = {}

    for name in ("--work", "--paper", "--required"):
        if name in args:
            at = args.index(name)
            options[name[2:]] = args[at + 1]
            del args[at:at + 2]

    version, out = args
    build(version, out, base_only, **options)
    print(f"{version}: {out}")
    return 0
