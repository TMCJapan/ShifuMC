// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

// @..1.18.2
import com.destroystokyo.paper.PaperConfig;
// @end
import com.destroystokyo.paper.event.player.PlayerHandshakeEvent;
import com.destroystokyo.paper.proxy.VelocityProxy;
// @1.21.9..
import com.google.common.collect.ImmutableMultimap;
// @end
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
// @1.21.9..
import com.mojang.authlib.properties.PropertyMap;
// @1.20.2..
import com.mojang.util.UndashedUuid;
// @..1.20.1
import com.mojang.util.UUIDTypeAdapter;
// @end
import io.netty.buffer.Unpooled;
// @1.18.2..
import io.papermc.paper.adventure.PaperAdventure;
// @1.19..
import io.papermc.paper.configuration.GlobalConfiguration;
// @..1.16.5
import java.io.IOException;
// @1.16.5..
import java.net.InetAddress;
// @end
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
// @1.16.5..
import java.util.regex.Pattern;
// @1.19..
import net.minecraft.core.UUIDUtil;
// @end
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
// @..1.16.1
import net.minecraft.network.chat.TextComponent;
// @..1.18.2
import net.minecraft.network.chat.TranslatableComponent;
// @end
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ClientboundLoginDisconnectPacket;
// @1.20.2..
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;
import net.minecraft.network.protocol.login.custom.CustomQueryPayload;
// @1.21.11..
import net.minecraft.resources.Identifier;
// @1.20.2..1.21.10
import net.minecraft.resources.ResourceLocation;
// @1.20.2..1.21.8
import net.minecraft.server.Services;
// @1.21.3..
import net.minecraft.server.dedicated.DedicatedServer;
// @..1.20.1
import net.minecraft.network.protocol.login.ServerboundCustomQueryPacket;
// @end
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
// @1.19.3..
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
// @1.19..1.19.2
import net.minecraft.world.entity.player.ProfilePublicKey;
// @..1.18.2
import net.minecraft.world.entity.player.Player;
// @..1.19.2
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
// @1.16.2..1.19.2
import org.bukkit.craftbukkit.util.CraftChatMessage;
// @end
// @..26.3
import org.spigotmc.SpigotConfig;
// @end

