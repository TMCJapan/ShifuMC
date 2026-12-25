# -*- coding: utf-8 -*-
"""1.16.5 以前の Paper(`./paper` の bash と maven でビルドするバージョン)から、spigot 名の
Paper-API と Paper-Server を作る。

    python tools/make/setup_spigot.py <Paper のクローン> [tools/make/paperweight-spigot]

Paper のスクリプトと同じ順で回す。

| 段 | Paper のスクリプト | 出来るもの |
|---|---|---|
| 1 | `scripts/remap.sh` | `work/Minecraft/<バージョン>/<バージョン>-mapped.jar`(spigot 名の vanilla) |
| 2 | `scripts/decompile.sh` | `work/Minecraft/<バージョン>/spigot/`(fernflower の出力) |
| 3 | `scripts/init.sh` | `work/CraftBukkit` の `patched`(Minecraft → CraftBukkit の 2 コミット) |
| 4 | `work/Spigot/applyPatches.sh` | `work/Spigot/Spigot-API`、`Spigot-Server` |
| 5 | `scripts/importmcdev.sh` | Paper のパッチが触る NMS のファイルを Spigot-Server の写しに置く |
| 6 | `scripts/applyPatches.sh` | `Paper-API`、`spigot/Paper-Server`(Initial → paper Patched) |

bash では回さない。MSYS の fork が落ちる環境で、init.sh が途中の `mkdir` で止まって
次の `cp` が「No such file or directory」になった(2026-10-25、1.16.5)。
mvn も使わない。remap.sh で mvn を使うのは、ビルドした jar を手元の maven に入れるところだけ。

Paper-Server を `spigot/` の下に置くのは、spigot 名のままでは Shifu のツリーと名前が合わないため。
2 つ目の引数に雛形(tools/make/paperweight-spigot)を渡すと、spigot 名のツリーを Spigot の段の出力の場所に置き、
paperweight 1.2.0(1.17.1 の Paper の gradle)で mojang の名前に写せる並べ方にする。
写すのは tools/make/setup-spigot.ps1。
"""

import io
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

ENV = dict(os.environ)
ENV.update({"GIT_CONFIG_COUNT": "2",
            "GIT_CONFIG_KEY_0": "core.autocrlf",
            "GIT_CONFIG_VALUE_0": "false",
            "GIT_CONFIG_KEY_1": "core.eol",
            "GIT_CONFIG_VALUE_1": "lf"})

# このマシンでは子プロセスが起動の途中で落ちることがある。
# 0xC0000005(ACCESS_VIOLATION)と 0xC0000142(DLL の初期化に失敗)。
CRASH = {3221225477, -1073741819, 3221225794, -1073741502}


def run(cmd, cwd=None, check=True, quiet=False, stdin=None):
    for attempt in range(6):
        try:
            # encoding を渡さないと Windows では cp932 で読み、format-patch の日本語が化ける
            done = subprocess.run(cmd, cwd=cwd, env=ENV, capture_output=True, text=True,
                                  encoding="utf-8", errors="replace", input=stdin)
        except PermissionError:
            time.sleep(0.5 * (attempt + 1))
            continue

        # cmd\git.exe が中の git の起動に失敗したときは「error launching git」で 1 を返す
        if done.returncode in CRASH or "error launching git" in (done.stderr or ""):
            time.sleep(0.5 * (attempt + 1))
            continue

        break
    else:
        raise SystemExit(f"起動できなかった: {' '.join(cmd)}")

    if check and done.returncode != 0:
        print(done.stdout[-3000:])
        print(done.stderr[-3000:])
        raise SystemExit(f"失敗した(exit {done.returncode}): {' '.join(cmd)}")

    if not quiet and done.stdout.strip():
        print(done.stdout.strip()[-2000:])

    return done


def git(repo, *args, **kw):
    return run(["git", "-c", "commit.gpgsign=false", "-c", "user.name=shifu",
                "-c", "user.email=shifu@local", "-C", repo] + list(args), **kw)


def java():
    """BuildData の SpecialSource と fernflower を回す java。

    1.15.2 の BuildData の SpecialSource は ASM が古く、JDK 17 のクラスを読んで
    「Unsupported class file major version 61」で落ちる。SPIGOT_JAVA_HOME で古い JDK を渡せる。
    """
    home = os.environ.get("SPIGOT_JAVA_HOME") or os.environ.get("JAVA_HOME")
    return os.path.join(home, "bin", "java") if home else "java"


def gnu_patch():
    """CraftBukkit の nms-patches は fuzz 付きの GNU patch で当てる(init.sh と同じ)。
    PowerShell から起動すると PATH に無いので、Git for Windows の usr/bin から探す。"""
    found = shutil.which("patch")

    if found:
        return found

    git_exe = shutil.which("git")

    for base in ([os.path.dirname(os.path.dirname(git_exe))] if git_exe else []) + [r"C:\Program Files\Git"]:
        cand = os.path.join(base, "usr", "bin", "patch.exe")

        if os.path.isfile(cand):
            return cand

    raise SystemExit("GNU patch が見つからない")


def commit(repo, message, author=None):
    git(repo, "add", "--force", "-A")
    extra = ["--author", author] if author else []
    git(repo, "commit", "-q", "--allow-empty", "-m", message, *extra)


# 1. remap.sh
def remap(work, info):
    version = info["minecraftVersion"]
    dec = os.path.join(work, "Minecraft", version)
    jar = os.path.join(dec, version)
    os.makedirs(dec, exist_ok=True)
    maps = os.path.join(work, "BuildData", "mappings")
    bins = os.path.join(work, "BuildData", "bin")

    if not os.path.isfile(jar + ".jar"):
        print(f"vanilla の jar を落とす: {info['serverUrl']}")
        urllib.request.urlretrieve(info["serverUrl"], jar + ".jar")

    only = ["--only", ".", "--only", "net/minecraft", "--only", "com/mojang/math"]

    # remap.sh と同じ 3 段。info.json の classMapCommand は -e を付けるが、Paper は付けていない
    if not os.path.isfile(jar + "-cl.jar"):
        run([java(), "-jar", os.path.join(bins, "SpecialSource-2.jar"), "map", *only,
             "--auto-lvt", "BASIC", "--auto-member", "SYNTHETIC",
             "-i", jar + ".jar", "-m", os.path.join(maps, info["classMappings"]), "-o", jar + "-cl.jar"],
            quiet=True)

    if not os.path.isfile(jar + "-m.jar"):
        run([java(), "-jar", os.path.join(bins, "SpecialSource-2.jar"), "map", *only,
             "--auto-member", "LOGGER", "--auto-member", "TOKENS",
             "-i", jar + "-cl.jar", "-m", os.path.join(maps, info["memberMappings"]), "-o", jar + "-m.jar"],
            quiet=True)

    if not os.path.isfile(jar + "-mapped.jar"):
        run([java(), "-jar", os.path.join(bins, "SpecialSource.jar"), *only,
             "-i", jar + "-m.jar", "--access-transformer", os.path.join(maps, info["accessTransforms"]),
             "-m", os.path.join(maps, info["packageMappings"]), "-o", jar + "-mapped.jar"],
            quiet=True)

    print(f"spigot 名の jar: {jar}-mapped.jar")


