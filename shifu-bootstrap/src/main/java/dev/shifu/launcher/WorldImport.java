// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.launcher;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

// dev.shifu.launcher.WorldImport @..1.14
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.14 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.14 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.14 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.14 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.14 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 0a81a414b src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、182-195、314-316、
 * src/main/java/net/minecraft/server/MinecraftServer.java:439-440、465-501
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.14.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.14.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.14.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.14.1 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.14.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.14.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 603035ab5 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、182-195、314-316、
 * src/main/java/net/minecraft/server/MinecraftServer.java:438-439、464-500
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.14.2
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.14.2 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.14.2 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.14.2 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.14.2 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.14.2 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 85437d8ee src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、182-195、314-316、
 * src/main/java/net/minecraft/server/MinecraftServer.java:439-440、465-501
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.14.3
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.14.3 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.14.3 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.14.3 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.14.3 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.14.3 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD aebb49a09 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、182-195、314-316、
 * src/main/java/net/minecraft/server/MinecraftServer.java:438-439、464-500
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.14.4
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.14.4 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.14.4 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.14.4 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.14.4 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.14.4 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 6953e0031 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、182-195、314-316、
 * src/main/java/net/minecraft/server/MinecraftServer.java:448-449、474-510
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.15
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.15 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.15 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.15 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.15 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.15 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD a6b110ba0 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:44、130-143、262-264、
 * src/main/java/net/minecraft/server/MinecraftServer.java:457-458、485-521
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.15.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.15.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.15.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.15.1 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.15.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.15.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 90de801e5 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:44、130-143、262-264、
 * src/main/java/net/minecraft/server/MinecraftServer.java:458-459、486-522
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.15.2
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.15.2 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.15.2 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.15.2 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.15.2 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadLevel の「Migration of old nether folder」)。1.15.2 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 4409c673f src/main/java/net/minecraft/world/level/storage/LevelStorage.java:44、130-143、262-264、
 * src/main/java/net/minecraft/server/MinecraftServer.java:465-466、493-529
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.16.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.16.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.16.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.16.1 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.16.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld の「Migration of old nether folder」)。1.16.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD ebb4d167c src/main/java/net/minecraft/server/level/ServerLevel.java:312、
 * src/main/java/net/minecraft/server/MinecraftServer.java:423-470、
 * Paper-Server HEAD ebb4d167c src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.16.2
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.16.2 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.16.2 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.16.2 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.16.2 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld の「Migration of old nether folder」)。1.16.2 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD ded1d9161 src/main/java/net/minecraft/server/level/ServerLevel.java:314、
 * src/main/java/net/minecraft/server/MinecraftServer.java:421-468、
 * Paper-Server HEAD ded1d9161 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.16.3
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.16.3 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.16.3 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.16.3 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.16.3 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld の「Migration of old nether folder」)。1.16.3 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD ea3fd8a86 src/main/java/net/minecraft/server/level/ServerLevel.java:315、
 * src/main/java/net/minecraft/server/MinecraftServer.java:421-468、
 * Paper-Server HEAD ea3fd8a86 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.16.4
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.16.4 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.16.4 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.16.4 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.16.4 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld の「Migration of old nether folder」)。1.16.4 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 2b4f9f7b6 src/main/java/net/minecraft/server/level/ServerLevel.java:320、
 * src/main/java/net/minecraft/server/MinecraftServer.java:420-467、
 * Paper-Server HEAD 2b4f9f7b6 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.16.5
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.16.5 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.16.5 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.16.5 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.16.5 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld の「Migration of old nether folder」)。1.16.5 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD ce62a217e src/main/java/net/minecraft/server/level/ServerLevel.java:321、
 * src/main/java/net/minecraft/server/MinecraftServer.java:451-493、
 * Paper-Server HEAD ce62a217e src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.17
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.17 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.17 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.17 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.17 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld の「Migration of old nether folder」)。1.17 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD ffe6e3ce7 src/main/java/net/minecraft/server/level/ServerLevel.java:314、
 * src/main/java/net/minecraft/server/MinecraftServer.java:502-544、
 * Paper-Server HEAD ffe6e3ce7 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.17.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.17.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.17.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.17.1 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.17.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld の「Migration of old nether folder」)。1.17.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 267054901 src/main/java/net/minecraft/server/level/ServerLevel.java:479、
 * src/main/java/net/minecraft/server/MinecraftServer.java:571-613、
 * Paper-Server HEAD 267054901 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.18
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.18 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.18 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.18 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.18 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.18 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 62e1ced1b src/main/java/net/minecraft/server/level/ServerLevel.java:483、
 * src/main/java/net/minecraft/server/MinecraftServer.java:566-607、
 * Paper-Server HEAD 62e1ced1b src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.18.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.18.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.18.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.18.1 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.18.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.18.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 6ea5bcff5 src/main/java/net/minecraft/server/level/ServerLevel.java:486、
 * src/main/java/net/minecraft/server/MinecraftServer.java:566-607、
 * Paper-Server HEAD 6ea5bcff5 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.18.2
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.18.2 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.18.2 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat と uid.dat は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。1.18.2 の Paper に paper-world.yml は無い
 * (世界ごとの設定は paper.yml の world-settings に世界の名前で書く)。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.18.2 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.18.2 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 9c28dabcf src/main/java/net/minecraft/server/level/ServerLevel.java:488、
 * src/main/java/net/minecraft/server/MinecraftServer.java:495-536、
 * Paper-Server HEAD 9c28dabcf src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.19
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.19 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.19 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.19 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.19 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD bb5013d4e src/main/java/net/minecraft/server/level/ServerLevel.java:491、494、
 * src/main/java/net/minecraft/server/MinecraftServer.java:483-524、
 * Paper-Server HEAD bb5013d4e src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.19.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.19.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.19.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.19.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.19.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 9e796c70a src/main/java/net/minecraft/server/level/ServerLevel.java:492、495、
 * src/main/java/net/minecraft/server/MinecraftServer.java:485-526、
 * Paper-Server HEAD 9e796c70a src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.19.2
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.19.2 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.19.2 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.19.2 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.19.2 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 4d7b9a645 src/main/java/net/minecraft/server/level/ServerLevel.java:529、532、
 * src/main/java/net/minecraft/server/MinecraftServer.java:485-526、
 * Paper-Server HEAD 4d7b9a645 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.19.3
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.19.3 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.19.3 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.19.3 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.19.3 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 42f369ca8 src/main/java/net/minecraft/server/level/ServerLevel.java:530、533、
 * src/main/java/net/minecraft/server/MinecraftServer.java:478-519、
 * Paper-Server HEAD 42f369ca8 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.19.4
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.19.4 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.19.4 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.19.4 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.19.4 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD d24de6212 src/main/java/net/minecraft/server/level/ServerLevel.java:423、426、
 * src/main/java/net/minecraft/server/MinecraftServer.java:481-522、
 * Paper-Server HEAD d24de6212 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.20
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.20 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.20 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.20 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.20 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 83ffe88a0 src/main/java/net/minecraft/server/level/ServerLevel.java:650、653、
 * src/main/java/net/minecraft/server/MinecraftServer.java:479-520、
 * Paper-Server HEAD 83ffe88a0 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.20.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.20.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.20.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.20.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.20.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 72ea7217f src/main/java/net/minecraft/server/level/ServerLevel.java:650、653、
 * src/main/java/net/minecraft/server/MinecraftServer.java:478-519、
 * Paper-Server HEAD 72ea7217f src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.20.2
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.20.2 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.20.2 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.20.2 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.20.2 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 5fcded562 src/main/java/net/minecraft/server/level/ServerLevel.java:574、577、
 * src/main/java/net/minecraft/server/MinecraftServer.java:470-511、
 * Paper-Server HEAD 5fcded562 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.20.4
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.20.4 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.20.4 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.20.4 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.20.4 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 2a3a710ac src/main/java/net/minecraft/server/level/ServerLevel.java:695、698、
 * src/main/java/net/minecraft/server/MinecraftServer.java:477-518、
 * Paper-Server HEAD 2a3a710ac src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.20.5
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.20.5 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.20.5 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.20.5 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.20.5 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 0d7eef2d7 src/main/java/net/minecraft/server/level/ServerLevel.java:700、703、
 * src/main/java/net/minecraft/server/MinecraftServer.java:488-529、
 * Paper-Server HEAD 0d7eef2d7 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.20.6
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.20.6 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.20.6 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.20.6 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.20.6 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 17a604cf7 src/main/java/net/minecraft/server/level/ServerLevel.java:700、703、
 * src/main/java/net/minecraft/server/MinecraftServer.java:484-525、
 * Paper-Server HEAD 17a604cf7 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.21 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.21 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.21 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD 15d8c54da src/main/java/net/minecraft/server/level/ServerLevel.java:506、509、
 * src/main/java/net/minecraft/server/MinecraftServer.java:563-604、
 * Paper-Server HEAD 15d8c54da src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21.1
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.1 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.21.1 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper 1.21.1 の試しのサーバーの世界には {@code world_nether/uid.dat} と {@code world_nether/DIM-1/uid.dat} の両方がある。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)。1.21.1 の Shifu は {@code world/DIM-1/uid.dat} を作るので、
 * Shifu で作った世界を Paper で開くと、それもついてくる。
 * 読んだ位置: Paper-Server HEAD fb9c6c209 src/main/java/net/minecraft/server/level/ServerLevel.java:506、509、
 * src/main/java/net/minecraft/server/MinecraftServer.java:562-603、
 * Paper-Server HEAD fb9c6c209 src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-22
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21.3
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.3 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.21.3 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)、そのとき {@code world/DIM-1/uid.dat} もついてくる。
 * 読んだ位置: Paper-Server HEAD 5e54507af src/main/java/net/minecraft/server/level/ServerLevel.java:600、603、
 * Paper-Server HEAD 5e54507af src/main/java/net/minecraft/server/MinecraftServer.java:577-614、621-627
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21.4
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.4 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper 1.21.4 の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)、そのとき {@code world/DIM-1/uid.dat} もついてくる。
 * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:158、161、
 * Paper paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:227-264、271-276
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21.5..1.21.8
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く
 * (確かめたのは Paper の試しのサーバーの世界)。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (MinecraftServer.loadWorld0 の「Migration of old nether folder」)、そのとき {@code world/DIM-1/uid.dat} もついてくる。
 * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:157、160、
 * Paper paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:227-264、271-276
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21.9
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.11 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (PaperWorldLoader.migrateWorldFolder の「Migration of old nether folder」)、そのとき {@code world/DIM-1/uid.dat} もついてくる。
 * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:157、159、
 * Paper HEAD 0ff899dae3 paper-server/src/main/java/io/papermc/paper/world/PaperWorldLoader.java:68-107、118-127、182-185
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21.10
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.11 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (PaperWorldLoader.migrateWorldFolder の「Migration of old nether folder」)、そのとき {@code world/DIM-1/uid.dat} もついてくる。
 * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:157、159、
 * Paper HEAD 8043efd4d0 paper-server/src/main/java/io/papermc/paper/world/PaperWorldLoader.java:68-107、118-127、182-185
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @1.21.11
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.11 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>{@code world_nether/DIM-1} の中にも同じ名前のファイルがあると、移す先で重なる。Paper はどれも世界のフォルダの直下
 * ({@code world_nether/uid.dat} など)を読み、{@code DIM-1} の中のものは読まないので、直下のものを残し、{@code DIM-1} の中の
 * ものは {@code .shifu/world-import/<日時>/world_nether/DIM-1/} へ退避する。
 * Paper は vanilla の並びの {@code world/DIM-1} を {@code world_nether/DIM-1} へ丸ごと移すことがあり
 * (PaperWorldLoader.migrateWorldFolder の「Migration of old nether folder」)、そのとき {@code world/DIM-1/uid.dat} もついてくる。
 * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:157、159、
 * Paper HEAD c5eb0790f1 paper-server/src/main/java/io/papermc/paper/world/PaperWorldLoader.java:68-107、118-127、182-185
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
// dev.shifu.launcher.WorldImport @26.1.1..
/**
 * Paper で作った世界フォルダを、起動前に Shifu(vanilla)の並びへ移す。
 * 以下の world は server.properties の level-name。
 *
 * <p>1.21.11 の Paper はネザーを {@code world_nether/DIM-1}、ジ・エンドを {@code world_the_end/DIM1} に置く。
 * Shifu はそこを読まずに {@code world/DIM-1} を新しく作るので、ネザーが作り直しになっていた。
 * {@code world/DIM-1/region} に .mca が無ければ Shifu 側にはまだ地形が無いので、退避して入れ替える
 * (一度起動しただけでは {@code data/*.dat} しかできない)。.mca があれば、どちらを使うか決めずに止める。
 * {@code world_nether} 直下の level.dat、uid.dat、paper-world.yml は、世界ごとの世界データ
 * ({@code world-data = per-world})のために {@code world/DIM-1} の下へ同じ名前で移す。
 *
 * <p>26.2 の Paper は並びが同じだが、world_gen_settings.dat を
 * {@code world/dimensions/minecraft/overworld/data/minecraft/} にしか置かない。
 * Shifu は {@code world/data/minecraft/} に無いと「Overworld settings missing」で起動できなかった。
 * 写すと起動でき、種も同じになる。
 *
 * <p>何をどこへ移したかは {@code .shifu/world-import/<日時>.properties} に、
 * 退避した Shifu 側のフォルダは {@code .shifu/world-import/<日時>/} に置く。
 */
