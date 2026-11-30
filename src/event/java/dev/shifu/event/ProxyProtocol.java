// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.haproxy.HAProxyCommand;
import io.netty.handler.codec.haproxy.HAProxyMessage;
import io.netty.handler.codec.haproxy.HAProxyMessageDecoder;
import io.papermc.paper.configuration.GlobalConfiguration;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerConnectionListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの住所)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、住所を入れる順、LOCAL の頭を読み捨てることは Paper 1.21.10 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の住所も vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Using HAProxy, please ensure the server port is adequately firewalled.」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(WARN)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.21.10 8043efd4d0): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:71-101(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の住所)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:138(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.118.Final(paper-server/build.gradle.kts:151)。
 */
public final class ProxyProtocol {
    /** Paper はこの文を ServerConnectionListener の LOGGER で出す。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerConnectionListener.class);

    private ProxyProtocol() {
    }

    /** {@code proxies.proxy-protocol}。設定を読む前(起動の途中で来た接続)は false。 */
    private static boolean enabled() {
        final GlobalConfiguration config = GlobalConfiguration.get();

        return config != null && config.proxies.proxyProtocol;
    }

    /** 設定を読んだ直後。PROXY protocol を使う設定なら、Paper と同じ警告を出す。 */
    public static void warnIfEnabled() {
        if (enabled()) {
            LOGGER.warn("Using HAProxy, please ensure the server port is adequately firewalled.");
        }
    }

    /**
     * TCP の接続の pipeline を組む途中(接続を表に足す直前。Paper と同じ位置)。設定が true なら、
     * 頭を読む decoder と、読んだ頭で接続の住所を入れる handler を足す。false なら何もしない。
     */
    public static void install(final Channel channel) {
        if (!enabled()) {
            return;
        }

        channel.pipeline().addAfter("timeout", "haproxy-decoder", new HAProxyMessageDecoder());
        channel.pipeline().addAfter("haproxy-decoder", "haproxy-handler", new Handler(channel));
    }

    /** Paper の無名の ChannelInboundHandlerAdapter と同じ中身。頭は次の handler へ流さない。 */
    private static final class Handler extends ChannelInboundHandlerAdapter {
        private final Channel channel;

        private Handler(final Channel channel) {
            this.channel = channel;
        }

        @Override
        public void channelRead(final ChannelHandlerContext ctx, final Object msg) throws Exception {
            if (msg instanceof HAProxyMessage message) {
                if (message.command() == HAProxyCommand.PROXY) {
                    final String realAddress = message.sourceAddress();
                    final int realPort = message.sourcePort();
                    final SocketAddress socketAddr = new InetSocketAddress(realAddress, realPort);
                    final Connection connection = (Connection) this.channel.pipeline().get("packet_handler");
                    connection.address = socketAddr;

                    final String proxyAddress = message.destinationAddress();
                    final int proxyPort = message.destinationPort();
                    connection.haProxyAddress = new InetSocketAddress(proxyAddress, proxyPort);
                }
            } else {
                super.channelRead(ctx, msg);
            }
        }
    }
}
