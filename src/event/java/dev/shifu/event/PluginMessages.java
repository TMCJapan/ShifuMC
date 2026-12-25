// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.nio.charset.StandardCharsets;
// @1.20.2..
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
// @end

// @1.20.2..
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import net.minecraft.network.Connection;
// @end
import net.minecraft.network.FriendlyByteBuf;
// @1.20.5..
import net.minecraft.network.HandlerNames;
// @1.20.2..
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
// @1.20.5..
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
// @1.20.2..
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
// @1.21.11..
import net.minecraft.resources.Identifier;
// @..1.20.1
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
// @..1.21.10
import net.minecraft.resources.ResourceLocation;
// @1.20.2..
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
// @..1.20.1
import net.minecraft.server.network.ServerGamePacketListenerImpl;
// @end

// dev.shifu.event.PluginMessages @..1.20.1
/**
 * プラグインメッセージ(Bukkit の Messenger)の受け口。
 *
 * <p>このバージョンの {@code ServerboundCustomPayloadPacket} は本文を自分で持っている({@code getData})ので、
 * 新しいバージョンのように復号の途中で本文の控えを取る仕組みは要らない。
 *
 * <p><b>プラグインが 1 つも入っていなければ何もしない。</b>そのときに実行されるバイトコードは vanilla と同じ。
 */
// dev.shifu.event.PluginMessages @1.20.2..1.20.4
/**
 * プラグインメッセージ(Bukkit の Messenger)の受け口。
 *
 * <p>vanilla の {@code ServerCommonPacketListenerImpl.handleCustomPayload} は空で、
 * {@code ServerboundCustomPayloadPacket.readUnknownPayload} は本文を {@code skipBytes} で捨てる。
 * Paper は本文を UnknownPayload(Paper が足した record)に入れるが、Shifu は vanilla の行を触らないので、
 * <b>捨てる直前に控えを取る</b>形にする({@code remember})。読むだけで reader index は動かさないので、
 * vanilla の {@code skipBytes} は同じ量を飛ばす。
 *
 * <p>控えは復号したスレッドの中に置き、同じ packet が次の handler に着いたところで、その packet と
 * 組にして接続ごとの列へ移す({@code afterDecode})。復号と、その packet が handler に着くのは同じスレッドの
 * 同じ呼び出しの中なので、別の接続の分と混ざらない。取り出すときも packet で引く({@code take})。
 * 順番だけで対応させていたときは、取り出さずに戻る経路(設定フェーズ、本文 0 バイト)があるたびに
 * 以降の本文が 1 つずつずれていた。
 *
 * <p><b>プラグインが 1 つも入っていなければ何もしない。</b>そのときに実行されるバイトコードは vanilla と同じ。
 */
// dev.shifu.event.PluginMessages @1.20.5..
/**
 * プラグインメッセージ(Bukkit の Messenger)の受け口。
 *
 * <p>vanilla の {@code ServerCommonPacketListenerImpl.handleCustomPayload} は空で、
 * {@code DiscardedPayload} の codec は本文を {@code skipBytes} で捨てる。Paper は record に
 * {@code byte[] data} を足して codec を書き換えているが、Shifu は vanilla の行を触らないので、
 * <b>捨てる直前に控えを取る</b>形にする({@code remember})。読むだけで reader index は動かさないので、
 * vanilla の {@code skipBytes} は同じ量を飛ばす。
 *
 * <p>控えは復号したスレッドの中に置き、同じ packet が次の handler に着いたところで、その packet と
 * 組にして接続ごとの列へ移す({@code afterDecode})。復号と、その packet が handler に着くのは同じスレッドの
 * 同じ呼び出しの中なので、別の接続の分と混ざらない。取り出すときも packet で引く({@code take})。
 * 順番だけで対応させていたときは、取り出さずに戻る経路(設定フェーズ、本文 0 バイト)があるたびに
 * 以降の本文が 1 つずつずれていた。
 *
 * <p><b>プラグインが 1 つも入っていなければ何もしない。</b>そのときに実行されるバイトコードは vanilla と同じ。
 */
public final class PluginMessages {
// PluginMessages.REGISTER @1.21.11..
    private static final Identifier REGISTER = Identifier.withDefaultNamespace("register");
// PluginMessages.REGISTER @1.21.7..1.21.10
    private static final ResourceLocation REGISTER = ResourceLocation.withDefaultNamespace("register");
// PluginMessages.REGISTER @..1.20.1
    private static final ResourceLocation REGISTER = new ResourceLocation("register");
// PluginMessages.UNREGISTER @1.21.11..
    private static final Identifier UNREGISTER = Identifier.withDefaultNamespace("unregister");
// PluginMessages.UNREGISTER @1.21.7..1.21.10
    private static final ResourceLocation UNREGISTER = ResourceLocation.withDefaultNamespace("unregister");
// PluginMessages.UNREGISTER @..1.20.1
    private static final ResourceLocation UNREGISTER = new ResourceLocation("unregister");

// PluginMessages.DECODED @1.20.2..
    /** 復号したスレッドが、次の handler に渡すまでの間だけ持つ控え。 */
    private static final ThreadLocal<Deque<byte[]>> DECODED = ThreadLocal.withInitial(ArrayDeque::new);

// PluginMessages.PENDING @1.20.2..1.21.6
    /** 接続ごとの控えの列(packet と本文の組)と、設定フェーズで受けたチャンネルの登録と名乗り。 */
    private static final Map<Connection, Deque<Pending>> PENDING = new ConcurrentHashMap<>();

// PluginMessages.PENDING @1.21.7..
    /** 接続ごとの控えの列(packet と本文の組)と、登録しているチャンネル、クライアントの名乗り。 */
    private static final Map<Connection, Deque<Pending>> PENDING = new ConcurrentHashMap<>();
// PluginMessages.CHANNELS @1.20.2..
    private static final Map<Connection, Set<String>> CHANNELS = new ConcurrentHashMap<>();
// PluginMessages.BRANDS @1.20.2..
    private static final Map<Connection, String> BRANDS = new ConcurrentHashMap<>();

// PluginMessages.Pending @1.20.2..
    /** 復号した packet と、その本文の控え。 */
    private record Pending(Object packet, byte[] data) {
    }
// PluginMessages.BRAND @1.16.1..1.20.1
    private static final ResourceLocation BRAND = new ResourceLocation("brand");

    private PluginMessages() {
    }

