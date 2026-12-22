"""バージョンを指定して、Shifu のソースが javac でコンパイルできるかを確かめる。

    python tools/shifu.py javac <バージョン> <出力> [--base-tree <木>] [--adapter-tree <木>]

コンパイルするもの。
  - src/event の全部のファイル(tools/shifu.py src で書き出すもの)
  - vanilla の木のうち、dev.shifu を参照するファイルと、hand か書式 A・B の規則(anon、wire、events、decompile、
    expr)で書き換えたファイル。木は --base-tree(省くと local.toml の base_tree。pretree --base で作る木)に
    pretree.lock で前の段を、anchors.lock で規則を当てたもの。どちらも lock と照合し、違えば止まる
  - アダプタ層の木(--adapter-tree、省くと local.toml の adapter_tree)のうち、patches/adapter で書き換えたファイル。
    classic のアダプタ層には net/minecraft のファイルもある。vanilla の側にも同じパスがあれば vanilla の側だけを
    コンパイルし(同じクラスが 2 つあると javac が止まる)、外したものを <出力>/skipped.txt に書く

木は書き換えない。書き換えた中身を <出力> の vanilla、adapter、src に書き、javac の出力は <出力>/classes に書く。

classpath は tools/make/dist.sh が起動して確かめた build/<バージョン>/run の versions/<mc>/paper-<mc>.jar と、同じ場所の
libraries の jar と、Gradle のキャッシュ(GRADLE_USER_HOME、無ければ ~/.gradle)の注釈の jar(ANNOTATIONS)。
1.20.5 より前の paper-<mc>.jar は CraftBukkit が org.bukkit.craftbukkit.v1_19_R3 などへ移してあるので、移す前の
クラス(Paper の作業場の Paper-Server/build/classes/java/main)を前に置く。
1.19.4 以前のこのクラスは、tools/make/postcompile.sh が触っていないものを公式のバイトコードに戻した後なので、Paper が
可視性を広げた型などが見えず、組めるソースでもエラーが出る(1.19.4 で 1 件、1.16.5 で 4 件)。

JDK は 1.14〜1.20.4 が 17、1.20.5〜1.21.11 が 21、26.x が 25 以上(各ブランチの tools/env.sh と同じ)。置き場は
local.toml の jdk、環境変数 SHIFU_JDK17 / SHIFU_JDK21 / SHIFU_JDK25、JAVA_HOME の順に探し、release ファイルの
JAVA_VERSION で合うものを使う。

エラーは <出力>/errors.txt に 1 行 1 件で書く。行は `<置き場>/<相対パス>: <メッセージ>` で、javac が続けて
symbol: を出すものは ` | ` で後ろにつなぐ。行番号は落とす(規則を変えると行がずれるので、前後で比べられるように)。
"""

import glob
import os
import re
import shutil
import subprocess
import tomllib

import anchors
import prestage
import pretree
import rulefile
import srctree

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PATCHES = os.path.join(ROOT, "patches")
# 注釈だけの jar。Paper の api が compileOnly で持つものと、vanilla のソースが使うもので、jar と libraries に
# 入っていないことがある(1.20.2〜1.21 の ContainerSingleItem が jspecify、1.21.11 の vanilla が javax.annotation)
ANNOTATIONS = ("org.jetbrains/annotations/26.0.2/*/annotations-26.0.2.jar",
               "org.checkerframework/checker-qual/3.49.2/*/checker-qual-3.49.2.jar",
               "com.google.code.findbugs/jsr305/3.0.2/*/jsr305-3.0.2.jar",
               "org.jspecify/jspecify/1.0.0/*/jspecify-1.0.0.jar")
ERROR = re.compile(r"^(.*\.java):(\d+): error: (.*)$")


def jdk_major(version):
    """要る JDK の (下限, 上限)。上限 None は上が無い。"""
    key = rulefile.version_key(version)

    if key[0] >= 26:
        return 25, None

    return (21, 21) if key >= (1, 20, 5) else (17, 17)


def release_of(home):
    """JDK の release ファイルの JAVA_VERSION の頭の数。読めなければ None。"""
    try:
        with open(os.path.join(home, "release"), encoding="utf-8") as handle:
            text = handle.read()
    except OSError:
        return None

    found = re.search(r'^JAVA_VERSION="(\d+)', text, re.M)

    return int(found.group(1)) if found else None


def find_jdk(version, local, environ):
    low, high = jdk_major(version)
    tried = [local.get("jdk"), environ.get(f"SHIFU_JDK{low}"), environ.get("JAVA_HOME")]

    for home in tried:
        if not home:
            continue

        major = release_of(home)

        if major is not None and major >= low and (high is None or major <= high):
            return home

    raise SystemExit(f"{version} は JDK {low}{'' if high else ' 以上'} が要る。local.toml の jdk か "
                     f"SHIFU_JDK{low} で渡す(見たもの: {[one for one in tried if one]})")


def classpath(version, conf, gradle_home):
    mc = conf["mc"]
    run = os.path.join(ROOT, "build", version, "run")
    jar = os.path.join(run, "versions", mc, f"paper-{mc}.jar")

    if not os.path.isfile(jar):
        raise SystemExit(f"{jar} が無い")

    jars = [jar] + sorted(glob.glob(os.path.join(run, "libraries", "**", "*.jar"), recursive=True))

    for one in ANNOTATIONS:
        jars += sorted(glob.glob(os.path.join(gradle_home, "caches", "modules-2", "files-2.1", one)))[:1]

    if rulefile.version_key(version) < (1, 20, 5):
        jars.insert(0, os.path.join(pretree.workspace(version), "Paper-Server", "build", "classes", "java", "main"))

    return [one.replace("\\", "/") for one in jars]