// dev.shifu.event.ProxyForwarding @..1.16.4
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper.yml の {@code settings.velocity-support.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper との違い: オフラインの login の名前の字の検査、
 * 同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理は、
 * 設定に関係なく vanilla の動作を変えるので入れていない。Unix domain socket も無い。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、com/destroystokyo/paper/PaperConfig.java(velocitySupport、bungeeOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.16.5..1.17
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper.yml の {@code settings.velocity-support.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode。rule が名前から引けなかったときのオフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、com/destroystokyo/paper/PaperConfig.java(velocitySupport、bungeeOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.17.1
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper 1.17.1 が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper.yml の {@code settings.velocity-support.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode。rule が名前から引けなかったときのオフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper 1.17.1、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、com/destroystokyo/paper/PaperConfig.java(velocitySupport、bungeeOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.18
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper 1.18 が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper.yml の {@code settings.velocity-support.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode。rule が名前から引けなかったときのオフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper 1.18、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、com/destroystokyo/paper/PaperConfig.java(velocitySupport、bungeeOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.18.1
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper 1.18.1 が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper.yml の {@code settings.velocity-support.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode。rule が名前から引けなかったときのオフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper 1.18.1、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、com/destroystokyo/paper/PaperConfig.java(velocitySupport、bungeeOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.18.2
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper 1.18.2 が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper.yml の {@code settings.velocity-support.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode。rule が名前から引けなかったときのオフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper 1.18.2、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、com/destroystokyo/paper/PaperConfig.java(velocitySupport、bungeeOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.19..1.19.2
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の {@code proxies.velocity.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode。rule が名前から引けなかったときのオフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、io/papermc/paper/configuration/GlobalConfiguration.java(Proxies)
 */
// dev.shifu.event.ProxyForwarding @1.19.3..1.20.1
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode({@code proxies.bungee-cord.online-mode}、
 *       {@code proxies.velocity.online-mode})。rule が名前から引けなかったときのオフラインの UUID の判定に足す
 *       (このバージョンの Paper は enforce-secure-profile では見ない)</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * PlayerHandshakeEvent の {@code setServerHostname} は、Paper では受け取った挨拶のホスト名を差し替えるだけで
 * {@code Connection.hostname} には入らない(virtualHost に効く)。ここも hostname には入れず、virtualHost にも効かない(packet のホスト名を書き換えられないバージョンがあるため)。
 * "Unknown data in login hostname" の検査には、Paper と同じく差し替えたホスト名を使う。
 *
 * <p>読んだ位置(Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、handleCustomQueryPacket)、
 * net/minecraft/server/players/GameProfileCache.java(usesAuthentication)、
 * com/destroystokyo/paper/proxy/VelocityProxy.java、
 * io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.20.2
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode({@code proxies.bungee-cord.online-mode}、
 *       {@code proxies.velocity.online-mode})。rule が enforce-secure-profile と、名前から引けなかったときの
 *       オフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * PlayerHandshakeEvent の {@code setServerHostname} は、Paper 1.20.2 では受け取った挨拶のホスト名を差し替えるだけで
 * {@code Connection.hostname} には入らない(virtualHost に効く)。ここも hostname には入れず、virtualHost にも効かない(record の packet を差し替えられないため)。
 * "Unknown data in login hostname" の検査には、Paper と同じく差し替えたホスト名を使う。
 *
 * <p>読んだ位置(Paper 1.20.2、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(handleHello、LoginHandler.fireEvents、handleCustomQueryPacket、createOfflineProfile)、
 * net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java(readPayload)、
 * net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java(PlayerInfoChannelPayload)、
 * net/minecraft/server/dedicated/DedicatedServer.java(enforceSecureProfile)、
 * net/minecraft/server/players/GameProfileCache.java(usesAuthentication)、
 * com/destroystokyo/paper/proxy/VelocityProxy.java、
 * io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.20.4
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode({@code proxies.bungee-cord.online-mode}、
 *       {@code proxies.velocity.online-mode})。rule が enforce-secure-profile と、名前から引けなかったときの
 *       オフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * PlayerHandshakeEvent の {@code setServerHostname} は、Paper 1.20.4 では受け取った挨拶のホスト名を差し替えるだけで
 * {@code Connection.hostname} には入らない(virtualHost に効く)。ここも hostname には入れず、virtualHost にも効かない(record の packet を差し替えられないため)。
 * "Unknown data in login hostname" の検査には、Paper と同じく差し替えたホスト名を使う。
 *
 * <p>読んだ位置(Paper 1.20.4、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(handleHello、callPlayerPreLoginEvents、handleCustomQueryPacket、createOfflineProfile)、
 * net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java(readPayload)、
 * net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java(PlayerInfoChannelPayload)、
 * net/minecraft/server/dedicated/DedicatedServer.java(enforceSecureProfile)、
 * net/minecraft/server/players/GameProfileCache.java(usesAuthentication)、
 * com/destroystokyo/paper/proxy/VelocityProxy.java、
 * io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.20.5
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode({@code proxies.bungee-cord.online-mode}、
 *       {@code proxies.velocity.online-mode})。rule が enforce-secure-profile と、名前から引けなかったときの
 *       オフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * PlayerHandshakeEvent の {@code setServerHostname} は、Paper 1.20.5 では受け取った挨拶のホスト名を差し替えるだけで
 * {@code Connection.hostname} には入らない(1.20.5 は virtualHost にも効く)。ここも hostname には入れず、virtualHost にも効かない(record の packet を差し替えられないため)。
 * "Unknown data in login hostname" の検査には、Paper と同じく差し替えたホスト名を使う。
 *
 * <p>読んだ位置(Paper 1.20.5、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(beginLogin)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(handleHello、callPlayerPreLoginEvents、handleCustomQueryPacket、createOfflineProfile)、
 * net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java(readPayload)、
 * net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java(PlayerInfoChannelPayload)、
 * net/minecraft/server/dedicated/DedicatedServer.java(enforceSecureProfile)、
 * net/minecraft/server/players/GameProfileCache.java(usesAuthentication)、
 * com/destroystokyo/paper/proxy/VelocityProxy.java、
 * io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.20.6..1.21.1
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode({@code proxies.bungee-cord.online-mode}、
 *       {@code proxies.velocity.online-mode})。rule が enforce-secure-profile と、名前から引けなかったときの
 *       オフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * PlayerHandshakeEvent の {@code setServerHostname} は、Paper では受け取った挨拶のホスト名を差し替えるだけで
 * {@code Connection.hostname} には入らない(virtualHost にも効かない)。ここも hostname には入れず、Paper と同じく virtualHost にも効かない。
 * "Unknown data in login hostname" の検査には、Paper と同じく差し替えたホスト名を使う。
 *
 * <p>読んだ位置(Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(beginLogin)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(handleHello、callPlayerPreLoginEvents、handleCustomQueryPacket、createOfflineProfile)、
 * net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java(readPayload)、
 * net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java(PlayerInfoChannelPayload)、
 * net/minecraft/server/dedicated/DedicatedServer.java(enforceSecureProfile)、
 * net/minecraft/server/players/GameProfileCache.java(usesAuthentication)、
 * com/destroystokyo/paper/proxy/VelocityProxy.java、
 * io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.21.3
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode
 *       ({@code proxies.bungee-cord.online-mode}、{@code proxies.velocity.online-mode})</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 *
 * <p>読んだ位置(Paper 1.21.3):
 * Paper-Server の HEAD:src/main/java/net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(beginLogin)、
 * Paper-Server の HEAD:src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java
 * (handleHello、callPlayerPreLoginEvents、handleCustomQueryPacket、createOfflineProfile)、
 * Paper-Server の HEAD:src/main/java/net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java(readPayload)、
 * Paper-Server の HEAD:src/main/java/net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java(PlayerInfoChannelPayload)、
 * Paper-Server の HEAD:src/main/java/net/minecraft/server/dedicated/DedicatedServer.java(enforceSecureProfile)、
 * Paper-Server の HEAD:src/main/java/net/minecraft/server/players/GameProfileCache.java(usesAuthentication、createUnknownProfile)、
 * Paper-Server の HEAD:src/main/java/com/destroystokyo/paper/proxy/VelocityProxy.java、
 * Paper-Server の HEAD:src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.21.4..1.21.8
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode
 *       ({@code proxies.bungee-cord.online-mode}、{@code proxies.velocity.online-mode})</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 *
 * <p>読んだ位置:
 * paper-server/patches/sources/net/minecraft/server/network/ServerHandshakePacketListenerImpl.java.patch(beginLogin)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch
 * (handleHello、callPlayerPreLoginEvents、handleCustomQueryPacket、createOfflineProfile)、
 * paper-server/patches/sources/net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java.patch(readPayload)、
 * paper-server/patches/sources/net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java.patch(PlayerInfoChannelPayload)、
 * paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch(enforceSecureProfile)、
 * paper-server/patches/sources/net/minecraft/server/players/GameProfileCache.java.patch(usesAuthentication、createUnknownProfile)、
 * paper-server/src/main/java/com/destroystokyo/paper/proxy/VelocityProxy.java、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.21.9
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode
 *       ({@code proxies.bungee-cord.online-mode}、{@code proxies.velocity.online-mode})</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 *
 * <p>読んだ位置(Paper 1.21.9):
 * paper-server/patches/sources/net/minecraft/server/network/ServerHandshakePacketListenerImpl.java.patch(beginLogin)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch
 * (handleHello、callPlayerPreLoginEvents、handleCustomQueryPacket、createOfflineProfile)、
 * paper-server/patches/sources/net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java.patch(readPayload)、
 * paper-server/patches/sources/net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java.patch(PlayerInfoChannelPayload)、
 * paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch(enforceSecureProfile)、
 * paper-server/patches/sources/net/minecraft/server/players/CachedUserNameToIdResolver.java.patch(createUnknownProfile)、
 * paper-server/src/main/java/com/destroystokyo/paper/proxy/VelocityProxy.java、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
// dev.shifu.event.ProxyForwarding @1.21.10..
/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * rule から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、IP アドレス、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode
 *       ({@code proxies.bungee-cord.online-mode}、{@code proxies.velocity.online-mode})</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。rule は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 *
 * <p>読んだ位置:
 * paper-server/patches/sources/net/minecraft/server/network/ServerHandshakePacketListenerImpl.java.patch(beginLogin)、
 * paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch
 * (handleHello、callPlayerPreLoginEvents、handleCustomQueryPacket0、createOfflineProfile)、
 * paper-server/patches/sources/net/minecraft/network/protocol/login/ServerboundCustomQueryAnswerPacket.java.patch(readPayload)、
 * paper-server/patches/sources/net/minecraft/network/protocol/login/ClientboundCustomQueryPacket.java.patch(PlayerInfoChannelPayload)、
 * paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch(enforceSecureProfile)、
 * paper-server/patches/sources/net/minecraft/server/players/CachedUserNameToIdResolver.java.patch(createUnknownProfile)、
 * paper-server/src/main/java/com/destroystokyo/paper/proxy/VelocityProxy.java、
 * paper-server/src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java(Proxies.isProxyOnlineMode)
 */
public final class ProxyForwarding {
// ProxyForwarding.LOGGER @1.19.3..
    /** Paper はこの文を ServerLoginPacketListenerImpl の LOGGER で出す。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerLoginPacketListenerImpl.class);
// ProxyForwarding.LOGGER @..1.19.2
    /** Paper はこの文を ServerLoginPacketListenerImpl の LOGGER で出す。 */
    private static final Logger LOGGER = LogManager.getLogger(ServerLoginPacketListenerImpl.class);
    private static final Gson GSON = new Gson();

// ProxyForwarding.HOST_PATTERN @1.16.5..
    // Paper の ServerHandshakePacketListenerImpl の HOST_PATTERN・PROP_PATTERN・BYPASS_HOSTCHECK と同じ
    private static final Pattern HOST_PATTERN = Pattern.compile("[0-9a-f\\.:]{0,45}");
// ProxyForwarding.PROP_PATTERN @1.16.5..
    private static final Pattern PROP_PATTERN = Pattern.compile("\\w{0,16}");
// ProxyForwarding.BYPASS_HOSTCHECK @1.16.5..
    private static final boolean BYPASS_HOSTCHECK = Boolean.getBoolean("Paper.bypassHostCheck");

// ProxyForwarding.NEEDS_VELOCITY @..1.21.1
    private static final String NEEDS_VELOCITY = "This server requires you to connect with Velocity.";

// ProxyForwarding.MAX_QUERY_ANSWER @1.20.2..
    /** vanilla の ServerboundCustomQueryAnswerPacket.MAX_PAYLOAD_SIZE(private)と同じ。 */
    private static final int MAX_QUERY_ANSWER = 1048576;

// ProxyForwarding.NEEDS_VELOCITY @1.21.3..
    private static final String NEEDS_VELOCITY = "This server requires you to connect with Velocity.";

// ProxyForwarding.DECODED @1.20.2..
    /**
     * 復号したスレッドが、その packet が {@code handleCustomQueryPacket} に着くまでの間だけ持つ返事の本文。
     * 復号と handler は同じスレッドの同じ呼び出しの中で続く(PluginMessages と同じ前提)。
     * 番号も控え、着いた packet の番号と違えば使わない。
     */
    private static final ThreadLocal<QueryAnswer> DECODED = new ThreadLocal<>();

// ProxyForwarding.QueryAnswer @1.20.2..
    /** 返事の番号と、番号のあとの残りのバイト(先頭は本文の有無の 1 バイト)。 */
    private record QueryAnswer(int transactionId, byte[] data) {
    }

// ProxyForwarding.PlayerInfoQuery @1.21.11..
    /**
     * Velocity への問い合わせの本文。Paper の {@code ClientboundCustomQueryPacket.PlayerInfoChannelPayload} は
     * 転送のバージョンの 1 バイトを書いた buffer を写す。同じバイトを書く。
     */
    private record PlayerInfoQuery(Identifier id, byte version) implements CustomQueryPayload {
        @Override
        public void write(final FriendlyByteBuf output) {
            output.writeByte(this.version);
        }
    }

// ProxyForwarding.PlayerInfoQuery @1.20.2..1.21.10
    /**
     * Velocity への問い合わせの本文。Paper の {@code ClientboundCustomQueryPacket.PlayerInfoChannelPayload} は
     * 転送のバージョンの 1 バイトを書いた buffer を写す。同じバイトを書く。
     */
    private record PlayerInfoQuery(ResourceLocation id, byte version) implements CustomQueryPayload {
        @Override
        public void write(final FriendlyByteBuf output) {
            output.writeByte(this.version);
        }
    }

    private ProxyForwarding() {
    }

    // ------------------------------------------------------------ 設定

// ProxyForwarding.velocity @1.19..
    /** {@code proxies.velocity.enabled}。設定を読む前(起動の途中で来た接続)は false。 */
    private static boolean velocity() {
        final GlobalConfiguration config = GlobalConfiguration.get();

        return config != null && config.proxies.velocity.enabled;
    }

// ProxyForwarding.velocity @..1.18.2
    /** paper.yml の {@code settings.velocity-support.enabled}。設定を読む前は既定の false。 */
    private static boolean velocity() {
        return PaperConfig.velocitySupport;
    }

// ProxyForwarding.proxyOnline @1.19..26.3
    /**
     * Paper の {@code isProxyOnlineMode()} のうちプロキシの項(BungeeCord か Velocity を使い、その online-mode が true)。
     * server.properties の online-mode の項は、呼ぶ側の vanilla の式が見る。既定の設定では false。
     */
    public static boolean proxyOnline() {
        final GlobalConfiguration config = GlobalConfiguration.get();

        return config != null && (SpigotConfig.bungee && config.proxies.bungeeCord.onlineMode
                || config.proxies.velocity.enabled && config.proxies.velocity.onlineMode);
    }

// ProxyForwarding.blankUnknown @1.16.5..1.18.2
    /**
     * 名前から UUID が見つからず、名前が空白だけのときに、オフラインのプロフィールを作らないか。
     * proxy-login = vanilla(既定)ではいつも false(vanilla のまま)。paper のときは Paper と同じく作らない。
     */
    public static boolean blankUnknown(final String name, final com.mojang.authlib.GameProfile profile) {
        return ShifuBootstrap.paperProxyLogin && profile == null && org.apache.commons.lang3.StringUtils.isBlank(name);
    }

// ProxyForwarding.proxyOnline @1.16.5..1.18.2
    /**
     * Paper の {@code PaperConfig.isProxyOnlineMode()} のうちプロキシの項(BungeeCord か Velocity を使い、その online-mode が true)。
     * server.properties の online-mode の項は、呼ぶ側の vanilla の式が見る。既定の設定では false。
     */
    public static boolean proxyOnline() {
        return SpigotConfig.bungee && PaperConfig.bungeeOnlineMode || PaperConfig.velocitySupport && PaperConfig.velocityOnlineMode;
    }

// ProxyForwarding.proxyOnline @26.4.1..
    /**
     * Paper の {@code isProxyOnlineMode()} のうちプロキシの項(BungeeCord か Velocity を使い、その online-mode が true)。
     * server.properties の online-mode の項は、呼ぶ側の vanilla の式が見る。既定の設定では false。
     */
    public static boolean proxyOnline() {
        final GlobalConfiguration config = GlobalConfiguration.get();

        return config != null && (config.proxies.bungeeCord.enabled && config.proxies.bungeeCord.onlineMode
                || config.proxies.velocity.enabled && config.proxies.velocity.onlineMode);
    }

// ProxyForwarding.paperOnline @1.16.5..
    /**
     * Paper の isProxyOnlineMode()。server.properties の online-mode か、プロキシの online-mode({@link #proxyOnline})。
     */
    private static boolean paperOnline() {
        return org.bukkit.Bukkit.getOnlineMode() || proxyOnline();
    }

// ProxyForwarding.nameLookup @1.19..
    /**
     * 名前から UUID を Mojang に問い合わせるか。proxy-login = vanilla(既定)ではいつも true(vanilla のまま)。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})のときだけ問い合わせる(名前が空白だけなら問い合わせない)。
     * 問い合わせなければ、vanilla の続きが見つからなかったときと同じ道でオフラインの UUID を作る。
     */
    public static boolean nameLookup(final String name) {
        return !ShifuBootstrap.paperProxyLogin || !org.apache.commons.lang3.StringUtils.isBlank(name) && paperOnline();
    }

// ProxyForwarding.nameLookup @1.16.5..1.18.2
    /**
     * 名前から UUID を Mojang に問い合わせるか。proxy-login = vanilla(既定)ではいつも true(vanilla のまま)。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})のときだけ問い合わせる。
     * 問い合わせなければ、vanilla の続きが見つからなかったときと同じ道でオフラインの UUID を作る。
     */
    public static boolean nameLookup(final String name) {
        return !ShifuBootstrap.paperProxyLogin || paperOnline();
    }

// ProxyForwarding.reasonableName @1.17.1,1.18.1..
    /** Paper の validateUsername / StringUtil.isReasonablePlayerName と同じ。英数字と _ と . だけの 1〜16 字。 */
    private static boolean reasonableName(final String name) {
        if (name == null || name.isEmpty() || name.length() > 16) {
            return false;
        }

        for (int i = 0; i < name.length(); i++) {
            final char c = name.charAt(i);

            if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_' || c == '.')) {
                return false;
            }
        }

        return true;
    }

// ProxyForwarding.vanillaNameCheck @1.20.5..
    /**
     * vanilla の名前の字の検査を通すか。proxy-login = vanilla(既定)ではいつも true(vanilla のまま)。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})で performUsernameValidation が true のときだけ、
     * vanilla の代わりに英数字と _ と . の 16 字までかを確かめ、外れたら vanilla と同じ例外を投げる。
     */
    public static boolean vanillaNameCheck(final net.minecraft.network.protocol.login.ServerboundHelloPacket packet) {
        if (!ShifuBootstrap.paperProxyLogin) {
            return true;
        }

        if (paperOnline() && io.papermc.paper.configuration.GlobalConfiguration.get().unsupportedSettings.performUsernameValidation) {
            org.apache.commons.lang3.Validate.validState(reasonableName(packet.name()), "Invalid characters in username");
        }

        return false;
    }

// ProxyForwarding.vanillaNameCheck @1.20.4
    /**
     * vanilla の名前の字の検査を通すか。proxy-login = vanilla(既定)ではいつも true(vanilla のまま)。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})で performUsernameValidation が true のときだけ
     * vanilla の検査を通す。
     */
    public static boolean vanillaNameCheck(final net.minecraft.network.protocol.login.ServerboundHelloPacket packet) {
        if (!ShifuBootstrap.paperProxyLogin) {
            return true;
        }

        return paperOnline() && io.papermc.paper.configuration.GlobalConfiguration.get().unsupportedSettings.performUsernameValidation;
    }

// ProxyForwarding.kickSameName @1.21.9..
    /**
     * 同じ名前で UUID の違うプレイヤーを切る(同じ UUID の人は vanilla が切る)。proxy-login = vanilla(既定)では何もしない。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})なら名前を大文字と小文字を区別せずに比べる。
     */
    public static void kickSameName(final net.minecraft.server.players.PlayerList list, final GameProfile profile) {
        if (!ShifuBootstrap.paperProxyLogin || !paperOnline()) {
            return;
        }

        final java.util.List<net.minecraft.server.level.ServerPlayer> same = new java.util.ArrayList<>();

        for (final net.minecraft.server.level.ServerPlayer player : list.getPlayers()) {
            if (!player.getUUID().equals(profile.id())
                    && player.getGameProfile().name().equalsIgnoreCase(profile.name())) {
                same.add(player);
            }
        }

        for (final net.minecraft.server.level.ServerPlayer player : same) {
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));
        }
    }

// ProxyForwarding.kickSameName @1.21.7..1.21.8
    /**
     * 同じ名前で UUID の違うプレイヤーを切る(同じ UUID の人は vanilla が切る)。proxy-login = vanilla(既定)では何もしない。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})なら名前を大文字と小文字を区別せずに比べる。
     */
    public static void kickSameName(final net.minecraft.server.players.PlayerList list, final GameProfile profile) {
        if (!ShifuBootstrap.paperProxyLogin || !paperOnline()) {
            return;
        }

        final java.util.List<net.minecraft.server.level.ServerPlayer> same = new java.util.ArrayList<>();

        for (final net.minecraft.server.level.ServerPlayer player : list.getPlayers()) {
            if (!player.getUUID().equals(profile.getId())
                    && player.getGameProfile().getName().equalsIgnoreCase(profile.getName())) {
                same.add(player);
            }
        }

        for (final net.minecraft.server.level.ServerPlayer player : same) {
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));
        }
    }

// ProxyForwarding.enforceSecureProfile @1.21.9..
    /**
     * enforce-secure-profile。Paper は server.properties の online-mode の代わりに {@code isProxyOnlineMode()} を見るので、
     * online-mode が false でもプロキシが online-mode なら署名を求める。その場合だけ true を返す。
     * false なら呼ぶ側は vanilla の式({@code enforceSecureProfile && onlineMode && canValidateProfileKeys()})へ進む。
     */
    public static boolean enforceSecureProfile(final DedicatedServer server) {
        return proxyOnline() && server.getProperties().enforceSecureProfile && server.services().canValidateProfileKeys();
    }

// ProxyForwarding.helloName @1.19..1.20.2
    /**
     * 名前の字の検査(vanilla の検査のあと)。proxy-login = vanilla(既定)では何もしない。paper のときは Paper と同じく、
     * online-mode({@link #paperOnline})で performUsernameValidation が true なら、英数字と _ と . の
     * 16 字までに収まらない名前を "Failed to verify username!" で切る。
     *
     * @return 続けてよいか
     */
    public static boolean helloName(final ServerLoginPacketListenerImpl listener, final net.minecraft.network.protocol.login.ServerboundHelloPacket packet) {
        if (!ShifuBootstrap.paperProxyLogin || !paperOnline() || !io.papermc.paper.configuration.GlobalConfiguration.get().unsupportedSettings.performUsernameValidation) {
            return true;
        }

        if (reasonableName(packet.name())) {
            return true;
        }

        listener.disconnect(net.minecraft.network.chat.Component.literal("Failed to verify username!"));

        return false;
    }

// ProxyForwarding.helloName @1.17.1,1.18.1..1.18.2
    /**
     * 名前の字の検査(vanilla の検査のあと)。proxy-login = vanilla(既定)では何もしない。paper のときは Paper と同じく、
     * online-mode({@link #paperOnline})で performUsernameValidation が true なら、英数字と _ と . の
     * 16 字までに収まらない名前を "Failed to verify username!" で切る。
     *
     * @return 続けてよいか
     */
    public static boolean helloName(final ServerLoginPacketListenerImpl listener, final GameProfile profile) {
        if (!ShifuBootstrap.paperProxyLogin || !paperOnline() || !com.destroystokyo.paper.PaperConfig.performUsernameValidation) {
            return true;
        }

        if (reasonableName(profile.getName())) {
            return true;
        }

        listener.disconnect(new net.minecraft.network.chat.TextComponent("Failed to verify username!"));

        return false;
    }

// ProxyForwarding.kickSameName @1.19..1.21.6
    /**
     * 同じ名前で UUID の違うプレイヤーを切る(同じ UUID の人は vanilla が切る)。proxy-login = vanilla(既定)では何もしない。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})なら名前を大文字と小文字を区別せずに比べる。
     * login-event も paper なら、PlayerLoginEvent の前に切った人({@link #sameNameLogin})と、そこで PlayerKickEvent が
     * 取り消された人は切り直さない。
     */
    public static void kickSameName(final net.minecraft.server.players.PlayerList list, final GameProfile profile) {
        if (!ShifuBootstrap.paperProxyLogin || !paperOnline()) {
            return;
        }

        final java.util.List<net.minecraft.server.level.ServerPlayer> same = new java.util.ArrayList<>();

        for (final net.minecraft.server.level.ServerPlayer player : list.getPlayers()) {
            if (!player.getUUID().equals(profile.getId())
                    && player.getGameProfile().getName().equalsIgnoreCase(profile.getName())
                    && !(ShifuBootstrap.paperLoginEvent && (PlayerEvents.kickPending(player)
                            || PlayerEvents.spared(player, list.getServer().getTickCount())))) {
                same.add(player);
            }
        }

        for (final net.minecraft.server.level.ServerPlayer player : same) {
            list.shifuSave(player);
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));
        }
    }

// ProxyForwarding.kickSameName @1.17.1,1.18.1..1.18.2
    /**
     * 同じ名前で UUID の違うプレイヤーを切る(同じ UUID の人は vanilla が切る)。proxy-login = vanilla(既定)では何もしない。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})なら名前を大文字と小文字を区別せずに比べる。
     * login-event も paper なら、PlayerLoginEvent の前に切った人({@link #sameNameLogin})と、そこで PlayerKickEvent が
     * 取り消された人は切り直さない。
     */
    public static void kickSameName(final net.minecraft.server.players.PlayerList list, final GameProfile profile) {
        if (!ShifuBootstrap.paperProxyLogin || !paperOnline()) {
            return;
        }

        final java.util.List<net.minecraft.server.level.ServerPlayer> same = new java.util.ArrayList<>();

        for (final net.minecraft.server.level.ServerPlayer player : list.getPlayers()) {
            if (!player.getUUID().equals(profile.getId())
                    && player.getGameProfile().getName().equalsIgnoreCase(profile.getName())
                    && !(ShifuBootstrap.paperLoginEvent && (PlayerEvents.kickPending(player)
                            || PlayerEvents.spared(player, list.getServer().getTickCount())))) {
                same.add(player);
            }
        }

        for (final net.minecraft.server.level.ServerPlayer player : same) {
            list.shifuSave(player);
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(new net.minecraft.network.chat.TranslatableComponent("multiplayer.disconnect.duplicate_login"));
        }
    }

// ProxyForwarding.sameNameLogin @1.17.1,1.18.1..1.21.6
    /**
     * login-event = paper の loginKickDuplicate が、同じ UUID の人と一緒に切る相手か。proxy-login = vanilla(既定)では
     * いつも false。paper のときは Paper の canPlayerLogin と同じく、online-mode({@link #paperOnline})なら
     * 名前を大文字と小文字を区別せずに比べる。
     */
    static boolean sameNameLogin(final net.minecraft.server.level.ServerPlayer player, final GameProfile profile) {
        return ShifuBootstrap.paperProxyLogin && paperOnline()
                && player.getGameProfile().getName().equalsIgnoreCase(profile.getName());
    }

// ProxyForwarding.enforceSecureProfile @1.21.3..1.21.8
    /**
     * enforce-secure-profile。Paper は server.properties の online-mode の代わりに {@code isProxyOnlineMode()} を見るので、
     * online-mode が false でもプロキシが online-mode なら署名を求める。その場合だけ true を返す。
     * false なら呼ぶ側は vanilla の式({@code enforceSecureProfile && onlineMode && canValidateProfileKeys()})へ進む。
     * このバージョンの MinecraftServer には {@code services()} が無いので、Services は呼ぶ側(DedicatedServer)から受ける。
     */
    public static boolean enforceSecureProfile(final DedicatedServer server, final Services services) {
        return proxyOnline() && server.getProperties().enforceSecureProfile && services.canValidateProfileKeys();
    }

// ProxyForwarding.enforceSecureProfile @1.20.4..1.21.1
    /**
     * enforce-secure-profile(DedicatedServer.enforceSecureProfile の vanilla の式の前)。Paper は server.properties の
     * online-mode の代わりに {@code isProxyOnlineMode()} を見るので、online-mode が false でもプロキシが online-mode なら
     * 署名を求める。その場合だけ true を返す。false なら呼ぶ側は vanilla の式へ進む。
     *
     * @param enforce server.properties の enforce-secure-profile
     * @param services vanilla の {@code MinecraftServer.services}(protected なので rule から渡す)
     */
    public static boolean enforceSecureProfile(final boolean enforce, final Services services) {
        return proxyOnline() && enforce && services.canValidateProfileKeys();
    }

// ProxyForwarding.enforceSecureProfile @1.20.2
    /**
     * enforce-secure-profile(DedicatedServer.enforceSecureProfile の vanilla の式の前)。Paper は server.properties の
     * online-mode の代わりに {@code isProxyOnlineMode()} を見るので、online-mode が false でもプロキシが online-mode なら
     * 署名を求める。その場合だけ true を返す。false なら呼ぶ側は vanilla の式へ進む。
     *
     * @param enforce server.properties の enforce-secure-profile
     * @param services vanilla の {@code MinecraftServer.services}(protected なので rule から渡す)
     */
    public static boolean enforceSecureProfile(final boolean enforce, final Services services) {
        return proxyOnline() && enforce && services.profileKeySignatureValidator() != null;
    }

// ProxyForwarding.kick @1.16.2..1.19.2
    /** Paper の {@code ServerLoginPacketListenerImpl.disconnect(String)} と同じ形で切る。 */
    private static void kick(final ServerLoginPacketListenerImpl listener, final String message) {
        listener.disconnect(CraftChatMessage.fromString(message, true)[0]);
    }

// ProxyForwarding.kick @..1.16.1
    /** Paper の {@code ServerLoginPacketListenerImpl.disconnect(String)} と同じ形で切る。 */
    private static void kick(final ServerLoginPacketListenerImpl listener, final String message) {
        listener.disconnect(new TextComponent(message));
    }

    // ------------------------------------------------------------ handshake

// ProxyForwarding.handshake @1.21.10..26.3
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後
     * ({@code beginLogin} の末尾。LOGIN と TRANSFER の両方)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、ホスト名・IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     * PlayerHandshakeEvent に登録があって BungeeCord の読み取りをしなかったときは、ホスト名(プラグインが入れたならその値)が
     * 転送の形なら Paper と同じ文("Unknown data in login hostname")で切る。ただしイベントが受けなかった(取り消したまま)
     * ときと登録が無いときは、proxy-login = paper のときだけ切る。
     */
    public static void handshake(final Connection connection, final String hostName) {
        final boolean bungee = SpigotConfig.bungee;

        if (EventGuard.listening(PlayerHandshakeEvent.class)) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return;
                }

                if (event.getServerHostname() != null) {
                    connection.hostname = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);
                unknownData(connection, event.getServerHostname() != null ? event.getServerHostname() : hostName);

                return;
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            if (ShifuBootstrap.paperProxyLogin) {
                unknownData(connection, hostName);
            }

            return;
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.hostname = split[0];
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UndashedUuid.fromStringLenient(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }
    }

// ProxyForwarding.handshake @1.21.3..1.21.9
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後
     * ({@code beginLogin} の末尾。LOGIN と TRANSFER の両方)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない(このバージョンの Paper はホスト名を接続に入れない)。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     * PlayerHandshakeEvent に登録があって BungeeCord の読み取りをしなかったときは、ホスト名(プラグインが入れたならその値)が
     * 転送の形なら Paper と同じ文("Unknown data in login hostname")で切る。ただしイベントが受けなかった(取り消したまま)
     * ときと登録が無いときは、proxy-login = paper のときだけ切る。
     */
    public static void handshake(final Connection connection, final String hostName) {
        final boolean bungee = SpigotConfig.bungee;

        if (EventGuard.listening(PlayerHandshakeEvent.class)) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return;
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);
                unknownData(connection, event.getServerHostname() != null ? event.getServerHostname() : hostName);

                return;
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            if (ShifuBootstrap.paperProxyLogin) {
                unknownData(connection, hostName);
            }

            return;
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.hostname = split[0];
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UndashedUuid.fromStringLenient(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }
    }

// ProxyForwarding.handshake @1.20.2..1.20.4
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後({@code handleIntention} の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     * PlayerHandshakeEvent に登録があって BungeeCord の読み取りをしなかったときは、ホスト名(プラグインが入れたならその値)が
     * 転送の形なら Paper と同じ文("Unknown data in login hostname")で切る。ただしイベントが受けなかった(取り消したまま)
     * ときと登録が無いときは、proxy-login = paper のときだけ切る。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return false;
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                return unknownData(connection, event.getServerHostname() != null ? event.getServerHostname() : hostName);
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            return !ShifuBootstrap.paperProxyLogin || unknownData(connection, hostName);
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.hostname = split[0];
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UndashedUuid.fromStringLenient(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        return true;
    }

// ProxyForwarding.handshake @1.20.5..1.21.1
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後({@code beginLogin} の末尾。LOGIN と TRANSFER の両方)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     * PlayerHandshakeEvent に登録があって BungeeCord の読み取りをしなかったときは、ホスト名(プラグインが入れたならその値)が
     * 転送の形なら Paper と同じ文("Unknown data in login hostname")で切る。ただしイベントが受けなかった(取り消したまま)
     * ときと登録が無いときは、proxy-login = paper のときだけ切る。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return false;
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                return unknownData(connection, event.getServerHostname() != null ? event.getServerHostname() : hostName);
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            return !ShifuBootstrap.paperProxyLogin || unknownData(connection, hostName);
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.hostname = split[0];
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UndashedUuid.fromStringLenient(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        return true;
    }

// ProxyForwarding.handshake @1.19.3..1.20.1
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後({@code handleIntention} の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     * PlayerHandshakeEvent に登録があって BungeeCord の読み取りをしなかったときは、ホスト名(プラグインが入れたならその値)が
     * 転送の形なら Paper と同じ文("Unknown data in login hostname")で切る。ただしイベントが受けなかった(取り消したまま)
     * ときと登録が無いときは、proxy-login = paper のときだけ切る。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return false;
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                return unknownData(connection, event.getServerHostname() != null ? event.getServerHostname() : hostName);
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            return !ShifuBootstrap.paperProxyLogin || unknownData(connection, hostName);
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            // Paper はこのバージョンでは Connection.hostname に入れない(挨拶の packet のホスト名を差し替える)
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        return true;
    }

// ProxyForwarding.handshake @1.19.2
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は Connection.hostname を handleIntention の頭で入れ、転送では書き換えない(挨拶の packet のホスト名だけを書き換える)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return false;
                }

                String host = hostName;

                if (event.getServerHostname() != null) {
                    host = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                // Paper はイベントが受けたあとも else-if へ進み、書き換えたホスト名が転送の形なら切る
                if (unknownData(connection, host)) {
                    return false;
                }

                return true;
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            return !ShifuBootstrap.paperProxyLogin || !unknownData(connection, hostName);
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            // Paper はこのバージョンでは Connection.hostname に入れない(挨拶の packet のホスト名を差し替える)
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        return true;
    }

// ProxyForwarding.handshake @1.19..1.19.1
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
     * 転送か PlayerHandshakeEvent が受け持ったときだけ、ここで同じ値を入れる(受け持たなければ player-server.rules の行のまま)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName, final int port) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return false;
                }

                String host = hostName;

                if (event.getServerHostname() != null) {
                    host = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                // Paper はイベントが受けたあとも else-if へ進み、書き換えたホスト名が転送の形なら切る
                if (unknownData(connection, host)) {
                    return false;
                }

                loginHostname(connection, host, port);

                return true;
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            return !ShifuBootstrap.paperProxyLogin || !unknownData(connection, hostName);
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        loginHostname(connection, split[0], port);

        return true;
    }

// ProxyForwarding.handshake @1.18.2
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
     * 転送か PlayerHandshakeEvent が受け持ったときだけ、ここで同じ値を入れる(受け持たなければ player-server.rules の行のまま)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName, final int port) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return false;
                }

                String host = hostName;

                if (event.getServerHostname() != null) {
                    host = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                // Paper はイベントが受けたあとも else-if へ進み、書き換えたホスト名が転送の形なら切る
                if (unknownData(connection, host)) {
                    return false;
                }

                loginHostname(connection, host, port);

                return true;
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            return !ShifuBootstrap.paperProxyLogin || !unknownData(connection, hostName);
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, new TranslatableComponent("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        loginHostname(connection, split[0], port);

        return true;
    }

// ProxyForwarding.handshake @1.18..1.18.1
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
     * 転送か PlayerHandshakeEvent が受け持ったときだけ、ここで同じ値を入れる(受け持たなければ player-server.rules の行のまま)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName, final int port) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, CraftChatMessage.fromString(event.getFailMessage(), true)[0]);

                    return false;
                }

                String host = hostName;

                if (event.getServerHostname() != null) {
                    host = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                // Paper はイベントが受けたあとも else-if へ進み、書き換えたホスト名が転送の形なら切る
                if (unknownData(connection, host)) {
                    return false;
                }

                loginHostname(connection, host, port);

                return true;
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            return !ShifuBootstrap.paperProxyLogin || !unknownData(connection, hostName);
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, new TranslatableComponent("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        loginHostname(connection, split[0], port);

        return true;
    }

// ProxyForwarding.handshake @1.16.5..1.17.1
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
     * 転送か PlayerHandshakeEvent が受け持ったときだけ、ここで同じ値を入れる(受け持たなければ player-server.rules の行のまま)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName, final int port) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, CraftChatMessage.fromString(event.getFailMessage(), true)[0]);

                    return false;
                }

                String host = hostName;

                if (event.getServerHostname() != null) {
                    host = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                loginHostname(connection, host, port);

                return true;
            }
        }

        if (!bungee) {
            return true;
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, new TranslatableComponent("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        loginHostname(connection, split[0], port);

        return true;
    }

// ProxyForwarding.handshake @1.16.4
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
     * 転送か PlayerHandshakeEvent が受け持ったときだけ、ここで同じ値を入れる(受け持たなければ player-server.rules の行のまま)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName, final int port) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, CraftChatMessage.fromString(event.getFailMessage(), true)[0]);

                    return false;
                }

                String host = hostName;

                if (event.getServerHostname() != null) {
                    host = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), ((InetSocketAddress) connection.getRemoteAddress()).getPort());
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                loginHostname(connection, host, port);

                return true;
            }
        }

        if (!bungee) {
            return true;
        }

        final String[] split = hostName.split("\00");

        if (split.length == 3 || split.length == 4) {
            connection.address = new InetSocketAddress(split[1], ((InetSocketAddress) connection.getRemoteAddress()).getPort());
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, new TranslatableComponent("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        loginHostname(connection, split[0], port);

        return true;
    }

// ProxyForwarding.handshake @1.16.2..1.16.3
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
     * 転送か PlayerHandshakeEvent が受け持ったときだけ、ここで同じ値を入れる(受け持たなければ player-server.rules の行のまま)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName, final int port) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, CraftChatMessage.fromString(event.getFailMessage(), true)[0]);

                    return false;
                }

                // このバージョンの Paper は null を確かめずに入れる
                final String host = event.getServerHostname();
                connection.address = new InetSocketAddress(event.getSocketAddressHostname(), ((InetSocketAddress) connection.getRemoteAddress()).getPort());
                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                loginHostname(connection, host, port);

                return true;
            }
        }

        if (!bungee) {
            return true;
        }

        final String[] split = hostName.split("\00");

        if (split.length == 3 || split.length == 4) {
            connection.address = new InetSocketAddress(split[1], ((InetSocketAddress) connection.getRemoteAddress()).getPort());
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, new TranslatableComponent("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        loginHostname(connection, split[0], port);

        return true;
    }

// ProxyForwarding.handshake @..1.16.1
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>このバージョンの Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
     * 転送か PlayerHandshakeEvent が受け持ったときだけ、ここで同じ値を入れる(受け持たなければ player-server.rules の行のまま)。
     *
     * @return 続けてよいか(切ったら false)
     */
    public static boolean handshake(final Connection connection, final String hostName, final int port) {
        final boolean bungee = SpigotConfig.bungee;

        if (ShifuEvents.listening(PlayerHandshakeEvent.getHandlerList())) {
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, new TranslatableComponent(event.getFailMessage()));

                    return false;
                }

                // このバージョンの Paper は null を確かめずに入れる
                final String host = event.getServerHostname();
                connection.address = new InetSocketAddress(event.getSocketAddressHostname(), ((InetSocketAddress) connection.getRemoteAddress()).getPort());
                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);

                loginHostname(connection, host, port);

                return true;
            }
        }

        if (!bungee) {
            return true;
        }

        final String[] split = hostName.split("\00");

        if (split.length == 3 || split.length == 4) {
            connection.address = new InetSocketAddress(split[1], ((InetSocketAddress) connection.getRemoteAddress()).getPort());
            connection.spoofedUUID = UUIDTypeAdapter.fromString(split[2]);
        } else {
            disconnect(connection, new TranslatableComponent("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return false;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }

        loginHostname(connection, split[0], port);

        return true;
    }

// ProxyForwarding.handshake @26.4.1..
    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後
     * ({@code beginLogin} の末尾。LOGIN と TRANSFER の両方)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、ホスト名・IP アドレス・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、IP アドレス、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     * PlayerHandshakeEvent に登録があって BungeeCord の読み取りをしなかったときは、ホスト名(プラグインが入れたならその値)が
     * 転送の形なら Paper と同じ文("Unknown data in login hostname")で切る。ただしイベントが受けなかった(取り消したまま)
     * ときと登録が無いときは、proxy-login = paper のときだけ切る。
     */
    public static void handshake(final Connection connection, final String hostName) {
        final GlobalConfiguration config = GlobalConfiguration.get();
        final boolean bungee = config != null && config.proxies.bungeeCord.enabled;

        if (EventGuard.listening(PlayerHandshakeEvent.class)) {
            final SocketAddress socket = connection.getRemoteAddress();
            final String remote = socket instanceof InetSocketAddress inet
                    ? inet.getHostString() : InetAddress.getLoopbackAddress().getHostAddress();
            final PlayerHandshakeEvent event = new PlayerHandshakeEvent(hostName, remote, !bungee);

            if (event.callEvent()) {
                if (event.isFailed()) {
                    disconnect(connection, PaperAdventure.asVanilla(event.failMessage()));

                    return;
                }

                if (event.getServerHostname() != null) {
                    connection.hostname = event.getServerHostname();
                }

                if (event.getSocketAddressHostname() != null) {
                    connection.address = new InetSocketAddress(event.getSocketAddressHostname(), port(socket));
                }

                connection.spoofedUUID = event.getUniqueId();
                connection.spoofedProfile = GSON.fromJson(event.getPropertiesJson(), Property[].class);
                unknownData(connection, event.getServerHostname() != null ? event.getServerHostname() : hostName);

                return;
            }

            // イベントが受けなかった(取り消したまま)ときは、登録が無いときと同じく下へ進む。転送の形のホスト名を
            // 切るのは proxy-login = paper のときだけ(何もしないプラグインが入っただけで vanilla の通すものを切らない)
        }

        if (!bungee) {
            // proxy-login = paper では Paper と同じく、登録が無くても転送の形のホスト名を切る
            if (ShifuBootstrap.paperProxyLogin) {
                unknownData(connection, hostName);
            }

            return;
        }

        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && (BYPASS_HOSTCHECK || HOST_PATTERN.matcher(split[1]).matches())) {
            final SocketAddress socket = connection.getRemoteAddress();
            connection.hostname = split[0];
            connection.address = new InetSocketAddress(split[1], port(socket));
            connection.spoofedUUID = UndashedUuid.fromStringLenient(split[2]);
        } else {
            disconnect(connection, Component.literal("If you wish to use IP forwarding, please enable it in your BungeeCord config as well!"));

            return;
        }

        if (split.length == 4) {
            connection.spoofedProfile = GSON.fromJson(split[3], Property[].class);
        }
    }

// ProxyForwarding.unknownData @1.21.3..
    /**
     * Paper の "Unknown data in login hostname"。ホスト名を {@code \0} で分けた 3 つか 4 つで、2 つ目が HOST_PATTERN に合えば切る。
     * Paper と同じく BYPASS_HOSTCHECK は見ない。PlayerHandshakeEvent が受けたときと、proxy-login = paper のときだけ呼ぶ。
     */
    private static void unknownData(final Connection connection, final String hostName) {
        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && HOST_PATTERN.matcher(split[1]).matches()) {
            disconnect(connection, Component.literal("Unknown data in login hostname, did you forget to enable BungeeCord in spigot.yml?"));
        }
    }

