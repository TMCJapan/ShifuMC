// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import io.papermc.paper.adventure.PaperAdventure;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.levelgen.feature.EndPodiumFeature;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.craftbukkit.block.CraftBlockStates;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftLocation;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.TimeSkipEvent;

import java.net.DatagramPacket;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * プレイヤー・サーバー・世界(境界、時間、生成)の発火。{@link ShifuEvents} と同じ約束:
 * 登録が無ければ何も作らずに「vanilla を続けてよい」を返し、返り値は「vanilla の処理を続けてよいか」。
 * 差し込む位置は {@code patches/events/player-server.rules}。
 */
public final class PlayerEvents {
    private PlayerEvents() {
    }

    private static boolean listening(final org.bukkit.event.HandlerList handlers) {
        return ShifuEvents.listening(handlers);
    }

    // ------------------------------------------------------------ コマンド

    /** UnknownCommandEvent に登録が無いか(無ければ vanilla の送信をそのまま行う)。 */
    public static boolean silentUnknownCommand() {
        return !listening(org.bukkit.event.command.UnknownCommandEvent.getHandlerList());
    }






    /**
     * PlayerCommandPreprocessEvent(署名の無いコマンド)。解析の前。
     * 取り消しは効く。文の差し替えは hand の {@code shifuPerformUnsignedChatCommand} で
     * 差し替えた文を改めて通す(そのときはこの発火を通らない)。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(PlayerCommandPreprocessEvent)
     */
    private static boolean rewritingCommand;




    /**
     * RemoteServerCommandEvent(RCON)。Paper は実行するサーバースレッドのタスクの中で発火する。
     * Shifu は vanilla のタスクの前に、自分のタスクで発火して待つ(2 回サーバースレッドに乗る)。
     * 文の差し替えは効かない(vanilla の lambda が final の引数を掴んでいる)。
     */
    public static boolean remoteCommand(final DedicatedServer server, final RconConsoleSource source, final String command) {
        if (!listening(org.bukkit.event.server.RemoteServerCommandEvent.getHandlerList())) {
            return true;
        }

        final boolean[] allowed = {true};
        server.executeBlocking(() -> {
            final CommandSourceStack wrapper = source.createCommandSourceStack();
            final org.bukkit.event.server.RemoteServerCommandEvent event = new org.bukkit.event.server.RemoteServerCommandEvent(
                    source.getBukkitSender(wrapper), command);
            allowed[0] = event.callEvent();
        });

        return allowed[0];
    }

    /** WhitelistToggleEvent。設定を書く前。取り消しは無い。 */
    public static void whitelistToggle(final boolean enabled) {
        if (!listening(com.destroystokyo.paper.event.server.WhitelistToggleEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.server.WhitelistToggleEvent(enabled).callEvent();
    }


    private static io.papermc.paper.command.brigadier.CommandSourceStack difficultySource;


    /**
     * PlayerCommandPreprocessEvent。コマンドを実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文で vanilla の私有メソッドを呼び直して false を返す。
     * 呼び直しの中でもう 1 度発火しないように旗で止める(Paper も同じ形)。
     *
     * @return vanilla の実行へ進んでよいか
     */
    public static boolean commandPreprocess(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                            final String command) {
        if (rewritingCommand
                || !listening(org.bukkit.event.player.PlayerCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerCommandPreprocessEvent event =
                new org.bukkit.event.player.PlayerCommandPreprocessEvent(
                        connection.player.getBukkitEntity(), "/" + command,
                        new org.bukkit.craftbukkit.util.LazyPlayerSet(connection.player.level().getServer()));

        if (!event.callEvent()) {
            return false;
        }

        final String changed = event.getMessage().substring(1);

        if (changed.equals(command)) {
            return true;
        }

        rewritingCommand = true;

        try {
            connection.shifuPerformUnsignedChatCommand(changed);
        } finally {
            rewritingCommand = false;
        }

        return false;
    }

    // ------------------------------------------------------------ 眠り

    /**
     * Player.setSleepingIgnored を入れた人が 1 人も居ないか。
     * 誰も呼んでいなければ全員 false なので true を返し、vanilla の判定へ進む。
     */
    public static boolean noneSleepIgnored(final java.util.List<ServerPlayer> players) {
        for (final ServerPlayer player : players) {
            if (player.fauxSleeping) {
                return false;
            }
        }

        return true;
    }

    /**
     * 「寝ている割合が足りているか」を、setSleepingIgnored の分も数えて出す。
     *
     * <p>Paper と同じで、**実際に深く寝ている人が 1 人も居なければ false**。
     * 無人の夜が飛ばないようにするため。
     *
     * 読んだ位置: patches/server/Add-PlayerSetSpawnEvent.patch と
     *            Paper-Server src/main/java/net/minecraft/server/players/SleepStatus.java
     */
    public static boolean enoughDeepSleeping(final java.util.List<ServerPlayer> players,
                                             final int deepSleepers, final int needed) {
        int counted = deepSleepers;
        boolean anyDeepSleep = false;

        for (final ServerPlayer player : players) {
            if (player.isSleepingLongEnough()) {
                anyDeepSleep = true;
            } else if (player.fauxSleeping) {
                counted++;
            }
        }

        return anyDeepSleep && counted >= needed;
    }


    // ------------------------------------------------------------ 時間

    private static boolean timeListening() {
        return listening(TimeSkipEvent.getHandlerList());
    }

    /** TimeSkipEvent を作って発火する。vanilla の時間は世界ごと。 */
    private static TimeSkipEvent timeSkip(final org.bukkit.World world, final TimeSkipEvent.SkipReason reason, final long amount) {
        final TimeSkipEvent event = new TimeSkipEvent(world, reason, amount);
        event.callEvent();

        return event;
    }



    /**
     * 夜を飛ばす前の時刻。控えていなければ {@link Long#MIN_VALUE}。
     *
     * <p>静的で持てるのは、ここを通るのがサーバースレッドだけだから
     * ({@code ServerLevel.tick})。局所変数にすると vanilla の {@code l} が
     * 3 つ後ろの slot に入り、MixinExtras の {@code @Local} が当たらなくなる。
     */
    private static long nightTime = Long.MIN_VALUE;

    /** 夜を飛ばしたあと、プレイヤーを起こしてよいか。取り消されたときだけ false。 */
    private static boolean nightWake = true;

    /** 夜を飛ばす前の時刻を控える。登録が無ければ読まない。 */
    public static void nightBefore(final ServerLevel level) {
        nightTime = timeListening() ? level.getDayTime() : Long.MIN_VALUE;
        nightWake = true;
    }

    /**
     * TimeSkipEvent(NIGHT_SKIP)。vanilla が朝へ動かしたあと。
     * 取り消されたら時刻を戻して、起こさないことにする。
     */
    public static void nightSkipped(final ServerLevel level) {
        if (nightTime == Long.MIN_VALUE) {
            return;
        }

        final long before = nightTime;
        nightTime = Long.MIN_VALUE;
        final long after = level.getDayTime();
        final TimeSkipEvent event = timeSkip(level.getWorld(), TimeSkipEvent.SkipReason.NIGHT_SKIP, after - before);

        if (event.isCancelled()) {
            level.setDayTime(before);
            nightWake = false;

            return;
        }

        if (before + event.getSkipAmount() != after) {
            level.setDayTime(before + event.getSkipAmount());
        }
    }

    /** 起こしてよいか。1 度読んだら true に戻る。 */
    public static boolean shouldWake() {
        final boolean wake = nightWake;
        nightWake = true;

        return wake;
    }


    // ------------------------------------------------------------ 世界



    private static final java.util.Set<MapId> initializedMaps = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * BlockDestroyEvent。壊す効果の前。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     */
    public static com.destroystokyo.paper.event.block.BlockDestroyEvent blockDestroy(
            final Level level, final BlockPos pos, final BlockState state, final FluidState fluid, final boolean drop) {
        if (!listening(com.destroystokyo.paper.event.block.BlockDestroyEvent.getHandlerList())) {
            return null;
        }

        final int xp = state.getBlock().getExpDrop(state, (ServerLevel) level, pos, ItemStack.EMPTY, true);
        final com.destroystokyo.paper.event.block.BlockDestroyEvent event = new com.destroystokyo.paper.event.block.BlockDestroyEvent(
                CraftBlock.at(level, pos), org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(fluid.createLegacyBlock()), org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), xp, drop);
        event.callEvent();

        return event;
    }

    /** 壊す効果を、イベントの値で出す(vanilla の行の代わり)。 */
    public static void destroyEffect(final Level level, final BlockPos pos, final BlockState state,
                                     final com.destroystokyo.paper.event.block.BlockDestroyEvent event) {
        if (!event.playEffect() || state.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) {
            return;
        }

        final BlockState effect = ((org.bukkit.craftbukkit.block.data.CraftBlockData) event.getEffectBlock()).getState();
        level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, pos,
                net.minecraft.world.level.block.Block.getId(effect));
    }

    /**
     * PreCreatureSpawnEvent(自然湧き)。位置の判定の前。取り消しはこの位置を諦める。
     * {@code shouldAbortSpawn} は控えて、判定のあとで {@link #takeSpawnGoesOn} が読む。
     */
    public static boolean preCreatureSpawn(final ServerLevel level, final BlockPos pos, final EntityType<?> type) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent event = new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                CraftLocation.toBukkit(pos, level),
                org.bukkit.craftbukkit.entity.CraftEntityType.minecraftToBukkit(type),
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL);
        final boolean allowed = event.callEvent();
        spawnAbort = event.shouldAbortSpawn();

        return allowed;
    }

    private static boolean spawnAbort;

    /**
     * 直前の PreCreatureSpawnEvent が「この回の湧きごとやめる」と言っていなければ true。Paper は判定の
     * 返り値を enum にして呼び出し側で見るが、vanilla の返り値は真偽値なので控えで運ぶ。
     */
    public static boolean takeSpawnGoesOn() {
        final boolean abort = spawnAbort;
        spawnAbort = false;

        return !abort;
    }



    /** DragonEggFormEvent に登録が無いか(無ければ vanilla がそのまま置く)。 */
    public static boolean silentDragonEgg() {
        return !listening(io.papermc.paper.event.block.DragonEggFormEvent.getHandlerList());
    }


    // ------------------------------------------------------------ 世界の境界

    private static boolean borderApplying;






    // ------------------------------------------------------------ ログイン・設定フェーズ




    /** ProfileWhitelistVerifyEvent に登録が無いか。 */
    public static boolean silentWhitelist() {
        return !listening(com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList());
    }


    private static Component whitelistKick;

    /**
     * ホワイトリストで弾くときの文。プラグインが差し替えていなければ null(vanilla の文を使う)。
     * 直前の {@link #whitelistVerify} が置いたものを取り出して消す。
     */
    public static Component whitelistKickMessage() {
        final Component message = whitelistKick;
        whitelistKick = null;

        if (ShifuBootstrap.paperLoginEvent) {
            // login-event = paper の PlayerLoginEvent の結果の初期値(KICK_WHITELIST)を、この文から見分けるために控える(loginKind)
            whitelistKickGiven = message;
        }

        return message;
    }

    /** 最後に {@link #whitelistKickMessage} が返した文(login-event = paper のときだけ)。PlayerLoginEvent の結果の種類を見分けるのに使う。 */
    static Component whitelistKickGiven;



    // PlayerCodeOfConductSendEvent は 26.x で入った Paper のイベントで、1.21.1 の API には無い。

    // ------------------------------------------------------------ プレイヤーの packet




    private static boolean swapCancelled;


    /** {@link #swapHands} が false を返したとき、入れ替えのあとの処理を続けるか。取り消しなら false。読んだら消す。 */
    public static boolean swapHandsGoesOn() {
        final boolean cancelled = swapCancelled;
        swapCancelled = false;

        return !cancelled;
    }

    /** 本を書き換える前の控え。登録が無ければ null。 */
    public static ItemStack bookBefore(final ItemStack book) {
        if (!listening(org.bukkit.event.player.PlayerEditBookEvent.getHandlerList())) {
            return null;
        }

        return book.copy();
    }


    // ------------------------------------------------------------ スポーン地点

    private static ServerPlayer spawnPlayer;
    private static com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause spawnCause;