# 2. decompile.sh
def library_sources(work, version):
    """decompile.sh の downloadLibraries。importmcdev がこのツリーから写す。"""
    dec = os.path.join(work, "Minecraft", version)
    manifest = os.path.join(dec, version + ".json")

    if not os.path.isfile(manifest):
        with urllib.request.urlopen("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json") as r:
            versions = json.load(r)["versions"]

        url = next(v["url"] for v in versions if v["id"] == version)
        urllib.request.urlretrieve(url, manifest)

    text = io.open(manifest, encoding="utf-8").read()

    for lib in ("datafixerupper", "authlib", "brigadier"):
        hit = re.search(r"com\.mojang:" + lib + r":([0-9.]+)", text)
        libdir = os.path.join(dec, "libraries", "com.mojang", lib)
        src = os.path.join(dec, "libraries", "com.mojang", lib + "-sources.jar")

        if os.path.isdir(libdir):
            continue

        url = f"https://libraries.minecraft.net/com/mojang/{lib}/{hit.group(1)}/{lib}-{hit.group(1)}-sources.jar"
        os.makedirs(os.path.dirname(src), exist_ok=True)
        urllib.request.urlretrieve(url, src)

        with zipfile.ZipFile(src) as z:
            z.extractall(libdir)


def decompile(work, info):
    version = info["minecraftVersion"]
    dec = os.path.join(work, "Minecraft", version)
    classes = os.path.join(dec, "classes")
    out = os.path.join(dec, "spigot")

    library_sources(work, version)

    if not os.path.isdir(classes):
        with zipfile.ZipFile(os.path.join(dec, version + "-mapped.jar")) as z:
            for name in z.namelist():
                if name.startswith(("net/minecraft/", "com/mojang/math/")):
                    z.extract(name, classes)

    if not os.path.isdir(os.path.join(out, "net")):
        os.makedirs(out, exist_ok=True)
        print("逆コンパイル(fernflower、数分)")
        run([java(), "-jar", os.path.join(work, "BuildData", "bin", "fernflower.jar"),
             "-dgs=1", "-hdc=0", "-asc=1", "-udv=0", "-rsy=1", "-aoa=1", classes, out], quiet=True)

    return out


# 3. init.sh
def craftbukkit(pw, work, nms):
    cb = os.path.join(work, "CraftBukkit")
    patches = os.path.join(cb, "nms-patches")

    # Paper が指しているコミットから作り直す。前の回が途中で止まっていても同じところへ戻る
    orig = git(pw, "ls-tree", "HEAD", "work/CraftBukkit", quiet=True).stdout.split()[2]
    done = git(cb, "log", "-1", "--format=%s %P", "patched", check=False, quiet=True).stdout

    if done.startswith("CraftBukkit $") and git(cb, "rev-parse", "patched~2", quiet=True).stdout.strip() == orig:
        print("CraftBukkit: 当て終わっている")
        return

    git(cb, "checkout", "-q", "-f", orig)
    git(cb, "clean", "-qfd")
    git(cb, "checkout", "-q", "-B", "patched", orig)
    shutil.rmtree(os.path.join(cb, "src", "main", "java", "net"), ignore_errors=True)
    targets = []
    # 1.16.5 の nms-patches は Mojang の package の並び(net/minecraft/world/...)、
    # 1.15.2 以前は平らな並びで、当てる先は net/minecraft/server/<名前>.java(init.sh が名指しする)
    flat = not any(os.path.isdir(os.path.join(patches, n)) for n in os.listdir(patches))

    for base, _, names in os.walk(patches):
        for name in sorted(names):
            if not name.endswith(".patch"):
                continue

            rel = os.path.relpath(os.path.join(base, name), patches).replace(os.sep, "/")[:-len(".patch")] + ".java"

            if flat:
                rel = "net/minecraft/server/" + rel
            src = os.path.join(nms, rel.replace("/", os.sep))
            dst = os.path.join(cb, "src", "main", "java", rel.replace("/", os.sep))
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            # init.sh は patch の前に元の側の CR を落とす(strip_cr)。写したものから落とす
            data = io.open(src, encoding="utf-8", newline="").read().replace("\r", "")
            io.open(dst, "w", encoding="utf-8", newline="").write(data)
            targets.append((rel, os.path.join(base, name)))

    commit(cb, "Minecraft $ shifu", "Vanilla <auto@mated.null>")
    failed = []

    for rel, patch in targets:
        if flat:
            cmd = [gnu_patch(), "-s", "-d", os.path.join("src", "main", "java"), rel, "-i", patch]
        else:
            cmd = [gnu_patch(), "-d", os.path.join("src", "main", "java"), "-p", "1", "-i", patch]

        # MSYS の patch.exe は起動で落ちると何も出さずに 0 以外で終わる(1.15.2 の EntityIronGolem)
        for _ in range(4):
            done = run(cmd, cwd=cb, check=False, quiet=True)

            if done.returncode == 0 or (done.stdout + done.stderr).strip():
                break

            time.sleep(0.5)

        if done.returncode != 0:
            failed.append((rel, (done.stdout + done.stderr).strip()[-500:]))

    if failed:
        for rel, why in failed:
            print(f"  当たらない: {rel}\n    {why}")

        raise SystemExit(f"CraftBukkit の nms-patches が {len(failed)} 件当たらない")

    commit(cb, "CraftBukkit $ shifu", "CraftBukkit <auto@mated.null>")
    git(cb, "checkout", "-q", "-f", "HEAD~2")
    print(f"CraftBukkit: nms-patches {len(targets)} 件")