// ProxyForwarding.unknownData @1.19.3..1.21.1
    /**
     * Paper の "Unknown data in login hostname"。ホスト名を {@code \0} で分けた 3 つか 4 つで、2 つ目が HOST_PATTERN に合えば切る。
     * Paper と同じく BYPASS_HOSTCHECK は見ない。PlayerHandshakeEvent が受けたときと、proxy-login = paper のときだけ呼ぶ。
     *
     * @return 続けてよいか(切ったら false)
     */
    private static boolean unknownData(final Connection connection, final String hostName) {
        final String[] split = hostName.split("\00");

        if ((split.length == 3 || split.length == 4) && HOST_PATTERN.matcher(split[1]).matches()) {
            disconnect(connection, Component.literal("Unknown data in login hostname, did you forget to enable BungeeCord in spigot.yml?"));

            return false;
        }

        return true;
    }

// ProxyForwarding.loginHostname @..1.19.1
    /** Paper と同じく ServerLoginPacketListenerImpl.hostname に(ホスト名):port を入れる(listener は直前に置いたもの)。 */
    private static void loginHostname(final Connection connection, final String host, final int port) {
        ((ServerLoginPacketListenerImpl) connection.getPacketListener()).hostname = host + ":" + port;
    }

// ProxyForwarding.unknownData @1.19..1.19.2
    /**
     * Paper の handleIntention の else-if。ホスト名を {@code \0} で分けて 3 つか 4 つになり、2 つめが HOST_PATTERN に合えば
     * (BungeeCord の転送の形)、Paper と同じ文で切る。Paper.bypassHostCheck はここでは見ない(Paper と同じ)。
     *
     * @return 切ったか
     */
    private static boolean unknownData(final Connection connection, final String host) {
        final String[] split = host.split("\00");

        if ((split.length == 3 || split.length == 4) && HOST_PATTERN.matcher(split[1]).matches()) {
            disconnect(connection, Component.literal("Unknown data in login hostname, did you forget to enable BungeeCord in spigot.yml?"));

            return true;
        }

        return false;
    }

