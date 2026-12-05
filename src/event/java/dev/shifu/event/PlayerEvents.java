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
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.Level;
import net.minecraft.server.ServerLinks;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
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
import org.bukkit.event.world.ClockTimeSkipEvent;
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
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/commands/Commands.java.patch(UnknownCommandEvent)
     */
    public static void unknownCommand(final CommandSourceStack sender, final String commandString,
                                      final CommandSyntaxException e, final MutableComponent context) {
        net.kyori.adventure.text.Component message = PaperAdventure.asAdventure(ComponentUtils.fromMessage(e.getRawMessage()));

        if (context != null) {
            message = message.append(net.kyori.adventure.text.Component.newline()).append(PaperAdventure.asAdventure(context));
        }

        final org.bukkit.event.command.UnknownCommandEvent event = new org.bukkit.event.command.UnknownCommandEvent(
                dev.shifu.command.ApiSource.wrap(sender), commandString,
                org.spigotmc.SpigotConfig.unknownCommandMessage.isEmpty() ? null : message);
        org.bukkit.Bukkit.getServer().getPluginManager().callEvent(event);

        if (event.message() != null) {
            sender.sendFailure(PaperAdventure.asVanilla(event.message()));
        }
    }

    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。木を組み終えて packet を送る直前。
     * Paper は別スレッドで組んで 2 回発火するが、vanilla は同期なので 1 回(hasFiredAsync = false)。
     * 外された名前は木から消す。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/commands/Commands.java.patch(PlayerCommandSendEvent)
     */
    public static void commandSend(final ServerPlayer player, final RootCommandNode<CommandSourceStack> root) {
        if (!listening(org.bukkit.event.player.PlayerCommandSendEvent.getHandlerList())
                && !listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent.getHandlerList())) {
            return;
        }

        final Collection<String> names = new LinkedHashSet<>();

        for (final CommandNode<CommandSourceStack> node : root.getChildren()) {
            names.add(node.getName());
        }

        new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent<io.papermc.paper.command.brigadier.CommandSourceStack>(player.getBukkitEntity(), (com.mojang.brigadier.tree.RootCommandNode) (Object) root, false).callEvent();
        final org.bukkit.event.player.PlayerCommandSendEvent event = new org.bukkit.event.player.PlayerCommandSendEvent(
                player.getBukkitEntity(), new LinkedHashSet<>(names));
        event.callEvent();

        for (final String name : names) {
            if (!event.getCommands().contains(name)) {
                root.removeCommand(name);
            }
        }
    }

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
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/players/SleepStatus.java.patch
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

    /**
     * PlayerCommandPreprocessEvent(署名の無いコマンド)。解析の前。
     * 取り消しは効く。文の差し替えは hand の {@code shifuPerformUnsignedChatCommand} で
     * 差し替えた文を改めて通す(そのときはこの発火を通らない)。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(PlayerCommandPreprocessEvent)
     */
    private static boolean rewritingCommand;

    public static boolean commandPreprocess(final ServerGamePacketListenerImpl connection, final String command) {
        if (rewritingCommand || !listening(org.bukkit.event.player.PlayerCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerCommandPreprocessEvent event = new org.bukkit.event.player.PlayerCommandPreprocessEvent(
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

    /**
     * PlayerCommandPreprocessEvent(署名付きコマンド)。Paper も文の差し替えは解析に使わない
     * (署名が合わなくなる)ので、取り消しだけ。
     */
    public static boolean commandPreprocessSigned(final ServerGamePacketListenerImpl connection, final String command) {
        if (!listening(org.bukkit.event.player.PlayerCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.player.PlayerCommandPreprocessEvent(
                connection.player.getBukkitEntity(), "/" + command,
                new org.bukkit.craftbukkit.util.LazyPlayerSet(connection.player.level().getServer())).callEvent();
    }

    /**
     * ServerCommandEvent(コマンドブロック)。実行の直前。
     *
     * @return 実行する文。取り消されたら null。変えられていなければ渡した参照そのもの
     */
    public static String commandBlock(final CommandSourceStack source, final String command) {
        if (!listening(org.bukkit.event.server.ServerCommandEvent.getHandlerList())) {
            return command;
        }

        final String trimmed = net.minecraft.commands.Commands.trimOptionalPrefix(command);
        final org.bukkit.event.server.ServerCommandEvent event = new org.bukkit.event.server.ServerCommandEvent(
                source.getBukkitSender(), trimmed);

        if (!event.callEvent()) {
            return null;
        }

        return event.getCommand().equals(trimmed) ? command : event.getCommand();
    }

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

    /**
     * WorldDifficultyChangeEvent。ロックの判定を通ったあと、書く前。取り消しは無い
     * (イベントが Cancellable ではない)。vanilla の難易度はサーバー全体なので世界はオーバーワールド。
     * 送り主は {@code /difficulty} が呼ぶ直前に置いたもの。他の経路では null。
     */
    public static void difficultyChange(final MinecraftServer server, final Difficulty difficulty) {
        final io.papermc.paper.command.brigadier.CommandSourceStack source = difficultySource;
        difficultySource = null;

        if (!listening(io.papermc.paper.event.world.WorldDifficultyChangeEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.world.WorldDifficultyChangeEvent(
                server.overworld().getWorld(), source, org.bukkit.craftbukkit.util.CraftDifficulty.toBukkit(difficulty)).callEvent();
    }

    private static io.papermc.paper.command.brigadier.CommandSourceStack difficultySource;

    /** 次の難易度の変更の送り主を置く({@code /difficulty} から)。 */
    public static void difficultySource(final CommandSourceStack source) {
        if (!listening(io.papermc.paper.event.world.WorldDifficultyChangeEvent.getHandlerList())) {
            return;
        }

        difficultySource = dev.shifu.command.ApiSource.wrap(source);
    }

    /**
     * WorldDifficultyChangeEvent(createWorld で作った世界)。ロックの判定を通ったあと、書く前。世界はその世界。
     * 作った世界は難易度を自分の PaperLevelOverrides に持ち、hand の {@code MinecraftServer.setDifficulty(level, …)} から呼ばれる。
     * 送り主は {@code /difficulty} のときその送り主、CraftWorld.setDifficulty のときは null。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:1241-1243
     */
    public static void levelDifficultyChange(final ServerLevel level, final CommandSourceStack source, final Difficulty difficulty) {
        if (!listening(io.papermc.paper.event.world.WorldDifficultyChangeEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.world.WorldDifficultyChangeEvent(
                level.getWorld(), source == null ? null : dev.shifu.command.ApiSource.wrap(source),
                org.bukkit.craftbukkit.util.CraftDifficulty.toBukkit(difficulty)).callEvent();
    }

    /**
     * WorldGameRuleChangeEvent。書く直前。取り消されたら書かない。値が差し替えられていたら
     * ここで書いて false を返す(vanilla の行は飛ばす。メッセージと返り値は元の値のまま)。
     *
     * 読んだ位置: CraftEventFactory.handleGameRuleSet
     */
    public static <T> boolean gameRuleSet(final GameRule<T> rule, final T value, final ServerLevel level,
                                          final org.bukkit.command.CommandSender sender) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        final String text = rule.serialize(value);
        final io.papermc.paper.event.world.PaperWorldGameRuleChangeEvent event = new io.papermc.paper.event.world.PaperWorldGameRuleChangeEvent(
                level.getWorld(), sender, org.bukkit.craftbukkit.CraftGameRule.minecraftToBukkit(rule), text);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getValue().equals(text)) {
            return true;
        }

        level.getGameRules().set(rule, rule.deserialize(event.getValue()).getOrThrow(), level);

        return false;
    }

    public static <T> boolean gameRuleSet(final GameRule<T> rule, final T value, final CommandSourceStack source) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        return gameRuleSet(rule, value, source.getLevel(), source.getBukkitSender());
    }

    public static <T> boolean gameRuleSet(final GameRule<T> rule, final T value, final ServerPlayer player) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        return gameRuleSet(rule, value, player.level(), player.getBukkitEntity());
    }

    // ------------------------------------------------------------ 時間

    private static boolean timeListening() {
        return listening(TimeSkipEvent.getHandlerList()) || listening(ClockTimeSkipEvent.getHandlerList());
    }

    /** TimeSkipEvent を作って発火する。vanilla の時間はサーバー全体だが、Paper の既定と同じく世界付きで出す。 */
    private static TimeSkipEvent timeSkip(final org.bukkit.World world, final ClockTimeSkipEvent.SkipReason reason, final long amount) {
        final TimeSkipEvent event = new TimeSkipEvent(world, reason, amount);
        event.callEvent();

        return event;
    }

    /**
     * TimeSkipEvent(/time set)。書く直前。量が差し替えられていたらここで書いて false。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/commands/TimeCommand.java.patch
     */
    public static boolean timeSet(final CommandSourceStack source, final ServerClockManager clockManager,
                                  final Holder<WorldClock> clock, final int totalTicks) {
        if (!timeListening()) {
            return true;
        }

        final long current = clockManager.getInstance(clock).totalTicks();
        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), ClockTimeSkipEvent.SkipReason.COMMAND, totalTicks - current);

        if (event.isCancelled()) {
            return false;
        }

        if (current + event.getSkipAmount() == totalTicks) {
            return true;
        }

        clockManager.setTotalTicks(clock, current + event.getSkipAmount());

        return false;
    }

    /** TimeSkipEvent(/time add)。 */
    public static boolean timeAdd(final CommandSourceStack source, final ServerClockManager clockManager,
                                  final Holder<WorldClock> clock, final int time) {
        if (!timeListening()) {
            return true;
        }

        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), ClockTimeSkipEvent.SkipReason.COMMAND, time);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getSkipAmount() == time) {
            return true;
        }

        clockManager.setTotalTicks(clock, Math.max(clockManager.getInstance(clock).totalTicks() + event.getSkipAmount(), 0L));

        return false;
    }

    /** 変える前の時刻。登録が無ければ読まずに 0。 */
    public static long timeBefore(final ServerClockManager clockManager, final Holder<WorldClock> clock) {
        if (!timeListening()) {
            return 0L;
        }

        return clockManager.getInstance(clock).totalTicks();
    }

    /**
     * TimeSkipEvent(/time set の時刻マーカー)。vanilla が動かしたあとに発火し、
     * 取り消されたら戻す。量が差し替えられていたら置き直す。マーカーの先を vanilla から
     * 先に読む手が無いので、この形。
     *
     * <p>Paper は取り消しと量 0 のときに NOT_MOVED を返し、マーカーが無いときは発火しない。
     *
     * @return コマンドに返す結果(登録が無ければ vanilla の結果のまま)
     */
    public static ServerClockManager.MoveResult timeMarkerSkipped(final CommandSourceStack source,
                                                                 final ServerClockManager clockManager,
                                                                 final Holder<WorldClock> clock, final long before,
                                                                 final ServerClockManager.MoveResult result) {
        if (!timeListening() || result == ServerClockManager.MoveResult.NO_TIME_MARKER_FOUND) {
            return result;
        }

        final long after = clockManager.getInstance(clock).totalTicks();
        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), ClockTimeSkipEvent.SkipReason.COMMAND, after - before);

        if (event.isCancelled() || event.getSkipAmount() == 0) {
            if (after != before) {
                clockManager.setTotalTicks(clock, before);
            }

            return ServerClockManager.MoveResult.NOT_MOVED;
        }

        if (before + event.getSkipAmount() != after) {
            clockManager.setTotalTicks(clock, before + event.getSkipAmount());
        }

        return ServerClockManager.MoveResult.MOVED;
    }

    /**
     * 夜を飛ばす前の時刻。登録が無ければ読まずに 0。時計はその世界のもの({@code ServerLevel.clockManager()})。
     * createWorld で作った世界は自分の時計を持ち、ほかの世界ではサーバーの時計になる。
     */
    public static long nightBefore(final ServerLevel level, final Optional<Holder<WorldClock>> clock) {
        if (!timeListening() || clock.isEmpty()) {
            return 0L;
        }

        return level.clockManager().getInstance(clock.get()).totalTicks();
    }

    /**
     * TimeSkipEvent(NIGHT_SKIP)。vanilla が朝へ動かしたあと。取り消されたら戻して、起こさない。
     * 時計は {@link #nightBefore} と同じくその世界のもの。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:287-296
     *
     * @return 起こしてよいか
     */
    public static boolean nightSkipped(final ServerLevel level, final Holder<WorldClock> clock, final long before) {
        if (!timeListening()) {
            return true;
        }

        final ServerClockManager clockManager = level.clockManager();
        final long after = clockManager.getInstance(clock).totalTicks();
        final TimeSkipEvent event = timeSkip(level.getWorld(), ClockTimeSkipEvent.SkipReason.NIGHT_SKIP, after - before);

        if (event.isCancelled()) {
            clockManager.setTotalTicks(clock, before);

            return false;
        }

        if (before + event.getSkipAmount() != after) {
            clockManager.setTotalTicks(clock, before + event.getSkipAmount());
        }

        return true;
    }

    // ------------------------------------------------------------ 世界

    /** WorldSaveEvent。保存の頭。 */
    public static void worldSave(final ServerLevel level) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
    }

    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めている世界(save-off)に出す。
     * Paper 26.3 の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
     * 0 以下のときは、Paper も出さないので出さない。
     * 呼ぶ所と読んだ位置は patches/events/generated/net-minecraft-server-MinecraftServer-worldsave.rules。
     */
    public static void worldSaveAuto(final MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList()) || server.autosavePeriod <= 0) {
            return;
        }

        for (final ServerLevel level : server.getAllLevels()) {
            if (level.paperConfig().chunks.autoSaveInterval.value() > 0 && (net.minecraft.SharedConstants.DEBUG_DONT_SAVE_WORLD || level.noSave)) {
                new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
            }
        }
    }

    /**
     * MapInitializeEvent。{@code setMapData} で置く前。
     * 地図の Bukkit 側({@code mapView})は誰も作らないので、無ければここで作る。
     */
    public static void mapInitialize(final MapId id, final MapItemSavedData data) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())) {
            return;
        }

        initializedMaps.add(id);
        data.id = id;

        if (data.mapView == null) {
            data.mapView = new org.bukkit.craftbukkit.map.CraftMapView(data);
        }

        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }

    private static final java.util.Set<MapId> initializedMaps = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * MapInitializeEvent。{@code getMapData} で読み込んだとき。Paper と同じく、ディスクから
     * 初めて読んだ地図で 1 度だけ出す({@code setMapData} で出したものは出さない)。
     * 登録があるときだけ読むが、読みは貯め込みに当たるので vanilla の次の行と同じ物になる。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/level/ServerLevel.java.patch(Call missing map initialize event)
     */
    public static void mapLoaded(final ServerLevel level, final MapId id) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())) {
            return;
        }

        final MapItemSavedData data = level.getServer().getDataStorage().get(MapItemSavedData.type(id));

        if (data == null || !initializedMaps.add(id)) {
            return;
        }

        data.id = id;

        if (data.mapView == null) {
            data.mapView = new org.bukkit.craftbukkit.map.CraftMapView(data);
        }

        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }

    /** 変える前のスポーン。登録が無ければ null。 */
    public static Location spawnBefore(final ServerLevel level) {
        if (!listening(org.bukkit.event.world.SpawnChangeEvent.getHandlerList())) {
            return null;
        }

        return level.getWorld().getSpawnLocation();
    }

    /** SpawnChangeEvent。vanilla が書いたあと。位置が同じなら出さない(Paper と同じ)。 */
    public static void spawnChanged(final ServerLevel level, final Location previous) {
        if (previous == null) {
            return;
        }

        final Location now = level.getWorld().getSpawnLocation();

        if (now.getBlockX() == previous.getBlockX() && now.getBlockY() == previous.getBlockY() && now.getBlockZ() == previous.getBlockZ()
                && now.getYaw() == previous.getYaw() && now.getPitch() == previous.getPitch()) {
            return;
        }

        new org.bukkit.event.world.SpawnChangeEvent(level.getWorld(), previous).callEvent();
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
                entity.level().dimension().identifier(), entity.getX(), entity.getY(), entity.getZ());
        new com.destroystokyo.paper.event.server.ServerExceptionEvent(
                new com.destroystokyo.paper.exception.ServerInternalException(message, t)).callEvent();
    }

    /** ServerExceptionEvent。ブロックエンティティの tick の例外。 */
    public static void blockEntityException(final Level level, final BlockPos pos, final Throwable t) {
        if (!listening(com.destroystokyo.paper.event.server.ServerExceptionEvent.getHandlerList())) {
            return;
        }

        final String message = String.format("BlockEntity threw exception at %s:%s,%s,%s",
                level.dimension().identifier(), pos.getX(), pos.getY(), pos.getZ());
        new com.destroystokyo.paper.event.server.ServerExceptionEvent(
                new com.destroystokyo.paper.exception.ServerInternalException(message, t)).callEvent();
    }

    /**
     * BlockDestroyEvent。壊す効果の前。取り消しは効く。
     *
     * @return イベント。登録が無ければ null
     */
    public static com.destroystokyo.paper.event.block.BlockDestroyEvent blockDestroy(
            final Level level, final BlockPos pos, final BlockState state, final FluidState fluid, final boolean drop) {
        if (!listening(com.destroystokyo.paper.event.block.BlockDestroyEvent.getHandlerList())) {
            return null;
        }

        final int xp = state.getBlock().getExpDrop(state, (ServerLevel) level, pos, ItemStack.EMPTY, true);
        final com.destroystokyo.paper.event.block.BlockDestroyEvent event = new com.destroystokyo.paper.event.block.BlockDestroyEvent(
                CraftBlock.at(level, pos), fluid.createLegacyBlock().asBlockData(), state.asBlockData(), xp, drop);
        event.callEvent();

        return event;
    }

    /** 壊す効果を、イベントの値で出す(vanilla の行の代わり)。 */
    public static void destroyEffect(final Level level, final BlockPos pos, final BlockState state,
                                     final com.destroystokyo.paper.event.block.BlockDestroyEvent event) {
        if (!event.playEffect()) {
            return;
        }

        // 26.3 の vanilla はブロックの spawnDestroyParticles で出す。Paper 26.3 も効果のブロックのそれを呼ぶ
        final BlockState effect = ((org.bukkit.craftbukkit.block.data.CraftBlockData) event.getEffectBlock()).getState();
        effect.getBlock().spawnDestroyParticles(level, pos, effect);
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
     * 直前の PreCreatureSpawnEvent / PreSpawnerSpawnEvent が「この回の湧きごとやめる」と言っていなければ true。
     * Paper は判定の返り値を enum にして呼び出し側で見るが、vanilla の返り値は真偽値なので控えで運ぶ。
     */
    public static boolean takeSpawnGoesOn() {
        final boolean abort = spawnAbort;
        spawnAbort = false;

        return !abort;
    }

    /**
     * PreSpawnerSpawnEvent。スポナーがエンティティを作る前。
     *
     * <p>取り消されたとき、このスポナーの残りも続けるかは {@link #takeSpawnGoesOn} で渡す。
     * 3 通りの値を返して呼ぶ側の局所変数に受けると、公式の {@code serverTick} にもある
     * int の局所変数が増え、MixinExtras の {@code @Local int} が当たらない。
     *
     * @return 作ってよいか。false ならこの 1 体を飛ばす
     */
    public static boolean preSpawnerSpawn(final ServerLevel level, final Vec3 spawnPos, final EntityType<?> type, final BlockPos pos) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent event = new com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent(
                CraftLocation.toBukkit(spawnPos, level),
                org.bukkit.craftbukkit.entity.CraftEntityType.minecraftToBukkit(type),
                CraftLocation.toBukkit(pos, level));

        if (event.callEvent()) {
            return true;
        }

        spawnAbort = event.shouldAbortSpawn();

        return false;
    }

    /** SpawnerSpawnEvent。世界に入れる直前。 */
    public static boolean spawnerSpawn(final Entity entity, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.SpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        entity.spawnReason = org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SPAWNER;

        return !CraftEventFactory.callSpawnerSpawnEvent(entity, pos).isCancelled();
    }

    /** DragonEggFormEvent に登録が無いか(無ければ vanilla がそのまま置く)。 */
    public static boolean silentDragonEgg() {
        return !listening(io.papermc.paper.event.block.DragonEggFormEvent.getHandlerList());
    }

    /**
     * DragonEggFormEvent。vanilla の「初回だけ卵を置く」の代わりに、Paper と同じく毎回発火する。
     * 2 回目以降は取り消し済みで出し、プラグインが戻せば置く。
     */
    public static void dragonEggForm(final EnderDragonFight fight, final ServerLevel level, final BlockPos origin, final boolean previouslyKilled) {
        final BlockPos eggPos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, EnderDragonFight.getPodiumLocation(origin));
        final CraftBlockState eggState = CraftBlockStates.getBlockState(level, eggPos);
        eggState.setBlock(Blocks.DRAGON_EGG.defaultBlockState());
        final io.papermc.paper.event.block.DragonEggFormEvent event = new io.papermc.paper.event.block.DragonEggFormEvent(
                CraftBlock.at(level, eggPos), eggState, new org.bukkit.craftbukkit.boss.CraftDragonBattle(fight));

        if (previouslyKilled) {
            event.setCancelled(true);
        }

        if (event.callEvent()) {
            ((CraftBlockState) event.getNewState()).place(net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }

    // ------------------------------------------------------------ 世界の境界

    private static boolean borderApplying;

    private static boolean borderReady(final WorldBorder border, final org.bukkit.event.HandlerList handlers) {
        return !borderApplying && border.world != null && listening(handlers);
    }

    /**
     * WorldBorderCenterChangeEvent。書く前。中心が差し替えられていたら、その値で自分を
     * 呼び直して false(vanilla の引数は final)。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/world/level/border/WorldBorder.java.patch
     */
    public static boolean borderCenter(final WorldBorder border, final double x, final double z) {
        if (!borderReady(border, io.papermc.paper.event.world.border.WorldBorderCenterChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = border.world.getWorld();
        final io.papermc.paper.event.world.border.WorldBorderCenterChangeEvent event = new io.papermc.paper.event.world.border.WorldBorderCenterChangeEvent(
                world, world.getWorldBorder(), new Location(world, border.getCenterX(), 0, border.getCenterZ()), new Location(world, x, 0, z));

        if (!event.callEvent()) {
            return false;
        }

        if (event.getNewCenter().getX() == x && event.getNewCenter().getZ() == z) {
            return true;
        }

        borderApplying = true;

        try {
            border.setCenter(event.getNewCenter().getX(), event.getNewCenter().getZ());
        } finally {
            borderApplying = false;
        }

        return false;
    }

    /** WorldBorderBoundsChangeEvent(即時)。書く前。 */
    public static boolean borderSize(final WorldBorder border, final double size) {
        if (!borderReady(border, io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = border.world.getWorld();
        final io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent event = new io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent(
                world, world.getWorldBorder(), io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.INSTANT_MOVE,
                border.getSize(), size, 0);

        if (!event.callEvent()) {
            return false;
        }

        borderApplying = true;

        try {
            if (event.getType() == io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.STARTED_MOVE && event.getDurationTicks() > 0) {
                border.lerpSizeBetween(event.getOldSize(), event.getNewSize(), event.getDurationTicks(), border.world.getGameTime());

                return false;
            }

            if (event.getNewSize() == size) {
                return true;
            }

            border.setSize(event.getNewSize());
        } finally {
            borderApplying = false;
        }

        return false;
    }

    /** WorldBorderBoundsChangeEvent(時間をかけて)。書く前。 */
    public static boolean borderLerp(final WorldBorder border, final double from, final double to, final long ticks, final long gameTime) {
        if (!borderReady(border, io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = border.world.getWorld();
        final io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type type = from == to
                ? io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.INSTANT_MOVE
                : io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.STARTED_MOVE;
        final io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent event = new io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent(
                world, world.getWorldBorder(), type, from, to, ticks);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getNewSize() == to && event.getDurationTicks() == ticks) {
            return true;
        }

        borderApplying = true;

        try {
            border.lerpSizeBetween(from, event.getNewSize(), event.getDurationTicks(), gameTime);
        } finally {
            borderApplying = false;
        }

        return false;
    }

    /** WorldBorderBoundsChangeFinishEvent。動きが終わった tick。 */
    public static void borderFinish(final WorldBorder border, final double from, final double to, final double duration) {
        if (border.world == null || !listening(io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.World world = border.world.getWorld();
        new io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent(world, world.getWorldBorder(), from, to, duration).callEvent();
    }

    // ------------------------------------------------------------ ログイン・設定フェーズ

    /**
     * PlayerConnectionValidateLoginEvent。vanilla の禁止・ホワイトリスト・満員の判定のあと。
     * プラグインが弾く理由を変えたり、許したりできる。
     *
     * @return 弾く理由。許すなら null
     */
    public static Component validateLogin(final io.papermc.paper.connection.PlayerConnection connection, final Component error) {
        if (!listening(io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent.getHandlerList())) {
            return error;
        }

        final io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent event = new io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent(
                connection, error == null ? null : PaperAdventure.asAdventure(error));
        event.callEvent();

        return event.getKickMessage() == null ? null : PaperAdventure.asVanilla(event.getKickMessage());
    }

    /** PlayerServerFullCheckEvent に登録が無いか。 */
    public static boolean silentServerFull() {
        return !listening(io.papermc.paper.event.player.PlayerServerFullCheckEvent.getHandlerList());
    }

    /**
     * PlayerServerFullCheckEvent。入れるかを決める最後のところ。Paper と同じく満員でなくても
     * 発火するので、プラグインは満員でない相手を弾くことも、満員の相手を入れることもできる。
     *
     * @param full vanilla の判定(満員で、上限を超えて入れる相手でもない)
     * @return 弾く文。入れてよければ null
     */
    public static Component serverFull(final NameAndId nameAndId, final boolean full) {
        final io.papermc.paper.event.player.PlayerServerFullCheckEvent event = new io.papermc.paper.event.player.PlayerServerFullCheckEvent(
                new com.destroystokyo.paper.profile.CraftPlayerProfile(nameAndId),
                PaperAdventure.asAdventure(Component.translatable("multiplayer.disconnect.server_full")), full);
        event.callEvent();

        return event.isAllowed() ? null : PaperAdventure.asVanilla(event.kickMessage());
    }

    /** ProfileWhitelistVerifyEvent に登録が無いか。 */
    public static boolean silentWhitelist() {
        return !listening(com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList());
    }

    /**
     * ProfileWhitelistVerifyEvent。{@code isWhiteListed} の判定の代わり。弾く文の差し替えは
     * 効かない(vanilla の文を使う)。{@code isWhiteListed} を呼ぶ経路すべてで発火する
     * (ログインのほか、ホワイトリストの読み直しで追い出すときも)。
     */
    public static boolean whitelistVerify(final PlayerList list, final NameAndId nameAndId,
                                          final boolean whitelisted, final boolean isOp) {
        final com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent event = new com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent(
                new com.destroystokyo.paper.profile.CraftPlayerProfile(nameAndId), list.isUsingWhitelist(), whitelisted, isOp,
                net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(org.spigotmc.SpigotConfig.whitelistMessage));
        whitelistKick = null;
        event.callEvent();

        if (!event.isWhitelisted() && event.kickMessage() != null) {
            whitelistKick = PaperAdventure.asVanilla(event.kickMessage());
        }

        return event.isWhitelisted();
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

    /**
     * 同期のイベントを、サーバースレッドで発火して結果を待つ。
     *
     * <p>設定フェーズ({@code startConfiguration})は netty のスレッドで走るので、そのまま
     * 発火すると Bukkit が「同期のイベントは同期でしか発火できない」で落とす。Paper は
     * 設定フェーズをサーバースレッドへ寄せているが、それは vanilla の呼ぶ場所を変えることになる。
     * 発火だけをサーバースレッドの待ち行列へ回して、返るまで待つ。
     */
    private static <T> T onServerThread(final java.util.function.Supplier<T> body) {
        if (org.bukkit.Bukkit.isPrimaryThread()) {
            return body.get();
        }

        final org.bukkit.craftbukkit.util.Waitable<T> waitable = new org.bukkit.craftbukkit.util.Waitable<>() {
            @Override
            protected T evaluate() {
                return body.get();
            }
        };
        net.minecraft.server.MinecraftServer.getServer().processQueue.add(waitable);

        try {
            return waitable.get();
        } catch (final InterruptedException | java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    /** PlayerLinksSendEvent。送る前。差し替えたリンクを返す。 */
    public static ServerLinks linksSend(final ServerConfigurationPacketListenerImpl listener, final ServerLinks links) {
        if (!listening(org.bukkit.event.player.PlayerLinksSendEvent.getHandlerList())) {
            return links;
        }

        return onServerThread(() -> {
            final org.bukkit.craftbukkit.CraftServerLinks bukkit = new org.bukkit.craftbukkit.CraftServerLinks(links);
            new org.bukkit.event.player.PlayerLinksSendEvent(listener.paperConnection, bukkit).callEvent();

            return bukkit.getServerLinks();
        });
    }

    /**
     * PlayerCodeOfConductSendEvent。送る文が決まったあと。Paper は文が無くても発火するが、
     * Shifu はあるときだけ。null を返したら送らない。
     */
    public static String codeOfConduct(final ServerConfigurationPacketListenerImpl listener, final String text) {
        if (!listening(io.papermc.paper.event.connection.configuration.PlayerCodeOfConductSendEvent.getHandlerList())) {
            return text;
        }

        return onServerThread(() -> {
            final io.papermc.paper.event.connection.configuration.PlayerCodeOfConductSendEvent event =
                    new io.papermc.paper.event.connection.configuration.PlayerCodeOfConductSendEvent(listener.paperConnection, text);
            event.callEvent();

            return event.getCodeOfConduct();
        });
    }

    // ------------------------------------------------------------ プレイヤーの packet

    /** ClientTickEndEvent。クライアントの tick 終わりの packet。 */
    public static void clientTickEnd(final ServerPlayer player) {
        if (!listening(io.papermc.paper.event.packet.ClientTickEndEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.packet.ClientTickEndEvent(player.getBukkitEntity()).callEvent();
    }

    /**
     * PlayerJumpEvent。{@code jumpFromGround} の直前。取り消されたら from へ戻して packet を捨てる。
     * from は接続が控えている直前の発火位置(PlayerMoveEvent と同じ)。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(PlayerJumpEvent)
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

    /**
     * PlayerMoveEvent(乗り物に乗っている間)。vanilla が乗り物を動かしたあと。
     * 中身は {@link ShifuEvents#playerMove} と同じ。Paper がプレイヤーを乗り物の位置へ動かす
     * 細工は使わないので、イベントの中で {@code player.getLocation()} を読むと動く前の位置。
     */
    public static boolean vehicleMove(final ServerGamePacketListenerImpl connection,
                                      final double targetX, final double targetY, final double targetZ,
                                      final float targetYRot, final float targetXRot) {
        if (!listening(org.bukkit.event.player.PlayerMoveEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;

        return ShifuEvents.playerMove(connection, player.getX(), player.getY(), player.getZ(),
                targetX, targetY, targetZ, targetYRot, targetXRot);
    }

    private static boolean swapCancelled;

    /**
     * PlayerSwapHandItemsEvent。入れ替える前。取り消されたら {@link #swapHandsGoesOn} が false。
     * 物が差し替えられていたらここで持たせて false。
     *
     * @return vanilla の入れ替えを行ってよいか
     */
    public static boolean swapHands(final ServerPlayer player, final ItemStack swap) {
        swapCancelled = false;

        if (!listening(org.bukkit.event.player.PlayerSwapHandItemsEvent.getHandlerList())) {
            return true;
        }

        final CraftItemStack mainHand = (org.bukkit.craftbukkit.inventory.CraftItemStack) CraftItemStack.asBukkitMirror(swap);
        final CraftItemStack offHand = (org.bukkit.craftbukkit.inventory.CraftItemStack) CraftItemStack.asBukkitMirror(player.getItemInHand(InteractionHand.MAIN_HAND));
        final org.bukkit.event.player.PlayerSwapHandItemsEvent event = new org.bukkit.event.player.PlayerSwapHandItemsEvent(
                player.getBukkitEntity(), mainHand.clone(), offHand.clone());

        if (!event.callEvent()) {
            swapCancelled = true;

            return false;
        }

        if (event.getOffHandItem().equals(offHand) && event.getMainHandItem().equals(mainHand)) {
            return true;
        }

        final ItemStack newOff = event.getOffHandItem().equals(offHand)
                ? player.getItemInHand(InteractionHand.MAIN_HAND) : CraftItemStack.asNMSCopy(event.getOffHandItem());
        final ItemStack newMain = event.getMainHandItem().equals(mainHand) ? swap : CraftItemStack.asNMSCopy(event.getMainHandItem());
        player.setItemInHand(InteractionHand.OFF_HAND, newOff);
        player.setItemInHand(InteractionHand.MAIN_HAND, newMain);

        return false;
    }

    /** {@link #swapHands} が false を返したとき、入れ替えのあとの処理を続けるか。取り消しなら false。読んだら消す。 */
    public static boolean swapHandsGoesOn() {
        final boolean cancelled = swapCancelled;
        swapCancelled = false;

        return !cancelled;
    }

    /**
     * 本を書き換える前の控え。{@link #bookEdited} が取り出す。登録が無ければ null のまま。
     *
     * <p>呼ぶ側の局所変数に置かないのは、公式の {@code updateBookContents} / {@code signBook} にも
     * ItemStack の局所変数があり、足すと MixinExtras の {@code @Local ItemStack} の候補が増えるから。
     */
    private static ItemStack bookCopy;

    /** 本を書き換える前の控えを取る。登録が無ければ何もしない。 */
    public static void bookBefore(final ItemStack book) {
        if (!listening(org.bukkit.event.player.PlayerEditBookEvent.getHandlerList())) {
            return;
        }

        bookCopy = book.copy();
    }

    /**
     * PlayerEditBookEvent。vanilla が本を書き換えたあと。取り消されたら控えに戻す。
     * 中身が差し替えられていたら置き直す。署名の場合は {@code signed} が新しい本で、
     * 取り消されたら元の本をスロットに戻す。
     */
    public static void bookEdited(final ServerPlayer player, final int slot, final ItemStack after, final boolean signing) {
        final ItemStack before = bookCopy;
        bookCopy = null;

        if (before == null) {
            return;
        }

        final org.bukkit.event.player.PlayerEditBookEvent event = new org.bukkit.event.player.PlayerEditBookEvent(
                player.getBukkitEntity(), slot >= 0 && slot <= 8 ? slot : -1,
                (org.bukkit.inventory.meta.BookMeta) CraftItemStack.getItemMeta(before),
                (org.bukkit.inventory.meta.BookMeta) CraftItemStack.getItemMeta(after), signing);
        event.callEvent();

        if (event.isCancelled()) {
            player.getInventory().setItem(slot, before);
            player.containerMenu.forceSlot(player.getInventory(), slot);

            return;
        }

        CraftItemStack.setItemMeta(after, event.getNewBookMeta());
    }

    // ------------------------------------------------------------ スポーン地点

    private static ServerPlayer spawnPlayer;
    private static com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause spawnCause;
    private static boolean settingSpawn;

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
     * PlayerSpawnChangeEvent と PlayerSetSpawnEvent。{@code setRespawnPosition} の頭。
     * 位置や通知が差し替えられていたら、その値で自分を呼び直して false(引数は final)。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch(PlayerSetSpawnEvent)
     */
    public static boolean setSpawn(final ServerPlayer player, final ServerPlayer.RespawnConfig config, final boolean showMessage) {
        if (settingSpawn) {
            return true;
        }

        if (!listening(com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerSpawnChangeEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause cause = spawnPlayer == player && spawnCause != null
                ? spawnCause : com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause.UNKNOWN;
        spawnPlayer = null;
        spawnCause = null;

        Location location = null;
        boolean notify = false;

        if (config != null) {
            notify = showMessage && !config.isSamePosition(player.getRespawnConfig());
            location = CraftLocation.toBukkit(config.respawnData().pos(), player.level().getServer().getLevel(config.respawnData().dimension()));
            location.setYaw(config.respawnData().yaw());
            location.setPitch(config.respawnData().pitch());
        }

        final org.bukkit.event.player.PlayerSpawnChangeEvent first = new org.bukkit.event.player.PlayerSpawnChangeEvent(
                player.getBukkitEntity(), location, config != null && config.forced(),
                cause == com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause.PLAYER_RESPAWN
                        ? org.bukkit.event.player.PlayerSpawnChangeEvent.Cause.RESET
                        : org.bukkit.event.player.PlayerSpawnChangeEvent.Cause.valueOf(cause.name()));
        first.callEvent();

        final net.kyori.adventure.text.Component message = notify
                ? PaperAdventure.asAdventure(Component.translatable("block.minecraft.set_spawn")) : null;
        final com.destroystokyo.paper.event.player.PlayerSetSpawnEvent event = new com.destroystokyo.paper.event.player.PlayerSetSpawnEvent(
                player.getBukkitEntity(), cause, first.getNewSpawn(), first.isForced(), notify, message);
        event.setCancelled(first.isCancelled());

        if (!event.callEvent()) {
            return false;
        }

        final boolean sameLocation = (event.getLocation() == null) == (location == null)
                && (location == null || (event.getLocation().equals(location) && event.isForced() == config.forced()));
        final boolean sameNotice = event.willNotifyPlayer() == notify && (message == null || message.equals(event.getNotification()));

        if (sameLocation && sameNotice) {
            return true;
        }

        ServerPlayer.RespawnConfig replaced = config;

        if (!sameLocation) {
            replaced = event.getLocation() == null ? null : new ServerPlayer.RespawnConfig(
                    LevelData.RespawnData.of(
                            ((org.bukkit.craftbukkit.CraftWorld) event.getLocation().getWorld()).getHandle().dimension(),
                            CraftLocation.toBlockPos(event.getLocation()), event.getLocation().getYaw(), event.getLocation().getPitch()),
                    event.isForced());
        }

        if (event.willNotifyPlayer() && event.getNotification() != null) {
            player.sendSystemMessage(PaperAdventure.asVanilla(event.getNotification()));
        }

        settingSpawn = true;

        try {
            player.setRespawnPosition(replaced, false);
        } finally {
            settingSpawn = false;
        }

        return false;
    }

    // ------------------------------------------------------------ ブロックを壊す

    /**
     * BlockDamageEvent。壊し始めの判定のあと(クリエイティブの即時破壊は通らない)。
     *
     * @return イベント。登録が無ければ null
     */
    public static org.bukkit.event.block.BlockDamageEvent blockDamage(final ServerPlayer player, final BlockPos pos,
                                                                     final Direction direction, final boolean instaBreak) {
        if (!listening(org.bukkit.event.block.BlockDamageEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callBlockDamageEvent(player, pos, direction, player.getInventory().getSelectedItem(), instaBreak);
    }

    /** BlockDamageAbortEvent。壊すのをやめたとき。 */
    public static void blockDamageAbort(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockDamageAbortEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callBlockDamageAbortEvent(player, pos, player.getInventory().getSelectedItem());
    }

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
     */
    public static boolean eatFood(final net.minecraft.world.entity.player.Player player,
                                  final net.minecraft.world.food.FoodProperties properties, final ItemStack stack) {
        if (!listening(org.bukkit.event.entity.FoodLevelChangeEvent.getHandlerList())) {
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

    private static boolean shieldDisableGoesOn;

    /**
     * PlayerShieldDisableEvent。クールダウンを付ける前。
     *
     * <p>tick 数が変えられたら、ここで変えた値のクールダウンを付けて false を返す。
     * 値を戻り値で返して呼ぶ側の局所変数に受けると、公式の {@code disable} にもある
     * int の局所変数が 2 つになり、MixinExtras の {@code @Local int} が当たらない。
     *
     * @return vanilla の行でクールダウンを付けるか。false のときは {@link #shieldDisableGoesOn} で
     *         続けるか(変えた値を付けた)、抜けるか(取り消し)を見る
     */
    public static boolean shieldDisable(final net.minecraft.world.entity.player.Player player, final int cooldownTicks,
                                        final ItemStack blockingWith) {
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

        player.getCooldowns().addCooldown(blockingWith, event.getCooldown());

        return false;
    }

    /** {@link #shieldDisable} が false を返したとき、盾を下ろす処理を続けるか。取り消しなら false。 */
    public static boolean shieldDisableGoesOn() {
        return shieldDisableGoesOn;
    }

    /**
     * EntityLungeEvent。突きの効果を当てる前。
     *
     * <p>強さが差し替えられたら、ここで新しい強さの効果を当てて(hand の {@code shifuLunge})false を返す。
     * 強さを戻り値で返して呼ぶ側の局所変数に受けると、公式の {@code doPostPiercingAttack} にもある
     * int の局所変数が 2 つになり、MixinExtras の {@code @Local int} が当たらない。
     *
     * @return vanilla の行で効果を当てるか。取り消されたとき、差し替えた強さで当てたときは false
     */
    public static boolean lungePower(final net.minecraft.world.item.enchantment.Enchantment enchantment, final ServerLevel serverLevel,
                                     final int level, final EnchantedItemInUse item, final Entity user) {
        if (!(user instanceof LivingEntity living) || !listening(io.papermc.paper.event.entity.EntityLungeEvent.getHandlerList())) {
            return true;
        }

        final io.papermc.paper.event.entity.EntityLungeEvent event = new io.papermc.paper.event.entity.EntityLungeEvent(
                living.getBukkitEntity(), level);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getLungePower() == level) {
            return true;
        }

        enchantment.shifuLunge(serverLevel, event.getLungePower(), item, user);

        return false;
    }

    /**
     * EntityCombustByEntityEvent / EntityCombustEvent(火属性のエンチャント)。燃やす前。
     * 長さが差し替えられていたらここで燃やして false。
     */
    public static boolean enchantIgnite(final EnchantedItemInUse item, final Entity entity, final LevelBasedValue duration, final int level) {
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

    /**
     * PlayerClientLoadedWorldEvent。クライアントが世界を読み込み終えたとき(timeout は待ち時間が切れたとき)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (markClientLoaded(boolean))
     */
    public static void clientLoadedWorld(final ServerGamePacketListenerImpl listener, final boolean timeout) {
        if (listener.hasClientLoaded()
                || !listening(io.papermc.paper.event.player.PlayerClientLoadedWorldEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerClientLoadedWorldEvent(listener.player.getBukkitEntity(), timeout)
                .callEvent();
    }

    /** 待ち時間が切れる 1 つ前({@code tickClientLoadTimeout} の減らす直前で残り 1)なら、timeout として出す。 */
    public static void clientLoadedTimeout(final ServerGamePacketListenerImpl listener, final int timer) {
        if (timer == 1) {
            clientLoadedWorld(listener, true);
        }
    }

    /** PlayerConnectionReconfigureEvent。設定の段の listener に替えた直後(新しい listener は接続から引く)。 */
    public static void connectionReconfigure(final net.minecraft.network.Connection connection) {
        if (!listening(io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent.getHandlerList())
                || !(connection.getPacketListener() instanceof ServerConfigurationPacketListenerImpl listener)) {
            return;
        }

        new io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent(listener.paperConnection)
                .callEvent();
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

    /** 1 行目の {@link #clippedIntoBlockHead} でプラグインが許したか。続けて評価される 2 行目が読んで戻す。 */
    private static boolean clippedAllowedByHead;

    /**
     * PlayerFailMoveEvent(CLIPPED_INTO_BLOCK)。handleMovePlayer の、移動を当てるかの条件の最後の項は
     * 2 行に割れているので、1 行目({@code !fail || !noCollision(…)})と 2 行目を別々に包む
     * (patches/expr/fail-move-clip.rules)。前の項(noPhysics、isSleeping)が真なら呼ばれない。
     * 1 行目が偽なら、vanilla は 2 行目を見ずに packet を受ける前の場所へ戻すので、ここで出す。
     * 許されたら true を返し、続く 2 行目の {@link #clippedIntoBlock} にも true を返させる。
     *
     * @return 1 行目の値。許されたら true。登録が無ければ渡された値
     */
    public static boolean clippedIntoBlockHead(final boolean head, final ServerPlayer player,
                                               final double toX, final double toY, final double toZ,
                                               final float toYaw, final float toPitch) {
        clippedAllowedByHead = false;

        if (head) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerFailMoveEvent event = fireFailMove(player,
                io.papermc.paper.event.player.PlayerFailMoveEvent.FailReason.CLIPPED_INTO_BLOCK, false,
                toX, toY, toZ, toYaw, toPitch);

        if (event == null || !event.isAllowed()) {
            return false;
        }

        clippedAllowedByHead = true;

        return true;
    }

    /**
     * PlayerFailMoveEvent(CLIPPED_INTO_BLOCK)。移動を当てるかの条件の 2 行目(新しい当たりが無いか)を包む。
     * 1 行目で許されていれば true。偽なら vanilla は packet を受ける前の場所へ戻すので、ここで出す。
     * 許されたら true を返して移動を当てる(Paper と同じ)。
     *
     * @return 移動を当てるか。登録が無ければ渡された値
     */
    public static boolean clippedIntoBlock(final boolean allowMovement, final ServerPlayer player,
                                           final double toX, final double toY, final double toZ,
                                           final float toYaw, final float toPitch) {
        if (clippedAllowedByHead) {
            clippedAllowedByHead = false;

            return true;
        }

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
        if (!listening(io.papermc.paper.event.player.PlayerFailMoveEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final Location from = player.connection.shifuLastMove();
        final Location to = new Location(bukkit.getWorld(), toX, toY, toZ, toYaw, toPitch);
        final io.papermc.paper.event.player.PlayerFailMoveEvent event =
                new io.papermc.paper.event.player.PlayerFailMoveEvent(bukkit, reason, false, logWarning, from, to);
        event.callEvent();

        return event;
    }

    /**
     * PlayerInteractAtEntityEvent。相手に触る直前。取り消されたか手の物が変わったら、Paper と同じく
     * 手の物・相手の見た目・リードを送り直す(クライアントの先読みと食い違わないように)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (handleInteract)
     *
     * @return 触ってよいか
     */
    public static boolean interactAtEntity(final ServerPlayer player, final Entity target,
                                           final InteractionHand hand, final Vec3 location,
                                           final ItemStack tool, final ItemStack used) {
        if (!listening(org.bukkit.event.player.PlayerInteractAtEntityEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.item.Item itemType = tool.getItem();
        final boolean triggerLeashUpdate = used.is(Items.LEAD) && target instanceof net.minecraft.world.entity.Leashable;
        final org.bukkit.event.player.PlayerInteractAtEntityEvent event =
                new org.bukkit.event.player.PlayerInteractAtEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.util.CraftVector.toBukkit(location),
                        org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand));
        event.callEvent();
        final boolean resendData = event.isCancelled() || !player.getItemInHand(hand).is(itemType);

        if (itemType == Items.WATER_BUCKET && target instanceof net.minecraft.world.entity.Bucketable
                && target instanceof LivingEntity && resendData) {
            target.resendPossiblyDesyncedEntityData(player);
        }

        if (resendData) {
            if (io.papermc.paper.util.MCUtil.clientPredictsInteraction(player, target, tool)) {
                player.containerMenu.sendAllDataToRemote();
            } else {
                player.containerMenu.forceHeldSlot(hand);
            }
        }

        if (triggerLeashUpdate && resendData) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket(target,
                    ((net.minecraft.world.entity.Leashable) target).getLeashHolder()));
        }

        if (resendData) {
            target.refreshEntityData(player);

            if (target instanceof net.minecraft.world.entity.animal.allay.Allay
                    || target instanceof net.minecraft.world.entity.animal.equine.AbstractHorse) {
                final List<com.mojang.datafixers.util.Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> equipment =
                        new ArrayList<>();

                for (final net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                    equipment.add(com.mojang.datafixers.util.Pair.of(slot, ((LivingEntity) target).getItemBySlot(slot).copy()));
                }

                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(
                        target.getId(), equipment));
                player.containerMenu.sendAllDataToRemote();
            } else {
                player.containerMenu.forceHeldSlot(hand);
            }
        }

        return !event.isCancelled();
    }

    /** PlayerUseUnknownEntityEvent。相手が見つからないまま触った・殴ったとき。 */
    public static void useUnknownEntity(final ServerPlayer player, final int entityId, final boolean attack,
                                        final InteractionHand hand, final Vec3 location) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callPlayerUseUnknownEntityEvent(player, entityId, attack, hand, location);
    }

    /** {@link #pickItem} で使う、何から手に取るか。tryPickItem の手前で置く。 */
    private static ServerLevel pickLevel;
    private static BlockPos pickPos;
    private static Entity pickEntity;
    private static boolean pickIncludeData;

    /** 手に取る元を置く(ブロックなら pos、エンティティなら entity)。 */
    public static void pickFrom(final ServerLevel level, final BlockPos pos, final Entity entity,
                                final boolean includeData) {
        pickLevel = level;
        pickPos = pos;
        pickEntity = entity;
        pickIncludeData = includeData;
    }

    /**
     * PlayerPickBlockEvent / PlayerPickEntityEvent。手に取る物が決まり、持ち物を探した直後。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (tryPickItem)
     *
     * @return 使う枠(プラグインが変えたもの)。取り消されたら {@code Integer.MIN_VALUE}
     */
    public static int pickItem(final ServerPlayer player, final ItemStack itemStack, final int sourceSlot) {
        final ServerLevel level = pickLevel;
        final BlockPos pos = pickPos;
        final Entity entity = pickEntity;
        final boolean includeData = pickIncludeData;
        pickLevel = null;
        pickPos = null;
        pickEntity = null;
        pickCancelled = false;

        if (entity == null && pos == null
                || !listening(io.papermc.paper.event.player.PlayerPickItemEvent.getHandlerList())
                && !listening(io.papermc.paper.event.player.PlayerPickBlockEvent.getHandlerList())
                && !listening(io.papermc.paper.event.player.PlayerPickEntityEvent.getHandlerList())) {
            return sourceSlot;
        }

        final org.bukkit.inventory.ItemStack bukkitItem = CraftItemStack.asBukkitCopy(itemStack);
        final int targetSlot = net.minecraft.world.entity.player.Inventory.isHotbarSlot(sourceSlot)
                ? sourceSlot : player.getInventory().getSuitableHotbarSlot();
        final io.papermc.paper.event.player.PlayerPickItemEvent event = entity != null
                ? new io.papermc.paper.event.player.PlayerPickEntityEvent(player.getBukkitEntity(),
                        entity.getBukkitEntity(), bukkitItem, includeData, targetSlot, sourceSlot)
                : new io.papermc.paper.event.player.PlayerPickBlockEvent(player.getBukkitEntity(),
                        CraftBlock.at(level, pos), bukkitItem, includeData, targetSlot, sourceSlot);

        if (!event.callEvent()) {
            pickCancelled = true;
            return sourceSlot;
        }

        return event.getSourceSlot();
    }

    /** 直前の {@link #pickItem} が取り消されたか。 */
    private static boolean pickCancelled;

    /** 直前の {@link #pickItem} が取り消されたか(読んだら消す)。 */
    public static boolean pickCancelled() {
        final boolean cancelled = pickCancelled;
        pickCancelled = false;
        return cancelled;
    }

    /**
     * PlayerToggleSprintEvent。走り始め・やめの合図を受けた直後。
     *
     * @return 続けてよいか
     */
    public static boolean toggleSprint(final ServerPlayer player,
                                       final net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action action) {
        if (action != net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_SPRINTING
                && action != net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.STOP_SPRINTING
                || !listening(org.bukkit.event.player.PlayerToggleSprintEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.player.PlayerToggleSprintEvent(player.getBukkitEntity(),
                action == net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_SPRINTING).callEvent();
    }

    /** AsyncPlayerSendSuggestionsEvent に載せる補完の文字列。要求ごと(プレイヤーと要求の番号)に控える。 */
    private static final java.util.Map<String, String> SUGGESTION_COMMANDS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * AsyncTabCompleteEvent。補完の要求が届いた直後(受信の担い手の上)。プラグインが答えを出したら
     * Paper と同じく補完を組んで AsyncPlayerSendSuggestionsEvent を出して送る。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (callAndHandleAsyncTabCompleteEvent)
     *
     * @return vanilla の道へ進んでよいか
     */
    public static boolean asyncTabComplete(final ServerGamePacketListenerImpl listener, final ServerPlayer player,
                                           final net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket packet) {
        if (listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent.getHandlerList())) {
            SUGGESTION_COMMANDS.put(player.getUUID() + ":" + packet.id(), packet.command());
        }

        if (!listening(com.destroystokyo.paper.event.server.AsyncTabCompleteEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.server.AsyncTabCompleteEvent event =
                new com.destroystokyo.paper.event.server.AsyncTabCompleteEvent(player.getBukkitEntity(),
                        packet.command(), true, null);
        event.callEvent();

        if (!event.isHandled()) {
            return !event.isCancelled();
        }

        SUGGESTION_COMMANDS.remove(player.getUUID() + ":" + packet.id());

        if (event.isCancelled() || event.completions().isEmpty()) {
            return false;
        }

        final com.mojang.brigadier.suggestion.SuggestionsBuilder head =
                new com.mojang.brigadier.suggestion.SuggestionsBuilder(packet.command(), packet.command().length());
        final com.mojang.brigadier.suggestion.SuggestionsBuilder builder =
                head.createOffset(head.getInput().lastIndexOf(' ') + 1);

        for (final com.destroystokyo.paper.event.server.AsyncTabCompleteEvent.Completion one : event.completions()) {
            final Integer number = com.google.common.primitives.Ints.tryParse(one.suggestion());
            final Component tooltip = one.tooltip() == null ? null : PaperAdventure.asVanilla(one.tooltip());

            if (number != null) {
                builder.suggest(number, tooltip);
            } else {
                builder.suggest(one.suggestion(), tooltip);
            }
        }

        final com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent send =
                new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent(player.getBukkitEntity(),
                        builder.buildFuture().join(), packet.command());

        if (send.callEvent() && !send.getSuggestions().isEmpty()) {
            listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(packet.id(),
                    net.minecraft.server.network.ServerCommandSuggestionsProvider.limitSuggestionCount(send.getSuggestions())));
        }

        return false;
    }

    /**
     * AsyncPlayerSendSuggestionsEvent。vanilla の補完を送る直前。
     *
     * @return 送る補完。取り消されたら空
     */
    public static com.mojang.brigadier.suggestion.Suggestions sendSuggestions(
            final com.mojang.brigadier.suggestion.Suggestions suggestions, final ServerPlayer player, final int id) {
        final String command = SUGGESTION_COMMANDS.remove(player.getUUID() + ":" + id);

        if (command == null
                || !listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent.getHandlerList())) {
            return suggestions;
        }

        final com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent event =
                new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent(player.getBukkitEntity(),
                        suggestions, command);

        if (!event.callEvent()) {
            return new com.mojang.brigadier.suggestion.Suggestions(suggestions.getRange(), List.of());
        }

        return net.minecraft.server.network.ServerCommandSuggestionsProvider.limitSuggestionCount(event.getSuggestions());
    }

    /**
     * PlayerResourcePackStatusEvent。リソースパックの結果を受けた直後。状態は登録が無くても
     * Connection.resourcePackStatus に控える(CraftPlayer.getResourcePackStatus が読む)。
     */
    public static void resourcePackStatus(final ServerPlayer player, final net.minecraft.network.Connection connection,
                                          final java.util.UUID id, final int action) {
        final org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status =
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action];
        connection.resourcePackStatus = status;

        if (!listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(), id, status).callEvent();
    }

    /** PlayerTrackEntityEvent。プレイヤーに見せ始める直前。 */
    public static boolean trackEntity(final ServerPlayer player, final Entity entity) {
        if (!listening(io.papermc.paper.event.player.PlayerTrackEntityEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerTrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }

    /** PlayerUntrackEntityEvent。プレイヤーから見えなくなったとき。 */
    public static void untrackEntity(final ServerPlayer player, final Entity entity) {
        if (!listening(io.papermc.paper.event.player.PlayerUntrackEntityEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerUntrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }

    /** PlayerChunkUnloadEvent。プレイヤーにチャンクを忘れさせた直後。 */
    public static void chunkUnload(final ServerPlayer player, final net.minecraft.world.level.ChunkPos pos) {
        if (!listening(io.papermc.paper.event.packet.PlayerChunkUnloadEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.packet.PlayerChunkUnloadEvent(
                player.getBukkitEntity().getWorld().getChunkAt(pos.x(), pos.z()), player.getBukkitEntity()).callEvent();
    }

    /**
     * PlayerConnectionCloseEvent。繋がりが切れた直後。ログイン済み(ゲームか設定の段)か、ログインの途中で
     * 名前が決まっていた(VERIFYING 以降の)接続だけ。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/network/Connection.java.patch
     */
    public static void connectionClose(final net.minecraft.network.Connection connection,
                                       final net.minecraft.network.PacketListener listener) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent.getHandlerList())) {
            return;
        }

        final com.mojang.authlib.GameProfile profile;

        if (listener instanceof net.minecraft.server.network.ServerCommonPacketListenerImpl common) {
            profile = common.getOwner();
        } else if (listener instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            switch (login.state) {
                case VERIFYING, WAITING_FOR_DUPE_DISCONNECT, PROTOCOL_SWITCHING, ACCEPTED -> profile = login.authenticatedProfile;
                default -> profile = null;
            }
        } else {
            profile = null;
        }

        if (profile == null) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent(profile.id(), profile.name(),
                connection.getRemoteAddress(), false).callEvent();
    }

    /** {@link #inventorySlotChange} が前の物として使う、triggerSlotListeners が控えた lastSlots の値。 */
    private static ItemStack slotChangedFrom;

    /** 枠の変化を伝える直前に、前の物を控える(登録があるときだけ)。 */
    public static void slotChangedFrom(final ItemStack before) {
        if (listening(io.papermc.paper.event.player.PlayerInventorySlotChangeEvent.getHandlerList())) {
            slotChangedFrom = before;
        }
    }

    /**
     * PlayerInventorySlotChangeEvent。持ち物の 1 枠が変わった直後。
     *
     * @return 実績の条件(INVENTORY_CHANGED)を見てよいか
     */
    public static boolean inventorySlotChange(final ServerPlayer player, final int slot, final ItemStack to) {
        final ItemStack from = slotChangedFrom;
        slotChangedFrom = null;

        if (from == null || !listening(io.papermc.paper.event.player.PlayerInventorySlotChangeEvent.getHandlerList())) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerInventorySlotChangeEvent event =
                new io.papermc.paper.event.player.PlayerInventorySlotChangeEvent(player.getBukkitEntity(), slot,
                        CraftItemStack.asBukkitCopy(from), CraftItemStack.asBukkitCopy(to));
        event.callEvent();

        return event.shouldTriggerAdvancements();
    }

    /** 物から冷却を付けている最中(vanilla が続けて群れの addCooldown を呼ぶ。そこでは群れのイベントを出さない)。 */
    private static boolean itemCooldownActive;

    /**
     * PlayerItemCooldownEvent。物に冷却を付ける直前。
     *
     * @return 付ける時間。取り消されたら -1。変わらなければ渡された時間
     */
    public static int itemCooldown(final net.minecraft.world.item.ItemCooldowns cooldowns, final ItemStack item,
                                   final int time) {
        if (!(cooldowns instanceof net.minecraft.world.item.ServerItemCooldowns server)) {
            return time;
        }

        itemCooldownActive = true;

        if (!listening(io.papermc.paper.event.player.PlayerItemCooldownEvent.getHandlerList())) {
            return time;
        }

        final io.papermc.paper.event.player.PlayerItemCooldownEvent event =
                new io.papermc.paper.event.player.PlayerItemCooldownEvent(server.player.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemType.minecraftToBukkit(item.getItem()),
                        org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(cooldowns.getCooldownGroup(item)),
                        time);
        cooldownTime = event.callEvent() ? event.getCooldown() : -1;

        return cooldownTime;
    }

    /** {@link #itemCooldown} / {@link #groupCooldown} が決めた時間(取り消しは -1)。呼び直しで使う。 */
    private static int cooldownTime;

    /** 決めた時間で群れの冷却を付け直す(取り消しなら付けずに送り直す)。 */
    public static void addCooldownRedirected(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                             final net.minecraft.resources.Identifier group) {
        addCooldownAgain(cooldowns, group, cooldownTime);
    }

    /**
     * PlayerItemGroupCooldownEvent。群れを直に冷却する直前(物から付けているときは出さない)。
     *
     * @return 付ける時間。取り消されたら -1。変わらなければ渡された時間
     */
    public static int groupCooldown(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                    final net.minecraft.resources.Identifier group, final int time) {
        if (itemCooldownActive) {
            itemCooldownActive = false;
            return time;
        }

        if (!(cooldowns instanceof net.minecraft.world.item.ServerItemCooldowns server)
                || !listening(io.papermc.paper.event.player.PlayerItemGroupCooldownEvent.getHandlerList())) {
            return time;
        }

        final io.papermc.paper.event.player.PlayerItemGroupCooldownEvent event =
                new io.papermc.paper.event.player.PlayerItemGroupCooldownEvent(server.player.getBukkitEntity(),
                        org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(group), time);
        cooldownTime = event.callEvent() ? event.getCooldown() : -1;

        return cooldownTime;
    }

    /**
     * プラグインが変えた時間で群れの冷却を付け直す(中ではイベントを出さない)。取り消されたら(時間が負)
     * 付けずに、今の冷却をクライアントへ送り直す(Paper と同じ)。
     */
    public static void addCooldownAgain(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                        final net.minecraft.resources.Identifier group, final int time) {
        if (time < 0) {
            itemCooldownActive = false;

            if (cooldowns instanceof net.minecraft.world.item.ServerItemCooldowns server) {
                server.player.connection.send(new net.minecraft.network.protocol.game.ClientboundCooldownPacket(group,
                        cooldowns.getRemainingCooldown(group)));
            }

            return;
        }

        itemCooldownActive = true;
        cooldowns.addCooldown(group, time);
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

    /** キックで抜けたプレイヤー(PlayerQuitEvent の QuitReason.KICKED に使う)。 */
    private static final java.util.Set<java.util.UUID> KICKED = java.util.concurrent.ConcurrentHashMap.newKeySet();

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
        // 読んだ位置(Paper 26.3): Paper@e415f5e03 paper-server/patches/sources/net/minecraft/server/network/ServerCommonPacketListenerImpl.java.patch:242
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
        // 読んだ位置(Paper 26.3): Paper@e415f5e03 paper-server/patches/sources/net/minecraft/server/network/ServerCommonPacketListenerImpl.java.patch:266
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

    /**
     * PlayerClientOptionsChangeEvent・PlayerChangedMainHandEvent・PlayerLocaleChangeEvent。クライアントの設定を
     * 書き換える直前。ログインのとき(構築子から呼ばれ、接続がまだ無い)は出さない(Paper と同じ)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch(updateOptions)
     */
    public static void clientOptions(final ServerPlayer player, final net.minecraft.server.level.ClientInformation information,
                                     final String language) {
        if (player.connection == null) {
            return;
        }

        if (listening(com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent.getHandlerList())) {
            final java.util.Map<com.destroystokyo.paper.ClientOption<?>, Object> options = new java.util.IdentityHashMap<>();
            options.put(com.destroystokyo.paper.ClientOption.LOCALE, information.language());
            options.put(com.destroystokyo.paper.ClientOption.VIEW_DISTANCE, information.viewDistance());
            options.put(com.destroystokyo.paper.ClientOption.CHAT_VISIBILITY,
                    com.destroystokyo.paper.ClientOption.ChatVisibility.valueOf(information.chatVisibility().name()));
            options.put(com.destroystokyo.paper.ClientOption.CHAT_COLORS_ENABLED, information.chatColors());
            options.put(com.destroystokyo.paper.ClientOption.SKIN_PARTS,
                    new com.destroystokyo.paper.PaperSkinParts(information.modelCustomisation()));
            options.put(com.destroystokyo.paper.ClientOption.MAIN_HAND,
                    information.mainHand() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT);
            options.put(com.destroystokyo.paper.ClientOption.TEXT_FILTERING_ENABLED, information.textFilteringEnabled());
            options.put(com.destroystokyo.paper.ClientOption.ALLOW_SERVER_LISTINGS, information.allowsListing());
            options.put(com.destroystokyo.paper.ClientOption.PARTICLE_VISIBILITY,
                    com.destroystokyo.paper.ClientOption.ParticleVisibility.valueOf(information.particleStatus().name()));
            new com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent(player.getBukkitEntity(), options)
                    .callEvent();
        }

        if (player.getMainArm() != information.mainHand()
                && listening(org.bukkit.event.player.PlayerChangedMainHandEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedMainHandEvent(player.getBukkitEntity(),
                    information.mainHand() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if ((language == null || !language.equals(information.language()))
                && listening(org.bukkit.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerLocaleChangeEvent(player.getBukkitEntity(), information.language())
                    .callEvent();
        }
    }

    /**
     * PaperPlayerCustomClickEvent と、Adventure のクリックの callback。独自のクリックの操作を受けた直後。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/network/ServerCommonPacketListenerImpl.java.patch
     *   (handleCustomClickAction、getApiConnection / getAudience)
     */
    public static void customClick(final net.minecraft.server.network.ServerCommonPacketListenerImpl listener,
                                   final net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket packet) {
        final io.papermc.paper.connection.PlayerCommonConnection connection;
        final net.kyori.adventure.audience.Audience audience;

        if (listener instanceof ServerGamePacketListenerImpl game) {
            connection = game.paperConnection();
            audience = game.player.getBukkitEntity();
        } else if (listener instanceof ServerConfigurationPacketListenerImpl configuration) {
            connection = configuration.paperConnection;
            audience = configuration.paperConnection.getAudience();
        } else {
            return;
        }

        if (listening(io.papermc.paper.event.player.PaperPlayerCustomClickEvent.getHandlerList())) {
            new io.papermc.paper.event.player.PaperPlayerCustomClickEvent(PaperAdventure.asAdventure(packet.id()),
                    connection, packet.payload().orElse(null)).callEvent();
        }

        io.papermc.paper.adventure.providers.ClickCallbackProviderImpl.DIALOG_CLICK_MANAGER
                .tryRunCallback(audience, packet.id(), packet.payload());
        io.papermc.paper.adventure.providers.ClickCallbackProviderImpl.ADVENTURE_CLICK_MANAGER
                .tryRunCallback(audience, packet.id(), packet.payload());
    }

    /** {@link #bedFailEnter} が使うベッドの位置と BedRule。眠ろうとする直前に置く。 */
    private static BlockPos bedPos;
    private static net.minecraft.world.attribute.BedRule bedRule;

    /** ベッドの位置と BedRule を置く。 */
    public static void bedAt(final BlockPos pos, final net.minecraft.world.attribute.BedRule rule) {
        bedPos = pos;
        bedRule = rule;
    }

    /**
     * PlayerBedFailEnterEvent。ベッドで眠れなかったとき。
     *
     * @return 知らせを済ませたか(取り消されたら出さずに true、出したら true)。登録が無ければ false で vanilla が出す
     */
    public static boolean bedFailEnter(final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.entity.player.Player.BedSleepingProblem problem) {
        final BlockPos pos = bedPos;
        final net.minecraft.world.attribute.BedRule rule = bedRule;
        bedPos = null;
        bedRule = null;

        if (pos == null || !listening(io.papermc.paper.event.player.PlayerBedFailEnterEvent.getHandlerList())) {
            return false;
        }

        final io.papermc.paper.event.player.PlayerBedFailEnterEvent event =
                CraftEventFactory.callPlayerBedFailEnterEvent(player, pos, rule, problem);

        if (!event.isCancelled() && event.getMessage() != null) {
            player.sendOverlayMessage(PaperAdventure.asVanilla(event.getMessage()));
        }

        return true;
    }

    /** 次の看板の編集の画面を開く理由。置かれていなければ UNKNOWN。 */
    private static io.papermc.paper.event.player.PlayerOpenSignEvent.Cause signOpenCause;

    /** 看板の編集の画面を開く理由を置く(開く呼び出しの直前に)。 */
    public static void signOpenCause(final io.papermc.paper.event.player.PlayerOpenSignEvent.Cause cause) {
        signOpenCause = cause;
    }

    /**
     * PlayerOpenSignEvent と PlayerSignOpenEvent。看板の編集の画面を開く直前。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/block/SignBlock.java.patch(openTextEdit)
     *
     * @return 開いてよいか
     */
    public static boolean openSign(final net.minecraft.world.entity.player.Player player,
                                   final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                   final net.minecraft.world.level.block.entity.SignTextSlot slot) {
        final io.papermc.paper.event.player.PlayerOpenSignEvent.Cause cause = signOpenCause == null
                ? io.papermc.paper.event.player.PlayerOpenSignEvent.Cause.UNKNOWN : signOpenCause;
        signOpenCause = null;

        if (listening(io.papermc.paper.event.player.PlayerOpenSignEvent.getHandlerList())) {
            final org.bukkit.block.Block block = CraftBlock.at(sign.getLevel(), sign.getBlockPos());
            final org.bukkit.craftbukkit.block.CraftSign<?> bukkitSign =
                    (org.bukkit.craftbukkit.block.CraftSign<?>) CraftBlockStates.getBlockState(block);

            if (!new io.papermc.paper.event.player.PlayerOpenSignEvent((org.bukkit.entity.Player) player.getBukkitEntity(),
                    bukkitSign, org.bukkit.craftbukkit.block.sign.CraftSignSide.fromVanilla(slot), cause).callEvent()) {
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

        return CraftEventFactory.callPlayerSignOpenEvent(player, sign, slot, legacy);
    }

    /** PlayerMapFilledEvent に載せる、減らす前の空の地図の写しを控える(登録があるときだけ)。 */
    public static void mapFillBefore(final ItemStack emptyMap) {
        mapEmpty = listening(io.papermc.paper.event.player.PlayerMapFilledEvent.getHandlerList()) ? emptyMap.copy() : null;
    }

    /** PlayerMapFilledEvent に載せる、減らす前の空の地図の写し。 */
    private static ItemStack mapEmpty;

    /**
     * PlayerMapFilledEvent。空の地図から地図を作った直後、持たせる前。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/item/EmptyMapItem.java.patch
     *
     * @return 持たせる地図(プラグインが替えたもの)。登録が無ければ渡された地図
     */
    public static ItemStack mapFilled(final net.minecraft.world.entity.player.Player player, final ItemStack map) {
        final ItemStack emptyMap = mapEmpty;
        mapEmpty = null;

        if (emptyMap == null) {
            return map;
        }

        final io.papermc.paper.event.player.PlayerMapFilledEvent event = new io.papermc.paper.event.player.PlayerMapFilledEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asBukkitCopy(emptyMap),
                CraftItemStack.asBukkitMirror(map));
        event.callEvent();

        return CraftItemStack.unwrap(event.getCreatedMap());
    }

    /**
     * PlayerReadyArrowEvent。矢の選び方の述語を包む(登録が無ければ渡したものを返す)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/player/Player.java.patch
     *   (tryReadyArrow)
     */
    public static java.util.function.Predicate<ItemStack> readyArrowHeld(
            final java.util.function.Predicate<ItemStack> supported, final net.minecraft.world.entity.player.Player player,
            final ItemStack bow) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !listening(com.destroystokyo.paper.event.player.PlayerReadyArrowEvent.getHandlerList())) {
            return supported;
        }

        return supported.and(arrow -> new com.destroystokyo.paper.event.player.PlayerReadyArrowEvent(
                serverPlayer.getBukkitEntity(), CraftItemStack.asBukkitMirror(bow), CraftItemStack.asBukkitMirror(arrow))
                .callEvent());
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

    /**
     * PlayerBucketEmptyEvent。バケツの中身を置く直前(1.20.6 の枝と同じ位置)。Paper は emptyContents の中の、置けると分かった所で出す。
     * 差し替えた持ち物は vanilla の行が持つので使っていない。
     *
     * @return 置いてよいか
     */
    public static boolean bucketEmpty(final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.phys.BlockHitResult hit,
                                      final net.minecraft.world.item.ItemStack bucket,
                                      final net.minecraft.world.InteractionHand hand) {
        // 26.x の vanilla は空のバケツでも先に emptyContents を通る。Paper と同じく、中身が流体でなければ出さない
        if (!(player instanceof net.minecraft.server.level.ServerPlayer)
                || !(bucket.getItem() instanceof net.minecraft.world.item.BucketItem item)
                || !(item.getContent() instanceof net.minecraft.world.level.material.FlowingFluid)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                level, player, pos, hit.getBlockPos(), hit.getDirection(), bucket, hand).isCancelled();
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
     * InventoryOpenEvent(馬などの持ち物)。画面を開く直前。Paper は持ち物の画面を先に作って渡す。
     * vanilla は画面を開く処理の中で作るので、見せるための画面を別に作る(番号は 0。プラグインが変えた分は残らない)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/server/level/ServerPlayer.java.patch(openHorseInventory)
     *
     * @return 開いてよいか
     */
    public static boolean horseOpen(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.entity.animal.equine.AbstractHorse horse,
                                    final net.minecraft.world.Container container) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryOpenEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.inventory.AbstractContainerMenu menu = new net.minecraft.world.inventory.HorseInventoryMenu(0, player.getInventory(), container, horse, horse.getInventoryColumns());
        menu.setTitle(horse.getDisplayName());

        return org.bukkit.craftbukkit.event.CraftEventFactory.callInventoryOpenEvent(player, menu) != null;
    }

    // ------------------------------------------------------------ 大釜とバケツ

    private static net.minecraft.core.Direction cauldronHit;

    /** 大釜を使った面。Paper は {@code interact} の引数に足して渡す。 */
    public static void cauldronHit(final net.minecraft.core.Direction direction) {
        cauldronHit = direction;
    }

    /**
     * PlayerBucketFillEvent。大釜から汲む直前。差し替えた持ち物は vanilla の行が持つので使っていない。
     * Paper と同じく、当てた面が分からないときは出さない。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/core/cauldron/CauldronInteractions.java.patch
     *
     * @return 汲んでよいか
     */
    public static boolean cauldronFill(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.core.BlockPos pos, final net.minecraft.world.item.ItemStack empty,
                                       final net.minecraft.world.item.ItemStack filled, final net.minecraft.world.InteractionHand hand) {
        if (cauldronHit == null || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent(level, player, pos, pos, cauldronHit, empty, filled.getItem(), hand).isCancelled();
    }

    /**
     * PlayerBucketEmptyEvent。大釜を満たす直前。差し替えた持ち物は vanilla の行が持つので使っていない。
     *
     * @return 満たしてよいか
     */
    public static boolean cauldronEmpty(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.player.Player player,
                                        final net.minecraft.core.BlockPos pos, final net.minecraft.world.item.ItemStack filled,
                                        final net.minecraft.world.InteractionHand hand) {
        if (cauldronHit == null || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(level, player, pos, pos, cauldronHit, filled, hand).isCancelled();
    }

    /**
     * AsyncPlayerConnectionConfigureEvent。任意の設定タスク(リソースパックなど)のあとに足すタスクで、
     * Paper の設定フェーズのスレッド({@code PaperConfigurationTask.CONFIGURATION_POOL})で出す(Paper と同じ)。
     * 出し終えたら主スレッドでタスクを閉じる。Paper は出したスレッドのまま閉じるので、次のタスクもそのスレッドで始まる。
     * vanilla は設定のタスクを主スレッドで進めるので、Shifu はそちらに合わせた。
     * 登録が無ければ足さない(Paper は足して、すぐ閉じる)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/src/main/java/io/papermc/paper/connection/PaperConfigurationTask.java、
     * paper-server/patches/sources/net/minecraft/server/network/ServerConfigurationPacketListenerImpl.java.patch(startConfiguration)
     */
    public static net.minecraft.server.network.ConfigurationTask configureTask(final ServerConfigurationPacketListenerImpl listener,
                                                                               final MinecraftServer server) {
        return new net.minecraft.server.network.ConfigurationTask() {
            @Override
            public void start(final java.util.function.Consumer<net.minecraft.network.protocol.Packet<?>> task) {
                io.papermc.paper.connection.PaperConfigurationTask.CONFIGURATION_POOL.execute(() -> {
                    try {
                        new io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent(listener.paperConnection).callEvent();
                    } finally {
                        server.execute(() -> listener.finishCurrentTask(io.papermc.paper.connection.PaperConfigurationTask.TYPE));
                    }
                });
            }

            @Override
            public net.minecraft.server.network.ConfigurationTask.Type type() {
                return io.papermc.paper.connection.PaperConfigurationTask.TYPE;
            }
        };
    }

    /** 参加の位置を決めるタスク(PrepareSpawnTask)ごとの控え。 */
    private static final class SpawnPrepare {
        /** 設定の相手。相手がタスクを持つので弱い参照にする(強い参照だと WeakHashMap の鍵が消えない)。 */
        private java.lang.ref.WeakReference<ServerConfigurationPacketListenerImpl> listener;
        private com.mojang.authlib.GameProfile profile;
        private boolean newPlayer;
        private Location vanilla;
        private java.util.concurrent.CompletableFuture<Location> decided;
        private Location moved;
    }

    private static final java.util.Map<Object, SpawnPrepare> SPAWN_PREPARE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** 参加の位置を決めるタスクを作った直後。設定の相手と GameProfile を控える(どちらかのイベントに登録があるときだけ)。 */
    public static void spawnTaskOwner(final Object task, final ServerConfigurationPacketListenerImpl listener,
                                      final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())
                && !listening(io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final SpawnPrepare prepare = new SpawnPrepare();
        prepare.listener = new java.lang.ref.WeakReference<>(listener);
        prepare.profile = profile;
        SPAWN_PREPARE.put(task, prepare);
    }

    /** 保存されたデータが無い(初めての参加)か。PrepareSpawnTask.start が読んだ直後。 */
    public static void spawnNewPlayer(final Object task, final boolean newPlayer) {
        final SpawnPrepare prepare = SPAWN_PREPARE.get(task);

        if (prepare != null) {
            prepare.newPlayer = newPlayer;
        }
    }

    /**
     * PlayerSpawnLocationEvent と AsyncPlayerSpawnLocationEvent。出る位置が決まり、まわりのチャンクを読む前(Paper と同じ位置)。
     * Spigot の方を先に主スレッドで、Paper の方をそのあと設定フェーズのスレッドで出し、終わるまで待つ(Paper と同じ)。
     * 位置が変わったら true を返し、呼ぶ側は {@link #spawnMoved} の位置で Preparing を作り直す
     * (vanilla の Preparing の欄は final なので。Paper は final を外して書き換える)。作り直しのぶん 1 tick 遅れる。
     *
     * <p>Spigot の方に渡すプレイヤーは、Paper と同じく主世界に作った ServerPlayer。Paper はそれを参加するプレイヤーに使い回すが、
     * Shifu は使い回さない(vanilla は spawn で作り直し、使い回すには final の欄を書き換える)。
     * このイベントで持ったプレイヤーは、参加したプレイヤーとは別のものになる。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/server/network/config/PrepareSpawnTask.java.patch
     *
     * @param first チャンクをまだ読み始めていないか
     * @return 呼ぶ側の tick を null で抜けるか(Paper の方を待っている、か位置が変わった)
     */
    public static boolean spawnLocation(final Object task, final boolean first, final Vec3 pos, final ServerLevel level,
                                        final net.minecraft.world.phys.Vec2 angle) {
        if (!first) {
            return false;
        }

        final SpawnPrepare prepare = SPAWN_PREPARE.get(task);

        if (prepare == null) {
            return false;
        }

        if (prepare.decided == null) {
            final ServerConfigurationPacketListenerImpl listener = prepare.listener.get();

            if (listener == null) {
                SPAWN_PREPARE.remove(task);

                return false;
            }

            prepare.vanilla = org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level, angle.x, angle.y);
            Location at = prepare.vanilla.clone();

            if (listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
                final MinecraftServer server = level.getServer();
                final ServerPlayer player = new ServerPlayer(server, server.overworld(), prepare.profile,
                        net.minecraft.server.level.ClientInformation.createDefault());
                final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                        new org.spigotmc.event.player.PlayerSpawnLocationEvent(player.getBukkitEntity(), at);
                event.callEvent();
                at = event.getSpawnLocation().clone();

                if (at.getWorld() == null) {
                    at.setWorld(prepare.vanilla.getWorld());
                }
            }

            if (listening(io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent.getHandlerList())) {
                final Location from = at;
                final io.papermc.paper.connection.PlayerConfigurationConnection connection = listener.paperConnection;
                final boolean newPlayer = prepare.newPlayer;
                prepare.decided = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                    final io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent event =
                            new io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent(connection, from, newPlayer);
                    event.callEvent();

                    return event.getSpawnLocation();
                }, io.papermc.paper.connection.PaperConfigurationTask.CONFIGURATION_POOL);
            } else {
                prepare.decided = java.util.concurrent.CompletableFuture.completedFuture(at);
            }
        }

        if (!prepare.decided.isDone()) {
            return true;
        }

        final Location to = prepare.decided.join();
        final Location from = prepare.vanilla;

        if (to == null || to.getWorld() == null || to.getWorld().equals(from.getWorld()) && to.getX() == from.getX() && to.getY() == from.getY()
                && to.getZ() == from.getZ() && to.getYaw() == from.getYaw() && to.getPitch() == from.getPitch()) {
            SPAWN_PREPARE.remove(task);

            return false;
        }

        prepare.moved = to;

        return true;
    }

    /** {@link #spawnLocation} で変わった位置(変わっていなければ null)。読んだら控えを消す。 */
    public static Location spawnMoved(final Object task) {
        final SpawnPrepare prepare = SPAWN_PREPARE.get(task);

        if (prepare == null || prepare.moved == null) {
            return null;
        }

        SPAWN_PREPARE.remove(task);

        return prepare.moved;
    }
}
