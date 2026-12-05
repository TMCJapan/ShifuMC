// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import com.destroystokyo.paper.event.player.PlayerHandshakeEvent;
import com.destroystokyo.paper.proxy.VelocityProxy;
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.util.UUIDTypeAdapter;
import io.netty.buffer.Unpooled;
import io.papermc.paper.adventure.PaperAdventure;
import io.papermc.paper.configuration.GlobalConfiguration;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ClientboundLoginDisconnectPacket;
import net.minecraft.network.protocol.login.ServerboundCustomQueryPacket;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraft.world.entity.player.ProfilePublicKey;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.bukkit.craftbukkit.util.CraftChatMessage;
import org.spigotmc.SpigotConfig;

/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper 1.19.1 が vanilla の handshake と login に書き足している処理を、
 * 規則から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、住所、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の {@code proxies.velocity.enabled} が true なら
 *       Velocity の modern forwarding。false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code proxyOnline}: プロキシの online-mode。規則が名前から引けなかったときのオフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。規則は patches/events/proxy-login.rules)。Unix domain socket は無い。
 * PlayerHandshakeEvent が受けたあとの "Unknown data in login hostname" は、設定に関係なく Paper と同じに切る。
 * HAProxy の PROXY protocol は {@link ProxyProtocol}。
 * Paper は挨拶の packet のホスト名を書き換えるので、PlayerHandshakeEvent の {@code setServerHostname} が virtualHost にも効く。
 * ここは packet を書き換えないので virtualHost には効かない(BungeeCord の転送では virtualHost の作り方が NUL で切るので同じ値)。
 *
 * <p>読んだ位置(Paper 1.19.1、Paper-Server の HEAD:src/main/java):
 * net/minecraft/server/network/ServerHandshakePacketListenerImpl.java(handleIntention)、
 * net/minecraft/server/network/ServerLoginPacketListenerImpl.java(initUUID、handleHello、handleKey、LoginHandler.fireEvents、
 * handleCustomQueryPacket、disconnect(String))、com/destroystokyo/paper/proxy/VelocityProxy.java、io/papermc/paper/configuration/GlobalConfiguration.java(Proxies)
 */
public final class ProxyForwarding {
    /** Paper はこの文を ServerLoginPacketListenerImpl の LOGGER で出す。 */
    private static final Logger LOGGER = LogManager.getLogger(ServerLoginPacketListenerImpl.class);
    private static final Gson GSON = new Gson();

    // Paper の ServerHandshakePacketListenerImpl の HOST_PATTERN・PROP_PATTERN・BYPASS_HOSTCHECK と同じ
    private static final Pattern HOST_PATTERN = Pattern.compile("[0-9a-f\\.:]{0,45}");
    private static final Pattern PROP_PATTERN = Pattern.compile("\\w{0,16}");
    private static final boolean BYPASS_HOSTCHECK = Boolean.getBoolean("Paper.bypassHostCheck");

    private static final String NEEDS_VELOCITY = "This server requires you to connect with Velocity.";

    private ProxyForwarding() {
    }

    // ------------------------------------------------------------ 設定

    /** {@code proxies.velocity.enabled}。設定を読む前(起動の途中で来た接続)は false。 */
    private static boolean velocity() {
        final GlobalConfiguration config = GlobalConfiguration.get();

        return config != null && config.proxies.velocity.enabled;
    }

    /**
     * Paper の {@code isProxyOnlineMode()} のうちプロキシの項(BungeeCord か Velocity を使い、その online-mode が true)。
     * server.properties の online-mode の項は、呼ぶ側の vanilla の式が見る。既定の設定では false。
     */
    public static boolean proxyOnline() {
        final GlobalConfiguration config = GlobalConfiguration.get();

        return config != null && (SpigotConfig.bungee && config.proxies.bungeeCord.onlineMode
                || config.proxies.velocity.enabled && config.proxies.velocity.onlineMode);
    }

    /**
     * Paper の isProxyOnlineMode()。server.properties の online-mode か、プロキシの online-mode({@link #proxyOnline})。
     */
    private static boolean paperOnline() {
        return org.bukkit.Bukkit.getOnlineMode() || proxyOnline();
    }

