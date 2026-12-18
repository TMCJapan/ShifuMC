"""tools/shifu.py tree が作った vanilla の木を、Paper の作業場の vanilla の木(素に戻したもの)へ写す。

    python tools/make/sync_tree.py <作った木> <作業場の木>

中身が違うファイルと、作業場に無いファイルを写す。作った木に無いファイルは作業場から消す(.git は見ない)。
作業場の木は closure.sh が基点へ reset と clean をしてから渡すので、写すのは Shifu が書き換えたファイルと
Paper が丸ごと足すファイルになる。
"""

import os
import shutil
import sys


def files(root):
    out = set()

    for here, dirs, names in os.walk(root):
        dirs[:] = [one for one in dirs if one != ".git"]

        for name in names:
            out.add(os.path.relpath(os.path.join(here, name), root))

    return out


def main(src, dst):
    made, have = files(src), files(dst)
    copied = 0

    for rel in sorted(made):
        a, b = os.path.join(src, rel), os.path.join(dst, rel)

        if rel in have:
            with open(a, "rb") as one, open(b, "rb") as two:
                if one.read() == two.read():
                    continue

        os.makedirs(os.path.dirname(b), exist_ok=True)
        shutil.copyfile(a, b)
        copied += 1

    for rel in sorted(have - made):
        os.remove(os.path.join(dst, rel))

    print(f"写した {copied} / 消した {len(have - made)}")


if __name__ == "__main__":
    main(*sys.argv[1:])