    /** プラグインが 1 つでも入っているか。入っていなければ vanilla のまま何もしない。 */
    private static boolean enabled() {
        final net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();

        return server != null && server.server != null && server.server.getPluginManager().getPlugins().length != 0;
    }

// PluginMessages.remember @1.20.2..1.20.4
    /**
     * {@code readUnknownPayload} が本文を捨てる直前。読むだけで reader index は動かさない。
     *
     * @param buf    これから捨てられる本文が入っている buffer
     * @param length 本文の長さ(vanilla が数えた値)
     */
    public static void remember(final FriendlyByteBuf buf, final int length) {
        // 本文 0 バイトも控える。控えない packet があると、その packet の本文として次の控えを渡してしまう
        if (!enabled()) {
            return;
        }

        final byte[] data = new byte[length];
        buf.getBytes(buf.readerIndex(), data);

        final Deque<byte[]> queue = DECODED.get();

        // 次の handler が拾わなかった分(プレイヤーの接続以外)が溜まらないように上限を置く
        if (queue.size() >= 8) {
            queue.removeFirst();
        }

        queue.addLast(data);
    }

// PluginMessages.remember @1.20.5..
    /**
     * {@code DiscardedPayload} の codec が本文を捨てる直前。読むだけで reader index は動かさない。
     *
     * @param buf    これから捨てられる本文が入っている buffer
     * @param length 本文の長さ(vanilla が数えた値)
     */
    public static void remember(final FriendlyByteBuf buf, final int length) {
        // 本文 0 バイトも控える。控えない packet があると、その packet の本文として次の控えを渡してしまう
        if (!enabled()) {
            return;
        }

        final byte[] data = new byte[length];
        buf.getBytes(buf.readerIndex(), data);

        final Deque<byte[]> queue = DECODED.get();

        // 次の handler が拾わなかった分(プレイヤーの接続以外)が溜まらないように上限を置く
        if (queue.size() >= 8) {
            queue.removeFirst();
        }

        queue.addLast(data);
    }

// PluginMessages.afterDecode @1.20.2..
    /** 復号した packet が handler に着いたところ。控えを接続ごとの列へ移す。 */
    private static void afterDecode(final Connection connection, final Object message) {
        final Deque<byte[]> decoded = DECODED.get();

        if (decoded.isEmpty()) {
            return;
        }

        // 1 つの packet の復号で控えは 1 つ。前に残っているのは、復号の途中で落ちた packet の分
        final byte[] data = decoded.peekLast();
        decoded.clear();

        if (!(message instanceof ServerboundCustomPayloadPacket)) {
            return;
        }

        final Deque<Pending> queue = PENDING.computeIfAbsent(connection, key -> new ArrayDeque<>());

        synchronized (queue) {
            if (queue.size() >= 64) {
                queue.removeFirst();
            }

            queue.addLast(new Pending(message, data));
        }
    }

// PluginMessages.channelsFor @1.20.2..1.21.6
    /** 設定フェーズで登録されたチャンネル。本編の listener ができたところで {@link #joined} が CraftPlayer へ移す。 */
    public static Set<String> channelsFor(final Connection connection) {
        return CHANNELS.computeIfAbsent(connection, key -> java.util.concurrent.ConcurrentHashMap.newKeySet());
    }

// PluginMessages.channelsFor @1.21.7..
    /** その接続が登録しているチャンネル。設定フェーズと本編で同じものを使う。 */
    public static Set<String> channelsFor(final Connection connection) {
        return CHANNELS.computeIfAbsent(connection, key -> java.util.concurrent.ConcurrentHashMap.newKeySet());
    }

// PluginMessages.brandFor @1.21.7..26.1.2
    /**
     * 設定フェーズで受けたクライアントの名乗り。設定フェーズの listener に入れた値は本編の listener に
     * 移らないので、本編の {@code Player#getClientBrandName} が null になっていた。Paper は cookie に
     * 成分を足して引き継ぐが、vanilla の CommonListenerCookie には無いので、接続ごとに持ってコンストラクタで入れる。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerCommonPacketListenerImpl.java.patch
     * ({@code this.playerBrand = cookie.brandName()} と {@code createCookie})
     */
    public static String brandFor(final Connection connection) {
        return BRANDS.get(connection);
    }

// PluginMessages.brandFor @26.2..
    /**
     * 設定フェーズで受けたクライアントの名乗り。設定フェーズの listener に入れた値は本編の listener に
     * 移らないので、本編の {@code Player#getClientBrandName} が null になっていた。Paper は cookie に
     * 成分を足して引き継ぐが、vanilla の CommonListenerCookie には無いので、接続ごとに持ってコンストラクタで入れる。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerCommonPacketListenerImpl.java.patch
     * ({@code this.clientBrand = cookie.clientBrand()} と {@code createCookie})
     */
    public static String brandFor(final Connection connection) {
        return BRANDS.get(connection);
    }

// PluginMessages.joined @1.20.2..1.20.4
    /**
     * 本編の listener ができたところ(コンストラクタで {@code player.connection} を入れた直後)。
     * 設定フェーズで受けたチャンネルの登録と名乗りを、プレイヤーに入れる。
     *
     * <p>Paper 1.20.4 は設定フェーズの時点で ServerPlayer を作っていて、その CraftPlayer に直に
     * {@code addChannel} し、{@code clientBrandName} を入れる。vanilla は設定フェーズの終わりに
     * ServerPlayer を作るので、それまで接続ごとに持っておいてここで渡す。
     * PlayerRegisterChannelEvent もここで出る(Paper は設定フェーズの中で出す)。
     *
     * <p>読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/server/network/ServerCommonPacketListenerImpl.java:117-170
     * と ServerConfigurationPacketListenerImpl.java:132(getPlayerForLogin に設定フェーズの player を渡す)
     */
    public static void joined(final net.minecraft.server.network.ServerGamePacketListenerImpl listener) {
        final Set<String> channels = CHANNELS.remove(listener.connection);
        final String brand = BRANDS.remove(listener.connection);

        if (brand != null) {
            listener.player.clientBrandName = brand;
        }

        if (channels == null || channels.isEmpty()) {
            return;
        }

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        for (final String channel : channels) {
            try {
                bukkit.addChannel(channel);
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} を登録できない", channel, e);
            }
        }
    }

// PluginMessages.joined @1.20.5..1.21.1
    /**
     * 本編の listener ができたところ(コンストラクタで {@code player.connection} を入れた直後)。
     * 設定フェーズで受けたチャンネルの登録と名乗りを、プレイヤーに入れる。
     *
     * <p>Paper 1.20.6 は設定フェーズの時点で ServerPlayer を作っていて、その CraftPlayer に直に
     * {@code addChannel} し、{@code clientBrandName} を入れる。vanilla は設定フェーズの終わりに
     * ServerPlayer を作るので、それまで接続ごとに持っておいてここで渡す。
     * PlayerRegisterChannelEvent もここで出る(Paper は設定フェーズの中で出す)。
     *
     * <p>読んだ位置: Paper-Server@HEAD src/main/java/net/minecraft/server/network/ServerCommonPacketListenerImpl.java:150-172
     * と ServerConfigurationPacketListenerImpl.java:151(getPlayerForLogin に設定フェーズの player を渡す)
     */
    public static void joined(final net.minecraft.server.network.ServerGamePacketListenerImpl listener) {
        final Set<String> channels = CHANNELS.remove(listener.connection);
        final String brand = BRANDS.remove(listener.connection);

        if (brand != null) {
            listener.player.clientBrandName = brand;
        }

        if (channels == null || channels.isEmpty()) {
            return;
        }

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        for (final String channel : channels) {
            try {
                bukkit.addChannel(channel);
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} を登録できない", channel, e);
            }
        }
    }