def apply_patches(repo, patch_dir):
    """`git am --3way` で順に当てる。止まったところから先はファイルごとに割って当てる。

    Windows では 700 件のパスを引数に並べると長さの上限を超える(Paper の applyPatches.sh が
    xargs で割っているのはそのため)。1 つの mbox に繋いで渡す。
    """
    names = sorted(n for n in os.listdir(patch_dir) if n.endswith(".patch"))

    if not names:
        return

    mbox = tempfile.NamedTemporaryFile("w", suffix=".mbox", delete=False, encoding="utf-8", newline="")

    for name in names:
        mbox.write(io.open(os.path.join(patch_dir, name), encoding="utf-8", errors="replace", newline="").read())
        mbox.write("\n")

    mbox.close()
    git(repo, "am", "--abort", check=False, quiet=True)
    before = int(git(repo, "rev-list", "--count", "HEAD", quiet=True).stdout.strip())

    try:
        done = git(repo, "am", "--3way", "--ignore-whitespace", mbox.name, check=False, quiet=True)
    finally:
        os.unlink(mbox.name)

    applied = int(git(repo, "rev-list", "--count", "HEAD", quiet=True).stdout.strip()) - before

    if done.returncode == 0:
        print(f"  {os.path.basename(repo)}: {applied} / {len(names)} 件(git am)")
        return

    # 当たったコミットは残して、止まったパッチから先をファイルごとに当てる
    git(repo, "am", "--quit", check=False, quiet=True)
    git(repo, "reset", "-q", "--hard", "HEAD")
    git(repo, "clean", "-qfd")
    rest = tempfile.mkdtemp()

    for name in names[applied:]:
        shutil.copy(os.path.join(patch_dir, name), rest)

    print(f"  {os.path.basename(repo)}: git am が {applied + 1} 件目({names[applied]})で止まった。"
          f"残り {len(names) - applied} 件をファイルごとに当てる")
    by_file = os.path.join(os.path.dirname(os.path.abspath(__file__)), "apply_classic_by_file.py")
    result = run([sys.executable, "-u", by_file, rest, repo], check=False)
    shutil.rmtree(rest, ignore_errors=True)
    commit(repo, f"{len(names) - applied} patches by file")

    if result.returncode != 0:
        raise SystemExit(f"{repo}: 当たらないブロックがある(上の一覧)")


def clone(src, dst, ref):
    """src の ref(src の中での名前)を master にした写しを作る。
    work/Bukkit は submodule のコミットで detached なので、写しに origin/HEAD が無い。
    名前ではなくハッシュで渡す。"""
    sha = git(src, "rev-parse", ref, quiet=True).stdout.strip()

    if os.path.isdir(dst):
        shutil.rmtree(dst, onerror=lambda f, p, _: (os.chmod(p, 0o666), f(p)))

    run(["git", "clone", "-q", "--no-checkout", src, dst])
    git(dst, "checkout", "-q", "-B", "master", sha)


# 4. work/Spigot/applyPatches.sh
def spigot(work):
    sp = os.path.join(work, "Spigot")
    clone(os.path.join(work, "Bukkit"), os.path.join(sp, "Spigot-API"), "HEAD")
    apply_patches(os.path.join(sp, "Spigot-API"), os.path.join(sp, "Bukkit-Patches"))
    clone(os.path.join(work, "CraftBukkit"), os.path.join(sp, "Spigot-Server"), "patched")
    apply_patches(os.path.join(sp, "Spigot-Server"), os.path.join(sp, "CraftBukkit-Patches"))


# 5. importmcdev.sh
def importmcdev(pw, server, nms, version):
    patches = os.path.join(pw, "Spigot-Server-Patches")
    touched = set()
    created = set()

    for name in sorted(os.listdir(patches)):
        text = io.open(os.path.join(patches, name), encoding="utf-8", errors="replace").read()
        touched |= set(re.findall(r"^\+\+\+ b/src/main/java/(net/minecraft/\S+\.java)", text, re.M))
        created |= set(re.findall(r"^diff --git a/\S+ b/src/main/java/(net/minecraft/\S+\.java)\nnew file mode", text, re.M))

    imported = []
    missing = []

    for rel in sorted(touched - created):
        dst = os.path.join(server, "src", "main", "java", rel.replace("/", os.sep))

        if os.path.isfile(dst):
            continue

        src = os.path.join(nms, rel.replace("/", os.sep))

        if not os.path.isfile(src):
            missing.append(rel)
            continue

        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copy(src, dst)
        imported.append(rel)

    if missing:
        raise SystemExit("逆コンパイルのツリーに無い NMS: " + ", ".join(missing))

    # importLibrary <group> <lib> <prefix> <file>... は手で書いた一覧なので、スクリプトから読む
    script = io.open(os.path.join(pw, "scripts", "importmcdev.sh"), encoding="utf-8").read()
    libs = os.path.join(pw, "work", "Minecraft", version, "libraries")

    for line in re.findall(r"^importLibrary (.+)$", script, re.M):
        group, lib, prefix, *files = line.split()

        for f in files:
            rel = prefix + "/" + f
            src = os.path.join(libs, group, lib, rel.replace("/", os.sep))
            dst = os.path.join(server, "src", "main", "java", rel.replace("/", os.sep))
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            data = io.open(src, encoding="utf-8", newline="").read().replace("\r", "")
            io.open(dst, "w", encoding="utf-8", newline="").write(data)
            imported.append(rel)

    print(f"mc-dev の取り込み: {len(imported)} 件")


# 6. applyPatches.sh(Paper)
def paper(pw, nms, version):
    sp = os.path.join(pw, "work", "Spigot")
    api = os.path.join(pw, "spigot", "Paper-API")
    server = os.path.join(pw, "spigot", "Paper-Server")

    clone(os.path.join(sp, "Spigot-API"), api, "master")
    commit(api, "Initial")
    apply_patches(api, os.path.join(pw, "Spigot-API-Patches"))
    commit(api, "paper Patched")

    os.makedirs(os.path.dirname(server), exist_ok=True)
    clone(os.path.join(sp, "Spigot-Server"), server, "master")
    importmcdev(pw, server, nms, version)
    commit(server, "Initial")
    apply_patches(server, os.path.join(pw, "Spigot-Server-Patches"))
    commit(server, "paper Patched")