final class WorldImport {
	private static final String RECORD_DIR = "world-import";
	private static final List<PaperDimension> PAPER_DIMENSIONS = List.of(
			new PaperDimension("_nether", "DIM-1"),
			new PaperDimension("_the_end", "DIM1"));
// WorldImport.PAPER_WORLD_FILES @1.19..
	private static final List<String> PAPER_WORLD_FILES = List.of("level.dat", "uid.dat", "paper-world.yml");
// WorldImport.PAPER_WORLD_FILES @..1.18.2
	private static final List<String> PAPER_WORLD_FILES = List.of("level.dat", "uid.dat");

	private WorldImport() {
	}

// WorldImport.apply @26.1.1..
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);

			// 持ち込んだときだけ。world-data = per-world でも、Shifu のオーバーワールドの行商人の湧きは vanilla と同じく world/data の
			// wandering_trader.dat を読み書きする(Paper はオーバーワールドの次元のフォルダ)ので、Paper の値をそこへ写して続きにする。
			if (!record.isEmpty()) {
				copyWanderingTrader(serverDir, serverDir.resolve(levelName), record);
			}
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		LauncherConfig.usePerWorldData(serverDir);
		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @..1.14
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15、1.14)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.14.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15、1.14.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.14.2
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15、1.14.2)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.14.3
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15、1.14.3)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.14.4
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15、1.14.4)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.15
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.15.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.15.2
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11、1.16.1、1.15.2)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.16.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.16.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.16.2
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.16.2)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.16.3
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.16.3)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.16.4
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.16.4)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.16.5
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.16.5)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.17
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.17)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.17.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.17.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.18
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.18)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.18.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.18.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.18.2
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.18.2)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.19
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.19)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.19.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.19.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.19.2
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.19.2)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.19.3
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.19.3)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.19.4
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.19.4)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.20
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.20)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.20.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.20.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.20.2
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.20.2)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.20.4
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.20.4)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.20.5
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.20.5)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.20.6
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.20.6)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.1
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21.1)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.3
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21.3)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.4
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21.4)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.5
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21.5)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.6
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21.6)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.7
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21.7)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.8
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11 と 1.21.8)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.apply @1.21.9..1.21.11
	/** 持ち込んだら true を返す。そのときは shifu.properties の world-data を per-world に書き換えてある。 */
	static boolean apply(Path serverDir, String minecraftVersion) throws IOException {
		String levelName = levelName(serverDir);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path recordDir = serverDir.resolve(".shifu").resolve(RECORD_DIR);
		Properties record = new Properties();
		// 1.x は DIM-1 / DIM1 の並び(確かめたのは 1.21.11)、26.x は dimensions/ の並び(確かめたのは 26.2)。
		boolean separateFolders = minecraftVersion.startsWith("1.");

		if (separateFolders) {
			moveDimensions(serverDir, levelName, recordDir.resolve(stamp), record);
		} else {
			copyWorldGenSettings(serverDir, serverDir.resolve(levelName), record);
		}

		if (record.isEmpty()) {
			return false;
		}

		Path file = recordDir.resolve(stamp + ".properties");
		Files.createDirectories(recordDir);

		try (var out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			record.store(out, (separateFolders ? "Paths Shifu moved" : "Files Shifu copied")
					+ " from Paper's world layout to the vanilla one (key = from, value = to)"
					+ "; world-data.before is world-data in shifu.properties before the import");
		}

		Log.info("imported the Paper world (recorded in %s) - world-data is now per-world",
				relative(serverDir, file));
		return true;
	}

