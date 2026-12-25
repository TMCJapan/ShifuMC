// ProxyProtocol.java @1.18.2..
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.haproxy.HAProxyCommand;
import io.netty.handler.codec.haproxy.HAProxyMessage;
import io.netty.handler.codec.haproxy.HAProxyMessageDecoder;
// @1.19..
import io.papermc.paper.configuration.GlobalConfiguration;
// @end
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import net.minecraft.network.Connection;
// @26.1.1..
import net.minecraft.network.HandlerNames;
// @1.18.2..1.20.2,1.21.1..
import net.minecraft.server.network.ServerConnectionListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
// @end

// dev.shifu.event.ProxyProtocol @1.18.2
/**
 * HAProxy の PROXY protocol(paper.yml の {@code settings.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 * Paper 1.18.2 はこの設定を {@code PaperConfig.useProxyProtocol} に読む。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.18.2 と同じ。
 * Paper 1.18.2 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.18.2 f34f678b20): patches/server/Add-support-for-Proxy-Protocol.patch:42-67(handler)、
 * patches/server/Add-support-for-Proxy-Protocol.patch:30-32(起動の行)、
 * patches/server/Add-support-for-Proxy-Protocol.patch:16-18(設定)、
 * Paper-Server の HEAD 9c28dabcf2 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:161(AUTO_READ)。
 * HAProxyMessageDecoder は vanilla のライブラリの netty-all の中(Paper のパッチは build.gradle.kts に足していない)。
 */