// PluginMessages.joined @1.21.3
    /**
     * 本編の listener ができたところ(コンストラクタで {@code player.connection} を入れた直後)。
     * 設定フェーズで受けたチャンネルの登録と名乗りを、プレイヤーに入れる。
     *
     * <p>Paper 1.21.6 も 1.20.6 と同じく設定フェーズの時点で ServerPlayer を作っていて、その CraftPlayer に直に
     * {@code addChannel} し、{@code clientBrandName} を入れる。vanilla は設定フェーズの終わりに
     * ServerPlayer を作るので、それまで接続ごとに持っておいてここで渡す。
     * PlayerRegisterChannelEvent もここで出る(Paper は設定フェーズの中で出す)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerCommonPacketListenerImpl.java.patch
     * (1.21.6。{@code this.player.clientBrandName} と {@code addChannel})
     */
    public static void joined(final net.minecraft.server.network.ServerGamePacketListenerImpl listener) {
        final Set<String> channels = CHANNELS.remove(listener.connection);
        final String brand = BRANDS.remove(listener.connection);

        if (brand != null) {
            listener.player.clientBrandName = brand;
        }

        if (channels == null || channels.isEmpty()) {
            return;
        }

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        for (final String channel : channels) {
            try {
                bukkit.addChannel(channel);
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} を登録できない", channel, e);
            }
        }
    }

// PluginMessages.joined @1.21.4..1.21.6
    /**
     * 本編の listener ができたところ(コンストラクタで {@code player.connection} を入れた直後)。
     * 設定フェーズで受けたチャンネルの登録と名乗りを、プレイヤーに入れる。
     *
     * <p>Paper 1.21.6 も 1.20.6 と同じく設定フェーズの時点で ServerPlayer を作っていて、その CraftPlayer に直に
     * {@code addChannel} し、{@code clientBrandName} を入れる。vanilla は設定フェーズの終わりに
     * ServerPlayer を作るので、それまで接続ごとに持っておいてここで渡す。
     * PlayerRegisterChannelEvent もここで出る(Paper は設定フェーズの中で出す)。
     *
     */
    public static void joined(final net.minecraft.server.network.ServerGamePacketListenerImpl listener) {
        final Set<String> channels = CHANNELS.remove(listener.connection);
        final String brand = BRANDS.remove(listener.connection);

        if (brand != null) {
            listener.player.clientBrandName = brand;
        }

        if (channels == null || channels.isEmpty()) {
            return;
        }

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        for (final String channel : channels) {
            try {
                bukkit.addChannel(channel);
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} を登録できない", channel, e);
            }
        }
    }

// PluginMessages.forget @1.20.2..
    /** 接続を閉じたら忘れる。 */
    public static void forget(final Connection connection) {
        PENDING.remove(connection);
        CHANNELS.remove(connection);
        BRANDS.remove(connection);
    }

// PluginMessages.install @1.20.5..
    /** 復号した packet を接続ごとの列と結びつける handler を差し込む。 */
    public static void install(final ChannelPipeline pipeline, final Connection connection) {
        pipeline.addBefore(HandlerNames.PACKET_HANDLER, "shifu_plugin_messages", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(final ChannelHandlerContext context, final Object message) throws Exception {
                afterDecode(connection, message);
                super.channelRead(context, message);
            }
        });
    }

// PluginMessages.install @1.20.2..1.20.4
    /** 復号した packet を接続ごとの列と結びつける handler を差し込む。 */
    public static void install(final ChannelPipeline pipeline, final Connection connection) {
        pipeline.addBefore("packet_handler", "shifu_plugin_messages", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(final ChannelHandlerContext context, final Object message) throws Exception {
                afterDecode(connection, message);
                super.channelRead(context, message);
            }
        });
    }

// PluginMessages.handle @26.2..26.3
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        if (packet.payload() instanceof BrandPayload brand) {
            listener.clientBrand = brand.brand();
            BRANDS.put(listener.connection, brand.brand());

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(先に取り出すと、回された 2 回目で列がずれる)。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, net.minecraft.server.MinecraftServer.getServer().packetProcessor());

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final Identifier identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                int start = 0;

                for (int at = 0; at < data.length; at++) {
                    if (data[at] == 0) {
                        channel(listener, data, start, at, register);
                        start = at + 1;
                    }
                }

                channel(listener, data, start, data.length, register);

                return;
            }

            listener.cserver.getMessenger().dispatchIncomingMessage(listener.paperConnection(), identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.21.11..26.1.2
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        if (packet.payload() instanceof BrandPayload brand) {
            listener.playerBrand = brand.brand();
            BRANDS.put(listener.connection, brand.brand());

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(先に取り出すと、回された 2 回目で列がずれる)。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, net.minecraft.server.MinecraftServer.getServer().packetProcessor());

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final Identifier identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                int start = 0;

                for (int at = 0; at < data.length; at++) {
                    if (data[at] == 0) {
                        channel(listener, data, start, at, register);
                        start = at + 1;
                    }
                }

                channel(listener, data, start, data.length, register);

                return;
            }

            listener.cserver.getMessenger().dispatchIncomingMessage(listener.paperConnection(), identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.21.9..1.21.10
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        if (packet.payload() instanceof BrandPayload brand) {
            listener.playerBrand = brand.brand();
            BRANDS.put(listener.connection, brand.brand());

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(先に取り出すと、回された 2 回目で列がずれる)。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, net.minecraft.server.MinecraftServer.getServer().packetProcessor());

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final ResourceLocation identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                int start = 0;

                for (int at = 0; at < data.length; at++) {
                    if (data[at] == 0) {
                        channel(listener, data, start, at, register);
                        start = at + 1;
                    }
                }

                channel(listener, data, start, data.length, register);

                return;
            }

            listener.cserver.getMessenger().dispatchIncomingMessage(listener.paperConnection(), identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.21.8
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        if (packet.payload() instanceof BrandPayload brand) {
            listener.playerBrand = brand.brand();
            BRANDS.put(listener.connection, brand.brand());

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(先に取り出すと、回された 2 回目で列がずれる)。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, net.minecraft.server.MinecraftServer.getServer());

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final ResourceLocation identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                int start = 0;

                for (int at = 0; at < data.length; at++) {
                    if (data[at] == 0) {
                        channel(listener, data, start, at, register);
                        start = at + 1;
                    }
                }

                channel(listener, data, start, data.length, register);

                return;
            }

            listener.cserver.getMessenger().dispatchIncomingMessage(listener.paperConnection(), identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.21.7
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        if (packet.payload() instanceof BrandPayload brand) {
            listener.playerBrand = brand.brand();
            BRANDS.put(listener.connection, brand.brand());

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(先に取り出すと、回された 2 回目で列がずれる)。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, net.minecraft.server.MinecraftServer.getServer());

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final ResourceLocation identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                int start = 0;

                for (int at = 0; at < data.length; at++) {
                    if (data[at] == 0) {
                        channel(listener, data, start, at, register);
                        start = at + 1;
                    }
                }

                channel(listener, data, start, data.length, register);

                return;
            }

            org.bukkit.Bukkit.getMessenger().dispatchIncomingMessage(listener.paperConnection(), identifier.toString(), data); // 1.21.7 の cserver は protected
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }


// PluginMessages.REGISTER @1.21..1.21.6
    private static final ResourceLocation REGISTER = ResourceLocation.withDefaultNamespace("register");


// PluginMessages.REGISTER @1.20.2..1.20.6
    private static final ResourceLocation REGISTER = new ResourceLocation("register");
// PluginMessages.UNREGISTER @1.21..1.21.6
    private static final ResourceLocation UNREGISTER = ResourceLocation.withDefaultNamespace("unregister");
// PluginMessages.UNREGISTER @1.20.2..1.20.6
    private static final ResourceLocation UNREGISTER = new ResourceLocation("unregister");