# 7. paperweight 1.2.0 の並べ方にする
#
# Paper 1.17.1 の paperweight は、Spigot の段(CraftBukkit と Spigot のパッチ)を当てたツリーを
# work/Spigot/Spigot-API と Spigot-Server に置き、それを mojang の名前に写して(remapSpigotSources)、
# Paper のパッチ(patches/)を当てる。ここまでで Paper のパッチまで spigot 名で当てたものを
# Spigot の段の出力の場所に置き、paperweight には Spigot の段を飛ばして写すところから先をさせる。
# Paper の段のパッチは、組み立てのファイル(build.gradle.kts)を足す 1 件だけにする。

# 途中のバージョンは maven.fabricmc.net の maven-metadata.xml でそのバージョンの最後の build(2026-10-31 に引いた)
YARN = {"1.16.5": "1.16.5+build.10", "1.15.2": "1.15.2+build.17", "1.14.4": "1.14.4+build.18",
        "1.16.4": "1.16.4+build.9", "1.16.3": "1.16.3+build.47", "1.16.2": "1.16.2+build.47", "1.16.1": "1.16.1+build.21",
        "1.15.1": "1.15.1+build.37", "1.15": "1.15+build.2",
        "1.14.3": "1.14.3+build.13", "1.14.2": "1.14.2+build.7", "1.14.1": "1.14.1+build.10", "1.14": "1.14+build.9"}


def format_patch(path, content, subject):
    """content を path に足すだけの format-patch を作る。"""
    tmp = tempfile.mkdtemp()
    run(["git", "init", "-q", tmp])
    git(tmp, "commit", "-q", "--allow-empty", "-m", "base")
    full = os.path.join(tmp, path.replace("/", os.sep))
    os.makedirs(os.path.dirname(full) or tmp, exist_ok=True)
    io.open(full, "w", encoding="utf-8", newline="\n").write(content)
    git(tmp, "add", "-A")
    git(tmp, "commit", "-q", "-m", subject, "--author", "Shifu <shifu@local>")
    out = git(tmp, "format-patch", "-1", "--stdout", "--no-signature", quiet=True).stdout
    shutil.rmtree(tmp, onerror=lambda f, p, _: (os.chmod(p, 0o666), f(p)))

    return out


# maven.fabricmc.net の yarn に mergedv2(official と intermediary と named を 1 つにした tiny v2)が無いバージョン。
# v2(intermediary と named)しか無いので、intermediary の表と合わせて作る
NO_MERGEDV2 = ("1.15.2", "1.15.1", "1.15", "1.14.4", "1.14.3", "1.14.2", "1.14.1", "1.14")

# yarn の v2 に引数名が無いバージョンと、引数名を借りるバージョン
PARAMS_FROM = {"1.14.3": "1.14.4", "1.14.2": "1.14.4", "1.14.1": "1.14.4", "1.14": "1.14.4"}


def read_tiny(data):
    """tiny v2 を {クラス: (名前の列, {(種類, 記述子, 名前): (名前の列, {番号: 引数名})})} にする。"""
    lines = data.decode("utf-8").split("\n")
    classes = {}
    cls = member = None

    for line in lines[1:]:
        parts = line.rstrip("\r").split("\t")

        if parts[0] == "c":
            cls = classes.setdefault(parts[1], (parts[1:], {}))
            member = None
        elif len(parts) > 1 and parts[0] == "" and parts[1] in ("f", "m"):
            member = cls[1].setdefault((parts[1], parts[2], parts[3]), (parts[3:], {}))
        elif len(parts) > 2 and parts[:2] == ["", ""] and parts[2] == "p" and member:
            member[1][int(parts[3])] = parts[-1]

    return lines[0].split("\t"), classes


def merged_yarn(pw, version):
    """intermediary(official -> intermediary)と yarn の v2(intermediary -> named)から mergedv2 を作り、
    <Paper>/shifu-maven に shifu.local:yarn:<バージョン>:mergedv2 として置く(雛形の build.gradle.kts がこの置き場を読む)。

    paperweight 1.2.0 の generateMappings は引数名だけを使う(official の名前と記述子で引く)。
    註釈と局所変数は写さない。
    """
    ver = YARN[version]
    dst = os.path.join(pw, "shifu-maven", "shifu", "local", "yarn", ver)
    jar_path = os.path.join(dst, f"yarn-{ver}-mergedv2.jar")

    if os.path.isfile(jar_path):
        return

    def fetch(url):
        with urllib.request.urlopen(url) as r:
            with zipfile.ZipFile(io.BytesIO(r.read())) as z:
                return z.read("mappings/mappings.tiny")

    base = "https://maven.fabricmc.net/net/fabricmc"
    head_i, inter = read_tiny(fetch(f"{base}/intermediary/{version}/intermediary-{version}-v2.jar"))
    head_y, yarn = read_tiny(fetch(f"{base}/yarn/{ver}/yarn-{ver}-v2.jar"))
    assert head_i[3:5] == ["official", "intermediary"] and head_y[3:5] == ["intermediary", "named"], (head_i, head_y)
    # 1.14.3 以前の yarn の v2 は引数名を 1 つも持たない。yarn の v2 は intermediary の名前と記述子で引くので、
    # 同じメソッドなら 1.14.4 の yarn の引数名がそのまま当たる(記述子が変わったメソッドは当たらない)
    lend = None

    if version in PARAMS_FROM:
        lent = YARN[PARAMS_FROM[version]]
        lend = read_tiny(fetch(f"{base}/yarn/{lent}/yarn-{lent}-v2.jar"))[1]
    to_inter = {off: names[1] for off, (names, _) in inter.items()}

    def inter_desc(desc):
        out, i = [], 0

        while i < len(desc):
            if desc[i] == "L":
                j = desc.index(";", i)
                out.append("L" + to_inter.get(desc[i + 1:j], desc[i + 1:j]) + ";")
                i = j + 1
            else:
                out.append(desc[i])
                i += 1

        return "".join(out)

    out = ["tiny\t2\t0\tofficial\tintermediary\tnamed"]
    params = 0

    for off, (names, members) in sorted(inter.items()):
        y_names, y_members = yarn.get(names[1], ([names[1], names[1]], {}))
        out.append(f"c\t{off}\t{names[1]}\t{y_names[1] or names[1]}")

        for (kind, desc, name), (m_names, _) in sorted(members.items()):
            y_m = y_members.get((kind, inter_desc(desc), m_names[1]))
            named = (y_m[0][1] if y_m and len(y_m[0]) > 1 and y_m[0][1] else m_names[1])
            out.append(f"\t{kind}\t{desc}\t{name}\t{m_names[1]}\t{named}")
            lent_params = None

            if lend is not None and not (y_m and y_m[1]):
                lent_m = lend.get(names[1], (None, {}))[1].get((kind, inter_desc(desc), m_names[1]))
                lent_params = lent_m[1] if lent_m else None

            if y_m or lent_params:
                for index, pname in sorted((lent_params or y_m[1]).items()):
                    if pname:
                        out.append(f"\t\tp\t{index}\t\t\t{pname}")
                        params += 1

    os.makedirs(dst, exist_ok=True)

    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("mappings/mappings.tiny", "\n".join(out) + "\n")

    io.open(os.path.join(dst, f"yarn-{ver}.pom"), "w", encoding="utf-8", newline="\n").write(
        '<?xml version="1.0" encoding="UTF-8"?>\n<project xmlns="http://maven.apache.org/POM/4.0.0">\n'
        "  <modelVersion>4.0.0</modelVersion>\n  <groupId>shifu.local</groupId>\n  <artifactId>yarn</artifactId>\n"
        f"  <version>{ver}</version>\n</project>\n")
    print(f"yarn の mergedv2 を作った: クラス {len(inter)}、引数 {params}")