// WorldImport.moveDimensions @26.1.1..
	private static void moveDimensions(Path serverDir, String levelName, Path backupDir, Properties record)
			throws IOException {
		Path world = serverDir.resolve(levelName);
		List<PaperDimension> found = new ArrayList<>();

		// ネザーを移したあとでジ・エンドで止まらないよう、移す前に両方を見る。
		for (PaperDimension dimension : PAPER_DIMENSIONS) {
			Path paper = serverDir.resolve(levelName + dimension.suffix()).resolve(dimension.folder());
			Path shifu = world.resolve(dimension.folder());

			if (!Files.isDirectory(paper)) {
				continue;
			}

			if (hasRegionFiles(shifu)) {
				throw new IOException(relative(serverDir, paper) + " (Paper) and " + relative(serverDir, shifu)
						+ " (Shifu) both have region files; move away the one you do not want to use");
			}

			found.add(dimension);
		}

		if (!found.isEmpty()) {
			usePerWorldData(serverDir, record);
		}

		for (PaperDimension dimension : found) {
			Path paperWorld = serverDir.resolve(levelName + dimension.suffix());
			Path shifu = world.resolve(dimension.folder());

			if (Files.exists(shifu)) {
				move(serverDir, shifu, backupDir.resolve(levelName).resolve(dimension.folder()), record);
			}

			move(serverDir, paperWorld.resolve(dimension.folder()), shifu, record);

			for (String name : PAPER_WORLD_FILES) {
				if (Files.exists(paperWorld.resolve(name))) {
					move(serverDir, paperWorld.resolve(name), shifu.resolve(name), record);
				}
			}
		}
	}

