// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.io.File;
// @..1.21.5
import net.minecraft.nbt.CompoundTag;
// @end
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
// @..1.15.2
import net.minecraft.world.level.storage.LevelStorage;
// @1.21.6..
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
// @end
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;

/**
 * hasPlayedBefore、getFirstPlayed、getLastPlayed、getLastSeen の元になる、プレイヤーのデータの読み書き。
 *
 * <p>Paper は playerdata に bukkit と Paper のフィールドを足す。Shifu はプラグインが 1 つも無いときは書かず、ファイルの中身を vanilla の
 * ままにする。フィールドの無いファイルを読んだときは、Paper と同じくファイルの更新日時を最初に入った日時とみなす。
 */
public final class PlayedData {
    private PlayedData() {
    }

    // PlayedData.read @..1.21.5
    /** ServerPlayer.readAdditionalSaveData から。呼ばれるのは playerdata があるときだけ。 */
    public static void read(final ServerPlayer player, final CompoundTag data) {
        final CraftPlayer bukkit = player.getBukkitEntity();
        bukkit.readExtraData(data);
        firstPlayed(player, bukkit);
    }

    // PlayedData.read @1.21.6..
    /** ServerPlayer.readAdditionalSaveData から。呼ばれるのは playerdata があるときだけ。 */
    public static void read(final ServerPlayer player, final ValueInput data) {
        final CraftPlayer bukkit = player.getBukkitEntity();
        bukkit.readExtraData(data);
        firstPlayed(player, bukkit);
    }

    private static void firstPlayed(final ServerPlayer player, final CraftPlayer bukkit) {
        final long modified = new File(playerDir(), player.getStringUUID() + ".dat").lastModified();

        // 0 はファイルが無い(.dat_old から読んだ)とき
        if (modified != 0L && modified < bukkit.getFirstPlayed()) {
            bukkit.setFirstPlayed(modified);
        }
    }

    // PlayedData.playerDir @..1.15.2
    private static File playerDir() {
        return ((LevelStorage) MinecraftServer.getServer().getPlayerList().playerIo).getPlayerDir();
    }

    // PlayedData.playerDir @1.16.1..
    private static File playerDir() {
        return MinecraftServer.getServer().getPlayerList().playerIo.getPlayerDir();
    }

    // PlayedData.write @..1.21.5
    /** ServerPlayer.addAdditionalSaveData から。 */
    public static void write(final ServerPlayer player, final CompoundTag data) {
        if (Bukkit.getPluginManager().getPlugins().length > 0) {
            player.getBukkitEntity().setExtraData(data);
        }
    }

    // PlayedData.write @1.21.6..
    /** ServerPlayer.addAdditionalSaveData から。 */
    public static void write(final ServerPlayer player, final ValueOutput data) {
        if (Bukkit.getPluginManager().getPlugins().length > 0) {
            player.getBukkitEntity().setExtraData(data);
        }
    }
}
