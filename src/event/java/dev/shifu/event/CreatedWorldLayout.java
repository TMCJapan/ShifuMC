// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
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
import org.bukkit.NamespacedKey;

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
public final class CreatedWorldLayout {
    private static final Logger LOGGER = LogManager.getLogger();

    /** Paper の置き場にこのどれかがあれば、Paper の形の世界があるとみなす。 */
    private static final List<String> WORLD_FOLDERS = List.of("region", "entities", "poi", "data");

    private CreatedWorldLayout() {
    }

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

    /** region、entities、poi、data のどれかがあるか。 */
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
     * LevelStorageAccess.safeClose と同じことをする(1.17.1 の LevelStorageAccess に safeClose は無い)。
     * 読んだ位置: vanilla-src/minecraft/java 6e6019f net/minecraft/world/level/storage/LevelStorageSource.java:490-492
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