// ProxyForwarding.unknownData @1.18..1.18.2
    /**
     * Paper の handleIntention の else-if。ホスト名を {@code \0} で分けて 3 つか 4 つになり、2 つめが HOST_PATTERN に合えば
     * (BungeeCord の転送の形)、Paper と同じ文で切る。Paper.bypassHostCheck はここでは見ない(Paper と同じ)。
     *
     * @return 切ったか
     */
    private static boolean unknownData(final Connection connection, final String host) {
        final String[] split = host.split("\00");

        if ((split.length == 3 || split.length == 4) && HOST_PATTERN.matcher(split[1]).matches()) {
            disconnect(connection, new TranslatableComponent("Unknown data in login hostname, did you forget to enable BungeeCord in spigot.yml?"));

            return true;
        }

        return false;
    }

    private static void disconnect(final Connection connection, final Component message) {
        connection.send(new ClientboundLoginDisconnectPacket(message));
        connection.disconnect(message);
    }

    private static int port(final SocketAddress socket) {
        return socket instanceof InetSocketAddress inet ? inet.getPort() : 0;
    }

    // ------------------------------------------------------------ login

// ProxyForwarding.offlineLogin @1.21.3..
    /**
     * オフラインの login。vanilla が名前からオフラインのプロフィールを作って先へ進む直前。
     *
     * <p>Velocity を使うなら問い合わせを送り、返事({@code queryAnswer})を待つ。
     * handshake で UUID かプロパティが入っていれば、それで作ったプロフィールで先へ進める
     * (Paper の {@code createOfflineProfile})。どちらでもなければ true を返して vanilla の行へ進む。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean offlineLogin(final ServerLoginPacketListenerImpl listener) {
        final Connection connection = listener.shifuConnection();

        if (velocity()) {
            listener.shifuVelocityLoginMessageId = ThreadLocalRandom.current().nextInt();
            connection.send(new ClientboundCustomQueryPacket(listener.shifuVelocityLoginMessageId,
                    new PlayerInfoQuery(VelocityProxy.PLAYER_INFO_CHANNEL, VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION)));

            return false;
        }

        if (connection.spoofedUUID == null && connection.spoofedProfile == null) {
            return true;
        }

        verified(listener, offlineProfile(connection, listener.requestedUsername));

        return false;
    }

// ProxyForwarding.offlineLogin @..1.19.2
    /**
     * オフラインの login。vanilla が受け入れ(READY_TO_ACCEPT)へ進む直前。
     *
     * <p>Velocity を使うなら問い合わせを送り、返事({@code queryAnswer})を待つ。
     * handshake で UUID かプロパティが入っていれば、それで作ったプロフィールで受け入れへ進める
     * (Paper の {@code initUUID})。どちらでもなければ true を返して vanilla の行へ進む。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean offlineLogin(final ServerLoginPacketListenerImpl listener) {
        final Connection connection = listener.shifuConnection();

        if (velocity()) {
            listener.shifuVelocityLoginMessageId = ThreadLocalRandom.current().nextInt();
            connection.send(query(listener.shifuVelocityLoginMessageId));

            return false;
        }

        if (connection.spoofedUUID == null && connection.spoofedProfile == null) {
            return true;
        }

        verified(listener, offlineProfile(connection, listener.gameProfile.getName()));

        return false;
    }

// ProxyForwarding.offlineProfile @1.21.9..
    /** Paper(Spigot)の {@code createOfflineProfile}。転送された UUID と、名前が {@code \w{0,16}} のプロパティで作る。 */
    private static GameProfile offlineProfile(final Connection connection, final String name) {
        final UUID uuid = connection.spoofedUUID != null ? connection.spoofedUUID : UUIDUtil.createOfflinePlayerUUID(name);
        final ImmutableMultimap.Builder<String, Property> properties = ImmutableMultimap.builder();

        if (connection.spoofedProfile != null) {
            for (final Property property : connection.spoofedProfile) {
                if (PROP_PATTERN.matcher(property.name()).matches()) {
                    properties.put(property.name(), property);
                }
            }
        }

        return new GameProfile(uuid, name, new PropertyMap(properties.build()));
    }

