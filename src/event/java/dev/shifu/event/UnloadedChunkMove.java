package dev.shifu.event;

import net.minecraft.server.level.ServerPlayer;
// @1.18.2..
import net.minecraft.util.Mth;
// @end
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
// @1.18.2..
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
// @end

// dev.shifu.event.UnloadedChunkMove @..1.14.2
/**
 * Paper の世界の設定(paper.yml の world-settings の prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * rule は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。rule は vanilla の行へ進む。
 * 行き先の座標のチャンクが無ければ止める(Paper は Level.hasChunk)。
 * Paper の API に PlayerFailMoveEvent は無い(1.20.1 から)。Paper と同じく止めるだけ。
 *
 */
// dev.shifu.event.UnloadedChunkMove @1.14.3
/**
 * Paper の世界の設定(paper.yml の world-settings の prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * rule は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。rule は vanilla の行へ進む。
 * 行き先の座標のチャンクが読み込まれていなければ止める。Paper はプレイヤーを Level.getChunkIfLoadedImmediately、
 * 乗り物を Level.hasChunk で見る。
 * 1.14.3 の Paper の API に PlayerFailMoveEvent は無い(1.20.1 から)。Paper と同じく止めるだけ。
 *
 */
// dev.shifu.event.UnloadedChunkMove @1.14.4..1.18.1
/**
 * Paper の世界の設定(paper.yml の world-settings の prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * rule は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。rule は vanilla の行へ進む。
 * 行き先の座標のチャンクが読み込まれていなければ止める(Paper は Level.getChunkIfLoadedImmediately)。
 * Paper の API に PlayerFailMoveEvent は無い(1.20.1 から)。Paper と同じく止めるだけ。
 *
 */
// dev.shifu.event.UnloadedChunkMove @1.18.2
/**
 * Paper の世界の設定(paper.yml の world-settings の prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * rule は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。rule は vanilla の行へ進む。
 * 移動の前後を囲む箱(プレイヤーと、乗り物なら乗り物も)を 3 ブロック広げた範囲のチャンクが、
 * どれか 1 つでも読み込まれていなければ止める(Paper の ServerLevel.areChunksLoadedForMove)。
 * 1.18.2 の Paper の API に PlayerFailMoveEvent は無い(1.20.1 から)。Paper と同じく止めるだけ。
 *
 */
// dev.shifu.event.UnloadedChunkMove @1.19..1.20
/**
 * Paper の世界の設定(paper-world-defaults.yml(世界ごとは paper-world.yml)の chunks.prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * rule は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。rule は vanilla の行へ進む。
 * 移動の前後を囲む箱(プレイヤーと、乗り物なら乗り物も)を 3 ブロック広げた範囲のチャンクが、
 * どれか 1 つでも読み込まれていなければ止める(Paper の ServerLevel.areChunksLoadedForMove)。
 * Paper の API に PlayerFailMoveEvent は無い(1.20.1 から)。Paper と同じく止めるだけ。
 *
 */
// dev.shifu.event.UnloadedChunkMove @1.20.1..
/**
 * Paper の世界の設定(paper-world-defaults.yml(世界ごとは paper-world.yml)の chunks.prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * rule は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。rule は vanilla の行へ進む。
 * 移動の前後を囲む箱(プレイヤーと、乗り物なら乗り物も)を 3 ブロック広げた範囲のチャンクが、
 * どれか 1 つでも読み込まれていなければ止める(Paper の ServerLevel.areChunksLoadedForMove)。
 * プレイヤーを止めるときは PlayerFailMoveEvent を MOVED_INTO_UNLOADED_CHUNK で出し、プラグインが許したら止めない。
 * 登録が無ければ止める。乗り物では出さない。どれも Paper と同じ。
 *
 */
public final class UnloadedChunkMove {

    private UnloadedChunkMove() {
    }

// UnloadedChunkMove.player @1.20.1..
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

// UnloadedChunkMove.player @1.20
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

        return true;
    }

// UnloadedChunkMove.player @1.18.2..1.19.4
    /** プレイヤーの移動。止めるなら true。呼ぶ側は元の位置へ戻して抜ける(Paper の internalTeleport と同じく PlayerTeleportEvent は出さない)。 */
    public static boolean player(final ServerPlayer player, final double toX, final double toY, final double toZ,
                                 final float toYaw, final float toPitch) {
        final Level level = player.level;

        if (!enabled(level) || player.getX() == toX && player.getZ() == toZ) {
            return false;
        }

        if (loadedForMove(level, player.getBoundingBox().expandTowards(new Vec3(toX, toY, toZ).subtract(player.position())))) {
            return false;
        }

        return true;
    }

