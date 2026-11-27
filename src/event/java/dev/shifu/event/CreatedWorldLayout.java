// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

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
public final class CreatedWorldLayout {
    private static final Logger LOGGER = LogManager.getLogger();

    /** Paper の置き場にこのどれかがあれば、Paper の形の世界があるとみなす。 */
    private static final List<String> WORLD_FOLDERS = List.of("region", "poi", "data");

    private CreatedWorldLayout() {
    }

    /**
     * CraftServer.createWorld が、c(Paper が足した 2 引数の版)で世界のフォルダの session.lock を取り、
     * convertFromRegionFormatIfNeeded を呼んだあとに呼ぶ
     * (patches/adapter/org-bukkit-craftbukkit-CraftServer-cwlayout.rules)。止めるときは access を閉じて session.lock を放してから投げる。
     */
    public static void moveOldLayout(final LevelStorageSource.LevelStorageAccess access, final String name) {
        final ResourceKey<Level> dimension = dimension(name);
        final Path root = access.levelPath;
        // 1.16.4 の DimensionType.getStorageFolder と LevelStorageAccess.getDimensionPath は File を返す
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

    /** CraftServer.createWorld が ServerLevel に渡す次元の鍵と同じもの(CraftServer.java:1150)。 */
    private static ResourceKey<Level> dimension(final String name) {
        return ResourceKey.create(Registry.DIMENSION_REGISTRY, new ResourceLocation(name.toLowerCase(Locale.ENGLISH)));
    }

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

    /** region、poi、data のどれかがあるか。 */
    private static boolean hasWorldData(final Path folder) {
        for (final String world : WORLD_FOLDERS) {
            if (Files.exists(folder.resolve(world))) {
                return true;
            }
        }

        return false;
    }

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

    /**
     * access を閉じて世界のフォルダの session.lock を放す。閉じられなければ WARN を出して進む。1.20.3 からの vanilla の
     * LevelStorageAccess.safeClose と同じことをする(1.16.4 の LevelStorageAccess に safeClose は無い)。
     * 読んだ位置: vanilla-src/minecraft/java 757e1e7 net/minecraft/world/level/storage/LevelStorageSource.java:316-318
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