// PluginMessages.handle @1.21.6
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>vanilla の {@code ServerCommonPacketListenerImpl} は自分では人を持たない
     * (フィールドは本編の listener 側にある)ので、そちらから取る。設定フェーズはまだ人がいないので、
     * チャンネルの登録と名乗りは接続ごとに持っておき、{@link #joined} で入れる。
     * それ以外のチャンネルは渡す先の Player が無いので捨てる。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        final net.minecraft.server.level.ServerPlayer player =
                listener instanceof net.minecraft.server.network.ServerGamePacketListenerImpl game ? game.player : null;

        if (packet.payload() instanceof BrandPayload brand) {
            if (player != null) {
                player.clientBrandName = brand.brand();
            } else {
                BRANDS.put(listener.connection, brand.brand());
            }

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(取り出したあとで回すと、回された 2 回目で本文が無い)。
        if (player != null) {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, player.level());
        } else {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                    net.minecraft.server.MinecraftServer.getServer());
        }

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final ResourceLocation identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (player == null) {
                        if (register) {
                            channelsFor(listener.connection).add(channel);
                        } else {
                            channelsFor(listener.connection).remove(channel);
                        }
                    } else if (register) {
                        player.getBukkitEntity().addChannel(channel);
                    } else {
                        player.getBukkitEntity().removeChannel(channel);
                    }
                }

                return;
            }

            if (player == null) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = player.getBukkitEntity();

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.20.2..1.20.4
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>vanilla 1.20.4 の {@code ServerCommonPacketListenerImpl} は自分では人を持たない
     * (フィールドは本編の listener 側にある)ので、そちらから取る。設定フェーズはまだ人がいないので、
     * チャンネルの登録と名乗りは接続ごとに持っておき、{@link #joined} で入れる。
     * それ以外のチャンネルは渡す先の Player が無いので捨てる。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        final net.minecraft.server.level.ServerPlayer player =
                listener instanceof net.minecraft.server.network.ServerGamePacketListenerImpl game ? game.player : null;

        if (packet.payload() instanceof BrandPayload brand) {
            if (player != null) {
                player.clientBrandName = brand.brand();
            } else {
                BRANDS.put(listener.connection, brand.brand());
            }

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(取り出したあとで回すと、回された 2 回目で本文が無い)。
        if (player != null) {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, player.serverLevel());
        } else {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                    net.minecraft.server.MinecraftServer.getServer());
        }

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final ResourceLocation identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (player == null) {
                        if (register) {
                            channelsFor(listener.connection).add(channel);
                        } else {
                            channelsFor(listener.connection).remove(channel);
                        }
                    } else if (register) {
                        player.getBukkitEntity().addChannel(channel);
                    } else {
                        player.getBukkitEntity().removeChannel(channel);
                    }
                }

                return;
            }

            if (player == null) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = player.getBukkitEntity();

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.20.5..1.21.1
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>1.20.6 の {@code ServerCommonPacketListenerImpl} は自分では人を持たない
     * (フィールドは本編の listener 側にある)ので、そちらから取る。設定フェーズはまだ人がいないので、
     * チャンネルの登録と名乗りは接続ごとに持っておき、{@link #joined} で入れる。
     * それ以外のチャンネルは渡す先の Player が無いので捨てる。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        final net.minecraft.server.level.ServerPlayer player =
                listener instanceof net.minecraft.server.network.ServerGamePacketListenerImpl game ? game.player : null;

        if (packet.payload() instanceof BrandPayload brand) {
            if (player != null) {
                player.clientBrandName = brand.brand();
            } else {
                BRANDS.put(listener.connection, brand.brand());
            }

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(取り出したあとで回すと、回された 2 回目で本文が無い)。
        if (player != null) {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, player.serverLevel());
        } else {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                    net.minecraft.server.MinecraftServer.getServer());
        }

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final ResourceLocation identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (player == null) {
                        if (register) {
                            channelsFor(listener.connection).add(channel);
                        } else {
                            channelsFor(listener.connection).remove(channel);
                        }
                    } else if (register) {
                        player.getBukkitEntity().addChannel(channel);
                    } else {
                        player.getBukkitEntity().removeChannel(channel);
                    }
                }

                return;
            }

            if (player == null) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = player.getBukkitEntity();

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.21.3..1.21.5
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>vanilla の {@code ServerCommonPacketListenerImpl} は自分では人を持たない
     * (フィールドは本編の listener 側にある)ので、そちらから取る。設定フェーズはまだ人がいないので、
     * チャンネルの登録と名乗りは接続ごとに持っておき、{@link #joined} で入れる。
     * それ以外のチャンネルは渡す先の Player が無いので捨てる。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        final net.minecraft.server.level.ServerPlayer player =
                listener instanceof net.minecraft.server.network.ServerGamePacketListenerImpl game ? game.player : null;

        if (packet.payload() instanceof BrandPayload brand) {
            if (player != null) {
                player.clientBrandName = brand.brand();
            } else {
                BRANDS.put(listener.connection, brand.brand());
            }

            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(取り出したあとで回すと、回された 2 回目で本文が無い)。
        if (player != null) {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, player.serverLevel());
        } else {
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                    net.minecraft.server.MinecraftServer.getServer());
        }

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final ResourceLocation identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (player == null) {
                        if (register) {
                            channelsFor(listener.connection).add(channel);
                        } else {
                            channelsFor(listener.connection).remove(channel);
                        }
                    } else if (register) {
                        player.getBukkitEntity().addChannel(channel);
                    } else {
                        player.getBukkitEntity().removeChannel(channel);
                    }
                }

                return;
            }

            if (player == null) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = player.getBukkitEntity();

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.take @1.20.2..
    /**
     * その packet の本文の控えを取り出す。packet は復号した順に処理されるので、列でそれより前にある控えは
     * handler まで来なかった packet の分で、ここで一緒に捨てる。見つからなければ列は触らない。
     */
    private static byte[] take(final Connection connection, final ServerboundCustomPayloadPacket packet) {
        final Deque<Pending> queue = PENDING.get(connection);

        if (queue == null) {
            return null;
        }

        synchronized (queue) {
            if (queue.stream().noneMatch(pending -> pending.packet() == packet)) {
                return null;
            }

            while (true) {
                final Pending pending = queue.removeFirst();

                if (pending.packet() == packet) {
                    return pending.data();
                }
            }
        }
    }

// PluginMessages.channel @1.21.7..
    private static void channel(final ServerCommonPacketListenerImpl listener, final byte[] data,
                                final int from, final int to, final boolean register) {
        if (to - from <= 0) {
            return;
        }

        final io.papermc.paper.connection.PluginMessageBridgeImpl bridge = bridgeOf(listener);

        if (bridge == null) {
            return;
        }

        final String channel = new String(data, from, to - from, StandardCharsets.US_ASCII);

        if (register) {
            bridge.addChannel(channel);
        } else {
            bridge.removeChannel(channel);
        }
    }

// PluginMessages.bridgeOf @1.21.7..
    private static io.papermc.paper.connection.PluginMessageBridgeImpl bridgeOf(final ServerCommonPacketListenerImpl listener) {
        return switch (listener) {
            case net.minecraft.server.network.ServerGamePacketListenerImpl game -> game.player.getBukkitEntity();
            case net.minecraft.server.network.ServerConfigurationPacketListenerImpl configuration -> configuration.paperConnection;
            default -> null;
        };
    }