    /** 次の {@code setRespawnPosition} の理由を置く。 */
    public static void spawnCause(final ServerPlayer player, final com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause cause) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerSpawnChangeEvent.getHandlerList())) {
            return;
        }

        spawnPlayer = player;
        spawnCause = cause;
    }

    /**
     * PlayerSpawnChangeEvent と PlayerSetSpawnEvent。vanilla の
     * {@code setRespawnPosition(dimension, pos, angle, forced, sendMessage)} の先頭。
     *
     * <p>Paper はこの 5 引数の版を理由付きの版へ向け替えて、そちらで発火から書き込みまで行う。
     * その版は shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     *
     * <p>リスポーンで作り直している途中の ServerPlayer(まだプレイヤーの一覧に無い)では発火しない。
     * Paper 1.20.6 はその呼び出しを消している(「just copies old location into reused entity」)。
     * 発火すると、その ServerPlayer にまだ付け替わっていない CraftPlayer が新しく作られる。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/server/level/ServerPlayer.java:2460-2512、
     * src/main/java/net/minecraft/server/players/PlayerList.java:895
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean setSpawn(final ServerPlayer player, final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                                   final BlockPos pos, final float angle, final boolean forced, final boolean sendMessage) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerSpawnChangeEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause cause = spawnPlayer == player && spawnCause != null
                ? spawnCause : com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause.UNKNOWN;
        spawnPlayer = null;
        spawnCause = null;

        if (player.server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return true;
        }

        player.setRespawnPosition(dimension, pos, angle, forced, sendMessage, cause);

        return false;
    }


    // ------------------------------------------------------------ ブロックを壊す



    // ------------------------------------------------------------ 食事・盾・エンチャント

    /**
     * FoodLevelChangeEvent(満腹の効果)。vanilla が食べさせる前。
     * 値が差し替えられていたらその差でここで食べさせて false。
     */
    public static boolean saturation(final net.minecraft.world.entity.player.Player player, final int amplification) {
        final int old = player.getFoodData().getFoodLevel();
        final org.bukkit.event.entity.FoodLevelChangeEvent event = ShifuEvents.foodLevelChange(player, amplification + 1 + old);

        if (event == null) {
            return true;
        }

        if (event.isCancelled()) {
            return false;
        }

        if (event.getFoodLevel() == amplification + 1 + old) {
            return true;
        }

        player.getFoodData().eat(event.getFoodLevel() - old, 1.0F);

        return false;
    }

    /**
     * FoodLevelChangeEvent(食べ物を食べ終えたとき)。vanilla が満腹度を足す直前。
     * 値が差し替えられていたら、その差と元の saturation でここで足して false。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/world/food/FoodProperties.java.patch
     *
     * <p>FoodProperties は登録があるときだけここで引く。差し込み側で局所変数に受けていたときは、
     * 登録が無くても {@code stack.get(FOOD)} が 1 回増えていた。食べ物でなければ vanilla の行へ通す。
     */
    public static boolean eatFood(final net.minecraft.world.entity.player.Player player, final ItemStack stack) {
        if (!listening(org.bukkit.event.entity.FoodLevelChangeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.food.FoodProperties properties =
                stack.get(net.minecraft.core.component.DataComponents.FOOD);

        if (properties == null) {
            return true;
        }

        final int old = player.getFoodData().getFoodLevel();
        final org.bukkit.event.entity.FoodLevelChangeEvent event = CraftEventFactory.callFoodLevelChangeEvent(
                player, properties.nutrition() + old, stack);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getFoodLevel() == properties.nutrition() + old) {
            return true;
        }

        player.getFoodData().shifuAdd(event.getFoodLevel() - old, properties.saturation());

        return false;
    }

    private static LivingEntity shieldAttacker;

    /** 盾を無効にする攻撃者を置く({@code Player.blockUsingItem} から)。 */
    public static void shieldAttacker(final LivingEntity attacker) {
        if (!listening(io.papermc.paper.event.player.PlayerShieldDisableEvent.getHandlerList())) {
            return;
        }

        shieldAttacker = attacker;
    }


    // EntityLungeEvent は 26.x で入った Paper のイベントで、1.21.1 の API には無い。


    // ------------------------------------------------------------ GS4 query

    public static boolean silentQuery() {
        return !listening(com.destroystokyo.paper.event.server.GS4QueryEvent.getHandlerList());
    }

    private static com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse query(
            final com.destroystokyo.paper.event.server.GS4QueryEvent.QueryType type, final DatagramPacket packet,
            final com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse response) {
        final com.destroystokyo.paper.event.server.GS4QueryEvent event = new com.destroystokyo.paper.event.server.GS4QueryEvent(
                type, packet.getAddress(), response);
        event.callEvent();

        return event.getResponse();
    }

    /** GS4QueryEvent(BASIC)。vanilla の 7 行の書き出しの代わり。 */
    public static void queryBasic(final net.minecraft.server.rcon.NetworkDataOutputStream dos, final DatagramPacket packet,
                                  final String motd, final String map, final int players, final int maxPlayers,
                                  final int port, final String hostIp, final String gameVersion) throws java.io.IOException {
        final com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse response = query(
                com.destroystokyo.paper.event.server.GS4QueryEvent.QueryType.BASIC, packet,
                com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse.builder()
                        .motd(motd).map(map).currentPlayers(players).maxPlayers(maxPlayers).port(port).hostname(hostIp)
                        .gameVersion(gameVersion)
                        .serverVersion(org.bukkit.Bukkit.getServer().getName() + " on " + org.bukkit.Bukkit.getServer().getBukkitVersion())
                        .build());
        dos.writeString(response.getMotd());
        dos.writeString("SMP");
        dos.writeString(response.getMap());
        dos.writeString(Integer.toString(response.getCurrentPlayers()));
        dos.writeString(Integer.toString(response.getMaxPlayers()));
        dos.writeShort((short) response.getPort());
        dos.writeString(response.getHostname());
    }

    /** GS4QueryEvent(FULL)。vanilla の 20 行の書き出しの代わり。プレイヤー名の列は vanilla のまま。 */
    public static void queryFull(final net.minecraft.server.rcon.NetworkDataOutputStream dos, final DatagramPacket packet,
                                 final String motd, final String gameVersion, final String map, final int players,
                                 final int maxPlayers, final int port, final String hostIp,
                                 final String[] playerNames) throws java.io.IOException {
        List<com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse.PluginInformation> plugins = new ArrayList<>();

        if (((org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer()).getQueryPlugins()) {
            for (final org.bukkit.plugin.Plugin plugin : org.bukkit.Bukkit.getPluginManager().getPlugins()) {
                plugins.add(com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse.PluginInformation.of(
                        plugin.getName(), plugin.getDescription().getVersion()));
            }
        }

        final com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse response = query(
                com.destroystokyo.paper.event.server.GS4QueryEvent.QueryType.FULL, packet,
                com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse.builder()
                        .motd(motd).map(map).currentPlayers(players).maxPlayers(maxPlayers).port(port).hostname(hostIp)
                        .plugins(plugins).players(java.util.Arrays.asList(playerNames)).gameVersion(gameVersion)
                        .serverVersion(org.bukkit.Bukkit.getServer().getName() + " on " + org.bukkit.Bukkit.getServer().getBukkitVersion())
                        .build());
        final StringBuilder pluginsText = new StringBuilder(response.getServerVersion());

        if (!response.getPlugins().isEmpty()) {
            pluginsText.append(": ");
            final Iterator<com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse.PluginInformation> iterator = response.getPlugins().iterator();

            while (iterator.hasNext()) {
                final com.destroystokyo.paper.event.server.GS4QueryEvent.QueryResponse.PluginInformation info = iterator.next();
                pluginsText.append(info.getName());

                if (info.getVersion() != null) {
                    pluginsText.append(' ').append(info.getVersion().replace(";", ","));
                }

                if (iterator.hasNext()) {
                    pluginsText.append("; ");
                }
            }
        }

        dos.writeString("hostname");
        dos.writeString(response.getMotd());
        dos.writeString("gametype");
        dos.writeString("SMP");
        dos.writeString("game_id");
        dos.writeString("MINECRAFT");
        dos.writeString("version");
        dos.writeString(response.getGameVersion());
        dos.writeString("plugins");
        dos.writeString(pluginsText.toString());
        dos.writeString("map");
        dos.writeString(response.getMap());
        dos.writeString("numplayers");
        dos.writeString(Integer.toString(response.getCurrentPlayers()));
        dos.writeString("maxplayers");
        dos.writeString(Integer.toString(response.getMaxPlayers()));
        dos.writeString("hostport");
        dos.writeString(Integer.toString(response.getPort()));
        dos.writeString("hostip");
        dos.writeString(response.getHostname());
        queryPlayerNames = response.getPlayers().toArray(new String[0]);
    }

    private static String[] queryPlayerNames;

    /**
     * 直前の FULL の応答でプラグインが載せたプレイヤー名の列。vanilla はこのあと
     * {@code getPlayerNames()} の列を書き出すので、その局所変数へ入れ替える。
     * 差し替えが無ければ渡された列をそのまま返す。
     */
    public static String[] queryPlayers(final String[] vanilla) {
        final String[] names = queryPlayerNames;
        queryPlayerNames = null;

        return names == null ? vanilla : names;
    }

    /** WorldSaveEvent。保存の頭。 */
    public static void worldSave(final ServerLevel level) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
    }

    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めている世界(save-off)に出す。
     * Paper 1.21.1 の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
     * 0 以下のときは、Paper も出さないので出さない。
     * 呼ぶ所と読んだ位置は patches/events/generated/net-minecraft-server-MinecraftServer-worldsave.rules。
     */
    public static void worldSaveAuto(final MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList()) || server.autosavePeriod <= 0) {
            return;
        }

        for (final ServerLevel level : server.getAllLevels()) {
            if (level.paperConfig().chunks.autoSaveInterval.value() > 0 && level.noSave) {
                new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
            }
        }
    }

    /** SpawnChangeEvent の前。登録が無ければ控えない。 */
    public static org.bukkit.Location spawnBefore(final ServerLevel level) {
        return listening(org.bukkit.event.world.SpawnChangeEvent.getHandlerList())
                ? level.getWorld().getSpawnLocation()
                : null;
    }

    /** SpawnChangeEvent。vanilla が書いたあと。位置が同じなら出さない(Paper と同じ)。 */
    public static void spawnChanged(final ServerLevel level, final org.bukkit.Location previous) {
        if (previous == null) {
            return;
        }

        final org.bukkit.Location now = level.getWorld().getSpawnLocation();

        if (now.getBlockX() == previous.getBlockX() && now.getBlockY() == previous.getBlockY()
                && now.getBlockZ() == previous.getBlockZ()
                && now.getYaw() == previous.getYaw() && now.getPitch() == previous.getPitch()) {
            return;
        }

        new org.bukkit.event.world.SpawnChangeEvent(level.getWorld(), previous).callEvent();
    }

    /**
     * MapInitializeEvent。{@code setMapData} で置く前。
     * 1.20.6 の {@code MapItemSavedData.mapView} は欄の初期化子で作られるので、ここでは作らない。
     */
    public static void mapInitialize(final net.minecraft.world.level.saveddata.maps.MapId id,
                                     final net.minecraft.world.level.saveddata.maps.MapItemSavedData data) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())
                || !initializedMaps.add(id)) {
            return;
        }

        data.id = id;
        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }


    /**
     * BlockDamageEvent。壊し始めの判定が済んだあと。
     *
     * @return 壊し始めてよいか。即時破壊にされたら vanilla の insta mine へ回す
     */
    public static org.bukkit.event.block.BlockDamageEvent blockDamage(
            final ServerPlayer player, final net.minecraft.core.BlockPos pos,
            final net.minecraft.core.Direction face, final boolean insta) {
        if (!listening(org.bukkit.event.block.BlockDamageEvent.getHandlerList())) {
            return null;
        }

        return org.bukkit.craftbukkit.event.CraftEventFactory.callBlockDamageEvent(
                player, pos, face, player.getInventory().getSelected(), insta);
    }

    /** BlockDamageAbortEvent。壊すのをやめたとき。 */
    public static void blockDamageAbort(final ServerPlayer player, final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockDamageAbortEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callBlockDamageAbortEvent(
                player, pos, player.getInventory().getSelected());
    }


    /**
     * PlayerBedLeaveEvent。ベッドから出る直前。
     *
     * @return 出てよいか
     */
    public static boolean bedLeave(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerBedLeaveEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.Block bed = player.getSleepingPos()
                .<org.bukkit.block.Block>map(pos -> org.bukkit.craftbukkit.block.CraftBlock.at(player.level(), pos))
                .orElseGet(() -> player.getBukkitEntity().getLocation().getBlock());

        return new org.bukkit.event.player.PlayerBedLeaveEvent(
                player.getBukkitEntity(), bed, true).callEvent();
    }

    /**
     * PlayerChangedMainHandEvent と PlayerLocaleChangeEvent(1.21 の Paper は Bukkit の方だけ。com.destroystokyo の方は外れた)。
     * {@code updateOptions} が値を書き換える前。
     *
     */
    public static void clientOptions(final ServerPlayer player, final String oldLanguage,
                                     final net.minecraft.server.level.ClientInformation options) {
        if (ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent(player.getBukkitEntity(),
                    options.language(), options.viewDistance(),
                    com.destroystokyo.paper.ClientOption.ChatVisibility.valueOf(options.chatVisibility().name()),
                    options.chatColors(),
                    new com.destroystokyo.paper.PaperSkinParts(options.modelCustomisation()),
                    options.mainHand() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (player.getMainArm() != options.mainHand()
                && ShifuEvents.listening(org.bukkit.event.player.PlayerChangedMainHandEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedMainHandEvent(player.getBukkitEntity(),
                    player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (oldLanguage != null && oldLanguage.equals(options.language())) {
            return;
        }

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), options.language()).callEvent();
        }
    }

    /**
     * PlayerStartSpectatingEntityEvent と PlayerStopSpectatingEntityEvent。
     * 視点を移した直後。取り消されたら呼び出し元が元に戻す。
     *
     * @param from 前の視点
     * @param to   新しい視点。null は自分に戻す
     */
    public static boolean spectateChange(final ServerPlayer player, final net.minecraft.world.entity.Entity from,
                                         final net.minecraft.world.entity.Entity to) {
        if (to == null) {
            if (!ShifuEvents.listening(
                    com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent.getHandlerList())) {
                return true;
            }

            return new com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent(
                    player.getBukkitEntity(), from.getBukkitEntity()).callEvent();
        }

        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent(
                player.getBukkitEntity(), from.getBukkitEntity(), to.getBukkitEntity()).callEvent();
    }


    /**
     * PlayerArmSwingEvent(親は PlayerAnimationEvent)。腕を振る直前。
     *
     * <p>CraftBukkit はここで視線の先を引いて「空振り」を落としているが、
     * それは vanilla に無い判定なので入れていない。
     */
    public static boolean armSwing(final ServerPlayer player, final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerAnimationEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerArmSwingEvent(player.getBukkitEntity(),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand)).callEvent();
    }

    /**
     * PlayerSwapHandItemsEvent。持ち替える直前。
     *
     * @return 出したイベント。登録が無ければ null
     */
    public static org.bukkit.event.player.PlayerSwapHandItemsEvent swapHandItems(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerSwapHandItemsEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.event.player.PlayerSwapHandItemsEvent event =
                new org.bukkit.event.player.PlayerSwapHandItemsEvent(player.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(
                                player.getItemInHand(net.minecraft.world.InteractionHand.OFF_HAND)).clone(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(
                                player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND)).clone());
        event.callEvent();

        return event;
    }

    /** 持ち替えたあと、プラグインが差し替えた物があれば入れ直す。 */
    public static void swapHandItemsApply(final ServerPlayer player,
                                          final org.bukkit.event.player.PlayerSwapHandItemsEvent event) {
        if (event == null) {
            return;
        }

        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getMainHandItem()));
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,
                org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getOffHandItem()));
    }


    /**
     * PlayerHarvestBlockEvent。実を摘む直前。
     *
     * <p>落とす物は vanilla の行が決めるので、<b>{@code getItemsHarvested} の
     * 書き換えは使っていない。</b>
     */
    public static boolean harvestBlock(final net.minecraft.world.level.Level level,
                                       final BlockPos pos,
                                       final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.InteractionHand hand,
                                       final java.util.List<net.minecraft.world.item.ItemStack> drops) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerHarvestBlockEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerHarvestBlockEvent(
                level, pos, player, hand, drops).isCancelled();
    }

    /**
     * PlayerShearBlockEvent。ハサミで蜂の巣を切る直前。
     *
     * <p>落とす物は vanilla の行が決めるので、<b>{@code getDrops} の
     * 書き換えは使っていない。</b>
     */
    public static boolean shearBlock(final net.minecraft.world.level.Level level, final BlockPos pos,
                                     final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.item.ItemStack tool,
                                     final net.minecraft.world.item.ItemStack drop) {
        if (!ShifuEvents.listening(io.papermc.paper.event.block.PlayerShearBlockEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<org.bukkit.inventory.ItemStack> drops = new java.util.ArrayList<>();
        drops.add(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(drop));

        return new io.papermc.paper.event.block.PlayerShearBlockEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(tool),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand), drops).callEvent();
    }

    /**
     * PlayerBucketEntityEvent(魚なら PlayerBucketFishEvent)。バケツに入れる直前。
     *
     * <p>差し替えたバケツ({@code setEntityBucket})は vanilla の行が持つので使っていない。
     */
    public static boolean bucketEntity(final net.minecraft.world.entity.LivingEntity entity,
                                       final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.item.ItemStack bucket,
                                       final net.minecraft.world.item.ItemStack filled,
                                       final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEntityEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerFishBucketEvent(
                entity, player, bucket, filled, hand).isCancelled();
    }


    /**
     * PlayerItemCooldownEvent。クールダウンを入れる直前。
     *
     * @return 入れる長さ。取り消されたら null
     */
    public static Integer itemCooldown(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                       final net.minecraft.world.item.Item item, final int duration) {
        if (!(cooldowns instanceof net.minecraft.world.item.ServerItemCooldowns server)
                || !ShifuEvents.listening(io.papermc.paper.event.player.PlayerItemCooldownEvent.getHandlerList())) {
            return duration;
        }

        final io.papermc.paper.event.player.PlayerItemCooldownEvent event =
                new io.papermc.paper.event.player.PlayerItemCooldownEvent(server.player.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemType.minecraftToBukkit(item), duration);

        return event.callEvent() ? event.getCooldown() : null;
    }

    /**
     * PlayerNameEntityEvent。名札で名前を付ける直前。
     *
     * <p>差し替えた相手({@code setEntity})と名前({@code setName})は
     * vanilla の行が持つので使っていない。
     */
    public static boolean nameEntity(final net.minecraft.world.entity.player.Player user,
                                     final net.minecraft.world.entity.LivingEntity entity,
                                     final Component name) {
        if (!(user instanceof ServerPlayer player)
                || !ShifuEvents.listening(io.papermc.paper.event.player.PlayerNameEntityEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerNameEntityEvent(player.getBukkitEntity(),
                entity.getBukkitLivingEntity(), PaperAdventure.asAdventure(name), true).callEvent();
    }

    /** PlayerElytraBoostEvent。エリトラ中に花火を使う直前。 */
    public static boolean elytraBoost(final net.minecraft.world.entity.player.Player user,
                                      final net.minecraft.world.item.ItemStack stack,
                                      final net.minecraft.world.entity.projectile.FireworkRocketEntity firework,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerElytraBoostEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerElytraBoostEvent(
                (org.bukkit.entity.Player) user.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Firework) firework.getBukkitEntity(),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand)).callEvent();
    }

    /** PlayerStopUsingItemEvent。使うのをやめた直後。 */
    public static void stopUsingItem(final net.minecraft.world.entity.LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)
                || !ShifuEvents.listening(io.papermc.paper.event.player.PlayerStopUsingItemEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerStopUsingItemEvent(player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(player.getUseItem()),
                player.getTicksUsingItem()).callEvent();
    }


    /**
     * PlayerBedFailEnterEvent。寝られなかったとき。
     *
     * <p>爆発するかどうか({@code getWillExplode})は CraftBukkit が足した分岐で、
     * vanilla のこの経路には無い。渡しているのは取り消しだけ。
     */
    public static boolean bedFailEnter(final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.entity.player.Player.BedSleepingProblem reason,
                                       final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(io.papermc.paper.event.player.PlayerBedFailEnterEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerBedFailEnterEvent(serverPlayer.getBukkitEntity(),
                io.papermc.paper.event.player.PlayerBedFailEnterEvent.FailReason.values()[reason.ordinal()],
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                !level.dimensionType().bedWorks(),
                reason.getMessage() == null ? null : PaperAdventure.asAdventure(reason.getMessage())).callEvent();
    }


    /** PlayerResourcePackStatusEvent。リソースパックの結果を受け取った直後。 */
    public static void resourcePackStatus(final ServerPlayer player, final java.util.UUID id, final int action) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(), id,
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action]).callEvent();
    }

    /** PlayerAdvancementCriterionGrantEvent。進捗の条件が 1 つ埋まった直後。 */
    public static boolean advancementCriterion(final ServerPlayer player,
                                               final net.minecraft.advancements.AdvancementHolder advancement,
                                               final String criterionName) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent(
                player.getBukkitEntity(), advancement.toBukkit(), criterionName).callEvent();
    }

    /**
     * PlayerInventorySlotChangeEvent。持ち物の 1 枠が変わった直後。
     *
     * @return 進捗の判定を回してよいか
     */
    public static boolean inventorySlotChange(final ServerPlayer player, final int slot,
                                              final net.minecraft.world.item.ItemStack from,
                                              final net.minecraft.world.item.ItemStack to) {
        if (!ShifuEvents.listening(
                io.papermc.paper.event.player.PlayerInventorySlotChangeEvent.getHandlerList())) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerInventorySlotChangeEvent event =
                new io.papermc.paper.event.player.PlayerInventorySlotChangeEvent(player.getBukkitEntity(), slot,
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(from),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(to));
        event.callEvent();

        return event.shouldTriggerAdvancements();
    }


    /**
     * PrePlayerAttackEntityEvent。殴る直前。
     *
     * <p>Paper は「殴れない相手」でも出す。vanilla は
     * {@code isAttackable} と {@code skipAttackInteraction} を先に通すので、
     * <b>出しているのは殴れるときだけ。</b>
     */
    public static boolean prePlayerAttack(final net.minecraft.world.entity.player.Player player,
                                          final net.minecraft.world.entity.Entity target) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        io.papermc.paper.event.player.PrePlayerAttackEntityEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PrePlayerAttackEntityEvent(serverPlayer.getBukkitEntity(),
                target.getBukkitEntity(), true).callEvent();
    }

    /** PlayerAttackEntityCooldownResetEvent。殴ったあと攻撃力の溜めを戻す直前。 */
    public static boolean attackCooldownReset(final net.minecraft.world.entity.player.Player player,
                                              final net.minecraft.world.entity.Entity target) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent(
                serverPlayer.getBukkitEntity(), target.getBukkitEntity(),
                serverPlayer.getAttackStrengthScale(0.0F)).callEvent();
    }

    /** PlayerArmorChangeEvent。防具の 1 枠が変わった直後。 */
    public static void armorChange(final net.minecraft.world.entity.LivingEntity entity,
                                   final net.minecraft.world.entity.EquipmentSlot slot,
                                   final net.minecraft.world.item.ItemStack from,
                                   final net.minecraft.world.item.ItemStack to) {
        if (!(entity instanceof ServerPlayer player)
                || slot.getType() != net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR
                || !ShifuEvents.listening(
                        com.destroystokyo.paper.event.player.PlayerArmorChangeEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerArmorChangeEvent(player.getBukkitEntity(),
                com.destroystokyo.paper.event.player.PlayerArmorChangeEvent.SlotType.valueOf(slot.name()),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(from),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(to)).callEvent();
    }

    /** PlayerPickupExperienceEvent。経験値を拾う直前。 */
    public static boolean pickupExperience(final net.minecraft.world.entity.player.Player player,
                                           final net.minecraft.world.entity.ExperienceOrb orb) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent(serverPlayer.getBukkitEntity(),
                (org.bukkit.entity.ExperienceOrb) orb.getBukkitEntity()).callEvent();
    }

    /**
     * PlayerArmorStandManipulateEvent。防具立ての持ち物を入れ替える直前。
     *
     * <p>Paper は「入れ替えを止めている枠」の判定のあとに出す。vanilla の
     * 判定は if の連鎖なので途中に入れられず、<b>出しているのはメソッドの頭。</b>
     */
    public static boolean armorStandManipulate(final net.minecraft.world.entity.decoration.ArmorStand stand,
                                               final net.minecraft.world.entity.player.Player player,
                                               final net.minecraft.world.entity.EquipmentSlot slot,
                                               final net.minecraft.world.item.ItemStack held,
                                               final net.minecraft.world.InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        org.bukkit.event.player.PlayerArmorStandManipulateEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.player.PlayerArmorStandManipulateEvent(serverPlayer.getBukkitEntity(),
                (org.bukkit.entity.ArmorStand) stand.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(held),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stand.getItemBySlot(slot)),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getSlot(slot),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand)).callEvent();
    }


    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。
     * コマンドの一覧を送る直前。
     *
     * <p>Paper は消された名前を根から抜く。抜く口({@code removeCommand})が
     * 1.20.6 の木に無いので、<b>出しているだけで反映はしていない。</b>
     */
    public static void commandSend(final ServerPlayer player,
                                   final com.mojang.brigadier.tree.RootCommandNode<
                                           net.minecraft.commands.SharedSuggestionProvider> root) {
        if (ShifuEvents.listening(
                com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent<>(
                    player.getBukkitEntity(), (com.mojang.brigadier.tree.RootCommandNode) root, false).callEvent();
        }

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerCommandSendEvent.getHandlerList())) {
            return;
        }

        final java.util.Set<String> names = new java.util.LinkedHashSet<>();

        for (final com.mojang.brigadier.tree.CommandNode<net.minecraft.commands.SharedSuggestionProvider> node
                : root.getChildren()) {
            names.add(node.getName());
        }

        new org.bukkit.event.player.PlayerCommandSendEvent(player.getBukkitEntity(), names).callEvent();
    }

    /** ProfileWhitelistVerifyEvent に登録があるか。 */
    public static boolean whitelistVerifyListening() {
        return ShifuEvents.listening(
                com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList());
    }

    /** ProfileWhitelistVerifyEvent。ホワイトリストを見るとき。 */
    public static boolean whitelistVerify(final com.mojang.authlib.GameProfile profile, final boolean enforcing,
                                          final boolean whitelisted, final boolean op) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList())) {
            return whitelisted;
        }

        final com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent event =
                new com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent(
                        com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), enforcing, whitelisted, op,
                        org.spigotmc.SpigotConfig.whitelistMessage);
        event.callEvent();

        return event.isWhitelisted();
    }

    /** PlayerRecipeBookSettingsChangeEvent。レシピ本の設定を変える直前。 */
    public static boolean recipeBookSettings(final ServerPlayer player,
                                             final net.minecraft.world.inventory.RecipeBookType type,
                                             final boolean open, final boolean filtering) {
        if (!ShifuEvents.listening(
                org.bukkit.event.player.PlayerRecipeBookSettingsChangeEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.player.PlayerRecipeBookSettingsChangeEvent(player.getBukkitEntity(),
                org.bukkit.event.player.PlayerRecipeBookSettingsChangeEvent.RecipeBookType.values()[type.ordinal()],
                open, filtering).callEvent();
    }

    /** PlayerPickItemEvent。持ち替え(ピック)の直前。 */
    public static boolean pickItem(final ServerPlayer player, final int sourceSlot) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerPickItemEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerPickItemEvent(player.getBukkitEntity(),
                player.getInventory().selected, sourceSlot).callEvent();
    }

    /** PlayerEditBookEvent に登録があるか。書き換える前の本を控えるかの判断に使う。 */
    public static org.bukkit.inventory.meta.BookMeta bookMeta(final net.minecraft.world.item.ItemStack stack) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerEditBookEvent.getHandlerList())) {
            return null;
        }

        return (org.bukkit.inventory.meta.BookMeta)
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack).getItemMeta();
    }

    /**
     * PlayerEditBookEvent。本を書き換えた直後。
     *
     * <p>取り消されたら控えておいた中身に戻し、プラグインが直していれば
     * その中身を入れる。
     */
    public static void editBook(final ServerPlayer player, final int slot,
                                final org.bukkit.inventory.meta.BookMeta before,
                                final net.minecraft.world.item.ItemStack after, final boolean signing) {
        if (before == null) {
            return;
        }

        final org.bukkit.inventory.ItemStack mirror =
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(after);
        final org.bukkit.inventory.meta.BookMeta now = (org.bukkit.inventory.meta.BookMeta) mirror.getItemMeta();
        final org.bukkit.event.player.PlayerEditBookEvent event = new org.bukkit.event.player.PlayerEditBookEvent(
                player.getBukkitEntity(), slot, before, now, signing);

        if (!event.callEvent()) {
            mirror.setItemMeta(before);
            return;
        }

        if (event.getNewBookMeta() != now) {
            mirror.setItemMeta(event.getNewBookMeta());
        }
    }


    /**
     * PlayerInteractEntityEvent(位置つきなら PlayerInteractAtEntityEvent)。
     * 相手に触る直前。
     */
    public static boolean interactEntity(final ServerPlayer player, final net.minecraft.world.entity.Entity target,
                                         final net.minecraft.world.InteractionHand hand, final Vec3 at) {
        final org.bukkit.event.HandlerList handlers = at == null
                ? org.bukkit.event.player.PlayerInteractEntityEvent.getHandlerList()
                : org.bukkit.event.player.PlayerInteractAtEntityEvent.getHandlerList();

        if (!ShifuEvents.listening(handlers)) {
            return true;
        }

        final org.bukkit.inventory.EquipmentSlot slot =
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand);

        if (at == null) {
            return new org.bukkit.event.player.PlayerInteractEntityEvent(player.getBukkitEntity(),
                    target.getBukkitEntity(), slot).callEvent();
        }

        return new org.bukkit.event.player.PlayerInteractAtEntityEvent(player.getBukkitEntity(),
                target.getBukkitEntity(),
                new org.bukkit.util.Vector(at.x, at.y, at.z), slot).callEvent();
    }


    /**
     * PlayerLoginEvent。プレイヤーを世界に置く直前。
     *
     * <p>Paper は {@code PlayerList.canPlayerLogin} の中で出しているが、
     * そこは vanilla では {@code ServerPlayer} がまだ無い。Shifu は login-event = vanilla(既定)のとき
     * <b>{@code placeNewPlayer} の頭</b>で出し、断られたら接続を切る。
     *
     * <p>login-event = paper({@link ShifuBootstrap#paperLoginEvent})のときは、PlayerLoginEvent に登録があれば
     * {@link #playerLoginCheck} が Paper と同じくログインの段で出すので、ここでは出さない。ログインの段を通らずに
     * placeNewPlayer へ来たもの(ログインの段のあとに登録されたときなど)だけ、ここで出して、断られたら接続を切る。
     *
     * @return 続けてよいか
     */
    public static boolean playerLogin(final ServerPlayer player, final net.minecraft.network.Connection connection) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return true;
        }

        // login-event = paper のとき、ログインの段で PlayerLoginEvent を出して通した接続(playerLoginCheck)。ここではもう出さない
        if (LOGIN_STAGE.remove(connection) != null) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // realAddress は Paper と同じく接続そのものの住所(プロキシを通すと address は転送された住所になる)。
        // 読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // vanilla も同じ場面(handleConfigurationFinished で canPlayerLogin が断ったとき)は設定の段の
        // listener の disconnect で切る。理由のパケットを送ってから閉じる
        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerCommonPacketListenerImpl common) {
            common.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

    // ------------------------------------------------------------ PlayerLoginEvent(ログインの段)

    /**
     * ログインの段で PlayerLoginEvent を出して通した接続。値の player は参加まで持ち回る ServerPlayer
     * (同じ UUID のプレイヤーが入っていて持ち回らないとき、もう渡したときは null)。接続が消えれば落ちる。
     * 入れるのは login-event = paper のときの {@link #playerLoginCheck} だけで、vanilla(既定)のときは空のまま。
     */
    private static final java.util.Map<net.minecraft.network.Connection, LoginStage> LOGIN_STAGE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static final class LoginStage {
        private ServerPlayer player;
    }

    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(verifyLoginAndFinishConnectionSetup)で、
     * vanilla の禁止・ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、
     * 圧縮と成功のパケットを送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは設定の段の終わりの判定、
     * 持ち回りの入口、placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳の鍵で KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:236、
     *   Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/players/PlayerList.java:720
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginCheck(
            final net.minecraft.server.MinecraftServer server, final net.minecraft.network.Connection connection,
            final com.mojang.authlib.GameProfile profile,
            net.minecraft.network.chat.Component vanilla) {
        // login-event = vanilla(既定)では出さない。PlayerLoginEvent は placeNewPlayer の頭の playerLogin が出す
        if (!ShifuBootstrap.paperLoginEvent || !ShifuEvents.listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return vanilla;
        }

        final net.minecraft.server.players.PlayerList list = server.getPlayerList();
        // Paper と同じく、出す前に同じ UUID で入っている人(proxy-login = paper なら同じ名前の人も)を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        // 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/network/ServerCommonPacketListenerImpl.java:393
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // vanilla の getPlayerForLogin で作る(MOD がそこへ差し込んだ処理も通る)。設定はまだ無いので既定(Paper も同じ)。
        // 持ち回りの入口(hasLoginPlayer)は、まだ何も控えていないので素通りになる
        final ServerPlayer player = list.getPlayerForLogin(profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final java.net.InetAddress realAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname, address, realAddress);
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final net.kyori.adventure.text.Component initial = vanilla == null ? null : PaperAdventure.asAdventure(vanilla);

        if (vanilla != null) {
            event.disallow(kind, initial);
        }

        event.callEvent();

        if (online != null) {
            // 進捗の入れ物の持ち主を、入っている人に戻す
            list.getPlayerAdvancements(online);
        }

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            final LoginStage stage = new LoginStage();
            stage.player = online == null ? player : null;
            LOGIN_STAGE.put(connection, stage);

            return null;
        }

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.kickMessage())) {
            return vanilla;
        }

        return PaperAdventure.asVanilla(event.kickMessage());
    }

    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/players/PlayerList.java:709
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/players/PlayerList.java:699(同じ名前)
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/players/PlayerList.java:708(保存)
     *
     * @return 切った人の数(PlayerKickEvent で取り消された人は数えない)
     */
    private static int loginKickDuplicate(final net.minecraft.server.players.PlayerList list,
                                          final com.mojang.authlib.GameProfile profile) {
        final java.util.List<ServerPlayer> same = new java.util.ArrayList<>();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())
                    || ProxyForwarding.sameNameLogin(player, profile)) {
                same.add(player);
            }
        }

        int kicked = 0;

        for (final ServerPlayer player : same) {
            list.shifuSave(player);
            kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));

            if (kickPending(player)) {
                kicked++;
            } else {
                spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

    /** 同じ UUID で入っているプレイヤー(vanilla がログインで切る相手)。 */
    private static ServerPlayer loginOnline(final net.minecraft.server.players.PlayerList list,
                                            final com.mojang.authlib.GameProfile profile) {
        final ServerPlayer known = list.getPlayer(profile.getId());

        if (known != null) {
            return known;
        }

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())) {
                return player;
            }
        }

        return null;
    }

    /** vanilla の canPlayerLogin が返した断る文の種類。翻訳の鍵で見分ける(vanilla の文でなければ KICK_OTHER)。 */
    private static org.bukkit.event.player.PlayerLoginEvent.Result loginKind(
            final net.minecraft.network.chat.Component reason) {
        // ProfileWhitelistVerifyEvent のプラグインが差し替えた文(vanilla の翻訳の鍵ではない)
        if (reason != null && reason == whitelistKickGiven) {
            return org.bukkit.event.player.PlayerLoginEvent.Result.KICK_WHITELIST;
        }

        final String key = reason != null && reason.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable ? translatable.getKey() : "";

        return switch (key) {
            case "multiplayer.disconnect.banned.reason", "multiplayer.disconnect.banned_ip.reason" ->
                    org.bukkit.event.player.PlayerLoginEvent.Result.KICK_BANNED;
            case "multiplayer.disconnect.not_whitelisted" -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_WHITELIST;
            case "multiplayer.disconnect.server_full" -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL;
            default -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_OTHER;
        };
    }

    /**
     * 設定の段の終わりに vanilla がもう一度見る canPlayerLogin の結果。ログインの段で PlayerLoginEvent を出して
     * 通した接続は、Paper と同じく判定しない(この版の Paper は設定の段の終わりに判定しない)。それ以外は
     * vanilla の判定のまま(login-event = vanilla のときはいつもそのまま)。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginRecheck(
            final net.minecraft.network.Connection connection, final net.minecraft.network.chat.Component vanilla) {
        final LoginStage stage = LOGIN_STAGE.get(connection);

        return stage != null ? null : vanilla;
    }

    /**
     * getPlayerForLogin が作る代わりに、ログインの段で作った ServerPlayer を渡すか(同じ GameProfile で通したもの)。
     * login-event = vanilla のときは {@link #LOGIN_STAGE} が空なので false。
     */
    public static boolean hasLoginPlayer(final com.mojang.authlib.GameProfile profile) {
        return loginStage(profile) != null;
    }

    /**
     * ログインの段で作って PlayerLoginEvent に渡した ServerPlayer を、参加するプレイヤーとして渡す
     * (Paper と同じく、プラグインがイベントで持った Player が参加するプレイヤーになる)。
     */
    public static ServerPlayer takeLoginPlayer(final net.minecraft.server.players.PlayerList list,
                                               final com.mojang.authlib.GameProfile profile,
                                               final net.minecraft.server.level.ClientInformation information) {
        final LoginStage stage = loginStage(profile);
        final ServerPlayer player = stage.player;
        stage.player = null;
        // vanilla はここで受け取った設定で作る。ログインの段では既定の設定で作ったので入れ直す(Paper も同じ)
        player.updateOptions(information);
        // UUID ごとの進捗の入れ物の持ち主を、このプレイヤーに戻す
        list.getPlayerAdvancements(player);

        return player;
    }

    private static LoginStage loginStage(final com.mojang.authlib.GameProfile profile) {
        synchronized (LOGIN_STAGE) {
            for (final LoginStage stage : LOGIN_STAGE.values()) {
                if (stage.player != null && stage.player.getGameProfile() == profile) {
                    return stage;
                }
            }
        }

        return null;
    }

    /** PlayerConnectionCloseEvent。繋がりが切れた直後。 */
    public static void connectionClose(final net.minecraft.network.Connection connection) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent.getHandlerList())) {
            return;
        }

        if (!(connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerGamePacketListenerImpl listener)) {
            return;
        }

        final com.mojang.authlib.GameProfile profile = listener.player.getGameProfile();
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();

        new com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent(profile.getId(), profile.getName(),
                address, false).callEvent();
    }


    /**
     * PlayerBucketFillEvent。バケツに入れる直前。
     *
     * <p>差し替えた持ち物({@code setItemStack})は vanilla の行が持つので使っていない。
     */
    public static boolean bucketFill(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.entity.LivingEntity target,
                                     final net.minecraft.world.item.ItemStack bucket,
                                     final net.minecraft.world.item.Item filled,
                                     final net.minecraft.world.InteractionHand hand) {
        if (!(player instanceof ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent(
                (net.minecraft.server.level.ServerLevel) player.level(), player, target.blockPosition(),
                target.blockPosition(), null, bucket, filled, hand).isCancelled();
    }

    /**
     * PlayerBucketEmptyEvent。バケツの中身を置く直前。
     *
     * <p>置いたあとの持ち物の差し替えは vanilla の行が持つので使っていない。
     */
    public static boolean bucketEmpty(final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.phys.BlockHitResult hit,
                                      final net.minecraft.world.item.ItemStack bucket,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!(player instanceof ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.core.Direction face = hit == null
                ? net.minecraft.core.Direction.UP : hit.getDirection();

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                (net.minecraft.server.level.ServerLevel) level, player, pos, pos, face, bucket, hand).isCancelled();
    }


    /**
     * PlayerSignCommandPreprocessEvent。看板のコマンドを走らせる直前。
     *
     * <p>差し替えた文({@code setMessage})と差し替えた本人({@code setPlayer})は
     * vanilla の行が持つので使っていない。
     */
    public static boolean signCommand(final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                      final String command, final boolean front) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        final String text = command.startsWith("/") ? command : "/" + command;

        return new io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent(serverPlayer.getBukkitEntity(),
                text, new org.bukkit.craftbukkit.util.LazyPlayerSet(serverPlayer.getServer()),
                (org.bukkit.block.Sign) org.bukkit.craftbukkit.block.CraftBlock.at(
                        sign.getLevel(), sign.getBlockPos()).getState(),
                front ? org.bukkit.block.sign.Side.FRONT : org.bukkit.block.sign.Side.BACK).callEvent();
    }


    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。出すのは主スレッドでも netty のスレッドでもないスレッドで、
     * オンライン認証なら vanilla の認証のスレッド、平文とプロキシの問い合わせの答えならここで立てるスレッド
     * (「User Authenticator (Shifu) #n」)。Paper はどちらも認証のスレッドの溜まり(authenticatorPool)で出す。
     *
     * <p>作り方は Paper と同じにする。構築子は {@code (名前, 住所, rawAddress, UUID, 転送の有無, プロフィール, hostname)}。
     * 転送の有無は login の transferred。
     * rawAddress は接続そのものの住所(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値で vanilla の続き(startClientVerification)へ入り直し、false を返す。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.21.1):
     *   patches/server/0175-Add-more-fields-to-AsyncPreLoginEvent.patch:46(構築子)、
     *   patches/server/0175-Add-more-fields-to-AsyncPreLoginEvent.patch:44(rawAddress)、
     *   patches/server/0176-Player.setPlayerProfile-API.patch:33(asBukkitMirror)、
     *   patches/server/0176-Player.setPlayerProfile-API.patch:38(complete(true))、
     *   patches/server/0175-Add-more-fields-to-AsyncPreLoginEvent.patch:50(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        try {
            return preLoginFire(server, connection, profile);
        } catch (final Exception e) {
            // Paper は fireEvents の例外を全部受け、「Failed to verify username!」で切って例外を記録に出す
            final net.minecraft.network.chat.Component reason = PaperAdventure.asVanilla(
                    net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                            .deserialize("Failed to verify username!"));

            if (connection.getPacketListener()
                    instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                login.disconnect(reason);
            } else {
                connection.disconnect(reason);
            }

            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                    "Exception verifying " + profile.getName(), e);

            return false;
        }
    }

    /** {@link #preLogin} の中身。外へ出た例外は preLogin が受ける。 */
    private static boolean preLoginFire(final net.minecraft.server.MinecraftServer server,
                                        final net.minecraft.network.Connection connection,
                                        final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // preLoginAccepted が変えられたプロフィールで入り直した呼び出し。もう出したので、そのまま進める
        if (PRE_LOGIN_REDO.get() == profile) {
            return true;
        }

        // netty のスレッド(平文の handleHello と、プロキシの問い合わせの答え)では出さず、Paper と同じく別のスレッドで出す。
        // 同期の PlayerPreLoginEvent は主スレッドの次の tick を待つ。netty のスレッドで待つと、主スレッドが同じスレッドの
        // 別の接続を切るとき(Connection.disconnect が閉じ終わるのを待つ)に互いに待って止まる。
        // オンライン認証の道は vanilla の認証のスレッドで呼ばれるので、そのまま出す
        if (connection.channel.eventLoop().inEventLoop()) {
            final Thread thread = new Thread(() -> {
                PRE_LOGIN_OWN.set(Boolean.TRUE);

                if (preLogin(server, connection, profile)) {
                    // 通った。vanilla の続き(startClientVerification)へ同じプロフィールで入り直す
                    preLoginAccepted(connection, profile, true);
                }
            }, "User Authenticator (Shifu) #" + PRE_LOGIN_THREADS.incrementAndGet());
            thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(
                    com.mojang.logging.LogUtils.getLogger()));
            thread.start();

            return false;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        // 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:314
        if (PRE_LOGIN_OWN.get() == null && !connection.isConnected()) {
            return false;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの住所(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // 転送(transfer)で来た接続か。Paper と同じく login の値
        final boolean transferred = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login && login.transferred;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(), transferred,
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期版。主スレッドへ渡して待つ(Paper と同じ)
        if (ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerPreLoginEvent sync =
                    new org.bukkit.event.player.PlayerPreLoginEvent(accepted.getName(), address, accepted.getId());

            if (result != org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
                sync.disallow(org.bukkit.event.player.PlayerPreLoginEvent.Result.valueOf(result.name()),
                        event.getKickMessage());
            }

            final org.bukkit.craftbukkit.util.Waitable<org.bukkit.event.player.PlayerPreLoginEvent.Result> waitable =
                    new org.bukkit.craftbukkit.util.Waitable<>() {
                        @Override
                        protected org.bukkit.event.player.PlayerPreLoginEvent.Result evaluate() {
                            sync.callEvent();

                            return sync.getResult();
                        }
                    };
            server.processQueue.add(waitable);

            try {
                if (waitable.get() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                    if (connection.getPacketListener()
                            instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason = PaperAdventure.asVanilla(
                        net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                                .deserialize("Failed to verify username!"));

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + profile.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

    /**
     * 名前・UUID・プロパティ(名前、値、署名)が同じか。CraftPlayerProfile の {@code getProperties().contains} は
     * 名前しか見ないので、HashSet に移して ProfileProperty の equals で比べる。
     */
    private static boolean preLoginSameProfile(final com.destroystokyo.paper.profile.PlayerProfile a,
                                               final com.destroystokyo.paper.profile.PlayerProfile b) {
        return java.util.Objects.equals(a.getId(), b.getId()) && java.util.Objects.equals(a.getName(), b.getName())
                && new java.util.HashSet<>(a.getProperties()).equals(new java.util.HashSet<>(b.getProperties()));
    }

    /** {@link #preLoginAccepted} が vanilla の続きへ入り直しているあいだ、その呼び出しに渡したプロフィール。 */
    private static final ThreadLocal<com.mojang.authlib.GameProfile> PRE_LOGIN_REDO = new ThreadLocal<>();

    /** netty のスレッドで呼ばれたときに立てるスレッドの番号。 */
    private static final java.util.concurrent.atomic.AtomicInteger PRE_LOGIN_THREADS =
            new java.util.concurrent.atomic.AtomicInteger();

    /** preLoginFire が netty のスレッドから立てたスレッドの中で TRUE。オンライン認証の道と見分ける。 */
    private static final ThreadLocal<Boolean> PRE_LOGIN_OWN = new ThreadLocal<>();

    /**
     * AsyncPlayerPreLoginEvent が通ったあと。プラグインがプロフィールを変えていたら、その値で vanilla の続き
     * (startClientVerification)へ入り直し、呼ぶ側の vanilla の行は飛ばす。変えていなければ何もしない。
     *
     * @return 呼ぶ側の vanilla の行へ進んでよいか
     */
    private static boolean preLoginAccepted(final net.minecraft.network.Connection connection,
                                            final com.mojang.authlib.GameProfile accepted, final boolean changed) {
        if (!changed || !(connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login)) {
            return true;
        }

        PRE_LOGIN_REDO.set(accepted);

        try {
            login.shifuStartClientVerification(accepted);
        } finally {
            PRE_LOGIN_REDO.remove();
        }

        return false;
    }


    /** PlayerUseUnknownEntityEvent。相手が見つからないまま触ったとき。 */
    public static void useUnknownEntity(final ServerPlayer player,
                                        final net.minecraft.network.protocol.game.ServerboundInteractPacket packet,
                                        final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent(player.getBukkitEntity(),
                packet.getEntityId(), packet.isAttack(),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand),
                new org.bukkit.util.Vector()).callEvent();
    }


    /**
     * PlayerSpawnLocationEvent。出る場所が決まった直後。プラグインが直した場所へ移す。
     * 1.21 の Paper は子の PlayerInitialSpawnEvent を外し、PlayerSpawnLocationEvent を直に出す
     * (読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271)。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * 木の中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity の構築子の乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2132(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


    /**
     * PlayerRecipeBookClickEvent。レシピ本から並べる直前。Paper と同じく com.destroystokyo の版を出し、
     * org.bukkit の版に登録があればそちらにも渡す。
     *
     * <p>プラグインがレシピか「全部並べる」を変えたら、その内容でここで並べて false を返す(呼ぶ側は vanilla の行を飛ばす)。
     * イベントの中で画面が閉じられたら並べない(Paper と同じ)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java(handlePlaceRecipe)
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean recipeBookClick(final ServerPlayer player,
                                          final net.minecraft.resources.ResourceLocation recipe,
                                          final boolean makeAll) {
        final boolean paper = ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent.getHandlerList());
        final boolean bukkit = ShifuEvents.listening(org.bukkit.event.player.PlayerRecipeBookClickEvent.getHandlerList());
        if (!paper && !bukkit) {
            return true;
        }

        org.bukkit.NamespacedKey key = org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(recipe);
        boolean all = makeAll;
        if (paper) {
            final com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent event =
                    new com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent(player.getBukkitEntity(), key, all);
            if (!event.callEvent()) {
                return false;
            }

            key = event.getRecipe();
            all = event.isMakeAll();
        }

        if (bukkit) {
            final org.bukkit.inventory.Recipe found = player.getBukkitEntity().getServer().getRecipe(key);
            if (found == null) {
                return false;
            }

            final org.bukkit.event.player.PlayerRecipeBookClickEvent event =
                    org.bukkit.craftbukkit.event.CraftEventFactory.callRecipeBookClickEvent(player, found, all);
            key = ((org.bukkit.Keyed) event.getRecipe()).getKey();
            all = event.isShiftClick();
        }

        if (!(player.containerMenu instanceof net.minecraft.world.inventory.RecipeBookMenu)) {
            return false;
        }

        final net.minecraft.resources.ResourceLocation chosen = org.bukkit.craftbukkit.util.CraftNamespacedKey.toMinecraft(key);
        if (chosen.equals(recipe) && all == makeAll) {
            return true;
        }

        final boolean placeAll = all;
        player.server.getRecipeManager().byKey(chosen).ifPresent(holder ->
                ((net.minecraft.world.inventory.RecipeBookMenu) player.containerMenu).handlePlacement(placeAll, (net.minecraft.world.item.crafting.RecipeHolder<?>) holder, player));
        return false;
    }


    /**
     * handleIntention の頭(patches/events/generated の規則)。何もしない。
     *
     * <p>PlayerHandshakeEvent と BungeeCord の転送は {@link ProxyForwarding#handshake} が、Paper と同じく
     * login の listener を置いた直後に出す(patches/events/proxy.rules)。ここは状態の問い合わせ(STATUS)でも通り、
     * Paper はそこでは出さない。規則は足すだけにしているので、呼び出しは残して中身を空にした。
     *
     * @return いつも true(vanilla の行へ進む)
     */
    public static boolean handshake(final net.minecraft.network.Connection connection, final String hostName) {
        return true;
    }


    /** PlayerReadyArrowEvent。使う矢を選ぶ判定の末尾から。 */
    public static boolean readyArrow(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.item.ItemStack bow,
                                     final net.minecraft.world.item.ItemStack arrow) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        com.destroystokyo.paper.event.player.PlayerReadyArrowEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerReadyArrowEvent(serverPlayer.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(bow),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(arrow)).callEvent();
    }

    /**
     * PlayerReadyArrowEvent。手に持った矢を選ぶ判定({@code getHeldProjectile} に渡す判定)に発火を足したもの。
     * 登録が無ければ渡された判定をそのまま返す。
     */
    public static java.util.function.Predicate<net.minecraft.world.item.ItemStack> readyArrowHeld(
            final java.util.function.Predicate<net.minecraft.world.item.ItemStack> supported,
            final net.minecraft.world.entity.player.Player player,
            final net.minecraft.world.item.ItemStack bow) {
        if (!(player instanceof ServerPlayer)
                || !ShifuEvents.listening(
                        com.destroystokyo.paper.event.player.PlayerReadyArrowEvent.getHandlerList())) {
            return supported;
        }

        return supported.and(arrow -> readyArrow(player, bow, arrow));
    }


    /**
     * PlayerFailMoveEvent。移動の packet をはねる直前。
     *
     * @return はねてよいか(許されなかったか、登録が無い)。許されたら false で、vanilla のはねる文を飛ばす
     */
    public static boolean failMove(final ServerPlayer player,
                                   final io.papermc.paper.event.player.PlayerFailMoveEvent.FailReason reason,
                                   final double toX, final double toY, final double toZ,
                                   final float toYaw, final float toPitch) {
        failMoveLogWarning = true;

        final io.papermc.paper.event.player.PlayerFailMoveEvent event =
                fireFailMove(player, reason, true, toX, toY, toZ, toYaw, toPitch);

        if (event == null) {
            return true;
        }

        if (event.isAllowed()) {
            return false;
        }

        failMoveLogWarning = event.getLogWarning();

        return true;
    }


    /** 直前の {@link #failMove} が許さなかったときの、プラグインの getLogWarning。読んだら true に戻す。 */
    private static boolean failMoveLogWarning = true;

    /**
     * 許されなかった移動の警告を出すか(Paper の getLogWarning)。{@link #failMove} の直後に読む。
     * 読むと控えを true に戻す。failMove を置く規則が当たらずに読み出しだけが残っても、
     * 前の packet の控えを引き継がず、vanilla と同じく警告を出す。
     */
    public static boolean failMoveLogWarning() {
        final boolean log = failMoveLogWarning;
        failMoveLogWarning = true;

        return log;
    }


    /**
     * PlayerFailMoveEvent(CLIPPED_INTO_BLOCK)。handleMovePlayer の、移動を当てるかの条件の最後の項を包む
     * (patches/expr/fail-move-clip.rules)。前の項(noPhysics、isSleeping)が真なら呼ばれない。
     * 偽なら vanilla は packet を受ける前の場所へ戻すので、ここで出す。許されたら true を返して移動を当てる
     * (Paper と同じ)。
     *
     * @return 移動を当てるか。登録が無ければ渡された値
     */
    public static boolean clippedIntoBlock(final boolean allowMovement, final ServerPlayer player,
                                           final double toX, final double toY, final double toZ,
                                           final float toYaw, final float toPitch) {
        if (allowMovement) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerFailMoveEvent event = fireFailMove(player,
                io.papermc.paper.event.player.PlayerFailMoveEvent.FailReason.CLIPPED_INTO_BLOCK, false,
                toX, toY, toZ, toYaw, toPitch);

        return event != null && event.isAllowed();
    }


    /**
     * PlayerFailMoveEvent を出す。登録が無ければ null。
     * from は Paper の fireFailMove と同じく、接続が控えている直前の位置(前の PlayerMoveEvent の to か、テレポートの行き先)。
     */
    private static io.papermc.paper.event.player.PlayerFailMoveEvent fireFailMove(final ServerPlayer player,
            final io.papermc.paper.event.player.PlayerFailMoveEvent.FailReason reason, final boolean logWarning,
            final double toX, final double toY, final double toZ, final float toYaw, final float toPitch) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerFailMoveEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.Location from = player.connection.shifuLastMove();
        final org.bukkit.Location to = new org.bukkit.Location(bukkit.getWorld(), toX, toY, toZ, toYaw, toPitch);
        final io.papermc.paper.event.player.PlayerFailMoveEvent event =
                new io.papermc.paper.event.player.PlayerFailMoveEvent(bukkit, reason, false, logWarning, from, to);
        event.callEvent();

        return event;
    }


    /** PlayerTrackEntityEvent。相手が見えるようになる直前。 */
    public static boolean trackEntity(final ServerPlayer player, final net.minecraft.world.entity.Entity entity) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerTrackEntityEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerTrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }

    /** PlayerUntrackEntityEvent。相手が見えなくなった直後。取り消しは無い。 */
    public static void untrackEntity(final ServerPlayer player, final net.minecraft.world.entity.Entity entity) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerUntrackEntityEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerUntrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }


    /**
     * AsyncTabCompleteEvent。補完の要求が届いた直後、main へ渡す手前。
     *
     * <p>vanilla は {@code PacketUtils.ensureRunningOnSameThread} で main へ
     * 積み直す。その手前は受信の担い手の上なので、そこで発火すれば Paper と
     * 同じく main の外で聞ける。main で 2 度目に通るときは何もしない。
     *
     * <p>返り値は「vanilla の道へ進んでよいか」。プラグインが答えを出した
     * (isHandled)ときと、答えを出さずに取り消したときだけ false。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:811
     */
    public static boolean asyncTabComplete(
            final net.minecraft.server.network.ServerGamePacketListenerImpl listener,
            final net.minecraft.server.MinecraftServer server,
            final net.minecraft.server.level.ServerPlayer player,
            final net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket packet) {
        if (server.isSameThread()
                || !listening(com.destroystokyo.paper.event.server.AsyncTabCompleteEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.server.AsyncTabCompleteEvent event =
                new com.destroystokyo.paper.event.server.AsyncTabCompleteEvent(
                        player.getBukkitEntity(), packet.getCommand(), true, null);
        event.callEvent();

        if (!event.isHandled()) {
            return !event.isCancelled();
        }

        if (event.isCancelled() || event.completions().isEmpty()) {
            return false;
        }

        final com.mojang.brigadier.StringReader reader =
                new com.mojang.brigadier.StringReader(packet.getCommand());

        if (reader.canRead() && reader.peek() == '/') {
            reader.skip();
        }

        final com.mojang.brigadier.suggestion.SuggestionsBuilder head =
                new com.mojang.brigadier.suggestion.SuggestionsBuilder(
                        packet.getCommand(), reader.getTotalLength());
        final com.mojang.brigadier.suggestion.SuggestionsBuilder builder =
                head.createOffset(head.getInput().lastIndexOf(' ') + 1);

        for (final com.destroystokyo.paper.event.server.AsyncTabCompleteEvent.Completion one
                : event.completions()) {
            final net.minecraft.network.chat.Component tooltip = one.tooltip() == null
                    ? null : io.papermc.paper.adventure.PaperAdventure.asVanilla(one.tooltip());
            final Integer number = com.google.common.primitives.Ints.tryParse(one.suggestion());

            if (number != null) {
                builder.suggest(number, tooltip);
            } else {
                builder.suggest(one.suggestion(), tooltip);
            }
        }

        listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(
                packet.getId(), builder.buildFuture().join()));

        return false;
    }


    /**
     * PlayerTradeEvent(村人)と PlayerPurchaseEvent(Bukkit の API で作った商人)。取引を確定する直前。
     *
     * <p>差し替えた取引({@code setTrade})はここで返す。経験値を渡すか・使用回数を増やすかの指定は、
     * Paper は {@code processTrade} の引数で渡すが、vanilla の {@code notifyTrade} の署名は変えられないので使っていない。
     *
     * <p>取り消されたら null を返す。呼び出し側の {@code if (merchantOffer != null)} が
     * まるごと飛ぶので、取引も経験値も起きない。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/inventory/MerchantResultSlot.java:52
     */
    public static net.minecraft.world.item.trading.MerchantOffer merchantPurchase(
            final net.minecraft.world.item.trading.MerchantOffer offer,
            final net.minecraft.world.item.trading.Merchant merchant,
            final net.minecraft.world.entity.player.Player player,
            final net.minecraft.world.item.ItemStack taken) {
        if (offer == null || !(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) {
            return offer;
        }

        final io.papermc.paper.event.player.PlayerPurchaseEvent event;

        if (merchant instanceof net.minecraft.world.entity.npc.AbstractVillager villager) {
            if (!listening(io.papermc.paper.event.player.PlayerTradeEvent.getHandlerList())) {
                return offer;
            }

            event = new io.papermc.paper.event.player.PlayerTradeEvent(serverPlayer.getBukkitEntity(),
                    (org.bukkit.entity.AbstractVillager) villager.getBukkitEntity(), offer.asBukkit(), true, true);
        } else if (merchant instanceof org.bukkit.craftbukkit.inventory.CraftMerchantCustom.MinecraftMerchant
                && listening(io.papermc.paper.event.player.PlayerPurchaseEvent.getHandlerList())) {
            event = new io.papermc.paper.event.player.PlayerPurchaseEvent(serverPlayer.getBukkitEntity(),
                    offer.asBukkit(), false, true);
        } else {
            return offer;
        }

        if (!event.callEvent()) {
            taken.setCount(0);
            event.getPlayer().updateInventory();

            return null;
        }

        return org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(event.getTrade()).toMinecraft();
    }

    /**
     * AsyncPlayerSendSuggestionsEvent。補完候補をクライアントへ送る直前。
     *
     * 候補が空のときは既定で取り消し済みにして渡す(Paper と同じ)。登録が無ければ
     * 発火せず true を返すので vanilla の送信になる。
     *
     * 差し替えられた候補はここで送る。呼ぶ側で局所変数に受けると、公式のラムダにも
     * Suggestions があるので MixinExtras の {@code @Local Suggestions} の候補が増える。
     *
     * @return vanilla の行で送るか。取り消されたとき、差し替えた候補をここで送ったときは false
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(AsyncPlayerSendSuggestionsEvent)
     */
    public static boolean sendSuggestions(
            final ServerGamePacketListenerImpl connection,
            final net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket packet,
            final com.mojang.brigadier.suggestion.Suggestions suggestions) {
        if (!listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent event =
                new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent(
                        connection.player.getBukkitEntity(), suggestions, packet.getCommand());
        event.setCancelled(suggestions.isEmpty());

        if (!event.callEvent()) {
            return false;
        }

        if (event.getSuggestions() == suggestions) {
            return true;
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(
                packet.getId(), event.getSuggestions()));

        return false;
    }

    /** 次の {@code closeContainer} で InventoryCloseEvent に載せる理由。置かれていなければ UNKNOWN。 */
    private static org.bukkit.event.inventory.InventoryCloseEvent.Reason closeReason;

    /** 次の {@code ServerPlayer.closeContainer} の理由を置く(閉じる呼び出しの直前で)。 */
    public static void closeReason(final org.bukkit.event.inventory.InventoryCloseEvent.Reason reason) {
        closeReason = reason;
    }

    /** InventoryCloseEvent。{@code ServerPlayer.closeContainer} から。置いた理由を使って消す。 */
    public static void inventoryClose(final ServerPlayer player) {
        final org.bukkit.event.inventory.InventoryCloseEvent.Reason reason = closeReason == null
                ? org.bukkit.event.inventory.InventoryCloseEvent.Reason.UNKNOWN : closeReason;
        closeReason = null;
        inventoryClose(player, reason);
    }

    /**
     * InventoryCloseEvent。画面を閉じる直前。Paper の {@code handleInventoryCloseEvent} と同じく、
     * 出したあと見ている人の控え(CraftInventory の viewers)を持ち物の画面へ移す。
     * MOD の画面は {@link ItemEvents#view} の view で出す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java
     *   (handleInventoryCloseEvent)
     */
    public static void inventoryClose(final ServerPlayer player,
                                      final org.bukkit.event.inventory.InventoryCloseEvent.Reason reason) {
        if (!listening(org.bukkit.event.inventory.InventoryCloseEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.inventory.InventoryView view = ItemEvents.view(player.containerMenu, player);

        if (view == null) {
            return;
        }

        new org.bukkit.event.inventory.InventoryCloseEvent(view, reason).callEvent();
        ItemEvents.transferTo(player.containerMenu, player.inventoryMenu, player.getBukkitEntity());
    }

    /** InventoryCloseEvent。画面を開いているときだけ出す(閉じるのは vanilla に任せる)。 */
    public static void inventoryCloseOpen(final ServerPlayer player,
                                          final org.bukkit.event.inventory.InventoryCloseEvent.Reason reason) {
        if (player.containerMenu != player.inventoryMenu) {
            inventoryClose(player, reason);
        }
    }

    /** PlayerChunkUnloadEvent。プレイヤーにチャンクを忘れさせた直後。 */
    public static void chunkUnload(final ServerPlayer player, final net.minecraft.world.level.ChunkPos pos) {
        if (!listening(io.papermc.paper.event.packet.PlayerChunkUnloadEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.packet.PlayerChunkUnloadEvent(
                player.getBukkitEntity().getWorld().getChunkAt(pos.x, pos.z), player.getBukkitEntity()).callEvent();
    }

    /** 次の PlayerKickEvent の理由。hand の disconnect(理由, Cause) が置く。置かれていなければ UNKNOWN。 */
    private static org.bukkit.event.player.PlayerKickEvent.Cause kickCause;

    /** キックの理由を置く(切る直前に)。 */
    public static void kickCause(final org.bukkit.event.player.PlayerKickEvent.Cause cause) {
        kickCause = cause;
    }

    /** {@link #disconnectAgain} で disconnect を呼び直している最中の listener。呼び直しでは出さない。 */
    private static net.minecraft.server.network.ServerCommonPacketListenerImpl disconnectAgain;

    /** PlayerKickEvent が決めた退出の文(PlayerQuitEvent が使う)。プラグインが変えたときだけ。 */
    private static final java.util.Map<java.util.UUID, net.kyori.adventure.text.Component> KICK_LEAVE =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * login-event = paper の loginKickDuplicate で PlayerKickEvent が取り消された人と、そのときの tick。
     * Paper はログインの段で 1 回だけ切る。vanilla は同じログインのあとで同じ UUID の人をもう一度切り
     * (disconnectAllPlayersWithProfile)、proxy-login = paper の kickSameName も同じ名前の人を切る。
     * その 2 か所だけが同じ tick の印を見て切り直さない。ほかの道から来た切断は、いつも通り PlayerKickEvent を出して切る。
     * main の上だけで読み書きする。
     */
    private static final java.util.Map<ServerPlayer, Integer> LOGIN_SPARED = new java.util.IdentityHashMap<>();

    static void spareLogin(final ServerPlayer player, final int tick) {
        // 前の tick の印(切り直しまで行かなかったログインの分)はここで消す
        if (!LOGIN_SPARED.isEmpty() && !LOGIN_SPARED.containsValue(tick)) {
            LOGIN_SPARED.clear();
        }

        LOGIN_SPARED.put(player, tick);
    }

    /** loginKickDuplicate で取り消された人に、この tick の印があるか(読んでも消さない)。 */
    static boolean spared(final ServerPlayer player, final int tick) {
        if (LOGIN_SPARED.isEmpty()) {
            return false;
        }

        final Integer at = LOGIN_SPARED.get(player);

        return at != null && at == tick;
    }

    /**
     * vanilla の同じ UUID の切断(PlayerList.disconnectAllPlayersWithProfile)で、この人を切るか。印が無ければいつも true(vanilla のまま)。
     * 同じログインで取り消された人は、Paper と同じく切り直さない(Paper はここで切らない)。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/players/PlayerList.java:799
     */
    public static boolean dupeKick(final ServerPlayer player) {
        return LOGIN_SPARED.isEmpty() || !spared(player, player.level().getServer().getTickCount());
    }

    /**
     * disconnectAllPlayersWithProfile のあとで、切った人が抜けるのを待つか(vanilla の戻り値)。印が無ければ vanilla の値のまま。
     * 残っている同じ UUID の人がみな同じログインで取り消された人なら、Paper と同じく待たない
     * (Paper の disconnectAllPlayersWithProfile は切らずに false を返す)。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/players/PlayerList.java:799
     */
    public static boolean dupeWait(final net.minecraft.server.players.PlayerList list,
                                   final com.mojang.authlib.GameProfile profile, final boolean vanilla) {
        if (!vanilla || LOGIN_SPARED.isEmpty()) {
            return vanilla;
        }

        final int tick = list.getServer().getTickCount();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId()) && !spared(player, tick)) {
                return true;
            }
        }

        final ServerPlayer byId = list.getPlayer(profile.getId());

        return byId != null && !spared(byId, tick);
    }

    /** キックで抜けたプレイヤー(PlayerQuitEvent の QuitReason.KICKED に使う)。 */
    private static final java.util.Set<java.util.UUID> KICKED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** kickHandled が切ると決めた(PlayerKickEvent で取り消されていない)か。login-event = paper の loginKickDuplicate が数える。 */
    static boolean kickPending(final ServerPlayer player) {
        return KICKED.contains(player.getUUID());
    }

    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前。main の外から切るときは、登録があれば Paper と同じく
     * main へ渡して、main の上で出す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/network/ServerCommonPacketListenerImpl.java.patch
     *   (disconnect(DisconnectionDetails))
     *
     * @return 切るときの中身。取り消されたら null。変わらなければ渡されたもの
     */
    public static boolean kickHandled(final net.minecraft.server.network.ServerCommonPacketListenerImpl listener,
                                      final net.minecraft.network.DisconnectionDetails details) {
        final org.bukkit.event.player.PlayerKickEvent.Cause cause = kickCause == null
                ? org.bukkit.event.player.PlayerKickEvent.Cause.UNKNOWN : kickCause;
        kickCause = null;

        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!(listener instanceof ServerGamePacketListenerImpl game) || !game.connection.isConnected()) {
            return false;
        }

        final ServerPlayer player = game.player;
        final MinecraftServer server = player.level().getServer();

        if (!server.isRunning()) {
            return false;
        }

        // main の外から切るとき。登録があれば Paper と同じく main へ渡して済むまで待つ(main の上で呼び直されて、
        // ここを通って出す)。登録が無ければ vanilla の続きで切る
        // 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/network/ServerCommonPacketListenerImpl.java:350
        if (!server.isSameThread()) {
            if (!listening(org.bukkit.event.player.PlayerKickEvent.getHandlerList())) {
                return false;
            }

            server.executeBlocking(() -> {
                kickCause = cause;
                listener.disconnect(details);
            });

            return true;
        }

        KICKED.add(player.getUUID());

        if (!listening(org.bukkit.event.player.PlayerKickEvent.getHandlerList())) {
            return false;
        }

        // 退出の文は Paper と同じ形
        // 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/network/ServerCommonPacketListenerImpl.java:371
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.useDisplayNameInQuitMessage
                        ? player.getBukkitEntity().displayName()
                        : net.kyori.adventure.text.Component.text(player.getScoreboardName()));
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details.reason()), leave, cause);
        event.callEvent();

        if (event.isCancelled()) {
            KICKED.remove(player.getUUID());
            return true;
        }

        if (event.leaveMessage() != leave) {
            KICK_LEAVE.put(player.getUUID(), event.leaveMessage() == null
                    ? net.kyori.adventure.text.Component.empty() : event.leaveMessage());
        }

        final Component reason = PaperAdventure.asVanilla(event.reason());

        if (reason.equals(details.reason())) {
            return false;
        }

        disconnectAgain(listener, new net.minecraft.network.DisconnectionDetails(reason, details.report(),
                details.bugReportLink()));

        return true;
    }

    /** プラグインが変えた中身で disconnect を呼び直す(中では出さない)。 */
    public static void disconnectAgain(final net.minecraft.server.network.ServerCommonPacketListenerImpl listener,
                                       final net.minecraft.network.DisconnectionDetails details) {
        disconnectAgain = listener;
        listener.disconnect(details);
    }

    /**
     * キックで抜けたか(PlayerQuitEvent が QuitReason.KICKED にするため)。読んだら消す。
     */
    public static boolean takeKicked(final ServerPlayer player) {
        return KICKED.remove(player.getUUID());
    }

    /** PlayerKickEvent で変えられた退出の文。変えられていなければ null。読んだら消す。 */
    public static net.kyori.adventure.text.Component takeKickLeave(final ServerPlayer player) {
        return KICK_LEAVE.remove(player.getUUID());
    }

    // ------------------------------------------------------------ 1.20.6 の系統で抜けていた発火

    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/commands/Commands.java(performCommand)
     */
    public static void unknownCommand(final CommandSourceStack sender, final String commandString,
                                      final CommandSyntaxException e, final MutableComponent context) {
        net.kyori.adventure.text.Component message = PaperAdventure.asAdventure(ComponentUtils.fromMessage(e.getRawMessage()));

        if (context != null) {
            message = message.append(net.kyori.adventure.text.Component.newline()).append(PaperAdventure.asAdventure(context));
        }

        final org.bukkit.event.command.UnknownCommandEvent event = new org.bukkit.event.command.UnknownCommandEvent(
                sender.getBukkitSender(), commandString,
                org.spigotmc.SpigotConfig.unknownCommandMessage.isEmpty() ? null : message);
        org.bukkit.Bukkit.getServer().getPluginManager().callEvent(event);

        if (event.message() != null) {
            sender.sendFailure(PaperAdventure.asVanilla(event.message()));
        }
    }

    /**
     * PlayerJumpEvent。跳ぶ直前。取り消されたら跳ぶ前の位置へ戻して、移動の処理を抜ける。
     *
     * @return 跳んでよいか
     */
    public static boolean jump(final ServerGamePacketListenerImpl connection,
                               final double startX, final double startY, final double startZ,
                               final double targetX, final double targetY, final double targetZ,
                               final float targetYRot, final float targetXRot) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerJumpEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;
        final Location from = connection.shifuMoveFrom(startX, startY, startZ, player.getYRot(), player.getXRot());
        final Location to = new Location(player.level().getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);
        final com.destroystokyo.paper.event.player.PlayerJumpEvent event = new com.destroystokyo.paper.event.player.PlayerJumpEvent(
                player.getBukkitEntity(), from, to);

        if (event.callEvent()) {
            return true;
        }

        connection.internalTeleport(event.getFrom());

        return false;
    }

    private static boolean shieldDisableGoesOn;

    /**
     * PlayerShieldDisableEvent。盾にクールダウンを付ける前。攻撃者が置かれていなければ出さない(Paper と同じ)。
     *
     * <p>tick 数が変えられたら、ここで変えた値のクールダウンを付けて false を返す。
     *
     * @return vanilla の行でクールダウンを付けるか。false のときは {@link #shieldDisableGoesOn} で
     *         続けるか(変えた値を付けた)、抜けるか(取り消し)を見る
     */
    public static boolean shieldDisable(final net.minecraft.world.entity.player.Player player, final int cooldownTicks) {
        shieldDisableGoesOn = true;

        if (!listening(io.papermc.paper.event.player.PlayerShieldDisableEvent.getHandlerList())) {
            return true;
        }

        final LivingEntity attacker = shieldAttacker;
        shieldAttacker = null;

        if (attacker == null) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerShieldDisableEvent event = new io.papermc.paper.event.player.PlayerShieldDisableEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), attacker.getBukkitEntity(), cooldownTicks);

        if (!event.callEvent()) {
            shieldDisableGoesOn = false;

            return false;
        }

        if (event.getCooldown() == cooldownTicks) {
            return true;
        }

        player.getCooldowns().addCooldown(Items.SHIELD, event.getCooldown());

        return false;
    }

    /** {@link #shieldDisable} が false を返したとき、盾を下ろす処理を続けるか。取り消しなら false。 */
    public static boolean shieldDisableGoesOn() {
        return shieldDisableGoesOn;
    }

    /**
     * EntityCombustByEntityEvent / EntityCombustEvent(火属性のエンチャント)。燃やす前。
     * 長さが差し替えられていたらここで燃やして false。
     */
    public static boolean enchantIgnite(final net.minecraft.world.item.enchantment.EnchantedItemInUse item, final Entity entity,
                                        final net.minecraft.world.item.enchantment.LevelBasedValue duration, final int level) {
        if (!listening(org.bukkit.event.entity.EntityCombustByEntityEvent.getHandlerList())
                && !listening(org.bukkit.event.entity.EntityCombustEvent.getHandlerList())) {
            return true;
        }

        final float seconds = duration.calculate(level);
        final org.bukkit.event.entity.EntityCombustEvent event = item.owner() != null
                ? new org.bukkit.event.entity.EntityCombustByEntityEvent(item.owner().getBukkitEntity(), entity.getBukkitEntity(), seconds)
                : new org.bukkit.event.entity.EntityCombustEvent(entity.getBukkitEntity(), seconds);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getDuration() == seconds) {
            return true;
        }

        entity.igniteForSeconds(event.getDuration());

        return false;
    }

    /** 次の看板を開く呼び出しの理由。置かれていなければ UNKNOWN。 */
    private static io.papermc.paper.event.player.PlayerOpenSignEvent.Cause signOpenCause;

    /**
     * PlayerOpenSignEvent と PlayerSignOpenEvent。看板の編集の画面を開く直前。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/level/block/SignBlock.java(openTextEdit)
     *
     * @return 開いてよいか
     */
    public static boolean openSign(final net.minecraft.world.entity.player.Player player,
                                   final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                   final boolean isFrontText) {
        final io.papermc.paper.event.player.PlayerOpenSignEvent.Cause cause = signOpenCause == null
                ? io.papermc.paper.event.player.PlayerOpenSignEvent.Cause.UNKNOWN : signOpenCause;
        signOpenCause = null;

        if (!(player instanceof ServerPlayer)) {
            return true;
        }

        if (listening(io.papermc.paper.event.player.PlayerOpenSignEvent.getHandlerList())) {
            final org.bukkit.block.Block block = CraftBlock.at(sign.getLevel(), sign.getBlockPos());
            final org.bukkit.craftbukkit.block.CraftSign<?> bukkitSign =
                    (org.bukkit.craftbukkit.block.CraftSign<?>) CraftBlockStates.getBlockState(block);

            if (!new io.papermc.paper.event.player.PlayerOpenSignEvent((org.bukkit.entity.Player) player.getBukkitEntity(),
                    bukkitSign, isFrontText ? org.bukkit.block.sign.Side.FRONT : org.bukkit.block.sign.Side.BACK, cause).callEvent()) {
                return false;
            }
        }

        if (!listening(org.bukkit.event.player.PlayerSignOpenEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerSignOpenEvent.Cause legacy = switch (cause) {
            case PLACE -> org.bukkit.event.player.PlayerSignOpenEvent.Cause.PLACE;
            case PLUGIN -> org.bukkit.event.player.PlayerSignOpenEvent.Cause.PLUGIN;
            case INTERACT -> org.bukkit.event.player.PlayerSignOpenEvent.Cause.INTERACT;
            case UNKNOWN -> org.bukkit.event.player.PlayerSignOpenEvent.Cause.UNKNOWN;
        };

        return CraftEventFactory.callPlayerSignOpenEvent(player, sign, isFrontText, legacy);
    }

    /** 看板の編集の画面を開く理由を置く(開く呼び出しの直前に)。 */
    public static void signOpenCause(final io.papermc.paper.event.player.PlayerOpenSignEvent.Cause cause) {
        signOpenCause = cause;
    }

    /** ServerExceptionEvent。ブロックエンティティの tick の例外。 */
    public static void blockEntityException(final Level level, final BlockPos pos, final Throwable t) {
        if (!listening(com.destroystokyo.paper.event.server.ServerExceptionEvent.getHandlerList())) {
            return;
        }

        final String message = String.format("BlockEntity threw exception at %s:%s,%s,%s",
                level.dimension().location(), pos.getX(), pos.getY(), pos.getZ());
        new com.destroystokyo.paper.event.server.ServerExceptionEvent(
                new com.destroystokyo.paper.exception.ServerInternalException(message, t)).callEvent();
    }

    /**
     * ServerExceptionEvent。vanilla はエンティティの tick の例外でサーバーを落とす。
     * 落ちる前に知らせるだけで、落とす挙動は変えない(Paper は落とさずに捨てる)。
     */
    public static void entityException(final Entity entity, final Throwable t) {
        if (!listening(com.destroystokyo.paper.event.server.ServerExceptionEvent.getHandlerList())) {
            return;
        }

        final String message = String.format("Entity threw exception at %s:%s,%s,%s",
                entity.level().dimension().location(), entity.getX(), entity.getY(), entity.getZ());
        new com.destroystokyo.paper.event.server.ServerExceptionEvent(
                new com.destroystokyo.paper.exception.ServerInternalException(message, t)).callEvent();
    }

    // ------------------------------------------------------------ 空中のクリック

    /** RIGHT_CLICK_BLOCK を出したときの控え。Paper の gameMode.firedInteract・interactPosition・interactHand・interactItemStack・interactResult。 */
    private static final class Interacted {
        final net.minecraft.core.BlockPos pos;
        final net.minecraft.world.InteractionHand hand;
        final net.minecraft.world.item.ItemStack item;
        final boolean deny;

        Interacted(final net.minecraft.core.BlockPos pos, final net.minecraft.world.InteractionHand hand,
                   final net.minecraft.world.item.ItemStack item, final boolean deny) {
            this.pos = pos;
            this.hand = hand;
            this.item = item;
            this.deny = deny;
        }
    }

    private static final java.util.Map<net.minecraft.server.level.ServerPlayer, Interacted> INTERACTED = new java.util.WeakHashMap<>();

    /** ブロックへの右クリックで PlayerInteractEvent を出したときに、packet の useItem が同じものに 2 度出さないよう控える。 */
    public static void recordInteract(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.InteractionHand hand, final net.minecraft.world.item.ItemStack item,
                                      final boolean deny) {
        INTERACTED.put(player, new Interacted(pos.immutable(), hand, item.copy(), deny));
    }

    public static boolean listeningInteract() {
        return org.bukkit.event.player.PlayerInteractEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    /**
     * PlayerInteractEvent(空中の右クリック)。手に持った物を使う直前。CraftBukkit と同じく、目から向いている方へ線を引き、
     * ブロックに当たらなければ RIGHT_CLICK_AIR を出す。当たって、そのブロックに右クリックを出したばかりならその結果を使い、
     * そうでなければ RIGHT_CLICK_BLOCK を出す。
     *
     * @return 手に持った物を使わないか(取り消された)
     */
    public static boolean useItemAir(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.level.Level level,
                                     final net.minecraft.world.item.ItemStack item, final net.minecraft.world.InteractionHand hand) {
        final net.minecraft.world.phys.Vec3 from = player.getEyePosition(1.0F);
        final double range = player.blockInteractionRange();
        final net.minecraft.world.phys.HitResult result = level.clip(new net.minecraft.world.level.ClipContext(from,
                from.add(player.getViewVector(1.0F).scale(range)), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        final boolean cancelled;

        if (result == null || result.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            cancelled = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player,
                    org.bukkit.event.block.Action.RIGHT_CLICK_AIR, item, hand).useItemInHand() == org.bukkit.event.Event.Result.DENY;
        } else {
            final net.minecraft.world.phys.BlockHitResult hit = (net.minecraft.world.phys.BlockHitResult) result;
            final Interacted fired = INTERACTED.get(player);
            if (fired != null && fired.pos.equals(hit.getBlockPos()) && fired.hand == hand
                    && net.minecraft.world.item.ItemStack.isSameItemSameComponents(fired.item, item)) {
                cancelled = fired.deny;
            } else {
                cancelled = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                        hit.getBlockPos(), hit.getDirection(), item, true, hand, hit.getLocation()).useItemInHand() == org.bukkit.event.Event.Result.DENY;
            }
            INTERACTED.remove(player);
        }

        if (cancelled) {
            player.getBukkitEntity().updateInventory();
        }

        return cancelled;
    }

    /**
     * PlayerInteractEvent(空中の左クリック)。腕を振る前。CraftBukkit と同じく、目から向いている方へ線を引いて、
     * 何にも当たらなければ LEFT_CLICK_AIR を出す。結果は使わない。
     */
    public static void leftClickAir(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.level.Level level) {
        if (!listeningInteract()) {
            return;
        }

        final net.minecraft.world.phys.Vec3 eye = player.getEyePosition(1.0F);
        final org.bukkit.Location origin = new org.bukkit.Location(level.getWorld(), eye.x, eye.y, eye.z, player.getYRot(), player.getXRot());
        final org.bukkit.util.RayTraceResult result = level.getWorld().rayTrace(origin, origin.getDirection(), Math.max(player.blockInteractionRange(), player.entityInteractionRange()),
                org.bukkit.FluidCollisionMode.NEVER, false, 0.0, entity -> {
                    final net.minecraft.world.entity.Entity handle = ((org.bukkit.craftbukkit.entity.CraftEntity) entity).getHandle();
                    return entity != player.getBukkitEntity() && player.getBukkitEntity().canSee(entity) && !handle.isSpectator()
                            && handle.isPickable() && !handle.isPassengerOfSameVehicle(player);
                });
        final net.minecraft.world.InteractionHand main = net.minecraft.world.InteractionHand.MAIN_HAND;
        if (result == null) {
            org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.LEFT_CLICK_AIR,
                    player.getItemInHand(main), main);
        } else {
            final net.minecraft.world.level.GameType gameType = player.gameMode.getGameModeForPlayer();
            if (gameType == net.minecraft.world.level.GameType.ADVENTURE && result.getHitBlock() != null) {
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.LEFT_CLICK_BLOCK,
                        ((org.bukkit.craftbukkit.block.CraftBlock) result.getHitBlock()).getPosition(),
                        org.bukkit.craftbukkit.block.CraftBlock.blockFaceToNotch(result.getHitBlockFace()), player.getItemInHand(main), main);
            } else if (gameType != net.minecraft.world.level.GameType.CREATIVE && result.getHitEntity() != null
                    && origin.toVector().distanceSquared(result.getHitPosition()) > player.entityInteractionRange() * player.entityInteractionRange()) {
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.LEFT_CLICK_AIR,
                        player.getItemInHand(main), main);
            }
        }
    }

    /**
     * TimeSkipEvent(/time set)。量は「指定の時刻 - 今の時刻」。
     *
     * @return vanilla の setDayTime へ進んでよいか(取り消し、または量が替えられてここで書いたら false)
     */
    public static boolean timeSet(final net.minecraft.server.level.ServerLevel level, final int time) {
        if (!timeListening()) {
            return true;
        }

        final long current = level.getDayTime();
        final org.bukkit.event.world.TimeSkipEvent event = timeSkip(level.getWorld(), org.bukkit.event.world.TimeSkipEvent.SkipReason.COMMAND, time - current);

        if (event.isCancelled()) {
            return false;
        }

        if (current + event.getSkipAmount() == time) {
            return true;
        }

        level.setDayTime(current + event.getSkipAmount());

        return false;
    }

    /** TimeSkipEvent(/time add)。 */
    public static boolean timeAdd(final net.minecraft.server.level.ServerLevel level, final int amount) {
        if (!timeListening()) {
            return true;
        }

        final org.bukkit.event.world.TimeSkipEvent event = timeSkip(level.getWorld(), org.bukkit.event.world.TimeSkipEvent.SkipReason.COMMAND, amount);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getSkipAmount() == amount) {
            return true;
        }

        level.setDayTime(level.getDayTime() + event.getSkipAmount());

        return false;
    }

    /**
     * FoodLevelChangeEvent(ケーキを食べる)。今の満腹度 + 2 で出す。取り消されなければ、値が替えられていれば
     * ここで eat(値 - 今の値, 0.1F) にする。CraftBukkit と同じく、出したときは体力の表示を送り直す。
     *
     * @return vanilla の eat(2, 0.1F) へ進んでよいか
     */
    public static boolean cakeFood(final net.minecraft.world.entity.player.Player player) {
        if (org.bukkit.event.entity.FoodLevelChangeEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return true;
        }

        final int old = player.getFoodData().getFoodLevel();
        final org.bukkit.event.entity.FoodLevelChangeEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callFoodLevelChangeEvent(player, 2 + old);
        boolean vanilla = false;

        if (!event.isCancelled()) {
            if (event.getFoodLevel() == 2 + old) {
                vanilla = true;
            } else {
                player.getFoodData().eat(event.getFoodLevel() - old, 0.1F);
            }
        }

        if (!vanilla && player instanceof net.minecraft.server.level.ServerPlayer) {
            ((net.minecraft.server.level.ServerPlayer) player).getBukkitEntity().sendHealthUpdate();
        }

        return vanilla;
    }

    // ------------------------------------------------------------ カボチャを刈る

    /** 刈る前のイベントが通ったときの落とす物。登録が無ければ null。{@link #pumpkinDrop} が読む。 */
    private static java.util.List<org.bukkit.inventory.ItemStack> pumpkinDrops;

    /**
     * PlayerShearBlockEvent(カボチャをハサミで刈る)。Paper と同じく、刈る前に種 4 つを落とす物として出す。
     *
     * @return 刈ってよいか
     */
    public static boolean pumpkinShear(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                       final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.InteractionHand hand,
                                       final net.minecraft.world.item.ItemStack tool) {
        pumpkinDrops = null;
        if (!(player instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(io.papermc.paper.event.block.PlayerShearBlockEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<org.bukkit.inventory.ItemStack> drops = new java.util.ArrayList<>();
        drops.add(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PUMPKIN_SEEDS, 4)));
        final io.papermc.paper.event.block.PlayerShearBlockEvent event = new io.papermc.paper.event.block.PlayerShearBlockEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(tool), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand), drops);
        if (!event.callEvent()) {
            return false;
        }

        pumpkinDrops = event.getDrops();
        return true;
    }

    /**
     * 刈ったカボチャの種を落とす。刈る前のイベントが無ければ vanilla のまま(true)。あれば Paper と同じく
     * イベントの落とす物を 1 つずつ落とし(最初の 1 つは vanilla が作った実体に入れる)、false を返す。
     */
    public static boolean pumpkinDrop(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.entity.item.ItemEntity entity,
                                      final net.minecraft.core.Direction direction) {
        final java.util.List<org.bukkit.inventory.ItemStack> drops = pumpkinDrops;
        pumpkinDrops = null;
        if (drops == null) {
            return true;
        }

        pumpkinSpawn(level, pos, java.util.Collections.singletonList(entity), drops, direction);
        return false;
    }

    /** 落とす物を 1 つずつ落とす。作ってある実体を順に使い、足りなければ Paper と同じ位置と速さで作る。 */
    private static void pumpkinSpawn(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                     final java.util.List<net.minecraft.world.entity.item.ItemEntity> made,
                                     final java.util.List<org.bukkit.inventory.ItemStack> drops,
                                     final net.minecraft.core.Direction direction) {
        for (int i = 0; i < drops.size(); i++) {
            final net.minecraft.world.item.ItemStack stack = org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(drops.get(i));
            final net.minecraft.world.entity.item.ItemEntity entity;
            if (i < made.size()) {
                entity = made.get(i);
                entity.setItem(stack);
            } else {
                entity = new net.minecraft.world.entity.item.ItemEntity(level,
                        pos.getX() + 0.5 + direction.getStepX() * 0.65, pos.getY() + 0.1, pos.getZ() + 0.5 + direction.getStepZ() * 0.65,
                        stack);
                entity.setDeltaMovement(0.05 * direction.getStepX() + level.getRandom().nextDouble() * 0.02, 0.05,
                        0.05 * direction.getStepZ() + level.getRandom().nextDouble() * 0.02);
            }
            level.addFreshEntity(entity);
        }
    }

    /**
     * PlayerVelocityEvent。攻撃で飛ばされたプレイヤーへ速度を送る直前(Paper の {@code Player.attack})。
     * 取り消されたら送らない。速度が変えられていたら {@code setVelocity} で入れ直す。
     *
     * @return 送ってよいか
     */
    public static boolean attackVelocity(final net.minecraft.world.entity.Entity target, final net.minecraft.world.phys.Vec3 velocity) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerVelocityEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Player player = (org.bukkit.entity.Player) target.getBukkitEntity();
        final org.bukkit.util.Vector before = new org.bukkit.util.Vector(velocity.x, velocity.y, velocity.z);
        final org.bukkit.event.player.PlayerVelocityEvent event = new org.bukkit.event.player.PlayerVelocityEvent(player, before.clone());

        if (!event.callEvent()) {
            return false;
        }

        if (!before.equals(event.getVelocity())) {
            player.setVelocity(event.getVelocity());
        }

        return true;
    }

    /**
     * HangingPlaceEvent。引き紐で柵に結び目を作った直後。取り消されたら呼ぶ側が結び目を消す(Paper と同じ)。
     * vanilla の {@code bindPlayerMobs} は手を受け取らないので、主手として渡す。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/item/LeadItem.java
     *
     * @return 置いてよいか
     */
    public static boolean knotPlaced(final net.minecraft.world.entity.Entity knot, final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.hanging.HangingPlaceEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.hanging.HangingPlaceEvent((org.bukkit.entity.Hanging) knot.getBukkitEntity(),
                player != null ? (org.bukkit.entity.Player) player.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos), org.bukkit.block.BlockFace.SELF, org.bukkit.inventory.EquipmentSlot.HAND).callEvent();
    }

    // ------------------------------------------------------------ 大釜とバケツ

    private static net.minecraft.core.Direction cauldronHit;

    /** 大釜を使った面。Paper は {@code interact} の引数に足して渡す。 */
    public static void cauldronHit(final net.minecraft.core.Direction direction) {
        cauldronHit = direction;
    }

    /**
     * PlayerBucketFillEvent。大釜から汲む直前。差し替えた持ち物は vanilla の行が持つので使っていない。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/core/cauldron/CauldronInteraction.java
     *
     * @return 汲んでよいか
     */
    public static boolean cauldronFill(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.core.BlockPos pos, final net.minecraft.world.item.ItemStack empty,
                                       final net.minecraft.world.item.ItemStack filled, final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent((net.minecraft.server.level.ServerLevel) level, player, pos, pos, cauldronHit, empty, filled.getItem(), hand).isCancelled();
    }

    /**
     * PlayerBucketEmptyEvent。大釜を満たす直前。差し替えた持ち物は vanilla の行が持つので使っていない。
     *
     * @return 満たしてよいか
     */
    public static boolean cauldronEmpty(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.player.Player player,
                                        final net.minecraft.core.BlockPos pos, final net.minecraft.world.item.ItemStack filled,
                                        final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent((net.minecraft.server.level.ServerLevel) level, player, pos, pos, cauldronHit, filled, hand).isCancelled();
    }

    /**
     * ServerCommandEvent(コマンドブロック)。実行の直前。Paper は Commands.dispatchServerCommand の中で出す。
     *
     * @return 実行する文。取り消されたら null。変えられていなければ渡した参照そのもの
     */
    public static String commandBlock(final net.minecraft.commands.CommandSourceStack source, final String command) {
        if (!ShifuEvents.listening(org.bukkit.event.server.ServerCommandEvent.getHandlerList())) {
            return command;
        }

        // Paper の Commands.dispatchServerCommand と同じく先頭の / だけを外す
        final String trimmed = command.startsWith("/") ? command.substring(1) : command;
        final org.bukkit.event.server.ServerCommandEvent event = new org.bukkit.event.server.ServerCommandEvent(
                source.getBukkitSender(), trimmed);

        if (!event.callEvent()) {
            return null;
        }

        return event.getCommand().equals(trimmed) ? command : event.getCommand();
    }

    /**
     * InventoryOpenEvent(馬などの持ち物)。画面を開く直前。Paper は持ち物の画面を先に作って渡す。
     * vanilla は画面を開く処理の中で作るので、見せるための画面を別に作る(番号は 0。プラグインが変えた分は残らない)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/level/ServerPlayer.java(openHorseInventory)
     *
     * @return 開いてよいか
     */
    public static boolean horseOpen(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.entity.animal.horse.AbstractHorse horse,
                                    final net.minecraft.world.Container container) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryOpenEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.inventory.AbstractContainerMenu menu = new net.minecraft.world.inventory.HorseInventoryMenu(0, player.getInventory(), container, horse, horse.getInventoryColumns());
        menu.setTitle(horse.getDisplayName());

        return org.bukkit.craftbukkit.event.CraftEventFactory.callInventoryOpenEvent(player, menu) != null;
    }

    /**
     * PlayerToggleSneakEvent(乗り物に乗っているとき)。{@code ServerPlayer.setPlayerInput} でしゃがみが変わる直前。
     * しゃがみが変わるときだけ出す。取り消されたらしゃがみを変えない(Paper と同じ)。
     *
     * @return 変えてよいか
     */
    public static boolean rideSneak(final net.minecraft.server.level.ServerPlayer player, final boolean sneaking) {
        if (sneaking == player.isShiftKeyDown()
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerToggleSneakEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.player.PlayerToggleSneakEvent(player.getBukkitEntity(), sneaking).callEvent();
    }

    /**
     * PlayerLinksSendEvent。参加のとき(ログインの packet を送った直後、PlayerJoinEvent の前)。リンクが変わっていれば送り直す。
     * この版の Paper はログインの段でプレイヤーを先に作り、設定フェーズの始めに出す。vanilla は設定フェーズにプレイヤーが
     * まだいないので、本物のプレイヤーができてから出す(Paper と同じく PlayerLoginEvent と PlayerJoinEvent の間)。
     * クライアントは設定フェーズで vanilla のリンクを受け取り、ここで送り直したリンクで置き換わる。設定のやり直しでは出さない。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/network/ServerConfigurationPacketListenerImpl.java(startConfiguration)
     */
    public static void linksSendJoined(final ServerPlayer player, final ServerGamePacketListenerImpl connection) {
        if (!listening(org.bukkit.event.player.PlayerLinksSendEvent.getHandlerList())) {
            return;
        }

        final net.minecraft.server.ServerLinks links = player.getServer().serverLinks();
        final org.bukkit.craftbukkit.CraftServerLinks wrapper = new org.bukkit.craftbukkit.CraftServerLinks(links);
        new org.bukkit.event.player.PlayerLinksSendEvent(player.getBukkitEntity(), wrapper).callEvent();
        final net.minecraft.server.ServerLinks changed = wrapper.getServerLinks();
        if (!changed.equals(links)) {
            connection.send(new net.minecraft.network.protocol.common.ClientboundServerLinksPacket(changed.untrust()));
        }
    }
}