// WorldImport.moveDimensions @..1.21.11
	private static void moveDimensions(Path serverDir, String levelName, Path backupDir, Properties record)
			throws IOException {
		Path world = serverDir.resolve(levelName);
		List<PaperDimension> found = new ArrayList<>();

		// ネザーを移したあとでジ・エンドで止まらないよう、移す前に両方を見る。
		for (PaperDimension dimension : PAPER_DIMENSIONS) {
			Path paper = serverDir.resolve(levelName + dimension.suffix()).resolve(dimension.folder());
			Path shifu = world.resolve(dimension.folder());

			if (!Files.isDirectory(paper)) {
				continue;
			}

			if (hasRegionFiles(shifu)) {
				throw new IOException(relative(serverDir, paper) + " (Paper) and " + relative(serverDir, shifu)
						+ " (Shifu) both have region files; move away the one you do not want to use");
			}

			found.add(dimension);
		}

		if (!found.isEmpty()) {
			usePerWorldData(serverDir, record);
		}

		for (PaperDimension dimension : found) {
			Path paperWorld = serverDir.resolve(levelName + dimension.suffix());
			Path shifu = world.resolve(dimension.folder());

			if (Files.exists(shifu)) {
				move(serverDir, shifu, backupDir.resolve(levelName).resolve(dimension.folder()), record);
			}

			move(serverDir, paperWorld.resolve(dimension.folder()), shifu, record);

			for (String name : PAPER_WORLD_FILES) {
				if (Files.exists(paperWorld.resolve(name))) {
					// Paper の次元のフォルダの中にも同じ名前があれば、Paper が読まないそちらを退避する(この型の注記)。
					if (Files.exists(shifu.resolve(name))) {
						move(serverDir, shifu.resolve(name), backupDir.resolve(levelName + dimension.suffix())
								.resolve(dimension.folder()).resolve(name), record);
					}

					move(serverDir, paperWorld.resolve(name), shifu.resolve(name), record);
				}
			}
		}
	}

	/** 写すだけで、Paper の側は残す。 */
	private static void copyWorldGenSettings(Path serverDir, Path world, Properties record) throws IOException {
		Path shifu = world.resolve("data").resolve("minecraft").resolve("world_gen_settings.dat");
		Path paper = world.resolve("dimensions").resolve("minecraft").resolve("overworld")
				.resolve("data").resolve("minecraft").resolve("world_gen_settings.dat");

		if (Files.exists(shifu) || !Files.isRegularFile(paper)) {
			return;
		}

		Files.createDirectories(shifu.getParent());
		Files.copy(paper, shifu);
		record.setProperty(relative(serverDir, paper), relative(serverDir, shifu));
		Log.info("copied %s to %s", relative(serverDir, paper), relative(serverDir, shifu));
	}

