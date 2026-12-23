// TransferCookies.java @1.20.5..1.21.6
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketListener;
// @1.21.1..
import net.minecraft.network.chat.Component;
// @end
import net.minecraft.network.protocol.Packet;
// @1.21.1..
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
// @end
import org.bukkit.craftbukkit.entity.CraftPlayer;

/**
 * ServerPlayer.transferCookieConnection に入れるもの。Player.isTransferred、storeCookie、transfer と、1.21.1 からは
 * kickPlayer(String) が使う。
 *
 * <p>Paper はログインの段、設定の段、ゲームの段の listener がそれぞれ実装する。Shifu は接続を持ち、そのときの listener に任せる。
 */
public final class TransferCookies implements CraftPlayer.TransferCookieConnection {
    private final Connection connection;
    private final boolean transferred;

    public TransferCookies(final Connection connection, final boolean transferred) {
        this.connection = connection;
        this.transferred = transferred;
    }

    @Override
    public boolean isTransferred() {
        return this.transferred;
    }

    @Override
    public ConnectionProtocol getProtocol() {
        return this.connection.getPacketListener().protocol();
    }

    @Override
    public void sendPacket(final Packet<?> packet) {
        this.connection.send(packet);
    }

    // TransferCookies.kickPlayer @1.21.1..
    @Override
    public void kickPlayer(final Component reason, final org.bukkit.event.player.PlayerKickEvent.Cause cause) {
        final PacketListener listener = this.connection.getPacketListener();

        if (listener instanceof ServerGamePacketListenerImpl game) {
            game.disconnect(reason, cause);
        } else if (listener instanceof ServerCommonPacketListenerImpl common) {
            common.disconnect(reason);
        } else if (listener instanceof ServerLoginPacketListenerImpl login) {
            login.disconnect(reason);
        }
    }
}