// UnloadedChunkMove.player @1.15..1.18.1
    /** プレイヤーの移動。止めるなら true。呼ぶ側は元の位置へ戻して抜ける(Paper の internalTeleport と同じく PlayerTeleportEvent は出さない)。 */
    public static boolean player(final ServerPlayer player, final double toX, final double toY, final double toZ,
                                 final float toYaw, final float toPitch) {
        final Level level = player.level;

        if (!enabled(level) || player.getX() == toX && player.getZ() == toZ) {
            return false;
        }

        if (loaded(level, toX, toZ)) {
            return false;
        }

        return true;
    }

// UnloadedChunkMove.player @1.14.3..1.14.4
    /** プレイヤーの移動。止めるなら true。呼ぶ側は元の位置へ戻して抜ける(Paper の internalTeleport と同じく PlayerTeleportEvent は出さない)。 */
    public static boolean player(final ServerPlayer player, final double toX, final double toY, final double toZ,
                                 final float toYaw, final float toPitch) {
        final Level level = player.level;

        if (!enabled(level) || player.x == toX && player.z == toZ) {
            return false;
        }

        if (loaded(level, toX, toZ)) {
            return false;
        }

        return true;
    }

// UnloadedChunkMove.player @..1.14.2
    /** プレイヤーの移動。止めるなら true。呼ぶ側は元の位置へ戻して抜ける(Paper の internalTeleport と同じく PlayerTeleportEvent は出さない)。 */
    public static boolean player(final ServerPlayer player, final double toX, final double toY, final double toZ,
                                 final float toYaw, final float toPitch) {
        final Level level = player.level;

        if (!enabled(level) || player.x == toX && player.z == toZ) {
            return false;
        }

        if (hasChunk(level, toX, toZ)) {
            return false;
        }

        return true;
    }

// UnloadedChunkMove.vehicle @1.20..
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

// UnloadedChunkMove.vehicle @1.18.2..1.19.4
    /** 乗り物の移動。止めるなら true。呼ぶ側は乗り物の位置を送り直して抜ける。 */
    public static boolean vehicle(final ServerPlayer player, final Entity vehicle, final double toX, final double toY,
                                  final double toZ) {
        final Level level = player.level;

        if (!enabled(level)) {
            return false;
        }

        final Vec3 to = new Vec3(toX, toY, toZ);

        return !loadedForMove(level, player.getBoundingBox().expandTowards(to.subtract(player.position())))
                || !loadedForMove(level, vehicle.getBoundingBox().expandTowards(to.subtract(vehicle.position())));
    }

// UnloadedChunkMove.vehicle @1.14.4..1.18.1
    /** 乗り物の移動。止めるなら true。呼ぶ側は乗り物の位置を送り直して抜ける。 */
    public static boolean vehicle(final ServerPlayer player, final Entity vehicle, final double toX, final double toY,
                                  final double toZ) {
        final Level level = player.level;

        if (!enabled(level)) {
            return false;
        }

        return !loaded(level, toX, toZ);
    }

// UnloadedChunkMove.vehicle @..1.14.3
    /** 乗り物の移動。止めるなら true。呼ぶ側は乗り物の位置を送り直して抜ける。 */
    public static boolean vehicle(final ServerPlayer player, final Entity vehicle, final double toX, final double toY,
                                  final double toZ) {
        final Level level = player.level;

        if (!enabled(level)) {
            return false;
        }

        return !hasChunk(level, toX, toZ);
    }

// UnloadedChunkMove.enabled @1.19..
    private static boolean enabled(final Level level) {
        final io.papermc.paper.configuration.WorldConfiguration config = level.paperConfig();

        return config != null && config.chunks.preventMovingIntoUnloadedChunks;
    }

// UnloadedChunkMove.enabled @..1.18.2
    private static boolean enabled(final Level level) {
        final com.destroystokyo.paper.PaperWorldConfig config = level.paperConfig;

        return config != null && config.preventMovingIntoUnloadedChunks;
    }

// UnloadedChunkMove.loadedForMove @1.18.2..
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

// UnloadedChunkMove.loaded @1.14.3..1.18.1
    private static boolean loaded(final Level level, final double x, final double z) {
        return level.getChunkIfLoadedImmediately((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4) != null;
    }

// UnloadedChunkMove.hasChunk @..1.14.3
    private static boolean hasChunk(final Level level, final double x, final double z) {
        return level.hasChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
    }
}