// PluginMessages.Outgoing @1.21.11..
    /**
     * 送る側のプラグインメッセージ。
     *
     * <p>vanilla の {@code DiscardedPayload} は成分が id 1 つで、codec の書く側は空
     * ({@code (value, buf) -> {}})。record の成分は足せないので、送るときだけ使う型を
     * こちらに置き、{@code CustomPacketPayload.codec} が id を書いたところで本文を書く
     * ({@code patches/wire/net-minecraft-network-protocol-common-custom-CustomPacketPayload.rules})。
     *
     * <p>vanilla は payload の型ではなく id で codec を選ぶので、控えを {@code DiscardedPayload} に
     * 結ぶ形にすると、プラグインのチャンネル名が vanilla や MOD の登録済みの型と重なったときに
     * encoder の cast で {@code ClassCastException} になる。型で先に分けるとそこを通らない。
     *
     * <p>読んだ位置: Paper の DiscardedPayload は record に {@code byte[] data} を足して
     * codec の書く側で {@code writeBytes} する
     * ({@code paper-server patches/sources/net/minecraft/network/protocol/common/custom/DiscardedPayload.java.patch})。
     */
    public record Outgoing(Identifier id, byte[] data) implements CustomPacketPayload {

        @Override
        public CustomPacketPayload.Type<Outgoing> type() {
            return new CustomPacketPayload.Type<>(this.id);
        }
    }



// PluginMessages.Outgoing @1.20.5..1.21.6
    /**
     * 送る側のプラグインメッセージ。
     *
     * <p>vanilla の {@code DiscardedPayload} は成分が id 1 つで、codec の書く側は空
     * ({@code (value, buf) -> {}})。record の成分は足せないので、送るときだけ使う型を
     * こちらに置き、{@code CustomPacketPayload.codec} が id を書いたところで本文を書く
     * ({@code patches/wire/net-minecraft-network-protocol-common-custom-CustomPacketPayload.rules})。
     *
     * <p>vanilla は payload の型ではなく id で codec を選ぶので、控えを {@code DiscardedPayload} に
     * 結ぶ形にすると、プラグインのチャンネル名が vanilla や MOD の登録済みの型と重なったときに
     * encoder の cast で {@code ClassCastException} になる。型で先に分けるとそこを通らない。
     *
     * <p>読んだ位置: Paper の DiscardedPayload は record に {@code io.netty.buffer.ByteBuf data} を足して
     * codec の書く側で {@code writeBytes} する
     * ({@code Paper-Server src/main/java/net/minecraft/network/protocol/common/custom/DiscardedPayload.java:7,11})。
     */
    public record Outgoing(ResourceLocation id, byte[] data) implements CustomPacketPayload {

        @Override
        public CustomPacketPayload.Type<Outgoing> type() {
            return new CustomPacketPayload.Type<>(this.id);
        }
    }

// PluginMessages.Outgoing @1.21.7..1.21.10
    /**
     * 送る側のプラグインメッセージ。
     *
     * <p>vanilla の {@code DiscardedPayload} は成分が id 1 つで、codec の書く側は空
     * ({@code (value, buf) -> {}})。record の成分は足せないので、送るときだけ使う型を
     * こちらに置き、{@code CustomPacketPayload.codec} が id を書いたところで本文を書く
     * ({@code patches/wire/net-minecraft-network-protocol-common-custom-CustomPacketPayload.rules})。
     *
     * <p>vanilla は payload の型ではなく id で codec を選ぶので、控えを {@code DiscardedPayload} に
     * 結ぶ形にすると、プラグインのチャンネル名が vanilla や MOD の登録済みの型と重なったときに
     * encoder の cast で {@code ClassCastException} になる。型で先に分けるとそこを通らない。
     *
     * <p>読んだ位置: Paper の DiscardedPayload は record に {@code byte[] data} を足して
     * codec の書く側で {@code writeBytes} する
     * ({@code paper-server patches/sources/net/minecraft/network/protocol/common/custom/DiscardedPayload.java.patch})。
     */
    public record Outgoing(ResourceLocation id, byte[] data) implements CustomPacketPayload {

        @Override
        public CustomPacketPayload.Type<Outgoing> type() {
            return new CustomPacketPayload.Type<>(this.id);
        }
    }

// PluginMessages.write @1.20.5..
    /**
     * {@code CustomPacketPayload.codec} が id を書いたあと。Shifu が作った送る側の payload なら
     * 本文を書いて、vanilla の codec 選びへは進まない。
     *
     * @return 本文を書いたか
     */
    public static boolean write(final FriendlyByteBuf buf, final CustomPacketPayload payload) {
        if (!(payload instanceof Outgoing outgoing)) {
            return false;
        }

        buf.writeBytes(outgoing.data());

        return true;
    }

// PluginMessages.registration @1.19.4..1.20.1
    /**
     * {@code minecraft:register} / {@code unregister}(チャンネルの登録)。
     * {@code ServerboundCustomPayloadPacket.handle} の先頭、listener の {@code handleCustomPayload} を
     * 呼ぶ前に呼ぶ(patches/wire/net-minecraft-network-protocol-game-ServerboundCustomPayloadPacket.rules)。
     *
     * <p>Fabric API は {@code handleCustomPayload} の先頭に取り消せる inject を置き、register / unregister を
     * 自分のチャンネル登録として受けて取り消す。{@link #handle} はその後ろに差してあるので届かず、
     * Fabric API が入っていると CraftPlayer のチャンネルが 1 つも登録されず、sendPluginMessage が
     * 送らずに捨てていた。packet の {@code handle} は {@code handleCustomPayload} より前に動くので、
     * ここなら Fabric API より先に見られる。Fabric API が無くても同じ経路を通る。
     *
     * <p>本文は {@code handle} が戻ったところで release されるので、ここで写してからサーバースレッドへ回す。
     * ほかのプラグインメッセージも {@link #handle} がサーバースレッドの同じ待ち行列へ回すので、順番は届いた順のまま。
     *
     * <p>読んだ位置(javap): fabric-api-0.87.2+1.19.4.jar の fabric-networking-api-v1-0.87.2.jar
     *   net/fabricmc/fabric/mixin/networking/ServerPlayNetworkHandlerMixin.handleCustomPayloadReceivedAsync
     *   ({@code @Inject(method = "onCustomPayload", at = @At("HEAD"), cancellable = true)}、
     *   {@code addon.handle(packet)} が true なら cancel)と
     *   net/fabricmc/fabric/impl/networking/AbstractChanneledNetworkAddon.handle
     *   ({@code REGISTER_CHANNEL} / {@code UNREGISTER_CHANNEL} なら receiveRegistration して true)。
     */
    public static void registration(final ServerGamePacketListener listener, final ServerboundCustomPayloadPacket packet) {
        final ResourceLocation identifier = packet.getIdentifier();
        final boolean register = REGISTER.equals(identifier);

        if ((!register && !UNREGISTER.equals(identifier)) || !enabled()
                || !(listener instanceof ServerGamePacketListenerImpl game)) {
            return;
        }

        final FriendlyByteBuf body = packet.getData();
        final byte[] data = new byte[body.readableBytes()];
        body.getBytes(body.readerIndex(), data);

        net.minecraft.server.MinecraftServer.getServer().execute(() -> {
            // PacketUtils.ensureRunningOnSameThread と同じく、isAcceptingMessages が false なら何もしない
            if (!game.isAcceptingMessages()) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = game.player.getBukkitEntity();

            try {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (register) {
                        bukkit.addChannel(channel);
                    } else {
                        bukkit.removeChannel(channel);
                    }
                }
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
            }
        });
    }