def paperweight_layout(pw, version, template):
    work = os.path.join(pw, "work")
    cbver = re.search(r"<minecraft_version>(\w+)</minecraft_version>",
                      io.open(os.path.join(work, "CraftBukkit", "pom.xml"), encoding="utf-8").read()).group(1)

    for name in ("build.gradle.kts", "settings.gradle.kts", "gradlew", "gradlew.bat"):
        shutil.copy(os.path.join(template, name), os.path.join(pw, name))

    shutil.copytree(os.path.join(template, "gradle"), os.path.join(pw, "gradle"), dirs_exist_ok=True)
    shutil.copytree(os.path.join(template, "build-data"), os.path.join(pw, "build-data"), dirs_exist_ok=True)
    os.makedirs(os.path.join(pw, "build-data", "craftbukkit-patch-patches"), exist_ok=True)

    props = io.open(os.path.join(template, "gradle.properties"), encoding="utf-8").read()

    if version in NO_MERGEDV2:
        merged_yarn(pw, version)
        props = props.replace("net.fabricmc:yarn:@YARN@", "shifu.local:yarn:@YARN@")

    # SpigotRemapJar を動かす JDK 8 の場所。gradle の toolchain が自動では見つけない
    jdk8 = os.environ.get("SPIGOT_JAVA_HOME")

    if not jdk8:
        raise SystemExit("SPIGOT_JAVA_HOME に JDK 8 の場所を入れる")

    io.open(os.path.join(pw, "gradle.properties"), "w", encoding="utf-8", newline="\n").write(
        props.replace("@MC@", version).replace("@YARN@", YARN[version]).replace("@JDK8@", jdk8.replace("\\", "/")))
    # 1.14.4 の Paper に Paper-MojangAPI は無い(1.15 から)。雛形の settings.gradle.kts が読むので空で置く
    os.makedirs(os.path.join(pw, "Paper-MojangAPI", "src", "main", "java"), exist_ok=True)
    shutil.copy(os.path.join(template, "Paper-MojangAPI.build.gradle.kts"),
                os.path.join(pw, "Paper-MojangAPI", "build.gradle.kts"))

    # paperweight 1.2.0 は 1.17.1 の BuildData にある mappingsUrl と spigotVersion を読む
    info_path = os.path.join(work, "BuildData", "info.json")
    info = json.load(io.open(info_path, encoding="utf-8"))
    manifest = json.load(io.open(os.path.join(work, "Minecraft", version, version + ".json"), encoding="utf-8-sig"))

    if "server_mappings" in manifest["downloads"]:
        info.setdefault("mappingsUrl", manifest["downloads"]["server_mappings"]["url"])
    else:
        # 1.14.3 以前は Mojang の対応表が無い。1.14.4 の対応表から作り、雛形の build.gradle.kts の downloadMappings に渡す
        borrowed = os.path.join(pw, "build-data", "server_mappings.txt")
        run([sys.executable, "-u", os.path.join(os.path.dirname(os.path.abspath(__file__)), "borrow_mappings.py"),
             version, os.path.join(work, "Minecraft", version, version + ".jar"), borrowed])
        io.open(os.path.join(pw, "gradle.properties"), "a", encoding="utf-8", newline="\n").write(
            "shifuServerMappings=build-data/server_mappings.txt\n")
    info.setdefault("spigotVersion", f"{version}-R0.1-SNAPSHOT")
    io.open(info_path, "w", encoding="utf-8", newline="\n").write(json.dumps(info, indent=2) + "\n")

    # Spigot の段の出力の場所に、Paper まで当てた spigot 名のツリーを置く
    sp = os.path.join(work, "Spigot")
    clone(os.path.join(pw, "spigot", "Paper-API"), os.path.join(sp, "Spigot-API"), "master")
    clone(os.path.join(pw, "spigot", "Paper-Server"), os.path.join(sp, "Spigot-Server"), "master")

    for side, name in (("api", "Paper-API"), ("server", "Paper-Server")):
        d = os.path.join(pw, "patches", side)
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d)
        content = io.open(os.path.join(template, name + ".build.gradle.kts"), encoding="utf-8").read()
        content = content.replace("@CBVER@", cbver)
        io.open(os.path.join(d, "0001-Shifu-Gradle-build.patch"), "w", encoding="utf-8", newline="\n").write(
            format_patch("build.gradle.kts", content, "Shifu: Gradle build"))

    fix_poms(sp)
    pre_remap_fixes(pw, sp)
    info = package_mappings(pw, version, info, info_path)
    additional_member_mappings(pw, info)

    print(f"paperweight 1.2.0 の並べ方: mcVersion {version}、yarn {YARN[version]}、CraftBukkit v{cbver}")