// ProxyForwarding.offlineProfile @1.20.2..1.21.8
    /** Paper(Spigot)の {@code createOfflineProfile}。転送された UUID と、名前が {@code \w{0,16}} のプロパティで作る。 */
    private static GameProfile offlineProfile(final Connection connection, final String name) {
        final UUID uuid = connection.spoofedUUID != null ? connection.spoofedUUID : UUIDUtil.createOfflinePlayerUUID(name);
        final GameProfile profile = new GameProfile(uuid, name);

        if (connection.spoofedProfile != null) {
            for (final Property property : connection.spoofedProfile) {
                if (PROP_PATTERN.matcher(property.name()).matches()) {
                    profile.getProperties().put(property.name(), property);
                }
            }
        }

        return profile;
    }

// ProxyForwarding.query @1.19..1.19.2
    /** Velocity への問い合わせ。Paper と同じく、本文は求める転送のバージョンの 1 バイト。 */
    private static ClientboundCustomQueryPacket query(final int transactionId) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);

        return new ClientboundCustomQueryPacket(transactionId, VelocityProxy.PLAYER_INFO_CHANNEL, buf);
    }

// ProxyForwarding.query @1.17..1.18.2
    /** Velocity への問い合わせ。Paper と同じく本文は空(このバージョンの Paper は転送のバージョンを求めない)。 */
    private static ClientboundCustomQueryPacket query(final int transactionId) {
        return new ClientboundCustomQueryPacket(transactionId, VelocityProxy.PLAYER_INFO_CHANNEL, new FriendlyByteBuf(Unpooled.EMPTY_BUFFER));
    }