// PluginMessages.registration @1.17..1.18.2
    /**
     * {@code minecraft:register} / {@code unregister}(チャンネルの登録)。
     * {@code ServerboundCustomPayloadPacket.handle} の先頭、listener の {@code handleCustomPayload} を
     * 呼ぶ前に呼ぶ(patches/wire/net-minecraft-network-protocol-game-ServerboundCustomPayloadPacket.rules)。
     *
     * <p>Fabric API は {@code handleCustomPayload} の先頭に取り消せる inject を置き、register / unregister を
     * 自分のチャンネル登録として受けて取り消す。{@link #handle} はその後ろに差してあるので届かず、
     * Fabric API が入っていると CraftPlayer のチャンネルが 1 つも登録されず、sendPluginMessage が
     * 送らずに捨てていた。packet の {@code handle} は {@code handleCustomPayload} より前に動くので、
     * ここなら Fabric API より先に見られる。Fabric API が無くても同じ経路を通る。
     *
     * <p>本文は {@code handle} が戻ったところで release されるので、ここで写してからサーバースレッドへ回す。
     * ほかのプラグインメッセージも {@link #handle} がサーバースレッドの同じ待ち行列へ回すので、順番は届いた順のまま。
     *
     * <p>読んだ位置(javap): fabric-api-0.77.0+1.18.2.jar の fabric-networking-api-v1-0.77.0.jar
     *   net/fabricmc/fabric/mixin/networking/ServerPlayNetworkHandlerMixin.handleCustomPayloadReceivedAsync
     *   ({@code @Inject(method = "onCustomPayload", at = @At("HEAD"), cancellable = true)}、
     *   {@code addon.handle(packet)} が true なら cancel)と
     *   net/fabricmc/fabric/impl/networking/AbstractChanneledNetworkAddon.handle
     *   ({@code REGISTER_CHANNEL} / {@code UNREGISTER_CHANNEL} なら receiveRegistration して true)。
     */
    public static void registration(final ServerGamePacketListener listener, final ServerboundCustomPayloadPacket packet) {
        final ResourceLocation identifier = packet.getIdentifier();
        final boolean register = REGISTER.equals(identifier);

        if ((!register && !UNREGISTER.equals(identifier)) || !enabled()
                || !(listener instanceof ServerGamePacketListenerImpl game)) {
            return;
        }

        final FriendlyByteBuf body = packet.getData();
        final byte[] data = new byte[body.readableBytes()];
        body.getBytes(body.readerIndex(), data);

        net.minecraft.server.MinecraftServer.getServer().execute(() -> {
            // PacketUtils.ensureRunningOnSameThread と同じく接続が切れていれば何もしない
            if (!game.getConnection().isConnected()) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = game.player.getBukkitEntity();

            try {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (register) {
                        bukkit.addChannel(channel);
                    } else {
                        bukkit.removeChannel(channel);
                    }
                }
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
            }
        });
    }

// PluginMessages.registration @1.19..1.19.3
    /**
     * {@code minecraft:register} / {@code unregister}(チャンネルの登録)。
     * {@code ServerboundCustomPayloadPacket.handle} の先頭、listener の {@code handleCustomPayload} を
     * 呼ぶ前に呼ぶ(patches/wire/net-minecraft-network-protocol-game-ServerboundCustomPayloadPacket.rules)。
     *
     * <p>Fabric API は {@code handleCustomPayload} の先頭に取り消せる inject を置き、register / unregister を
     * 自分のチャンネル登録として受けて取り消す。{@link #handle} はその後ろに差してあるので届かず、
     * Fabric API が入っていると CraftPlayer のチャンネルが 1 つも登録されず、sendPluginMessage が
     * 送らずに捨てていた。packet の {@code handle} は {@code handleCustomPayload} より前に動くので、
     * ここなら Fabric API より先に見られる。Fabric API が無くても同じ経路を通る。
     *
     * <p>本文は {@code handle} が戻ったところで release されるので、ここで写してからサーバースレッドへ回す。
     * ほかのプラグインメッセージも {@link #handle} がサーバースレッドの同じ待ち行列へ回すので、順番は届いた順のまま。
     *
     * <p>読んだ位置(javap): fabric-api-0.87.2+1.19.4.jar の fabric-networking-api-v1-0.87.2.jar
     *   net/fabricmc/fabric/mixin/networking/ServerPlayNetworkHandlerMixin.handleCustomPayloadReceivedAsync
     *   ({@code @Inject(method = "onCustomPayload", at = @At("HEAD"), cancellable = true)}、
     *   {@code addon.handle(packet)} が true なら cancel)と
     *   net/fabricmc/fabric/impl/networking/AbstractChanneledNetworkAddon.handle
     *   ({@code REGISTER_CHANNEL} / {@code UNREGISTER_CHANNEL} なら receiveRegistration して true)。
     */
    public static void registration(final ServerGamePacketListener listener, final ServerboundCustomPayloadPacket packet) {
        final ResourceLocation identifier = packet.getIdentifier();
        final boolean register = REGISTER.equals(identifier);

        if ((!register && !UNREGISTER.equals(identifier)) || !enabled()
                || !(listener instanceof ServerGamePacketListenerImpl game)) {
            return;
        }

        final FriendlyByteBuf body = packet.getData();
        final byte[] data = new byte[body.readableBytes()];
        body.getBytes(body.readerIndex(), data);

        net.minecraft.server.MinecraftServer.getServer().execute(() -> {
            // PacketUtils.ensureRunningOnSameThread と同じく接続が切れていれば何もしない
            if (!game.getConnection().isConnected()) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = game.player.getBukkitEntity();

            try {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (register) {
                        bukkit.addChannel(channel);
                    } else {
                        bukkit.removeChannel(channel);
                    }
                }
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
            }
        });
    }