REPOSITORIES = """    <repositories>
        <repository>
            <id>papermc</id>
            <url>https://repo.papermc.io/repository/maven-public/</url>
        </repository>
        <repository>
            <id>minecraft-libraries</id>
            <url>https://libraries.minecraft.net/</url>
        </repository>
    </repositories>

"""


# pom に無いが Paper のソースが引く注釈(provided で、Paper は親の pom かコンパイラの設定で足している)
EXTRA_DEPS = ["org.jetbrains:annotations:20.1.0", "com.google.code.findbugs:jsr305:3.0.2",
              "org.checkerframework:checker-qual:3.8.0"]


def pom_deps(path):
    """pom の最上位の <dependencies> の (group, artifact, version)。バージョンは BOM とプロパティで決める。"""
    text = io.open(path, encoding="utf-8").read()
    text = re.sub(r"<build>.*?</build>", "", text, flags=re.S)
    text = re.sub(r"<dependencyManagement>.*?</dependencyManagement>", "", text, flags=re.S)
    props_block = re.search(r"<properties>(.*?)</properties>", text, re.S)
    props = dict(re.findall(r"<([\w.\-]+)>([^<]*)</\1>", props_block.group(1))) if props_block else {}
    full = io.open(path, encoding="utf-8").read()
    boms = {}

    for dep in re.findall(r"<dependency>.*?</dependency>", full, re.S):
        if "<scope>import</scope>" in dep:
            group = re.search(r"<groupId>(.*?)</groupId>", dep).group(1)
            ver = re.search(r"<version>(.*?)</version>", dep).group(1)
            boms[group] = re.sub(r"\$\{([^}]+)\}", lambda m: props.get(m.group(1), m.group(0)), ver)

    out = []

    for dep in re.findall(r"<dependency>.*?</dependency>", text, re.S):
        get = lambda tag: (re.search(f"<{tag}>(.*?)</{tag}>", dep) or [None, None])[1]
        group, artifact, ver, scope = get("groupId"), get("artifactId"), get("version"), get("scope")

        # minecraft-server は spigot の段が手元の maven に入れる名前を付けた vanilla で、どの repo にも無い
        # (1.15.2 の Paper の pom は org.spigotmc:minecraft-server、1.16.5 は io.papermc)
        if scope in ("test", "import") or group in ("com.destroystokyo.paper", "io.papermc") \
                or artifact == "minecraft-server":
            continue

        ver = boms.get(group) if not ver else re.sub(r"\$\{([^}]+)\}", lambda m: props.get(m.group(1), m.group(0)), ver)

        if ver and "${" not in ver:
            out.append(f"{group}:{artifact}:{ver}")

    return out


def resolved_deps(sp):
    """Spigot-API と Spigot-Server の pom の依存を gradle で推移的に解き、pom の <dependency> にして返す。"""
    coords = sorted(set(pom_deps(os.path.join(sp, "Spigot-API", "pom.xml"))
                        + pom_deps(os.path.join(sp, "Spigot-Server", "pom.xml")) + EXTRA_DEPS))
    tmp = tempfile.mkdtemp()
    io.open(os.path.join(tmp, "settings.gradle.kts"), "w", encoding="utf-8").write('rootProject.name = "deps"\n')
    io.open(os.path.join(tmp, "build.gradle.kts"), "w", encoding="utf-8").write(
        "plugins { java }\n"
        "repositories {\n    mavenCentral()\n    maven(\"https://repo.papermc.io/repository/maven-public/\")\n"
        "    maven(\"https://libraries.minecraft.net/\")\n    maven(\"https://oss.sonatype.org/content/groups/public/\")\n}\n"
        "dependencies {\n" + "".join(f'    implementation("{c}")\n' for c in coords) + "}\n"
        'tasks.register("printDeps") {\n    doLast {\n'
        "        val lines = configurations.runtimeClasspath.get().resolvedConfiguration.resolvedArtifacts\n"
        '            .map { val id = it.moduleVersion.id; "${id.group}:${id.name}:${id.version}" }.sorted().distinct()\n'
        '        file("deps.txt").writeText(lines.joinToString("\\n") + "\\n")\n    }\n}\n')
    pw = os.path.dirname(os.path.dirname(sp))
    run([os.path.join(pw, "gradlew.bat"), "--no-daemon", "-q", "-p", tmp, "printDeps"], quiet=True)
    lines = [l for l in io.open(os.path.join(tmp, "deps.txt"), encoding="utf-8").read().split("\n") if l]
    shutil.rmtree(tmp, ignore_errors=True)
    out = []

    for line in lines:
        group, artifact, ver = line.split(":")[:3]

        # SNAPSHOT は paperweight の取得器が解決しない(fix_poms の注記)。使う型は pre_remap_fixes が補う
        if ver.endswith("-SNAPSHOT"):
            continue

        out.append(f"\n        <dependency>\n            <groupId>{group}</groupId>\n"
                   f"            <artifactId>{artifact}</artifactId>\n            <version>{ver}</version>\n"
                   f"        </dependency>")

    print(f"写しのクラスパスに並べる依存: {len(out)} 件")

    return "".join(out)


