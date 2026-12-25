// TransferCookies.java @1.20.5..1.21.6
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.lang.ref.WeakReference;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketListener;
// @1.21.1..
import net.minecraft.network.chat.Component;
// @end
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.server.level.ServerPlayer;
// @1.21.1..
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
// @end
import net.minecraft.server.network.ServerGamePacketListenerImpl;
// @1.21.1..
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
// @end
import org.bukkit.craftbukkit.entity.CraftPlayer;

/**
 * ServerPlayer.transferCookieConnection に入れるもの。Player.isTransferred、storeCookie、retrieveCookie、transfer と、1.21.1 からは
 * kickPlayer(String) が使う。
 *
 * <p>Paper はログインの段、設定の段、ゲームの段の listener がそれぞれ実装する。Shifu は接続を持ち、そのときの listener に任せる。
 */
public final class TransferCookies implements CraftPlayer.TransferCookieConnection {
    /**
     * ログインの段の ServerPlayer は接続をキーにした WeakHashMap(LOGIN_STAGE)の値になる。直に持つと、参加の前に切れた接続が
     * いつまでも残る。
     */
    private final WeakReference<Connection> connection;
    private final boolean transferred;

    public TransferCookies(final Connection connection, final boolean transferred) {
        this.connection = new WeakReference<>(connection);
        this.transferred = transferred;
    }

    @Override
    public boolean isTransferred() {
        return this.transferred;
    }

    @Override
    public ConnectionProtocol getProtocol() {
        final Connection connection = this.connection.get();
        return connection == null ? ConnectionProtocol.LOGIN : connection.getPacketListener().protocol();
    }

    @Override
    public void sendPacket(final Packet<?> packet) {
        final Connection connection = this.connection.get();

        if (connection != null) {
            connection.send(packet);
        }
    }

    // TransferCookies.kickPlayer @1.21.1..
    @Override
    public void kickPlayer(final Component reason, final org.bukkit.event.player.PlayerKickEvent.Cause cause) {
        final Connection connection = this.connection.get();
        final PacketListener listener = connection == null ? null : connection.getPacketListener();

        if (listener instanceof ServerGamePacketListenerImpl game) {
            game.disconnect(reason, cause);
        } else if (listener instanceof ServerCommonPacketListenerImpl common) {
            common.disconnect(reason);
        } else if (listener instanceof ServerLoginPacketListenerImpl login) {
            login.disconnect(reason);
        }
    }

    /** retrieveCookie の応答を、待っている CraftPlayer に渡す。待っていなければ false。 */
    public static boolean handleResponse(final PacketListener listener, final Connection connection,
            final ServerboundCookieResponsePacket packet) {
        final ServerPlayer player = listener instanceof ServerGamePacketListenerImpl game ? game.player : loginPlayer(connection);
        return player != null && player.getBukkitEntity().handleCookieResponse(packet);
    }

    // TransferCookies.loginPlayer @1.20.5..1.21.1
    private static ServerPlayer loginPlayer(final Connection connection) {
        return PlayerEvents.loginEventPlayer(connection);
    }

    // TransferCookies.loginPlayer @1.21.3..1.21.6
    private static ServerPlayer loginPlayer(final Connection connection) {
        return ShifuEvents.loginEventPlayer(connection);
    }
}
