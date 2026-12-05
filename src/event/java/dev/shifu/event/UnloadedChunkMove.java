package dev.shifu.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Paper の世界の設定(paper-world-defaults.yml(世界ごとは paper-world.yml)の chunks.prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * 規則は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。規則は vanilla の行へ進む。
 * 移動の前後を囲む箱(プレイヤーと、乗り物なら乗り物も)を 3 ブロック広げた範囲のチャンクが、
 * どれか 1 つでも読み込まれていなければ止める(Paper の ServerLevel.areChunksLoadedForMove)。
 * プレイヤーを止めるときは PlayerFailMoveEvent を MOVED_INTO_UNLOADED_CHUNK で出し、プラグインが許したら止めない。
 * 登録が無ければ止める。乗り物では出さない。どれも Paper と同じ。
 *
 * <p>読んだ位置(Paper 1.21.11): paper-server@c5eb0790f patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:280(乗り物)、782(プレイヤー)、784(PlayerFailMoveEvent)、
 *     paper-server@c5eb0790f patches/sources/net/minecraft/server/level/ServerLevel.java.patch:34
 */
public final class UnloadedChunkMove {

    private UnloadedChunkMove() {
    }

    /** プレイヤーの移動。止めるなら true。呼ぶ側は元の位置へ戻して抜ける(Paper の internalTeleport と同じく PlayerTeleportEvent は出さない)。 */
    public static boolean player(final ServerPlayer player, final double toX, final double toY, final double toZ,
                                 final float toYaw, final float toPitch) {
        final Level level = player.level();

        if (!enabled(level) || player.getX() == toX && player.getZ() == toZ) {
            return false;
        }

        if (loadedForMove(level, player.getBoundingBox().expandTowards(new Vec3(toX, toY, toZ).subtract(player.position())))) {
            return false;
        }

        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerFailMoveEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.Location to = new org.bukkit.Location(bukkit.getWorld(), toX, toY, toZ, toYaw, toPitch);
        final io.papermc.paper.event.player.PlayerFailMoveEvent event = new io.papermc.paper.event.player.PlayerFailMoveEvent(
                bukkit, io.papermc.paper.event.player.PlayerFailMoveEvent.FailReason.MOVED_INTO_UNLOADED_CHUNK, false, false,
                player.connection.shifuLastMove(), to);
        event.callEvent();

        return !event.isAllowed();
    }

    /** 乗り物の移動。止めるなら true。呼ぶ側は乗り物の位置を送り直して抜ける。 */
    public static boolean vehicle(final ServerPlayer player, final Entity vehicle, final double toX, final double toY,
                                  final double toZ) {
        final Level level = player.level();

        if (!enabled(level)) {
            return false;
        }

        final Vec3 to = new Vec3(toX, toY, toZ);

        return !loadedForMove(level, player.getBoundingBox().expandTowards(to.subtract(player.position())))
                || !loadedForMove(level, vehicle.getBoundingBox().expandTowards(to.subtract(vehicle.position())));
    }

    private static boolean enabled(final Level level) {
        final io.papermc.paper.configuration.WorldConfiguration config = level.paperConfig();

        return config != null && config.chunks.preventMovingIntoUnloadedChunks;
    }

    private static boolean loadedForMove(final Level level, final AABB box) {
        final int minChunkX = (Mth.floor(box.minX - 1.0E-7D) - 3) >> 4;
        final int maxChunkX = (Mth.floor(box.maxX + 1.0E-7D) + 3) >> 4;
        final int minChunkZ = (Mth.floor(box.minZ - 1.0E-7D) - 3) >> 4;
        final int maxChunkZ = (Mth.floor(box.maxZ + 1.0E-7D) + 3) >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; ++cx) {
            for (int cz = minChunkZ; cz <= maxChunkZ; ++cz) {
                if (level.getChunkIfLoadedImmediately(cx, cz) == null) {
                    return false;
                }
            }
        }

        return true;
    }
}