// ProxyForwarding.query @..1.16.5
    /**
     * Velocity への問い合わせ。Paper と同じく本文は空(このバージョンの Paper は転送のバージョンを求めない)。
     * このバージョンの vanilla の packet には番号と channel を渡すコンストラクタが無い(Paper が足している)ので、
     * vanilla の read に同じバイトを読ませて作る。送るバイトは Paper と同じ。
     */
    private static ClientboundCustomQueryPacket query(final int transactionId) {
        final FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
        wire.writeVarInt(transactionId);
        wire.writeResourceLocation(VelocityProxy.PLAYER_INFO_CHANNEL);
        final ClientboundCustomQueryPacket packet = new ClientboundCustomQueryPacket();

        try {
            packet.read(wire);
        } catch (final IOException impossible) {
            throw new IllegalStateException(impossible);
        }

        return packet;
    }

// ProxyForwarding.offlineProfile @1.19..1.19.2
    /** Paper(Spigot)の {@code initUUID}。転送された UUID と、名前が {@code \w{0,16}} の転送されたプロパティで作る。 */
    private static GameProfile offlineProfile(final Connection connection, final String name) {
        final UUID uuid = connection.spoofedUUID != null ? connection.spoofedUUID : UUIDUtil.createOfflinePlayerUUID(name);
        final GameProfile profile = new GameProfile(uuid, name);

        if (connection.spoofedProfile != null) {
            for (final Property property : connection.spoofedProfile) {
                if (PROP_PATTERN.matcher(property.getName()).matches()) {
                    profile.getProperties().put(property.getName(), property);
                }
            }
        }

        return profile;
    }

// ProxyForwarding.offlineProfile @1.19.3..1.20.1
    /** Paper(Spigot)の {@code initUUID}。転送された UUID と、名前が {@code \w{0,16}} のプロパティで作る。 */
    private static GameProfile offlineProfile(final Connection connection, final String name) {
        final UUID uuid = connection.spoofedUUID != null ? connection.spoofedUUID : UUIDUtil.createOfflinePlayerUUID(name);
        final GameProfile profile = new GameProfile(uuid, name);

        if (connection.spoofedProfile != null) {
            for (final Property property : connection.spoofedProfile) {
                if (PROP_PATTERN.matcher(property.getName()).matches()) {
                    profile.getProperties().put(property.getName(), property);
                }
            }
        }

        return profile;
    }