// PluginMessages.registration @1.14.4..1.16.5
    /**
     * {@code minecraft:register} / {@code unregister}(チャンネルの登録)。
     * {@code ServerboundCustomPayloadPacket.handle} の先頭、listener の {@code handleCustomPayload} を
     * 呼ぶ前に呼ぶ(patches/wire/net-minecraft-network-protocol-game-ServerboundCustomPayloadPacket.rules)。
     *
     * <p>Fabric API は {@code handleCustomPayload} の先頭に取り消せる inject を置き、register / unregister を
     * 自分のチャンネル登録として受けて取り消す。{@link #handle} はその後ろに差してあるので届かず、
     * Fabric API が入っていると CraftPlayer のチャンネルが 1 つも登録されず、sendPluginMessage が
     * 送らずに捨てていた。packet の {@code handle} は {@code handleCustomPayload} より前に動くので、
     * ここなら Fabric API より先に見られる。Fabric API が無くても同じ経路を通る。
     *
     * <p>本文は {@code handle} が戻ったところで release されるので、ここで写してからサーバースレッドへ回す。
     * ほかのプラグインメッセージも {@link #handle} がサーバースレッドの同じ待ち行列へ回すので、順番は届いた順のまま。
     *
     * <p>読んだ位置(javap): fabric-api-0.77.0+1.18.2.jar の fabric-networking-api-v1-0.77.0.jar
     *   net/fabricmc/fabric/mixin/networking/ServerPlayNetworkHandlerMixin.handleCustomPayloadReceivedAsync
     *   ({@code @Inject(method = "onCustomPayload", at = @At("HEAD"), cancellable = true)}、
     *   {@code addon.handle(packet)} が true なら cancel)と
     *   net/fabricmc/fabric/impl/networking/AbstractChanneledNetworkAddon.handle
     *   ({@code REGISTER_CHANNEL} / {@code UNREGISTER_CHANNEL} なら receiveRegistration して true)。
     */
    public static void registration(final ServerGamePacketListener listener, final ServerboundCustomPayloadPacket packet) {
        final ResourceLocation identifier = packet.identifier;
        final boolean register = REGISTER.equals(identifier);

        if ((!register && !UNREGISTER.equals(identifier)) || !enabled()
                || !(listener instanceof ServerGamePacketListenerImpl game)) {
            return;
        }

        final FriendlyByteBuf body = packet.data;
        final byte[] data = new byte[body.readableBytes()];
        body.getBytes(body.readerIndex(), data);

        net.minecraft.server.MinecraftServer.getServer().execute(() -> {
            // PacketUtils.ensureRunningOnSameThread と同じく接続が切れていれば何もしない
            if (!game.getConnection().isConnected()) {
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = game.player.getBukkitEntity();

            try {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (register) {
                        bukkit.addChannel(channel);
                    } else {
                        bukkit.removeChannel(channel);
                    }
                }
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
            }
        });
    }

// PluginMessages.registration @..1.14.3
    /**
     * {@code minecraft:register} / {@code unregister}(チャンネルの登録)。
     * {@code ServerboundCustomPayloadPacket.handle} の先頭、listener の {@code handleCustomPayload} を
     * 呼ぶ前に呼ぶ(patches/wire/net-minecraft-network-protocol-game-ServerboundCustomPayloadPacket.rules)。
     *
     * <p>Fabric API は {@code handleCustomPayload} の先頭に取り消せる inject を置き、register / unregister を
     * 自分のチャンネル登録として受けて取り消す。{@link #handle} はその後ろに差してあるので届かず、
     * Fabric API が入っていると CraftPlayer のチャンネルが 1 つも登録されず、sendPluginMessage が
     * 送らずに捨てていた。packet の {@code handle} は {@code handleCustomPayload} より前に動くので、
     * ここなら Fabric API より先に見られる。Fabric API が無くても同じ経路を通る。
     *
     * <p>本文は {@code handle} が戻ったところで release されるので、ここで写してからサーバースレッドへ回す。
     * ほかのプラグインメッセージも {@link #handle} がサーバースレッドの同じ待ち行列へ回すので、順番は届いた順のまま。
     *
     * <p>読んだ位置(javap): fabric-api-0.77.0+1.18.2.jar の fabric-networking-api-v1-0.77.0.jar
     *   net/fabricmc/fabric/mixin/networking/ServerPlayNetworkHandlerMixin.handleCustomPayloadReceivedAsync
     *   ({@code @Inject(method = "onCustomPayload", at = @At("HEAD"), cancellable = true)}、
     *   {@code addon.handle(packet)} が true なら cancel)と
     *   net/fabricmc/fabric/impl/networking/AbstractChanneledNetworkAddon.handle
     *   ({@code REGISTER_CHANNEL} / {@code UNREGISTER_CHANNEL} なら receiveRegistration して true)。
     */
    public static void registration(final ServerGamePacketListener listener, final ServerboundCustomPayloadPacket packet) {
        final ResourceLocation identifier = packet.identifier;
        final boolean register = REGISTER.equals(identifier);

        if ((!register && !UNREGISTER.equals(identifier)) || !enabled()
                || !(listener instanceof ServerGamePacketListenerImpl game)) {
            return;
        }

        final FriendlyByteBuf body = packet.data;
        final byte[] data = new byte[body.readableBytes()];
        body.getBytes(body.readerIndex(), data);

        net.minecraft.server.MinecraftServer.getServer().execute(() -> {
            // PacketUtils.ensureRunningOnSameThread と同じく接続が切れていれば何もしない
            if (!game.connection.isConnected()) { // 1.14.3 に getConnection() は無い(1.14.4 から)
                return;
            }

            final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = game.player.getBukkitEntity();

            try {
                for (final String channel : new String(data, StandardCharsets.UTF_8).split("\0")) {
                    if (channel.isEmpty()) {
                        continue;
                    }

                    if (register) {
                        bukkit.addChannel(channel);
                    } else {
                        bukkit.removeChannel(channel);
                    }
                }
            } catch (final RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                        .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
            }
        });
    }