def fix_poms(sp):
    """BOM でバージョンを決めている依存にバージョンを書き足す。

    paperweight 1.2.0 の downloadSpigotDependencies は pom の依存を 1 件ずつ読み、<version> が無いと
    「node.getElementsByTagName("version").item(0) must not be null」で落ちる。Spigot の pom には無い形で、
    Paper の pom は adventure と log4j を BOM で決めている。
    """
    for name in ("Spigot-API", "Spigot-Server"):
        path = os.path.join(sp, name, "pom.xml")
        text = io.open(path, encoding="utf-8").read()
        props_block = re.search(r"<properties>(.*?)</properties>", text, re.S)
        props = dict(re.findall(r"<([\w.\-]+)>([^<]*)</\1>", props_block.group(1))) if props_block else {}
        boms = {}

        for dep in re.findall(r"<dependency>.*?</dependency>", text, re.S):
            if "<scope>import</scope>" in dep:
                group = re.search(r"<groupId>(.*?)</groupId>", dep).group(1)
                ver = re.search(r"<version>(.*?)</version>", dep).group(1)
                boms[group] = re.sub(r"\$\{([^}]+)\}", lambda m: props.get(m.group(1), m.group(0)), ver)

        def add(match):
            dep = match.group(0)

            # paperweight の取得器は SNAPSHOT のバージョンを解決せず、名前そのままの jar を探して落ちる
            # (co.aikar:cleaner:1.0-SNAPSHOT)。このライブラリは mojang の名前への写しで引く
            # NMS の型に関わらないので、写しの段の pom からは外す(組み立ては build.gradle.kts が引く)
            if "<artifactId>cleaner</artifactId>" in dep:
                return ""

            # 1.15.2 の Spigot-API は bungeecord-chat:1.15-SNAPSHOT を引く。同じ理由で取れないので、
            # Maven Central にある一番近いバージョン(1.16.5 の Paper と同じ)にする。写しで型の名前を引くだけ
            if "<artifactId>bungeecord-chat</artifactId>" in dep and "-SNAPSHOT</version>" in dep:
                return re.sub(r"<version>[^<]*</version>", "<version>1.16-R0.4</version>", dep)

            if "<version>" in dep:
                return dep

            group = re.search(r"<groupId>(.*?)</groupId>", dep).group(1)

            if group not in boms:
                return dep

            return re.sub(r"(<artifactId>.*?</artifactId>)", r"\1\n            <version>" + boms[group] + "</version>", dep, 1)

        new = re.sub(r"<dependency>.*?</dependency>", add, text, flags=re.S)

        # Paper のリポジトリは親の pom(paper-parent)に書いてあり、ここに写した pom には無い。
        # co.aikar:cleaner は repo.papermc.io にしか無い
        if "<repositories>" not in new:
            new = new.replace("    <dependencies>", REPOSITORIES + "    <dependencies>", 1)

        # paperweight の downloadSpigotDependencies は pom の依存を推移的に解かず、compile の範囲しか
        # 写しのクラスパスに載せない。Mercury の AccessAnalyzerProcessor はクラスパスに無い型に当たると
        # 「Binary name for binding ... is null」で写しを止め、remapSpigotSources の出力がほぼ空になった
        # (1.16.5 で org.jetbrains.annotations、org.jline.reader、net.kyori.adventure.key と続いた)。
        # gradle で推移的に解いたものを全部並べる
        if name == "Spigot-Server" and "<!-- Shifu: resolved -->" not in new:
            new = new.replace("    <dependencies>", "    <dependencies>\n        <!-- Shifu: resolved -->"
                              + resolved_deps(sp), 1)

        if new != text:
            io.open(path, "w", encoding="utf-8", newline="\n").write(new)
            git(os.path.join(sp, name), "commit", "-q", "-am", "Shifu: BOM のバージョンを依存に書く")


def pre_remap_fixes(pw, sp):
    """paperweight の remapSpigotSources(Mercury)が読めないところを、写す前に直す。

    1.17.1 の paperweight は Spigot の段(CraftBukkit と Spigot)だけを写すので、Paper のソースが
    Mercury を通るのはここが初めて。

    * Paper のソースは Paper-MojangAPI の型(io.papermc.paper.brigadier.PaperBrigadierProvider)を引くが、
      写しのクラスパスには Spigot-API のソースしか無い。Spigot-API の作業ツリーに重ねる(コミットしない。
      applyApiPatches は clone するので Paper-API には入らない。applyApiPatches のあとで呼ぶこと)
    * `Long2ObjectLinkedOpenHashMap.Entry`(Long2ObjectMap から継いだ入れ子の型をサブクラスの名前で書いたもの)に
      Mercury が binding を付けられず「No binding for qualified name node」で止まる。同じ型の
      `Long2ObjectMap.Entry` に書き換える
    """
    mojangapi = os.path.join(pw, "Paper-MojangAPI", "src", "main", "java")
    api_src = os.path.join(sp, "Spigot-API", "src", "main", "java")

    if os.path.isdir(os.path.join(pw, "Paper-API", ".git")) and os.path.isdir(mojangapi):
        shutil.copytree(mojangapi, api_src, dirs_exist_ok=True)

        # co.aikar:cleaner は SNAPSHOT しか無く、paperweight の取得器が引けない(fix_poms の注記)。
        # Paper が使うのは MCUtil の Cleaner.register 1 か所だけなので、写しの段にだけ同じ形の型を置く
        # (組み立ては build.gradle.kts が本物を引く)
        stub = os.path.join(api_src, "co", "aikar", "cleaner", "Cleaner.java")
        os.makedirs(os.path.dirname(stub), exist_ok=True)
        io.open(stub, "w", encoding="utf-8", newline="\n").write(
            "package co.aikar.cleaner;\n\n"
            "// Shifu: 写しの段のクラスパスにだけ置く型。中身は無い\n"
            "public final class Cleaner {\n"
            "    public static void register(Object object, Runnable cleaner) {\n    }\n}\n")

    server = os.path.join(sp, "Spigot-Server")
    changed = 0

    for base, _, names in os.walk(os.path.join(server, "src", "main", "java")):
        for name in names:
            if not name.endswith(".java"):
                continue

            path = os.path.join(base, name)
            text = io.open(path, encoding="utf-8", newline="").read()
            new = text.replace("Long2ObjectLinkedOpenHashMap.Entry<", "it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry<")

            if new != text:
                io.open(path, "w", encoding="utf-8", newline="").write(new)
                changed += 1

    if changed:
        git(server, "commit", "-q", "-am", "Shifu: Mercury が読めない書き方を写す前に直す")

    print(f"写しの前の直し: {changed} ファイル")


