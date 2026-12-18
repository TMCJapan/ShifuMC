// CreatedWorldLayout.java @1.16.1..1.21.11
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

// @1.18.2..1.21.11
import com.mojang.logging.LogUtils;
// @1.21.3..1.21.11
import java.io.DataOutputStream;
// @end
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
// @1.16.5..1.21.11
import java.nio.file.LinkOption;
// @end
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
// @1.21.3..1.21.11
import java.util.UUID;
// @1.16.1..1.20.6
import java.util.Locale;
// @1.19.3..1.21.11
import net.minecraft.core.registries.Registries;
// @1.21.11
import net.minecraft.resources.Identifier;
// @1.16.1..1.19.2
import net.minecraft.core.Registry;
// @end
import net.minecraft.resources.ResourceKey;
// @1.16.1..1.21.10
import net.minecraft.resources.ResourceLocation;
// @end
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelStorageSource;
// @1.16.1..1.18.1
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
// @1.16.5..1.21.11
import org.bukkit.NamespacedKey;
// @1.21.3..1.21.11
import org.bukkit.craftbukkit.util.WorldUUID;
// @1.18.2..1.21.11
import org.slf4j.Logger;
// @end

// dev.shifu.event.CreatedWorldLayout @1.16.1
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.16.1 の Paper に paper-world.yml は無い)。
 * 1.16.1 の vanilla は実体をチャンクと同じ region のファイルに書き、entities のフォルダを作らない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まる。1.16.1 の createWorld の鍵は名前から作る(minecraft: と、名前を小文字にしたもの)ので、同じ名前の世界の
 * 前の置き場はいつも同じ所にある。1.16.5 以降のように違う鍵の前の置き場を探して止めることはしない。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel-worlds.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。1.16.1 の Paper に CraftWorldInfo は無く、前の Shifu は {@code <名前>/uid.dat} を作らなかった。
 * 前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.16.1):
 * Paper-Server HEAD ebb4d167c src/main/java/org/bukkit/craftbukkit/CraftServer.java:1070-1090(actualDimension)、
 * 1142(次元の鍵)、
 * Paper-Server HEAD ebb4d167c src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:229-232、234-244。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 6e52570):
 * net/minecraft/server/level/ChunkMap.java:131(region)、151(poi)、net/minecraft/server/level/ServerChunkCache.java:82(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.16.2
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.16.2 の Paper に paper-world.yml は無い)。
 * 1.16.2 の vanilla は実体をチャンクと同じ region のファイルに書き、entities のフォルダを作らない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まる。1.16.2 の createWorld の鍵は名前から作る(minecraft: と、名前を小文字にしたもの)ので、同じ名前の世界の
 * 前の置き場はいつも同じ所にある。1.16.5 以降のように違う鍵の前の置き場を探して止めることはしない。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel-worlds.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。1.16.2 の Paper に CraftWorldInfo は無く、前の Shifu は {@code <名前>/uid.dat} を作らなかった。
 * 前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.16.2):
 * Paper-Server HEAD ded1d9161 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1076-1096(actualDimension)、
 * 1143(次元の鍵)、
 * Paper-Server HEAD ded1d9161 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:254-257、259-269。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 934fd11):
 * net/minecraft/server/level/ChunkMap.java:131(region)、151(poi)、net/minecraft/server/level/ServerChunkCache.java:82(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.16.3
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.16.3 の Paper に paper-world.yml は無い)。
 * 1.16.3 の vanilla は実体をチャンクと同じ region のファイルに書き、entities のフォルダを作らない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まる。1.16.3 の createWorld の鍵は名前から作る(minecraft: と、名前を小文字にしたもの)ので、同じ名前の世界の
 * 前の置き場はいつも同じ所にある。1.16.5 以降のように違う鍵の前の置き場を探して止めることはしない。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel-worlds.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。1.16.3 の Paper に CraftWorldInfo は無く、前の Shifu は {@code <名前>/uid.dat} を作らなかった。
 * 前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.16.3):
 * Paper-Server HEAD ea3fd8a86 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1078-1098(actualDimension)、
 * 1145(次元の鍵)、
 * Paper-Server HEAD ea3fd8a86 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:254-257、259-269。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 59d891a):
 * net/minecraft/server/level/ChunkMap.java:131(region)、151(poi)、net/minecraft/server/level/ServerChunkCache.java:82(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.16.4
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.16.4 の Paper に paper-world.yml は無い)。
 * 1.16.4 の vanilla は実体をチャンクと同じ region のファイルに書き、entities のフォルダを作らない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まる。1.16.4 の createWorld の鍵は名前から作る(minecraft: と、名前を小文字にしたもの)ので、同じ名前の世界の
 * 前の置き場はいつも同じ所にある。1.16.5 以降のように違う鍵の前の置き場を探して止めることはしない。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel-worlds.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。1.16.4 の Paper に CraftWorldInfo は無く、前の Shifu は {@code <名前>/uid.dat} を作らなかった。
 * 前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.16.4):
 * Paper-Server HEAD 2b4f9f7b6 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1083-1103(actualDimension)、
 * 1150(次元の鍵)、
 * Paper-Server HEAD 2b4f9f7b6 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:254-257、259-269。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 757e1e7):
 * net/minecraft/server/level/ChunkMap.java:131(region)、151(poi)、net/minecraft/server/level/ServerChunkCache.java:82(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.16.5
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.16.5 の Paper に paper-world.yml は無い)。
 * 1.16.5 の vanilla は実体をチャンクと同じ region のファイルに書き、entities のフォルダを作らない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel-worlds.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。1.16.5 の Paper に CraftWorldInfo は無く、前の Shifu は {@code <名前>/uid.dat} を作らなかった。
 * 前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.16.5):
 * Paper-Server HEAD ce62a217e src/main/java/org/bukkit/craftbukkit/CraftServer.java:1106-1126(actualDimension)、
 * 1174-1182(次元の鍵)、
 * Paper-Server HEAD ce62a217e src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:227-237、267-268。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 53c718f):
 * net/minecraft/server/level/ChunkMap.java:131(region)、151(poi)、net/minecraft/server/level/ServerChunkCache.java:82(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.17
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.17 の Paper に paper-world.yml は無い)。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。1.17 の Paper に CraftWorldInfo は無く、前の Shifu は {@code <名前>/uid.dat} を作らなかった。
 * 前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.17):
 * Paper-Server HEAD ffe6e3ce7 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1098-1118(actualDimension)、
 * 1166-1174(次元の鍵)、
 * Paper-Server HEAD ffe6e3ce7 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:303-313、343-344。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 3a5901a):
 * net/minecraft/server/level/ChunkMap.java:139(region)、158(poi)、net/minecraft/server/level/ServerLevel.java:199(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:87(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.17.1
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.17.1 の Paper に paper-world.yml は無い)。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.17.1):
 * Paper-Server HEAD 267054901 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1154-1174(actualDimension)、
 * 1234-1242(次元の鍵)、
 * Paper-Server HEAD 267054901 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:311-321、357-358。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 6e6019f):
 * net/minecraft/server/level/ChunkMap.java:139(region)、159(poi)、net/minecraft/server/level/ServerLevel.java:199(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:87(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.18
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.18 の Paper に paper-world.yml は無い)。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.18):
 * Paper-Server HEAD 62e1ced1b src/main/java/org/bukkit/craftbukkit/CraftServer.java:1161-1181(actualDimension)、
 * 1239-1247(次元の鍵)、
 * Paper-Server HEAD 62e1ced1b src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:285-295、325-326。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 10df11b):
 * net/minecraft/server/level/ChunkMap.java:146(region)、166(poi)、net/minecraft/server/level/ServerLevel.java:206(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:89(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.18.1
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.18.1 の Paper に paper-world.yml は無い)。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.18.1):
 * Paper-Server HEAD 6ea5bcff5 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1164-1184(actualDimension)、
 * 1242-1250(次元の鍵)、
 * Paper-Server HEAD 6ea5bcff5 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:289-299、329-330。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 84fbdfb):
 * net/minecraft/server/level/ChunkMap.java:146(region)、166(poi)、net/minecraft/server/level/ServerLevel.java:209(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:89(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.18.2
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat は前も今も {@code <名前>/} にあるので移さない(1.18.2 の Paper に paper-world.yml は無い)。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.18.2):
 * Paper-Server HEAD 9c28dabcf src/main/java/org/bukkit/craftbukkit/CraftServer.java:1169-1189(actualDimension)、
 * 1243-1251(次元の鍵)、
 * Paper-Server HEAD 9c28dabcf src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:317-327、357-358。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java bed1f08):
 * net/minecraft/server/level/ChunkMap.java:151(region)、171(poi)、net/minecraft/server/level/ServerLevel.java:212(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:86(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.19
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.19):
 * Paper-Server HEAD bb5013d4e src/main/java/org/bukkit/craftbukkit/CraftServer.java:1171-1191(actualDimension)、
 * 1227-1235(次元の鍵)、
 * Paper-Server HEAD bb5013d4e src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:326-336、413-414。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 7f78e7a):
 * net/minecraft/server/level/ChunkMap.java:155(region)、185(poi)、net/minecraft/server/level/ServerLevel.java:213(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:87(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.19.1
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.19.1):
 * Paper-Server HEAD 9e796c70a src/main/java/org/bukkit/craftbukkit/CraftServer.java:1171-1191(actualDimension)、
 * 1227-1235(次元の鍵)、
 * Paper-Server HEAD 9e796c70a src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:326-336、413-414。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java b7c35bc):
 * net/minecraft/server/level/ChunkMap.java:156(region)、186(poi)、net/minecraft/server/level/ServerLevel.java:214(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:87(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.19.2
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.19.2):
 * Paper-Server HEAD 4d7b9a645 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1178-1198(actualDimension)、
 * 1234-1242(次元の鍵)、
 * Paper-Server HEAD 4d7b9a645 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:326-336、413-414。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java dbb10fb):
 * net/minecraft/server/level/ChunkMap.java:156(region)、186(poi)、net/minecraft/server/level/ServerLevel.java:214(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:87(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.19.3
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.19.3):
 * Paper-Server HEAD 42f369ca8 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1174-1194(actualDimension)、
 * 1244-1252(次元の鍵)、
 * Paper-Server HEAD 42f369ca8 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:342-352、429-430。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java ab30d06):
 * net/minecraft/server/level/ChunkMap.java:159(region)、188(poi)、net/minecraft/server/level/ServerLevel.java:217(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:88(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.19.4
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.19.4):
 * Paper-Server HEAD d24de6212 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1188-1208(actualDimension)、
 * 1258-1266(次元の鍵)、
 * Paper-Server HEAD d24de6212 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:341-351、428-429。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 184992ea):
 * net/minecraft/server/level/ChunkMap.java:162(region)、191(poi)、net/minecraft/server/level/ServerLevel.java:225(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:88(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.20
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.20):
 * Paper-Server HEAD 83ffe88a0 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1188-1208(actualDimension)、
 * 1259-1267(次元の鍵)、
 * Paper-Server HEAD 83ffe88a0 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:439-451、527-528。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 1879f27):
 * net/minecraft/server/level/ChunkMap.java:161(region)、190(poi)、net/minecraft/server/level/ServerLevel.java:230(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:88(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.20.1
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.20.1):
 * Paper-Server HEAD 72ea7217f src/main/java/org/bukkit/craftbukkit/CraftServer.java:1258-1278(actualDimension)、
 * 1329-1337(次元の鍵)、
 * Paper-Server HEAD 72ea7217f src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:439-451、527-528。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 009ddb7):
 * net/minecraft/server/level/ChunkMap.java:161(region)、190(poi)、net/minecraft/server/level/ServerLevel.java:230(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:88(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.20.2
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.20.2):
 * Paper-Server HEAD 5fcded562 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1262-1282(actualDimension)、
 * 1333-1341(次元の鍵)、
 * Paper-Server HEAD 5fcded562 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:465-477、557-558。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java f0efda1):
 * net/minecraft/server/level/ChunkMap.java:154(region)、183(poi)、net/minecraft/server/level/ServerLevel.java:230(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:88(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.20.4
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.20.4):
 * Paper-Server HEAD 2a3a710ac src/main/java/org/bukkit/craftbukkit/CraftServer.java:1275-1295(actualDimension)、
 * 1383-1391(次元の鍵)、
 * Paper-Server HEAD 2a3a710ac src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:453-465、565-566。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 6154b96):
 * net/minecraft/server/level/ChunkMap.java:154(region)、183(poi)、net/minecraft/server/level/ServerLevel.java:232(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:86(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.20.5
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.20.5):
 * Paper-Server HEAD 0d7eef2d7 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1276-1296(actualDimension)、
 * 1386-1394(次元の鍵)、
 * Paper-Server HEAD 0d7eef2d7 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:442-454、566-567。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 0aff186):
 * net/minecraft/server/level/ChunkMap.java:160(region)、192(poi)、net/minecraft/server/level/ServerLevel.java:242(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:84(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.20.6
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.20.6):
 * Paper-Server HEAD 17a604cf7 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1286-1306(actualDimension)、
 * 1391-1399(次元の鍵)、
 * Paper-Server HEAD 17a604cf7 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:442-454、566-567。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 194efd5):
 * net/minecraft/server/level/ChunkMap.java:160(region)、192(poi)、net/minecraft/server/level/ServerLevel.java:242(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:84(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.21):
 * Paper-Server HEAD 15d8c54da src/main/java/org/bukkit/craftbukkit/CraftServer.java:1302-1322(actualDimension)、
 * 1407-1415(次元の鍵)、
 * Paper-Server HEAD 15d8c54da src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:442-454、566-567。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java b7d5bce):
 * net/minecraft/server/level/ChunkMap.java:161(region)、192-193(poi)、net/minecraft/server/level/ServerLevel.java:243(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:85(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.1
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat と paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を、前の置き場の uid.dat から読んでいた
 * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。今は Paper と同じく {@code <名前>/uid.dat} を読む
 * (ShifuBootstrap.worldUuid)ので、移すときに前の置き場の uid.dat を {@code <名前>/uid.dat} へ移し(あれば置き換える)、
 * World.getUID() を前と同じにする。{@code <名前>/uid.dat} は CraftWorldInfo が createWorld で読み、無ければ作るので、前に開いた
 * 世界には必ずある。前の置き場の uid.dat は、移すものと同じ名前があるかを見るときに数えない。
 *
 * <p>読んだ位置(Paper 1.21.1):
 * Paper-Server HEAD fb9c6c209 src/main/java/org/bukkit/craftbukkit/CraftServer.java:1304-1324(actualDimension)、
 * 1409-1417(次元の鍵)、
 * Paper-Server HEAD fb9c6c209 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:442-454、566-567。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java 4fab464):
 * net/minecraft/server/level/ChunkMap.java:161(region)、192-193(poi)、net/minecraft/server/level/ServerLevel.java:243(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:85(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.3
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.3):
 * Paper-Server HEAD 5e54507af src/main/java/org/bukkit/craftbukkit/CraftServer.java:1318-1338(actualDimension)、
 * 1423-1431(次元の鍵)、
 * Paper-Server HEAD 5e54507af src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:442-454、566-567。
 * vanilla が次元のフォルダの下に作るもの(vanilla-src/minecraft/java b9772da):
 * net/minecraft/server/level/ChunkMap.java:165(region)、194-195(poi)、net/minecraft/server/level/ServerLevel.java:236(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:94(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.4
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.4):
 * Paper HEAD 12d8fe0beb paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1321-1333(actualDimension)、
 * 1430-1438(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java 564c867):
 * net/minecraft/server/level/ChunkMap.java:165(region)、194-195(poi)、net/minecraft/server/level/ServerLevel.java:237(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:94(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.5
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.5):
 * Paper HEAD 39203a65e0 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1289-1301(actualDimension)、
 * 1398-1406(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java 30c5551):
 * net/minecraft/server/level/ChunkMap.java:170(region)、200-201(poi)、net/minecraft/server/level/ServerLevel.java:233(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:98(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.6
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.6):
 * Paper HEAD 4d854e66b8 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1261-1273(actualDimension)、
 * 1370-1378(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java 1fa445f):
 * net/minecraft/server/level/ChunkMap.java:170(region)、200-201(poi)、net/minecraft/server/level/ServerLevel.java:236(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:98(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.7
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.7):
 * Paper HEAD e792779dd8 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1261-1273(actualDimension)、
 * 1370-1378(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java bf87d7d):
 * net/minecraft/server/level/ChunkMap.java:170(region)、200-201(poi)、net/minecraft/server/level/ServerLevel.java:236(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:98(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.8
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.8):
 * Paper HEAD 29c8822d90 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1264-1276(actualDimension)、
 * 1373-1381(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java 8041d97):
 * net/minecraft/server/level/ChunkMap.java:170(region)、200-201(poi)、net/minecraft/server/level/ServerLevel.java:236(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:98(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.9
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.9):
 * Paper HEAD 0ff899dae3 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1209-1221(actualDimension)、
 * 1279-1287(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java 72cc240):
 * net/minecraft/server/level/ChunkMap.java:167(region)、196-197(poi)、net/minecraft/server/level/ServerLevel.java:242(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:97(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.10
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.10):
 * Paper HEAD 8043efd4d0 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1208-1220(actualDimension)、
 * 1278-1286(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java e1fb6e8):
 * net/minecraft/server/level/ChunkMap.java:167(region)、196-197(poi)、net/minecraft/server/level/ServerLevel.java:242(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:97(data)。
 */
// dev.shifu.event.CreatedWorldLayout @1.21.11
/**
 * createWorld の世界を、前の Shifu の置き場から Paper の置き場へ移す。
 *
 * <p>Paper は createWorld の世界の region、entities、poi、data を、WorldCreator.environment() で決まるフォルダに置く。
 * NORMAL は {@code <名前>/}、NETHER は {@code <名前>/DIM-1}、THE_END は {@code <名前>/DIM1}。
 * 前の Shifu は vanilla の DimensionType.getStorageFolder で次元の鍵から決めていたので、{@code <名前>/dimensions/minecraft/<鍵>} に
 * 置いていた。置き場は patches/wire/net-minecraft-world-level-storage-LevelStorageSource-cwlayout.rules で Paper に合わせた。
 * level.dat、uid.dat、paper-world.yml は前も今も {@code <名前>/} にあるので移さない。
 *
 * <p>前の置き場があれば、中身を全部 Paper の置き場へ同じ名前で移し、空になったフォルダを消す。
 * Paper の置き場に世界のデータ(region、entities、poi、data のどれか)か、移すものと同じ名前があれば、何も移さずに
 * 理由をログに出し、例外で createWorld を止める。どちらかを黙って使うことも、地形を作り直すこともしない。
 *
 * <p>前の置き場は鍵で決まるので、前と違う鍵で createWorld すると、今の鍵の前の置き場が見つからない。そのまま開くと
 * Paper の置き場に地形を作り直す。今の鍵の前の置き場が無く、{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
 * Paper の置き場が空なら、別の鍵で作った前の Shifu の世界とみなし、何も移さずに理由をログに出して止める。
 * Paper の createWorld の世界は {@code dimensions} を使わない(置き場は {@code <名前>/}、{@code DIM-1}、{@code DIM1} のどれか)。
 *
 * <p>前の Shifu は createWorld の世界の UUID を uid.dat と次元の id から導いていた(ShifuBootstrap.dimensionUuid)。
 * 今は Paper と同じく uid.dat の値を使う(ShifuBootstrap.worldUuid)ので、移すときに導いていた UUID を uid.dat に書き、
 * World.getUID() を前と同じにする。
 *
 * <p>読んだ位置(Paper 1.21.11):
 * Paper HEAD c5eb0790f1 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:1208-1220(actualDimension)、
 * 1278-1286(次元の鍵)、
 * Paper paper-server/patches/sources/net/minecraft/world/level/storage/LevelStorageSource.java.patch:39-51、73-75。
 * vanilla が次元のフォルダの下に作るもの(Paper paper-server/src/minecraft/java f546a19):
 * net/minecraft/server/level/ChunkMap.java:172(region)、202-203(poi)、net/minecraft/server/level/ServerLevel.java:248(entities)、
 * net/minecraft/server/level/ServerChunkCache.java:95(data)。
 */
public final class CreatedWorldLayout {
// CreatedWorldLayout.LOGGER @1.18.2..1.21.11
    private static final Logger LOGGER = LogUtils.getLogger();
// CreatedWorldLayout.LOGGER @1.16.1..1.18.1
    private static final Logger LOGGER = LogManager.getLogger();

// CreatedWorldLayout.WORLD_FOLDERS @1.17..1.21.11
    /** Paper の置き場にこのどれかがあれば、Paper の形の世界があるとみなす。 */
    private static final List<String> WORLD_FOLDERS = List.of("region", "entities", "poi", "data");

// CreatedWorldLayout.WORLD_FOLDERS @1.16.1..1.16.5
    /** Paper の置き場にこのどれかがあれば、Paper の形の世界があるとみなす。 */
    private static final List<String> WORLD_FOLDERS = List.of("region", "poi", "data");

    private CreatedWorldLayout() {
    }

// CreatedWorldLayout.moveOldLayout @1.21.3..1.21.11
    /**
     * CraftServer.createWorld が、validateAndCreateAccess で世界のフォルダの session.lock を取ったすぐあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelDirectory.path();
        final Path from = DimensionType.getStorageFolder(dimension, root);
        final Path to = access.getDimensionPath(dimension);

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                access.safeClose();
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                access.safeClose();
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to, dimension);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            access.safeClose();
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            access.safeClose();
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.20.4..1.21.1
    /**
     * CraftServer.createWorld が、validateAndCreateAccess で世界のフォルダの session.lock を取ったすぐあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelDirectory.path();
        final Path from = DimensionType.getStorageFolder(dimension, root);
        final Path to = access.getDimensionPath(dimension);

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                access.safeClose();
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                access.safeClose();
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            access.safeClose();
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            access.safeClose();
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.19..1.19.4
    /**
     * CraftServer.createWorld が、createAccess で世界のフォルダの session.lock を取ったすぐあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelDirectory.path();
        final Path from = DimensionType.getStorageFolder(dimension, root);
        final Path to = access.getDimensionPath(dimension);

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                close(access);
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                close(access);
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            close(access);
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            close(access);
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.20..1.20.2
    /**
     * CraftServer.createWorld が、validateAndCreateAccess で世界のフォルダの session.lock を取ったすぐあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelDirectory.path();
        final Path from = DimensionType.getStorageFolder(dimension, root);
        final Path to = access.getDimensionPath(dimension);

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                close(access);
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                close(access);
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            close(access);
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            close(access);
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.18..1.18.2
    /**
     * CraftServer.createWorld が、createAccess で世界のフォルダの session.lock を取ったすぐあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelPath;
        final Path from = DimensionType.getStorageFolder(dimension, root);
        final Path to = access.getDimensionPath(dimension);

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                close(access);
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                close(access);
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            close(access);
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            close(access);
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.16.5
    /**
     * CraftServer.createWorld が、c(Paper が足した 2 引数の版)で世界のフォルダの session.lock を取り、
     * convertFromRegionFormatIfNeeded を呼んだあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelPath;
        // 1.16.5 の DimensionType.getStorageFolder と LevelStorageAccess.getDimensionPath は File を返す
        final Path from = DimensionType.getStorageFolder(dimension, root.toFile()).toPath();
        final Path to = access.getDimensionPath(dimension).toPath();

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                close(access);
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                close(access);
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            close(access);
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            close(access);
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.17
    /**
     * CraftServer.createWorld が、c(1.17.1 からの createAccess)で世界のフォルダの session.lock を取り、
     * convertFromRegionFormatIfNeeded を呼んだあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelPath;
        // 1.17 の DimensionType.getStorageFolder と LevelStorageAccess.getDimensionPath は File を返す
        final Path from = DimensionType.getStorageFolder(dimension, root.toFile()).toPath();
        final Path to = access.getDimensionPath(dimension).toPath();

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                close(access);
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                close(access);
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            close(access);
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            close(access);
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.17.1
    /**
     * CraftServer.createWorld が、createAccess で世界のフォルダの session.lock を取り、
     * convertFromRegionFormatIfNeeded を呼んだあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name,
                                     final NamespacedKey key, final String levelName) {
        final ResourceKey<Level> dimension = dimension(name, key, levelName);
        final Path root = access.levelPath;
        // 1.17.1 の DimensionType.getStorageFolder と LevelStorageAccess.getDimensionPath は File を返す
        final Path from = DimensionType.getStorageFolder(dimension, root.toFile()).toPath();
        final Path to = access.getDimensionPath(dimension).toPath();

        if (from.equals(to) || !Files.isDirectory(from)) {
            try {
                refuseOtherKey(name, root, from, to);
            } catch (final IOException exception) {
                LOGGER.error("Could not look for Shifu's old layout of world {} in {}", name, root.resolve("dimensions"), exception);
                close(access);
                throw new UncheckedIOException("Could not look for Shifu's old layout of world " + name + " in " + root.resolve("dimensions"), exception);
            } catch (final RuntimeException exception) {
                close(access);
                throw exception;
            }

            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            close(access);
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            close(access);
            throw exception;
        }
    }

// CreatedWorldLayout.moveOldLayout @1.16.1..1.16.4
    /**
     * CraftServer.createWorld が、c(Paper が足した 2 引数の版)で世界のフォルダの session.lock を取り、
     * convertFromRegionFormatIfNeeded を呼んだあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name) {
        final ResourceKey<Level> dimension = dimension(name);
        final Path root = access.levelPath;
        // DimensionType.getStorageFolder と LevelStorageAccess.getDimensionPath は File を返す
        final Path from = DimensionType.getStorageFolder(dimension, root.toFile()).toPath();
        final Path to = access.getDimensionPath(dimension).toPath();

        if (from.equals(to) || !Files.isDirectory(from)) {
            return;
        }

        try {
            move(name, root, from, to);
        } catch (final IOException exception) {
            LOGGER.error("Could not move world {} from {} to {}", name, from, to, exception);
            close(access);
            throw new UncheckedIOException("Could not move world " + name + " from " + from + " to " + to, exception);
        } catch (final RuntimeException exception) {
            close(access);
            throw exception;
        }
    }

// CreatedWorldLayout.dimension @1.21.11
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1278-1286)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1407-1415)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.1
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1409-1417)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.3
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1423-1431)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.4
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1430-1438)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.5
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1398-1406)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.6..1.21.7
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1370-1378)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.8
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1373-1381)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.9
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1279-1287)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.21.10
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1278-1286)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(key.namespace(), key.value()));
    }

// CreatedWorldLayout.dimension @1.20.6
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1391-1399)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ROOT), key.getKey().toLowerCase(Locale.ROOT)));
    }

// CreatedWorldLayout.dimension @1.19.3
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1244-1252)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.19.4
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1258-1266)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.20
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1259-1267)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.20.1
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1329-1337)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.20.2
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1333-1341)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.20.4
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1383-1391)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.20.5
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1386-1394)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registries.DIMENSION,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.16.5
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1174-1182)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registry.DIMENSION_REGISTRY,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.17
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1166-1174)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registry.DIMENSION_REGISTRY,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.17.1,1.19.2
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1234-1242)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registry.DIMENSION_REGISTRY,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.18
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1239-1247)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registry.DIMENSION_REGISTRY,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.18.1
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1242-1250)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registry.DIMENSION_REGISTRY,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.18.2
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1243-1251)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registry.DIMENSION_REGISTRY,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.19..1.19.1
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1227-1235)。 */
    private static ResourceKey<Level> dimension(final String name, final NamespacedKey key, final String levelName) {
        if (name.equals(levelName + "_nether")) {
            return Level.NETHER;
        }

        if (name.equals(levelName + "_the_end")) {
            return Level.END;
        }

        return ResourceKey.create(Registry.DIMENSION_REGISTRY,
                new ResourceLocation(key.getNamespace().toLowerCase(Locale.ENGLISH), key.getKey().toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.16.1
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1142)。 */
    private static ResourceKey<Level> dimension(final String name) {
        return ResourceKey.create(Registry.DIMENSION_REGISTRY, new ResourceLocation(name.toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.16.2
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1143)。 */
    private static ResourceKey<Level> dimension(final String name) {
        return ResourceKey.create(Registry.DIMENSION_REGISTRY, new ResourceLocation(name.toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.16.3
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1145)。 */
    private static ResourceKey<Level> dimension(final String name) {
        return ResourceKey.create(Registry.DIMENSION_REGISTRY, new ResourceLocation(name.toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.dimension @1.16.4
    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1150)。 */
    private static ResourceKey<Level> dimension(final String name) {
        return ResourceKey.create(Registry.DIMENSION_REGISTRY, new ResourceLocation(name.toLowerCase(Locale.ENGLISH)));
    }

// CreatedWorldLayout.move @1.21.3..1.21.11
    private static void move(final String name, final Path root, final Path from, final Path to, final ResourceKey<Level> dimension)
            throws IOException {
        final List<Path> entries = new ArrayList<>();

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(from)) {
            for (final Path entry : stream) {
                entries.add(entry);
            }
        }

        final List<String> clash = new ArrayList<>();

        for (final String folder : WORLD_FOLDERS) {
            if (Files.exists(to.resolve(folder))) {
                clash.add(folder);
            }
        }

        for (final Path entry : entries) {
            final String file = entry.getFileName().toString();

            if (!clash.contains(file) && Files.exists(to.resolve(file))) {
                clash.add(file);
            }
        }

        if (!clash.isEmpty()) {
            final String message = "World " + name + ": " + from + " (Shifu's old layout) and " + to + " (Paper's layout) both have "
                    + String.join(", ", clash) + "; move away the one you do not want to use";
            LOGGER.error(message);
            throw new IllegalStateException(message);
        }

        LOGGER.info("Moving world {} from Shifu's old layout {} to Paper's layout {}", name, from, to);
        keepUuid(name, root, dimension);
        Files.createDirectories(to);

        for (final Path entry : entries) {
            final Path target = to.resolve(entry.getFileName().toString());
            Files.move(entry, target);
            LOGGER.info("Moved {} to {}", entry, target);
        }

        for (Path folder = from; !folder.equals(root) && isEmptyDirectory(folder); folder = folder.getParent()) {
            Files.delete(folder);
        }
    }

// CreatedWorldLayout.move @1.16.1..1.21.1
    private static void move(final String name, final Path root, final Path from, final Path to) throws IOException {
        final List<Path> entries = new ArrayList<>();

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(from)) {
            for (final Path entry : stream) {
                if (!entry.getFileName().toString().equals("uid.dat")) {
                    entries.add(entry);
                }
            }
        }

        final List<String> clash = new ArrayList<>();

        for (final String folder : WORLD_FOLDERS) {
            if (Files.exists(to.resolve(folder))) {
                clash.add(folder);
            }
        }

        for (final Path entry : entries) {
            final String file = entry.getFileName().toString();

            if (!clash.contains(file) && Files.exists(to.resolve(file))) {
                clash.add(file);
            }
        }

        if (!clash.isEmpty()) {
            final String message = "World " + name + ": " + from + " (Shifu's old layout) and " + to + " (Paper's layout) both have "
                    + String.join(", ", clash) + "; move away the one you do not want to use";
            LOGGER.error(message);
            throw new IllegalStateException(message);
        }

        LOGGER.info("Moving world {} from Shifu's old layout {} to Paper's layout {}", name, from, to);
        keepUuid(name, root, from);
        Files.createDirectories(to);

        for (final Path entry : entries) {
            final Path target = to.resolve(entry.getFileName().toString());
            Files.move(entry, target);
            LOGGER.info("Moved {} to {}", entry, target);
        }

        for (Path folder = from; !folder.equals(root) && isEmptyDirectory(folder); folder = folder.getParent()) {
            Files.delete(folder);
        }
    }

// CreatedWorldLayout.refuseOtherKey @1.16.5..1.21.11
    /**
     * 今の鍵の前の置き場が無いときに呼ぶ(この型の注記)。{@code <名前>/dimensions} の下に世界のデータを持つフォルダがあり、
     * Paper の置き場に世界のデータが無ければ、何も移さずに ERROR でログに出し、IllegalStateException を投げる。
     * Paper の置き場に世界のデータがあれば(Paper の世界、前に移した世界)、{@code dimensions} が残っていても何もしない。
     */
    private static void refuseOtherKey(final String name, final Path root, final Path from, final Path to) throws IOException {
        final Path dimensions = root.resolve("dimensions");

        if (!Files.isDirectory(dimensions) || hasWorldData(to)) {
            return;
        }

        final List<String> found = new ArrayList<>();
        findOldLayouts(dimensions, dimensions, found);

        if (found.isEmpty()) {
            return;
        }

        found.sort(null);
        final String message = "World " + name + ": " + String.join(", ", found) + " has world data, but "
                + from + " (Shifu's old layout for this key) does not and " + to + " (Paper's layout) is empty; "
                + "create the world with the key it had before, or move away " + dimensions + " to create a new world";
        LOGGER.error(message);
        throw new IllegalStateException(message);
    }

// CreatedWorldLayout.findOldLayouts @1.16.5..1.21.11
    /**
     * {@code folder} の下で、世界のデータを持つフォルダを探す。見つけたフォルダの下は見ない。名前空間のフォルダ
     * ({@code dimensions/<名前空間>})そのものは見ない。鍵は {@code dimensions} からの相対パスで、最初の / を : にしたもの。
     */
    private static void findOldLayouts(final Path dimensions, final Path folder, final List<String> found) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder)) {
            for (final Path child : stream) {
                if (!Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }

                if (!folder.equals(dimensions) && hasWorldData(child)) {
                    found.add(child + " (Shifu's old layout for key "
                            + dimensions.relativize(child).toString().replace('\\', '/').replaceFirst("/", ":") + ")");
                } else {
                    findOldLayouts(dimensions, child, found);
                }
            }
        }
    }

// CreatedWorldLayout.hasWorldData @1.16.1..1.16.5
    /** region、poi、data のどれかがあるか。 */
    private static boolean hasWorldData(final Path folder) {
        for (final String world : WORLD_FOLDERS) {
            if (Files.exists(folder.resolve(world))) {
                return true;
            }
        }

        return false;
    }

// CreatedWorldLayout.hasWorldData @1.17..1.21.11
    /** region、entities、poi、data のどれかがあるか。 */
    private static boolean hasWorldData(final Path folder) {
        for (final String world : WORLD_FOLDERS) {
            if (Files.exists(folder.resolve(world))) {
                return true;
            }
        }

        return false;
    }

// CreatedWorldLayout.keepUuid @1.21.5..1.21.11
    /**
     * 前の Shifu の UUID を uid.dat に書く。uid.dat が無ければ前の Shifu も開くたびに作っていたので、何もしない。
     * 書き方は WorldUUID.getOrCreate と同じ(上位と下位の long を順に)。一時ファイルに書いてから置き換える。
     */
    private static void keepUuid(final String name, final Path root, final ResourceKey<Level> dimension) throws IOException {
        final Path file = root.resolve("uid.dat");

        if (!Files.isRegularFile(file)) {
            return;
        }

        final UUID uuid = ShifuBootstrap.dimensionUuid(WorldUUID.getOrCreate(root.toFile()), dimension);
        final Path temp = file.resolveSibling("uid.dat.tmp");

        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(temp))) {
            out.writeLong(uuid.getMostSignificantBits());
            out.writeLong(uuid.getLeastSignificantBits());
        }

        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        LOGGER.info("Wrote {} to {} so that world {} keeps the UUID Shifu used before", uuid, file, name);
    }

// CreatedWorldLayout.keepUuid @1.21.3..1.21.4
    /**
     * 前の Shifu の UUID を uid.dat に書く。uid.dat が無ければ前の Shifu も開くたびに作っていたので、何もしない。
     * 書き方は WorldUUID.getUUID と同じ(上位と下位の long を順に)。一時ファイルに書いてから置き換える。
     */
    private static void keepUuid(final String name, final Path root, final ResourceKey<Level> dimension) throws IOException {
        final Path file = root.resolve("uid.dat");

        if (!Files.isRegularFile(file)) {
            return;
        }

        final UUID uuid = ShifuBootstrap.dimensionUuid(WorldUUID.getUUID(root.toFile()), dimension);
        final Path temp = file.resolveSibling("uid.dat.tmp");

        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(temp))) {
            out.writeLong(uuid.getMostSignificantBits());
            out.writeLong(uuid.getLeastSignificantBits());
        }

        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        LOGGER.info("Wrote {} to {} so that world {} keeps the UUID Shifu used before", uuid, file, name);
    }

// CreatedWorldLayout.keepUuid @1.16.1..1.21.1
    /**
     * 前の置き場の uid.dat(前の Shifu の UUID)を {@code <名前>/uid.dat} へ移す。あれば置き換える。前の置き場に uid.dat が無ければ、
     * 前の Shifu も開いたときに新しい UUID で作っていたので、何もしない。
     */
    private static void keepUuid(final String name, final Path root, final Path from) throws IOException {
        final Path old = from.resolve("uid.dat");

        if (!Files.isRegularFile(old)) {
            return;
        }

        final Path file = root.resolve("uid.dat");
        Files.move(old, file, StandardCopyOption.REPLACE_EXISTING);
        LOGGER.info("Moved {} to {} so that world {} keeps the UUID Shifu used before", old, file, name);
    }

// CreatedWorldLayout.close @1.16.1..1.20.2
    /**
     * access を閉じて世界のフォルダの session.lock を放す。閉じられなければ WARN を出して進む。1.20.3 からの vanilla の
     * LevelStorageAccess.safeClose と同じことをする(LevelStorageAccess に safeClose は無い)。
     */
    private static void close(final LevelStorageSource.LevelStorageAccess access) {
        try {
            access.close();
        } catch (final IOException exception) {
            LOGGER.warn("Failed to unlock access to level {}", access.getLevelId(), exception);
        }
    }

    private static boolean isEmptyDirectory(final Path folder) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder)) {
            return !stream.iterator().hasNext();
        }
    }
}