// WorldImport.copyWanderingTrader @26.1.1
	/**
	 * Paper のオーバーワールドの wandering_trader.dat を world/data/minecraft/ へ写す。写すだけで、Paper の側は残す。
	 * (読んだ位置(Paper 26.1.1): paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:362、
	 * new WanderingTraderSpawner(savedDataStorage) の savedDataStorage は次元のフォルダの data)
	 */
	private static void copyWanderingTrader(Path serverDir, Path world, Properties record) throws IOException {
		Path shifu = world.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");
		Path paper = world.resolve("dimensions").resolve("minecraft").resolve("overworld")
				.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");

		if (Files.exists(shifu) || !Files.isRegularFile(paper)) {
			return;
		}

		Files.createDirectories(shifu.getParent());
		Files.copy(paper, shifu);
		record.setProperty(relative(serverDir, paper), relative(serverDir, shifu));
		Log.info("copied %s to %s", relative(serverDir, paper), relative(serverDir, shifu));
	}

// WorldImport.copyWanderingTrader @26.1.2
	/**
	 * Paper のオーバーワールドの wandering_trader.dat を world/data/minecraft/ へ写す。写すだけで、Paper の側は残す。
	 * (読んだ位置(Paper 26.1.2): paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:361、
	 * new WanderingTraderSpawner(savedDataStorage) の savedDataStorage は次元のフォルダの data)
	 */
	private static void copyWanderingTrader(Path serverDir, Path world, Properties record) throws IOException {
		Path shifu = world.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");
		Path paper = world.resolve("dimensions").resolve("minecraft").resolve("overworld")
				.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");

		if (Files.exists(shifu) || !Files.isRegularFile(paper)) {
			return;
		}

		Files.createDirectories(shifu.getParent());
		Files.copy(paper, shifu);
		record.setProperty(relative(serverDir, paper), relative(serverDir, shifu));
		Log.info("copied %s to %s", relative(serverDir, paper), relative(serverDir, shifu));
	}

