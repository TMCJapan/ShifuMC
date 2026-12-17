"""書式 A の前の段まで当てた木(resolve と apply に渡す木)を作る。

    python tools/shifu.py pretree <版> <出力の木> [--old <木>] [--work <作業場所>]

手順は各ブランチの tools/closure.sh の 1 周目の前半と同じ。access、shim、hand はまだ統合して
いないので、そのブランチ(version.toml の branch)の tools と patches を git archive で作業場所に
取り出して、そこで呼ぶ。worktree(version.toml の worktree)からは git 管理外の
docs/backlog/required-members.txt だけを読む。Paper の作業場は読むだけで、書き込まない。

  1. vanilla の基点 commit(tree の履歴で件名が base_subject で終わる最初の commit)を取り出す
  2. ブランチの tools/add_new_files.py <sources> .
  3. mache: ブランチの tools/make_shim.py <sources> . <required-members.txt>
     classic: Paper-Server の src/main/java(HEAD。closure.sh は checkout -- で index に戻すので、
     index に src/main/java の差分があれば止める)から alternate を除いたものを adapter として
     ブランチの tools/make_classic_shim.py <adapter> . <shim の出力> <required-members.txt> --write、
     続けて tools/apply_shim_adds.py <shim の出力> . patches/hand patches/access
  4. ブランチの tools/widen_access.py patches/access .
  5. patches/narrow があれば、ブランチの tools/patch_adapter.py patches/narrow .
  6. ブランチの tools/apply_shim_adds.py patches/shim . patches/hand patches/access
  7. ブランチの tools/apply_shim_adds.py patches/hand .

--old を渡すと、出来た木の写しにブランチの tools/apply_events.py で patches/anon、wire、events を
closure.sh と同じ印の言葉で当てた木も作る(統合した規則と比べるため)。
"""

import os
import shutil
import subprocess
import sys
import tarfile
import tempfile
import tomllib

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def config(version):
    path = os.path.join(ROOT, "versions", version, "version.toml")

    with open(path, "rb") as handle:
        return tomllib.load(handle)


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


def run(cwd, script, *args):
    env = dict(os.environ, PYTHONIOENCODING="utf-8")
    result = subprocess.run([sys.executable, script, *args], cwd=cwd, env=env,
                            capture_output=True, text=True, encoding="utf-8")

    if result.returncode != 0:
        raise SystemExit(f"{os.path.basename(script)} が失敗した:\n{result.stdout}\n{result.stderr}")

    return result.stdout


def build(version, out, old=None, work=None):
    conf = config(version)
    paper = conf["paper"]
    tree = os.path.join(paper, conf["tree"])
    sources = os.path.join(paper, conf["sources"])
    own = work is None
    work = work or tempfile.mkdtemp(prefix=f"pretree-{version}-")

    try:
        shifu = os.path.join(work, "shifu")
        shutil.rmtree(shifu, ignore_errors=True)
        extract(ROOT, conf["branch"], shifu, "tools", "patches")
        tools = os.path.join(shifu, "tools")
        patches = os.path.join(shifu, "patches")
        req = os.path.join(shifu, "docs", "backlog", "required-members.txt")
        os.makedirs(os.path.dirname(req))
        shutil.copyfile(os.path.join(conf["worktree"], "docs", "backlog", "required-members.txt"), req)

        if os.path.exists(out):
            raise SystemExit(f"{out} がもうある")

        extract(tree, base_commit(tree, conf["base_subject"]), out)
        t = lambda name: os.path.join(tools, name)  # noqa: E731
        p = lambda name: os.path.join(patches, name)  # noqa: E731

        run(out, t("add_new_files.py"), sources, ".")

        if conf["layout"] == "classic":
            server = os.path.join(paper, "Paper-Server")

            if git_out(server, "--no-optional-locks", "diff", "--cached", "--name-only", "--", "src/main/java"):
                raise SystemExit(f"{server} の index に src/main/java の差分がある(HEAD と違う)")

            adapter = os.path.join(work, "adapter")
            shutil.rmtree(adapter, ignore_errors=True)
            extract(server, "HEAD", adapter, "src/main/java")
            shutil.rmtree(os.path.join(adapter, "src", "main", "java", "alternate"), ignore_errors=True)
            shim = os.path.join(tools, "build", "classic-shim")
            run(out, t("make_classic_shim.py"), os.path.join(adapter, "src", "main", "java"), ".", shim, req, "--write")
            run(out, t("apply_shim_adds.py"), shim, ".", p("hand"), p("access"))
        else:
            run(out, t("make_shim.py"), sources, ".", req)

        run(out, t("widen_access.py"), p("access"), ".")

        if os.path.isdir(p("narrow")):
            run(out, t("patch_adapter.py"), p("narrow"), ".")

        run(out, t("apply_shim_adds.py"), p("shim"), ".", p("hand"), p("access"))
        run(out, t("apply_shim_adds.py"), p("hand"), ".")

        if old:
            shutil.copytree(out, old)

            for stage, label in (("anon", "無名クラスへの追加"), ("wire", "配線"), ("events", None)):
                run(old, t("apply_events.py"), p(stage), ".", *([label] if label else []))
    finally:
        if own:
            shutil.rmtree(work, ignore_errors=True)


def main(args):
    old = None
    work = None

    if "--old" in args:
        at = args.index("--old")
        old = args[at + 1]
        del args[at:at + 2]

    if "--work" in args:
        at = args.index("--work")
        work = args[at + 1]
        del args[at:at + 2]

    version, out = args
    build(version, out, old, work)
    print(f"{version}: {out}" + (f"、{old}" if old else ""))
    return 0