// PluginMessages.handle @1.20..1.20.1
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: Bukkit の Messenger へ渡す。{@code minecraft:register} /
     * {@code unregister} は {@link #registration} が受けているので、ここでは何もしない。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>{@code minecraft:brand} は、Messenger へ渡す前にクライアントの名乗りとして Paper の
     * {@code clientBrandName} に入れる(Paper と同じ)。フィールドは private なので、listener に足した
     * {@code shifuClientBrandName} から書く(patches/hand/net/minecraft/server/network/ServerGamePacketListenerImpl.java.add)。
     * 読み方も Paper と同じ {@code readUtf(256)} で、{@code StringIndexOutOfBoundsException} なら {@code "illegal"} を入れる。
     * ほかの例外は外側の catch へ行き、Messenger へは渡さない(Paper はここで切る)。
     *
     */
    public static void handle(final ServerGamePacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled() || REGISTER.equals(packet.getIdentifier()) || UNREGISTER.equals(packet.getIdentifier())) {
            return;
        }

        // vanilla は何もしない packet なので、ここから先はサーバースレッドで行う。
        // 1.20.1 は ServerPlayer.serverLevel()(getLevel() は 1.19.4 まで)
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                listener.player.serverLevel());

        final ResourceLocation identifier = packet.getIdentifier();
        final FriendlyByteBuf body = packet.getData();
        final byte[] data = new byte[body.readableBytes()];
        body.readBytes(data);

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        try {
            if (BRAND.equals(identifier)) {
                try {
                    listener.shifuClientBrandName(new FriendlyByteBuf(io.netty.buffer.Unpooled.copiedBuffer(data)).readUtf(256));
                } catch (final StringIndexOutOfBoundsException e) {
                    listener.shifuClientBrandName("illegal");
                }
            }

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.17..1.19.4
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: Bukkit の Messenger へ渡す。{@code minecraft:register} /
     * {@code unregister} は {@link #registration} が受けているので、ここでは何もしない。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>{@code minecraft:brand} は、Messenger へ渡す前にクライアントの名乗りとして Paper の
     * {@code clientBrandName} に入れる(Paper と同じ)。フィールドは private なので、listener に足した
     * {@code shifuClientBrandName} から書く(patches/hand/net/minecraft/server/network/ServerGamePacketListenerImpl.java.add)。
     * 読み方も Paper と同じ {@code readUtf(256)} で、{@code StringIndexOutOfBoundsException} なら {@code "illegal"} を入れる。
     * ほかの例外は外側の catch へ行き、Messenger へは渡さない(Paper はここで切る)。
     *
     */
    public static void handle(final ServerGamePacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled() || REGISTER.equals(packet.getIdentifier()) || UNREGISTER.equals(packet.getIdentifier())) {
            return;
        }

        // vanilla は何もしない packet なので、ここから先はサーバースレッドで行う。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                listener.player.getLevel());

        final ResourceLocation identifier = packet.getIdentifier();
        final FriendlyByteBuf body = packet.getData();
        final byte[] data = new byte[body.readableBytes()];
        body.readBytes(data);

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        try {
            if (BRAND.equals(identifier)) {
                try {
                    listener.shifuClientBrandName(new FriendlyByteBuf(io.netty.buffer.Unpooled.copiedBuffer(data)).readUtf(256));
                } catch (final StringIndexOutOfBoundsException e) {
                    listener.shifuClientBrandName("illegal");
                }
            }

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.16.2..1.16.5
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: Bukkit の Messenger へ渡す。{@code minecraft:register} /
     * {@code unregister} は {@link #registration} が受けているので、ここでは何もしない。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>{@code minecraft:brand} は、Messenger へ渡す前にクライアントの名乗りとして Paper の
     * {@code clientBrandName} に入れる(Paper と同じ)。フィールドは private なので、listener に足した
     * {@code shifuClientBrandName} から書く(patches/hand/net/minecraft/server/network/ServerGamePacketListenerImpl.java.add)。
     * 読み方も Paper と同じ {@code readUtf(256)} で、{@code StringIndexOutOfBoundsException} なら {@code "illegal"} を入れる。
     * ほかの例外は外側の catch へ行き、Messenger へは渡さない(Paper はここで切る)。
     * Paper は {@code readUTF(256)} と書いていて、その {@code readUTF} は {@code readUtf} を呼ぶだけ。
     *
     */
    public static void handle(final ServerGamePacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled() || REGISTER.equals(packet.identifier) || UNREGISTER.equals(packet.identifier)) {
            return;
        }

        // vanilla は何もしない packet なので、ここから先はサーバースレッドで行う。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                listener.player.getLevel());

        final ResourceLocation identifier = packet.identifier;
        final FriendlyByteBuf body = packet.data;
        final byte[] data = new byte[body.readableBytes()];
        body.readBytes(data);

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        try {
            if (BRAND.equals(identifier)) {
                try {
                    listener.shifuClientBrandName(new FriendlyByteBuf(io.netty.buffer.Unpooled.copiedBuffer(data)).readUtf(256));
                } catch (final StringIndexOutOfBoundsException e) {
                    listener.shifuClientBrandName("illegal");
                }
            }

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @1.16.1
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: Bukkit の Messenger へ渡す。{@code minecraft:register} /
     * {@code unregister} は {@link #registration} が受けているので、ここでは何もしない。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>{@code minecraft:brand} は、Messenger へ渡す前にクライアントの名乗りとして Paper の
     * {@code clientBrandName} に入れる(Paper と同じ)。フィールドは private なので、listener に足した
     * {@code shifuClientBrandName} から書く(patches/hand/net/minecraft/server/network/ServerGamePacketListenerImpl.java.add)。
     * 読み方も Paper と同じ {@code readUtf(256)}。Paper 1.16.1 には {@code "illegal"} を入れる catch が無く(1.16.2 から)、
     * 例外は外側の catch へ行き、Messenger へは渡さない(Paper はここで切る)。
     * Paper 1.16.1 は {@code readUTF(256)} と書いていて、その {@code readUTF} は {@code readUtf} を呼ぶだけ。
     *
     */
    public static void handle(final ServerGamePacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled() || REGISTER.equals(packet.identifier) || UNREGISTER.equals(packet.identifier)) {
            return;
        }

        // vanilla は何もしない packet なので、ここから先はサーバースレッドで行う。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                listener.player.getLevel());

        final ResourceLocation identifier = packet.identifier;
        final FriendlyByteBuf body = packet.data;
        final byte[] data = new byte[body.readableBytes()];
        body.readBytes(data);

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        try {
            if (BRAND.equals(identifier)) {
                listener.shifuClientBrandName(new FriendlyByteBuf(io.netty.buffer.Unpooled.copiedBuffer(data)).readUtf(256));
            }

            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @..1.15.2
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: Bukkit の Messenger へ渡す。{@code minecraft:register} /
     * {@code unregister} は {@link #registration} が受けているので、ここでは何もしない。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     *
     * <p>このバージョンの Paper には {@code clientBrandName} が無い({@code Player#getClientBrandName} は 1.16.1 から)。
     *
     * <p>読んだ位置:
     *   Paper-Server@HEAD src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:3545
     */
    public static void handle(final ServerGamePacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled() || REGISTER.equals(packet.identifier) || UNREGISTER.equals(packet.identifier)) {
            return;
        }

        // vanilla は何もしない packet なので、ここから先はサーバースレッドで行う。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener,
                listener.player.getLevel());

        final ResourceLocation identifier = packet.identifier;
        final FriendlyByteBuf body = packet.data;
        final byte[] data = new byte[body.readableBytes()];
        body.readBytes(data);

        final org.bukkit.craftbukkit.entity.CraftPlayer bukkit = listener.player.getBukkitEntity();

        try {
            net.minecraft.server.MinecraftServer.getServer().server.getMessenger()
                    .dispatchIncomingMessage(bukkit, identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }

// PluginMessages.handle @26.4.1..
    /**
     * {@code handleCustomPayload}(vanilla は空)の中身。
     *
     * <p>Paper と同じことをする: {@code minecraft:register} / {@code unregister} は
     * チャンネルの登録、{@code minecraft:brand} はクライアントの名乗り、それ以外は
     * Bukkit の Messenger へ渡す。
     *
     * <p>Paper は読めない本文で接続を切るが、vanilla は何もしないので切らずに記録だけ残す。
     */
    public static void handle(final ServerCommonPacketListenerImpl listener, final ServerboundCustomPayloadPacket packet) {
        if (!enabled()) {
            return;
        }

        if (!(packet.payload() instanceof DiscardedPayload discarded)) {
            return;
        }

        // vanilla は捨てる packet なので、ここから先はサーバースレッドで行う。
        // 控えを取り出すのは待ち行列へ回したあと(先に取り出すと、回された 2 回目で列がずれる)。
        net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet, listener, net.minecraft.server.MinecraftServer.getServer().packetProcessor());

        final byte[] data = take(listener.connection, packet);

        if (data == null) {
            return;
        }

        final Identifier identifier = discarded.id();

        try {
            final boolean register = REGISTER.equals(identifier);

            if (register || UNREGISTER.equals(identifier)) {
                int start = 0;

                for (int at = 0; at < data.length; at++) {
                    if (data[at] == 0) {
                        channel(listener, data, start, at, register);
                        start = at + 1;
                    }
                }

                channel(listener, data, start, data.length, register);

                return;
            }

            listener.cserver.getMessenger().dispatchIncomingMessage(listener.paperConnection(), identifier.toString(), data);
        } catch (final RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(PluginMessages.class)
                    .error("チャンネル {} のプラグインメッセージを処理できない", identifier, e);
        }
    }
}
