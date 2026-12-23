"""雛形(tools/make/paperweight-spigot を写したもの)の build.gradle.kts の dependencies を、そのバージョンの値で埋める。

    python tools/make/fill_spigot_template.py <versions/<バージョン>/version.toml> <雛形のフォルダ>

依存はバージョンごとに違う(そのバージョンの Paper-API/pom.xml と Paper-Server/pom.xml に合わせたもの)。
値は version.toml の spigot_api_dependencies と spigot_server_dependencies。tools/make/setup-spigot.sh が呼ぶ。
"""

import sys
import tomllib


def main():
    with open(sys.argv[1], "rb") as handle:
        conf = tomllib.load(handle)

    for name, key in (("Paper-API", "spigot_api_dependencies"), ("Paper-Server", "spigot_server_dependencies")):
        path = f"{sys.argv[2]}/{name}.build.gradle.kts"

        with open(path, encoding="utf-8") as handle:
            text = handle.read()

        with open(path, "w", encoding="utf-8", newline="\n") as handle:
            handle.write(text.replace("@DEPENDENCIES@", conf[key].rstrip("\n")))

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
