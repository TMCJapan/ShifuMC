#!/bin/sh
# 配布物をビルドして、まっさらな場所で動くかを見る。
#
#     SHIFU_VERSION=<バージョン> sh tools/make/dist.sh            # ビルドして、動作確認まで
#     SHIFU_VERSION=<バージョン> sh tools/make/dist.sh --build    # ビルドするだけ
#
# closure.sh のあとに回す(作業ディレクトリに rule を当てたツリーが置いてあること)。
#
# 出るもの(build/<バージョン>/dist):
#   shifu.jar             起動側(70 KB)。Minecraft も Paper も Shifu のサーバーも入っていない
#   shifu-server.jar      Shifu のサーバー(paperclip 形式)。Minecraft のクラスは入っていない
#
# 使う側の手順:
#   1. shifu.jar を空のフォルダに置く
#   2. java -jar shifu.jar   (初回に shifu.properties が出る)
#   3. shifu.properties の server-paperclip に shifu-server.jar のパスか URL を書く
#   4. もう一度 java -jar shifu.jar
# これで Mojang の server.jar が落ちてきて、Shifu のサーバーが組み上がり、
# Fabric Loader 越しに起動する(mods/ と plugins/ の両方が効く)。
set -e

. "$(dirname "$0")/env.sh"
DIST=$BUILD/dist
RUN=$BUILD/run

mkdir -p "$DIST"

echo "==== 起動側 ===="
# :shifu-bootstrap は options.release = 21。JDK 17 を使うバージョンでは
# 「release version 21 not supported」で止まるので、この段だけ 21 以上でビルドする。
BOOT_JDK=$(shifu_jdk21) || {
    echo "JDK 21 以上が見つからない。SHIFU_JDK21 でその置き場を指す。" >&2
    exit 1
}
echo "起動側の JDK: $BOOT_JDK"
# shifu-bootstrap はバージョンごとに切り出したもの(closure.sh が tools/shifu.py src で build/<バージョン>/src に
# 書く)をビルドする。リポジトリの根の settings.gradle.kts と gradle のラッパーをその隣に置いて、そこを根にする。
for _name in settings.gradle.kts gradle.properties gradlew gradlew.bat; do
    cp "$SHIFU/$_name" "$BUILD/src/$_name"
done
rm -rf "$BUILD/src/gradle"
cp -r "$SHIFU/gradle" "$BUILD/src/gradle"
(cd "$BUILD/src" && JAVA_HOME=$BOOT_JDK "$GRADLEW" --no-daemon :shifu-bootstrap:jar)
cp "$BUILD"/src/shifu-bootstrap/build/libs/shifu-*.jar "$DIST/shifu.jar"

echo "==== サーバー(paperclip)===="
# コンパイル -> class の後処理 -> jar の順(後処理の中身は tools/make/postcompile.sh)。
# gradle は出力の変化を見て再コンパイルするので、jar を作るときは compileJava を飛ばす。
# paper-api の jar は postcompile.sh の FrameFix が読む(作りたての作業ディレクトリには無い)。
# shellcheck disable=SC2086
(cd "$PW" && "$GRADLEW" --no-daemon $GRADLE_SKIP ":paper-server:compileJava" ":paper-api:jar" "-Dorg.gradle.jvmargs=-Xmx6G")
sh "$SHIFU/tools/make/postcompile.sh"
# 26.x は :paper-server:createPaperclipJar の 1 つだけ。難読化があるバージョンは
# mojmap と reobf に分かれ、タスクは根のプロジェクトにある(Shifu は実行時も mojmap)。
INIT_EXTRA=
if [ "$LAYOUT" = classic ]; then
    PAPERCLIP=:createMojmapPaperclipJar
    LIBS=$PW/build/libs

    # 1.17.1 以前は vanilla の server.jar が bundler ではなく、paperweight 1.2.0 にも
    # paperclip 3 の jar をビルドする段が無い。tools/make/prebundler.gradle でビルドする(当てるのは起動側の PreBundler)。
    case "$MC_VERSION" in
        1.1[0-7]|1.1[0-7].*)
            PAPERCLIP=:Paper-Server:shifuPrebundlerJar
            LIBS=$PW/Paper-Server/build/shifu
            INIT_EXTRA="-I $(cygpath -w "$SHIFU/tools/make/prebundler.gradle")"
            ;;
    esac
else
    PAPERCLIP=:paper-server:createPaperclipJar
    LIBS=$PW/paper-server/build/libs

    if (cd "$PW" && "$GRADLEW" --no-daemon ":paper-server:tasks" --all 2>/dev/null) | grep -q createMojmapPaperclipJar; then
        PAPERCLIP=:paper-server:createMojmapPaperclipJar
    fi
fi

# $INIT_EXTRA は空か「-I <パス>」の 2 語なので、わざと引用符で囲まない
# shellcheck disable=SC2086
(cd "$PW" && "$GRADLEW" --no-daemon $GRADLE_SKIP -I "$(cygpath -w "$SHIFU/tools/make/keepfields.gradle")" $INIT_EXTRA \
    "$PAPERCLIP" -x ":paper-server:compileJava" \
    "-Dorg.gradle.jvmargs=-Xmx6G -Duser.language=en -Duser.country=US")
cp "$(ls "$LIBS"/*paperclip*.jar "$LIBS"/shifu-server-*.jar 2>/dev/null | grep -v reobf | head -1)" "$DIST/shifu-server.jar"

ls -la "$DIST"

if [ "$1" = "--build" ]; then
    exit 0
fi

echo "==== まっさらな場所で起動 ===="
rm -rf "$RUN"
mkdir -p "$RUN/mods" "$RUN/plugins"
cd "$RUN"
cp "$DIST/shifu.jar" .
printf 'eula=true\n' > eula.txt
printf 'online-mode=false\nserver-port=25594\nlevel-seed=1234567890\n' > server.properties
printf 'minecraft-version = %s\npaper-build = latest\nserver-paperclip = %s\nfabric-loader-version = %s\nvanilla-parity = true\njvm-args = -Xmx4G\n' \
    "$MC_VERSION" "$(cygpath -m "$DIST/shifu-server.jar")" "$FABRIC_LOADER" > shifu.properties

# MOD とプラグインが両方効くかも見る
[ -f "$PW/run-fabric/mods/ProbeMod.jar" ] && cp "$PW/run-fabric/mods/ProbeMod.jar" mods/
[ -f "$BUILD/plugins/worldedit.jar" ] && cp "$BUILD/plugins/worldedit.jar" plugins/

# 起動側は class file 65(release 21)なので、ビルドしたときと同じ JDK で走らせる。
# サーバーは ServerLaunch が同じ java.home で子 JVM として立ち上げる。
status=0
(
    for i in $(seq 1 240); do
        if grep -aq "Done (" launch.log 2>/dev/null; then
            break
        fi
        sleep 1
    done
    sleep 4
    echo stop
) | "$BOOT_JDK/bin/java" -jar shifu.jar nogui > launch.log 2>&1 || status=$?

echo "---- 組み立てと起動 ----"
grep -a "\[shifu\]\|Done (\|Loading .* mods" launch.log | head -12
echo "---- MOD とプラグイン ----"
grep -a "probemod\|Enabling" launch.log | head -6
echo "---- 例外 ----"
grep -ac "Exception\|SEVERE" launch.log || true

# 「Done (」が出なければ起動していない。9-13 の shifu.jar のまま通っていたのは
# この段を || true で流していたため。
if ! grep -aq "Done (" launch.log; then
    echo "起動が Done まで届かなかった(exit $status): $RUN/launch.log" >&2
    exit 1
fi