// ProxyForwarding.offlineProfile @1.16.5..1.18.2
    /** Paper(Spigot)の {@code initUUID}。転送された UUID と、名前が {@code \w{0,16}} の転送されたプロパティで作る。 */
    private static GameProfile offlineProfile(final Connection connection, final String name) {
        final UUID uuid = connection.spoofedUUID != null ? connection.spoofedUUID : Player.createPlayerUUID(name);
        final GameProfile profile = new GameProfile(uuid, name);

        if (connection.spoofedProfile != null) {
            for (final Property property : connection.spoofedProfile) {
                if (PROP_PATTERN.matcher(property.getName()).matches()) {
                    profile.getProperties().put(property.getName(), property);
                }
            }
        }

        return profile;
    }

// ProxyForwarding.offlineProfile @..1.16.4
    /** Paper(Spigot)の {@code initUUID}。転送された UUID と、転送されたプロパティで作る。 */
    private static GameProfile offlineProfile(final Connection connection, final String name) {
        final UUID uuid = connection.spoofedUUID != null ? connection.spoofedUUID : Player.createPlayerUUID(name);
        final GameProfile profile = new GameProfile(uuid, name);

        if (connection.spoofedProfile != null) {
            for (final Property property : connection.spoofedProfile) {
                profile.getProperties().put(property.getName(), property);
            }
        }

        return profile;
    }

// ProxyForwarding.onlineLogin @1.19.3..1.20.1
    /**
     * Velocity を使う設定なのに問い合わせを送っていなければ(online-mode が true で、プロキシを通らずに来た)、
     * Paper と同じ文で切る。認証サーバーで確かめた直後(handleKey の担い手。Paper の LoginHandler.fireEvents の頭)。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean onlineLogin(final ServerLoginPacketListenerImpl listener) {
        if (listener.shifuVelocityLoginMessageId == -1 && velocity()) {
            listener.disconnect(Component.literal(NEEDS_VELOCITY));

            return false;
        }

        return true;
    }

// ProxyForwarding.onlineLogin @1.20.2..1.21.1
    /**
     * Velocity を使う設定なのに問い合わせを送っていなければ(online-mode が true で、プロキシを通らずに来た)、
     * Paper と同じ文で切る。startClientVerification の頭(どの道でもここを通る。Velocity の返事で進めたときは番号があるので通る)。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean onlineLogin(final ServerLoginPacketListenerImpl listener) {
        if (listener.shifuVelocityLoginMessageId == -1 && velocity()) {
            listener.disconnect(Component.literal(NEEDS_VELOCITY));

            return false;
        }

        return true;
    }

// ProxyForwarding.onlineLogin @1.21.3..
    /**
     * 認証サーバーで確かめた login(handleKey のスレッド)。Velocity を使う設定なのに問い合わせを送っていなければ
     * (online-mode が true で、プロキシを通らずに来た)、Paper と同じ文で切る。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean onlineLogin(final ServerLoginPacketListenerImpl listener) {
        if (listener.shifuVelocityLoginMessageId == -1 && velocity()) {
            listener.disconnect(Component.literal(NEEDS_VELOCITY));

            return false;
        }

        return true;
    }

// ProxyForwarding.onlineLogin @..1.19.2
    /**
     * Velocity を使う設定なのに問い合わせを送っていなければ(online-mode が true で、プロキシを通らずに来た)、
     * Paper と同じ文で切る。認証サーバーで確かめた直後(handleKey の担い手。Paper の LoginHandler.fireEvents の頭)。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean onlineLogin(final ServerLoginPacketListenerImpl listener) {
        if (listener.shifuVelocityLoginMessageId == -1 && velocity()) {
            kick(listener, NEEDS_VELOCITY);

            return false;
        }

        return true;
    }

// ProxyForwarding.forwarded @1.19.3..1.21.1
    /** Velocity の返事の本文を確かめ、IP アドレスを入れてプロフィールを読む。切ったら null。 */
    private static GameProfile forwarded(final ServerLoginPacketListenerImpl listener, final FriendlyByteBuf buf) {
        if (!VelocityProxy.checkIntegrity(buf)) {
            listener.disconnect(Component.literal("Unable to verify player details"));

            return null;
        }

        final int version = buf.readVarInt();

        if (version > VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION) {
            throw new IllegalStateException("Unsupported forwarding version " + version + ", wanted upto " + VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));

        return VelocityProxy.createProfile(buf);
    }

// ProxyForwarding.offlineLogin @1.20.2..1.21.1
    /**
     * オフラインの login。vanilla が名前からオフラインのプロフィールを作って先へ進む直前。
     *
     * <p>Velocity を使うなら問い合わせを送り、返事({@code queryAnswer})を待つ。
     * handshake で UUID かプロパティが入っていれば、それで作ったプロフィールで先へ進める
     * (Paper の {@code createOfflineProfile})。どちらでもなければ true を返して vanilla の行へ進む。
     *
     * @param name 求められた名前(vanilla の {@code requestedUsername}。パッケージ内なので rule から渡す)
     * @return vanilla の行へ進んでよいか
     */
    public static boolean offlineLogin(final ServerLoginPacketListenerImpl listener, final String name) {
        final Connection connection = listener.shifuConnection();

        if (velocity()) {
            listener.shifuVelocityLoginMessageId = ThreadLocalRandom.current().nextInt();
            connection.send(new ClientboundCustomQueryPacket(listener.shifuVelocityLoginMessageId,
                    new PlayerInfoQuery(VelocityProxy.PLAYER_INFO_CHANNEL, VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION)));

            return false;
        }

        if (connection.spoofedUUID == null && connection.spoofedProfile == null) {
            return true;
        }

        verified(listener, offlineProfile(connection, name));

        return false;
    }

// ProxyForwarding.offlineLogin @1.19.3..1.20.1
    /**
     * オフラインの login。vanilla が受け入れ(READY_TO_ACCEPT)へ進む直前。
     *
     * <p>Velocity を使うなら問い合わせを送り、返事({@code queryAnswer})を待つ。
     * handshake で UUID かプロパティが入っていれば、それで作ったプロフィールで受け入れへ進める
     * (Paper の {@code initUUID})。どちらでもなければ true を返して vanilla の行へ進む。
     *
     * @param name 求められた名前(hello の packet の名前)
     * @return vanilla の行へ進んでよいか
     */
    public static boolean offlineLogin(final ServerLoginPacketListenerImpl listener, final String name) {
        final Connection connection = listener.shifuConnection();

        if (velocity()) {
            listener.shifuVelocityLoginMessageId = ThreadLocalRandom.current().nextInt();
            final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeByte(VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);
            connection.send(new ClientboundCustomQueryPacket(listener.shifuVelocityLoginMessageId, VelocityProxy.PLAYER_INFO_CHANNEL, buf));

            return false;
        }

        if (connection.spoofedUUID == null && connection.spoofedProfile == null) {
            return true;
        }

        verified(listener, offlineProfile(connection, name));

        return false;
    }

// ProxyForwarding.queryAnswerRead @1.20.2..
    /**
     * 問い合わせの返事を復号するところ({@code read}。番号を読んで readPayload へ渡す直前)。vanilla が本文を捨てる前に写しを取る。
     * readPayload の中ではないのは、Fabric API が readPayload の頭で返し、handleCustomQueryPacket の頭で
     * 自分の問い合わせでない返事の本文を読み捨てるため(どちらもここより後)。
     * 読むだけで reader index は動かさない。Velocity を使わない設定なら何もしない。
     */
    public static void queryAnswerRead(final int transactionId, final FriendlyByteBuf input) {
        if (!velocity()) {
            return;
        }

        final int length = input.readableBytes();

        if (length > MAX_QUERY_ANSWER) {
            // vanilla の readUnknownPayload がこのあと例外にする
            DECODED.remove();

            return;
        }

        final byte[] data = new byte[length];
        input.getBytes(input.readerIndex(), data);
        DECODED.set(new QueryAnswer(transactionId, data));
    }

// ProxyForwarding.queryAnswer @1.21.3..26.3
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、先へ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが新しすぎれば Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryAnswerPacket packet) {
        if (!velocity()) {
            return true;
        }

        final QueryAnswer answer = DECODED.get();
        DECODED.remove();

        if (packet.transactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        // 先頭の 1 バイトは本文の有無(FriendlyByteBuf.readNullable と同じ読み方)
        if (answer == null || answer.transactionId() != packet.transactionId() || answer.data().length == 0 || answer.data()[0] == 0) {
            listener.disconnect(Component.literal(NEEDS_VELOCITY));

            return false;
        }

        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(answer.data(), 1, answer.data().length - 1));

        if (!VelocityProxy.checkIntegrity(buf)) {
            listener.disconnect(Component.literal("Unable to verify player details"));

            return false;
        }

        final int version = buf.readVarInt();

        if (version > VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION) {
            throw new IllegalStateException("Unsupported forwarding version " + version + ", wanted upto " + VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));
        listener.authenticatedProfile = VelocityProxy.createProfile(buf);
        verified(listener, listener.authenticatedProfile);

        return false;
    }