def package_mappings(pw, version, info, info_path):
    """1.15.2 以前の BuildData の名前の表に package を書き足す。

    1.15.2 と 1.14.4 の cl.csrg と members.csrg はクラスを package 無しで書き(`aa CriterionProgress`)、
    package.srg(`./ net/minecraft/server/`)で net/minecraft/server に移す。paperweight 1.2.0 は
    package.srg を SpigotRemapJar(飛ばす段)でしか読まず、GenerateSpigotMappings は cl と members を
    そのまま読む。spigot 名のツリーは net.minecraft.server にあるので、表の側に package を書く。
    cl.csrg に無い最上位のクラス(除外の表の hb など)も、spigot の jar では net/minecraft/server/hb に
    なっているので、同じ名前で並べる。入れ子のクラスは外側の名前から決まるので並べない。
    """
    maps = os.path.join(pw, "work", "BuildData", "mappings")
    pkg_path = os.path.join(maps, info.get("packageMappings") or "package.srg")

    if not os.path.isfile(pkg_path) or info["classMappings"].startswith("shifu-"):
        return info

    pkg = None

    for line in io.open(pkg_path, encoding="utf-8"):
        parts = line.split()

        if len(parts) == 2 and parts[0] == "./":
            pkg = parts[1]

    if not pkg:
        return info

    flat = lambda name: name if "/" in name else pkg + name

    def desc(text):
        # 記述子は頭から読む。正規表現で L...; を拾うと Lnet/.../LootTable; の途中の L に当たる
        out, i = [], 0

        while i < len(text):
            if text[i] == "L":
                j = text.index(";", i)
                out.append("L" + flat(text[i + 1:j]) + ";")
                i = j + 1
            else:
                out.append(text[i])
                i += 1

        return "".join(out)

    cl_out = []
    mapped = set()

    for line in io.open(os.path.join(maps, info["classMappings"]), encoding="utf-8"):
        parts = line.split()

        if len(parts) == 2 and not line.startswith("#"):
            mapped.add(parts[0])
            line = f"{parts[0]} {flat(parts[1])}\n"

        cl_out.append(line)

    # 入れ子の入れ子だけを書き、親の入れ子を書かない行がある(1.16.1 の `bco$a$a EntityStrider$GroupData$Rider`。bco$a の行が無い)。
    # 親が無いと、members.csrg の EntityStrider$GroupData を引いたときに Lorenz が親を obf の名前 bco$GroupData で作り、
    # paperweight の GenerateSpigotMappings が「Unexpected added class from Spigot」で止まる。子の行から親の行を足す
    named = {}

    for line in cl_out:
        parts = line.split()

        if len(parts) == 2 and not line.startswith("#"):
            named[parts[0]] = parts[1]

    for obf, deobf in list(named.items()):
        while "$" in obf and "$" in deobf:
            obf, deobf = obf.rsplit("$", 1)[0], deobf.rsplit("$", 1)[0]

            if "$" in obf and obf not in named:
                named[obf] = deobf
                cl_out.append(f"{obf} {deobf}\n")

    with zipfile.ZipFile(os.path.join(pw, "work", "Minecraft", version, version + ".jar")) as jar:
        for name in sorted(jar.namelist()):
            cls = name[:-len(".class")]

            if name.endswith(".class") and "/" not in cls and "$" not in cls and cls not in mapped:
                cl_out.append(f"{cls} {pkg}{cls}\n")

    mem_out = []

    for line in io.open(os.path.join(maps, info["memberMappings"]), encoding="utf-8"):
        parts = line.split()

        if len(parts) >= 3 and not line.startswith("#"):
            parts[0] = flat(parts[0])
            parts = [desc(p) if p.startswith("(") else p for p in parts]
            line = " ".join(parts) + "\n"

        mem_out.append(line)

    io.open(os.path.join(maps, "shifu-cl.csrg"), "w", encoding="utf-8", newline="\n").write("".join(cl_out))
    io.open(os.path.join(maps, "shifu-members.csrg"), "w", encoding="utf-8", newline="\n").write("".join(mem_out))
    info["classMappings"] = "shifu-cl.csrg"
    info["memberMappings"] = "shifu-members.csrg"
    io.open(info_path, "w", encoding="utf-8", newline="\n").write(json.dumps(info, indent=2) + "\n")
    print(f"名前の表に {pkg} を書き足した: クラス {len(cl_out)} 行、メンバー {len(mem_out)} 行")

    return info


def additional_member_mappings(pw, info):
    """CraftBukkit が別々の vanilla のメソッドに同じ名前 getWorld を付けているところを分ける。

    Paper 1.17.1 の build-data/additional-spigot-member-mappings.csrg と同じ。Merchant.getLevel と
    Entity.getCommandSenderWorld が spigot では両方 getWorld で、両方を継ぐ EntityVillagerAbstract では
    1 つのメソッドになる。paperweight の cleanupMappings が「Cannot merge copies with different target
    mappings」で落ちる。1.16.5 は Hopper.getLevel と EntityMinecartHopper にも同じ形がある。
    """
    maps = os.path.join(pw, "work", "BuildData", "mappings")
    members = io.open(os.path.join(maps, info["memberMappings"]), encoding="utf-8").read()
    classes = [l.split()[1] for l in io.open(os.path.join(maps, info["classMappings"]), encoding="utf-8")
               if l.strip() and not l.startswith("#") and len(l.split()) == 2]
    pairs = (("IMerchant", "EntityVillagerAbstract"), ("IHopper", "EntityMinecartHopper"))
    out = ["# Shifu: tools/setup_spigot.py が BuildData の members.csrg から作ったもの"]

    for iface, child in pairs:
        hit = re.search(r"^(\S+/" + iface + r") (\S+) (\(\)L\S+/World;) getWorld$", members, re.M)
        child_name = next((c for c in classes if c.endswith("/" + child)), None)

        if not hit or not child_name:
            continue

        out.append(f"{hit.group(1)} {hit.group(2)} {hit.group(3)} getLevel")
        out.append(f"{child_name} {hit.group(2)} {hit.group(3)} getLevel")

    io.open(os.path.join(pw, "build-data", "additional-spigot-member-mappings.csrg"), "w",
            encoding="utf-8", newline="\n").write("\n".join(out) + "\n")


def main():
    pw = os.path.abspath(sys.argv[1])
    template = os.path.abspath(sys.argv[2]) if len(sys.argv) > 2 else None
    work = os.path.join(pw, "work")
    info = json.load(io.open(os.path.join(work, "BuildData", "info.json"), encoding="utf-8"))
    version = info["minecraftVersion"]
    print(f"Minecraft {version}")

    if not os.path.isdir(os.path.join(pw, "spigot", "Paper-Server", ".git")):
        remap(work, info)
        nms = decompile(work, info)
        craftbukkit(pw, work, nms)
        spigot(work)
        paper(pw, nms, version)

    if template:
        paperweight_layout(pw, version, template)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