// WorldImport.copyWanderingTrader @26.2
	/**
	 * Paper のオーバーワールドの wandering_trader.dat を world/data/minecraft/ へ写す。写すだけで、Paper の側は残す。
	 * (読んだ位置(Paper 26.2): paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:336、
	 * new WanderingTraderSpawner(savedDataStorage) の savedDataStorage は次元のフォルダの data)
	 */
	private static void copyWanderingTrader(Path serverDir, Path world, Properties record) throws IOException {
		Path shifu = world.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");
		Path paper = world.resolve("dimensions").resolve("minecraft").resolve("overworld")
				.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");

		if (Files.exists(shifu) || !Files.isRegularFile(paper)) {
			return;
		}

		Files.createDirectories(shifu.getParent());
		Files.copy(paper, shifu);
		record.setProperty(relative(serverDir, paper), relative(serverDir, shifu));
		Log.info("copied %s to %s", relative(serverDir, paper), relative(serverDir, shifu));
	}

// WorldImport.copyWanderingTrader @26.3..
	/**
	 * Paper のオーバーワールドの wandering_trader.dat を world/data/minecraft/ へ写す。写すだけで、Paper の側は残す。
	 * (読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:337、
	 * new WanderingTraderSpawner(savedDataStorage) の savedDataStorage は次元のフォルダの data)
	 */
	private static void copyWanderingTrader(Path serverDir, Path world, Properties record) throws IOException {
		Path shifu = world.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");
		Path paper = world.resolve("dimensions").resolve("minecraft").resolve("overworld")
				.resolve("data").resolve("minecraft").resolve("wandering_trader.dat");

		if (Files.exists(shifu) || !Files.isRegularFile(paper)) {
			return;
		}

		Files.createDirectories(shifu.getParent());
		Files.copy(paper, shifu);
		record.setProperty(relative(serverDir, paper), relative(serverDir, shifu));
		Log.info("copied %s to %s", relative(serverDir, paper), relative(serverDir, shifu));
	}

	/**
	 * world-data を per-world に書き換え、書き換える前の値を記録の world-data.before に残す(キーが無かったときは空)。
	 * 移す前・写す前に呼ぶ。移したあとで書き換えに失敗すると、次の起動では移すものが無いので、
	 * 移したフォルダのまま world-data = vanilla で起動してしまう。
	 */
	private static void usePerWorldData(Path serverDir, Properties record) throws IOException {
		String before = LauncherConfig.usePerWorldData(serverDir);
		record.setProperty("world-data.before", before == null ? "" : before);
	}

	private static void move(Path serverDir, Path from, Path to, Properties record) throws IOException {
		Files.createDirectories(to.getParent());
		Files.move(from, to);
		record.setProperty(relative(serverDir, from), relative(serverDir, to));
		Log.info("moved %s to %s", relative(serverDir, from), relative(serverDir, to));
	}

	private static boolean hasRegionFiles(Path dimension) throws IOException {
		Path region = dimension.resolve("region");

		if (!Files.isDirectory(region)) {
			return false;
		}

		try (DirectoryStream<Path> files = Files.newDirectoryStream(region, "*.mca")) {
			return files.iterator().hasNext();
		}
	}

	/**
	 * vanilla と同じく、UTF-8 で読めなければ ISO-8859-1 で読み直す。無ければ world。
	 * (読んだ位置: 1.21.11 と 26.2 の net/minecraft/server/dedicated/Settings#loadFromFile と
	 * DedicatedServerProperties の levelName)
	 */
	private static String levelName(Path serverDir) throws IOException {
		Path file = serverDir.resolve("server.properties");
		Properties properties = new Properties();

		if (Files.isRegularFile(file)) {
			try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				properties.load(in);
			} catch (CharacterCodingException e) {
				try (var in = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
					properties.load(in);
				}
			}
		}

		return properties.getProperty("level-name", "world");
	}

	private static String relative(Path serverDir, Path file) {
		return serverDir.relativize(file).toString().replace('\\', '/');
	}

	/** Paper が {@code <level-name><suffix>/<folder>} に置く世界。 */
	private record PaperDimension(String suffix, String folder) {
	}
}