// ProxyForwarding.queryAnswer @1.20.2..1.21.1
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、先へ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが新しすぎれば Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryAnswerPacket packet) {
        if (!velocity()) {
            return true;
        }

        final QueryAnswer answer = DECODED.get();
        DECODED.remove();

        if (packet.transactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        // 先頭の 1 バイトは本文の有無(FriendlyByteBuf.readNullable と同じ読み方)
        if (answer == null || answer.transactionId() != packet.transactionId() || answer.data().length == 0 || answer.data()[0] == 0) {
            listener.disconnect(Component.literal(NEEDS_VELOCITY));

            return false;
        }

        final GameProfile profile = forwarded(listener,
                new FriendlyByteBuf(Unpooled.wrappedBuffer(answer.data(), 1, answer.data().length - 1)));

        if (profile != null) {
            verified(listener, profile);
        }

        return false;
    }

// ProxyForwarding.queryAnswer @1.19.3..1.20.1
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが新しすぎれば Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryPacket packet) {
        if (!velocity() || packet.getTransactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        final FriendlyByteBuf buf = packet.getData();

        if (buf == null) {
            listener.disconnect(Component.literal(NEEDS_VELOCITY));

            return false;
        }

        final GameProfile profile = forwarded(listener, buf);

        if (profile != null) {
            verified(listener, profile);
        }

        return false;
    }

// ProxyForwarding.queryAnswer @1.19.2
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが合わなければ Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryPacket packet) {
        if (!velocity() || packet.getTransactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        final FriendlyByteBuf buf = packet.getData();

        if (buf == null) {
            kick(listener, NEEDS_VELOCITY);

            return false;
        }

        if (!VelocityProxy.checkIntegrity(buf)) {
            kick(listener, "Unable to verify player details");

            return false;
        }

        final int version = buf.readVarInt();

        if (version > VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION) {
            throw new IllegalStateException("Unsupported forwarding version " + version + ", wanted upto " + VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));
        final GameProfile profile = VelocityProxy.createProfile(buf);

        // Paper と同じく、鍵を確かめられなければ切るが、そのあとも受け入れへ進める(切った接続はそこで止まる)
        if (version >= VelocityProxy.MODERN_FORWARDING_WITH_KEY_V2) {
            final ProfilePublicKey.Data key = VelocityProxy.readForwardedKey(buf);
            final UUID signer = VelocityProxy.readSignerUuidOrElse(buf, profile.getId());

            if (!listener.shifuForwardedKey(key, signer)) {
                kick(listener, "Unable to validate forwarded player key");
            }
        }

        verified(listener, profile);

        return false;
    }

// ProxyForwarding.queryAnswer @1.19.1
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが合わなければ Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryPacket packet) {
        if (!velocity() || packet.getTransactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        final FriendlyByteBuf buf = packet.getData();

        if (buf == null) {
            kick(listener, NEEDS_VELOCITY);

            return false;
        }

        if (!VelocityProxy.checkIntegrity(buf)) {
            kick(listener, "Unable to verify player details");

            return false;
        }

        final int version = buf.readVarInt();

        if (version > VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION) {
            throw new IllegalStateException("Unsupported forwarding version " + version + ", wanted upto " + VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));
        final GameProfile profile = VelocityProxy.createProfile(buf);

        // Paper と同じく、鍵を確かめられなければ切るが、そのあとも受け入れへ進める(切った接続はそこで止まる)
        if (version >= VelocityProxy.MODERN_FORWARDING_WITH_KEY) {
            if (!listener.shifuForwardedKey(VelocityProxy.readForwardedKey(buf), profile.getId())) {
                kick(listener, "Unable to validate forwarded player key");
            }
        }

        verified(listener, profile);

        return false;
    }

// ProxyForwarding.queryAnswer @1.19
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが合わなければ Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryPacket packet) {
        if (!velocity() || packet.getTransactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        final FriendlyByteBuf buf = packet.getData();

        if (buf == null) {
            kick(listener, NEEDS_VELOCITY);

            return false;
        }

        if (!VelocityProxy.checkIntegrity(buf)) {
            kick(listener, "Unable to verify player details");

            return false;
        }

        final int version = buf.readVarInt();

        if (version > VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION) {
            throw new IllegalStateException("Unsupported forwarding version " + version + ", wanted upto " + VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));
        final GameProfile profile = VelocityProxy.createProfile(buf);

        // Paper と同じく、鍵を確かめられなければ切るが、そのあとも受け入れへ進める(切った接続はそこで止まる)
        if (version >= VelocityProxy.MODERN_FORWARDING_WITH_KEY) {
            if (!listener.shifuForwardedKey(VelocityProxy.readForwardedKey(buf))) {
                kick(listener, "Unable to validate forwarded player key");
            }
        }

        verified(listener, profile);

        return false;
    }

// ProxyForwarding.queryAnswer @1.17..1.18.2
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが合わなければ Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryPacket packet) {
        if (!velocity() || packet.getTransactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        final FriendlyByteBuf buf = packet.getData();

        if (buf == null) {
            kick(listener, NEEDS_VELOCITY);

            return false;
        }

        if (!VelocityProxy.checkIntegrity(buf)) {
            kick(listener, "Unable to verify player details");

            return false;
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));
        final GameProfile profile = VelocityProxy.createProfile(buf);

        verified(listener, profile);

        return false;
    }

// ProxyForwarding.queryAnswer @1.16.5
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが合わなければ Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryPacket packet) {
        if (!velocity()) {
            return true;
        }

        // このバージョンの vanilla の packet には番号と本文の読み口が無い(Paper が足している)ので、vanilla の write で写して読む
        final FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());

        try {
            packet.write(wire);
        } catch (final IOException impossible) {
            throw new IllegalStateException(impossible);
        }

        if (wire.readVarInt() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        final FriendlyByteBuf buf = wire.readBoolean() ? wire : null;

        if (buf == null) {
            kick(listener, NEEDS_VELOCITY);

            return false;
        }

        if (!VelocityProxy.checkIntegrity(buf)) {
            kick(listener, "Unable to verify player details");

            return false;
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));
        final GameProfile profile = VelocityProxy.createProfile(buf);

        verified(listener, profile);

        return false;
    }

// ProxyForwarding.queryAnswer @..1.16.4
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが合わなければ Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryPacket packet) {
        if (!velocity()) {
            return true;
        }

        // このバージョンの vanilla の packet には番号と本文の読み口が無い(Paper が足している)ので、vanilla の write で写して読む
        final FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());

        try {
            packet.write(wire);
        } catch (final IOException impossible) {
            throw new IllegalStateException(impossible);
        }

        if (wire.readVarInt() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        final FriendlyByteBuf buf = wire.readBoolean() ? wire : null;

        if (buf == null) {
            kick(listener, NEEDS_VELOCITY);

            return false;
        }

        if (!VelocityProxy.checkIntegrity(buf)) {
            kick(listener, "Unable to verify player details");

            return false;
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), ((InetSocketAddress) connection.getRemoteAddress()).getPort());
        final GameProfile profile = VelocityProxy.createProfile(buf);

        verified(listener, profile);

        return false;
    }

// ProxyForwarding.queryAnswer @26.4.1..
    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて IP アドレスとプロフィールを入れ、先へ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送のバージョンが新しすぎれば Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
     *
     * @return vanilla の行(想定外の返事として切る)へ進んでよいか
     */
    public static boolean queryAnswer(final ServerLoginPacketListenerImpl listener, final ServerboundCustomQueryAnswerPacket packet) {
        if (!velocity()) {
            return true;
        }

        final QueryAnswer answer = DECODED.get();
        DECODED.remove();

        if (packet.transactionId() != listener.shifuVelocityLoginMessageId) {
            return true;
        }

        // 先頭の 1 バイトは本文の有無(FriendlyByteBuf.readNullable と同じ読み方)
        if (answer == null || answer.transactionId() != packet.transactionId() || answer.data().length == 0 || answer.data()[0] == 0) {
            listener.disconnect(Component.literal(NEEDS_VELOCITY));

            return false;
        }

        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(answer.data(), 1, answer.data().length - 1));

        if (!VelocityProxy.checkIntegrity(buf)) {
            listener.disconnect(Component.literal("Unable to verify player details"));

            return false;
        }

        final int version = buf.readVarInt();

        if (version > VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION) {
            throw new IllegalStateException("Unsupported forwarding version " + version + ", wanted upto " + VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);
        }

        final Connection connection = listener.shifuConnection();
        connection.address = new InetSocketAddress(VelocityProxy.readAddress(buf), port(connection.getRemoteAddress()));
        listener.resolvedUserProfile = VelocityProxy.createProfile(buf);
        verified(listener, listener.resolvedUserProfile);

        return false;
    }

// ProxyForwarding.verified @1.21.9..
    /**
     * 転送の値でプロフィールが決まったところ。Paper と同じ文をログに出し、AsyncPlayerPreLoginEvent を通して
     * ({@code ShifuEvents.preLogin}。登録が無ければすぐ true)vanilla の続きへ進める。
     */
    private static void verified(final ServerLoginPacketListenerImpl listener, final GameProfile profile) {
        LOGGER.info("UUID of player {} is {}", profile.name(), profile.id());

        if (ShifuEvents.preLogin(listener, profile)) {
            listener.shifuStartClientVerification(profile);
        }
    }

// ProxyForwarding.verified @1.21.3..1.21.8
    /**
     * 転送の値でプロフィールが決まったところ。Paper と同じ文をログに出し、AsyncPlayerPreLoginEvent を通して
     * ({@code ShifuEvents.preLogin}。登録が無ければすぐ true)vanilla の続きへ進める。
     */
    private static void verified(final ServerLoginPacketListenerImpl listener, final GameProfile profile) {
        LOGGER.info("UUID of player {} is {}", profile.getName(), profile.getId());

        if (ShifuEvents.preLogin(listener, profile)) {
            listener.shifuStartClientVerification(profile);
        }
    }

// ProxyForwarding.verified @1.20.2..1.21.1
    /**
     * 転送の値でプロフィールが決まったところ。Paper と同じ文をログに出し、vanilla の startClientVerification へ進める
     * (その頭で AsyncPlayerPreLoginEvent が出る。PlayerEvents.preLogin)。
     */
    private static void verified(final ServerLoginPacketListenerImpl listener, final GameProfile profile) {
        LOGGER.info("UUID of player {} is {}", profile.getName(), profile.getId());
        listener.shifuStartClientVerification(profile);
    }

// ProxyForwarding.verified @..1.20.1
    /**
     * 転送の値でプロフィールが決まったところ。Paper と同じ文をログに出し、受け入れへ進める
     * (tick の handleAcceptedLogin の頭で AsyncPlayerPreLoginEvent が出る。PlayerEvents.preLoginDeferred)。
     */
    private static void verified(final ServerLoginPacketListenerImpl listener, final GameProfile profile) {
        LOGGER.info("UUID of player {} is {}", profile.getName(), profile.getId());
        listener.shifuAcceptForwarded(profile);
    }
}