def build_trees(version, base, adapter):
    """前の段と規則を当てた中身。(vanilla の Tree, アダプタ層の Tree, vanilla の対象, アダプタ層の対象)。"""
    with open(pretree.lock_path(version), encoding="utf-8") as handle:
        entries = prestage.parse_lock(handle.read())

    found, vanilla = prestage.run(base, pretree.load(version), entries)
    hand = {one.target for one in found if one.id.startswith("hand/") and not one.skip}

    with open(os.path.join(ROOT, "versions", version, "anchors.lock"), encoding="utf-8") as handle:
        by_id = {entry.id: entry for entry in anchors.parse_lock(handle.read())}

    rules = anchors.load_rules(PATCHES)
    adapter_tree = anchors.Tree(adapter)
    written = {"vanilla": set(hand), "adapter": set()}

    for stage, label in anchors.STAGES:
        selected = anchors.selected_for(rules[stage], version)

        if label is None:
            tree = adapter_tree if stage == anchors.ADAPTER else vanilla
            done, _ = anchors.apply_replace_stage(tree, selected, by_id)
        else:
            tree = vanilla
            done = anchors.apply_stage(tree, selected, by_id, label)

        written["adapter" if tree is adapter_tree else "vanilla"].update(done)

    for here, dirs, files in os.walk(base):
        for name in files:
            if name.endswith(".java"):
                target = os.path.relpath(os.path.join(here, name), base).replace(os.sep, "/")

                if "dev.shifu" in vanilla.get(target):
                    written["vanilla"].add(target)

    return vanilla, adapter_tree, written["vanilla"], written["adapter"]


def errors_of(log, out):
    """javac の出力から `<置き場>/<相対パス>: <メッセージ>` の並び。"""
    found = []
    prefix = out.replace("\\", "/").rstrip("/") + "/"

    lines = log.splitlines()

    for number, line in enumerate(lines):
        match = ERROR.match(line)

        if not match:
            continue

        path = match.group(1).replace("\\", "/")

        if path.startswith(prefix):
            path = path[len(prefix):]

        text = f"{path}: {match.group(3)}"

        for more in lines[number + 1:number + 6]:
            if ERROR.match(more):
                break

            if more.strip().startswith("symbol:"):
                text += " | " + " ".join(more.split())

        found.append(text)

    return found


def run(version, out, base, adapter, local, entries, environ=os.environ):
    """entries は sources.lock の src の分。javac が失敗すれば 1。"""
    with open(os.path.join(ROOT, "versions", version, "version.toml"), "rb") as handle:
        conf = tomllib.load(handle)

    home = find_jdk(version, local, environ)
    jars = classpath(version, conf, environ.get("GRADLE_USER_HOME") or os.path.expanduser("~/.gradle"))
    vanilla, adapter_tree, vanilla_files, adapter_files = build_trees(version, base, adapter)

    if os.path.exists(out):
        shutil.rmtree(out)

    sources = []
    counts = {}
    skipped = sorted(adapter_files & vanilla_files)
    adapter_files = adapter_files - vanilla_files
    os.makedirs(out)

    with open(os.path.join(out, "skipped.txt"), "w", encoding="utf-8", newline="\n") as handle:
        handle.writelines(f"adapter/{one}\n" for one in skipped)

    for kind, tree, files in (("vanilla", vanilla, vanilla_files), ("adapter", adapter_tree, adapter_files)):
        for target in sorted(files):
            if not target.endswith(".java"):
                continue

            path = os.path.join(out, kind, target.replace("/", os.sep))
            os.makedirs(os.path.dirname(path), exist_ok=True)

            with open(path, "w", encoding="utf-8", newline="\n") as handle:
                handle.write(tree.get(target))

            sources.append(path)

        counts[kind] = len(sources) - sum(counts.values())

    src = os.path.join(out, "src")
    srctree.write_tree(ROOT, version, conf["mc"], entries, src)
    sources += sorted(glob.glob(os.path.join(src, "src", "event", "**", "*.java"), recursive=True))
    classes = os.path.join(out, "classes")
    os.makedirs(classes)
    args = os.path.join(out, "args.txt")

    with open(args, "w", encoding="utf-8") as handle:
        handle.write('-cp "' + os.pathsep.join(jars) + '"\n')
        handle.write("-encoding UTF-8\n-proc:none\n-nowarn\n-Xmaxerrs 100000\n")
        handle.write('-d "' + classes.replace("\\", "/") + '"\n')

        for one in sources:
            handle.write('"' + one.replace("\\", "/") + '"\n')

    javac = os.path.join(home, "bin", "javac")
    got = subprocess.run([javac, "-J-Duser.language=en", "@" + args], capture_output=True)
    log = (got.stdout + got.stderr).decode("utf-8", "replace")

    with open(os.path.join(out, "javac.log"), "w", encoding="utf-8") as handle:
        handle.write(log)

    errors = errors_of(log, out)

    with open(os.path.join(out, "errors.txt"), "w", encoding="utf-8", newline="\n") as handle:
        handle.writelines(line + "\n" for line in sorted(errors))

    print(f"{version}: JDK {release_of(home)} vanilla {counts['vanilla']} adapter {counts['adapter']} "
          f"src/event {len(sources) - sum(counts.values())} 外した重なり {len(skipped)} jar {len(jars)} エラー {len(errors)}")

    return 1 if got.returncode else 0

