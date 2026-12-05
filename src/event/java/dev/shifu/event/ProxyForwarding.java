// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import com.destroystokyo.paper.event.player.PlayerHandshakeEvent;
import com.destroystokyo.paper.proxy.VelocityProxy;
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.util.UndashedUuid;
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
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;
import net.minecraft.network.protocol.login.custom.CustomQueryPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Services;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spigotmc.SpigotConfig;

/**
 * プロキシ(BungeeCord / Velocity)からの転送。Paper が vanilla の handshake と login に書き足している処理を、
 * 規則から呼ぶ形に写した(patches/events/proxy.rules)。
 *
 * <p>何で動くか:
 * <ul>
 *   <li>{@code handshake}: PlayerHandshakeEvent に登録があれば出す。spigot.yml の {@code settings.bungeecord} が true なら
 *       ホスト名に載った転送の値(ホスト名、住所、UUID、プロパティ)を接続に入れる</li>
 *   <li>{@code offlineLogin} / {@code queryAnswer} / {@code onlineLogin}: paper-global.yml の
 *       {@code proxies.velocity.enabled} が true なら Velocity の modern forwarding。
 *       false でも、上で UUID かプロパティが入っていれば、それでプロフィールを作る</li>
 *   <li>{@code enforceSecureProfile} / {@code proxyOnline}: プロキシの online-mode({@code proxies.bungee-cord.online-mode}、
 *       {@code proxies.velocity.online-mode})。規則が enforce-secure-profile と、名前から引けなかったときの
 *       オフラインの UUID の判定に足す</li>
 * </ul>
 *
 * <p><b>設定が既定(どちらも false)で PlayerHandshakeEvent に登録が無ければ、どれも何もせずに vanilla の行へ戻る。</b>
 * 接続に何も入れないので、そのあとの vanilla の処理も変わらない。
 *
 * <p>Paper が設定に関係なく足している処理(bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理)は、
 * vanilla の動作を変えるので、shifu.properties の proxy-login = paper のときだけ入れる
 * ({@link ShifuBootstrap#paperProxyLogin}。規則は patches/events/proxy-login.rules)。Unix domain socket は無い。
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
public final class ProxyForwarding {
    /** Paper はこの文を ServerLoginPacketListenerImpl の LOGGER で出す。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerLoginPacketListenerImpl.class);
    private static final Gson GSON = new Gson();

    // Paper の ServerHandshakePacketListenerImpl の HOST_PATTERN・PROP_PATTERN・BYPASS_HOSTCHECK と同じ
    private static final Pattern HOST_PATTERN = Pattern.compile("[0-9a-f\\.:]{0,45}");
    private static final Pattern PROP_PATTERN = Pattern.compile("\\w{0,16}");
    private static final boolean BYPASS_HOSTCHECK = Boolean.getBoolean("Paper.bypassHostCheck");

    private static final String NEEDS_VELOCITY = "This server requires you to connect with Velocity.";

    /** vanilla の ServerboundCustomQueryAnswerPacket.MAX_PAYLOAD_SIZE(private)と同じ。 */
    private static final int MAX_QUERY_ANSWER = 1048576;

    /**
     * 復号したスレッドが、その packet が {@code handleCustomQueryPacket} に着くまでの間だけ持つ返事の本文。
     * 復号と handler は同じスレッドの同じ呼び出しの中で続く(PluginMessages と同じ前提)。
     * 番号も控え、着いた packet の番号と違えば使わない。
     */
    private static final ThreadLocal<QueryAnswer> DECODED = new ThreadLocal<>();

    /** 返事の番号と、番号のあとの残りのバイト(先頭は本文の有無の 1 バイト)。 */
    private record QueryAnswer(int transactionId, byte[] data) {
    }

    /**
     * Velocity への問い合わせの本文。Paper の {@code ClientboundCustomQueryPacket.PlayerInfoChannelPayload} は
     * 版の 1 バイトを書いた buffer を写す。同じバイトを書く。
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
     * 読んだ位置(Paper 1.20.2): Paper-Server@5fcded562 src/main/java/net/minecraft/server/players/GameProfileCache.java:97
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
     * 読んだ位置(Paper 1.20.2): Paper-Server@5fcded562 src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:163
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
     * 読んだ位置(Paper 1.20.2): Paper-Server@5fcded562 src/main/java/net/minecraft/server/players/PlayerList.java:709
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
     * 読んだ位置(Paper 1.20.2): Paper-Server@5fcded562 src/main/java/net/minecraft/server/players/PlayerList.java:709
     */
    static boolean sameNameLogin(final net.minecraft.server.level.ServerPlayer player, final GameProfile profile) {
        return ShifuBootstrap.paperProxyLogin && paperOnline()
                && player.getGameProfile().getName().equalsIgnoreCase(profile.getName());
    }

    /**
     * enforce-secure-profile(DedicatedServer.enforceSecureProfile の vanilla の式の前)。Paper は server.properties の
     * online-mode の代わりに {@code isProxyOnlineMode()} を見るので、online-mode が false でもプロキシが online-mode なら
     * 署名を求める。その場合だけ true を返す。false なら呼ぶ側は vanilla の式へ進む。
     *
     * @param enforce server.properties の enforce-secure-profile
     * @param services vanilla の {@code MinecraftServer.services}(protected なので規則から渡す)
     */
    public static boolean enforceSecureProfile(final boolean enforce, final Services services) {
        return proxyOnline() && enforce && services.profileKeySignatureValidator() != null;
    }

    // ------------------------------------------------------------ handshake

    /**
     * PlayerHandshakeEvent と BungeeCord の IP 転送。vanilla が login の listener を置いた直後({@code handleIntention} の LOGIN)。
     *
     * <p>PlayerHandshakeEvent は、BungeeCord が無効なら取り消した状態で出す(Paper と同じ)。プラグインが取り消しを
     * 外したら、住所・UUID・プロパティを受け取り、BungeeCord の読み取りはしない。
     * BungeeCord が有効なら、ホスト名を {@code \0} で分けた 3 つか 4 つ(ホスト名、住所、UUID、プロパティの JSON)を読み、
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
            // 読んだ位置(Paper 1.20.2): Paper-Server@5fcded562 src/main/java/net/minecraft/server/network/ServerHandshakePacketListenerImpl.java:152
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

    private static void disconnect(final Connection connection, final Component message) {
        connection.send(new ClientboundLoginDisconnectPacket(message));
        connection.disconnect(message);
    }

    private static int port(final SocketAddress socket) {
        return socket instanceof InetSocketAddress inet ? inet.getPort() : 0;
    }

    // ------------------------------------------------------------ login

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

    /** Velocity の返事の本文を確かめ、住所を入れてプロフィールを読む。切ったら null。 */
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

    /**
     * オフラインの login。vanilla が名前からオフラインのプロフィールを作って先へ進む直前。
     *
     * <p>Velocity を使うなら問い合わせを送り、返事({@code queryAnswer})を待つ。
     * handshake で UUID かプロパティが入っていれば、それで作ったプロフィールで先へ進める
     * (Paper の {@code createOfflineProfile})。どちらでもなければ true を返して vanilla の行へ進む。
     *
     * @param name 求められた名前(vanilla の {@code requestedUsername}。パッケージ内なので規則から渡す)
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

    /**
     * 問い合わせの返事({@code handleCustomQueryPacket} の頭)。Velocity の問い合わせへの返事なら、
     * 署名を確かめて住所とプロフィールを入れ、先へ進める。Paper と同じ文で切るのは、本文が無いとき
     * ("This server requires you to connect with Velocity.")と、署名が合わないとき("Unable to verify player details")。
     * 版が新しすぎれば Paper と同じく例外を投げる(vanilla の接続の例外処理が切る)。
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

    /**
     * 転送の値でプロフィールが決まったところ。Paper と同じ文をログに出し、vanilla の startClientVerification へ進める
     * (その頭で AsyncPlayerPreLoginEvent が出る。PlayerEvents.preLogin)。
     */
    private static void verified(final ServerLoginPacketListenerImpl listener, final GameProfile profile) {
        LOGGER.info("UUID of player {} is {}", profile.getName(), profile.getId());
        listener.shifuStartClientVerification(profile);
    }
}
