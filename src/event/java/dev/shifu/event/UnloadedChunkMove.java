package dev.shifu.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * Paper の世界の設定(paper.yml の world-settings の prevent-moving-into-unloaded-chunks)が true のとき、
 * 読み込まれていないチャンクへの移動を止める。
 * 規則は patches/events/generated/net-minecraft-server-network-ServerGamePacketListenerImpl-unloadedmove.rules。
 *
 * <p>設定が false(Paper の既定)のときは、設定を読んで false を返す。規則は vanilla の行へ進む。
 * 行き先の座標のチャンクが読み込まれていなければ止める。Paper はプレイヤーを Level.getChunkIfLoadedImmediately、
 * 乗り物を Level.hasChunk で見る。
 * 1.14.3 の Paper の API に PlayerFailMoveEvent は無い(1.20.1 から)。Paper と同じく止めるだけ。
 *
 * <p>読んだ位置(Paper 1.14.3): Paper-Server@aebb49a09 src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:489(乗り物)、1119(プレイヤー)
 */
public final class UnloadedChunkMove {

    private UnloadedChunkMove() {
    }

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

    /** 乗り物の移動。止めるなら true。呼ぶ側は乗り物の位置を送り直して抜ける。 */
    public static boolean vehicle(final ServerPlayer player, final Entity vehicle, final double toX, final double toY,
                                  final double toZ) {
        final Level level = player.level;

        if (!enabled(level)) {
            return false;
        }

        return !hasChunk(level, toX, toZ);
    }

    private static boolean enabled(final Level level) {
        final com.destroystokyo.paper.PaperWorldConfig config = level.paperConfig;

        return config != null && config.preventMovingIntoUnloadedChunks;
    }

    private static boolean loaded(final Level level, final double x, final double z) {
        return level.getChunkIfLoadedImmediately((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4) != null;
    }

    private static boolean hasChunk(final Level level, final double x, final double z) {
        return level.hasChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
    }
}