    /**
     * 名前から UUID を Mojang に問い合わせるか。proxy-login = vanilla(既定)ではいつも true(vanilla のまま)。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})のときだけ問い合わせる(名前が空白だけなら問い合わせない)。
     * 問い合わせなければ、vanilla の続きが見つからなかったときと同じ道でオフラインの UUID を作る。
     * 読んだ位置(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/net/minecraft/server/players/GameProfileCache.java:109
     */
    public static boolean nameLookup(final String name) {
        return !ShifuBootstrap.paperProxyLogin || !org.apache.commons.lang3.StringUtils.isBlank(name) && paperOnline();
    }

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

    /**
     * 名前の字の検査(vanilla の検査のあと)。proxy-login = vanilla(既定)では何もしない。paper のときは Paper と同じく、
     * online-mode({@link #paperOnline})で performUsernameValidation が true なら、英数字と _ と . の
     * 16 字までに収まらない名前を "Failed to verify username!" で切る。
     * 読んだ位置(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:301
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

    /**
     * 同じ名前で UUID の違うプレイヤーを切る(同じ UUID の人は vanilla が切る)。proxy-login = vanilla(既定)では何もしない。
     * paper のときは Paper と同じく、online-mode({@link #paperOnline})なら名前を大文字と小文字を区別せずに比べる。
     * login-event も paper なら、PlayerLoginEvent の前に切った人({@link #sameNameLogin})と、そこで PlayerKickEvent が
     * 取り消された人は切り直さない。
     * 読んだ位置(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/net/minecraft/server/players/PlayerList.java:721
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

    /**
     * login-event = paper の loginKickDuplicate が、同じ UUID の人と一緒に切る相手か。proxy-login = vanilla(既定)では
     * いつも false。paper のときは Paper の canPlayerLogin と同じく、online-mode({@link #paperOnline})なら
     * 名前を大文字と小文字を区別せずに比べる。
     * 読んだ位置(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/net/minecraft/server/players/PlayerList.java:721
     */
    static boolean sameNameLogin(final net.minecraft.server.level.ServerPlayer player, final GameProfile profile) {
        return ShifuBootstrap.paperProxyLogin && paperOnline()
                && player.getGameProfile().getName().equalsIgnoreCase(profile.getName());
    }

    /** Paper の {@code ServerLoginPacketListenerImpl.disconnect(String)} と同じ形で切る。 */
    private static void kick(final ServerLoginPacketListenerImpl listener, final String message) {
        listener.disconnect(CraftChatMessage.fromString(message, true)[0]);
    }

    // ------------------------------------------------------------ handshake

    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後(handleIntention の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、住所・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、住所、UUID、プロパティの JSON)を読み、
     * 形が違えば Paper と同じ文で切る。
     *
     * <p>この版の Paper は、そのあとで ServerLoginPacketListenerImpl.hostname に(書き換えたホスト名):port を入れる。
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
            // 読んだ位置(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/net/minecraft/server/network/ServerHandshakePacketListenerImpl.java:142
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

    /** Paper と同じく ServerLoginPacketListenerImpl.hostname に(ホスト名):port を入れる(listener は直前に置いたもの)。 */
    private static void loginHostname(final Connection connection, final String host, final int port) {
        ((ServerLoginPacketListenerImpl) connection.getPacketListener()).hostname = host + ":" + port;
    }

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

    private static void disconnect(final Connection connection, final Component message) {
        connection.send(new ClientboundLoginDisconnectPacket(message));
        connection.disconnect(message);
    }

    private static int port(final SocketAddress socket) {
        return socket instanceof InetSocketAddress inet ? inet.getPort() : 0;
    }

    // ------------------------------------------------------------ login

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

    /** Velocity への問い合わせ。Paper と同じく、本文は求める転送の版の 1 バイト。 */
    private static ClientboundCustomQueryPacket query(final int transactionId) {
        final FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(VelocityProxy.MAX_SUPPORTED_FORWARDING_VERSION);

        return new ClientboundCustomQueryPacket(transactionId, VelocityProxy.PLAYER_INFO_CHANNEL, buf);
    }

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

    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて住所とプロフィールを入れ、受け入れへ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 転送の版が合わなければ Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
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

    /**
     * 転送の値でプロフィールが決まったところ。Paper と同じ文をログに出し、受け入れへ進める
     * (tick の handleAcceptedLogin の頭で AsyncPlayerPreLoginEvent が出る。PlayerEvents.preLoginDeferred)。
     */
    private static void verified(final ServerLoginPacketListenerImpl listener, final GameProfile profile) {
        LOGGER.info("UUID of player {} is {}", profile.getName(), profile.getId());
        listener.shifuAcceptForwarded(profile);
    }
}
