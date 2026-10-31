# -*- coding: utf-8 -*-
"""paperweight 1.x の `patchCraftBukkit` と同じことを、git の起動を掛け直しながら行う。

    python tools/apply_cb_patches.py <Paper のクローン>

`patchCraftBukkit` は CraftBukkit の nms-patches を 1 件ずつ `git apply` する。1.19.2 では 501 回起動する。
このマシンでは子プロセスが起動の直後に 0xC0000005 で落ちることがあり、どこか 1 回落ちるとタスクごと
失敗するので、1.17.1 では 6 回、1.19.2 では 13 回続けて通らなかった。
これで作ってから `-x patchCraftBukkit` で gradle を回す(tools/env.sh の GRADLE_SKIP)。下流の
patchSpigotServer は出力先のリポジトリをそのまま読む。

やることは paperweight の `ApplyCraftBukkitPatches.run()` と同じ順
(読んだ位置: PaperMC/paperweight@v1.3.11 paperweight-lib/src/main/kotlin/tasks/ApplyCraftBukkitPatches.kt。
1.19.2 の Paper が使う版):

1. `work/CraftBukkit` を `.gradle/caches/paperweight/taskCache/patchCraftBukkit.repo` へ clone
2. `src/main/java/net` を消し、patchCraftBukkitPatches.zip のパッチの対象を spigotDecompileJar.jar から写す
   (paperweight が消すのは cleanDirPath の net/minecraft。CraftBukkit の src/main/java に net は無いので同じ)
3. `Vanilla $ <日時>` で commit
4. パッチを 1 件ずつ `git apply --ignore-whitespace --directory=src/main/java`
5. `CraftBukkit $ <日時>` で commit
"""

import datetime
import os
import shutil
import subprocess
import sys
import tempfile
import time
import zipfile

ENV = dict(os.environ)
ENV.update({"GIT_CONFIG_COUNT": "2",
            "GIT_CONFIG_KEY_0": "core.autocrlf",
            "GIT_CONFIG_VALUE_0": "false",
            "GIT_CONFIG_KEY_1": "core.eol",
            "GIT_CONFIG_VALUE_1": "lf"})

# E0434352 は .NET の例外で落ちたとき。PATH の先に .NET で書いた git の包みを置いていて、
# その包みが子の起動に失敗して返した(1.19.2)
CRASH = {3221225477, -1073741819, 3221225794, -1073741502, 3762504530, -532462766}


def git(repo, *args):
    cmd = ["git", "-c", "commit.gpgsign=false", "-c", "core.safecrlf=false"] + list(args)

    for attempt in range(12):
        try:
            done = subprocess.run(cmd, cwd=repo, env=ENV, capture_output=True, text=True, errors="replace")
        except OSError:
            time.sleep(0.3 * (attempt + 1))
            continue

        # cmd\git.exe が中の git の起動に失敗したときは「error launching git」で 1 を返す
        if done.returncode in CRASH or "error launching git" in done.stderr:
            time.sleep(0.3 * (attempt + 1))
            continue

        if done.returncode != 0:
            raise SystemExit(f"失敗した(exit {done.returncode}): {' '.join(cmd)}\n{done.stdout}{done.stderr}")

        return done

    raise SystemExit(f"起動できなかった: {' '.join(cmd)}")


def main():
    pw = os.path.abspath(sys.argv[1])
    cache = os.path.join(pw, ".gradle", "caches", "paperweight", "taskCache")
    out = os.path.join(cache, "patchCraftBukkit.repo")
    patches_zip = os.path.join(cache, "patchCraftBukkitPatches.zip")
    source_jar = os.path.join(cache, "spigotDecompileJar.jar")

    for need in (patches_zip, source_jar):
        if not os.path.isfile(need):
            raise SystemExit(f"無い: {need}(gradle で patchCraftBukkitPatches と spigotDecompileJar を先に回す)")

    if os.path.isdir(out):
        shutil.rmtree(out, onerror=lambda f, p, _: (os.chmod(p, 0o666), f(p)))

    git(pw, "clone", "--no-hardlinks", os.path.join(pw, "work", "CraftBukkit"), out)
    base = os.path.join(out, "src", "main", "java")
    shutil.rmtree(os.path.join(base, "net"), ignore_errors=True)

    work = tempfile.mkdtemp()

    with zipfile.ZipFile(patches_zip) as z:
        z.extractall(work)

    patches = sorted(os.path.relpath(os.path.join(b, n), work).replace(os.sep, "/")
                     for b, _, ns in os.walk(work) for n in ns if n.endswith(".patch"))

    if not patches:
        raise SystemExit(f"パッチが無い: {patches_zip}")

    with zipfile.ZipFile(source_jar) as z:
        for rel in patches:
            name = rel.rsplit(".", 1)[0] + ".java"
            dst = os.path.join(base, name.replace("/", os.sep))
            os.makedirs(os.path.dirname(dst), exist_ok=True)

            with z.open(name) as src, open(dst, "wb") as f:
                shutil.copyfileobj(src, f)

    stamp = datetime.datetime.now().strftime("%a %b %d %H:%M:%S %Z %Y")
    git(out, "add", "src")
    git(out, "commit", "-m", f"Vanilla $ {stamp}", "--author=Vanilla <auto@mated.null>")

    for n, rel in enumerate(patches, 1):
        git(out, "apply", "--ignore-whitespace", "--directory=src/main/java", os.path.join(work, rel))

        if n % 100 == 0:
            print(f"  {n} / {len(patches)}")

    git(out, "add", "src")
    git(out, "commit", "-m", f"CraftBukkit $ {stamp}", "--author=CraftBukkit <auto@mated.null>")
    shutil.rmtree(work, ignore_errors=True)

    # gradle はこの出力を自分で作っていないので古いとみなし、compileJava の依存(applyMergedAt の
    # 元の remapSpigotSources)をたどって patchCraftBukkit を回し直す。印を置き、
    # tools/closure.ps1 と tools/dist.sh はこれがあれば -x patchCraftBukkit を付ける。
    with open(os.path.join(cache, "patchCraftBukkit.shifu"), "w", encoding="utf-8") as f:
        f.write("tools/apply_cb_patches.py が作った。gradle では -x patchCraftBukkit で回す\n")

    print(f"patchCraftBukkit: {len(patches)} 件 -> {out}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