// dev.shifu.event.ProxyProtocol @1.19
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.19 と同じ。
 * Paper 1.19 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.19 345a6a6205): patches/server/0897-Add-support-for-Proxy-Protocol.patch:40-65(handler)、
 * patches/server/0897-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0004-Paper-config-files.patch:511(設定)、
 * Paper-Server の HEAD bb5013d4ee の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:162(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.77.Final(patches/server/0897-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.19.1
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.19.1 と同じ。
 * Paper 1.19.1 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.19.1 02831e3369): patches/server/0895-Add-support-for-Proxy-Protocol.patch:40-65(handler)、
 * patches/server/0895-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0004-Paper-config-files.patch:511(設定)、
 * Paper-Server の HEAD 9e796c70a9 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:163(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.77.Final(patches/server/0895-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.19.2
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.19.2 と同じ。
 * Paper 1.19.2 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.19.2 476ef25d05): patches/server/0857-Add-support-for-Proxy-Protocol.patch:40-65(handler)、
 * patches/server/0857-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0004-Paper-config-files.patch:534(設定)、
 * Paper-Server の HEAD 4d7b9a6453 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:163(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.77.Final(patches/server/0857-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.19.3
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.19.3 と同じ。
 * Paper 1.19.3 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.19.3 155aa36d89): patches/server/0844-Add-support-for-Proxy-Protocol.patch:40-65(handler)、
 * patches/server/0844-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0005-Paper-config-files.patch:534(設定)、
 * Paper-Server の HEAD 42f369ca82 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:163(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.87.Final(patches/server/0844-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.19.4
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.19.4 と同じ。
 * Paper 1.19.4 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.19.4 1004620742): patches/server/Add-support-for-Proxy-Protocol.patch:40-65(handler)、
 * patches/server/Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/Paper-config-files.patch:534(設定)、
 * Paper-Server の HEAD d24de62123 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:162(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.87.Final(patches/server/Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.20
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.20 と同じ。
 * Paper 1.20 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.20 c287e921a9): patches/server/0827-Add-support-for-Proxy-Protocol.patch:40-65(handler)、
 * patches/server/0827-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0005-Paper-config-files.patch:534(設定)、
 * Paper-Server の HEAD 83ffe88a00 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:162(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.87.Final(patches/server/0827-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.20.1
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.20.1 と同じ。
 * Paper 1.20.1 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.20.1 773dd72446): patches/server/0823-Add-support-for-Proxy-Protocol.patch:40-65(handler)、
 * patches/server/0823-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0005-Paper-config-files.patch:535(設定)、
 * Paper-Server の HEAD 72ea7217fe の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:162(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.87.Final(patches/server/0823-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.20.2
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.20.2 と同じ。
 * Paper 1.20.2 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで「Paper: Using Proxy Protocol」を出す。
 *       Shifu は vanilla の順のまま待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、
 *       その直後に出す。文と重さ(INFO)は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.20.2 9271ee7643): patches/server/0808-Add-support-for-Proxy-Protocol.patch:40-63(handler)、
 * patches/server/0808-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0005-Paper-config-files.patch:589(設定)、
 * Paper-Server の HEAD 5fcded5622 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:166(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.97.Final(patches/server/0808-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.20.4
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.20.4 と同じ。
 * Paper 1.20.4 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 * Paper 1.20.4 は PROXY protocol を使うときの起動の行を出さないので、ここも出さない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.20.4 ba31f41282): patches/server/0743-Add-support-for-Proxy-Protocol.patch:27-50(handler)、
 * patches/server/0005-Paper-config-files.patch:589(設定)、
 * Paper-Server の HEAD 2a3a710acf の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:160(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.97.Final(patches/server/0743-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.20.5
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.20.5 と同じ。
 * Paper 1.20.5 は接続先の IP アドレスを持たない(haProxyAddress は 1.20.6 から)ので、ここも持たない。
 * Paper 1.20.5 は PROXY protocol を使うときの起動の行を出さないので、ここも出さない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.20.5 8f7ac62905): patches/server/0722-Add-support-for-Proxy-Protocol.patch:27-50(handler)、
 * patches/server/0005-Paper-config-files.patch:594(設定)、
 * Paper-Server の HEAD 0d7eef2d71 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:162(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.97.Final(patches/server/0722-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.20.6
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.20.6 と同じ。
 * Paper 1.20.6 は PROXY protocol を使うときの起動の行を出さないので、ここも出さない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.20.6 b52915b54e): patches/server/Add-support-for-Proxy-Protocol.patch:27-50(handler)、
 * patches/server/Added-API-to-get-player-ha-proxy-address.patch:28-33(接続先の IP アドレス)、
 * patches/server/Paper-config-files.patch:594(設定)、
 * Paper-Server の HEAD 17a604cf79 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:169(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.97.Final(patches/server/Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.21
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21 と同じ。
 * Paper 1.21 は PROXY protocol を使うときの起動の行を出さないので、ここも出さない。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       (CraftBukkit の AUTO_READ = false)が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 1.21 b1b5d4c1e4): patches/server/0704-Add-support-for-Proxy-Protocol.patch:27-50(handler)、
 * patches/server/0968-Added-API-to-get-player-ha-proxy-address.patch:28-33(接続先の IP アドレス)、
 * patches/server/0005-Paper-config-files.patch:602(設定)、
 * Paper-Server の HEAD 15d8c54da2 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:169(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.97.Final(patches/server/0704-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.21.1
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.1 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.1 3cb8529bdb): patches/server/0701-Add-support-for-Proxy-Protocol.patch:40-63(handler)、
 * patches/server/0962-Added-API-to-get-player-ha-proxy-address.patch:28-33(接続先の IP アドレス)、
 * patches/server/0701-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0005-Paper-config-files.patch:610(設定)、
 * Paper-Server の HEAD fb9c6c209c の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:175(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.97.Final(patches/server/0701-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.21.3
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.3 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.3 d6c81daebc): patches/server/0693-Add-support-for-Proxy-Protocol.patch:40-63(handler)、
 * patches/server/0949-Added-API-to-get-player-ha-proxy-address.patch:28-33(接続先の IP アドレス)、
 * patches/server/0693-Add-support-for-Proxy-Protocol.patch:28-30(起動の行)、
 * patches/server/0005-Paper-config-files.patch:622(設定)、
 * Paper-Server の HEAD 5e54507af7 の src/main/java/net/minecraft/server/network/ServerConnectionListener.java:175(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.97.Final(patches/server/0693-Add-support-for-Proxy-Protocol.patch:15)。
 */
// dev.shifu.event.ProxyProtocol @1.21.4
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.4 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.4 12d8fe0beb): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:71-101(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:137(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.115.Final(paper-server/build.gradle.kts:143)。
 */
// dev.shifu.event.ProxyProtocol @1.21.5
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.5 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.5 39203a65e0): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:71-101(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:137(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.118.Final(paper-server/build.gradle.kts:155)。
 */
// dev.shifu.event.ProxyProtocol @1.21.6
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.6 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.6 4d854e66b8): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:71-101(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:137(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.118.Final(paper-server/build.gradle.kts:154)。
 */
// dev.shifu.event.ProxyProtocol @1.21.7
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.7 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.7 e792779dd8): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:71-101(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:137(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.118.Final(paper-server/build.gradle.kts:154)。
 */
// dev.shifu.event.ProxyProtocol @1.21.8
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.8 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.8 29c8822d90): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:71-101(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:138(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.118.Final(paper-server/build.gradle.kts:154)。
 */
// dev.shifu.event.ProxyProtocol @1.21.9
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.9 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.9 0ff899dae3): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:71-101(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:138(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.118.Final(paper-server/build.gradle.kts:154)。
 */
// dev.shifu.event.ProxyProtocol @1.21.10
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.10 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:86-91(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:58-60(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:138(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:113(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.1.118.Final(paper-server/build.gradle.kts:151)。
 */
// dev.shifu.event.ProxyProtocol @1.21.11
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ("timeout")の直後に足す。頭の接続元を {@code Connection.address} に入れる。
 * 接続先(プロキシの IP アドレス)は {@code Connection.haProxyAddress} に入れる。
 * 頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper 1.21.11 と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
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
 * <p>読んだ位置(Paper 1.21.11 c5eb0790f1): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:41-71(handler)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:56-61(接続先の IP アドレス)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:29-31(起動の行)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:139(設定)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:83(AUTO_READ)。
 * HAProxyMessageDecoder は netty-codec-haproxy:4.2.7.Final(paper-server/build.gradle.kts:151)。
 */
// dev.shifu.event.ProxyProtocol @26.1.1
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ({@code HandlerNames.TIMEOUT})の直後に足す。頭の接続元を {@code Connection.address} に、接続先(プロキシの IP アドレス)を
 * {@code Connection.haProxyAddress} に入れる。頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで警告を出す。Shifu は vanilla の順のまま
 *       待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、警告はその直後に出す。文は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       ({@code acceptConnections})が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 26.1.1): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:29-31
 * (警告)、paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:42-67(handler)、
 * paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:330(acceptConnections)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:139。
 * HAProxyMessageDecoder は Paper のライブラリの netty-codec-haproxy(paper-server/build.gradle.kts:133)。
 * Paper の libraries.list に載っているので、Shifu の起動でもクラスパスに入る。
 */
// dev.shifu.event.ProxyProtocol @26.1.2
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ({@code HandlerNames.TIMEOUT})の直後に足す。頭の接続元を {@code Connection.address} に、接続先(プロキシの IP アドレス)を
 * {@code Connection.haProxyAddress} に入れる。頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで警告を出す。Shifu は vanilla の順のまま
 *       待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、警告はその直後に出す。文は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       ({@code acceptConnections})が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 26.1.2): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:29-31
 * (警告)、paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:42-67(handler)、
 * paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:329(acceptConnections)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:138。
 * HAProxyMessageDecoder は Paper のライブラリの netty-codec-haproxy(paper-server/build.gradle.kts:133)。
 * Paper の libraries.list に載っているので、Shifu の起動でもクラスパスに入る。
 */
// dev.shifu.event.ProxyProtocol @26.2
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ({@code HandlerNames.TIMEOUT})の直後に足す。頭の接続元を {@code Connection.address} に、接続先(プロキシの IP アドレス)を
 * {@code Connection.haProxyAddress} に入れる。頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで警告を出す。Shifu は vanilla の順のまま
 *       待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、警告はその直後に出す。文は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       ({@code acceptConnections})が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 26.2): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:29-31
 * (警告)、paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:42-67(handler)、
 * paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:304(acceptConnections)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:138。
 * HAProxyMessageDecoder は Paper のライブラリの netty-codec-haproxy(paper-server/build.gradle.kts:133)。
 * Paper の libraries.list に載っているので、Shifu の起動でもクラスパスに入る。
 */
// dev.shifu.event.ProxyProtocol @26.3..
/**
 * HAProxy の PROXY protocol(paper-global.yml の {@code proxies.proxy-protocol})。Paper が vanilla の
 * ServerConnectionListener に書き足している処理を、配線から呼ぶ形に写した
 * (patches/wire/net-minecraft-server-network-ServerConnectionListener-haproxy.rules)。
 *
 * <p>設定が true なら、TCP の接続ごとに PROXY protocol の頭(v1 と v2)を読む handler を、読み取りの時間切れ
 * ({@code HandlerNames.TIMEOUT})の直後に足す。頭の接続元を {@code Connection.address} に、接続先(プロキシの IP アドレス)を
 * {@code Connection.haProxyAddress} に入れる。頭のあとのバイトは vanilla の pipeline へそのまま流れる。
 * 足す handler の名前と並び、IP アドレスを入れる順、LOCAL の頭を読み捨てることは Paper と同じ。
 *
 * <p><b>設定が既定(false)なら何も足さずに戻る。</b> pipeline も接続の IP アドレスも vanilla のまま。
 *
 * <p>Paper との違い:
 * <ul>
 *   <li>Paper は TCP の待ち受けを始める前に設定を読み、待ち受けを始めるところで警告を出す。Shifu は vanilla の順のまま
 *       待ち受けを始めてから設定を読む({@code ShifuBootstrap.initializeConfigurations})ので、警告はその直後に出す。文は同じ</li>
 *   <li>設定を読む前に来た接続には handler を足さない。Paper はワールドを読み終えるまで接続を受けない
 *       ({@code acceptConnections})が、Shifu は vanilla と同じく待ち受けを始めたときから受ける</li>
 *   <li>Unix domain socket(server-ip = unix:…)は無い</li>
 * </ul>
 *
 * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:17-19
 * (警告)、paper-server/patches/sources/net/minecraft/server/network/ServerConnectionListener.java.patch:34-59(handler)、
 * paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:305(acceptConnections)、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:137。
 * HAProxyMessageDecoder は Paper のライブラリの netty-codec-haproxy(paper-server/build.gradle.kts:133)。
 * Paper の libraries.list に載っているので、Shifu の起動でもクラスパスに入る。
 */
public final class ProxyProtocol {
// ProxyProtocol.LOGGER @1.18.2..1.20.2,1.21.1..
    /** Paper はこの文を ServerConnectionListener の LOGGER で出す。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerConnectionListener.class);

// ProxyProtocol.ProxyProtocol @1.18.2..1.20.2,1.21.1..
    private ProxyProtocol() {
    }
// ProxyProtocol.ProxyProtocol @1.20.4..1.21
    private ProxyProtocol() {
    }

// ProxyProtocol.enabled @1.19..
    /** {@code proxies.proxy-protocol}。設定を読む前(起動の途中で来た接続)は false。 */
    private static boolean enabled() {
        final GlobalConfiguration config = GlobalConfiguration.get();

        return config != null && config.proxies.proxyProtocol;
    }

// ProxyProtocol.enabled @1.18.2
    /** {@code settings.proxy-protocol}。{@code PaperConfig.init} の前(起動の途中で来た接続)は既定の false。 */
    private static boolean enabled() {
        return com.destroystokyo.paper.PaperConfig.useProxyProtocol;
    }

// ProxyProtocol.warnIfEnabled @1.21.1..
    /** 設定を読んだ直後。PROXY protocol を使う設定なら、Paper と同じ警告を出す。 */
    public static void warnIfEnabled() {
        if (enabled()) {
            LOGGER.warn("Using HAProxy, please ensure the server port is adequately firewalled.");
        }
    }

// ProxyProtocol.install @26.1.1..
    /**
     * TCP の接続の pipeline を作る途中(接続を表に足す直前。Paper と同じ位置)。設定が true なら、
     * 頭を読む decoder と、読んだ頭で接続の IP アドレスを入れる handler を足す。false なら何もしない。
     */
    public static void install(final Channel channel) {
        if (!enabled()) {
            return;
        }

        channel.pipeline().addAfter(HandlerNames.TIMEOUT, "haproxy-decoder", new HAProxyMessageDecoder());
        channel.pipeline().addAfter("haproxy-decoder", "haproxy-handler", new Handler(channel));
    }

// ProxyProtocol.Handler @26.1.1..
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
                    final Connection connection = (Connection) this.channel.pipeline().get(HandlerNames.PACKET_HANDLER);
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

// ProxyProtocol.logIfEnabled @1.18.2..1.20.2
    /** 設定を読んだ直後。PROXY protocol を使う設定なら、Paper と同じ行を出す。 */
    public static void logIfEnabled() {
        if (enabled()) {
            LOGGER.info("Paper: Using Proxy Protocol");
        }
    }

// ProxyProtocol.install @1.18.2..1.21.11
    /**
     * TCP の接続の pipeline を作る途中(接続を表に足す直前。Paper と同じ位置)。設定が true なら、
     * 頭を読む decoder と、読んだ頭で接続の IP アドレスを入れる handler を足す。false なら何もしない。
     */
    public static void install(final Channel channel) {
        if (!enabled()) {
            return;
        }

        channel.pipeline().addAfter("timeout", "haproxy-decoder", new HAProxyMessageDecoder());
        channel.pipeline().addAfter("haproxy-decoder", "haproxy-handler", new Handler(channel));
    }

// ProxyProtocol.Handler @1.20.6..1.21.11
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

// ProxyProtocol.Handler @1.18.2..1.20.5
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
                }
            } else {
                super.channelRead(ctx, msg);
            }
        }
    }
}
