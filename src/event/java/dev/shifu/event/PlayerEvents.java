// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
// @1.16.5..
import io.papermc.paper.adventure.PaperAdventure;
// @end
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
// @1.18.2..
import net.minecraft.core.Holder;
// @end
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
// @1.16.1..
import net.minecraft.network.chat.MutableComponent;
// @end
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
// @1.20.2..
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
// @end
import net.minecraft.server.network.ServerGamePacketListenerImpl;
// @1.21.9..
import net.minecraft.server.players.NameAndId;
// @end
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
// @26.1.1..
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
// @end
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
// @1.20..
import net.minecraft.world.entity.LivingEntity;
// @end
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
// @1.21.3..
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.LevelBasedValue;
// @1.21.11..
import net.minecraft.world.level.gamerules.GameRule;
// @end
import net.minecraft.world.level.Level;
// @1.21.3..
import net.minecraft.server.ServerLinks;
// @end
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
// @26.1.1..
import net.minecraft.world.level.dimension.end.EnderDragonFight;
// @..1.21.11
import net.minecraft.world.level.dimension.end.EndDragonFight;
// @..26.2
import net.minecraft.world.level.levelgen.feature.EndPodiumFeature;
// @end
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
// @1.20.5..
import net.minecraft.world.level.saveddata.maps.MapId;
// @end
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
// @..1.21.1,1.21.9..
import net.minecraft.world.level.storage.LevelData;
// @..1.21.1,1.21.5..
import net.minecraft.world.phys.Vec3;
// @end
import org.bukkit.Location;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockState;
// @1.17.1..
import org.bukkit.craftbukkit.block.CraftBlockStates;
// @end
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
// @1.19.4..
import org.bukkit.craftbukkit.util.CraftLocation;
// @end
import org.bukkit.event.player.PlayerTeleportEvent;
// @26.1.2..
import org.bukkit.event.world.ClockTimeSkipEvent;
// @1.15.1..
import org.bukkit.event.world.TimeSkipEvent;
// @end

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

// PlayerEvents.silentUnknownCommand @1.19.3..
    /** UnknownCommandEvent に登録が無いか(無ければ vanilla の送信をそのまま行う)。 */
    public static boolean silentUnknownCommand() {
        return !listening(org.bukkit.event.command.UnknownCommandEvent.getHandlerList());
    }

// PlayerEvents.silentUnknownCommand @..1.19.2
    /**
     * UnknownCommandEvent を出さずに vanilla の送信をそのまま行うか。登録が無い、Spigot の unknownCommandMessage が空、
     * またはコマンドの名前(最初の語を小文字にしたもの)が dispatcher の根にあるなら true。
     *
     * <p>Paper は CraftServer.dispatchCommand で、commandMap が名前を知らないときだけ出す(構文の誤りでは出さない)。
     *
     */
    public static boolean silentUnknownCommand(final com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher,
                                               final String command) {
        if (!listening(org.bukkit.event.command.UnknownCommandEvent.getHandlerList())
                || org.spigotmc.SpigotConfig.unknownCommandMessage.isEmpty()) {
            return true;
        }

        String label = command.startsWith("/") ? command.substring(1) : command;
        final int space = label.indexOf(' ');

        if (space >= 0) {
            label = label.substring(0, space);
        }

        return dispatcher.getRoot().getChild(label.toLowerCase(java.util.Locale.ENGLISH)) != null;
    }

// PlayerEvents.unknownCommand @1.21.9..26.3
    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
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

// PlayerEvents.unknownCommand @1.21.3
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
                sender.getBukkitSender(), commandString,
                org.spigotmc.SpigotConfig.unknownCommandMessage.isEmpty() ? null : message);
        org.bukkit.Bukkit.getServer().getPluginManager().callEvent(event);

        if (event.message() != null) {
            sender.sendFailure(PaperAdventure.asVanilla(event.message()));
        }
    }

// PlayerEvents.unknownCommand @1.21.4..1.21.8
    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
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

// PlayerEvents.commandSend @1.21.6..26.3
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。ツリーを作り終えて packet を送る直前。
     * Paper は別スレッドで作って 2 回発火するが、vanilla は同期なので 1 回(hasFiredAsync = false)。
     * 外された名前はツリーから消す。
     *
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

// PlayerEvents.commandSend @1.21.3
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。ツリーを作り終えて packet を送る直前。
     * Paper は別スレッドで作って 2 回発火するが、vanilla は同期なので 1 回(hasFiredAsync = false)。
     * 外された名前はツリーから消す。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/commands/Commands.java.patch(PlayerCommandSendEvent)
     */
    public static void commandSend(final ServerPlayer player, final RootCommandNode<net.minecraft.commands.SharedSuggestionProvider> root) {
        if (!listening(org.bukkit.event.player.PlayerCommandSendEvent.getHandlerList())
                && !listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent.getHandlerList())) {
            return;
        }

        final Collection<String> names = new LinkedHashSet<>();

        for (final CommandNode<net.minecraft.commands.SharedSuggestionProvider> node : root.getChildren()) {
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

// PlayerEvents.commandSend @1.21.4..1.21.5
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。ツリーを作り終えて packet を送る直前。
     * Paper は別スレッドで作って 2 回発火するが、vanilla は同期なので 1 回(hasFiredAsync = false)。
     * 外された名前はツリーから消す。
     *
     */
    public static void commandSend(final ServerPlayer player, final RootCommandNode<net.minecraft.commands.SharedSuggestionProvider> root) {
        if (!listening(org.bukkit.event.player.PlayerCommandSendEvent.getHandlerList())
                && !listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent.getHandlerList())) {
            return;
        }

        final Collection<String> names = new LinkedHashSet<>();

        for (final CommandNode<net.minecraft.commands.SharedSuggestionProvider> node : root.getChildren()) {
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






// PlayerEvents.rewritingCommand @..1.21.1
    /**
     * PlayerCommandPreprocessEvent(署名の無いコマンド)。解析の前。
     * 取り消しは効く。文の差し替えは hand の {@code shifuPerformUnsignedChatCommand} で
     * 差し替えた文を改めて通す(そのときはこの発火を通らない)。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(PlayerCommandPreprocessEvent)
     */
    private static boolean rewritingCommand;




// PlayerEvents.remoteCommand @..1.21.1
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

// PlayerEvents.whitelistToggle @..1.21.1
    /** WhitelistToggleEvent。設定を書く前。取り消しは無い。 */
    public static void whitelistToggle(final boolean enabled) {
        if (!listening(com.destroystokyo.paper.event.server.WhitelistToggleEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.server.WhitelistToggleEvent(enabled).callEvent();
    }


// PlayerEvents.difficultySource @1.20.6..1.21.1
    private static io.papermc.paper.command.brigadier.CommandSourceStack difficultySource;



// PlayerEvents.commandPreprocess @1.20..1.20.5
    /**
     * PlayerCommandPreprocessEvent。コマンドを実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文で vanilla の私有メソッドを呼び直して false を返す。
     * 呼び直しの中でもう 1 度発火しないようにフラグで止める(Paper も同じ形)。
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


// PlayerEvents.commandPreprocess @1.20.6..1.21.1
    /**
     * PlayerCommandPreprocessEvent。コマンドを実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文で vanilla の私有メソッドを呼び直して false を返す。
     * 呼び直しの中でもう 1 度発火しないようにフラグで止める(Paper も同じ形)。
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




// PlayerEvents.commandPreprocess @..1.19.4
    /**
     * PlayerCommandPreprocessEvent。コマンドを実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文で vanilla の私有メソッドを呼び直して false を返す。
     * 呼び直しの中でもう 1 度発火しないようにフラグで止める(Paper も同じ形)。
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
                        new org.bukkit.craftbukkit.util.LazyPlayerSet(connection.player.level.getServer()));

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
// @..1.21.1

    // ------------------------------------------------------------ 眠り
// @end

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

// PlayerEvents.enoughDeepSleeping @..1.18.1,1.19..1.19.3,1.20..1.20.5,1.21..1.21.1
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

// PlayerEvents.enoughDeepSleeping @1.18.2,1.19.4,1.20.6,1.21.4..
    /**
     * 「寝ている割合が足りているか」を、setSleepingIgnored の分も数えて出す。
     *
     * <p>Paper と同じで、**実際に深く寝ている人が 1 人も居なければ false**。
     * 無人の夜が飛ばないようにするため。
     *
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

// PlayerEvents.enoughDeepSleeping @1.21.3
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

// PlayerEvents.sendSuggestions @1.21.3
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

// PlayerEvents.sendSuggestions @1.21.4..26.2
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

// PlayerEvents.rewritingCommand @1.21.3
    /**
     * PlayerCommandPreprocessEvent(署名の無いコマンド)。解析の前。
     * 取り消しは効く。文の差し替えは hand の {@code shifuPerformUnsignedChatCommand} で
     * 差し替えた文を改めて通す(そのときはこの発火を通らない)。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(PlayerCommandPreprocessEvent)
     */
    private static boolean rewritingCommand;

// PlayerEvents.rewritingCommand @1.21.4..
    /**
     * PlayerCommandPreprocessEvent(署名の無いコマンド)。解析の前。
     * 取り消しは効く。文の差し替えは hand の {@code shifuPerformUnsignedChatCommand} で
     * 差し替えた文を改めて通す(そのときはこの発火を通らない)。
     *
     */
    private static boolean rewritingCommand;

// PlayerEvents.commandPreprocess @1.21.3..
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

// PlayerEvents.commandPreprocessSigned @1.21.3..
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

// PlayerEvents.commandBlock @1.21.6..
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

// PlayerEvents.commandBlock @1.21.3..1.21.5
    /**
     * ServerCommandEvent(コマンドブロック)。実行の直前。
     *
     * @return 実行する文。取り消されたら null。変えられていなければ渡した参照そのもの
     */
    public static String commandBlock(final CommandSourceStack source, final String command) {
        if (!listening(org.bukkit.event.server.ServerCommandEvent.getHandlerList())) {
            return command;
        }

        // 1.21.5 の vanilla には trimOptionalPrefix が無い。Paper の Commands.dispatchServerCommand と同じく先頭の / だけを外す
        final String trimmed = command.startsWith("/") ? command.substring(1) : command;
        final org.bukkit.event.server.ServerCommandEvent event = new org.bukkit.event.server.ServerCommandEvent(
                source.getBukkitSender(), trimmed);

        if (!event.callEvent()) {
            return null;
        }

        return event.getCommand().equals(trimmed) ? command : event.getCommand();
    }

// PlayerEvents.remoteCommand @1.21.3..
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

// PlayerEvents.spawnLocation @1.21.3
    /**
     * PlayerSpawnLocationEvent。参加で出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の {@code setServerLevel} はもう済んでいて、
     * そこを戻すとツリーの中の並びが変わる(1.20.6 と同じ)。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.21.3): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2218(moveTo)
     */
    public static void spawnLocation(final ServerPlayer player) {
        if (!listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }

// PlayerEvents.spawnLocation @1.21.4
    /**
     * PlayerSpawnLocationEvent。参加で出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の {@code setServerLevel} はもう済んでいて、
     * そこを戻すとツリーの中の並びが変わる(1.20.6 と同じ)。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     */
    public static void spawnLocation(final ServerPlayer player) {
        if (!listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }

// PlayerEvents.spawnLocation @1.21.5..1.21.8
    /**
     * PlayerSpawnLocationEvent。参加で出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の {@code setServerLevel} はもう済んでいて、
     * そこを戻すとツリーの中の並びが変わる(1.20.6 と同じ)。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の snapTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     */
    public static void spawnLocation(final ServerPlayer player) {
        if (!listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }

// PlayerEvents.whitelistToggle @1.21.3..
    /** WhitelistToggleEvent。設定を書く前。取り消しは無い。 */
    public static void whitelistToggle(final boolean enabled) {
        if (!listening(com.destroystokyo.paper.event.server.WhitelistToggleEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.server.WhitelistToggleEvent(enabled).callEvent();
    }

// PlayerEvents.difficultyChange @1.21.8..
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

// PlayerEvents.difficultySource @1.21.8..
    private static io.papermc.paper.command.brigadier.CommandSourceStack difficultySource;

// PlayerEvents.difficultySource @1.21.8..
    /** 次の難易度の変更の送り主を置く({@code /difficulty} から)。 */
    public static void difficultySource(final CommandSourceStack source) {
        if (!listening(io.papermc.paper.event.world.WorldDifficultyChangeEvent.getHandlerList())) {
            return;
        }

        difficultySource = dev.shifu.command.ApiSource.wrap(source);
    }

// PlayerEvents.levelDifficultyChange @26.1.1..
    /**
     * WorldDifficultyChangeEvent(createWorld で作った世界)。ロックの判定を通ったあと、書く前。世界はその世界。
     * 作った世界は難易度を自分の PaperLevelOverrides に持ち、hand の {@code MinecraftServer.setDifficulty(level, …)} から呼ばれる。
     * 送り主は {@code /difficulty} のときその送り主、CraftWorld.setDifficulty のときは null。
     *
     */
    public static void levelDifficultyChange(final ServerLevel level, final CommandSourceStack source, final Difficulty difficulty) {
        if (!listening(io.papermc.paper.event.world.WorldDifficultyChangeEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.world.WorldDifficultyChangeEvent(
                level.getWorld(), source == null ? null : dev.shifu.command.ApiSource.wrap(source),
                org.bukkit.craftbukkit.util.CraftDifficulty.toBukkit(difficulty)).callEvent();
    }

// PlayerEvents.gameRuleSet @1.21.11..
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

// PlayerEvents.gameRuleSet @1.21.11..
    public static <T> boolean gameRuleSet(final GameRule<T> rule, final T value, final CommandSourceStack source) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        return gameRuleSet(rule, value, source.getLevel(), source.getBukkitSender());
    }

// PlayerEvents.gameRuleSet @1.21.11..
    public static <T> boolean gameRuleSet(final GameRule<T> rule, final T value, final ServerPlayer player) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        return gameRuleSet(rule, value, player.level(), player.getBukkitEntity());
    }

// PlayerEvents.gameRuleSet @1.21.3
    /**
     * WorldGameRuleChangeEvent。{@code /gamerule} で値を読んで書く直前。取り消されたら書かない。
     * 値が差し替えられていたらここで書いて false を返す(vanilla の setFromArgument は飛ばす)。
     * 1.21.10 の Paper は Value.updateFromArgument の中で発火し、差し替えた値を入れたあと onChanged を呼ぶ。
     * ここでは BooleanValue / IntegerValue の set が同じく値を入れて onChanged を呼ぶ。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/world/level/GameRules.java.patch(updateFromArgument)
     */
    public static <T extends net.minecraft.world.level.GameRules.Value<T>> boolean gameRuleSet(
            final net.minecraft.world.level.GameRules.Key<T> key, final T rule,
            final com.mojang.brigadier.context.CommandContext<CommandSourceStack> context) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.GameRule<?> bukkit = org.bukkit.GameRule.getByName(key.getId());

        if (bukkit == null) {
            return true;
        }

        final CommandSourceStack source = context.getSource();
        final String text = String.valueOf(context.getArgument("value", Object.class));
        final io.papermc.paper.event.world.WorldGameRuleChangeEvent event = new io.papermc.paper.event.world.WorldGameRuleChangeEvent(
                source.getLevel().getWorld(), source.getBukkitSender(), bukkit, text);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getValue().equals(text)) {
            return true;
        }

        if (rule instanceof net.minecraft.world.level.GameRules.BooleanValue booleanValue) {
            booleanValue.set(Boolean.parseBoolean(event.getValue()), source.getServer());
        } else if (rule instanceof net.minecraft.world.level.GameRules.IntegerValue integerValue) {
            integerValue.set(Integer.parseInt(event.getValue()), source.getServer());
        }

        return false;
    }

// PlayerEvents.gameRuleSet @1.21.4..1.21.10
    /**
     * WorldGameRuleChangeEvent。{@code /gamerule} で値を読んで書く直前。取り消されたら書かない。
     * 値が差し替えられていたらここで書いて false を返す(vanilla の setFromArgument は飛ばす)。
     * 1.21.10 の Paper は Value.updateFromArgument の中で発火し、差し替えた値を入れたあと onChanged を呼ぶ。
     * ここでは BooleanValue / IntegerValue の set が同じく値を入れて onChanged を呼ぶ。
     *
     */
    public static <T extends net.minecraft.world.level.GameRules.Value<T>> boolean gameRuleSet(
            final net.minecraft.world.level.GameRules.Key<T> key, final T rule,
            final com.mojang.brigadier.context.CommandContext<CommandSourceStack> context) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.GameRule<?> bukkit = org.bukkit.GameRule.getByName(key.getId());

        if (bukkit == null) {
            return true;
        }

        final CommandSourceStack source = context.getSource();
        final String text = String.valueOf(context.getArgument("value", Object.class));
        final io.papermc.paper.event.world.WorldGameRuleChangeEvent event = new io.papermc.paper.event.world.WorldGameRuleChangeEvent(
                source.getLevel().getWorld(), source.getBukkitSender(), bukkit, text);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getValue().equals(text)) {
            return true;
        }

        if (rule instanceof net.minecraft.world.level.GameRules.BooleanValue booleanValue) {
            booleanValue.set(Boolean.parseBoolean(event.getValue()), source.getServer());
        } else if (rule instanceof net.minecraft.world.level.GameRules.IntegerValue integerValue) {
            integerValue.set(Integer.parseInt(event.getValue()), source.getServer());
        }

        return false;
    }
// @..1.21.1

// @end

// @1.15.1..
    // ------------------------------------------------------------ 時間
// @end

// PlayerEvents.timeListening @26.1.2..
    private static boolean timeListening() {
        return listening(TimeSkipEvent.getHandlerList()) || listening(ClockTimeSkipEvent.getHandlerList());
    }

// PlayerEvents.timeListening @1.15.1..26.1.1
    private static boolean timeListening() {
        return listening(TimeSkipEvent.getHandlerList());
    }

// PlayerEvents.timeSkip @26.1.2..26.3
    /** TimeSkipEvent を作って発火する。vanilla の時間はサーバー全体だが、Paper の既定と同じく世界付きで出す。 */
    private static TimeSkipEvent timeSkip(final org.bukkit.World world, final ClockTimeSkipEvent.SkipReason reason, final long amount) {
        final TimeSkipEvent event = new TimeSkipEvent(world, reason, amount);
        event.callEvent();

        return event;
    }

// PlayerEvents.timeSkip @1.15.1..1.21.11
    /** TimeSkipEvent を作って発火する。vanilla の時間は世界ごと。 */
    private static TimeSkipEvent timeSkip(final org.bukkit.World world, final TimeSkipEvent.SkipReason reason, final long amount) {
        final TimeSkipEvent event = new TimeSkipEvent(world, reason, amount);
        event.callEvent();

        return event;
    }

// PlayerEvents.timeSkip @26.1.1
    /** TimeSkipEvent を作って発火する。vanilla の時間はサーバー全体だが、Paper の既定と同じく世界付きで出す。 */
    private static TimeSkipEvent timeSkip(final org.bukkit.World world, final TimeSkipEvent.SkipReason reason, final long amount) {
        final TimeSkipEvent event = new TimeSkipEvent(world, reason, amount);
        event.callEvent();

        return event;
    }

// PlayerEvents.timeSkip @26.4.1..
    /** TimeSkipEvent を作って発火する。vanilla の時間はサーバー全体だが、Paper の既定と同じく世界付きで出す。 */
    private static TimeSkipEvent timeSkip(final org.bukkit.World world, final Holder<WorldClock> clock,
                                          final ClockTimeSkipEvent.SkipReason reason, final long amount) {
        final TimeSkipEvent event = new TimeSkipEvent(world, io.papermc.paper.world.PaperWorldClock.minecraftHolderToBukkit(clock), reason, amount);
        event.callEvent();

        return event;
    }

// PlayerEvents.timeSet @26.3
    /**
     * TimeSkipEvent(/time set)。書く直前。量が差し替えられていたらここで書いて false。
     *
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

// PlayerEvents.timeSet @26.1.2..26.2
    /**
     * TimeSkipEvent(/time set)。書く直前。量が差し替えられていたらここで書いて false。
     *
     */
    public static boolean timeSet(final CommandSourceStack source, final ServerClockManager clockManager,
                                  final Holder<WorldClock> clock, final int totalTicks) {
        if (!timeListening()) {
            return true;
        }

        final long current = clockManager.getTotalTicks(clock);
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

// PlayerEvents.timeSet @26.1.1
    /**
     * TimeSkipEvent(/time set)。書く直前。量が差し替えられていたらここで書いて false。
     *
     */
    public static boolean timeSet(final CommandSourceStack source, final ServerClockManager clockManager,
                                  final Holder<WorldClock> clock, final int totalTicks) {
        if (!timeListening()) {
            return true;
        }

        final long current = clockManager.getTotalTicks(clock);
        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), TimeSkipEvent.SkipReason.COMMAND, totalTicks - current);

        if (event.isCancelled()) {
            return false;
        }

        if (current + event.getSkipAmount() == totalTicks) {
            return true;
        }

        clockManager.setTotalTicks(clock, current + event.getSkipAmount());

        return false;
    }

// PlayerEvents.timeSet @1.21.3
    /**
     * TimeSkipEvent(/time set)。書く直前。量が差し替えられていたらここで書いて false。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/commands/TimeCommand.java.patch
     */
    public static boolean timeSet(final ServerLevel level, final int time) {
        if (!timeListening()) {
            return true;
        }

        final long current = level.getDayTime();
        final TimeSkipEvent event = timeSkip(level.getWorld(), TimeSkipEvent.SkipReason.COMMAND, time - current);

        if (event.isCancelled()) {
            return false;
        }

        if (current + event.getSkipAmount() == time) {
            return true;
        }

        level.setDayTime(current + event.getSkipAmount());

        return false;
    }

// PlayerEvents.timeSet @1.21.4..1.21.11
    /**
     * TimeSkipEvent(/time set)。書く直前。量が差し替えられていたらここで書いて false。
     *
     */
    public static boolean timeSet(final ServerLevel level, final int time) {
        if (!timeListening()) {
            return true;
        }

        final long current = level.getDayTime();
        final TimeSkipEvent event = timeSkip(level.getWorld(), TimeSkipEvent.SkipReason.COMMAND, time - current);

        if (event.isCancelled()) {
            return false;
        }

        if (current + event.getSkipAmount() == time) {
            return true;
        }

        level.setDayTime(current + event.getSkipAmount());

        return false;
    }

// PlayerEvents.timeAdd @26.3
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

// PlayerEvents.timeAdd @26.1.2..26.2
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

        clockManager.setTotalTicks(clock, Math.max(clockManager.getTotalTicks(clock) + event.getSkipAmount(), 0L));

        return false;
    }

// PlayerEvents.timeAdd @26.1.1
    /** TimeSkipEvent(/time add)。 */
    public static boolean timeAdd(final CommandSourceStack source, final ServerClockManager clockManager,
                                  final Holder<WorldClock> clock, final int time) {
        if (!timeListening()) {
            return true;
        }

        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), TimeSkipEvent.SkipReason.COMMAND, time);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getSkipAmount() == time) {
            return true;
        }

        clockManager.setTotalTicks(clock, Math.max(clockManager.getTotalTicks(clock) + event.getSkipAmount(), 0L));

        return false;
    }

// PlayerEvents.timeAdd @1.21.3..1.21.11
    /** TimeSkipEvent(/time add)。 */
    public static boolean timeAdd(final ServerLevel level, final int amount) {
        if (!timeListening()) {
            return true;
        }

        final TimeSkipEvent event = timeSkip(level.getWorld(), TimeSkipEvent.SkipReason.COMMAND, amount);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getSkipAmount() == amount) {
            return true;
        }

        level.setDayTime(level.getDayTime() + event.getSkipAmount());

        return false;
    }

// PlayerEvents.timeBefore @26.3..
    /** 変える前の時刻。登録が無ければ読まずに 0。 */
    public static long timeBefore(final ServerClockManager clockManager, final Holder<WorldClock> clock) {
        if (!timeListening()) {
            return 0L;
        }

        return clockManager.getInstance(clock).totalTicks();
    }

// PlayerEvents.timeBefore @26.1.1..26.2
    /** 変える前の時刻。登録が無ければ読まずに 0。 */
    public static long timeBefore(final ServerClockManager clockManager, final Holder<WorldClock> clock) {
        if (!timeListening()) {
            return 0L;
        }

        return clockManager.getTotalTicks(clock);
    }

// PlayerEvents.timeMarkerSkipped @26.3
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

// PlayerEvents.timeMarkerSkipped @26.1.2..26.2
    /**
     * TimeSkipEvent(/time set の時刻マーカー)。vanilla が動かしたあとに発火し、
     * 取り消されたら戻す。量が差し替えられていたら置き直す。マーカーの先を vanilla から
     * 先に読む手が無いので、この形。
     */
    public static void timeMarkerSkipped(final CommandSourceStack source, final ServerClockManager clockManager,
                                         final Holder<WorldClock> clock, final long before) {
        if (!timeListening()) {
            return;
        }

        final long after = clockManager.getTotalTicks(clock);
        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), ClockTimeSkipEvent.SkipReason.COMMAND, after - before);

        if (event.isCancelled()) {
            clockManager.setTotalTicks(clock, before);
        } else if (before + event.getSkipAmount() != after) {
            clockManager.setTotalTicks(clock, before + event.getSkipAmount());
        }
    }

// PlayerEvents.timeMarkerSkipped @26.1.1
    /**
     * TimeSkipEvent(/time set の時刻マーカー)。vanilla が動かしたあとに発火し、
     * 取り消されたら戻す。量が差し替えられていたら置き直す。マーカーの先を vanilla から
     * 先に読む手が無いので、この形。
     */
    public static void timeMarkerSkipped(final CommandSourceStack source, final ServerClockManager clockManager,
                                         final Holder<WorldClock> clock, final long before) {
        if (!timeListening()) {
            return;
        }

        final long after = clockManager.getTotalTicks(clock);
        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), TimeSkipEvent.SkipReason.COMMAND, after - before);

        if (event.isCancelled()) {
            clockManager.setTotalTicks(clock, before);
        } else if (before + event.getSkipAmount() != after) {
            clockManager.setTotalTicks(clock, before + event.getSkipAmount());
        }
    }

// PlayerEvents.timeMarkerSkipped @26.4.1..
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
        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), clock, ClockTimeSkipEvent.SkipReason.COMMAND, after - before);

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

// PlayerEvents.nightBefore @26.3..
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

// PlayerEvents.nightBefore @26.1.2..26.2
    /**
     * 夜を飛ばす前の時刻。登録が無ければ読まずに 0。時計はその世界のもの({@code ServerLevel.clockManager()})。
     * createWorld で作った世界は自分の時計を持ち、ほかの世界ではサーバーの時計になる。
     */
    public static long nightBefore(final ServerLevel level, final Optional<Holder<WorldClock>> clock) {
        if (!timeListening() || clock.isEmpty()) {
            return 0L;
        }

        return level.clockManager().getTotalTicks(clock.get());
    }

// PlayerEvents.nightBefore @26.1.1
    /** 夜を飛ばす前の時刻。登録が無ければ読まずに 0。 */
    public static long nightBefore(final ServerLevel level, final Optional<Holder<WorldClock>> clock) {
        if (!timeListening() || clock.isEmpty()) {
            return 0L;
        }

        return level.getServer().clockManager().getTotalTicks(clock.get());
    }

// PlayerEvents.nightSkipped @26.3
    /**
     * TimeSkipEvent(NIGHT_SKIP)。vanilla が朝へ動かしたあと。取り消されたら戻して、起こさない。
     * 時計は {@link #nightBefore} と同じくその世界のもの。
     *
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

// PlayerEvents.nightSkipped @26.1.2..26.2
    /**
     * TimeSkipEvent(NIGHT_SKIP)。vanilla が朝へ動かしたあと。取り消されたら戻して、起こさない。
     * 時計は {@link #nightBefore} と同じくその世界のもの。
     *
     *
     * @return 起こしてよいか
     */
    public static boolean nightSkipped(final ServerLevel level, final Holder<WorldClock> clock, final long before) {
        if (!timeListening()) {
            return true;
        }

        final ServerClockManager clockManager = level.clockManager();
        final long after = clockManager.getTotalTicks(clock);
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

// PlayerEvents.nightSkipped @26.1.1
    /**
     * TimeSkipEvent(NIGHT_SKIP)。vanilla が朝へ動かしたあと。取り消されたら戻して、起こさない。
     *
     * @return 起こしてよいか
     */
    public static boolean nightSkipped(final ServerLevel level, final Holder<WorldClock> clock, final long before) {
        if (!timeListening()) {
            return true;
        }

        final ServerClockManager clockManager = level.getServer().clockManager();
        final long after = clockManager.getTotalTicks(clock);
        final TimeSkipEvent event = timeSkip(level.getWorld(), TimeSkipEvent.SkipReason.NIGHT_SKIP, after - before);

        if (event.isCancelled()) {
            clockManager.setTotalTicks(clock, before);

            return false;
        }

        if (before + event.getSkipAmount() != after) {
            clockManager.setTotalTicks(clock, before + event.getSkipAmount());
        }

        return true;
    }

// PlayerEvents.nightTime @1.21.3..1.21.11
    /**
     * 夜を飛ばす前の時刻。{@link #nightBefore} が控え、{@link #nightSkipped} が読む。
     * 呼ぶ側の局所変数に置くと、公式の {@code ServerLevel.tick} にもある long の局所変数が
     * 2 つになり、MixinExtras の {@code @Local long} が当たらない。
     */
    private static long nightTime;



// PlayerEvents.nightTime @1.15.1..1.21.1
    /**
     * 夜を飛ばす前の時刻。控えていなければ {@link Long#MIN_VALUE}。
     *
     * <p>静的で持てるのは、ここを通るのがサーバースレッドだけだから
     * ({@code ServerLevel.tick})。局所変数にすると vanilla の {@code l} が
     * 3 つ後ろの slot に入り、MixinExtras の {@code @Local} が当たらなくなる。
     */
    private static long nightTime = Long.MIN_VALUE;

// PlayerEvents.nightBefore @1.21.3..1.21.11
    /** 夜を飛ばす前の時刻を控える。登録が無ければ読まない。 */
    public static void nightBefore(final ServerLevel level) {
        if (timeListening()) {
            nightTime = level.getDayTime();
        }
    }

// PlayerEvents.nightSkipped @1.21.3..1.21.11
    /**
     * TimeSkipEvent(NIGHT_SKIP)。vanilla が朝へ動かしたあと。取り消されたら戻して、起こさない。
     *
     * @return 起こしてよいか
     */
    public static boolean nightSkipped(final ServerLevel level) {
        if (!timeListening()) {
            return true;
        }

        final long before = nightTime;
        final long after = level.getDayTime();
        final TimeSkipEvent event = timeSkip(level.getWorld(), TimeSkipEvent.SkipReason.NIGHT_SKIP, after - before);

        if (event.isCancelled()) {
            level.setDayTime(before);

            return false;
        }

        if (before + event.getSkipAmount() != after) {
            level.setDayTime(before + event.getSkipAmount());
        }

        return true;
    }

// PlayerEvents.nightWake @1.15.1..1.21.1
    /** 夜を飛ばしたあと、プレイヤーを起こしてよいか。取り消されたときだけ false。 */
    private static boolean nightWake = true;

// PlayerEvents.nightBefore @1.15.1..1.21.1
    /** 夜を飛ばす前の時刻を控える。登録が無ければ読まない。 */
    public static void nightBefore(final ServerLevel level) {
        nightTime = timeListening() ? level.getDayTime() : Long.MIN_VALUE;
        nightWake = true;
    }

// PlayerEvents.nightSkipped @1.15.1..1.21.1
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

// PlayerEvents.nightSkipped @26.4.1..
    /**
     * TimeSkipEvent(NIGHT_SKIP)。vanilla が朝へ動かしたあと。取り消されたら戻して、起こさない。
     * 時計は {@link #nightBefore} と同じくその世界のもの。
     *
     *
     * @return 起こしてよいか
     */
    public static boolean nightSkipped(final ServerLevel level, final Holder<WorldClock> clock, final long before) {
        if (!timeListening()) {
            return true;
        }

        final ServerClockManager clockManager = level.clockManager();
        final long after = clockManager.getInstance(clock).totalTicks();
        final TimeSkipEvent event = timeSkip(level.getWorld(), clock, ClockTimeSkipEvent.SkipReason.NIGHT_SKIP, after - before);

        if (event.isCancelled()) {
            clockManager.setTotalTicks(clock, before);

            return false;
        }

        if (before + event.getSkipAmount() != after) {
            clockManager.setTotalTicks(clock, before + event.getSkipAmount());
        }

        return true;
    }

// PlayerEvents.shouldWake @1.15.1..1.21.1
    /** 起こしてよいか。1 度読んだら true に戻る。 */
    public static boolean shouldWake() {
        final boolean wake = nightWake;
        nightWake = true;

        return wake;
    }
// @..1.15
    // TimeSkipEvent は、このバージョンの Paper-API に無い
// @..1.21.1

// @end

    // ------------------------------------------------------------ 世界

// PlayerEvents.worldSave @1.21.3..
    /** WorldSaveEvent。保存の頭。 */
    public static void worldSave(final ServerLevel level) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
    }

// PlayerEvents.worldSaveAuto @1.21.9..26.3
    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めている世界(save-off)に出す。
     * Paper の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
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

// PlayerEvents.worldSaveAuto @1.21.3..1.21.8
    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めている世界(save-off)に出す。
     * Paper の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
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

// PlayerEvents.mapInitialize @1.21.3..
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



// PlayerEvents.initializedMaps @1.20.5..1.21.1
    private static final java.util.Set<MapId> initializedMaps = java.util.concurrent.ConcurrentHashMap.newKeySet();

// PlayerEvents.initializedMaps @1.21.3..
    private static final java.util.Set<MapId> initializedMaps = java.util.concurrent.ConcurrentHashMap.newKeySet();

// PlayerEvents.initializedMaps @..1.19.4
    private static final java.util.Set<String> initializedMaps = java.util.concurrent.ConcurrentHashMap.newKeySet();



// PlayerEvents.initializedMaps @1.20..1.20.4
    private static final java.util.Set<String> initializedMaps = java.util.concurrent.ConcurrentHashMap.newKeySet();

// PlayerEvents.mapLoaded @26.1.1..
    /**
     * MapInitializeEvent。{@code getMapData} で読み込んだとき。Paper と同じく、ディスクから
     * 初めて読んだ地図で 1 度だけ出す({@code setMapData} で出したものは出さない)。
     * 登録があるときだけ読むが、読みは貯め込みに当たるので vanilla の次の行と同じ物になる。
     *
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

// PlayerEvents.mapLoaded @1.21.5..1.21.11
    /**
     * MapInitializeEvent。{@code getMapData} で読み込んだとき。Paper と同じく、ディスクから
     * 初めて読んだ地図で 1 度だけ出す({@code setMapData} で出したものは出さない)。
     * 登録があるときだけ読むが、読みは貯め込みに当たるので vanilla の次の行と同じ物になる。
     *
     */
    public static void mapLoaded(final ServerLevel level, final MapId id) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())) {
            return;
        }

        final MapItemSavedData data = level.getServer().overworld().getDataStorage().get(MapItemSavedData.type(id));

        if (data == null || !initializedMaps.add(id)) {
            return;
        }

        data.id = id;

        if (data.mapView == null) {
            data.mapView = new org.bukkit.craftbukkit.map.CraftMapView(data);
        }

        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }

// PlayerEvents.mapLoaded @1.21.3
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

        final MapItemSavedData data = level.getServer().overworld().getDataStorage().get(MapItemSavedData.factory(), id.key());

        if (data == null || !initializedMaps.add(id)) {
            return;
        }

        data.id = id;

        if (data.mapView == null) {
            data.mapView = new org.bukkit.craftbukkit.map.CraftMapView(data);
        }

        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }

// PlayerEvents.mapLoaded @1.21.4
    /**
     * MapInitializeEvent。{@code getMapData} で読み込んだとき。Paper と同じく、ディスクから
     * 初めて読んだ地図で 1 度だけ出す({@code setMapData} で出したものは出さない)。
     * 登録があるときだけ読むが、読みは貯め込みに当たるので vanilla の次の行と同じ物になる。
     *
     */
    public static void mapLoaded(final ServerLevel level, final MapId id) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())) {
            return;
        }

        final MapItemSavedData data = level.getServer().overworld().getDataStorage().get(MapItemSavedData.factory(), id.key());

        if (data == null || !initializedMaps.add(id)) {
            return;
        }

        data.id = id;

        if (data.mapView == null) {
            data.mapView = new org.bukkit.craftbukkit.map.CraftMapView(data);
        }

        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }

// PlayerEvents.spawnBefore @1.21.3..
    /** 変える前のスポーン。登録が無ければ null。 */
    public static Location spawnBefore(final ServerLevel level) {
        if (!listening(org.bukkit.event.world.SpawnChangeEvent.getHandlerList())) {
            return null;
        }

        return level.getWorld().getSpawnLocation();
    }

// PlayerEvents.spawnChanged @1.21.3..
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

// PlayerEvents.entityException @1.21.11..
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

// PlayerEvents.entityException @1.21.3..1.21.10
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

// PlayerEvents.blockEntityException @1.21.11..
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

// PlayerEvents.blockEntityException @1.21.3..1.21.10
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

// PlayerEvents.blockDestroy @26.1.1..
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

// PlayerEvents.blockDestroy @1.20.4..1.21.1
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

// PlayerEvents.blockDestroy @1.21.3..1.21.11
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
                CraftBlock.at(level, pos), org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(fluid.createLegacyBlock()), org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), xp, drop);
        event.callEvent();

        return event;
    }

// PlayerEvents.blockDestroy @1.20..1.20.2
    /**
     * BlockDestroyEvent。壊す効果の前。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     */
    public static com.destroystokyo.paper.event.block.BlockDestroyEvent blockDestroy(
            final Level level, final BlockPos pos, final BlockState state, final FluidState fluid, final boolean drop) {
        if (!listening(com.destroystokyo.paper.event.block.BlockDestroyEvent.getHandlerList())) {
            return null;
        }

        // 1.20.2 の API は (block, newState, willDrop) の 3 引数(1.19.4 と同じ)
        final com.destroystokyo.paper.event.block.BlockDestroyEvent event = new com.destroystokyo.paper.event.block.BlockDestroyEvent(
                CraftBlock.at(level, pos), org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(fluid.createLegacyBlock()), drop);
        event.callEvent();

        return event;
    }

// PlayerEvents.destroyEffect @26.3..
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

// PlayerEvents.destroyEffect @1.20.4..26.2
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

// PlayerEvents.destroyEffect @1.20..1.20.2
    /** 壊す効果を、イベントの値で出す(vanilla の行の代わり)。 */
    public static void destroyEffect(final Level level, final BlockPos pos, final BlockState state,
                                     final com.destroystokyo.paper.event.block.BlockDestroyEvent event) {
        if (!event.playEffect() || state.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) {
            return;
        }

        // 1.20.2 の BlockDestroyEvent は効果のブロックを持たないので、壊れるブロックで出す(1.19.4 と同じ)
        level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, pos,
                net.minecraft.world.level.block.Block.getId(state));
    }

// PlayerEvents.preCreatureSpawn @1.20.2..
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

// PlayerEvents.preCreatureSpawn @1.20..1.20.1
    /**
     * PreCreatureSpawnEvent(自然湧き)。位置の判定の前。取り消しはこの位置を諦める。
     * {@code shouldAbortSpawn} は控えて、判定のあとで {@link #takeSpawnGoesOn} が読む。
     */
    public static boolean preCreatureSpawn(final ServerLevel level, final BlockPos pos, final EntityType<?> type) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        // 1.20.1 の Paper はキーの名前で Bukkit の型を引き、無ければ発火しない(CraftEntityType は 1.20.2 から)
        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent event = new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                CraftLocation.toBukkit(pos, level),
                bukkitType,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL);
        final boolean allowed = event.callEvent();
        spawnAbort = event.shouldAbortSpawn();

        return allowed;
    }

// PlayerEvents.preCreatureSpawn @1.19.4
    /**
     * PreCreatureSpawnEvent(自然湧き)。位置の判定の前。取り消しはこの位置を諦める。
     * {@code shouldAbortSpawn} は控えて、判定のあとで {@link #takeSpawnGoesOn} が読む。
     *
     */
    public static boolean preCreatureSpawn(final ServerLevel level, final BlockPos pos, final EntityType<?> type) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent event = new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                CraftLocation.toBukkit(pos, level.getWorld()),
                bukkitType,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL);
        final boolean allowed = event.callEvent();
        spawnAbort = event.shouldAbortSpawn();

        return allowed;
    }

// PlayerEvents.preCreatureSpawn @1.15..1.15.2
    /**
     * PreCreatureSpawnEvent(自然湧き)。位置の判定のあと(1.15.2 の Paper と同じ)。取り消しはこの位置を諦める。
     * {@code shouldAbortSpawn} は控えて、判定のあとで {@link #takeSpawnGoesOn} が読む。
     *
     */
    public static boolean preCreatureSpawn(final ServerLevel level, final BlockPos pos, final EntityType<?> type) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent event = new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                bukkitType,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL);
        final boolean allowed = event.callEvent();
        spawnAbort = event.shouldAbortSpawn();

        return allowed;
    }

// PlayerEvents.preCreatureSpawn @1.16.1..1.19.3
    /**
     * PreCreatureSpawnEvent(自然湧き)。位置の判定の前。取り消しはこの位置を諦める。
     * {@code shouldAbortSpawn} は控えて、判定のあとで {@link #takeSpawnGoesOn} が読む。
     *
     */
    public static boolean preCreatureSpawn(final ServerLevel level, final BlockPos pos, final EntityType<?> type) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent event = new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                bukkitType,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL);
        final boolean allowed = event.callEvent();
        spawnAbort = event.shouldAbortSpawn();

        return allowed;
    }

// PlayerEvents.preCreatureSpawn @..1.14.4
    /**
     * PreCreatureSpawnEvent(自然湧き)。位置の判定のあと(1.14.4 の Paper と同じ)。取り消しはこの位置を諦める。
     * {@code shouldAbortSpawn} は控えて、判定のあとで {@link #takeSpawnGoesOn} が読む。
     *
     */
    public static boolean preCreatureSpawn(final net.minecraft.world.level.Level level, final BlockPos pos, final EntityType<?> type) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent event = new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                bukkitType,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL);
        final boolean allowed = event.callEvent();
        spawnAbort = event.shouldAbortSpawn();

        return allowed;
    }

    private static boolean spawnAbort;

// PlayerEvents.takeSpawnGoesOn @..1.21.1
    /**
     * 直前の PreCreatureSpawnEvent が「この回の湧きごとやめる」と言っていなければ true。Paper は判定の
     * 返り値を enum にして呼び出し側で見るが、vanilla の返り値は真偽値なので控えで運ぶ。
     */
    public static boolean takeSpawnGoesOn() {
        final boolean abort = spawnAbort;
        spawnAbort = false;

        return !abort;
    }

// PlayerEvents.takeSpawnGoesOn @1.21.3..
    /**
     * 直前の PreCreatureSpawnEvent / PreSpawnerSpawnEvent が「この回の湧きごとやめる」と言っていなければ true。
     * Paper は判定の返り値を enum にして呼び出し側で見るが、vanilla の返り値は真偽値なので控えで運ぶ。
     */
    public static boolean takeSpawnGoesOn() {
        final boolean abort = spawnAbort;
        spawnAbort = false;

        return !abort;
    }

// PlayerEvents.preSpawnerSpawn @1.21.9..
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

// PlayerEvents.preSpawnerSpawn @1.21.5..1.21.8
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
                CraftLocation.toBukkit(spawnPos, level.getWorld()),
                org.bukkit.craftbukkit.entity.CraftEntityType.minecraftToBukkit(type),
                CraftLocation.toBukkit(pos, level));

        if (event.callEvent()) {
            return true;
        }

        spawnAbort = event.shouldAbortSpawn();

        return false;
    }

// PlayerEvents.preSpawnerSpawn @1.21.3..1.21.4
    /**
     * PreSpawnerSpawnEvent。スポナーがエンティティを作る前。
     *
     * <p>取り消されたとき、このスポナーの残りも続けるかは {@link #takeSpawnGoesOn} で渡す。
     * 3 通りの値を返して呼ぶ側の局所変数に受けると、公式の {@code serverTick} にもある
     * int の局所変数が増え、MixinExtras の {@code @Local int} が当たらない。
     *
     * @return 作ってよいか。false ならこの 1 体を飛ばす
     */
    public static boolean preSpawnerSpawn(final ServerLevel level, final double x, final double y, final double z,
                                          final EntityType<?> type, final BlockPos pos) {
        spawnAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent event = new com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent(
                // 1.21.4 の vanilla は湧く位置を 3 つの double で持つ
                new org.bukkit.Location(level.getWorld(), x, y, z),
                org.bukkit.craftbukkit.entity.CraftEntityType.minecraftToBukkit(type),
                CraftLocation.toBukkit(pos, level));

        if (event.callEvent()) {
            return true;
        }

        spawnAbort = event.shouldAbortSpawn();

        return false;
    }

// PlayerEvents.spawnerSpawn @1.21.3..
    /** SpawnerSpawnEvent。世界に入れる直前。 */
    public static boolean spawnerSpawn(final Entity entity, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.SpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        entity.spawnReason = org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SPAWNER;

        return !CraftEventFactory.callSpawnerSpawnEvent(entity, pos).isCancelled();
    }



// PlayerEvents.silentDragonEgg @1.16.5..1.21.1
    /** DragonEggFormEvent に登録が無いか(無ければ vanilla がそのまま置く)。 */
    public static boolean silentDragonEgg() {
        return !listening(io.papermc.paper.event.block.DragonEggFormEvent.getHandlerList());
    }

// PlayerEvents.silentDragonEgg @1.21.3..
    /** DragonEggFormEvent に登録が無いか(無ければ vanilla がそのまま置く)。 */
    public static boolean silentDragonEgg() {
        return !listening(io.papermc.paper.event.block.DragonEggFormEvent.getHandlerList());
    }

// PlayerEvents.dragonEggForm @26.3..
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

// PlayerEvents.dragonEggForm @26.1.1..26.2
    /**
     * DragonEggFormEvent。vanilla の「初回だけ卵を置く」の代わりに、Paper と同じく毎回発火する。
     * 2 回目以降は取り消し済みで出し、プラグインが戻せば置く。
     */
    public static void dragonEggForm(final EnderDragonFight fight, final ServerLevel level, final BlockPos origin, final boolean previouslyKilled) {
        final BlockPos eggPos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, EndPodiumFeature.getLocation(origin));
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

// PlayerEvents.dragonEggForm @1.21.5..1.21.11
    /**
     * DragonEggFormEvent。vanilla の「初回だけ卵を置く」の代わりに、Paper と同じく毎回発火する。
     * 2 回目以降は取り消し済みで出し、プラグインが戻せば置く。
     */
    public static void dragonEggForm(final EndDragonFight fight, final ServerLevel level, final BlockPos origin, final boolean previouslyKilled) {
        final BlockPos eggPos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, EndPodiumFeature.getLocation(origin));
        final CraftBlockState eggState = CraftBlockStates.getBlockState(level, eggPos);
        eggState.setData(Blocks.DRAGON_EGG.defaultBlockState());
        final io.papermc.paper.event.block.DragonEggFormEvent event = new io.papermc.paper.event.block.DragonEggFormEvent(
                CraftBlock.at(level, eggPos), eggState, new org.bukkit.craftbukkit.boss.CraftDragonBattle(fight));

        if (previouslyKilled) {
            event.setCancelled(true);
        }

        if (event.callEvent()) {
            ((CraftBlockState) event.getNewState()).place(net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }

// PlayerEvents.dragonEggForm @1.21.3..1.21.4
    /**
     * DragonEggFormEvent。vanilla の「初回だけ卵を置く」の代わりに、Paper と同じく毎回発火する。
     * 2 回目以降は取り消し済みで出し、プラグインが戻せば置く。
     */
    public static void dragonEggForm(final EndDragonFight fight, final ServerLevel level, final BlockPos origin, final boolean previouslyKilled) {
        final BlockPos eggPos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, EndPodiumFeature.getLocation(origin));
        final CraftBlockState eggState = CraftBlockStates.getBlockState(level, eggPos);
        eggState.setData(Blocks.DRAGON_EGG.defaultBlockState());
        final io.papermc.paper.event.block.DragonEggFormEvent event = new io.papermc.paper.event.block.DragonEggFormEvent(
                CraftBlock.at(level, eggPos), eggState, new org.bukkit.craftbukkit.boss.CraftDragonBattle(fight));

        if (previouslyKilled) {
            event.setCancelled(true);
        }

        if (event.callEvent()) {
            ShifuEvents.placeState((CraftBlockState) event.getNewState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }
// @..1.15.2

// @..1.16.4

// @..1.21.1

// @end

    // ------------------------------------------------------------ 世界の境界

    private static boolean borderApplying;

// PlayerEvents.borderReady @1.21.3..
    private static boolean borderReady(final WorldBorder border, final org.bukkit.event.HandlerList handlers) {
        return !borderApplying && border.world != null && listening(handlers);
    }

// PlayerEvents.borderCenter @1.21.3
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

// PlayerEvents.borderCenter @1.21.4..
    /**
     * WorldBorderCenterChangeEvent。書く前。中心が差し替えられていたら、その値で自分を
     * 呼び直して false(vanilla の引数は final)。
     *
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

// PlayerEvents.borderSize @1.21.11..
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

// PlayerEvents.borderSize @1.21.3..1.21.10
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
            if (event.getType() == io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.STARTED_MOVE && event.getDuration() > 0) {
                border.lerpSizeBetween(event.getOldSize(), event.getNewSize(), event.getDuration());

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

// PlayerEvents.borderLerp @1.21.11..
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

// PlayerEvents.borderLerp @1.21.3..1.21.10
    /** WorldBorderBoundsChangeEvent(時間をかけて)。書く前。 */
    public static boolean borderLerp(final WorldBorder border, final double from, final double to, final long time) {
        if (!borderReady(border, io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = border.world.getWorld();
        final io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type type = from == to
                ? io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.INSTANT_MOVE
                : io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.STARTED_MOVE;
        final io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent event = new io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent(
                world, world.getWorldBorder(), type, from, to, time);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getNewSize() == to && event.getDuration() == time) {
            return true;
        }

        borderApplying = true;

        try {
            border.lerpSizeBetween(from, event.getNewSize(), event.getDuration());
        } finally {
            borderApplying = false;
        }

        return false;
    }

// PlayerEvents.borderFinish @1.21.9..
    /** WorldBorderBoundsChangeFinishEvent。動きが終わった tick。 */
    public static void borderFinish(final WorldBorder border, final double from, final double to, final double duration) {
        if (border.world == null || !listening(io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.World world = border.world.getWorld();
        new io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent(world, world.getWorldBorder(), from, to, duration).callEvent();
    }

// PlayerEvents.borderFinish @1.21.3..1.21.8
    /** WorldBorderBoundsChangeFinishEvent。動きが終わった tick。 */
    public static void borderFinish(final WorldBorder border, final double from, final double to, final double duration, final long remaining) {
        // 1.21.8 の Paper は update の中で残り時間が 0 以下のときに出す(1.21.9 は終わりの分岐の中)
        if (remaining > 0L || border.world == null || !listening(io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.World world = border.world.getWorld();
        new io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent(world, world.getWorldBorder(), from, to, duration).callEvent();
    }
// @..1.21.1





// @end

    // ------------------------------------------------------------ ログイン・設定フェーズ

// PlayerEvents.validateLogin @1.21.7..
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

// PlayerEvents.silentServerFull @1.21.7..
    /** PlayerServerFullCheckEvent に登録が無いか。 */
    public static boolean silentServerFull() {
        return !listening(io.papermc.paper.event.player.PlayerServerFullCheckEvent.getHandlerList());
    }

// PlayerEvents.serverFull @1.21.9..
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

// PlayerEvents.serverFull @1.21.7..1.21.8
    /**
     * PlayerServerFullCheckEvent。入れるかを決める最後のところ。Paper と同じく満員でなくても
     * 発火するので、プラグインは満員でない相手を弾くことも、満員の相手を入れることもできる。
     *
     * @param full vanilla の判定(満員で、上限を超えて入れる相手でもない)
     * @return 弾く文。入れてよければ null
     */
    public static Component serverFull(final com.mojang.authlib.GameProfile profile, final boolean full) {
        final io.papermc.paper.event.player.PlayerServerFullCheckEvent event = new io.papermc.paper.event.player.PlayerServerFullCheckEvent(
                new com.destroystokyo.paper.profile.CraftPlayerProfile(profile),
                PaperAdventure.asAdventure(Component.translatable("multiplayer.disconnect.server_full")), full);
        event.callEvent();

        return event.isAllowed() ? null : PaperAdventure.asVanilla(event.kickMessage());
    }




// PlayerEvents.silentWhitelist @..1.21.1
    /** ProfileWhitelistVerifyEvent に登録が無いか。 */
    public static boolean silentWhitelist() {
        return !listening(com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList());
    }

// PlayerEvents.silentWhitelist @1.21.3..
    /** ProfileWhitelistVerifyEvent に登録が無いか。 */
    public static boolean silentWhitelist() {
        return !listening(com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList());
    }

// PlayerEvents.whitelistVerify @1.21.9..26.3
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

// PlayerEvents.whitelistVerify @1.21.3..1.21.8
    /**
     * ProfileWhitelistVerifyEvent。{@code isWhiteListed} の判定の代わり。弾く文の差し替えは
     * 効かない(vanilla の文を使う)。{@code isWhiteListed} を呼ぶ経路すべてで発火する
     * (ログインのほか、ホワイトリストの読み直しで追い出すときも)。
     */
    public static boolean whitelistVerify(final PlayerList list, final com.mojang.authlib.GameProfile profile,
                                          final boolean whitelisted, final boolean isOp) {
        final com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent event = new com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent(
                new com.destroystokyo.paper.profile.CraftPlayerProfile(profile), list.isUsingWhitelist(), whitelisted, isOp,
                net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(org.spigotmc.SpigotConfig.whitelistMessage));
        whitelistKick = null;
        event.callEvent();

        if (!event.isWhitelisted() && event.kickMessage() != null) {
            whitelistKick = PaperAdventure.asVanilla(event.kickMessage());
        }

        return event.isWhitelisted();
    }


// PlayerEvents.whitelistKick @..1.21.1
    private static Component whitelistKick;

// PlayerEvents.whitelistKick @1.21.3..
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

// PlayerEvents.onServerThread @1.21.3..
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

// PlayerEvents.linksSend @1.21.7..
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

// PlayerEvents.codeOfConduct @26.2..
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
// @1.21.1..1.21.11

// @1.21.3..1.21.11
    // PlayerCodeOfConductSendEvent は 26.x で入った Paper のイベントで、API には無い。
// @..1.21.1


// @1.21.1
    // PlayerCodeOfConductSendEvent は 26.x で入った Paper のイベントで、1.21.1 の API には無い。
// @..1.21

    // PlayerCodeOfConductSendEvent は 26.x で入った Paper のイベントで、API には無い。
// @end

    // ------------------------------------------------------------ プレイヤーの packet

// PlayerEvents.clientTickEnd @1.21.4..
    /** ClientTickEndEvent。クライアントの tick 終わりの packet。 */
    public static void clientTickEnd(final ServerPlayer player) {
        if (!listening(io.papermc.paper.event.packet.ClientTickEndEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.packet.ClientTickEndEvent(player.getBukkitEntity()).callEvent();
    }

// PlayerEvents.jump @1.21.3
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

// PlayerEvents.jump @1.21.4..
    /**
     * PlayerJumpEvent。{@code jumpFromGround} の直前。取り消されたら from へ戻して packet を捨てる。
     * from は接続が控えている直前の発火位置(PlayerMoveEvent と同じ)。
     *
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

// PlayerEvents.vehicleMove @1.21.3..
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




// PlayerEvents.swapCancelled @..1.21.1
    private static boolean swapCancelled;

// PlayerEvents.swapCancelled @1.21.3..
    private static boolean swapCancelled;

// PlayerEvents.swapHands @26.3..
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

// PlayerEvents.swapHands @1.21.3..26.2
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

        final CraftItemStack mainHand = CraftItemStack.asCraftMirror(swap);
        final CraftItemStack offHand = CraftItemStack.asCraftMirror(player.getItemInHand(InteractionHand.MAIN_HAND));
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


// PlayerEvents.swapHandsGoesOn @..1.21.1
    /** {@link #swapHands} が false を返したとき、入れ替えのあとの処理を続けるか。取り消しなら false。読んだら消す。 */
    public static boolean swapHandsGoesOn() {
        final boolean cancelled = swapCancelled;
        swapCancelled = false;

        return !cancelled;
    }

// PlayerEvents.swapHandsGoesOn @1.21.3..
    /** {@link #swapHands} が false を返したとき、入れ替えのあとの処理を続けるか。取り消しなら false。読んだら消す。 */
    public static boolean swapHandsGoesOn() {
        final boolean cancelled = swapCancelled;
        swapCancelled = false;

        return !cancelled;
    }

// PlayerEvents.bookCopy @1.21.3..
    /**
     * 本を書き換える前の控え。{@link #bookEdited} が取り出す。登録が無ければ null のまま。
     *
     * <p>呼ぶ側の局所変数に置かないのは、公式の {@code updateBookContents} / {@code signBook} にも
     * ItemStack の局所変数があり、足すと MixinExtras の {@code @Local ItemStack} の候補が増えるから。
     */
    private static ItemStack bookCopy;

// PlayerEvents.bookBefore @1.21.3..
    /** 本を書き換える前の控えを取る。登録が無ければ何もしない。 */
    public static void bookBefore(final ItemStack book) {
        if (!listening(org.bukkit.event.player.PlayerEditBookEvent.getHandlerList())) {
            return;
        }

        bookCopy = book.copy();
    }

// PlayerEvents.bookBefore @..1.21.1
    /** 本を書き換える前の控え。登録が無ければ null。 */
    public static ItemStack bookBefore(final ItemStack book) {
        if (!listening(org.bukkit.event.player.PlayerEditBookEvent.getHandlerList())) {
            return null;
        }

        return book.copy();
    }

// PlayerEvents.bookEdited @1.21.7..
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

// PlayerEvents.bookEdited @1.21.3..1.21.6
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
            player.containerMenu.sendAllDataToRemote();

            return;
        }

        CraftItemStack.setItemMeta(after, event.getNewBookMeta());
    }
// @..1.21.1

// @end

// @1.17.1..
    // ------------------------------------------------------------ スポーン地点
// @end

// PlayerEvents.spawnPlayer @1.17.1..
    private static ServerPlayer spawnPlayer;
// PlayerEvents.spawnCause @1.17.1..
    private static com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause spawnCause;
// PlayerEvents.settingSpawn @1.21.5..
    private static boolean settingSpawn;

// PlayerEvents.spawnCause @1.19.4..
    /** 次の {@code setRespawnPosition} の理由を置く。 */
    public static void spawnCause(final ServerPlayer player, final com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause cause) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerSpawnChangeEvent.getHandlerList())) {
            return;
        }

        spawnPlayer = player;
        spawnCause = cause;
    }

// PlayerEvents.spawnCause @1.17.1..1.19.3
    /** 次の {@code setRespawnPosition} の理由を置く。 */
    public static void spawnCause(final ServerPlayer player, final com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.Cause cause) {
        // Bukkit の PlayerSpawnChangeEvent は API に無い
        if (!listening(com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.getHandlerList())) {
            return;
        }

        spawnPlayer = player;
        spawnCause = cause;
    }

// PlayerEvents.setSpawn @26.1.1..
    /**
     * PlayerSpawnChangeEvent と PlayerSetSpawnEvent。{@code setRespawnPosition} の頭。
     * 位置や通知が差し替えられていたら、その値で自分を呼び直して false(引数は final)。
     *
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

// PlayerEvents.setSpawn @1.21.9..1.21.11
    /**
     * PlayerSpawnChangeEvent と PlayerSetSpawnEvent。{@code setRespawnPosition} の頭。
     * 位置や通知が差し替えられていたら、その値で自分を呼び直して false(引数は final)。
     *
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
                            CraftLocation.toBlockPosition(event.getLocation()), event.getLocation().getYaw(), event.getLocation().getPitch()),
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

// PlayerEvents.setSpawn @1.21.5..1.21.8
    /**
     * PlayerSpawnChangeEvent と PlayerSetSpawnEvent。{@code setRespawnPosition} の頭。
     * 位置や通知が差し替えられていたら、その値で自分を呼び直して false(引数は final)。
     *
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
            location = CraftLocation.toBukkit(config.pos(), player.level().getServer().getLevel(config.dimension()));
            location.setYaw(config.angle());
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
                    ((org.bukkit.craftbukkit.CraftWorld) event.getLocation().getWorld()).getHandle().dimension(),
                    CraftLocation.toBlockPosition(event.getLocation()), event.getLocation().getYaw(), event.isForced());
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

// PlayerEvents.setSpawn @1.19.4..1.21.1
    /**
     * PlayerSpawnChangeEvent と PlayerSetSpawnEvent。vanilla の
     * {@code setRespawnPosition(dimension, pos, angle, forced, sendMessage)} の先頭。
     *
     * <p>Paper はこの 5 引数のメソッドを理由付きのメソッドへ向け替えて、そちらで発火から書き込みまで行う。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     *
     * <p>リスポーンで作り直している途中の ServerPlayer(まだプレイヤーの一覧に無い)では発火しない。
     * Paper はその呼び出しを消している(「just copies old location into reused entity」)。
     * 発火すると、その ServerPlayer にまだ付け替わっていない CraftPlayer が新しく作られる。
     *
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

// PlayerEvents.setSpawn @1.21.3..1.21.4
    /**
     * PlayerSpawnChangeEvent と PlayerSetSpawnEvent。vanilla の
     * {@code setRespawnPosition(dimension, pos, angle, forced, sendMessage)} の先頭。
     *
     * <p>Paper はこの 5 引数のメソッドを理由付きのメソッドへ向け替えて、そちらで発火から書き込みまで行う。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     *
     * <p>リスポーンで作り直している途中の ServerPlayer(まだプレイヤーの一覧に無い)では発火しない。
     * 発火すると、その ServerPlayer にまだ付け替わっていない CraftPlayer が新しく作られる。
     *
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

// PlayerEvents.setSpawn @1.17.1..1.19.3
    /**
     * PlayerSetSpawnEvent。vanilla の
     * {@code setRespawnPosition(dimension, pos, angle, forced, sendMessage)} の先頭。
     *
     * <p>Paper はこの 5 引数のメソッドを理由付きのメソッドへ向け替えて、そちらで発火から書き込みまで行う。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     *
     * <p>リスポーンで作り直している途中の ServerPlayer(まだプレイヤーの一覧に無い)では発火しない。
     * Paper はそこで理由 PLAYER_RESPAWN で出すが、Paper は同じ ServerPlayer を使い回している。
     * 発火すると、その ServerPlayer にまだ付け替わっていない CraftPlayer が新しく作られる。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean setSpawn(final ServerPlayer player, final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                                   final BlockPos pos, final float angle, final boolean forced, final boolean sendMessage) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerSetSpawnEvent.getHandlerList())) {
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
// @..1.17
    // 1.17.1 の PlayerSetSpawnEvent(スポーン地点を決める前)は Paper の API に無い
// @end

// @..1.21.1

// @end
    // ------------------------------------------------------------ ブロックを壊す

// PlayerEvents.blockDamage @1.21.5..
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

// PlayerEvents.blockDamage @1.21.3..1.21.4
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

        return CraftEventFactory.callBlockDamageEvent(player, pos, direction, player.getInventory().getSelected(), instaBreak);
    }

// PlayerEvents.blockDamageAbort @1.21.5..
    /** BlockDamageAbortEvent。壊すのをやめたとき。 */
    public static void blockDamageAbort(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockDamageAbortEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callBlockDamageAbortEvent(player, pos, player.getInventory().getSelectedItem());
    }

// PlayerEvents.blockDamageAbort @1.21.3..1.21.4
    /** BlockDamageAbortEvent。壊すのをやめたとき。 */
    public static void blockDamageAbort(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockDamageAbortEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callBlockDamageAbortEvent(player, pos, player.getInventory().getSelected());
    }
// @..1.21.1


// @end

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

// PlayerEvents.eatFood @1.21.3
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

// PlayerEvents.eatFood @1.21.4..
    /**
     * FoodLevelChangeEvent(食べ物を食べ終えたとき)。vanilla が満腹度を足す直前。
     * 値が差し替えられていたら、その差と元の saturation でここで足して false。
     *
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

// PlayerEvents.eatFood @1.20.5..1.21.1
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

// PlayerEvents.eatFood @1.14.2..1.19.4
    /**
     * FoodLevelChangeEvent(食べ物を食べ終えたとき)。vanilla が満腹度を足す直前。
     * 値が差し替えられていたら、その差と元の saturation でここで足して false。
     *
     *
     * <p>FoodProperties は登録があるときだけここで引く。差し込み側で局所変数に受けていたときは、
     * 登録が無くても {@code getFoodProperties()} が 1 回増えていた。食べ物でなければ vanilla の行へ通す。
     */
    public static boolean eatFood(final net.minecraft.world.entity.player.Player player, final ItemStack stack) {
        if (!listening(org.bukkit.event.entity.FoodLevelChangeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.food.FoodProperties properties = stack.getItem().getFoodProperties();

        if (properties == null) {
            return true;
        }

        final int old = player.getFoodData().getFoodLevel();
        final org.bukkit.event.entity.FoodLevelChangeEvent event = CraftEventFactory.callFoodLevelChangeEvent(
                player, properties.getNutrition() + old, stack);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getFoodLevel() == properties.getNutrition() + old) {
            return true;
        }

        player.getFoodData().eat(event.getFoodLevel() - old, properties.getSaturationModifier());

        return false;
    }

// PlayerEvents.eatFood @1.20..1.20.4
    /**
     * FoodLevelChangeEvent(食べ物を食べ終えたとき)。vanilla が満腹度を足す直前。
     * 値が差し替えられていたら、その差と元の saturation でここで足して false。
     *
     *
     * <p>FoodProperties は登録があるときだけここで引く。食べ物でなければ vanilla の行へ通す。
     * 1.20.4 の FoodProperties は Item から取り(データ部品は 1.20.5 から)、足すのは
     * public の {@code eat(int, float)}(1.19.4 と同じ形)。
     */
    public static boolean eatFood(final net.minecraft.world.entity.player.Player player, final ItemStack stack) {
        if (!listening(org.bukkit.event.entity.FoodLevelChangeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.food.FoodProperties properties = stack.getItem().getFoodProperties();

        if (properties == null) {
            return true;
        }

        final int old = player.getFoodData().getFoodLevel();
        final org.bukkit.event.entity.FoodLevelChangeEvent event = CraftEventFactory.callFoodLevelChangeEvent(
                player, properties.getNutrition() + old, stack);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getFoodLevel() == properties.getNutrition() + old) {
            return true;
        }

        player.getFoodData().eat(event.getFoodLevel() - old, properties.getSaturationModifier());

        return false;
    }

// PlayerEvents.eatFood @..1.14.1
    /**
     * FoodLevelChangeEvent(食べ物を食べ終えたとき)。vanilla が満腹度を足す直前。
     * 値が差し替えられていたら、その差と元の saturation でここで足して false。
     *
     *
     * <p>FoodProperties は登録があるときだけここで引く。差し込み側で局所変数に受けていたときは、
     * 登録が無くても {@code getFoodProperties()} が 1 回増えていた。食べ物でなければ vanilla の行へ通す。
     */
    public static boolean eatFood(final net.minecraft.world.entity.player.Player player, final ItemStack stack) {
        if (!listening(org.bukkit.event.entity.FoodLevelChangeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.food.FoodProperties properties = stack.getItem().getFoodProperties();

        if (properties == null) {
            return true;
        }

        final int old = player.getFoodData().getFoodLevel();
        // 1.14.1 の FoodLevelChangeEvent は食べた物を取らない(1.14.2 から)
        final org.bukkit.event.entity.FoodLevelChangeEvent event = CraftEventFactory.callFoodLevelChangeEvent(
                player, properties.getNutrition() + old);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getFoodLevel() == properties.getNutrition() + old) {
            return true;
        }

        player.getFoodData().eat(event.getFoodLevel() - old, properties.getSaturationModifier());

        return false;
    }

// PlayerEvents.shieldAttacker @1.20.4..
    private static LivingEntity shieldAttacker;

// PlayerEvents.shieldAttacker @1.20.4..
    /** 盾を無効にする攻撃者を置く({@code Player.blockUsingItem} から)。 */
    public static void shieldAttacker(final LivingEntity attacker) {
        if (!listening(io.papermc.paper.event.player.PlayerShieldDisableEvent.getHandlerList())) {
            return;
        }

        shieldAttacker = attacker;
    }

// PlayerEvents.shieldDisableGoesOn @1.21.3..
    private static boolean shieldDisableGoesOn;

// PlayerEvents.shieldDisable @1.21.3..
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

// PlayerEvents.shieldDisableGoesOn @1.21.3..
    /** {@link #shieldDisable} が false を返したとき、盾を下ろす処理を続けるか。取り消しなら false。 */
    public static boolean shieldDisableGoesOn() {
        return shieldDisableGoesOn;
    }

// PlayerEvents.lungePower @26.3..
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

// PlayerEvents.lungePower @26.1.2..26.2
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
                living.getBukkitLivingEntity(), level);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getLungePower() == level) {
            return true;
        }

        enchantment.shifuLunge(serverLevel, event.getLungePower(), item, user);

        return false;
    }
// @..1.19.4,1.20.2..1.21.11

// @1.21.3..1.21.11
    // EntityLungeEvent は 26.x で入った Paper のイベントで、API には無い。
// @end

// PlayerEvents.enchantIgnite @1.21.3..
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
// @..1.19.4
    // PlayerShieldDisableEvent は Paper API に無い
// @..1.19.4,1.20.2..1.21.1

// @..1.19.4,1.20.4..1.21.1
    // EntityLungeEvent は 26.x で入った Paper のイベントで、API には無い。
// @1.20.2
    // PlayerShieldDisableEvent は 1.20.2 の Paper API に無い
// @1.20..1.20.2


// @1.20.2
    // EntityLungeEvent は 26.x で入った Paper のイベントで、1.20.2 の API には無い。
// @1.20..1.20.1
    // PlayerShieldDisableEvent は Paper API に無い


    // EntityLungeEvent は 26.x で入った Paper のイベントで、API には無い。
// @..1.21.1

// @end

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

// PlayerEvents.worldSave @..1.21.1
    /** WorldSaveEvent。保存の頭。 */
    public static void worldSave(final ServerLevel level) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
    }

// PlayerEvents.worldSave @1.14.2..1.14.3
    /**
     * WorldSaveEvent。保存を止める if の中の頭で、flush のときだけ出す(Paper の ServerLevel.save と同じ条件)。
     * Paper の条件のうち自動保存(serverAutoSave)の分は {@link #worldSaveAuto} が出す。
     * 呼ぶ所は patches/events/generated/net-minecraft-server-level-ServerLevel-world.rules。
     */
    public static void worldSave(final ServerLevel level, final boolean flush) {
        if (flush) {
            worldSave(level);
        }
    }

// PlayerEvents.worldSave @1.14.4..1.16.4
    /**
     * WorldSaveEvent。保存を止める if の中の頭で、flush のときだけ出す(Paper の ServerLevel.save と同じ条件)。
     * 呼ぶ所は patches/events/generated/net-minecraft-server-level-ServerLevel-world.rules。
     */
    public static void worldSave(final ServerLevel level, final boolean flush) {
        if (flush) {
            worldSave(level);
        }
    }

// PlayerEvents.worldSaveAuto @1.19..1.21.1
    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めている世界(save-off)に出す。
     * Paper の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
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

// PlayerEvents.worldSaveAuto @1.16.5..1.18.2
    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めている世界(save-off)に出す。
     * Paper の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
     * 0 以下のときは、Paper も出さないので出さない。
     * 呼ぶ所と読んだ位置は patches/events/generated/net-minecraft-server-MinecraftServer-worldsave.rules。
     */
    public static void worldSaveAuto(final MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList()) || server.autosavePeriod <= 0) {
            return;
        }

        for (final ServerLevel level : server.getAllLevels()) {
            if (level.paperConfig.autoSavePeriod > 0 && level.noSave) {
                new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
            }
        }
    }

// PlayerEvents.worldSaveAuto @1.14.4..1.16.4
    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、全部の世界に出す。
     * Paper の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
     * 0 以下のときは、Paper も出さないので出さない。
     * 呼ぶ所と読んだ位置は patches/events/generated/net-minecraft-server-MinecraftServer-worldsave.rules。
     */
    public static void worldSaveAuto(final MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList()) || server.autosavePeriod <= 0) {
            return;
        }

        for (final ServerLevel level : server.getAllLevels()) {
            if (level.paperConfig.autoSavePeriod > 0) {
                new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
            }
        }
    }

// PlayerEvents.worldSaveAuto @1.14.2..1.14.3
    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めていない世界に出す。
     * Paper の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
     * 0 以下のときは、Paper も出さないので出さない。
     * 呼ぶ所と読んだ位置は patches/events/generated/net-minecraft-server-MinecraftServer-worldsave.rules。
     */
    public static void worldSaveAuto(final MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList()) || server.autosavePeriod <= 0) {
            return;
        }

        for (final ServerLevel level : server.getAllLevels()) {
            if (level.paperConfig.autoSavePeriod > 0 && !level.noSave) {
                new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
            }
        }
    }

// PlayerEvents.worldSaveAuto @26.4.1..
    /**
     * WorldSaveEvent。vanilla の自動保存が世界を保存する前に、保存を止めている世界(save-off)に出す。
     * Paper の自動保存に合わせる。世界ごとの auto-save-interval が 0 以下の世界と、bukkit.yml の autosave が
     * 0 以下のときは、Paper も出さないので出さない。
     * 呼ぶ所と読んだ位置は patches/events/generated/net-minecraft-server-MinecraftServer-worldsave.rules。
     */
    public static void worldSaveAuto(final MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldSaveEvent.getHandlerList()) || server.autosavePeriod <= 0) {
            return;
        }

        for (final ServerLevel level : server.getAllLevels()) {
            if (level.paperConfig().chunks.autoSaveInterval > 0 && (net.minecraft.SharedConstants.DEBUG_DONT_SAVE_WORLD || level.noSave)) {
                new org.bukkit.event.world.WorldSaveEvent(level.getWorld()).callEvent();
            }
        }
    }

// PlayerEvents.spawnBefore @1.16.1..1.21.1
    /** SpawnChangeEvent の前。登録が無ければ控えない。 */
    public static org.bukkit.Location spawnBefore(final ServerLevel level) {
        return listening(org.bukkit.event.world.SpawnChangeEvent.getHandlerList())
                ? level.getWorld().getSpawnLocation()
                : null;
    }

// PlayerEvents.spawnChanged @1.16.1..1.21.1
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

// PlayerEvents.mapInitialize @1.20.5..1.21.1
    /**
     * MapInitializeEvent。{@code setMapData} で置く前。
     * 1.20.6 の {@code MapItemSavedData.mapView} はフィールドの初期化子で作られるので、ここでは作らない。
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

// PlayerEvents.mapInitialize @1.17..1.19.4
    /**
     * MapInitializeEvent。{@code setMapData} で置く前。
     * 1.19.4 の {@code MapItemSavedData.mapView} はフィールドの初期化子で作られるので、ここでは作らない。
     */
    public static void mapInitialize(final String id,
                                     final net.minecraft.world.level.saveddata.maps.MapItemSavedData data) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())
                || !initializedMaps.add(id)) {
            return;
        }

        data.id = id;
        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }

// PlayerEvents.mapInitialize @1.20..1.20.4
    /**
     * MapInitializeEvent。{@code setMapData} で置く前。
     * 1.20.4 の {@code MapItemSavedData.mapView} はフィールドの初期化子で作られるので、ここでは作らない。
     * 1.20.4 の地図のキーは MapId ではなく String。
     */
    public static void mapInitialize(final String id,
                                     final net.minecraft.world.level.saveddata.maps.MapItemSavedData data) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())
                || !initializedMaps.add(id)) {
            return;
        }

        data.id = id;
        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }

// PlayerEvents.mapInitialize @..1.16.5
    /**
     * MapInitializeEvent。{@code setMapData} で置く前。
     * 1.19.4 の {@code MapItemSavedData.mapView} はフィールドの初期化子で作られるので、ここでは作らない。
     */
    public static void mapInitialize(final String id,
                                     final net.minecraft.world.level.saveddata.maps.MapItemSavedData data) {
        if (!listening(org.bukkit.event.server.MapInitializeEvent.getHandlerList())
                || !initializedMaps.add(id)) {
            return;
        }

        // 1.16.5 の地図は自分の id を持つ(SavedData のコンストラクタ)。1.17.1 はここでフィールドに入れていた
        new org.bukkit.event.server.MapInitializeEvent(data.mapView).callEvent();
    }


// PlayerEvents.blockDamage @1.20.1..1.21.1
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

// PlayerEvents.blockDamage @1.18.1..1.19.4
    /**
     * BlockDamageEvent。壊し始めの判定が済んだあと。
     *
     * <p>1.19.4 の {@code callBlockDamageEvent} は面を取らないので、{@code face} は渡していない。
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
                player, pos, player.getInventory().getSelected(), insta);
    }


// PlayerEvents.blockDamage @1.20
    /**
     * BlockDamageEvent。壊し始めの判定が済んだあと。
     *
     * <p>1.20 の {@code callBlockDamageEvent} は面を取らないので、{@code face} は渡していない。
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
                player, pos, player.getInventory().getSelected(), insta);
    }

// PlayerEvents.blockDamage @1.17..1.17.1
    /**
     * BlockDamageEvent。壊し始めの判定が済んだあと。
     *
     * <p>1.19.4 の {@code callBlockDamageEvent} は面を取らないので、{@code face} は渡していない。
     *
     * @return 壊し始めてよいか。即時破壊にされたら vanilla の insta mine へ回す
     */
    public static org.bukkit.event.block.BlockDamageEvent blockDamage(
            final ServerPlayer player, final net.minecraft.core.BlockPos pos,
            final net.minecraft.core.Direction face, final boolean insta) {
        if (!listening(org.bukkit.event.block.BlockDamageEvent.getHandlerList())) {
            return null;
        }

        // 1.17.1 の callBlockDamageEvent は位置を x, y, z で取る
        return org.bukkit.craftbukkit.event.CraftEventFactory.callBlockDamageEvent(
                player, pos.getX(), pos.getY(), pos.getZ(), player.getInventory().getSelected(), insta);
    }

// PlayerEvents.blockDamage @1.18
    /**
     * BlockDamageEvent。壊し始めの判定が済んだあと。
     *
     * <p>1.19.4 の {@code callBlockDamageEvent} は面を取らないので、{@code face} は渡していない。
     *
     * @return 壊し始めてよいか。即時破壊にされたら vanilla の insta mine へ回す
     */
    public static org.bukkit.event.block.BlockDamageEvent blockDamage(
            final ServerPlayer player, final net.minecraft.core.BlockPos pos,
            final net.minecraft.core.Direction face, final boolean insta) {
        if (!listening(org.bukkit.event.block.BlockDamageEvent.getHandlerList())) {
            return null;
        }

        // 1.18 の callBlockDamageEvent は座標を 3 つの int で取る
        return org.bukkit.craftbukkit.event.CraftEventFactory.callBlockDamageEvent(
                player, pos.getX(), pos.getY(), pos.getZ(), player.getInventory().getSelected(), insta);
    }

// PlayerEvents.blockDamage @..1.16.5
    /**
     * BlockDamageEvent。壊し始めの判定が済んだあと。
     *
     * <p>1.19.4 の {@code callBlockDamageEvent} は面を取らないので、{@code face} は渡していない。
     *
     * @return 壊し始めてよいか。即時破壊にされたら vanilla の insta mine へ回す
     */
    public static org.bukkit.event.block.BlockDamageEvent blockDamage(
            final ServerPlayer player, final net.minecraft.core.BlockPos pos,
            final net.minecraft.core.Direction face, final boolean insta) {
        if (!listening(org.bukkit.event.block.BlockDamageEvent.getHandlerList())) {
            return null;
        }

        // 1.17.1 の callBlockDamageEvent は位置を x, y, z で取る
        return org.bukkit.craftbukkit.event.CraftEventFactory.callBlockDamageEvent(
                player, pos.getX(), pos.getY(), pos.getZ(), player.inventory.getSelected(), insta);
    }

// PlayerEvents.blockDamageAbort @1.18.1..1.21.1
    /** BlockDamageAbortEvent。壊すのをやめたとき。 */
    public static void blockDamageAbort(final ServerPlayer player, final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockDamageAbortEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callBlockDamageAbortEvent(
                player, pos, player.getInventory().getSelected());
    }


// PlayerEvents.bedLeave @1.20..1.21.1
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

// PlayerEvents.clientOptions @1.21..1.21.1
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

// PlayerEvents.clientOptions @1.20.2..1.20.6
    /**
     * PlayerChangedMainHandEvent と PlayerLocaleChangeEvent(Bukkit と Paper の両方)。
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

        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), oldLanguage, options.language()).callEvent();
        }
    }
// @1.14.4..1.17.1

    // BlockDamageAbortEvent は Paper API に無い
// @end


// PlayerEvents.bedLeave @1.15..1.19.4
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
                .<org.bukkit.block.Block>map(pos -> org.bukkit.craftbukkit.block.CraftBlock.at(player.level, pos))
                .orElseGet(() -> player.getBukkitEntity().getLocation().getBlock());

        return new org.bukkit.event.player.PlayerBedLeaveEvent(
                player.getBukkitEntity(), bed, true).callEvent();
    }

// PlayerEvents.clientOptions @1.18..1.20.1
    /**
     * PlayerChangedMainHandEvent と PlayerLocaleChangeEvent(Bukkit と Paper の両方)。
     * {@code updateOptions} が値を書き換える前。
     *
     */
    public static void clientOptions(final ServerPlayer player, final String oldLanguage,
                                     final net.minecraft.network.protocol.game.ServerboundClientInformationPacket options) {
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

        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), oldLanguage, options.language()).callEvent();
        }
    }

// PlayerEvents.clientOptions @1.17..1.17.1
    /**
     * PlayerChangedMainHandEvent と PlayerLocaleChangeEvent(Bukkit と Paper の両方)。
     * {@code updateOptions} が値を書き換える前。
     *
     */
    public static void clientOptions(final ServerPlayer player, final String oldLanguage,
                                     final net.minecraft.network.protocol.game.ServerboundClientInformationPacket options) {
        if (ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent(player.getBukkitEntity(),
                    options.getLanguage(), options.getViewDistance(),
                    com.destroystokyo.paper.ClientOption.ChatVisibility.valueOf(options.getChatVisibility().name()),
                    options.getChatColors(),
                    new com.destroystokyo.paper.PaperSkinParts(options.getModelCustomisation()),
                    options.getMainHand() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (player.getMainArm() != options.getMainHand()
                && ShifuEvents.listening(org.bukkit.event.player.PlayerChangedMainHandEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedMainHandEvent(player.getBukkitEntity(),
                    player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (oldLanguage != null && oldLanguage.equals(options.getLanguage())) {
            return;
        }

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), options.getLanguage()).callEvent();
        }

        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), oldLanguage, options.getLanguage()).callEvent();
        }
    }

// PlayerEvents.clientOptions @1.16.1..1.16.5
    /**
     * PlayerChangedMainHandEvent と PlayerLocaleChangeEvent(Bukkit と Paper の両方)。
     * {@code updateOptions} が値を書き換える前。
     *
     */
    public static void clientOptions(final ServerPlayer player, final String oldLanguage,
                                     final net.minecraft.network.protocol.game.ServerboundClientInformationPacket options) {
        if (ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent(player.getBukkitEntity(),
                    options.language, options.viewDistance,
                    com.destroystokyo.paper.ClientOption.ChatVisibility.valueOf(options.getChatVisibility().name()),
                    options.getChatColors(),
                    new com.destroystokyo.paper.PaperSkinParts(options.getModelCustomisation()),
                    options.getMainHand() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (player.getMainArm() != options.getMainHand()
                && ShifuEvents.listening(org.bukkit.event.player.PlayerChangedMainHandEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedMainHandEvent(player.getBukkitEntity(),
                    player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (oldLanguage != null && oldLanguage.equals(options.language)) {
            return;
        }

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), options.language).callEvent();
        }

        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), oldLanguage, options.language).callEvent();
        }
    }

// PlayerEvents.clientOptions @1.15.2
    /**
     * PlayerChangedMainHandEvent と PlayerLocaleChangeEvent(Bukkit と Paper の両方)。
     * {@code updateOptions} が値を書き換える前。
     *
     */
    public static void clientOptions(final ServerPlayer player, final String oldLanguage,
                                     final net.minecraft.network.protocol.game.ServerboundClientInformationPacket options) {
        if (ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent(player.getBukkitEntity(),
                    options.getLanguage(), options.viewDistance,
                    com.destroystokyo.paper.ClientOption.ChatVisibility.valueOf(options.getChatVisibility().name()),
                    options.getChatColors(),
                    new com.destroystokyo.paper.PaperSkinParts(options.getModelCustomisation()),
                    options.getMainHand() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (player.getMainArm() != options.getMainHand()
                && ShifuEvents.listening(org.bukkit.event.player.PlayerChangedMainHandEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedMainHandEvent(player.getBukkitEntity(),
                    player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (oldLanguage != null && oldLanguage.equals(options.getLanguage())) {
            return;
        }

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), options.getLanguage()).callEvent();
        }

        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), oldLanguage, options.getLanguage()).callEvent();
        }
    }

// PlayerEvents.bedLeave @..1.14.3
    /**
     * PlayerBedLeaveEvent。ベッドから出る直前。1.14.4 のイベントは取り消せない。
     *
     * @return ベッドを湧く位置にするか(登録が無ければ渡した setSpawn のまま)
     */
    public static boolean bedLeave(final ServerPlayer player, final boolean setSpawn) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerBedLeaveEvent.getHandlerList())) {
            return setSpawn;
        }

        final org.bukkit.block.Block bed = player.getSleepingPos()
                .<org.bukkit.block.Block>map(pos -> org.bukkit.craftbukkit.block.CraftBlock.at(player.level, pos))
                .orElseGet(() -> player.getBukkitEntity().getLocation().getBlock());

        final org.bukkit.event.player.PlayerBedLeaveEvent event =
                new org.bukkit.event.player.PlayerBedLeaveEvent(player.getBukkitEntity(), bed, setSpawn);
        event.callEvent();

        return event.shouldSetSpawnLocation();
    }


// PlayerEvents.bedLeave @1.14.4
    /**
     * PlayerBedLeaveEvent。ベッドから出る直前。1.14.4 のイベントは取り消せない。
     *
     * @return ベッドを湧く位置にするか(登録が無ければ渡した setSpawn のまま)
     */
    public static boolean bedLeave(final ServerPlayer player, final boolean setSpawn) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerBedLeaveEvent.getHandlerList())) {
            return setSpawn;
        }

        final org.bukkit.block.Block bed = player.getSleepingPos()
                .<org.bukkit.block.Block>map(pos -> org.bukkit.craftbukkit.block.CraftBlock.at(player.level, pos))
                .orElseGet(() -> player.getBukkitEntity().getLocation().getBlock());

        final org.bukkit.event.player.PlayerBedLeaveEvent event =
                new org.bukkit.event.player.PlayerBedLeaveEvent(player.getBukkitEntity(), bed, setSpawn);
        event.callEvent();

        return event.shouldSetSpawnLocation();
    }

// PlayerEvents.clientOptions @..1.15.1
    /**
     * PlayerChangedMainHandEvent と PlayerLocaleChangeEvent(Bukkit と Paper の両方)。
     * {@code updateOptions} が値を書き換える前。
     *
     */
    public static void clientOptions(final ServerPlayer player, final String oldLanguage,
                                     final net.minecraft.network.protocol.game.ServerboundClientInformationPacket options) {
        // PlayerClientOptionsChangeEvent は Paper-API に無い

        if (player.getMainArm() != options.getMainHand()
                && ShifuEvents.listening(org.bukkit.event.player.PlayerChangedMainHandEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedMainHandEvent(player.getBukkitEntity(),
                    player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                            ? org.bukkit.inventory.MainHand.LEFT : org.bukkit.inventory.MainHand.RIGHT).callEvent();
        }

        if (oldLanguage != null && oldLanguage.equals(options.getLanguage())) {
            return;
        }

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), options.getLanguage()).callEvent();
        }

        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent.getHandlerList())) {
            new com.destroystokyo.paper.event.player.PlayerLocaleChangeEvent(
                    player.getBukkitEntity(), oldLanguage, options.getLanguage()).callEvent();
        }
    }

// PlayerEvents.spectateChange @..1.21.1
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


// PlayerEvents.armSwing @1.19.2..1.21.1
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


// PlayerEvents.armSwing @1.16.5,1.17.1..1.19.1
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
                ShifuEvents.hand(hand)).callEvent();
    }


// PlayerEvents.armSwing @..1.16.4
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

        return new org.bukkit.event.player.PlayerAnimationEvent(player.getBukkitEntity()).callEvent();
    }


// PlayerEvents.armSwing @1.17
    /**
     * PlayerAnimationEvent。腕を振る直前。1.17 の Paper-API に PlayerArmSwingEvent は無く、Paper 1.17 は
     * 手を取らない PlayerAnimationEvent を出す(読んだ位置: Paper-Server HEAD
     * src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:2227)。
     *
     * <p>CraftBukkit はここで視線の先を引いて「空振り」を落としているが、
     * それは vanilla に無い判定なので入れていない。
     */
    public static boolean armSwing(final ServerPlayer player, final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerAnimationEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.player.PlayerAnimationEvent(player.getBukkitEntity()).callEvent();
    }

// PlayerEvents.swapHandItems @..1.21.1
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

// PlayerEvents.swapHandItemsApply @..1.21.1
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


// PlayerEvents.harvestBlock @1.19.2..1.21.1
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


// PlayerEvents.harvestBlock @1.19..1.19.1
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
                level, pos, player, drops).isCancelled(); // 1.19.1 は手を取らない
    }


// PlayerEvents.harvestBlock @1.16.1..1.18.2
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

        // 1.18.2 の callPlayerHarvestBlockEvent は手を取らない
        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerHarvestBlockEvent(
                level, pos, player, drops).isCancelled();
    }

// PlayerEvents.shearBlock @1.19.2..1.21.1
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

// PlayerEvents.shearBlock @1.16.4..1.19.1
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
                ShifuEvents.hand(hand), drops).callEvent();
    }

// PlayerEvents.bucketEntity @1.19.2..1.21.1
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

// PlayerEvents.bucketEntity @1.19..1.19.1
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
                entity, player, bucket, filled).isCancelled(); // 1.19.1 は手を取らない
    }

// PlayerEvents.bucketEntity @1.17..1.18.2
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

        // 1.18.2 の callPlayerFishBucketEvent は手を取らない
        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerFishBucketEvent(
                entity, player, bucket, filled).isCancelled();
    }

// PlayerEvents.bucketEntity @1.16.5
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

        // 1.18.2 の callPlayerFishBucketEvent は手を取らない
        return !(entity instanceof net.minecraft.world.entity.animal.AbstractFish fish)
                || !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerFishBucketEvent(
                        fish, player, bucket, filled).isCancelled();
    }


// PlayerEvents.itemCooldown @1.20.4..1.21.1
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

// PlayerEvents.itemCooldown @1.16.4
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
                        org.bukkit.craftbukkit.util.CraftMagicNumbers.getMaterial(item), duration);

        return event.callEvent() ? event.getCooldown() : null;
    }


// PlayerEvents.itemCooldown @1.16.5..1.20.2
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
                        org.bukkit.craftbukkit.util.CraftMagicNumbers.getMaterial(item), duration);

        return event.callEvent() ? event.getCooldown() : null;
    }

// PlayerEvents.nameEntity @1.16.5..1.21.1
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

// PlayerEvents.elytraBoost @1.20.4..1.21.1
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

// PlayerEvents.elytraBoost @1.20..1.20.2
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
                (org.bukkit.entity.Firework) firework.getBukkitEntity()).callEvent(); // 1.20.2 のコンストラクタは手を取らない
    }



// PlayerEvents.elytraBoost @..1.15.2
    /**
     * PlayerElytraBoostEvent。エリトラ中に花火を使う直前。
     *
     * <p>1.19.4 のコンストラクタは手を取らないので、{@code hand} は渡していない。
     */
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
                (org.bukkit.entity.Firework) firework.getBukkitEntity()).callEvent();
    }

// PlayerEvents.elytraBoost @1.16.1..1.19.4
    /**
     * PlayerElytraBoostEvent。エリトラ中に花火を使う直前。
     *
     * <p>1.19.4 のコンストラクタは手を取らないので、{@code hand} は渡していない。
     */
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
                (org.bukkit.entity.Firework) firework.getBukkitEntity()).callEvent();
    }

// PlayerEvents.stopUsingItem @1.18.2..1.21.1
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
// @..1.17.1

    // PlayerStopUsingItemEvent は Paper API に無い
// @end


// PlayerEvents.armedBedLevel @1.16.5..1.18.2
    /** {@link #bedFailEnter(net.minecraft.world.entity.player.Player, net.minecraft.world.entity.player.Player.BedSleepingProblem)} が読む控え。 */
    private static net.minecraft.world.level.Level armedBedLevel;
// PlayerEvents.armedBedPos @1.16.5..1.18.2
    private static BlockPos armedBedPos;

// PlayerEvents.armBedPos @1.16.5..1.18.2
    /**
     * 寝る位置を控える。{@code BedBlock.use} の {@code startSleepInBed(pos).ifLeft(reason -> ...)} の
     * ラムダは vanilla では player と reason しか捕まえない。ラムダの中で world や pos を使うと
     * 合成メソッドの引数が増え、Fabric API(fabric-entity-events-v1 の BedBlockMixin)がそのラムダに
     * @Inject する記述子と合わなくなる。局所変数を足しても LVT が変わるので、文 1 つで控える。
     */
    public static void armBedPos(final net.minecraft.world.level.Level level, final BlockPos pos) {
        armedBedLevel = level;
        armedBedPos = pos;
    }

// PlayerEvents.bedFailEnter @1.16.5..1.18.2
    /** ラムダの中から。捕まえるのは vanilla と同じ player と reason だけ。 */
    public static boolean bedFailEnter(final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.entity.player.Player.BedSleepingProblem reason) {
        final net.minecraft.world.level.Level level = armedBedLevel;
        final BlockPos pos = armedBedPos;
        armedBedLevel = null;
        armedBedPos = null;

        if (level == null || pos == null) {
            return true;
        }

        return bedFailEnter(player, reason, level, pos);
    }

// PlayerEvents.bedFailEnter @1.16.5..1.18.2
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


// PlayerEvents.bedFailEnter @1.19..1.21.1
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


// PlayerEvents.resourcePackStatus @1.20.4..1.21.1
    /** PlayerResourcePackStatusEvent。リソースパックの結果を受け取った直後。状態は登録が無くても控える(getResourcePackStatus が読む)。 */
    public static void resourcePackStatus(final ServerPlayer player, final java.util.UUID id, final int action) {
        final org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status =
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action];
        player.getBukkitEntity().resourcePackStatus = status;

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(), id,
                status).callEvent();
    }



// PlayerEvents.resourcePackStatus @..1.15.2
    /**
     * PlayerResourcePackStatusEvent。リソースパックの結果を受け取った直後。
     * 状態は登録が無くても控える(getResourcePackStatus が読む)。
     *
     * <p>1.19.4 のコンストラクタはパックの id を取らない。受け側も 1.19.4 に
     * {@code ServerCommonPacketListenerImpl} が無いので、{@code ServerPlayer} で受ける。
     */
    public static void resourcePackStatus(final ServerPlayer player, final int action) {
        final org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status =
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action];
        player.getBukkitEntity().setResourcePackStatus(status);

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(),
                status).callEvent();
    }


// PlayerEvents.resourcePackStatus @1.16.1..1.19.4
    /**
     * PlayerResourcePackStatusEvent。リソースパックの結果を受け取った直後。
     * 状態は登録が無くても控える(getResourcePackStatus が読む)。
     *
     * <p>1.19.4 のコンストラクタはパックの id を取らない。受け側も 1.19.4 に
     * {@code ServerCommonPacketListenerImpl} が無いので、{@code ServerPlayer} で受ける。
     */
    public static void resourcePackStatus(final ServerPlayer player, final int action) {
        final org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status =
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action];
        player.getBukkitEntity().setResourcePackStatus(status);

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(),
                status).callEvent();
    }


// PlayerEvents.resourcePackStatus @1.20..1.20.1
    /**
     * PlayerResourcePackStatusEvent。リソースパックの結果を受け取った直後。
     * 状態は登録が無くても控える(getResourcePackStatus が読む)。
     *
     * <p>1.20.1 の packet はパックの id を持たない(1.20.3 から)。受け側も 1.20.1 に
     * {@code ServerCommonPacketListenerImpl} が無いので、{@code ServerPlayer} で受ける。
     */
    public static void resourcePackStatus(final ServerPlayer player, final int action) {
        final org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status =
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action];
        player.getBukkitEntity().setResourcePackStatus(status);

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(),
                status).callEvent();
    }


// PlayerEvents.resourcePackStatus @1.20.2
    /** PlayerResourcePackStatusEvent。リソースパックの結果を受け取った直後。状態は登録が無くても控える(getResourcePackStatus が読む)。 */
    public static void resourcePackStatus(final ServerPlayer player, final int action) {
        final org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status =
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action];
        player.getBukkitEntity().setResourcePackStatus(status);

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        // 1.20.2 のコンストラクタはパックの id を取らない(1 つのパックだけを扱う。複数は 1.20.3 から)
        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(),
                status).callEvent();
    }

// PlayerEvents.advancementCriterion @1.20.2..1.21.1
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

// PlayerEvents.advancementCriterion @..1.19.4
    /** PlayerAdvancementCriterionGrantEvent。進捗の条件が 1 つ埋まった直後。 */
    public static boolean advancementCriterion(final ServerPlayer player,
                                               final net.minecraft.advancements.Advancement advancement,
                                               final String criterionName) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent(
                player.getBukkitEntity(), advancement.bukkit, criterionName).callEvent();
    }

// PlayerEvents.advancementCriterion @1.20..1.20.1
    /** PlayerAdvancementCriterionGrantEvent。進捗の条件が 1 つ埋まった直後。 */
    public static boolean advancementCriterion(final ServerPlayer player,
                                               final net.minecraft.advancements.Advancement advancement,
                                               final String criterionName) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent.getHandlerList())) {
            return true;
        }

        // 1.20.1 の Advancement は CraftBukkit の bukkit のフィールドを持つ(AdvancementHolder.toBukkit は 1.20.2 から)
        return new com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent(
                player.getBukkitEntity(), advancement.bukkit, criterionName).callEvent();
    }

// PlayerEvents.inventorySlotChange @1.19.2..1.21.1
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


// PlayerEvents.prePlayerAttack @1.19.2..1.21.1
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
// @..1.19.1

// @1.17..1.19.1
    // PlayerInventorySlotChangeEvent は Paper API に無い
// @..1.16.5
    // PlayerInventorySlotChangeEvent は Paper API に無い(呼ぶ所は無かった)
// @..1.19.1


    // PrePlayerAttackEntityEvent は Paper API に無い
// @end

// PlayerEvents.attackCooldownReset @1.15.2..1.21.1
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

// PlayerEvents.armorChange @1.21..1.21.1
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

// PlayerEvents.armorChange @..1.20.6
    /** PlayerArmorChangeEvent。防具の 1 枠が変わった直後。 */
    public static void armorChange(final net.minecraft.world.entity.LivingEntity entity,
                                   final net.minecraft.world.entity.EquipmentSlot slot,
                                   final net.minecraft.world.item.ItemStack from,
                                   final net.minecraft.world.item.ItemStack to) {
        if (!(entity instanceof ServerPlayer player)
                || slot.getType() != net.minecraft.world.entity.EquipmentSlot.Type.ARMOR
                || !ShifuEvents.listening(
                        com.destroystokyo.paper.event.player.PlayerArmorChangeEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerArmorChangeEvent(player.getBukkitEntity(),
                com.destroystokyo.paper.event.player.PlayerArmorChangeEvent.SlotType.valueOf(slot.name()),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(from),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(to)).callEvent();
    }

// PlayerEvents.pickupExperience @..1.21.1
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

// PlayerEvents.armorStandManipulate @1.19.2..1.21.1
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

// PlayerEvents.armorStandManipulate @..1.18.2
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

        // 1.18.2 のコンストラクタは使った手を取らない
        return new org.bukkit.event.player.PlayerArmorStandManipulateEvent(serverPlayer.getBukkitEntity(),
                (org.bukkit.entity.ArmorStand) stand.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(held),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stand.getItemBySlot(slot)),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getSlot(slot)).callEvent();
    }

// PlayerEvents.armorStandManipulate @1.19..1.19.1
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

        // 1.19.1 のコンストラクタは使った手を取らない
        return new org.bukkit.event.player.PlayerArmorStandManipulateEvent(serverPlayer.getBukkitEntity(),
                (org.bukkit.entity.ArmorStand) stand.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(held),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stand.getItemBySlot(slot)),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getSlot(slot)).callEvent();
    }


// PlayerEvents.commandSend @1.15.2..1.18.1
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。
     * コマンドの一覧を送る直前。
     *
     * <p>Paper は消された名前を根から抜く。抜く口({@code removeCommand})が
     * 1.18.2 のツリーに無いので、<b>出しているだけで反映はしていない。</b>
     */
    public static void commandSend(final ServerPlayer player,
                                   final com.mojang.brigadier.tree.RootCommandNode<
                                           net.minecraft.commands.SharedSuggestionProvider> root) {
        // Paper-MojangAPI のクラス(Paper-Server が依存している)。読んだ位置: Paper-Server の HEAD:src/main/java/net/minecraft/commands/Commands.java(sendCommands、runSync)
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


// PlayerEvents.commandSend @1.18.2
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。
     * コマンドの一覧を送る直前。
     *
     * <p>Paper は消された名前を根から抜く。抜く口({@code removeCommand})が
     * 1.18.2 のツリーに無いので、<b>出しているだけで反映はしていない。</b>
     */
    public static void commandSend(final ServerPlayer player,
                                   final com.mojang.brigadier.tree.RootCommandNode<
                                           net.minecraft.commands.SharedSuggestionProvider> root) {
        // Paper-MojangAPI のクラス(Paper-Server が依存している)。読んだ位置(Paper 1.18.2): Paper-Server の HEAD:src/main/java/net/minecraft/commands/Commands.java(sendCommands、runSync)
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


// PlayerEvents.commandSend @1.19..1.21.1
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。
     * コマンドの一覧を送る直前。
     *
     * <p>Paper は消された名前を根から抜く。抜く口({@code removeCommand})が
     * 1.20.6 のツリーに無いので、<b>出しているだけで反映はしていない。</b>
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


// PlayerEvents.commandSend @..1.15.1
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。
     * コマンドの一覧を送る直前。
     *
     * <p>Paper は消された名前を根から抜く。抜く口({@code removeCommand})が
     * 1.18.2 のツリーに無いので、<b>出しているだけで反映はしていない。</b>
     *
     * <p>AsyncPlayerSendCommandsEvent は Paper-API に無いので出さない。
     */
    public static void commandSend(final ServerPlayer player,
                                   final com.mojang.brigadier.tree.RootCommandNode<
                                           net.minecraft.commands.SharedSuggestionProvider> root) {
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

// PlayerEvents.commandSend @26.4.1..
    /**
     * AsyncPlayerSendCommandsEvent と PlayerCommandSendEvent。ツリーを作り終えて packet を送る直前。
     * Paper は別スレッドで作って 2 回発火するが、vanilla は同期なので 1 回(hasFiredAsync = false)。
     * 外された名前はツリーから消す。
     *
     */
    public static void commandSend(final ServerPlayer player, final RootCommandNode<net.minecraft.commands.suggestions.SuggestionContext> root) {
        if (!listening(org.bukkit.event.player.PlayerCommandSendEvent.getHandlerList())
                && !listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent.getHandlerList())) {
            return;
        }

        final Collection<String> names = new LinkedHashSet<>();

        for (final CommandNode<net.minecraft.commands.suggestions.SuggestionContext> node : root.getChildren()) {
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

// PlayerEvents.whitelistVerifyListening @..1.21.1
    /** ProfileWhitelistVerifyEvent に登録があるか。 */
    public static boolean whitelistVerifyListening() {
        return ShifuEvents.listening(
                com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList());
    }

// PlayerEvents.whitelistVerify @1.21..1.21.1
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

// PlayerEvents.whitelistVerify @1.19.2..1.20.6
    /** ProfileWhitelistVerifyEvent。ホワイトリストを見るとき。 */
    public static boolean whitelistVerify(final com.mojang.authlib.GameProfile profile, final boolean enforcing,
                                          final boolean whitelisted, final boolean op) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList())) {
            return whitelisted;
        }

        final com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent event =
                new com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent(
                        io.papermc.paper.util.MCUtil.toBukkit(profile), enforcing, whitelisted, op,
                        org.spigotmc.SpigotConfig.whitelistMessage);
        event.callEvent();

        return event.isWhitelisted();
    }

// PlayerEvents.whitelistVerify @..1.19.1
    /** ProfileWhitelistVerifyEvent。ホワイトリストを見るとき。 */
    public static boolean whitelistVerify(final com.mojang.authlib.GameProfile profile, final boolean enforcing,
                                          final boolean whitelisted, final boolean op) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent.getHandlerList())) {
            return whitelisted;
        }

        final com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent event =
                new com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent(
                        net.minecraft.server.MCUtil.toBukkit(profile), enforcing, whitelisted, op,
                        org.spigotmc.SpigotConfig.whitelistMessage);
        event.callEvent();

        return event.isWhitelisted();
    }

// PlayerEvents.whitelistVerify @26.4.1..
    /**
     * ProfileWhitelistVerifyEvent。{@code isWhiteListed} の判定の代わり。弾く文の差し替えは
     * 効かない(vanilla の文を使う)。{@code isWhiteListed} を呼ぶ経路すべてで発火する
     * (ログインのほか、ホワイトリストの読み直しで追い出すときも)。
     */
    public static boolean whitelistVerify(final PlayerList list, final NameAndId nameAndId,
                                          final boolean whitelisted, final boolean isOp) {
        final com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent event = new com.destroystokyo.paper.event.profile.ProfileWhitelistVerifyEvent(
                new com.destroystokyo.paper.profile.CraftPlayerProfile(nameAndId), list.isUsingWhitelist(), whitelisted, isOp,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.kick.whitelist);
        whitelistKick = null;
        event.callEvent();

        if (!event.isWhitelisted() && event.kickMessage() != null) {
            whitelistKick = PaperAdventure.asVanilla(event.kickMessage());
        }

        return event.isWhitelisted();
    }

// PlayerEvents.recipeBookSettings @1.20.2..1.21.1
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
// @..1.20

    // PlayerOpenSignEvent と PlayerSignOpenEvent は Paper API に無い

// @..1.20.1

// @1.20..1.20.1
    // PlayerRecipeBookSettingsChangeEvent は 1.20.1 の Bukkit API に無い
// @end

// PlayerEvents.pickItem @1.20.1..1.21.1
    /** PlayerPickItemEvent。持ち替え(ピック)の直前。 */
    public static boolean pickItem(final ServerPlayer player, final int sourceSlot) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerPickItemEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerPickItemEvent(player.getBukkitEntity(),
                player.getInventory().selected, sourceSlot).callEvent();
    }
// @1.16.2..1.19.4
    // PlayerRecipeBookSettingsChangeEvent は Paper API に無い
// @1.16.2..1.20

// @1.16.1..1.20
    // PlayerPickItemEvent は Paper API に無い
// @..1.15.2
    // PlayerPickItemEvent は Paper API に無い(呼ぶ所は無かった)
// @end


// PlayerEvents.bookMeta @..1.19.4
    /** PlayerEditBookEvent に登録があるか。書き換える前の本を控えるかの判断に使う。 */
    public static org.bukkit.inventory.meta.BookMeta bookMeta(final net.minecraft.world.item.ItemStack stack) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerEditBookEvent.getHandlerList())) {
            return null;
        }

        return (org.bukkit.inventory.meta.BookMeta)
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack).getItemMeta();
    }

// PlayerEvents.bookMeta @1.20..1.21.1
    /** PlayerEditBookEvent に登録があるか。書き換える前の本を控えるかの判断に使う。 */
    public static org.bukkit.inventory.meta.BookMeta bookMeta(final net.minecraft.world.item.ItemStack stack) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerEditBookEvent.getHandlerList())) {
            return null;
        }

        return (org.bukkit.inventory.meta.BookMeta)
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack).getItemMeta();
    }

// PlayerEvents.editBook @..1.21.1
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


// PlayerEvents.interactEntity @1.19.2..1.21.1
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


// PlayerEvents.interactEntity @..1.19.1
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
                ShifuEvents.hand(hand);

        if (at == null) {
            return new org.bukkit.event.player.PlayerInteractEntityEvent(player.getBukkitEntity(),
                    target.getBukkitEntity(), slot).callEvent();
        }

        return new org.bukkit.event.player.PlayerInteractAtEntityEvent(player.getBukkitEntity(),
                target.getBukkitEntity(),
                new org.bukkit.util.Vector(at.x, at.y, at.z), slot).callEvent();
    }


// PlayerEvents.playerLogin @1.20.5..1.21.1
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
        // realAddress は Paper と同じく接続そのものの IP アドレス(プロキシを通すと address は転送された IP アドレスになる)。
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


// PlayerEvents.refusedConnection @1.20.2..1.20.4
    /** placeNewPlayer の頭で PlayerLoginEvent が断った接続。{@link #loginRefused} が 1 回だけ読む。 */
    private static net.minecraft.network.Connection refusedConnection;

// PlayerEvents.loginRefused @1.20.2..1.20.4
    /**
     * placeNewPlayer の頭で PlayerLoginEvent が断ったか。読んだら控えを消す。
     * vanilla の handleConfigurationFinished は canPlayerLogin で断るとき resumeInboundAfterProtocolChange の前で
     * 抜ける。placeNewPlayer の頭で断ったときも、読み込みを戻さずに抜ける。
     */
    public static boolean loginRefused(final net.minecraft.network.Connection connection) {
        if (refusedConnection != connection) {
            return false;
        }

        refusedConnection = null;

        return true;
    }

// PlayerEvents.playerLogin @1.20.2..1.20.4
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
        // realAddress は Paper と同じく接続そのものの IP アドレス(プロキシを通すと address は転送された IP アドレスになる)。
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

        // 呼び元が placeNewPlayer のあとの resumeInboundAfterProtocolChangeを飛ばせるように控える(loginRefused)
        refusedConnection = connection;

        return false;
    }


// PlayerEvents.playerLogin @1.19.3..1.20.1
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
        // realAddress は Paper と同じく接続そのものの IP アドレス(プロキシを通すと address は転送された IP アドレスになる)。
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

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.slf4j.LoggerFactory.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.19.2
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
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.slf4j.LoggerFactory.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.18.2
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@9c28dabcf src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:62)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.slf4j.LoggerFactory.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.19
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@bb5013d4e src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:71)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.slf4j.LoggerFactory.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.19.1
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@9e796c70a src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:72)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.slf4j.LoggerFactory.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.16.5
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@0e30dff4a src/main/java/net/minecraft/server/network/LoginListener.java:66)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.16.5): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.17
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@ffe6e3ce7 src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:66)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.17): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.17.1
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@267054901 src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:66)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.17.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.18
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@62e1ced1b src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:66)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.18.1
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@6ea5bcff5 src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:66)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                PaperAdventure.asVanilla(event.kickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.16.2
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@9ab4078f5 src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.16.2): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0];

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.16.3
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@a3b9a785d src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.16.3): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0];

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.16.4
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@4be514f52 src/main/java/net/minecraft/server/LoginListener.java:45)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.16.4): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0];

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @..1.14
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@c3c13878 src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.14): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.14.1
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@58f5b531 src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.14.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.14.2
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@35d7c2da src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.14.2): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.14.3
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@0ba76c16 src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.14.3): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.14.4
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@528ae252 src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.14.4): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.15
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@b30540d1 src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.15): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.15.1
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@51eec28a src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.15.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.15.2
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@40e70e6a src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.15.2): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }


// PlayerEvents.playerLogin @1.16.1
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
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ
        // (読んだ位置: Paper-Server@ff20d906 src/main/java/net/minecraft/server/LoginListener.java:44)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // realAddress は Paper と同じく接続そのものの IP アドレス(Connection.getRawAddress。プロキシを通すと address は転送された IP アドレスになる)。
        // 読んだ位置(Paper 1.16.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java(canPlayerLogin)
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            return true;
        }

        // ClientboundGameProfilePacket を送ったあとなので、クライアントはプレイの段にいる。プレイの段の
        // ClientboundDisconnectPacket を送ってから閉じる。「Disconnecting …」の行は Paper と同じく
        // login の名前で出す(Paper は PlayerLoginEvent をログインの段で出し、login の disconnect で切る)
        final net.minecraft.network.chat.Component reason =
                new net.minecraft.network.chat.TextComponent(event.getKickMessage());

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            org.apache.logging.log4j.LogManager.getLogger(net.minecraft.server.network.ServerLoginPacketListenerImpl.class)
                    .info("Disconnecting {}: {}", login.getUserName(), reason.getString());
        }

        connection.send(new net.minecraft.network.protocol.game.ClientboundDisconnectPacket(reason));
        connection.disconnect(reason);

        return false;
    }
// @..1.21.1

    // ------------------------------------------------------------ PlayerLoginEvent(ログインの段)
// @end

// PlayerEvents.LOGIN_STAGE @..1.21.1
    /**
     * ログインの段で PlayerLoginEvent を出して通した接続。値の player は参加まで持ち回る ServerPlayer
     * (同じ UUID のプレイヤーが入っていて持ち回らないとき、もう渡したときは null)。接続が消えれば落ちる。
     * 入れるのは login-event = paper のときの {@link #playerLoginCheck} だけで、vanilla(既定)のときは空のまま。
     */
    private static final java.util.Map<net.minecraft.network.Connection, LoginStage> LOGIN_STAGE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

// PlayerEvents.LoginStage @..1.20.1
    private static final class LoginStage {
        private ServerPlayer player;
    }

// PlayerEvents.LoginStage @1.20.2..1.21.1
    private static final class LoginStage {
        private ServerPlayer player;
        /** PlayerLoginEvent に渡した ServerPlayer。持ち回らないときも入れる。retrieveCookie の応答を渡す相手 */
        private ServerPlayer eventPlayer;
    }

// PlayerEvents.loginEventPlayer @1.20.5..1.21.1
    /** ログインの段の PlayerLoginEvent に渡した ServerPlayer。出していなければ null。 */
    static ServerPlayer loginEventPlayer(final net.minecraft.network.Connection connection) {
        final LoginStage stage = LOGIN_STAGE.get(connection);
        return stage == null ? null : stage.eventPlayer;
    }

// PlayerEvents.loginConnection @1.20.2..1.20.4
    /** ServerPlayer.transferCookieConnection は 1.20.5 から。 */
    private static void loginConnection(final ServerPlayer player, final net.minecraft.network.Connection connection) {
    }

// PlayerEvents.loginConnection @1.20.5..1.21.6
    /** ログインの段の PlayerLoginEvent で isTransferred などを呼べるようにする。Paper も canPlayerLogin で入れる。 */
    static void loginConnection(final ServerPlayer player, final net.minecraft.network.Connection connection) {
        player.transferCookieConnection = new TransferCookies(connection,
                ((net.minecraft.server.network.ServerLoginPacketListenerImpl) connection.getPacketListener()).transferred);
    }

// PlayerEvents.playerLoginCheck @1.20.2..1.21.1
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
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        loginConnection(player, connection);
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
            stage.eventPlayer = player;
            LOGIN_STAGE.put(connection, stage);

            return null;
        }

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.kickMessage())) {
            return vanilla;
        }

        return PaperAdventure.asVanilla(event.kickMessage());
    }

// PlayerEvents.playerLoginCheck @1.19.3..1.20.1
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile)
                : new ServerPlayer(server, server.overworld(), profile);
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

// PlayerEvents.playerLoginCheck @1.19.2
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginCheck(
            final net.minecraft.server.MinecraftServer server, final net.minecraft.network.Connection connection,
            final com.mojang.authlib.GameProfile profile,
            final net.minecraft.world.entity.player.ProfilePublicKey publicKey,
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
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile, publicKey)
                : new ServerPlayer(server, server.overworld(), profile, publicKey);
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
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

// PlayerEvents.playerLoginCheck @1.19..1.19.1
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginCheck(
            final net.minecraft.server.MinecraftServer server, final net.minecraft.network.Connection connection,
            final com.mojang.authlib.GameProfile profile,
            final net.minecraft.world.entity.player.ProfilePublicKey publicKey,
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
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile, publicKey)
                : new ServerPlayer(server, server.overworld(), profile, publicKey);
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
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

// PlayerEvents.playerLoginCheck @1.17,1.18
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        // Paper と同じく、出す前に同じ UUID で入っている人を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile)
                : new ServerPlayer(server, server.overworld(), profile);
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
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

// PlayerEvents.playerLoginCheck @1.17.1,1.18.1..1.18.2
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile)
                : new ServerPlayer(server, server.overworld(), profile);
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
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

// PlayerEvents.playerLoginCheck @1.16.5
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        // Paper と同じく、出す前に同じ UUID で入っている人を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile)
                : new ServerPlayer(server, server.overworld(), profile,
                        new net.minecraft.server.level.ServerPlayerGameMode(server.overworld()));
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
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

// PlayerEvents.playerLoginCheck @1.16.2..1.16.4
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        // Paper と同じく、出す前に同じ UUID で入っている人を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile)
                : new ServerPlayer(server, server.overworld(), profile,
                        new net.minecraft.server.level.ServerPlayerGameMode(server.overworld()));
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final String initial = vanilla == null ? null : org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(vanilla);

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

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.getKickMessage())) {
            return vanilla;
        }

        return org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0];
    }

// PlayerEvents.playerLoginCheck @1.16.1
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        // Paper と同じく、出す前に同じ UUID で入っている人を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile)
                : new ServerPlayer(server, server.overworld(), profile,
                        new net.minecraft.server.level.ServerPlayerGameMode(server.overworld()));
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final String initial = vanilla == null ? null : org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(vanilla);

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

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.getKickMessage())) {
            return vanilla;
        }

        return new net.minecraft.network.chat.TextComponent(event.getKickMessage());
    }

// PlayerEvents.playerLoginCheck @..1.15.2
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(handleAcceptedLogin)で、vanilla の禁止・
     * ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、圧縮と成功のパケットを
     * 送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは持ち回りの入口
     * (getPlayerForLogin)と placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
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
        // Paper と同じく、出す前に同じ UUID で入っている人を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // 入っている人がいなければ vanilla の getPlayerForLogin で作る(切る相手がいないので、作るだけになる)。
        // いれば Paper の canPlayerLogin と同じ形で作る(getPlayerForLogin はその人を切る)
        final ServerPlayer player = online == null
                ? list.getPlayerForLogin(profile)
                : new ServerPlayer(server, server.getLevel(net.minecraft.world.level.dimension.DimensionType.OVERWORLD), profile,
                        new net.minecraft.server.level.ServerPlayerGameMode(server.getLevel(net.minecraft.world.level.dimension.DimensionType.OVERWORLD)));
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        final java.net.InetAddress realAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), hostname, address, realAddress);
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final String initial = vanilla == null ? null : org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(vanilla);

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

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.getKickMessage())) {
            return vanilla;
        }

        return new net.minecraft.network.chat.TextComponent(event.getKickMessage());
    }

// PlayerEvents.loginKickDuplicate @1.19
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.19): Paper-Server@bb5013d4e src/main/java/net/minecraft/server/players/PlayerList.java:737
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.19.1
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/net/minecraft/server/players/PlayerList.java:738
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.19.2
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.19.2): Paper-Server@4d7b9a645 src/main/java/net/minecraft/server/players/PlayerList.java:744
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.19.3
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.19.3): Paper-Server@42f369ca8 src/main/java/net/minecraft/server/players/PlayerList.java:681
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.19.4
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.19.4): Paper-Server@d24de6212 src/main/java/net/minecraft/server/players/PlayerList.java:695
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.20
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.20): Paper-Server@83ffe88a0 src/main/java/net/minecraft/server/players/PlayerList.java:702
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.20.1
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.20.1): Paper-Server@72ea7217f src/main/java/net/minecraft/server/players/PlayerList.java:711
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.20.2
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.20.2): Paper-Server@5fcded562 src/main/java/net/minecraft/server/players/PlayerList.java:719
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.20.4
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.20.4): Paper-Server@2a3a710ac src/main/java/net/minecraft/server/players/PlayerList.java:717
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.20.5
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.20.5): Paper-Server@0d7eef2d7 src/main/java/net/minecraft/server/players/PlayerList.java:715
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.20.6
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.20.6): Paper-Server@17a604cf7 src/main/java/net/minecraft/server/players/PlayerList.java:715
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.21
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.21): Paper-Server@15d8c54da src/main/java/net/minecraft/server/players/PlayerList.java:709
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.21.1
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/players/PlayerList.java:709
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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

// PlayerEvents.loginKickDuplicate @1.17.1
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.17.1): Paper-Server@267054901 src/main/java/net/minecraft/server/players/PlayerList.java:725
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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
            player.connection.disconnect(new net.minecraft.network.chat.TranslatableComponent("multiplayer.disconnect.duplicate_login"));

            if (kickPending(player)) {
                kicked++;
            } else {
                spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// PlayerEvents.loginKickDuplicate @1.18.1
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.18.1): Paper-Server@6ea5bcff5 src/main/java/net/minecraft/server/players/PlayerList.java:727
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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
            player.connection.disconnect(new net.minecraft.network.chat.TranslatableComponent("multiplayer.disconnect.duplicate_login"));

            if (kickPending(player)) {
                kicked++;
            } else {
                spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// PlayerEvents.loginKickDuplicate @1.18.2
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.18.2): Paper-Server@9c28dabcf src/main/java/net/minecraft/server/players/PlayerList.java:734
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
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
            player.connection.disconnect(new net.minecraft.network.chat.TranslatableComponent("multiplayer.disconnect.duplicate_login"));

            if (kickPending(player)) {
                kicked++;
            } else {
                spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// PlayerEvents.loginKickDuplicate @1.16.5..1.17,1.18
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     *
     * @return 切った人の数(PlayerKickEvent で取り消された人は数えない)
     */
    private static int loginKickDuplicate(final net.minecraft.server.players.PlayerList list,
                                          final com.mojang.authlib.GameProfile profile) {
        final java.util.List<ServerPlayer> same = new java.util.ArrayList<>();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())) {
                same.add(player);
            }
        }

        int kicked = 0;

        for (final ServerPlayer player : same) {
            list.shifuSave(player);
            kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(new net.minecraft.network.chat.TranslatableComponent("multiplayer.disconnect.duplicate_login"));

            if (kickPending(player)) {
                kicked++;
            } else {
                spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// PlayerEvents.loginKickDuplicate @..1.16.4
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     *
     * @return 切った人の数(PlayerKickEvent で取り消された人は数えない)
     */
    private static int loginKickDuplicate(final net.minecraft.server.players.PlayerList list,
                                          final com.mojang.authlib.GameProfile profile) {
        final java.util.List<ServerPlayer> same = new java.util.ArrayList<>();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())) {
                same.add(player);
            }
        }

        int kicked = 0;

        for (final ServerPlayer player : same) {
            list.shifuSave(player);
            player.connection.disconnect(new net.minecraft.network.chat.TranslatableComponent("multiplayer.disconnect.duplicate_login"));

            if (kickPending(player)) {
                kicked++;
            } else {
                spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// PlayerEvents.loginOnline @..1.21.1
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

// PlayerEvents.loginKind @1.19..1.21.1
    /** vanilla の canPlayerLogin が返した断る文の種類。翻訳のキーで見分ける(vanilla の文でなければ KICK_OTHER)。 */
    private static org.bukkit.event.player.PlayerLoginEvent.Result loginKind(
            final net.minecraft.network.chat.Component reason) {
        // ProfileWhitelistVerifyEvent のプラグインが差し替えた文(vanilla の翻訳のキーではない)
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

// PlayerEvents.loginKind @..1.18.2
    /** vanilla の canPlayerLogin が返した断る文の種類。翻訳のキーで見分ける(vanilla の文でなければ KICK_OTHER)。 */
    private static org.bukkit.event.player.PlayerLoginEvent.Result loginKind(
            final net.minecraft.network.chat.Component reason) {
        // ProfileWhitelistVerifyEvent のプラグインが差し替えた文(vanilla の翻訳のキーではない)
        if (reason != null && reason == whitelistKickGiven) {
            return org.bukkit.event.player.PlayerLoginEvent.Result.KICK_WHITELIST;
        }

        final String key = reason instanceof net.minecraft.network.chat.TranslatableComponent translatable ? translatable.getKey() : "";

        return switch (key) {
            case "multiplayer.disconnect.banned.reason", "multiplayer.disconnect.banned_ip.reason" ->
                    org.bukkit.event.player.PlayerLoginEvent.Result.KICK_BANNED;
            case "multiplayer.disconnect.not_whitelisted" -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_WHITELIST;
            case "multiplayer.disconnect.server_full" -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL;
            default -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_OTHER;
        };
    }

// PlayerEvents.playerLoginRecheck @1.20.2..1.21.1
    /**
     * 設定の段の終わりに vanilla がもう一度見る canPlayerLogin の結果。ログインの段で PlayerLoginEvent を出して
     * 通した接続は、Paper と同じく判定しない(このバージョンの Paper は設定の段の終わりに判定しない)。それ以外は
     * vanilla の判定のまま(login-event = vanilla のときはいつもそのまま)。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginRecheck(
            final net.minecraft.network.Connection connection, final net.minecraft.network.chat.Component vanilla) {
        final LoginStage stage = LOGIN_STAGE.get(connection);

        return stage != null ? null : vanilla;
    }

// PlayerEvents.hasLoginPlayer @..1.21.1
    /**
     * getPlayerForLogin が作る代わりに、ログインの段で作った ServerPlayer を渡すか(同じ GameProfile で通したもの)。
     * login-event = vanilla のときは {@link #LOGIN_STAGE} が空なので false。
     */
    public static boolean hasLoginPlayer(final com.mojang.authlib.GameProfile profile) {
        return loginStage(profile) != null;
    }

// PlayerEvents.takeLoginPlayer @1.20.2..1.21.1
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

// PlayerEvents.takeLoginPlayer @..1.20.1
    /**
     * ログインの段で作って PlayerLoginEvent に渡した ServerPlayer を、参加するプレイヤーとして渡す
     * (Paper と同じく、プラグインがイベントで持った Player が参加するプレイヤーになる)。
     */
    public static ServerPlayer takeLoginPlayer(final net.minecraft.server.players.PlayerList list,
                                               final com.mojang.authlib.GameProfile profile) {
        final LoginStage stage = loginStage(profile);
        final ServerPlayer player = stage.player;
        stage.player = null;
        // UUID ごとの進捗の入れ物の持ち主を、このプレイヤーに戻す
        list.getPlayerAdvancements(player);

        return player;
    }

// PlayerEvents.loginStage @..1.21.1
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

// PlayerEvents.connectionClose @..1.21.1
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


// PlayerEvents.bucketFill @1.20..1.21.1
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


// PlayerEvents.bucketFill @1.16.1..1.19.4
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
                (net.minecraft.server.level.ServerLevel) player.level, player, target.blockPosition(),
                target.blockPosition(), null, bucket, filled, hand).isCancelled();
    }


// PlayerEvents.bucketFill @1.14.4..1.15.2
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
                (net.minecraft.server.level.ServerLevel) player.level, player, new BlockPos(target),
                new BlockPos(target), null, bucket, filled, hand).isCancelled();
    }


// PlayerEvents.bucketFill @..1.14.3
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

        // 1.14.3 の callPlayerBucketFillEvent は世界を取らず、当てた位置を x, y, z で取る(Paper の Cow.mobInteract と同じ)
        final BlockPos at = new BlockPos(target);

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent(
                player, at.getX(), at.getY(), at.getZ(), null, bucket, filled, hand).isCancelled();
    }

// PlayerEvents.bucketEmpty @1.18..1.21.1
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

// PlayerEvents.bucketEmpty @1.14.4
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

        // clicked は当てたブロック。Paper の BucketItem.use も hit の位置を渡す
        // (読んだ位置: <Paper の作業ディレクトリ>/paper-head/src/main/java/net/minecraft/world/item/BucketItem.java:167)
        final net.minecraft.core.BlockPos clicked = hit == null ? pos : hit.getBlockPos();

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                (net.minecraft.server.level.ServerLevel) level, player, pos, clicked, face, bucket, hand).isCancelled();
    }

// PlayerEvents.bucketEmpty @1.15..1.15.2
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

        // clicked は当てたブロック。Paper の BucketItem.use も hit の位置を渡す
        // (読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/item/BucketItem.java:164)
        final net.minecraft.core.BlockPos clicked = hit == null ? pos : hit.getBlockPos();

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                (net.minecraft.server.level.ServerLevel) level, player, pos, clicked, face, bucket, hand).isCancelled();
    }

// PlayerEvents.bucketEmpty @1.16.1..1.16.5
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

        // clicked は当てたブロック。Paper の BucketItem.use も hit の位置を渡す
        // (読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/item/BucketItem.java:151)
        final net.minecraft.core.BlockPos clicked = hit == null ? pos : hit.getBlockPos();

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                (net.minecraft.server.level.ServerLevel) level, player, pos, clicked, face, bucket, hand).isCancelled();
    }

// PlayerEvents.bucketEmpty @1.17..1.17.1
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

        // clicked は当てたブロック。Paper の BucketItem.use も hit の位置を渡す
        // (読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/item/BucketItem.java:160)
        final net.minecraft.core.BlockPos clicked = hit == null ? pos : hit.getBlockPos();

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                (net.minecraft.server.level.ServerLevel) level, player, pos, clicked, face, bucket, hand).isCancelled();
    }

// PlayerEvents.bucketEmpty @..1.14.3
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

        // clicked は当てたブロック。Paper の BucketItem.use も hit の位置を渡す
        // (読んだ位置: <Paper の作業ディレクトリ>/paper-head/src/main/java/net/minecraft/world/item/BucketItem.java:167)
        final net.minecraft.core.BlockPos clicked = hit == null ? pos : hit.getBlockPos();

        // 1.14.3 の callPlayerBucketEmptyEvent は世界と置く位置を取らず、当てた位置と向きだけを取る
        // (読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/item/BucketItem.java:167)
        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                player, clicked.getX(), clicked.getY(), clicked.getZ(), face, bucket, hand).isCancelled();
    }


// PlayerEvents.signCommand @1.20..1.21.1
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


// PlayerEvents.signCommand @1.16.5,1.17.1..1.19.4
    /**
     * PlayerSignCommandPreprocessEvent。看板のコマンドを走らせる直前。
     *
     * <p>差し替えた文({@code setMessage})と差し替えた本人({@code setPlayer})は
     * vanilla の行が持つので使っていない。
     *
     * <p>1.19.4 の看板に裏表は無く、コンストラクタも面を取らないので {@code front} は渡していない。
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
                        sign.getLevel(), sign.getBlockPos()).getState()).callEvent();
    }


// PlayerEvents.preLogin @1.20.4
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。出すのは主スレッドでも netty のスレッドでもないスレッドで、
     * オンライン認証なら vanilla の認証のスレッド、平文とプロキシの問い合わせの答えならここで立てるスレッド
     * (「User Authenticator (Shifu) #n」)。Paper はどちらも認証のスレッドの溜まり(authenticatorPool)で出す。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値で vanilla の続き(startClientVerification)へ入り直し、false を返す。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.20.4):
     *   patches/server/0175-Add-more-fields-to-AsyncPreLoginEvent.patch:46(コンストラクタ)、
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


// PlayerEvents.preLogin @1.20.5
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。出すのは主スレッドでも netty のスレッドでもないスレッドで、
     * オンライン認証なら vanilla の認証のスレッド、平文とプロキシの問い合わせの答えならここで立てるスレッド
     * (「User Authenticator (Shifu) #n」)。Paper はどちらも認証のスレッドの溜まり(authenticatorPool)で出す。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, 転送の有無, プロフィール, hostname)}。
     * 転送の有無は login の transferred。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値で vanilla の続き(startClientVerification)へ入り直し、false を返す。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.20.5):
     *   patches/server/0179-Add-more-fields-to-AsyncPreLoginEvent.patch:46(コンストラクタ)、
     *   patches/server/0179-Add-more-fields-to-AsyncPreLoginEvent.patch:44(rawAddress)、
     *   patches/server/0180-Player.setPlayerProfile-API.patch:33(asBukkitMirror)、
     *   patches/server/0180-Player.setPlayerProfile-API.patch:38(complete(true))、
     *   patches/server/0179-Add-more-fields-to-AsyncPreLoginEvent.patch:50(読み戻し)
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


// PlayerEvents.preLogin @1.20.6
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。出すのは主スレッドでも netty のスレッドでもないスレッドで、
     * オンライン認証なら vanilla の認証のスレッド、平文とプロキシの問い合わせの答えならここで立てるスレッド
     * (「User Authenticator (Shifu) #n」)。Paper はどちらも認証のスレッドの溜まり(authenticatorPool)で出す。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, 転送の有無, プロフィール, hostname)}。
     * 転送の有無は login の transferred。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値で vanilla の続き(startClientVerification)へ入り直し、false を返す。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.20.6):
     *   patches/server/Add-more-fields-to-AsyncPreLoginEvent.patch:46(コンストラクタ)、
     *   patches/server/Add-more-fields-to-AsyncPreLoginEvent.patch:44(rawAddress)、
     *   patches/server/Player.setPlayerProfile-API.patch:33(asBukkitMirror)、
     *   patches/server/Player.setPlayerProfile-API.patch:38(complete(true))、
     *   patches/server/Add-more-fields-to-AsyncPreLoginEvent.patch:50(読み戻し)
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


// PlayerEvents.preLogin @1.21..1.21.1
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。出すのは主スレッドでも netty のスレッドでもないスレッドで、
     * オンライン認証なら vanilla の認証のスレッド、平文とプロキシの問い合わせの答えならここで立てるスレッド
     * (「User Authenticator (Shifu) #n」)。Paper はどちらも認証のスレッドの溜まり(authenticatorPool)で出す。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, 転送の有無, プロフィール, hostname)}。
     * 転送の有無は login の transferred。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値で vanilla の続き(startClientVerification)へ入り直し、false を返す。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置:
     *   patches/server/0175-Add-more-fields-to-AsyncPreLoginEvent.patch:46(コンストラクタ)、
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


// PlayerEvents.preLogin @1.20.2
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。出すのは主スレッドでも netty のスレッドでもないスレッドで、
     * オンライン認証なら vanilla の認証のスレッド、平文とプロキシの問い合わせの答えならここで立てるスレッド
     * (「User Authenticator (Shifu) #n」)。Paper はどちらも認証のスレッドの溜まり(authenticatorPool)で出す。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値で vanilla の続き(startClientVerification)へ入り直し、false を返す。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.20.2):
     *   patches/server/0749-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0591-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0182-Player.setPlayerProfile-API.patch:33(asBukkitMirror)、
     *   patches/server/0182-Player.setPlayerProfile-API.patch:38(complete(true))、
     *   patches/server/0181-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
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
            final net.minecraft.network.chat.Component reason =
                    org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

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

// PlayerEvents.preLoginFire @1.20.5..1.21.1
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
        if (PRE_LOGIN_OWN.get() == null && !connection.isConnected()) {
            return false;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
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

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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

// PlayerEvents.preLoginFire @1.20.4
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
        if (PRE_LOGIN_OWN.get() == null && !connection.isConnected()) {
            return false;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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

// PlayerEvents.preLoginFire @1.20.2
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
        if (PRE_LOGIN_OWN.get() == null && !connection.isConnected()) {
            return false;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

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


// PlayerEvents.preLoginDeferred @1.19..1.20.1
    /**
     * AsyncPlayerPreLoginEvent を、handleAcceptedLogin の入口で別スレッドに出す
     * (1.20.1 以下の vanilla に startClientVerification は無い。1.20.2 から)。
     * Bukkit は主スレッドからの発火を IllegalStateException で弾くので、Paper の
     * 「User Authenticator」スレッドと同じく自分のスレッドで発火し、済むまで受け入れを見送る。
     * 見送っているあいだ vanilla の tick は毎回 handleAcceptedLogin を呼び直す。
     * 断られたときは {@link #preLogin} が接続を切っているので、以後は何もしない。
     *
     * @return 続けてよいか(発火が済んで許された)
     */
    public static boolean preLoginDeferred(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        if (listener.shifuPreLogin == 2) {
            return listener.connection.isConnected();
        }

        if (listener.shifuPreLogin == 1) {
            return false;
        }

        listener.shifuPreLogin = 1;
        // 平文のときは id がまだ無い。vanilla の createFakeProfile と同じ id を渡す
        com.mojang.authlib.GameProfile profile = listener.gameProfile;

        if (profile != null && !profile.isComplete()) {
            profile = new com.mojang.authlib.GameProfile(
                    net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(profile.getName()), profile.getName());
        }

        final com.mojang.authlib.GameProfile fired = profile;
        final Thread thread = new Thread(() -> {
            try {
                preLogin(listener.server, listener.connection, fired);
            } catch (final Exception e) {
                // Paper は fireEvents の例外を全部受け、「Failed to verify username!」で切って例外を記録に出す
                listener.gameProfile = fired;
                listener.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0]);
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + fired.getName(), e);
            } finally {
                listener.shifuPreLogin = 2;
            }
        }, "User Authenticator (Shifu) #" + UNIQUE_THREAD_ID.incrementAndGet());
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(
                com.mojang.logging.LogUtils.getLogger()));
        thread.start();

        return false;
    }


// PlayerEvents.preLoginDeferred @1.18.2
    /**
     * AsyncPlayerPreLoginEvent を、handleAcceptedLogin の入口で別スレッドに出す
     * (1.20.1 以下の vanilla に startClientVerification は無い。1.20.2 から)。
     * Bukkit は主スレッドからの発火を IllegalStateException で弾くので、Paper の
     * 「User Authenticator」スレッドと同じく自分のスレッドで発火し、済むまで受け入れを見送る。
     * 見送っているあいだ vanilla の tick は毎回 handleAcceptedLogin を呼び直す。
     * 断られたときは {@link #preLogin} が接続を切っているので、以後は何もしない。
     *
     * @return 続けてよいか(発火が済んで許された)
     */
    public static boolean preLoginDeferred(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        if (listener.shifuPreLogin == 2) {
            return listener.connection.isConnected();
        }

        if (listener.shifuPreLogin == 1) {
            return false;
        }

        listener.shifuPreLogin = 1;
        // 平文のときは id がまだ無い。vanilla の createFakeProfile と同じ id を渡す
        com.mojang.authlib.GameProfile profile = listener.gameProfile;

        if (profile != null && !profile.isComplete()) {
            profile = new com.mojang.authlib.GameProfile(
                    net.minecraft.world.entity.player.Player.createPlayerUUID(profile.getName()), profile.getName());
        }

        final com.mojang.authlib.GameProfile fired = profile;
        final Thread thread = new Thread(() -> {
            try {
                preLogin(listener.server, listener.connection, fired);
            } catch (final Exception e) {
                // Paper は fireEvents の例外を全部受け、「Failed to verify username!」で切って例外を記録に出す
                listener.gameProfile = fired;
                listener.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0]);
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + fired.getName(), e);
            } finally {
                listener.shifuPreLogin = 2;
            }
        }, "User Authenticator (Shifu) #" + UNIQUE_THREAD_ID.incrementAndGet());
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(
                com.mojang.logging.LogUtils.getLogger()));
        thread.start();

        return false;
    }


// PlayerEvents.preLoginDeferred @1.16.2..1.16.5,1.17.1..1.18.1
    /**
     * AsyncPlayerPreLoginEvent を、handleAcceptedLogin の入口で別スレッドに出す
     * (1.20.1 以下の vanilla に startClientVerification は無い。1.20.2 から)。
     * Bukkit は主スレッドからの発火を IllegalStateException で弾くので、Paper の
     * 「User Authenticator」スレッドと同じく自分のスレッドで発火し、済むまで受け入れを見送る。
     * 見送っているあいだ vanilla の tick は毎回 handleAcceptedLogin を呼び直す。
     * 断られたときは {@link #preLogin} が接続を切っているので、以後は何もしない。
     *
     * @return 続けてよいか(発火が済んで許された)
     */
    public static boolean preLoginDeferred(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        if (listener.shifuPreLogin == 2) {
            return listener.connection.isConnected();
        }

        if (listener.shifuPreLogin == 1) {
            return false;
        }

        listener.shifuPreLogin = 1;
        // 平文のときは id がまだ無い。vanilla の createFakeProfile と同じ id を渡す
        com.mojang.authlib.GameProfile profile = listener.gameProfile;

        if (profile != null && !profile.isComplete()) {
            profile = new com.mojang.authlib.GameProfile(
                    net.minecraft.world.entity.player.Player.createPlayerUUID(profile.getName()), profile.getName());
        }

        final com.mojang.authlib.GameProfile fired = profile;
        final Thread thread = new Thread(() -> {
            try {
                preLogin(listener.server, listener.connection, fired);
            } catch (final Exception e) {
                // Paper は fireEvents の例外を全部受け、「Failed to verify username!」で切って例外を記録に出す
                listener.gameProfile = fired;
                listener.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0]);
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + fired.getName(), e);
            } finally {
                listener.shifuPreLogin = 2;
            }
        }, "User Authenticator (Shifu) #" + UNIQUE_THREAD_ID.incrementAndGet());
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(
                org.apache.logging.log4j.LogManager.getLogger()));
        thread.start();

        return false;
    }



// PlayerEvents.preLoginDeferred @1.17
    /**
     * AsyncPlayerPreLoginEvent を、handleAcceptedLogin の入口で別スレッドに出す
     * (1.20.1 以下の vanilla に startClientVerification は無い。1.20.2 から)。
     * Bukkit は主スレッドからの発火を IllegalStateException で弾くので、Paper の
     * 「User Authenticator」スレッドと同じく自分のスレッドで発火し、済むまで受け入れを見送る。
     * 見送っているあいだ vanilla の tick は毎回 handleAcceptedLogin を呼び直す。
     * 断られたときは {@link #preLogin} が接続を切っているので、以後は何もしない。
     *
     * @return 続けてよいか(発火が済んで許された)
     */
    public static boolean preLoginDeferred(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        if (listener.shifuPreLogin == 2) {
            return listener.connection.isConnected();
        }

        if (listener.shifuPreLogin == 1) {
            return false;
        }

        listener.shifuPreLogin = 1;
        // 平文のときは id がまだ無い。vanilla の createFakeProfile と同じ id を渡す
        com.mojang.authlib.GameProfile profile = listener.gameProfile;

        if (profile != null && !profile.isComplete()) {
            profile = new com.mojang.authlib.GameProfile(
                    net.minecraft.world.entity.player.Player.createPlayerUUID(profile.getName()), profile.getName());
        }

        final com.mojang.authlib.GameProfile fired = profile;
        final Thread thread = new Thread(() -> {
            try {
                preLogin(listener.server, listener.connection, fired);
            } catch (final Exception e) {
                // Paper は fireEvents の例外を全部受け、「Failed to verify username!」で切って例外を記録に出す
                listener.gameProfile = fired;
                listener.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0]);
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + fired.getName(), e);
            } finally {
                listener.shifuPreLogin = 2;
            }
        }, "User Authenticator (Shifu) #" + UNIQUE_THREAD_ID.incrementAndGet());
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(
                org.apache.logging.log4j.LogManager.getLogger()));
        thread.start();

        return false;
    }



// PlayerEvents.preLoginDeferred @..1.15.2
    /**
     * AsyncPlayerPreLoginEvent を、handleAcceptedLogin の入口で別スレッドに出す
     * (1.20.1 以下の vanilla に startClientVerification は無い。1.20.2 から)。
     * Bukkit は主スレッドからの発火を IllegalStateException で弾くので、Paper の
     * 「User Authenticator」スレッドと同じく自分のスレッドで発火し、済むまで受け入れを見送る。
     * 見送っているあいだ vanilla の tick は毎回 handleAcceptedLogin を呼び直す。
     * 断られたときは {@link #preLogin} が接続を切っているので、以後は何もしない。
     *
     * @return 続けてよいか(発火が済んで許された)
     */
    public static boolean preLoginDeferred(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        if (listener.shifuPreLogin == 2) {
            return listener.connection.isConnected();
        }

        if (listener.shifuPreLogin == 1) {
            return false;
        }

        listener.shifuPreLogin = 1;
        // 平文のときは id がまだ無い。vanilla の createFakeProfile と同じ id を渡す
        com.mojang.authlib.GameProfile profile = listener.gameProfile;

        if (profile != null && !profile.isComplete()) {
            profile = new com.mojang.authlib.GameProfile(
                    net.minecraft.world.entity.player.Player.createPlayerUUID(profile.getName()), profile.getName());
        }

        final com.mojang.authlib.GameProfile fired = profile;
        final Thread thread = new Thread(() -> {
            try {
                preLogin(listener.server, listener.connection, fired);
            } catch (final Exception e) {
                // Paper は fireEvents の例外を全部受け、「Failed to verify username!」で切って例外を記録に出す
                listener.gameProfile = fired;
                listener.disconnect(new net.minecraft.network.chat.TextComponent("Failed to verify username!"));
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + fired.getName(), e);
            } finally {
                listener.shifuPreLogin = 2;
            }
        }, "User Authenticator (Shifu) #" + UNIQUE_THREAD_ID.incrementAndGet());
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(
                org.apache.logging.log4j.LogManager.getLogger()));
        thread.start();

        return false;
    }


// PlayerEvents.preLoginDeferred @1.16.1
    /**
     * AsyncPlayerPreLoginEvent を、handleAcceptedLogin の入口で別スレッドに出す
     * (1.20.1 以下の vanilla に startClientVerification は無い。1.20.2 から)。
     * Bukkit は主スレッドからの発火を IllegalStateException で弾くので、Paper の
     * 「User Authenticator」スレッドと同じく自分のスレッドで発火し、済むまで受け入れを見送る。
     * 見送っているあいだ vanilla の tick は毎回 handleAcceptedLogin を呼び直す。
     * 断られたときは {@link #preLogin} が接続を切っているので、以後は何もしない。
     *
     * @return 続けてよいか(発火が済んで許された)
     */
    public static boolean preLoginDeferred(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        if (listener.shifuPreLogin == 2) {
            return listener.connection.isConnected();
        }

        if (listener.shifuPreLogin == 1) {
            return false;
        }

        listener.shifuPreLogin = 1;
        // 平文のときは id がまだ無い。vanilla の createFakeProfile と同じ id を渡す
        com.mojang.authlib.GameProfile profile = listener.gameProfile;

        if (profile != null && !profile.isComplete()) {
            profile = new com.mojang.authlib.GameProfile(
                    net.minecraft.world.entity.player.Player.createPlayerUUID(profile.getName()), profile.getName());
        }

        final com.mojang.authlib.GameProfile fired = profile;
        final Thread thread = new Thread(() -> {
            try {
                preLogin(listener.server, listener.connection, fired);
            } catch (final Exception e) {
                // Paper は fireEvents の例外を全部受け、「Failed to verify username!」で切って例外を記録に出す
                listener.gameProfile = fired;
                listener.disconnect(new net.minecraft.network.chat.TextComponent("Failed to verify username!"));
                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + fired.getName(), e);
            } finally {
                listener.shifuPreLogin = 2;
            }
        }, "User Authenticator (Shifu) #" + UNIQUE_THREAD_ID.incrementAndGet());
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(
                org.apache.logging.log4j.LogManager.getLogger()));
        thread.start();

        return false;
    }

// PlayerEvents.UNIQUE_THREAD_ID @..1.20.1
    private static final java.util.concurrent.atomic.AtomicInteger UNIQUE_THREAD_ID =
            new java.util.concurrent.atomic.AtomicInteger(0);

// PlayerEvents.preLogin @1.19.3
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.19.3):
     *   patches/server/0785-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0613-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:20(asBukkitMirror)、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:25(complete(true))、
     *   patches/server/0183-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.19.4
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.19.4):
     *   patches/server/Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/Player.setPlayerProfile-API.patch:33(asBukkitMirror)、
     *   patches/server/Player.setPlayerProfile-API.patch:38(complete(true))、
     *   patches/server/Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.20
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.20):
     *   patches/server/0769-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0599-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0182-Player.setPlayerProfile-API.patch:33(asBukkitMirror)、
     *   patches/server/0182-Player.setPlayerProfile-API.patch:38(complete(true))、
     *   patches/server/0181-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.20.1
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.20.1):
     *   patches/server/0764-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0597-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0182-Player.setPlayerProfile-API.patch:33(asBukkitMirror)、
     *   patches/server/0182-Player.setPlayerProfile-API.patch:38(complete(true))、
     *   patches/server/0181-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.channel.remoteAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.19.2
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.19.2):
     *   patches/server/0796-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0621-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0183-Player.setPlayerProfile-API.patch:20(asBukkitMirror)、
     *   patches/server/0183-Player.setPlayerProfile-API.patch:25(complete(true))、
     *   patches/server/0182-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), connection.hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.18.2
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.18.2):
     *   patches/server/Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/Player.setPlayerProfile-API.patch:17(asBukkitMirror)、
     *   patches/server/Player.setPlayerProfile-API.patch:22(complete(true))、
     *   patches/server/Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ(PlayerLoginEvent と同じ)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.19
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.19):
     *   patches/server/0832-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0637-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0181-Player.setPlayerProfile-API.patch:17(asBukkitMirror)、
     *   patches/server/0181-Player.setPlayerProfile-API.patch:22(complete(true))、
     *   patches/server/0180-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ(PlayerLoginEvent と同じ)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.19.1
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlibCopy} で写した値を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.19.1):
     *   patches/server/0831-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0636-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0181-Player.setPlayerProfile-API.patch:17(asBukkitMirror)、
     *   patches/server/0181-Player.setPlayerProfile-API.patch:22(complete(true))、
     *   patches/server/0180-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:23(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ(PlayerLoginEvent と同じ)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.18.1
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール, hostname)}。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、hostname は PlayerLoginEvent と同じ値、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.18.1):
     *   patches/server/0851-Added-getHostname-to-AsyncPlayerPreLoginEvent.patch:16(コンストラクタ)、
     *   patches/server/0648-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:17(asBukkitMirror)、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:23(complete(true))、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:24(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // このバージョンの hostname は Connection ではなく ServerLoginPacketListenerImpl が持つ(PlayerLoginEvent と同じ)
        final String hostname = connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login ? login.hostname : "";
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile), hostname);
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.16.5
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール)}。
     * このバージョンの API に hostname は無い。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.16.5):
     *   Spigot-Server-Patches/0725-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:22(コンストラクタ)、
     *   Spigot-Server-Patches/0725-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   Spigot-Server-Patches/0199-Player.setPlayerProfile-API.patch:26(asBukkitMirror)、
     *   Spigot-Server-Patches/0199-Player.setPlayerProfile-API.patch:32(complete(true))、
     *   Spigot-Server-Patches/0199-Player.setPlayerProfile-API.patch:33(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.17
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール)}。
     * このバージョンの API に hostname は無い。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.17):
     *   patches/server/0677-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:22(コンストラクタ)、
     *   patches/server/0677-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0186-Player.setPlayerProfile-API.patch:17(asBukkitMirror)、
     *   patches/server/0186-Player.setPlayerProfile-API.patch:23(complete(true))、
     *   patches/server/0186-Player.setPlayerProfile-API.patch:24(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.17.1
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール)}。
     * このバージョンの API に hostname は無い。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.17.1):
     *   patches/server/0672-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:22(コンストラクタ)、
     *   patches/server/0672-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0186-Player.setPlayerProfile-API.patch:17(asBukkitMirror)、
     *   patches/server/0186-Player.setPlayerProfile-API.patch:23(complete(true))、
     *   patches/server/0186-Player.setPlayerProfile-API.patch:24(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.18
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, rawAddress, UUID, プロフィール)}。
     * このバージョンの API に hostname は無い。
     * rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)、
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.18):
     *   patches/server/0652-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:22(コンストラクタ)、
     *   patches/server/0652-Add-raw-address-to-AsyncPlayerPreLoginEvent.patch:15(rawAddress)、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:17(asBukkitMirror)、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:23(complete(true))、
     *   patches/server/0184-Player.setPlayerProfile-API.patch:24(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // rawAddress は接続そのものの IP アドレス(プロキシの転送で差し替わる前)。PlayerLoginEvent の realAddress と同じ取り方
        final java.net.InetAddress rawAddress =
                connection.getRawAddress() instanceof java.net.InetSocketAddress real
                        && real.getAddress() != null
                        ? real.getAddress() : address;
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, rawAddress, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    } else {
                        connection.disconnect(PaperAdventure.asVanilla(sync.kickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        } else {
            connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.16.2
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.16.2):
     *   Spigot-Server-Patches/0201-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0202-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0202-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0202-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(sync.getKickMessage(), true)[0]);
                    } else {
                        connection.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(sync.getKickMessage(), true)[0]);
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0]);
        } else {
            connection.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0]);
        }

        return false;
    }

// PlayerEvents.preLogin @1.16.3
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.16.3):
     *   Spigot-Server-Patches/0199-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0200-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0200-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0200-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(sync.getKickMessage(), true)[0]);
                    } else {
                        connection.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(sync.getKickMessage(), true)[0]);
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0]);
        } else {
            connection.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0]);
        }

        return false;
    }

// PlayerEvents.preLogin @1.16.4
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.16.4):
     *   Spigot-Server-Patches/0198-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0199-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0199-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0199-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(sync.getKickMessage(), true)[0]);
                    } else {
                        connection.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(sync.getKickMessage(), true)[0]);
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        org.bukkit.craftbukkit.util.CraftChatMessage.fromString("Failed to verify username!", true)[0];

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0]);
        } else {
            connection.disconnect(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getKickMessage(), true)[0]);
        }

        return false;
    }

// PlayerEvents.preLogin @..1.14
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.14):
     *   Spigot-Server-Patches/0210-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0211-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0211-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0211-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    } else {
                        connection.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        new net.minecraft.network.chat.TextComponent("Failed to verify username!");

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        } else {
            connection.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.14.1..1.14.2
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置:
     *   Spigot-Server-Patches/0211-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0212-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0212-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0212-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    } else {
                        connection.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        new net.minecraft.network.chat.TextComponent("Failed to verify username!");

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        } else {
            connection.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.14.3
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.14.3):
     *   Spigot-Server-Patches/0209-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0210-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0210-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0210-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    } else {
                        connection.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        new net.minecraft.network.chat.TextComponent("Failed to verify username!");

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        } else {
            connection.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.14.4
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.14.4):
     *   Spigot-Server-Patches/0208-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0209-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0209-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0209-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    } else {
                        connection.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        new net.minecraft.network.chat.TextComponent("Failed to verify username!");

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        } else {
            connection.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.15..1.15.1
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置:
     *   Spigot-Server-Patches/0205-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0206-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0206-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0206-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    } else {
                        connection.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        new net.minecraft.network.chat.TextComponent("Failed to verify username!");

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        } else {
            connection.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.15.2
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.15.2):
     *   Spigot-Server-Patches/0203-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0204-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0204-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0204-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    } else {
                        connection.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        new net.minecraft.network.chat.TextComponent("Failed to verify username!");

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        } else {
            connection.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        }

        return false;
    }

// PlayerEvents.preLogin @1.16.1
    /**
     * AsyncPlayerPreLoginEvent。名前が決まって、世界に置く前。
     *
     * <p>ここを出さないと LuckPerms が権限を読み込めず、あとの
     * {@code PlayerLoginEvent} で参加を断る。呼ばれるのは {@link #preLoginDeferred} が立てた
     * スレッド(「User Authenticator (Shifu) #n」)で、主スレッドではない。
     *
     * <p>作り方は Paper と同じにする。コンストラクタは {@code (名前, IP アドレス, UUID, プロフィール)}。
     * このバージョンの API に rawAddress と hostname は無い。
     * プロフィールは login のプロフィールの mirror({@code CraftPlayerProfile.asBukkitMirror})。
     * 発火のあとプロフィールを読み戻し、プラグインが名前・UUID・プロパティを変えていたら {@code complete(true)} で
     * 欠けを埋め、{@code asAuthlib} で取り出した値(写さない)を login の gameProfile に入れる。
     * PlayerPreLoginEvent にもその名前と UUID を渡す。
     * {@code complete(true)} は Paper と同じく、プラグインが変えていなくても通す。それで値が変われば、変えられたときと
     * 同じに扱う。どれも変わらなければ vanilla のプロフィールのまま進む。
     * 読んだ位置(Paper 1.16.1):
     *   Spigot-Server-Patches/0201-Ability-to-change-PlayerProfile-in-AsyncPreLoginEven.patch:35(コンストラクタ)、
     *   Spigot-Server-Patches/0202-Player.setPlayerProfile-API.patch:39(asBukkitMirror)、
     *   Spigot-Server-Patches/0202-Player.setPlayerProfile-API.patch:45(complete(true))、
     *   Spigot-Server-Patches/0202-Player.setPlayerProfile-API.patch:46(読み戻し)
     *
     * @return 続けてよいか
     */
    public static boolean preLogin(final net.minecraft.server.MinecraftServer server,
                                   final net.minecraft.network.Connection connection,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!ShifuEvents.listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        // プラグインが変えたかを、出したあとに比べるための写し
        final com.destroystokyo.paper.profile.PlayerProfile before =
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(profile);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent event = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                profile.getName(), address, profile.getId(),
                com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitMirror(profile));
        event.callEvent();

        // 読み戻し。Paper と同じくいつも欠けを埋め、値が変わっていたらその値で login を進める
        final com.destroystokyo.paper.profile.PlayerProfile after = event.getPlayerProfile();
        after.complete(true);

        final boolean changed = !preLoginSameProfile(before, after);

        final com.mojang.authlib.GameProfile accepted =
                changed ? com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlib(after) : profile;

        org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result result = event.getLoginResult();

        // 旧 API の同期イベント。主スレッドへ渡して待つ(Paper と同じ)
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
                        // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
                        login.gameProfile = accepted;
                        login.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    } else {
                        connection.disconnect(new net.minecraft.network.chat.TextComponent(sync.getKickMessage()));
                    }

                    return false;
                }
            } catch (final InterruptedException | java.util.concurrent.ExecutionException failed) {
                // Paper はここで投げ、呼び元が「Failed to verify username!」で切って例外を記録に出す
                final net.minecraft.network.chat.Component reason =
                        new net.minecraft.network.chat.TextComponent("Failed to verify username!");

                if (connection.getPacketListener()
                        instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
                    login.gameProfile = accepted;
                    login.disconnect(reason);
                } else {
                    connection.disconnect(reason);
                }

                org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
                        "Exception verifying " + accepted.getName(), failed);

                return false;
            }

            return preLoginAccepted(connection, accepted, changed);
        }

        if (result == org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return preLoginAccepted(connection, accepted, changed);
        }

        if (connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            // 記録の GameProfile に UUID を入れる。Paper は発火の前に入れている(initUUID)
            login.gameProfile = accepted;
            login.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        } else {
            connection.disconnect(new net.minecraft.network.chat.TextComponent(event.getKickMessage()));
        }

        return false;
    }

// PlayerEvents.preLoginSameProfile @..1.21.1
    /**
     * 名前・UUID・プロパティ(名前、値、署名)が同じか。CraftPlayerProfile の {@code getProperties().contains} は
     * 名前しか見ないので、HashSet に移して ProfileProperty の equals で比べる。
     */
    private static boolean preLoginSameProfile(final com.destroystokyo.paper.profile.PlayerProfile a,
                                               final com.destroystokyo.paper.profile.PlayerProfile b) {
        return java.util.Objects.equals(a.getId(), b.getId()) && java.util.Objects.equals(a.getName(), b.getName())
                && new java.util.HashSet<>(a.getProperties()).equals(new java.util.HashSet<>(b.getProperties()));
    }

// PlayerEvents.PRE_LOGIN_REDO @1.20.2..1.21.1
    /** {@link #preLoginAccepted} が vanilla の続きへ入り直しているあいだ、その呼び出しに渡したプロフィール。 */
    private static final ThreadLocal<com.mojang.authlib.GameProfile> PRE_LOGIN_REDO = new ThreadLocal<>();

// PlayerEvents.PRE_LOGIN_THREADS @1.20.2..1.21.1
    /** netty のスレッドで呼ばれたときに立てるスレッドの番号。 */
    private static final java.util.concurrent.atomic.AtomicInteger PRE_LOGIN_THREADS =
            new java.util.concurrent.atomic.AtomicInteger();

// PlayerEvents.PRE_LOGIN_OWN @1.20.2..1.21.1
    /** preLoginFire が netty のスレッドから立てたスレッドの中で TRUE。オンライン認証の道と見分ける。 */
    private static final ThreadLocal<Boolean> PRE_LOGIN_OWN = new ThreadLocal<>();

// PlayerEvents.preLoginAccepted @1.20.2..1.21.1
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

// PlayerEvents.preLoginAccepted @..1.20.1
    /**
     * AsyncPlayerPreLoginEvent が通ったあと。プラグインがプロフィールを変えていたら login の gameProfile に入れる
     * (vanilla の handleAcceptedLogin がそれで進む)。変えていなければ何もしない。
     *
     * @return いつも true(続けてよい)
     */
    private static boolean preLoginAccepted(final net.minecraft.network.Connection connection,
                                            final com.mojang.authlib.GameProfile accepted, final boolean changed) {
        if (changed && connection.getPacketListener()
                instanceof net.minecraft.server.network.ServerLoginPacketListenerImpl login) {
            login.gameProfile = accepted;
        }

        return true;
    }


// PlayerEvents.useUnknownEntity @1.20.1..1.21.1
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


// PlayerEvents.useUnknownEntity @1.19.2..1.19.4
    /**
     * PlayerUseUnknownEntityEvent。相手が見つからないまま触ったとき。
     *
     * <p>1.19.4 のコンストラクタは触った位置を取らない。
     */
    public static void useUnknownEntity(final ServerPlayer player,
                                        final net.minecraft.network.protocol.game.ServerboundInteractPacket packet,
                                        final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent(player.getBukkitEntity(),
                packet.getEntityId(), packet.isAttack(),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand)).callEvent();
    }


// PlayerEvents.useUnknownEntity @1.20
    /**
     * PlayerUseUnknownEntityEvent。相手が見つからないまま触ったとき。
     *
     * <p>1.20 のコンストラクタは触った位置を取らない。
     */
    public static void useUnknownEntity(final ServerPlayer player,
                                        final net.minecraft.network.protocol.game.ServerboundInteractPacket packet,
                                        final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent(player.getBukkitEntity(),
                packet.getEntityId(), packet.isAttack(),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand)).callEvent();
    }


// PlayerEvents.useUnknownEntity @..1.19.1
    /**
     * PlayerUseUnknownEntityEvent。相手が見つからないまま触ったとき。
     *
     * <p>1.19.4 のコンストラクタは触った位置を取らない。
     */
    public static void useUnknownEntity(final ServerPlayer player,
                                        final net.minecraft.network.protocol.game.ServerboundInteractPacket packet,
                                        final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent(player.getBukkitEntity(),
                packet.getEntityId(), packet.isAttack(),
                ShifuEvents.hand(hand)).callEvent();
    }


// PlayerEvents.initialSpawn @1.21
    /**
     * PlayerSpawnLocationEvent。出る場所が決まった直後。プラグインが直した場所へ移す。
     * 1.21 の Paper は子の PlayerInitialSpawnEvent を外し、PlayerSpawnLocationEvent を直に出す
     * (読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271)。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.21): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2130(moveTo)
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


// PlayerEvents.initialSpawn @1.21.1
    /**
     * PlayerSpawnLocationEvent。出る場所が決まった直後。プラグインが直した場所へ移す。
     * 1.21 の Paper は子の PlayerInitialSpawnEvent を外し、PlayerSpawnLocationEvent を直に出す
     * (読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271)。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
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


// PlayerEvents.initialSpawn @1.17
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡して体の向きへ書き戻し、Paper の moveTo は頭の向きを
     * 揃えないので、Paper では新しいプレイヤーが乱数の向きで出る。
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.17.1
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.17.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:245(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1784(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.18
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.18): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:245(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1777(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.18.1
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.18.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:249(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1784(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.18.2
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.18.2): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:249(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1790(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.19
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.19): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:251(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1879(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.19.1
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.19.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:252(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1874(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.19.2
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.19.2): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:254(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1888(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.19.3
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.19.3): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:248(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1904(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.19.4
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.19.4): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:256(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:1849(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.20
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.20): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:263(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2030(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.20.1
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.20.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:263(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2044(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.20.2
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.20.2): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:272(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2060(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.20.4
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.20.4): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2078(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.20.5
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.20.5): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2133(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.20.6
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code getYRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡すが、Paper の moveTo は頭の向きも体の向きに
     * 揃えるので、渡す yaw は体の向きと同じになる。
     * 読んだ位置(Paper 1.20.6): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:271(PlayerSpawnLocationEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java:2132(moveTo)
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot()));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.15.2..1.16.5
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code yRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡して体の向きへ書き戻し、Paper の moveTo は頭の向きを
     * 揃えないので、Paper では新しいプレイヤーが乱数の向きで出る。
     */
    public static void initialSpawn(final ServerPlayer player) {
        if (!ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                        player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot));
        event.callEvent();

        final org.bukkit.Location to = event.getSpawnLocation();

        if (to == null || to.getWorld() != bukkit.getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }


// PlayerEvents.initialSpawn @1.15
    /**
     * PlayerInitialSpawnEvent と PlayerSpawnLocationEvent。出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code yRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * PlayerInitialSpawnEvent には Paper も体の向き(yRot)を渡す。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡して体の向きへ書き戻し、Paper の moveTo は頭の向きを
     * 揃えないので、Paper では新しいプレイヤーが乱数の向きで出る。
     * 読んだ位置(Paper 1.15): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:172(PlayerInitialSpawnEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:194(PlayerSpawnLocationEvent)
     */
    public static void initialSpawn(final ServerPlayer player) {
        // 1.15.1 の Paper は PlayerInitialSpawnEvent と Spigot の PlayerSpawnLocationEvent を別々に出す
        // (PlayerInitialSpawnEvent は PlayerSpawnLocationEvent を継がない)。同じ順で 2 つ出す
        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent event =
                    new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }

        if (ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                    new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }
    }


// PlayerEvents.initialSpawn @1.15.1
    /**
     * PlayerInitialSpawnEvent と PlayerSpawnLocationEvent。出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code yRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * PlayerInitialSpawnEvent には Paper も体の向き(yRot)を渡す。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡して体の向きへ書き戻し、Paper の moveTo は頭の向きを
     * 揃えないので、Paper では新しいプレイヤーが乱数の向きで出る。
     * 読んだ位置(Paper 1.15.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:172(PlayerInitialSpawnEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:194(PlayerSpawnLocationEvent)
     */
    public static void initialSpawn(final ServerPlayer player) {
        // 1.15.1 の Paper は PlayerInitialSpawnEvent と Spigot の PlayerSpawnLocationEvent を別々に出す
        // (PlayerInitialSpawnEvent は PlayerSpawnLocationEvent を継がない)。同じ順で 2 つ出す
        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent event =
                    new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }

        if (ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                    new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }
    }


// PlayerEvents.initialSpawn @..1.14.2
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code yRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * PlayerInitialSpawnEvent には Paper も体の向き(yRot)を渡す。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡して体の向きへ書き戻し、Paper の moveTo は頭の向きを
     * 揃えないので、Paper では新しいプレイヤーが乱数の向きで出る。
     * 読んだ位置: Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:171(PlayerInitialSpawnEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:195(PlayerSpawnLocationEvent)
     */
    public static void initialSpawn(final ServerPlayer player) {
        // 1.14.4 の Paper は PlayerInitialSpawnEvent と Spigot の PlayerSpawnLocationEvent を別々に出す
        // (PlayerInitialSpawnEvent は PlayerSpawnLocationEvent を継がない)。同じ順で 2 つ出す
        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent event =
                    new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.x, player.y, player.z, player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }

        if (ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                    new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.x, player.y, player.z, player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }
    }


// PlayerEvents.initialSpawn @1.14.3
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code yRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * PlayerInitialSpawnEvent には Paper も体の向き(yRot)を渡す。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡して体の向きへ書き戻し、Paper の moveTo は頭の向きを
     * 揃えないので、Paper では新しいプレイヤーが乱数の向きで出る。
     * 読んだ位置(Paper 1.14.3): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:172(PlayerInitialSpawnEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:196(PlayerSpawnLocationEvent)
     */
    public static void initialSpawn(final ServerPlayer player) {
        // 1.14.4 の Paper は PlayerInitialSpawnEvent と Spigot の PlayerSpawnLocationEvent を別々に出す
        // (PlayerInitialSpawnEvent は PlayerSpawnLocationEvent を継がない)。同じ順で 2 つ出す
        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent event =
                    new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.x, player.y, player.z, player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }

        if (ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                    new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.x, player.y, player.z, player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }
    }


// PlayerEvents.initialSpawn @1.14.4
    /**
     * PlayerInitialSpawnEvent(親は PlayerSpawnLocationEvent)。
     * 出る場所が決まった直後。プラグインが直した場所へ移す。
     *
     * <p>世界をまたぐ差し替えには対応していない。vanilla の
     * {@code setServerLevel} はもう済んでいて、そこを戻すと
     * ツリーの中の並びが変わる。
     *
     * <p>場所の yaw は頭の向き({@code getLocation} の yaw)ではなく体の向き({@code yRot})にする。新しいプレイヤー
     * (保存データ無し)は頭の向きが LivingEntity のコンストラクタの乱数のまま残っていて、変えられていなくても書き戻すと
     * 体の向きが変わり、登録があるだけで vanilla と違う向きになっていた。
     * PlayerInitialSpawnEvent には Paper も体の向き(yRot)を渡す。
     * Paper は PlayerSpawnLocationEvent に getLocation を渡して体の向きへ書き戻し、Paper の moveTo は頭の向きを
     * 揃えないので、Paper では新しいプレイヤーが乱数の向きで出る。
     * 読んだ位置(Paper 1.14.4): Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:172(PlayerInitialSpawnEvent)、
     *   Paper-Server の HEAD:src/main/java/net/minecraft/server/players/PlayerList.java:196(PlayerSpawnLocationEvent)
     */
    public static void initialSpawn(final ServerPlayer player) {
        // 1.14.4 の Paper は PlayerInitialSpawnEvent と Spigot の PlayerSpawnLocationEvent を別々に出す
        // (PlayerInitialSpawnEvent は PlayerSpawnLocationEvent を継がない)。同じ順で 2 つ出す
        if (ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent event =
                    new com.destroystokyo.paper.event.player.PlayerInitialSpawnEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.x, player.y, player.z, player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }

        if (ShifuEvents.listening(org.spigotmc.event.player.PlayerSpawnLocationEvent.getHandlerList())) {
            final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
            final org.spigotmc.event.player.PlayerSpawnLocationEvent event =
                    new org.spigotmc.event.player.PlayerSpawnLocationEvent(bukkit, new org.bukkit.Location(bukkit.getWorld(),
                            player.x, player.y, player.z, player.yRot, player.xRot));
            event.callEvent();
            moveToSpawn(player, event.getSpawnLocation());
        }
    }


// PlayerEvents.recipeBookClick @1.21..1.21.1
    /**
     * PlayerRecipeBookClickEvent。レシピ本から並べる直前。Paper と同じく com.destroystokyo のイベントを出し、
     * org.bukkit のイベントに登録があればそちらにも渡す。
     *
     * <p>プラグインがレシピか「全部並べる」を変えたら、その内容でここで並べて false を返す(呼ぶ側は vanilla の行を飛ばす)。
     * イベントの中で画面が閉じられたら並べない(Paper と同じ)。
     *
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


// PlayerEvents.recipeBookClick @1.20.2..1.20.6
    /**
     * PlayerRecipeBookClickEvent。レシピ本から並べる直前。Paper と同じく com.destroystokyo のイベントを出し、
     * org.bukkit のイベントに登録があればそちらにも渡す。
     *
     * <p>プラグインがレシピか「全部並べる」を変えたら、その内容でここで並べて false を返す(呼ぶ側は vanilla の行を飛ばす)。
     * イベントの中で画面が閉じられたら並べない(Paper と同じ)。
     *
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

        if (!(player.containerMenu instanceof net.minecraft.world.inventory.RecipeBookMenu<?>)) {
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


// PlayerEvents.recipeBookClick @1.20.1
    /**
     * PlayerRecipeBookClickEvent。レシピ本から並べる直前。Paper と同じく com.destroystokyo のイベントを出し、
     * org.bukkit のイベントに登録があればそちらにも渡す。
     *
     * <p>プラグインがレシピか「全部並べる」を変えたら、その内容でここで並べて false を返す(呼ぶ側は vanilla の行を飛ばす)。
     * イベントの中で画面が閉じられたら並べない(Paper と同じ)。
     *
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

        if (!(player.containerMenu instanceof net.minecraft.world.inventory.RecipeBookMenu<?>)) {
            return false;
        }

        final net.minecraft.resources.ResourceLocation chosen = org.bukkit.craftbukkit.util.CraftNamespacedKey.toMinecraft(key);
        if (chosen.equals(recipe) && all == makeAll) {
            return true;
        }

        final boolean placeAll = all;
        player.server.getRecipeManager().byKey(chosen).ifPresent(holder ->
                ((net.minecraft.world.inventory.RecipeBookMenu) player.containerMenu).handlePlacement(placeAll, (net.minecraft.world.item.crafting.Recipe<?>) holder, player));
        return false;
    }


// PlayerEvents.recipeBookClick @1.15.2..1.20
    /** PlayerRecipeBookClickEvent。レシピ本から並べる直前。 */
    public static boolean recipeBookClick(final ServerPlayer player,
                                          final net.minecraft.resources.ResourceLocation recipe,
                                          final boolean makeAll) {
        if (!ShifuEvents.listening(
                com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent(player.getBukkitEntity(),
                org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(recipe), makeAll).callEvent();
    }

// PlayerEvents.moveToSpawn @1.15..1.15.1
    /** 参加の位置を差し替える。別の世界への差し替えは通さない。 */
    private static void moveToSpawn(final ServerPlayer player, final org.bukkit.Location to) {
        if (to == null || to.getWorld() != player.getBukkitEntity().getWorld()) {
            return;
        }

        player.setPosRaw(to.getX(), to.getY(), to.getZ());
        player.setRot(to.getYaw(), to.getPitch());
    }

// PlayerEvents.moveToSpawn @..1.14.4
    /** 参加の位置を差し替える。Paper 1.14.4 と同じくフィールドに直に入れる。別の世界への差し替えは通さない。 */
    private static void moveToSpawn(final ServerPlayer player, final org.bukkit.Location to) {
        if (to == null || to.getWorld() != player.getBukkitEntity().getWorld()) {
            return;
        }

        player.x = to.getX();
        player.y = to.getY();
        player.z = to.getZ();
        player.yRot = to.getYaw();
        player.xRot = to.getPitch();
    }



// PlayerEvents.handshake @..1.14.4
    /**
     * handleIntention の頭(patches/events/generated の rule)。何もしない。
     *
     * <p>PlayerHandshakeEvent と BungeeCord の転送は {@link ProxyForwarding#handshake} が、Paper と同じく
     * login の listener を置いた直後に出す(patches/events/proxy.rules)。ここは状態の問い合わせ(STATUS)でも通り、
     * Paper はそこでは出さない。rule は足すだけにしているので、呼び出しは残して中身を空にした。
     *
     * @return いつも true(vanilla の行へ進む)
     */
    public static boolean handshake(final net.minecraft.network.Connection connection, final String hostName) {
        return true;
    }


// PlayerEvents.handshake @1.15..1.21.1
    /**
     * handleIntention の頭(patches/events/generated の rule)。何もしない。
     *
     * <p>PlayerHandshakeEvent と BungeeCord の転送は {@link ProxyForwarding#handshake} が、Paper と同じく
     * login の listener を置いた直後に出す(patches/events/proxy.rules)。ここは状態の問い合わせ(STATUS)でも通り、
     * Paper はそこでは出さない。rule は足すだけにしているので、呼び出しは残して中身を空にした。
     *
     * @return いつも true(vanilla の行へ進む)
     */
    public static boolean handshake(final net.minecraft.network.Connection connection, final String hostName) {
        return true;
    }


// PlayerEvents.readyArrow @..1.21.1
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

// PlayerEvents.readyArrowHeld @1.19..1.21.1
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


// PlayerEvents.failMove @1.20.1..1.21.1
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


// PlayerEvents.failMoveLogWarning @1.20.1..1.21.1
    /** 直前の {@link #failMove} が許さなかったときの、プラグインの getLogWarning。読んだら true に戻す。 */
    private static boolean failMoveLogWarning = true;

// PlayerEvents.failMoveLogWarning @1.20.1..1.21.1
    /**
     * 許されなかった移動の警告を出すか(Paper の getLogWarning)。{@link #failMove} の直後に読む。
     * 読むと控えを true に戻す。failMove を置く rule が当たらずに読み出しだけが残っても、
     * 前の packet の控えを引き継がず、vanilla と同じく警告を出す。
     */
    public static boolean failMoveLogWarning() {
        final boolean log = failMoveLogWarning;
        failMoveLogWarning = true;

        return log;
    }


// PlayerEvents.clippedIntoBlock @1.20.4..1.21.1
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


// PlayerEvents.clippedIntoBlock @1.20.1..1.20.2
    /**
     * PlayerFailMoveEvent(CLIPPED_INTO_BLOCK)。handleMovePlayer の、移動を当てるかの条件の最後の項を包む
     * (patches/expr/fail-move-clip.rules)。前の項(noPhysics、isSleeping)が真なら呼ばれない。
     * 偽なら vanilla は packet を受ける前の場所へ戻すので、ここで出す。許されたら true を返して移動を当てる
     * (Paper と同じ)。
     *
     * <p>このバージョンの Paper は、動きがおかしい(MOVED_WRONGLY を許さなかった)ときは出さずに戻すので、
     * そのときは出さない。
     *
     * @return 移動を当てるか。登録が無ければ渡された値
     */
    public static boolean clippedIntoBlock(final boolean allowMovement, final boolean movedWrongly,
                                           final ServerPlayer player,
                                           final double toX, final double toY, final double toZ,
                                           final float toYaw, final float toPitch) {
        if (allowMovement || movedWrongly) {
            return allowMovement;
        }

        final io.papermc.paper.event.player.PlayerFailMoveEvent event = fireFailMove(player,
                io.papermc.paper.event.player.PlayerFailMoveEvent.FailReason.CLIPPED_INTO_BLOCK, false,
                toX, toY, toZ, toYaw, toPitch);

        return event != null && event.isAllowed();
    }


// PlayerEvents.fireFailMove @1.20.1..1.21.1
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
// @..1.20


// @1.17..1.20
    // PlayerFailMoveEvent は Paper API に無い
// @end


// PlayerEvents.trackEntity @1.19.2..1.21.1
    /** PlayerTrackEntityEvent。相手が見えるようになる直前。 */
    public static boolean trackEntity(final ServerPlayer player, final net.minecraft.world.entity.Entity entity) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerTrackEntityEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerTrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }

// PlayerEvents.untrackEntity @1.19.2..1.21.1
    /** PlayerUntrackEntityEvent。相手が見えなくなった直後。取り消しは無い。 */
    public static void untrackEntity(final ServerPlayer player, final net.minecraft.world.entity.Entity entity) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerUntrackEntityEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerUntrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }


// PlayerEvents.asyncTabComplete @1.20.6..1.21.1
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
// @..1.16.5
    // PlayerFailMoveEvent は Paper API に無い(呼ぶ所は無かった)
// @..1.19.1


// @1.19..1.19.1
    // PlayerTrackEntityEvent と PlayerUntrackEntityEvent は Paper API に無い
// @..1.18.2
    // PlayerTrackEntityEvent は Paper API に無い

    // PlayerUntrackEntityEvent は Paper API に無い
// @end


// PlayerEvents.asyncTabComplete @1.16.5..1.20.5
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

        final com.mojang.brigadier.suggestion.Suggestions suggestions = builder.buildFuture().join();

        // AsyncPlayerSendSuggestionsEvent。プラグインが出した候補を送る直前(Paper も同じ経路で出す)
        if (listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent.getHandlerList())) {
            final com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent send =
                    new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent(
                            player.getBukkitEntity(), suggestions, packet.getCommand());
            send.setCancelled(suggestions.isEmpty());

            if (send.callEvent()) {
                listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(
                        packet.getId(), send.getSuggestions()));
            }

            return false;
        }

        listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(packet.getId(), suggestions));

        return false;
    }


// PlayerEvents.merchantPurchase @1.17.1..1.21.1
    /**
     * PlayerTradeEvent(村人)と PlayerPurchaseEvent(Bukkit の API で作った商人)。取引を確定する直前。
     *
     * <p>差し替えた取引({@code setTrade})はここで返す。経験値を渡すか・使用回数を増やすかの指定は、
     * Paper は {@code processTrade} の引数で渡すが、vanilla の {@code notifyTrade} の署名は変えられないので使っていない。
     *
     * <p>取り消されたら null を返す。呼び出し側の {@code if (merchantOffer != null)} が
     * まるごと飛ぶので、取引も経験値も起きない。
     *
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


// PlayerEvents.merchantPurchase @1.16.5..1.17
    /**
     * PlayerPurchaseEvent。Bukkit の API で作った商人から買うとき、取引の直前。
     *
     * <p>村人は {@code AbstractVillager.notifyTrade} で PlayerTradeEvent を出している。
     * ここで出すのは、村人でない商人(CraftMerchantCustom)の分だけ。
     *
     * <p>取り消されたら null を返す。呼び出し側の {@code if (merchantOffer != null)} が
     * まるごと飛ぶので、取引も経験値も起きない。
     *
     */
    public static net.minecraft.world.item.trading.MerchantOffer merchantPurchase(
            final net.minecraft.world.item.trading.MerchantOffer offer,
            final net.minecraft.world.item.trading.Merchant merchant,
            final net.minecraft.world.entity.player.Player player,
            final net.minecraft.world.item.ItemStack taken) {
        if (offer == null
                || !(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !(merchant instanceof org.bukkit.craftbukkit.inventory.CraftMerchantCustom.MinecraftMerchant)
                || !listening(io.papermc.paper.event.player.PlayerPurchaseEvent.getHandlerList())) {
            return offer;
        }

        final io.papermc.paper.event.player.PlayerPurchaseEvent event =
                new io.papermc.paper.event.player.PlayerPurchaseEvent(serverPlayer.getBukkitEntity(),
                        offer.asBukkit(), false, true);

        if (!event.callEvent()) {
            taken.setCount(0);
            event.getPlayer().updateInventory();

            return null;
        }

        return org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(event.getTrade()).toMinecraft();
    }

// PlayerEvents.sendSuggestions @1.21..1.21.1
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
// @1.20..1.20.6

// @end


// PlayerEvents.asyncTabComplete @1.16.1..1.16.4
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
                        player.getBukkitEntity(), new java.util.ArrayList<>(), packet.getCommand(), true, null);
        event.callEvent();

        if (!event.isHandled()) {
            return !event.isCancelled();
        }

        if (event.isCancelled() || event.getCompletions().isEmpty()) {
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

        for (final String one : event.getCompletions()) {
            builder.suggest(one);
        }

        final com.mojang.brigadier.suggestion.Suggestions suggestions = builder.buildFuture().join();

        // AsyncPlayerSendSuggestionsEvent。プラグインが出した候補を送る直前(Paper も同じ経路で出す)
        if (listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent.getHandlerList())) {
            final com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent send =
                    new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent(
                            player.getBukkitEntity(), suggestions, packet.getCommand());
            send.setCancelled(suggestions.isEmpty());

            if (send.callEvent()) {
                listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(
                        packet.getId(), send.getSuggestions()));
            }

            return false;
        }

        listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(packet.getId(), suggestions));

        return false;
    }


// PlayerEvents.asyncTabComplete @1.15.2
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
                new com.destroystokyo.paper.event.server.AsyncTabCompleteEvent(player.getBukkitEntity(),
                        com.google.common.collect.ImmutableList.of(), packet.getCommand(), true, null);
        event.callEvent();

        if (!event.isHandled()) {
            return !event.isCancelled();
        }

        if (event.isCancelled() || event.getCompletions().isEmpty()) {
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

        for (final String one : event.getCompletions()) {
            final Integer number = com.google.common.primitives.Ints.tryParse(one);

            if (number != null) {
                builder.suggest(number);
            } else {
                builder.suggest(one);
            }
        }

        final com.mojang.brigadier.suggestion.Suggestions suggestions = builder.buildFuture().join();

        // AsyncPlayerSendSuggestionsEvent。プラグインが出した候補を送る直前(Paper も同じ経路で出す)
        if (listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent.getHandlerList())) {
            final com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent send =
                    new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent(
                            player.getBukkitEntity(), suggestions, packet.getCommand());
            send.setCancelled(suggestions.isEmpty());

            if (send.callEvent()) {
                listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(
                        packet.getId(), send.getSuggestions()));
            }

            return false;
        }

        listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(packet.getId(), suggestions));

        return false;
    }


// PlayerEvents.asyncTabComplete @..1.15.1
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
                new com.destroystokyo.paper.event.server.AsyncTabCompleteEvent(player.getBukkitEntity(),
                        com.google.common.collect.ImmutableList.of(), packet.getCommand(), true, null);
        event.callEvent();

        if (!event.isHandled()) {
            return !event.isCancelled();
        }

        if (event.isCancelled() || event.getCompletions().isEmpty()) {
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

        for (final String one : event.getCompletions()) {
            final Integer number = com.google.common.primitives.Ints.tryParse(one);

            if (number != null) {
                builder.suggest(number);
            } else {
                builder.suggest(one);
            }
        }

        listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(
                packet.getId(), builder.buildFuture().join()));

        return false;
    }



// PlayerEvents.blockDestroy @..1.15.2
    /**
     * BlockDestroyEvent。壊す効果の前。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     * 1.19.4 の API は (block, newState, willDrop) の 3 引数。
     */
    public static com.destroystokyo.paper.event.block.BlockDestroyEvent blockDestroy(
            final Level level, final BlockPos pos, final BlockState state, final FluidState fluid, final boolean drop) {
        if (!listening(com.destroystokyo.paper.event.block.BlockDestroyEvent.getHandlerList())) {
            return null;
        }

        final com.destroystokyo.paper.event.block.BlockDestroyEvent event = new com.destroystokyo.paper.event.block.BlockDestroyEvent(
                CraftBlock.at(level, pos), org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(fluid.createLegacyBlock()), drop);
        event.callEvent();

        return event;
    }


// PlayerEvents.blockDestroy @1.16.1..1.19.4
    /**
     * BlockDestroyEvent。壊す効果の前。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     * 1.19.4 の API は (block, newState, willDrop) の 3 引数。
     */
    public static com.destroystokyo.paper.event.block.BlockDestroyEvent blockDestroy(
            final Level level, final BlockPos pos, final BlockState state, final FluidState fluid, final boolean drop) {
        if (!listening(com.destroystokyo.paper.event.block.BlockDestroyEvent.getHandlerList())) {
            return null;
        }

        final com.destroystokyo.paper.event.block.BlockDestroyEvent event = new com.destroystokyo.paper.event.block.BlockDestroyEvent(
                CraftBlock.at(level, pos), org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(fluid.createLegacyBlock()), drop);
        event.callEvent();

        return event;
    }

// PlayerEvents.destroyEffect @1.16.1..1.19.4
    /** 壊す効果を、イベントの値で出す(vanilla の行の代わり)。 */
    public static void destroyEffect(final Level level, final BlockPos pos, final BlockState state,
                                     final com.destroystokyo.paper.event.block.BlockDestroyEvent event) {
        if (!event.playEffect() || state.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) {
            return;
        }

        level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
    }

// PlayerEvents.destroyEffect @..1.15.2
    /**
     * 壊す効果を、イベントの値で出す(vanilla の行の代わり)。
     *
     * <p>vanilla の destroyBlock は火でも効果を出す(火を除くのは 1.16 から)。
     */
    public static void destroyEffect(final Level level, final BlockPos pos, final BlockState state,
                                     final com.destroystokyo.paper.event.block.BlockDestroyEvent event) {
        if (!event.playEffect()) {
            return;
        }

        level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
    }
// @..1.20.6
    // ------------------------------------------------------------ 1.20.6 の系統で抜けていた発火
// @end

// PlayerEvents.unknownCommand @1.16.5..1.20.6
    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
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

// PlayerEvents.unknownCommand @1.16.1..1.16.4
    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
     */
    public static void unknownCommand(final CommandSourceStack sender, final String commandString,
                                      final CommandSyntaxException e, final MutableComponent context) {
        // 1.16.4 の Paper の文は String(Adventure は 1.16.5 から)。vanilla の 2 つの文を改行でつないで渡す
        final MutableComponent message = ComponentUtils.fromMessage(e.getRawMessage()).copy();

        if (context != null) {
            message.append(new net.minecraft.network.chat.TextComponent("\n")).append(context);
        }

        final org.bukkit.event.command.UnknownCommandEvent event = new org.bukkit.event.command.UnknownCommandEvent(
                sender.getBukkitSender(), commandString,
                org.spigotmc.SpigotConfig.unknownCommandMessage.isEmpty() ? null
                        : org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(message));
        org.bukkit.Bukkit.getServer().getPluginManager().callEvent(event);

        if (event.getMessage() != null) {
            for (Component line : org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getMessage(), true)) {
                sender.sendFailure(line);
            }
        }
    }

// PlayerEvents.unknownCommand @..1.15.2
    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
     */
    public static void unknownCommand(final CommandSourceStack sender, final String commandString,
                                      final CommandSyntaxException e, final Component context) {
        // 1.15.2 の Paper の文は String(Adventure は 1.16.5 から)。vanilla の 2 つの文を改行でつないで渡す。
        // 生の失敗文は例外の型が持つ Component のことがあるので、写してからつなぐ
        final Component message = ComponentUtils.fromMessage(e.getRawMessage()).deepCopy();

        if (context != null) {
            message.append(new net.minecraft.network.chat.TextComponent("\n")).append(context);
        }

        final org.bukkit.event.command.UnknownCommandEvent event = new org.bukkit.event.command.UnknownCommandEvent(
                sender.getBukkitSender(), commandString,
                org.spigotmc.SpigotConfig.unknownCommandMessage.isEmpty() ? null
                        : org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(message));
        org.bukkit.Bukkit.getServer().getPluginManager().callEvent(event);

        if (event.getMessage() != null) {
            for (Component line : org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getMessage(), true)) {
                sender.sendFailure(line);
            }
        }
    }

// PlayerEvents.jump @1.20..1.20.6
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

// PlayerEvents.jump @1.17..1.19.4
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
        final Location to = new Location(player.getLevel().getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);
        final com.destroystokyo.paper.event.player.PlayerJumpEvent event = new com.destroystokyo.paper.event.player.PlayerJumpEvent(
                player.getBukkitEntity(), from, to);

        if (event.callEvent()) {
            return true;
        }

        connection.internalTeleport(event.getFrom());

        return false;
    }

// PlayerEvents.jump @..1.16.5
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
        final Location from = connection.shifuMoveFrom(startX, startY, startZ, player.yRot, player.xRot);
        final Location to = new Location(player.getLevel().getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);
        final com.destroystokyo.paper.event.player.PlayerJumpEvent event = new com.destroystokyo.paper.event.player.PlayerJumpEvent(
                player.getBukkitEntity(), from, to);

        if (event.callEvent()) {
            return true;
        }

        connection.internalTeleport(event.getFrom());

        return false;
    }

// PlayerEvents.shieldDisableGoesOn @1.20.4..1.20.6
    private static boolean shieldDisableGoesOn;

// PlayerEvents.shieldDisable @1.20.4..1.20.6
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

// PlayerEvents.shieldDisableGoesOn @1.20.4..1.20.6
    /** {@link #shieldDisable} が false を返したとき、盾を下ろす処理を続けるか。取り消しなら false。 */
    public static boolean shieldDisableGoesOn() {
        return shieldDisableGoesOn;
    }

// PlayerEvents.signOpenCause @1.20.1..1.20.6
    /** 次の看板を開く呼び出しの理由。置かれていなければ UNKNOWN。 */
    private static io.papermc.paper.event.player.PlayerOpenSignEvent.Cause signOpenCause;

// PlayerEvents.openSign @1.20.1..1.20.6
    /**
     * PlayerOpenSignEvent と PlayerSignOpenEvent。看板の編集の画面を開く直前。
     *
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

// PlayerEvents.signOpenCause @1.20.1..1.20.6
    /** 看板の編集の画面を開く理由を置く(開く呼び出しの直前に)。 */
    public static void signOpenCause(final io.papermc.paper.event.player.PlayerOpenSignEvent.Cause cause) {
        signOpenCause = cause;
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

// PlayerEvents.clientLoadedWorld @1.21.11..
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

// PlayerEvents.clientLoadedWorld @1.21.4..1.21.10
    /**
     * PlayerClientLoadedWorldEvent。クライアントが世界を読み込み終えたとき(timeout は待ち時間が切れたとき)。
     *
     * <p>読んだ位置(Paper 1.21.10): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (handleAcceptPlayerLoad)、patches/sources/net/minecraft/world/entity/player/Player.java.patch(tickClientLoadTimeout)
     */
    public static void clientLoadedWorld(final net.minecraft.world.entity.player.Player player, final boolean timeout) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.hasClientLoaded()
                || !listening(io.papermc.paper.event.player.PlayerClientLoadedWorldEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerClientLoadedWorldEvent(serverPlayer.getBukkitEntity(), timeout)
                .callEvent();
    }

// PlayerEvents.clientLoadedTimeout @1.21.11..
    /** 待ち時間が切れる 1 つ前({@code tickClientLoadTimeout} の減らす直前で残り 1)なら、timeout として出す。 */
    public static void clientLoadedTimeout(final ServerGamePacketListenerImpl listener, final int timer) {
        if (timer == 1) {
            clientLoadedWorld(listener, true);
        }
    }

// PlayerEvents.clientLoadedTimeout @1.21.4..1.21.10
    /** 待ち時間が切れる 1 つ前({@code tickClientLoadTimeout} の減らす直前で残り 1)なら、timeout として出す。 */
    public static void clientLoadedTimeout(final net.minecraft.world.entity.player.Player player, final int timer) {
        if (timer == 1) {
            clientLoadedWorld(player, true);
        }
    }

// PlayerEvents.connectionReconfigure @1.21.7..
    /** PlayerConnectionReconfigureEvent。設定の段の listener に替えた直後(新しい listener は接続から引く)。 */
    public static void connectionReconfigure(final net.minecraft.network.Connection connection) {
        if (!listening(io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent.getHandlerList())
                || !(connection.getPacketListener() instanceof ServerConfigurationPacketListenerImpl listener)) {
            return;
        }

        new io.papermc.paper.event.connection.configuration.PlayerConnectionReconfigureEvent(listener.paperConnection)
                .callEvent();
    }

// PlayerEvents.failMove @1.21.3..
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

// PlayerEvents.failMoveLogWarning @1.21.3..
    /** 直前の {@link #failMove} が許さなかったときの、プラグインの getLogWarning。読んだら true に戻す。 */
    private static boolean failMoveLogWarning = true;

// PlayerEvents.failMoveLogWarning @1.21.3..
    /**
     * 許されなかった移動の警告を出すか(Paper の getLogWarning)。{@link #failMove} の直後に読む。
     * 読むと控えを true に戻す。failMove を置く rule が当たらずに読み出しだけが残っても、
     * 前の packet の控えを引き継がず、vanilla と同じく警告を出す。
     */
    public static boolean failMoveLogWarning() {
        final boolean log = failMoveLogWarning;
        failMoveLogWarning = true;

        return log;
    }

// PlayerEvents.clippedAllowedByHead @1.21.4..
    /** 1 行目の {@link #clippedIntoBlockHead} でプラグインが許したか。続けて評価される 2 行目が読んで戻す。 */
    private static boolean clippedAllowedByHead;

// PlayerEvents.clippedIntoBlockHead @1.21.4..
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

// PlayerEvents.clippedIntoBlock @1.21.4..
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

// PlayerEvents.clippedIntoBlock @1.21.3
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

// PlayerEvents.fireFailMove @1.21.3..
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

// PlayerEvents.interactAtEntity @26.2..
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

// PlayerEvents.interactAtEntity @26.1.1..26.1.2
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

        if (itemType == Items.WATER_BUCKET && target instanceof net.minecraft.world.entity.animal.Bucketable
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

// PlayerEvents.useUnknownEntity @26.1.1..
    /** PlayerUseUnknownEntityEvent。相手が見つからないまま触った・殴ったとき。 */
    public static void useUnknownEntity(final ServerPlayer player, final int entityId, final boolean attack,
                                        final InteractionHand hand, final Vec3 location) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callPlayerUseUnknownEntityEvent(player, entityId, attack, hand, location);
    }

// PlayerEvents.interactEntity @1.21.11
    /**
     * PlayerInteractEntityEvent(位置があれば PlayerInteractAtEntityEvent)。相手に触る直前。取り消されたか
     * 手の物が変わったら、Paper と同じく手の物・相手の見た目・リードを送り直す(クライアントの先読みと
     * 食い違わないように)。手の物がこの世界で使えないときは出さない(Paper は performInteraction の中)。
     *
     * <p>読んだ位置(Paper 1.21.11): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (handleInteract)
     *
     * @return 触ってよいか
     */
    public static boolean interactEntity(final ServerPlayer player, final Entity target,
                                         final InteractionHand hand, final Vec3 location) {
        final ItemStack tool = player.getItemInHand(hand);

        if (!tool.isItemEnabled(player.level().enabledFeatures())
                || !listening(location == null
                        ? org.bukkit.event.player.PlayerInteractEntityEvent.getHandlerList()
                        : org.bukkit.event.player.PlayerInteractAtEntityEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.item.Item itemType = tool.getItem();
        final boolean triggerLeashUpdate = tool.is(Items.LEAD) && target instanceof net.minecraft.world.entity.Leashable;
        final org.bukkit.event.player.PlayerInteractEntityEvent event = location == null
                ? new org.bukkit.event.player.PlayerInteractEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand))
                : new org.bukkit.event.player.PlayerInteractAtEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.util.CraftVector.toBukkit(location),
                        org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand));
        event.callEvent();
        final boolean resendData = event.isCancelled() || !player.getItemInHand(hand).is(itemType);

        if (itemType == Items.WATER_BUCKET && target instanceof net.minecraft.world.entity.animal.Bucketable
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

// PlayerEvents.interactEntity @1.21.7..1.21.10
    /**
     * PlayerInteractEntityEvent(位置があれば PlayerInteractAtEntityEvent)。相手に触る直前。取り消されたか
     * 手の物が変わったら、Paper と同じく手の物・相手の見た目・リードを送り直す(クライアントの先読みと
     * 食い違わないように)。手の物がこの世界で使えないときは出さない(Paper は performInteraction の中)。
     *
     * <p>読んだ位置(Paper 1.21.10): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (handleInteract)
     *
     * @return 触ってよいか
     */
    public static boolean interactEntity(final ServerPlayer player, final Entity target,
                                         final InteractionHand hand, final Vec3 location) {
        final ItemStack tool = player.getItemInHand(hand);

        if (!tool.isItemEnabled(player.level().enabledFeatures())
                || !listening(location == null
                        ? org.bukkit.event.player.PlayerInteractEntityEvent.getHandlerList()
                        : org.bukkit.event.player.PlayerInteractAtEntityEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.item.Item itemType = tool.getItem();
        final boolean triggerLeashUpdate = tool.is(Items.LEAD) && target instanceof net.minecraft.world.entity.Leashable;
        final org.bukkit.event.player.PlayerInteractEntityEvent event = location == null
                ? new org.bukkit.event.player.PlayerInteractEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand))
                : new org.bukkit.event.player.PlayerInteractAtEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.util.CraftVector.toBukkit(location),
                        org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand));
        event.callEvent();
        final boolean resendData = event.isCancelled() || !player.getItemInHand(hand).is(itemType);

        if (itemType == Items.WATER_BUCKET && target instanceof net.minecraft.world.entity.animal.Bucketable
                && target instanceof LivingEntity && resendData) {
            target.resendPossiblyDesyncedEntityData(player);
            player.containerMenu.sendAllDataToRemote();
        }

        if (triggerLeashUpdate && resendData) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket(target,
                    ((net.minecraft.world.entity.Leashable) target).getLeashHolder()));
        }

        if (resendData) {
            target.refreshEntityData(player);

            if (target instanceof net.minecraft.world.entity.animal.allay.Allay
                    || target instanceof net.minecraft.world.entity.animal.horse.AbstractHorse) {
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

// PlayerEvents.interactEntity @1.21.5..1.21.6
    /**
     * PlayerInteractEntityEvent(位置があれば PlayerInteractAtEntityEvent)。相手に触る直前。取り消されたか
     * 手の物が変わったら、Paper と同じく手の物・相手の見た目・リードを送り直す(クライアントの先読みと
     * 食い違わないように)。手の物がこの世界で使えないときは出さない(Paper は performInteraction の中)。
     *
     *
     * @return 触ってよいか
     */
    public static boolean interactEntity(final ServerPlayer player, final Entity target,
                                         final InteractionHand hand, final Vec3 location) {
        final ItemStack tool = player.getItemInHand(hand);

        if (!tool.isItemEnabled(player.level().enabledFeatures())
                || !listening(location == null
                        ? org.bukkit.event.player.PlayerInteractEntityEvent.getHandlerList()
                        : org.bukkit.event.player.PlayerInteractAtEntityEvent.getHandlerList())) {
            return true;
        }

        final ItemStack selected = player.getInventory().getSelectedItem();
        final net.minecraft.world.item.Item itemType = selected.isEmpty() ? null : selected.getItem();
        final boolean triggerLeashUpdate = tool.is(Items.LEAD) && target instanceof net.minecraft.world.entity.Leashable;
        final org.bukkit.event.player.PlayerInteractEntityEvent event = location == null
                ? new org.bukkit.event.player.PlayerInteractEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand))
                : new org.bukkit.event.player.PlayerInteractAtEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.util.CraftVector.toBukkit(location),
                        org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand));
        event.callEvent();
        final ItemStack after = player.getInventory().getSelectedItem();
        final boolean resendData = event.isCancelled() || after.isEmpty() || after.getItem() != itemType;

        if (itemType == Items.WATER_BUCKET && target instanceof net.minecraft.world.entity.animal.Bucketable
                && target instanceof LivingEntity && resendData) {
            target.resendPossiblyDesyncedEntityData(player);
            player.containerMenu.sendAllDataToRemote();
        }

        if (triggerLeashUpdate && resendData) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket(target,
                    ((net.minecraft.world.entity.Leashable) target).getLeashHolder()));
        }

        if (resendData) {
            target.refreshEntityData(player);

            if (target instanceof net.minecraft.world.entity.animal.allay.Allay
                    || target instanceof net.minecraft.world.entity.animal.horse.AbstractHorse) {
                final List<com.mojang.datafixers.util.Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> equipment =
                        new ArrayList<>();

                for (final net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                    equipment.add(com.mojang.datafixers.util.Pair.of(slot, ((LivingEntity) target).getItemBySlot(slot).copy()));
                }

                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(
                        target.getId(), equipment));
            }

            player.containerMenu.sendAllDataToRemote();
        }

        return !event.isCancelled();
    }

// PlayerEvents.interactEntity @1.21.3..1.21.4
    /**
     * PlayerInteractEntityEvent(位置があれば PlayerInteractAtEntityEvent)。相手に触る直前。取り消されたか
     * 手の物が変わったら、Paper と同じく手の物・相手の見た目・リードを送り直す(クライアントの先読みと
     * 食い違わないように)。手の物がこの世界で使えないときは出さない(Paper は performInteraction の中)。
     *
     *
     * @return 触ってよいか
     */
    public static boolean interactEntity(final ServerPlayer player, final Entity target,
                                         final InteractionHand hand, final net.minecraft.world.phys.Vec3 location) {
        final ItemStack tool = player.getItemInHand(hand);

        if (!tool.isItemEnabled(player.level().enabledFeatures())
                || !listening(location == null
                        ? org.bukkit.event.player.PlayerInteractEntityEvent.getHandlerList()
                        : org.bukkit.event.player.PlayerInteractAtEntityEvent.getHandlerList())) {
            return true;
        }

        final ItemStack selected = player.getInventory().getSelected();
        final net.minecraft.world.item.Item itemType = selected.isEmpty() ? null : selected.getItem();
        final boolean triggerLeashUpdate = tool.is(Items.LEAD) && target instanceof net.minecraft.world.entity.Leashable;
        final org.bukkit.event.player.PlayerInteractEntityEvent event = location == null
                ? new org.bukkit.event.player.PlayerInteractEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand))
                : new org.bukkit.event.player.PlayerInteractAtEntityEvent(player.getBukkitEntity(),
                        target.getBukkitEntity(), org.bukkit.craftbukkit.util.CraftVector.toBukkit(location),
                        org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand));
        event.callEvent();
        final ItemStack after = player.getInventory().getSelected();
        final boolean resendData = event.isCancelled() || after.isEmpty() || after.getItem() != itemType;

        if (itemType == Items.WATER_BUCKET && target instanceof net.minecraft.world.entity.animal.Bucketable
                && target instanceof LivingEntity && resendData) {
            target.resendPossiblyDesyncedEntityData(player);
            player.containerMenu.sendAllDataToRemote();
        }

        if (triggerLeashUpdate && resendData) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket(target,
                    ((net.minecraft.world.entity.Leashable) target).getLeashHolder()));
        }

        if (resendData) {
            target.refreshEntityData(player);

            if (target instanceof net.minecraft.world.entity.animal.allay.Allay
                    || target instanceof net.minecraft.world.entity.animal.horse.AbstractHorse) {
                final List<com.mojang.datafixers.util.Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> equipment =
                        new ArrayList<>();

                for (final net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                    equipment.add(com.mojang.datafixers.util.Pair.of(slot, ((LivingEntity) target).getItemBySlot(slot).copy()));
                }

                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(
                        target.getId(), equipment));
            }

            player.containerMenu.sendAllDataToRemote();
        }

        return !event.isCancelled();
    }

// PlayerEvents.useUnknownEntity @1.21.5..1.21.11
    /** PlayerUseUnknownEntityEvent。相手が見つからないまま触った・殴ったとき。 */
    public static void useUnknownEntity(final ServerPlayer player,
                                        final net.minecraft.network.protocol.game.ServerboundInteractPacket packet) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        packet.dispatch(new net.minecraft.network.protocol.game.ServerboundInteractPacket.Handler() {
            @Override
            public void onInteraction(final InteractionHand hand) {
                CraftEventFactory.callPlayerUseUnknownEntityEvent(player, packet, hand, null);
            }

            @Override
            public void onInteraction(final InteractionHand hand, final Vec3 location) {
                CraftEventFactory.callPlayerUseUnknownEntityEvent(player, packet, hand, location);
            }

            @Override
            public void onAttack() {
                CraftEventFactory.callPlayerUseUnknownEntityEvent(player, packet, InteractionHand.MAIN_HAND, null);
            }
        });
    }

// PlayerEvents.useUnknownEntity @1.21.3..1.21.4
    /** PlayerUseUnknownEntityEvent。相手が見つからないまま触った・殴ったとき。 */
    public static void useUnknownEntity(final ServerPlayer player,
                                        final net.minecraft.network.protocol.game.ServerboundInteractPacket packet) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent.getHandlerList())) {
            return;
        }

        packet.dispatch(new net.minecraft.network.protocol.game.ServerboundInteractPacket.Handler() {
            @Override
            public void onInteraction(final InteractionHand hand) {
                CraftEventFactory.callPlayerUseUnknownEntityEvent(player, packet, hand, null);
            }

            @Override
            public void onInteraction(final InteractionHand hand, final net.minecraft.world.phys.Vec3 location) {
                CraftEventFactory.callPlayerUseUnknownEntityEvent(player, packet, hand, location);
            }

            @Override
            public void onAttack() {
                CraftEventFactory.callPlayerUseUnknownEntityEvent(player, packet, InteractionHand.MAIN_HAND, null);
            }
        });
    }

// PlayerEvents.pickLevel @1.21.4..
    /** {@link #pickItem} で使う、何から手に取るか。tryPickItem の手前で置く。 */
    private static ServerLevel pickLevel;
// PlayerEvents.pickPos @1.21.4..
    private static BlockPos pickPos;
// PlayerEvents.pickEntity @1.21.4..
    private static Entity pickEntity;
// PlayerEvents.pickIncludeData @1.21.4..
    private static boolean pickIncludeData;

// PlayerEvents.pickFrom @1.21.4..
    /** 手に取る元を置く(ブロックなら pos、エンティティなら entity)。 */
    public static void pickFrom(final ServerLevel level, final BlockPos pos, final Entity entity,
                                final boolean includeData) {
        pickLevel = level;
        pickPos = pos;
        pickEntity = entity;
        pickIncludeData = includeData;
    }

// PlayerEvents.pickItem @26.2..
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

// PlayerEvents.pickItem @1.21.5..26.1.2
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

        final int targetSlot = net.minecraft.world.entity.player.Inventory.isHotbarSlot(sourceSlot)
                ? sourceSlot : player.getInventory().getSuitableHotbarSlot();
        final io.papermc.paper.event.player.PlayerPickItemEvent event = entity != null
                ? new io.papermc.paper.event.player.PlayerPickEntityEvent(player.getBukkitEntity(),
                        entity.getBukkitEntity(), includeData, targetSlot, sourceSlot)
                : new io.papermc.paper.event.player.PlayerPickBlockEvent(player.getBukkitEntity(),
                        CraftBlock.at(level, pos), includeData, targetSlot, sourceSlot);

        if (!event.callEvent()) {
            pickCancelled = true;
            return sourceSlot;
        }

        return event.getSourceSlot();
    }

// PlayerEvents.pickItem @1.21.4
    /**
     * PlayerPickItemEvent。手に取る物が決まり、持ち物を探した直後。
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
                || !listening(io.papermc.paper.event.player.PlayerPickItemEvent.getHandlerList())) {
            return sourceSlot;
        }

        // 1.21.4 の Paper は何から取ったかを載せない PlayerPickItemEvent だけを出す
        // (読んだ位置(Paper 1.21.4): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(tryPickItem))
        final int targetSlot = net.minecraft.world.entity.player.Inventory.isHotbarSlot(sourceSlot)
                ? sourceSlot : player.getInventory().getSuitableHotbarSlot();
        final io.papermc.paper.event.player.PlayerPickItemEvent event =
                new io.papermc.paper.event.player.PlayerPickItemEvent(player.getBukkitEntity(), targetSlot, sourceSlot);

        if (!event.callEvent()) {
            pickCancelled = true;
            return sourceSlot;
        }

        return event.getSourceSlot();
    }

// PlayerEvents.pickItem @1.21.3
    /**
     * PlayerPickItemEvent。持ち物の枠を手に取る直前(Paper 1.21.3 と同じく、置く枠は空いた手の枠)。
     * 枠が持ち物の外なら出さない(Paper はそこで切断するが、vanilla の pickSlot に任せる)。
     *
     *
     * @return 取ってよいか
     */
    public static boolean pickItem(final ServerPlayer player, final int sourceSlot) {
        if (sourceSlot < 0 || sourceSlot >= player.getInventory().items.size()
                || !listening(io.papermc.paper.event.player.PlayerPickItemEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerPickItemEvent(player.getBukkitEntity(),
                player.getInventory().getSuitableHotbarSlot(), sourceSlot).callEvent();
    }

// PlayerEvents.pickCancelled @1.21.4..
    /** 直前の {@link #pickItem} が取り消されたか。 */
    private static boolean pickCancelled;

// PlayerEvents.pickCancelled @1.21.4..
    /** 直前の {@link #pickItem} が取り消されたか(読んだら消す)。 */
    public static boolean pickCancelled() {
        final boolean cancelled = pickCancelled;
        pickCancelled = false;
        return cancelled;
    }

// PlayerEvents.toggleSprint @1.21.3..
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

// PlayerEvents.SUGGESTION_COMMANDS @26.3..
    /** AsyncPlayerSendSuggestionsEvent に載せる補完の文字列。要求ごと(プレイヤーと要求の番号)に控える。 */
    private static final java.util.Map<String, String> SUGGESTION_COMMANDS = new java.util.concurrent.ConcurrentHashMap<>();

// PlayerEvents.asyncTabComplete @26.3..
    /**
     * AsyncTabCompleteEvent。補完の要求が届いた直後(受信の担い手の上)。プラグインが答えを出したら
     * Paper と同じく補完を作って AsyncPlayerSendSuggestionsEvent を出して送る。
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

// PlayerEvents.asyncTabComplete @1.21.3..26.2
    /**
     * AsyncTabCompleteEvent。補完の要求が届いた直後、main へ渡す前(受信の担い手の上)。main で呼び直された
     * ときは出さずに通す。プラグインが答えを出したら Paper と同じく補完を作って
     * AsyncPlayerSendSuggestionsEvent を出して送る。
     *
     * <p>読んだ位置(Paper 26.2): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (handleCustomCommandSuggestions0)
     *
     * @return vanilla の道へ進んでよいか
     */
    public static boolean asyncTabComplete(final ServerGamePacketListenerImpl listener, final ServerPlayer player,
                                           final net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket packet) {
        if (org.bukkit.Bukkit.isPrimaryThread()
                || !listening(com.destroystokyo.paper.event.server.AsyncTabCompleteEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.server.AsyncTabCompleteEvent event =
                new com.destroystokyo.paper.event.server.AsyncTabCompleteEvent(player.getBukkitEntity(),
                        packet.getCommand(), true, null);
        event.callEvent();

        if (!event.isHandled()) {
            return !event.isCancelled();
        }

        if (event.isCancelled() || event.completions().isEmpty()) {
            return false;
        }

        final com.mojang.brigadier.suggestion.SuggestionsBuilder head =
                new com.mojang.brigadier.suggestion.SuggestionsBuilder(packet.getCommand(), packet.getCommand().length());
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
                        builder.buildFuture().join(), packet.getCommand());
        send.setCancelled(send.getSuggestions().isEmpty());

        if (send.callEvent()) {
            final com.mojang.brigadier.suggestion.Suggestions sent = send.getSuggestions();
            listener.send(new net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket(packet.getId(),
                    sent.getList().size() <= 1000 ? sent
                            : new com.mojang.brigadier.suggestion.Suggestions(sent.getRange(), sent.getList().subList(0, 1000))));
        }

        return false;
    }

// PlayerEvents.sendSuggestions @26.3..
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

// PlayerEvents.resourcePackStatus @1.21.8..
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

// PlayerEvents.resourcePackStatus @1.21.3..1.21.7
    /**
     * PlayerResourcePackStatusEvent。リソースパックの結果を受けた直後。状態は登録が無くても
     * CraftPlayer.resourcePackStatus に控える(Paper 1.21.7 と同じ。getResourcePackStatus が読む)。
     */
    public static void resourcePackStatus(final ServerPlayer player, final net.minecraft.network.Connection connection,
                                          final java.util.UUID id, final int action) {
        final org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status =
                org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.values()[action];
        player.getBukkitEntity().resourcePackStatus = status;

        if (!listening(org.bukkit.event.player.PlayerResourcePackStatusEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerResourcePackStatusEvent(player.getBukkitEntity(), id, status).callEvent();
    }

// PlayerEvents.trackEntity @1.21.3..
    /** PlayerTrackEntityEvent。プレイヤーに見せ始める直前。 */
    public static boolean trackEntity(final ServerPlayer player, final Entity entity) {
        if (!listening(io.papermc.paper.event.player.PlayerTrackEntityEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerTrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }

// PlayerEvents.untrackEntity @1.21.3..
    /** PlayerUntrackEntityEvent。プレイヤーから見えなくなったとき。 */
    public static void untrackEntity(final ServerPlayer player, final Entity entity) {
        if (!listening(io.papermc.paper.event.player.PlayerUntrackEntityEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerUntrackEntityEvent(player.getBukkitEntity(),
                entity.getBukkitEntity()).callEvent();
    }

// PlayerEvents.chunkUnload @26.1.1..
    /** PlayerChunkUnloadEvent。プレイヤーにチャンクを忘れさせた直後。 */
    public static void chunkUnload(final ServerPlayer player, final net.minecraft.world.level.ChunkPos pos) {
        if (!listening(io.papermc.paper.event.packet.PlayerChunkUnloadEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.packet.PlayerChunkUnloadEvent(
                player.getBukkitEntity().getWorld().getChunkAt(pos.x(), pos.z()), player.getBukkitEntity()).callEvent();
    }

// PlayerEvents.chunkUnload @1.16.4..1.21.11
    /** PlayerChunkUnloadEvent。プレイヤーにチャンクを忘れさせた直後。 */
    public static void chunkUnload(final ServerPlayer player, final net.minecraft.world.level.ChunkPos pos) {
        if (!listening(io.papermc.paper.event.packet.PlayerChunkUnloadEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.packet.PlayerChunkUnloadEvent(
                player.getBukkitEntity().getWorld().getChunkAt(pos.x, pos.z), player.getBukkitEntity()).callEvent();
    }

// PlayerEvents.connectionClose @26.3
    /**
     * PlayerConnectionCloseEvent。繋がりが切れた直後。ログイン済み(ゲームか設定の段)か、ログインの途中で
     * 名前が決まっていた(VERIFYING 以降の)接続だけ。
     *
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

// PlayerEvents.connectionClose @1.21.9..26.2
    /**
     * PlayerConnectionCloseEvent。繋がりが切れた直後。ログイン済み(ゲームか設定の段)か、ログインの途中で
     * 名前が決まっていた(VERIFYING 以降の)接続だけ。
     *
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
                ((java.net.InetSocketAddress) connection.getRemoteAddress()).getAddress(), false).callEvent();
    }

// PlayerEvents.connectionClose @1.21.3..1.21.8
    /**
     * PlayerConnectionCloseEvent。繋がりが切れた直後。ログイン済み(ゲームか設定の段)か、ログインの途中で
     * 名前が決まっていた(VERIFYING 以降の)接続だけ。
     *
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

        new com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent(profile.getId(), profile.getName(),
                ((java.net.InetSocketAddress) connection.getRemoteAddress()).getAddress(), false).callEvent();
    }

// PlayerEvents.connectionClose @26.4.1..
    /**
     * PlayerConnectionCloseEvent。繋がりが切れた直後。ログイン済み(ゲームか設定の段)か、ログインの途中で
     * 名前が決まっていた(VERIFYING 以降の)接続だけ。
     *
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
                case VERIFYING, WAITING_FOR_DUPE_DISCONNECT, PROTOCOL_SWITCHING, ACCEPTED -> profile = login.resolvedUserProfile;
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

// PlayerEvents.slotChangedFrom @1.21.3..
    /** {@link #inventorySlotChange} が前の物として使う、triggerSlotListeners が控えた lastSlots の値。 */
    private static ItemStack slotChangedFrom;

// PlayerEvents.slotChangedFrom @1.21.3..
    /** 枠の変化を伝える直前に、前の物を控える(登録があるときだけ)。 */
    public static void slotChangedFrom(final ItemStack before) {
        if (listening(io.papermc.paper.event.player.PlayerInventorySlotChangeEvent.getHandlerList())) {
            slotChangedFrom = before;
        }
    }

// PlayerEvents.inventorySlotChange @1.21.3..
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

// PlayerEvents.itemCooldownActive @1.21.3..
    /** 物から冷却を付けている最中(vanilla が続けて群れの addCooldown を呼ぶ。そこでは群れのイベントを出さない)。 */
    private static boolean itemCooldownActive;

// PlayerEvents.itemCooldown @1.21.3..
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

// PlayerEvents.cooldownTime @1.21.3..
    /** {@link #itemCooldown} / {@link #groupCooldown} が決めた時間(取り消しは -1)。呼び直しで使う。 */
    private static int cooldownTime;

// PlayerEvents.addCooldownRedirected @1.21.11..
    /** 決めた時間で群れの冷却を付け直す(取り消しなら付けずに送り直す)。 */
    public static void addCooldownRedirected(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                             final net.minecraft.resources.Identifier group) {
        addCooldownAgain(cooldowns, group, cooldownTime);
    }

// PlayerEvents.addCooldownRedirected @1.21.3..1.21.10
    /** 決めた時間で群れの冷却を付け直す(取り消しなら付けずに送り直す)。 */
    public static void addCooldownRedirected(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                             final net.minecraft.resources.ResourceLocation group) {
        addCooldownAgain(cooldowns, group, cooldownTime);
    }

// PlayerEvents.groupCooldown @1.21.11..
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

// PlayerEvents.groupCooldown @1.21.3..1.21.10
    /**
     * PlayerItemGroupCooldownEvent。群れを直に冷却する直前(物から付けているときは出さない)。
     *
     * @return 付ける時間。取り消されたら -1。変わらなければ渡された時間
     */
    public static int groupCooldown(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                    final net.minecraft.resources.ResourceLocation group, final int time) {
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

// PlayerEvents.addCooldownAgain @26.2..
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

// PlayerEvents.addCooldownAgain @1.21.11..26.1.2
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
                        cooldowns.cooldowns.get(group) == null ? 0
                                : Math.max(0, cooldowns.cooldowns.get(group).endTime() - cooldowns.tickCount)));
            }

            return;
        }

        itemCooldownActive = true;
        cooldowns.addCooldown(group, time);
    }

// PlayerEvents.addCooldownAgain @1.21.3..1.21.10
    /**
     * プラグインが変えた時間で群れの冷却を付け直す(中ではイベントを出さない)。取り消されたら(時間が負)
     * 付けずに、今の冷却をクライアントへ送り直す(Paper と同じ)。
     */
    public static void addCooldownAgain(final net.minecraft.world.item.ItemCooldowns cooldowns,
                                        final net.minecraft.resources.ResourceLocation group, final int time) {
        if (time < 0) {
            itemCooldownActive = false;

            if (cooldowns instanceof net.minecraft.world.item.ServerItemCooldowns server) {
                server.player.connection.send(new net.minecraft.network.protocol.game.ClientboundCooldownPacket(group,
                        cooldowns.cooldowns.get(group) == null ? 0
                                : Math.max(0, cooldowns.cooldowns.get(group).endTime() - cooldowns.tickCount)));
            }

            return;
        }

        itemCooldownActive = true;
        cooldowns.addCooldown(group, time);
    }

// PlayerEvents.kickCause @1.16.5..
    /** 次の PlayerKickEvent の理由。hand の disconnect(理由, Cause) が置く。置かれていなければ UNKNOWN。 */
    private static org.bukkit.event.player.PlayerKickEvent.Cause kickCause;

// PlayerEvents.kickCause @1.16.5..
    /** キックの理由を置く(切る直前に)。 */
    public static void kickCause(final org.bukkit.event.player.PlayerKickEvent.Cause cause) {
        kickCause = cause;
    }

// PlayerEvents.disconnectAgain @1.20.2..
    /** {@link #disconnectAgain} で disconnect を呼び直している最中の listener。呼び直しでは出さない。 */
    private static net.minecraft.server.network.ServerCommonPacketListenerImpl disconnectAgain;

// PlayerEvents.disconnectAgain @1.20.2..1.20.6
    /** プラグインが変えた中身で disconnect を呼び直す(中では出さない)。 */
    public static void disconnectAgain(final net.minecraft.server.network.ServerCommonPacketListenerImpl listener,
                                       final Component details) {
        disconnectAgain = listener;
        listener.disconnect(details);
    }
// @..1.16.3

    // PlayerChunkUnloadEvent は Paper に無い(1.16.4 から)
// @end

// PlayerEvents.disconnectAgain @..1.20.1
    /** {@link #disconnectAgain} で disconnect を呼び直している最中の listener。呼び直しでは出さない。 */
    private static ServerGamePacketListenerImpl disconnectAgain;

// PlayerEvents.disconnectAgain @..1.20.1
    /** プラグインが変えた中身で disconnect を呼び直す(中では出さない)。 */
    public static void disconnectAgain(final ServerGamePacketListenerImpl listener,
                                       final Component details) {
        disconnectAgain = listener;
        listener.disconnect(details);
    }

// PlayerEvents.KICK_LEAVE @1.16.5..
    /** PlayerKickEvent が決めた退出の文(PlayerQuitEvent が使う)。プラグインが変えたときだけ。 */
    private static final java.util.Map<java.util.UUID, net.kyori.adventure.text.Component> KICK_LEAVE =
            new java.util.concurrent.ConcurrentHashMap<>();

// PlayerEvents.KICK_LEAVE @..1.16.4
    /** PlayerKickEvent が決めた退出の文(PlayerQuitEvent が使う)。プラグインが変えたときだけ。 */
    private static final java.util.Map<java.util.UUID, String> KICK_LEAVE =
            new java.util.concurrent.ConcurrentHashMap<>();

// PlayerEvents.LOGIN_SPARED @..1.20.1
    /**
     * login-event = paper の loginKickDuplicate で PlayerKickEvent が取り消された人と、そのときの tick。
     * Paper はログインの段で 1 回だけ切る。vanilla は同じログインのあとで同じ UUID の人をもう一度切り
     * (getPlayerForLogin)、proxy-login = paper の kickSameName も同じ名前の人を切る。
     * その 2 か所だけが同じ tick の印を見て切り直さない。ほかの道から来た切断は、いつも通り PlayerKickEvent を出して切る。
     * main の上だけで読み書きする。
     */
    private static final java.util.Map<ServerPlayer, Integer> LOGIN_SPARED = new java.util.IdentityHashMap<>();

// PlayerEvents.LOGIN_SPARED @1.20.2..1.21.6
    /**
     * login-event = paper の loginKickDuplicate で PlayerKickEvent が取り消された人と、そのときの tick。
     * Paper はログインの段で 1 回だけ切る。vanilla は同じログインのあとで同じ UUID の人をもう一度切り
     * (disconnectAllPlayersWithProfile)、proxy-login = paper の kickSameName も同じ名前の人を切る。
     * その 2 か所だけが同じ tick の印を見て切り直さない。ほかの道から来た切断は、いつも通り PlayerKickEvent を出して切る。
     * main の上だけで読み書きする。
     */
    private static final java.util.Map<ServerPlayer, Integer> LOGIN_SPARED = new java.util.IdentityHashMap<>();

// PlayerEvents.spareLogin @..1.21.6
    static void spareLogin(final ServerPlayer player, final int tick) {
        // 前の tick の印(切り直しまで行かなかったログインの分)はここで消す
        if (!LOGIN_SPARED.isEmpty() && !LOGIN_SPARED.containsValue(tick)) {
            LOGIN_SPARED.clear();
        }

        LOGIN_SPARED.put(player, tick);
    }

// PlayerEvents.spared @..1.21.6
    /** loginKickDuplicate で取り消された人に、この tick の印があるか(読んでも消さない)。 */
    static boolean spared(final ServerPlayer player, final int tick) {
        if (LOGIN_SPARED.isEmpty()) {
            return false;
        }

        final Integer at = LOGIN_SPARED.get(player);

        return at != null && at == tick;
    }

// PlayerEvents.dupeKick @1.20..1.20.1
    /**
     * vanilla の同じ UUID の切断(PlayerList.getPlayerForLogin)で、この人を切るか。印が無ければいつも true(vanilla のまま)。
     * 同じログインで取り消された人は、Paper と同じく切り直さない(Paper はここで切らない)。
     */
    public static boolean dupeKick(final ServerPlayer player) {
        return LOGIN_SPARED.isEmpty() || !spared(player, player.level().getServer().getTickCount());
    }

// PlayerEvents.dupeKick @1.20.2..1.21.6
    /**
     * vanilla の同じ UUID の切断(PlayerList.disconnectAllPlayersWithProfile)で、この人を切るか。印が無ければいつも true(vanilla のまま)。
     * 同じログインで取り消された人は、Paper と同じく切り直さない(Paper はここで切らない)。
     */
    public static boolean dupeKick(final ServerPlayer player) {
        return LOGIN_SPARED.isEmpty() || !spared(player, player.level().getServer().getTickCount());
    }

// PlayerEvents.dupeKick @..1.19.4
    /**
     * vanilla の同じ UUID の切断(PlayerList.getPlayerForLogin)で、この人を切るか。印が無ければいつも true(vanilla のまま)。
     * 同じログインで取り消された人は、Paper と同じく切り直さない(Paper はここで切らない)。
     */
    public static boolean dupeKick(final ServerPlayer player) {
        return LOGIN_SPARED.isEmpty() || !spared(player, player.getLevel().getServer().getTickCount());
    }

// PlayerEvents.dupeWait @1.20.2..1.21.6
    /**
     * disconnectAllPlayersWithProfile のあとで、切った人が抜けるのを待つか(vanilla の戻り値)。印が無ければ vanilla の値のまま。
     * 残っている同じ UUID の人がみな同じログインで取り消された人なら、Paper と同じく待たない
     * (Paper の disconnectAllPlayersWithProfile は切らずに false を返す)。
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

// PlayerEvents.kickPending @..1.21.6
    /** kickHandled が切ると決めた(PlayerKickEvent で取り消されていない)か。login-event = paper の loginKickDuplicate が数える。 */
    static boolean kickPending(final ServerPlayer player) {
        return KICKED.contains(player.getUUID());
    }

// PlayerEvents.kickHandled @1.21..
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

// PlayerEvents.kickHandled @1.20.2..1.20.6
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前。main の外から切るときは、登録があれば Paper と同じく
     * main へ渡して、main の上で出す。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final net.minecraft.server.network.ServerCommonPacketListenerImpl listener,
                                      final Component details) {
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
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.useDisplayNameInQuitMessage
                        ? player.getBukkitEntity().displayName()
                        : net.kyori.adventure.text.Component.text(player.getScoreboardName()));
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details), leave, cause);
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

        if (reason.equals(details)) {
            return false;
        }

        disconnectAgain(listener, reason);

        return true;
    }

// PlayerEvents.kickHandled @1.20..1.20.1
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前。main の外から切るときは、登録があれば Paper と同じく
     * main へ渡して、main の上で出す。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final ServerGamePacketListenerImpl listener,
                                      final Component details) {
        final org.bukkit.event.player.PlayerKickEvent.Cause cause = kickCause == null
                ? org.bukkit.event.player.PlayerKickEvent.Cause.UNKNOWN : kickCause;
        kickCause = null;

        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!listener.isAcceptingMessages()) {
            return false;
        }

        final ServerPlayer player = listener.player;
        final MinecraftServer server = player.level().getServer();

        if (!server.isRunning()) {
            return false;
        }

        // main の外から切るとき。登録があれば Paper と同じく main へ渡して済むまで待つ(main の上で呼び直されて、
        // ここを通って出す)。登録が無ければ vanilla の続きで切る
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
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.useDisplayNameInQuitMessage
                        ? player.getBukkitEntity().displayName()
                        : net.kyori.adventure.text.Component.text(player.getScoreboardName()));
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details), leave, cause);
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

        if (reason.equals(details)) {
            return false;
        }

        disconnectAgain(listener, reason);

        return true;
    }

// PlayerEvents.kickHandled @1.19.4
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前。main の外から切るときは、登録があれば Paper と同じく
     * main へ渡して、main の上で出す。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final ServerGamePacketListenerImpl listener,
                                      final Component details) {
        final org.bukkit.event.player.PlayerKickEvent.Cause cause = kickCause == null
                ? org.bukkit.event.player.PlayerKickEvent.Cause.UNKNOWN : kickCause;
        kickCause = null;

        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!listener.isAcceptingMessages()) {
            return false;
        }

        final ServerPlayer player = listener.player;
        final MinecraftServer server = player.getLevel().getServer();

        if (!server.isRunning()) {
            return false;
        }

        // main の外から切るとき。登録があれば Paper と同じく main へ渡して済むまで待つ(main の上で呼び直されて、
        // ここを通って出す)。登録が無ければ vanilla の続きで切る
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
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.useDisplayNameInQuitMessage
                        ? player.getBukkitEntity().displayName()
                        : net.kyori.adventure.text.Component.text(player.getScoreboardName()));
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details), leave, cause);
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

        if (reason.equals(details)) {
            return false;
        }

        disconnectAgain(listener, reason);

        return true;
    }

// PlayerEvents.kickHandled @1.19.1..1.19.3
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前。main の外から切るときは、登録があれば Paper と同じく
     * main へ渡して、main の上で出す。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final ServerGamePacketListenerImpl listener,
                                      final Component details) {
        final org.bukkit.event.player.PlayerKickEvent.Cause cause = kickCause == null
                ? org.bukkit.event.player.PlayerKickEvent.Cause.UNKNOWN : kickCause;
        kickCause = null;

        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!listener.connection.isConnected()) {
            return false;
        }

        final ServerPlayer player = listener.player;
        final MinecraftServer server = player.getLevel().getServer();

        if (!server.isRunning()) {
            return false;
        }

        // main の外から切るとき。登録があれば Paper と同じく main へ渡して済むまで待つ(main の上で呼び直されて、
        // ここを通って出す)。登録が無ければ vanilla の続きで切る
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
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.useDisplayNameInQuitMessage
                        ? player.getBukkitEntity().displayName()
                        : net.kyori.adventure.text.Component.text(player.getScoreboardName()));
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details), leave, cause);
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

        if (reason.equals(details)) {
            return false;
        }

        disconnectAgain(listener, reason);

        return true;
    }

// PlayerEvents.kickHandled @1.19
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前(main の上だけ)。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final ServerGamePacketListenerImpl listener,
                                      final Component details) {
        final org.bukkit.event.player.PlayerKickEvent.Cause cause = kickCause == null
                ? org.bukkit.event.player.PlayerKickEvent.Cause.UNKNOWN : kickCause;
        kickCause = null;

        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!listener.connection.isConnected()) {
            return false;
        }

        final ServerPlayer player = listener.player;
        final MinecraftServer server = player.getLevel().getServer();

        if (!server.isSameThread() || !server.isRunning()) {
            return false;
        }

        KICKED.add(player.getUUID());

        if (!listening(org.bukkit.event.player.PlayerKickEvent.getHandlerList())) {
            return false;
        }

        // 退出の文は Paper と同じ形
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.useDisplayNameInQuitMessage
                        ? player.getBukkitEntity().displayName()
                        : net.kyori.adventure.text.Component.text(player.getScoreboardName()));
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details), leave, cause);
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

        if (reason.equals(details)) {
            return false;
        }

        disconnectAgain(listener, reason);

        return true;
    }

// PlayerEvents.kickHandled @1.18.2
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前(main の上だけ)。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final ServerGamePacketListenerImpl listener,
                                      final Component details) {
        final org.bukkit.event.player.PlayerKickEvent.Cause cause = kickCause == null
                ? org.bukkit.event.player.PlayerKickEvent.Cause.UNKNOWN : kickCause;
        kickCause = null;

        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!listener.connection.isConnected()) {
            return false;
        }

        final ServerPlayer player = listener.player;
        final MinecraftServer server = player.getLevel().getServer();

        if (!server.isSameThread() || !server.isRunning()) {
            return false;
        }

        KICKED.add(player.getUUID());

        if (!listening(org.bukkit.event.player.PlayerKickEvent.getHandlerList())) {
            return false;
        }

        // 退出の文は Paper と同じ形
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                com.destroystokyo.paper.PaperConfig.useDisplayNameInQuit
                        ? player.getBukkitEntity().displayName()
                        : net.kyori.adventure.text.Component.text(player.getScoreboardName()));
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details), leave, cause);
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

        if (reason.equals(details)) {
            return false;
        }

        disconnectAgain(listener, reason);

        return true;
    }

// PlayerEvents.kickHandled @1.16.5..1.18.1
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前(main の上だけ)。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final ServerGamePacketListenerImpl listener,
                                      final Component details) {
        final org.bukkit.event.player.PlayerKickEvent.Cause cause = kickCause == null
                ? org.bukkit.event.player.PlayerKickEvent.Cause.UNKNOWN : kickCause;
        kickCause = null;

        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!listener.connection.isConnected()) {
            return false;
        }

        final ServerPlayer player = listener.player;
        final MinecraftServer server = player.getLevel().getServer();

        if (!server.isSameThread() || !server.isRunning()) {
            return false;
        }

        KICKED.add(player.getUUID());

        if (!listening(org.bukkit.event.player.PlayerKickEvent.getHandlerList())) {
            return false;
        }

        // 退出の文は Paper と同じ形
        final net.kyori.adventure.text.Component leave = net.kyori.adventure.text.Component.translatable(
                "multiplayer.player.left", net.kyori.adventure.text.format.NamedTextColor.YELLOW,
                player.getBukkitEntity().displayName());
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), PaperAdventure.asAdventure(details), leave, cause);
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

        if (reason.equals(details)) {
            return false;
        }

        disconnectAgain(listener, reason);

        return true;
    }

// PlayerEvents.kickHandled @..1.16.4
    /**
     * PlayerKickEvent。ゲーム中のプレイヤーを切る直前(main の上だけ)。
     *
     * <p>1.16.4 の Paper の文は String で、PlayerKickEvent に理由(Cause)は無い。退出の文は Paper と同じく
     * 黄色の「名前 left the game.」。
     *
     *
     * @return 済ませたか(取り消された、または変えた文で呼び直した)。false なら vanilla の続きで切る
     */
    public static boolean kickHandled(final ServerGamePacketListenerImpl listener,
                                      final Component details) {
        if (disconnectAgain == listener) {
            disconnectAgain = null;
            return false;
        }

        if (!listener.connection.isConnected()) {
            return false;
        }

        final ServerPlayer player = listener.player;
        final MinecraftServer server = player.getLevel().getServer();

        if (!server.isSameThread() || !server.isRunning()) {
            return false;
        }

        KICKED.add(player.getUUID());

        if (!listening(org.bukkit.event.player.PlayerKickEvent.getHandlerList())) {
            return false;
        }

        final String leave = net.minecraft.ChatFormatting.YELLOW + player.getScoreboardName() + " left the game.";
        final String original = org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(details);
        final org.bukkit.event.player.PlayerKickEvent event = new org.bukkit.event.player.PlayerKickEvent(
                player.getBukkitEntity(), original, leave);
        event.callEvent();

        if (event.isCancelled()) {
            KICKED.remove(player.getUUID());
            return true;
        }

        if (!leave.equals(event.getLeaveMessage())) {
            KICK_LEAVE.put(player.getUUID(), event.getLeaveMessage() == null ? "" : event.getLeaveMessage());
        }

        if (original.equals(event.getReason())) {
            return false;
        }

        disconnectAgain(listener, org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getReason(), true)[0]);

        return true;
    }

// PlayerEvents.disconnectAgain @1.21..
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

// PlayerEvents.takeKickLeave @1.16.5..
    /** PlayerKickEvent で変えられた退出の文。変えられていなければ null。読んだら消す。 */
    public static net.kyori.adventure.text.Component takeKickLeave(final ServerPlayer player) {
        return KICK_LEAVE.remove(player.getUUID());
    }

// PlayerEvents.takeKickLeave @..1.16.4
    /** PlayerKickEvent で変えられた退出の文。変えられていなければ null。読んだら消す。 */
    public static String takeKickLeave(final ServerPlayer player) {
        return KICK_LEAVE.remove(player.getUUID());
    }

// PlayerEvents.clientOptions @1.21.3..
    /**
     * PlayerClientOptionsChangeEvent・PlayerChangedMainHandEvent・PlayerLocaleChangeEvent。クライアントの設定を
     * 書き換える直前。ログインのとき(コンストラクタから呼ばれ、接続がまだ無い)は出さない(Paper と同じ)。
     *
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

// PlayerEvents.customClick @1.21.7..
    /**
     * PaperPlayerCustomClickEvent と、Adventure のクリックの callback。独自のクリックの操作を受けた直後。
     *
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

// PlayerEvents.bedPos @1.21.3..26.2
    /** {@link #bedFailEnter} が使うベッドの位置。眠ろうとする直前に置く。 */
    private static BlockPos bedPos;

// PlayerEvents.bedPos @26.3..
    /** {@link #bedFailEnter} が使うベッドの位置と BedRule。眠ろうとする直前に置く。 */
    private static BlockPos bedPos;
// PlayerEvents.bedRule @26.3..
    private static net.minecraft.world.attribute.BedRule bedRule;

// PlayerEvents.bedAt @26.3..
    /** ベッドの位置と BedRule を置く。 */
    public static void bedAt(final BlockPos pos, final net.minecraft.world.attribute.BedRule rule) {
        bedPos = pos;
        bedRule = rule;
    }

// PlayerEvents.bedAt @1.21.3..26.2
    /** ベッドの位置を置く。 */
    public static void bedAt(final BlockPos pos) {
        bedPos = pos;
    }

// PlayerEvents.bedFailEnter @26.3..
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

// PlayerEvents.bedFailEnter @26.1.1..26.2
    /**
     * PlayerBedFailEnterEvent。ベッドで眠れなかったとき。
     *
     * @return 知らせを済ませたか(取り消されたら出さずに true、出したら true)。登録が無ければ false で vanilla が出す
     */
    public static boolean bedFailEnter(final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.entity.player.Player.BedSleepingProblem problem) {
        final BlockPos pos = bedPos;
        bedPos = null;

        if (pos == null || !listening(io.papermc.paper.event.player.PlayerBedFailEnterEvent.getHandlerList())) {
            return false;
        }

        final io.papermc.paper.event.player.PlayerBedFailEnterEvent event =
                CraftEventFactory.callPlayerBedFailEnterEvent(player, pos, problem);

        if (!event.isCancelled() && event.getMessage() != null) {
            player.sendOverlayMessage(PaperAdventure.asVanilla(event.getMessage()));
        }

        return true;
    }

// PlayerEvents.bedFailEnter @1.21.11
    /**
     * PlayerBedFailEnterEvent。ベッドで眠れなかったとき。
     *
     * @return 知らせを済ませたか(取り消されたら出さずに true、出したら true)。登録が無ければ false で vanilla が出す
     */
    public static boolean bedFailEnter(final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.entity.player.Player.BedSleepingProblem problem) {
        final BlockPos pos = bedPos;
        bedPos = null;

        if (pos == null || !listening(io.papermc.paper.event.player.PlayerBedFailEnterEvent.getHandlerList())) {
            return false;
        }

        final io.papermc.paper.event.player.PlayerBedFailEnterEvent event =
                CraftEventFactory.callPlayerBedFailEnterEvent(player, pos, problem);

        if (!event.isCancelled() && event.getMessage() != null) {
            player.displayClientMessage(PaperAdventure.asVanilla(event.getMessage()), true);
        }

        return true;
    }

// PlayerEvents.bedFailEnter @1.21.3..1.21.10
    /**
     * PlayerBedFailEnterEvent。ベッドで眠れなかったとき。
     *
     * @return 知らせを済ませたか(取り消されたら出さずに true、出したら true)。登録が無ければ false で vanilla が出す
     */
    public static boolean bedFailEnter(final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.entity.player.Player.BedSleepingProblem problem) {
        final BlockPos pos = bedPos;
        bedPos = null;

        if (pos == null || !listening(io.papermc.paper.event.player.PlayerBedFailEnterEvent.getHandlerList())) {
            return false;
        }

        final io.papermc.paper.event.player.PlayerBedFailEnterEvent event = new io.papermc.paper.event.player.PlayerBedFailEnterEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                io.papermc.paper.event.player.PlayerBedFailEnterEvent.FailReason.values()[problem.ordinal()],
                CraftBlock.at(player.level(), pos), !player.level().dimensionType().bedWorks(),
                PaperAdventure.asAdventure(problem.getMessage()));

        if (event.callEvent() && problem.getMessage() != null && event.getMessage() != null) {
            player.displayClientMessage(PaperAdventure.asVanilla(event.getMessage()), true);
        }

        return true;
    }
// @..1.15.1,1.21..1.21.1

// @1.21..1.21.1
    // ------------------------------------------------------------ 1.20.6 の系統で抜けていた発火
// @end

// PlayerEvents.unknownCommand @1.21..1.21.1
    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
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

// PlayerEvents.unknownCommand @26.4.1..
    /**
     * UnknownCommandEvent。構文の失敗を送る代わりに発火し、イベントの文を送る。
     * Paper は生の失敗文と位置の文を 1 つにまとめて渡すので同じにする。
     * 位置の文(context)は vanilla が組み立てたものを受け取り、無い経路では null。
     *
     */
    public static void unknownCommand(final CommandSourceStack sender, final String commandString,
                                      final CommandSyntaxException e, final MutableComponent context) {
        net.kyori.adventure.text.Component message = PaperAdventure.asAdventure(ComponentUtils.fromMessage(e.getRawMessage()));

        if (context != null) {
            message = message.append(net.kyori.adventure.text.Component.newline()).append(PaperAdventure.asAdventure(context));
        }

        final org.bukkit.event.command.UnknownCommandEvent event = new org.bukkit.event.command.UnknownCommandEvent(
                dev.shifu.command.ApiSource.wrap(sender), commandString,
                io.papermc.paper.configuration.GlobalConfiguration.get().messages.sendCommandParseFailureMessage ? message : null);
        org.bukkit.Bukkit.getServer().getPluginManager().callEvent(event);

        if (event.message() != null) {
            sender.sendFailure(PaperAdventure.asVanilla(event.message()));
        }
    }

// PlayerEvents.jump @1.21..1.21.1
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

// PlayerEvents.shieldDisableGoesOn @1.21..1.21.1
    private static boolean shieldDisableGoesOn;

// PlayerEvents.shieldDisable @1.21..1.21.1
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

// PlayerEvents.shieldDisableGoesOn @1.21..1.21.1
    /** {@link #shieldDisable} が false を返したとき、盾を下ろす処理を続けるか。取り消しなら false。 */
    public static boolean shieldDisableGoesOn() {
        return shieldDisableGoesOn;
    }

// PlayerEvents.enchantIgnite @1.21..1.21.1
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

// PlayerEvents.signOpenCause @1.21..1.21.1
    /** 次の看板を開く呼び出しの理由。置かれていなければ UNKNOWN。 */
    private static io.papermc.paper.event.player.PlayerOpenSignEvent.Cause signOpenCause;

// PlayerEvents.signOpenCause @1.21.3..
    /** 次の看板の編集の画面を開く理由。置かれていなければ UNKNOWN。 */
    private static io.papermc.paper.event.player.PlayerOpenSignEvent.Cause signOpenCause;

// PlayerEvents.openSign @1.21..1.21.1
    /**
     * PlayerOpenSignEvent と PlayerSignOpenEvent。看板の編集の画面を開く直前。
     *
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

// PlayerEvents.signOpenCause @1.21..
    /** 看板の編集の画面を開く理由を置く(開く呼び出しの直前に)。 */
    public static void signOpenCause(final io.papermc.paper.event.player.PlayerOpenSignEvent.Cause cause) {
        signOpenCause = cause;
    }

// PlayerEvents.openSign @26.3..
    /**
     * PlayerOpenSignEvent と PlayerSignOpenEvent。看板の編集の画面を開く直前。
     *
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

// PlayerEvents.openSign @1.21.3..26.2
    /**
     * PlayerOpenSignEvent と PlayerSignOpenEvent。看板の編集の画面を開く直前。
     *
     *
     * @return 開いてよいか
     */
    public static boolean openSign(final net.minecraft.world.entity.player.Player player,
                                   final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                   final boolean isFrontText) {
        final io.papermc.paper.event.player.PlayerOpenSignEvent.Cause cause = signOpenCause == null
                ? io.papermc.paper.event.player.PlayerOpenSignEvent.Cause.UNKNOWN : signOpenCause;
        signOpenCause = null;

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

// PlayerEvents.mapFillBefore @1.21.5..
    /** PlayerMapFilledEvent に載せる、減らす前の空の地図の写しを控える(登録があるときだけ)。 */
    public static void mapFillBefore(final ItemStack emptyMap) {
        mapEmpty = listening(io.papermc.paper.event.player.PlayerMapFilledEvent.getHandlerList()) ? emptyMap.copy() : null;
    }

// PlayerEvents.mapEmpty @1.21.5..
    /** PlayerMapFilledEvent に載せる、減らす前の空の地図の写し。 */
    private static ItemStack mapEmpty;

// PlayerEvents.mapFilled @26.3..
    /**
     * PlayerMapFilledEvent。空の地図から地図を作った直後、持たせる前。
     *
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

// PlayerEvents.mapFilled @1.21.5..26.2
    /**
     * PlayerMapFilledEvent。空の地図から地図を作った直後、持たせる前。
     *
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
                CraftItemStack.asCraftMirror(map));
        event.callEvent();

        return CraftItemStack.unwrap(event.getCreatedMap());
    }

// PlayerEvents.readyArrowHeld @26.3..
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

// PlayerEvents.readyArrowHeld @1.21.3..26.2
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
                serverPlayer.getBukkitEntity(), CraftItemStack.asCraftMirror(bow), CraftItemStack.asCraftMirror(arrow))
                .callEvent());
    }

// PlayerEvents.armorStandManipulateCancelled @1.21.3..1.21.11
    /**
     * PlayerArmorStandManipulateEvent。防具立ての持ち物を入れ替える直前。取り出しや入れ替えを止めた枠なら
     * vanilla が断るので出さない(Paper も断る判定のあとで出す)。
     *
     * <p>読んだ位置(Paper 1.21.11): paper-server patches/sources/net/minecraft/world/entity/decoration/ArmorStand.java.patch
     *   (swapItem)
     *
     * @return 取り消されたか(取り消されたら Paper と同じく入れ替えずに true を返す)
     */
    public static boolean armorStandManipulateCancelled(final net.minecraft.world.entity.decoration.ArmorStand stand,
                                                        final net.minecraft.world.entity.player.Player player,
                                                        final net.minecraft.world.entity.EquipmentSlot slot,
                                                        final ItemStack stack, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerArmorStandManipulateEvent.getHandlerList())) {
            return false;
        }

        final ItemStack itemBySlot = stand.getItemBySlot(slot);

        if (!itemBySlot.isEmpty() && (stand.disabledSlots & 1 << slot.getFilterBit(8)) != 0
                || itemBySlot.isEmpty() && (stand.disabledSlots & 1 << slot.getFilterBit(16)) != 0) {
            return false;
        }

        return !new org.bukkit.event.player.PlayerArmorStandManipulateEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.entity.ArmorStand) stand.getBukkitEntity(),
                CraftItemStack.asCraftMirror(stack), CraftItemStack.asCraftMirror(itemBySlot),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getSlot(slot),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand)).callEvent();
    }

// PlayerEvents.sendSuggestions @1.20.5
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

// PlayerEvents.suggestionsToSend @1.15.2..1.20.4
    /**
     * AsyncPlayerSendSuggestionsEvent。補完候補をクライアントへ送る直前。送る候補を返す。
     *
     * 候補が空のときは既定で取り消し済みにして渡す(Paper と同じ)。取り消されたら空の候補を返す
     * (Paper は送らない。どちらもクライアントには何も出ない)。登録が無ければ渡された候補をそのまま返す。
     *
     */
    public static com.mojang.brigadier.suggestion.Suggestions suggestionsToSend(
            final com.mojang.brigadier.suggestion.Suggestions suggestions,
            final ServerGamePacketListenerImpl connection,
            final net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket packet) {
        if (!listening(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent.getHandlerList())) {
            return suggestions;
        }

        final com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent event =
                new com.destroystokyo.paper.event.brigadier.AsyncPlayerSendSuggestionsEvent(
                        connection.player.getBukkitEntity(), suggestions, packet.getCommand());
        event.setCancelled(suggestions.isEmpty());

        if (!event.callEvent()) {
            return new com.mojang.brigadier.suggestion.Suggestions(suggestions.getRange(), java.util.List.of());
        }

        return event.getSuggestions();
    }

// PlayerEvents.blockEntityException @1.17..1.21.1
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

// PlayerEvents.entityException @1.20..1.21.1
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

// PlayerEvents.entityException @1.16.1..1.19.4
    /**
     * ServerExceptionEvent。vanilla はエンティティの tick の例外でサーバーを落とす。
     * 落ちる前に知らせるだけで、落とす挙動は変えない(Paper は落とさずに捨てる)。
     */
    public static void entityException(final Entity entity, final Throwable t) {
        if (!listening(com.destroystokyo.paper.event.server.ServerExceptionEvent.getHandlerList())) {
            return;
        }

        final String message = String.format("Entity threw exception at %s:%s,%s,%s",
                entity.level.dimension().location(), entity.getX(), entity.getY(), entity.getZ());
        new com.destroystokyo.paper.event.server.ServerExceptionEvent(
                new com.destroystokyo.paper.exception.ServerInternalException(message, t)).callEvent();
    }
// @..1.15.1
    // AsyncPlayerSendSuggestionsEvent は Paper に無い(1.15.2 から)
// @end

// PlayerEvents.entityException @1.15..1.15.2
    /**
     * ServerExceptionEvent。vanilla はエンティティの tick の例外でサーバーを落とす。
     * 落ちる前に知らせるだけで、落とす挙動は変えない(Paper は落とさずに捨てる)。
     */
    public static void entityException(final Entity entity, final Throwable t) {
        if (!listening(com.destroystokyo.paper.event.server.ServerExceptionEvent.getHandlerList())) {
            return;
        }

        final String message = String.format("Entity threw exception at %s:%s,%s,%s",
                entity.level.getWorld().getName(), entity.getX(), entity.getY(), entity.getZ());
        new com.destroystokyo.paper.event.server.ServerExceptionEvent(
                new com.destroystokyo.paper.exception.ServerInternalException(message, t)).callEvent();
    }

// PlayerEvents.entityException @..1.14.4
    /**
     * ServerExceptionEvent。vanilla はエンティティの tick の例外でサーバーを落とす。
     * 落ちる前に知らせるだけで、落とす挙動は変えない(Paper は落とさずに捨てる)。
     */
    public static void entityException(final Entity entity, final Throwable t) {
        if (!listening(com.destroystokyo.paper.event.server.ServerExceptionEvent.getHandlerList())) {
            return;
        }

        final String message = String.format("Entity threw exception at %s:%s,%s,%s",
                entity.level.getWorld().getName(), entity.x, entity.y, entity.z);
        new com.destroystokyo.paper.event.server.ServerExceptionEvent(
                new com.destroystokyo.paper.exception.ServerInternalException(message, t)).callEvent();
    }
// @..1.21.1

    // ------------------------------------------------------------ 空中のクリック
// @end

// PlayerEvents.Interacted @..1.21.1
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

// PlayerEvents.INTERACTED @..1.21.1
    private static final java.util.Map<net.minecraft.server.level.ServerPlayer, Interacted> INTERACTED = new java.util.WeakHashMap<>();

// PlayerEvents.recordInteract @..1.21.1
    /** ブロックへの右クリックで PlayerInteractEvent を出したときに、packet の useItem が同じものに 2 度出さないよう控える。 */
    public static void recordInteract(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.InteractionHand hand, final net.minecraft.world.item.ItemStack item,
                                      final boolean deny) {
        INTERACTED.put(player, new Interacted(pos.immutable(), hand, item.copy(), deny));
    }

// PlayerEvents.listeningInteract @..1.21.1
    public static boolean listeningInteract() {
        return org.bukkit.event.player.PlayerInteractEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

// PlayerEvents.useItemAir @1.21..1.21.1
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

// PlayerEvents.useItemAir @1.20.5..1.20.6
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
        final double range = (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D);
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

// PlayerEvents.useItemAir @1.20.1..1.20.4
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
        final double range = (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D);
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
                    && net.minecraft.world.item.ItemStack.isSameItemSameTags(fired.item, item)) {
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

// PlayerEvents.useItemAir @1.20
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
        final double range = (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D);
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
                    && net.minecraft.world.item.ItemStack.isSameItemSameTags(fired.item, item)) {
                cancelled = fired.deny;
            } else {
                cancelled = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                        hit.getBlockPos(), hit.getDirection(), item, true, hand).useItemInHand() == org.bukkit.event.Event.Result.DENY;
            }
            INTERACTED.remove(player);
        }

        if (cancelled) {
            player.getBukkitEntity().updateInventory();
        }

        return cancelled;
    }

// PlayerEvents.useItemAir @1.16.3..1.19.4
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
        final double range = (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D);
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
                    && net.minecraft.world.item.ItemStack.tagMatches(fired.item, item)) {
                cancelled = fired.deny;
            } else {
                cancelled = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                        hit.getBlockPos(), hit.getDirection(), item, true, hand).useItemInHand() == org.bukkit.event.Event.Result.DENY;
            }
            INTERACTED.remove(player);
        }

        if (cancelled) {
            player.getBukkitEntity().updateInventory();
        }

        return cancelled;
    }

// PlayerEvents.useItemAir @..1.16.2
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
        final double range = (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D);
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
            if (fired != null) {
                cancelled = fired.deny;
            } else {
                cancelled = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                        hit.getBlockPos(), hit.getDirection(), item, true, hand).useItemInHand() == org.bukkit.event.Event.Result.DENY;
            }
            INTERACTED.remove(player);
        }

        if (cancelled) {
            player.getBukkitEntity().updateInventory();
        }

        return cancelled;
    }

// PlayerEvents.leftClickAir @1.21..1.21.1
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

// PlayerEvents.leftClickAir @1.20.1..1.20.6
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
        final org.bukkit.util.RayTraceResult result = level.getWorld().rayTrace(origin, origin.getDirection(), (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D),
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
                    && origin.toVector().distanceSquared(result.getHitPosition()) > 3.0D * 3.0D) {
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.LEFT_CLICK_AIR,
                        player.getItemInHand(main), main);
            }
        }
    }

// PlayerEvents.leftClickAir @1.19.2..1.20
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
        final org.bukkit.util.RayTraceResult result = level.getWorld().rayTrace(origin, origin.getDirection(), (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D),
                org.bukkit.FluidCollisionMode.NEVER, false, 0.1, entity -> entity != player.getBukkitEntity());
        if (result == null || player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.ADVENTURE) {
            org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.LEFT_CLICK_AIR,
                    player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND), net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

// PlayerEvents.leftClickAir @1.16.4..1.19.1
    /**
     * PlayerInteractEvent(空中の左クリック)。腕を振る前。CraftBukkit と同じく、目から向いている方へ線を引いて、
     * 何にも当たらなければ LEFT_CLICK_AIR を出す。結果は使わない。
     */
    public static void leftClickAir(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.level.Level level) {
        if (!listeningInteract()) {
            return;
        }

        final net.minecraft.world.phys.Vec3 from = player.getEyePosition(1.0F);
        final double range = (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D);
        final net.minecraft.world.phys.HitResult hit = level.clip(new net.minecraft.world.level.ClipContext(from,
                from.add(player.getViewVector(1.0F).scale(range)), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));

        if (hit == null || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK
                || player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.ADVENTURE) {
            org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.LEFT_CLICK_AIR,
                    player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND), net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

// PlayerEvents.leftClickAir @..1.16.3
    /**
     * PlayerInteractEvent(空中の左クリック)。腕を振る前。CraftBukkit と同じく、目から向いている方へ線を引いて、
     * 何にも当たらなければ LEFT_CLICK_AIR を出す。結果は使わない。
     */
    public static void leftClickAir(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.level.Level level) {
        if (!listeningInteract()) {
            return;
        }

        final net.minecraft.world.phys.Vec3 from = player.getEyePosition(1.0F);
        final double range = (player.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.CREATIVE ? 5.0D : 4.5D);
        final net.minecraft.world.phys.HitResult hit = level.clip(new net.minecraft.world.level.ClipContext(from,
                from.add(player.getViewVector(1.0F).scale(range)), net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));

        if (hit == null || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.LEFT_CLICK_AIR,
                    player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND), net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

// PlayerEvents.timeSet @1.15.1..1.21.1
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

// PlayerEvents.timeSet @26.4.1..
    /**
     * TimeSkipEvent(/time set)。書く直前。量が差し替えられていたらここで書いて false。
     *
     */
    public static boolean timeSet(final CommandSourceStack source, final ServerClockManager clockManager,
                                  final Holder<WorldClock> clock, final int totalTicks) {
        if (!timeListening()) {
            return true;
        }

        final long current = clockManager.getInstance(clock).totalTicks();
        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), clock, ClockTimeSkipEvent.SkipReason.COMMAND, totalTicks - current);

        if (event.isCancelled()) {
            return false;
        }

        if (current + event.getSkipAmount() == totalTicks) {
            return true;
        }

        clockManager.setTotalTicks(clock, current + event.getSkipAmount());

        return false;
    }

// PlayerEvents.timeAdd @1.15.1..1.21.1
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

// PlayerEvents.timeAdd @26.4.1..
    /** TimeSkipEvent(/time add)。 */
    public static boolean timeAdd(final CommandSourceStack source, final ServerClockManager clockManager,
                                  final Holder<WorldClock> clock, final int time) {
        if (!timeListening()) {
            return true;
        }

        final TimeSkipEvent event = timeSkip(source.getLevel().getWorld(), clock, ClockTimeSkipEvent.SkipReason.COMMAND, time);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getSkipAmount() == time) {
            return true;
        }

        clockManager.setTotalTicks(clock, Math.max(clockManager.getInstance(clock).totalTicks() + event.getSkipAmount(), 0L));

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

// PlayerEvents.mobBucketUser @26.3..
    /** 流体の無い生き物入りバケツを空けて、手に残る物を替えられた人。{@link #bucketEmpty} が控え、{@link #takeMobBucketLeft} が読む。 */
    private static net.minecraft.world.entity.player.Player mobBucketUser;

// PlayerEvents.mobBucketLeft @26.3..
    private static net.minecraft.world.item.ItemStack mobBucketLeft;

// PlayerEvents.bucketEmpty @26.3..
    /**
     * PlayerBucketEmptyEvent。バケツの中身を置く直前(1.20.6 と同じ位置)。Paper は emptyContents の中の、置けると分かった所で出す。
     * 流体の無い生き物入りバケツ(スルファーキューブ)は、MobBucketItem の emptyContents で出す。
     *
     * <p>効かないもの: 流体のバケツの {@code setItemStack}(手に残る物は vanilla の行が決める)。
     *
     * @return 置いてよいか
     */
    public static boolean bucketEmpty(final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.phys.BlockHitResult hit,
                                      final net.minecraft.world.item.ItemStack bucket,
                                      final net.minecraft.world.InteractionHand hand) {
        mobBucketUser = null;

        // 26.x の vanilla は空のバケツでも先に emptyContents を通る。Paper と同じく、中身が流体でも生き物でもなければ出さない
        if (!(player instanceof net.minecraft.server.level.ServerPlayer)
                || !(bucket.getItem() instanceof net.minecraft.world.item.BucketItem item)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList())) {
            return true;
        }

        final boolean fluid = item.getContent() instanceof net.minecraft.world.level.material.FlowingFluid;

        if (!fluid && !(item instanceof net.minecraft.world.item.MobBucketItem)) {
            return true;
        }

        final org.bukkit.event.player.PlayerBucketEmptyEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                level, player, pos, hit.getBlockPos(), hit.getDirection(), bucket, hand);

        if (event.isCancelled()) {
            player.containerMenu.sendAllDataToRemote();

            return false;
        }

        if (!fluid && !org.bukkit.inventory.ItemStack.of(org.bukkit.Material.BUCKET).equals(event.getItemStack())) {
            mobBucketUser = player;
            mobBucketLeft = org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getItemStack());
        }

        return true;
    }

// PlayerEvents.hasMobBucketLeft @26.3..
    /** {@link #bucketEmpty} で、手に残る物を替えられたか。 */
    public static boolean hasMobBucketLeft(final net.minecraft.world.entity.player.Player player) {
        return mobBucketUser == player;
    }

// PlayerEvents.takeMobBucketLeft @26.3..
    /** 替えられた物を返して、控えを消す。 */
    public static net.minecraft.world.item.ItemStack takeMobBucketLeft() {
        mobBucketUser = null;

        return mobBucketLeft;
    }

// PlayerEvents.bucketEmpty @26.1.1..26.2
    /**
     * PlayerBucketEmptyEvent。バケツの中身を置く直前(1.20.6 と同じ位置)。Paper は emptyContents の中の、置けると分かった所で出す。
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

// PlayerEvents.bucketEmpty @1.21.5..1.21.11
    /**
     * PlayerBucketEmptyEvent。バケツの中身を置く直前(1.20.6 と同じ位置)。Paper は emptyContents の中の、置けると分かった所で出す。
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
        if (!(player instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                level, player, pos, hit.getBlockPos(), hit.getDirection(), bucket, hand).isCancelled();
    }

// PlayerEvents.bucketEmpty @1.21.3..1.21.4
    /**
     * PlayerBucketEmptyEvent。バケツの中身を置く直前(1.20.6 と同じ位置)。Paper は emptyContents の中の、置けると分かった所で出す。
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
        if (!(player instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(
                (net.minecraft.server.level.ServerLevel) level, player, pos, hit.getBlockPos(), hit.getDirection(), bucket, hand).isCancelled();
    }
// @1.16.4..1.21.1

    // ------------------------------------------------------------ カボチャを刈る
// @end

// PlayerEvents.pumpkinDrops @1.16.4..1.21.1
    /** 刈る前のイベントが通ったときの落とす物。登録が無ければ null。{@link #pumpkinDrop} が読む。 */
    private static java.util.List<org.bukkit.inventory.ItemStack> pumpkinDrops;

// PlayerEvents.pumpkinShear @1.19.2..1.21.1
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

// PlayerEvents.pumpkinShear @1.16.4..1.19.1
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
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(tool), ShifuEvents.hand(hand), drops);
        if (!event.callEvent()) {
            return false;
        }

        pumpkinDrops = event.getDrops();
        return true;
    }

// PlayerEvents.pumpkinDrop @1.16.4..1.21.1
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

// PlayerEvents.pumpkinSpawn @1.16.4..1.21.1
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

// PlayerEvents.bucketPickup @1.17.1..1.19.4
    /**
     * PlayerBucketFillEvent。バケツで汲む直前。Paper の {@code BucketItem.use} の CraftBukkit の節と同じ。
     * 差し替えた持ち物({@code setItemStack})は vanilla の行が持つので使っていない。
     *
     *
     * @return 汲んでよいか
     */
    public static boolean bucketPickup(final net.minecraft.world.entity.player.Player user,
                                     final net.minecraft.world.level.Level level,
                                     final net.minecraft.core.BlockPos pos,
                                     final net.minecraft.world.phys.BlockHitResult hit,
                                     final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.level.block.state.BlockState state) {
        if (!(user instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.item.ItemStack dummyFluid = ((net.minecraft.world.level.block.BucketPickup) state.getBlock()).pickupBlock(org.bukkit.craftbukkit.util.DummyGeneratorAccess.INSTANCE, pos, state);
        if (dummyFluid.isEmpty()) return false;
        org.bukkit.event.player.PlayerBucketFillEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent((net.minecraft.server.level.ServerLevel) level, user, pos, pos, hit.getDirection(), stack, dummyFluid.getItem(), hand);
        if (event.isCancelled()) {
            ((net.minecraft.server.level.ServerPlayer) user).connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
            ((net.minecraft.server.level.ServerPlayer) user).getBukkitEntity().updateInventory();
            return false;
        }
        return true;
    }

// PlayerEvents.bucketPickup @1.17
    /**
     * PlayerBucketFillEvent。バケツで汲む直前。Paper の {@code BucketItem.use} の CraftBukkit の節と同じ。
     * 差し替えた持ち物({@code setItemStack})は vanilla の行が持つので使っていない。
     *
     *
     * @return 汲んでよいか
     */
    public static boolean bucketPickup(final net.minecraft.world.entity.player.Player user,
                                     final net.minecraft.world.level.Level level,
                                     final net.minecraft.core.BlockPos pos,
                                     final net.minecraft.world.phys.BlockHitResult hit,
                                     final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.level.block.state.BlockState state) {
        if (!(user instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.item.ItemStack dummyFluid = ((net.minecraft.world.level.block.BucketPickup) state.getBlock()).pickupBlock(org.bukkit.craftbukkit.util.DummyGeneratorAccess.INSTANCE, pos, state);
        org.bukkit.event.player.PlayerBucketFillEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent((net.minecraft.server.level.ServerLevel) level, user, pos, pos, hit.getDirection(), stack, dummyFluid.getItem(), hand);
        if (event.isCancelled()) {
            ((net.minecraft.server.level.ServerPlayer) user).connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
            ((net.minecraft.server.level.ServerPlayer) user).getBukkitEntity().updateInventory();
            return false;
        }
        return true;
    }

// PlayerEvents.bucketPickup @1.16.1..1.16.5
    /**
     * PlayerBucketFillEvent。バケツで汲む直前。Paper の {@code BucketItem.use} の CraftBukkit の節と同じ。
     * 差し替えた持ち物({@code setItemStack})は vanilla の行が持つので使っていない。
     *
     *
     * @return 汲んでよいか
     */
    public static boolean bucketPickup(final net.minecraft.world.entity.player.Player user,
                                     final net.minecraft.world.level.Level level,
                                     final net.minecraft.core.BlockPos pos,
                                     final net.minecraft.world.phys.BlockHitResult hit,
                                     final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.level.block.state.BlockState state) {
        if (!(user instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.level.material.Fluid dummyFluid = ((net.minecraft.world.level.block.BucketPickup) state.getBlock()).takeLiquid(org.bukkit.craftbukkit.util.DummyGeneratorAccess.INSTANCE, pos, state);
        org.bukkit.event.player.PlayerBucketFillEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent((net.minecraft.server.level.ServerLevel) level, user, pos, pos, hit.getDirection(), stack, dummyFluid.getBucket(), hand);
        if (event.isCancelled()) {
            ((net.minecraft.server.level.ServerPlayer) user).connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
            ((net.minecraft.server.level.ServerPlayer) user).getBukkitEntity().updateInventory();
            return false;
        }
        return true;
    }

// PlayerEvents.bucketPickup @1.14.4..1.15.2
    /**
     * PlayerBucketFillEvent。バケツで汲む直前。Paper の {@code BucketItem.use} の CraftBukkit の節と同じ。
     * 差し替えた持ち物({@code setItemStack})は vanilla の行が持つので使っていない。
     *
     *
     * @return 汲んでよいか
     */
    public static boolean bucketPickup(final net.minecraft.world.entity.player.Player user,
                                     final net.minecraft.world.level.Level level,
                                     final net.minecraft.core.BlockPos pos,
                                     final net.minecraft.world.phys.BlockHitResult hit,
                                     final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.level.block.state.BlockState state) {
        if (!(user instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.level.material.Fluid dummyFluid = ((net.minecraft.world.level.block.BucketPickup) state.getBlock()).takeLiquid(org.bukkit.craftbukkit.util.DummyGeneratorAccess.INSTANCE, pos, state);
        org.bukkit.event.player.PlayerBucketFillEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent(level, user, pos, pos, hit.getDirection(), stack, dummyFluid.getBucket(), hand);
        if (event.isCancelled()) {
            ((net.minecraft.server.level.ServerPlayer) user).connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
            ((net.minecraft.server.level.ServerPlayer) user).getBukkitEntity().updateInventory();
            return false;
        }
        return true;
    }

// PlayerEvents.bucketPickup @1.14.3
    /**
     * PlayerBucketFillEvent。バケツで汲む直前。Paper の {@code BucketItem.use} の CraftBukkit の節と同じ。
     * 差し替えた持ち物({@code setItemStack})は vanilla の行が持つので使っていない。
     *
     *
     * @return 汲んでよいか
     */
    public static boolean bucketPickup(final net.minecraft.world.entity.player.Player user,
                                     final net.minecraft.world.level.Level level,
                                     final net.minecraft.core.BlockPos pos,
                                     final net.minecraft.world.phys.BlockHitResult hit,
                                     final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.level.block.state.BlockState state) {
        if (!(user instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.level.material.Fluid dummyFluid = ((net.minecraft.world.level.block.BucketPickup) state.getBlock()).takeLiquid(org.bukkit.craftbukkit.util.DummyGeneratorAccess.INSTANCE, pos, state);
        org.bukkit.event.player.PlayerBucketFillEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent(user, pos.getX(), pos.getY(), pos.getZ(), null, stack, dummyFluid.getBucket(), hand);
        if (event.isCancelled()) {
            ((net.minecraft.server.level.ServerPlayer) user).connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
            ((net.minecraft.server.level.ServerPlayer) user).getBukkitEntity().updateInventory();
            return false;
        }
        return true;
    }

// PlayerEvents.bucketPickup @..1.14.2
    /**
     * PlayerBucketFillEvent。バケツで汲む直前。Paper の {@code BucketItem.use} の CraftBukkit の節と同じ。
     * 差し替えた持ち物({@code setItemStack})は vanilla の行が持つので使っていない。
     *
     *
     * @return 汲んでよいか
     */
    public static boolean bucketPickup(final net.minecraft.world.entity.player.Player user,
                                     final net.minecraft.world.level.Level level,
                                     final net.minecraft.core.BlockPos pos,
                                     final net.minecraft.world.phys.BlockHitResult hit,
                                     final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.level.block.state.BlockState state) {
        if (!(user instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.level.material.Fluid dummyFluid = ((net.minecraft.world.level.block.BucketPickup) state.getBlock()).takeLiquid(org.bukkit.craftbukkit.util.DummyGeneratorAccess.INSTANCE, pos, state);
        org.bukkit.event.player.PlayerBucketFillEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent(user, pos.getX(), pos.getY(), pos.getZ(), null, stack, dummyFluid.getBucket(), hand);
        if (event.isCancelled()) {
            ((net.minecraft.server.level.ServerPlayer) user).getBukkitEntity().updateInventory();
            return false;
        }
        return true;
    }

// PlayerEvents.attackVelocity @..26.3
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

// PlayerEvents.attackVelocity @26.4.1..
    /**
     * PlayerVelocityEvent。攻撃で飛ばされたプレイヤーへ速度を送る直前(Paper の {@code Player.attack})。
     * 取り消されたら送らない。速度が変えられていたら {@code setVelocity} で入れ直す。
     *
     * @return 送ってよいか
     */
    public static boolean attackVelocity(final net.minecraft.world.entity.Entity target, final net.minecraft.world.phys.Vec3 velocity) {
        // 26.4.1 の vanilla は、プレイヤーが操る馬や船を殴ったときも操るプレイヤーへ速度を送る。Paper はそのときは出さない
        if (!(target instanceof ServerPlayer) || !ShifuEvents.listening(org.bukkit.event.player.PlayerVelocityEvent.getHandlerList())) {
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

// PlayerEvents.horseOpen @26.1.1..
    /**
     * InventoryOpenEvent(馬などの持ち物)。画面を開く直前。Paper は持ち物の画面を先に作って渡す。
     * vanilla は画面を開く処理の中で作るので、見せるための画面を別に作る(番号は 0。プラグインが変えた分は残らない)。
     *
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

// PlayerEvents.knotPlaced @1.19.2..1.21.1
    /**
     * HangingPlaceEvent。引き紐で柵に結び目を作った直後。取り消されたら呼ぶ側が結び目を消す(Paper と同じ)。
     * vanilla の {@code bindPlayerMobs} は手を受け取らないので、主手として渡す。
     *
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

// PlayerEvents.knotPlaced @..1.19.1
    /**
     * HangingPlaceEvent。引き紐で柵に結び目を作った直後。取り消されたら呼ぶ側が結び目を消す(Paper と同じ)。
     * vanilla の {@code bindPlayerMobs} は手を受け取らないので、手は渡さない(このバージョンの API も取らない)。
     *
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
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos), org.bukkit.block.BlockFace.SELF).callEvent();
    }
// @1.21.1..

    // ------------------------------------------------------------ 大釜とバケツ
// @end

// PlayerEvents.cauldronHit @1.21.1..
    private static net.minecraft.core.Direction cauldronHit;

// PlayerEvents.cauldronHit @1.21.1..
    /** 大釜を使った面。Paper は {@code interact} の引数に足して渡す。 */
    public static void cauldronHit(final net.minecraft.core.Direction direction) {
        cauldronHit = direction;
    }

// PlayerEvents.cauldronFill @26.1.1..
    /**
     * PlayerBucketFillEvent。大釜から汲む直前。差し替えた持ち物は vanilla の行が持つので使っていない。
     * Paper と同じく、当てた面が分からないときは出さない。
     *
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

// PlayerEvents.cauldronFill @1.21.5..1.21.11
    /**
     * PlayerBucketFillEvent。大釜から汲む直前。差し替えた持ち物は vanilla の行が持つので使っていない。
     *
     *
     * @return 汲んでよいか
     */
    public static boolean cauldronFill(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.core.BlockPos pos, final net.minecraft.world.item.ItemStack empty,
                                       final net.minecraft.world.item.ItemStack filled, final net.minecraft.world.InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketFillEvent(level, player, pos, pos, cauldronHit, empty, filled.getItem(), hand).isCancelled();
    }

// PlayerEvents.cauldronFill @1.21.1..1.21.4
    /**
     * PlayerBucketFillEvent。大釜から汲む直前。差し替えた持ち物は vanilla の行が持つので使っていない。
     *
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

// PlayerEvents.cauldronEmpty @26.1.1..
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

// PlayerEvents.cauldronEmpty @1.21.5..1.21.11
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

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerBucketEmptyEvent(level, player, pos, pos, cauldronHit, filled, hand).isCancelled();
    }

// PlayerEvents.cauldronEmpty @1.21.1..1.21.4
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

// PlayerEvents.horseOpen @1.21.11
    /**
     * InventoryOpenEvent(馬などの持ち物)。画面を開く直前。Paper は持ち物の画面を先に作って渡す。
     * vanilla は画面を開く処理の中で作るので、見せるための画面を別に作る(番号は 0。プラグインが変えた分は残らない)。
     *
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

// PlayerEvents.commandBlock @..1.21.1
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

// PlayerEvents.horseOpen @1.21..1.21.10
    /**
     * InventoryOpenEvent(馬などの持ち物)。画面を開く直前。Paper は持ち物の画面を先に作って渡す。
     * vanilla は画面を開く処理の中で作るので、見せるための画面を別に作る(番号は 0。プラグインが変えた分は残らない)。
     *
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

// PlayerEvents.horseOpen @1.17..1.20.6
    /**
     * InventoryOpenEvent(馬などの持ち物)。画面を開く直前。Paper は持ち物の画面を先に作って渡す。
     * vanilla は画面を開く処理の中で作るので、見せるための画面を別に作る(番号は 0。プラグインが変えた分は残らない)。
     *
     *
     * @return 開いてよいか
     */
    public static boolean horseOpen(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.entity.animal.horse.AbstractHorse horse,
                                    final net.minecraft.world.Container container) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryOpenEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.inventory.AbstractContainerMenu menu = new net.minecraft.world.inventory.HorseInventoryMenu(0, player.getInventory(), container, horse);
        menu.setTitle(horse.getDisplayName());

        return org.bukkit.craftbukkit.event.CraftEventFactory.callInventoryOpenEvent(player, menu) != null;
    }

// PlayerEvents.horseOpen @..1.16.5
    /**
     * InventoryOpenEvent(馬などの持ち物)。画面を開く直前。Paper は持ち物の画面を先に作って渡す。
     * vanilla は画面を開く処理の中で作るので、見せるための画面を別に作る(番号は 0。プラグインが変えた分は残らない)。
     *
     *
     * @return 開いてよいか
     */
    public static boolean horseOpen(final net.minecraft.server.level.ServerPlayer player, final net.minecraft.world.entity.animal.horse.AbstractHorse horse,
                                    final net.minecraft.world.Container container) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryOpenEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.inventory.AbstractContainerMenu menu = new net.minecraft.world.inventory.HorseInventoryMenu(0, player.inventory, container, horse);
        menu.setTitle(horse.getDisplayName());

        return org.bukkit.craftbukkit.event.CraftEventFactory.callInventoryOpenEvent(player, menu) != null;
    }

// PlayerEvents.configureTask @1.21.9..
    /**
     * AsyncPlayerConnectionConfigureEvent。任意の設定タスク(リソースパックなど)のあとに足すタスクで、
     * Paper の設定フェーズのスレッド({@code PaperConfigurationTask.CONFIGURATION_POOL})で出す(Paper と同じ)。
     * 出し終えたら主スレッドでタスクを閉じる。Paper は出したスレッドのまま閉じるので、次のタスクもそのスレッドで始まる。
     * vanilla は設定のタスクを主スレッドで進めるので、Shifu はそちらに合わせた。
     * 登録が無ければ足さない(Paper は足して、すぐ閉じる)。
     *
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

// PlayerEvents.SpawnPrepare @1.21.9..
    /** 参加の位置を決めるタスク(PrepareSpawnTask)ごとの控え。 */
    private static final class SpawnPrepare {
        /** 設定の相手。相手がタスクを持つので弱い参照にする(強い参照だと WeakHashMap のキーが消えない)。 */
        private java.lang.ref.WeakReference<ServerConfigurationPacketListenerImpl> listener;
        private com.mojang.authlib.GameProfile profile;
        private boolean newPlayer;
        private Location vanilla;
        private java.util.concurrent.CompletableFuture<Location> decided;
        private Location moved;
    }

// PlayerEvents.SPAWN_PREPARE @1.21.9..
    private static final java.util.Map<Object, SpawnPrepare> SPAWN_PREPARE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

// PlayerEvents.spawnTaskOwner @1.21.9..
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

// PlayerEvents.spawnNewPlayer @1.21.9..
    /** 保存されたデータが無い(初めての参加)か。PrepareSpawnTask.start が読んだ直後。 */
    public static void spawnNewPlayer(final Object task, final boolean newPlayer) {
        final SpawnPrepare prepare = SPAWN_PREPARE.get(task);

        if (prepare != null) {
            prepare.newPlayer = newPlayer;
        }
    }

// PlayerEvents.spawnLocation @1.21.9..
    /**
     * PlayerSpawnLocationEvent と AsyncPlayerSpawnLocationEvent。出る位置が決まり、まわりのチャンクを読む前(Paper と同じ位置)。
     * Spigot の方を先に主スレッドで、Paper の方をそのあと設定フェーズのスレッドで出し、終わるまで待つ(Paper と同じ)。
     * 位置が変わったら true を返し、呼ぶ側は {@link #spawnMoved} の位置で Preparing を作り直す
     * (vanilla の Preparing のフィールドは final なので。Paper は final を外して書き換える)。作り直しのぶん 1 tick 遅れる。
     *
     * <p>Spigot の方に渡すプレイヤーは、Paper と同じくオーバーワールドに作った ServerPlayer。Paper はそれを参加するプレイヤーに使い回すが、
     * Shifu は使い回さない(vanilla は spawn で作り直し、使い回すには final のフィールドを書き換える)。
     * このイベントで持ったプレイヤーは、参加したプレイヤーとは別のものになる。
     *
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

// PlayerEvents.spawnMoved @1.21.9..
    /** {@link #spawnLocation} で変わった位置(変わっていなければ null)。読んだら控えを消す。 */
    public static Location spawnMoved(final Object task) {
        final SpawnPrepare prepare = SPAWN_PREPARE.get(task);

        if (prepare == null || prepare.moved == null) {
            return null;
        }

        SPAWN_PREPARE.remove(task);

        return prepare.moved;
    }

// PlayerEvents.CONFIGURE_POOL @1.21.7..1.21.8
    /**
     * AsyncPlayerConnectionConfigureEvent を出すスレッド。このバージョンの Paper の PaperConfigurationTask.CONFIGURATION_POOL は private なので、
     * 同じ作り(名前「Configuration Thread #n」のキャッシュ付きのプール)で持つ。
     */
    private static final java.util.concurrent.ExecutorService CONFIGURE_POOL = java.util.concurrent.Executors.newCachedThreadPool(
            new com.google.common.util.concurrent.ThreadFactoryBuilder().setNameFormat("Configuration Thread #%d")
                    .setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(com.mojang.logging.LogUtils.getLogger())).build());

// PlayerEvents.configureTask @1.21.7..1.21.8
    /**
     * AsyncPlayerConnectionConfigureEvent。任意の設定タスク(リソースパックなど)のあとに足すタスクで、
     * 設定フェーズのスレッド({@link #CONFIGURE_POOL})で出す(Paper と同じ)。
     * 出し終えたら主スレッドでタスクを閉じる。Paper は出したスレッドのまま閉じるので、次のタスクもそのスレッドで始まる。
     * vanilla は設定のタスクを主スレッドで進めるので、Shifu はそちらに合わせた。
     * 登録が無ければ足さない(Paper は足して、すぐ閉じる)。
     *
     */
    public static net.minecraft.server.network.ConfigurationTask configureTask(final ServerConfigurationPacketListenerImpl listener,
                                                                               final MinecraftServer server) {
        return new net.minecraft.server.network.ConfigurationTask() {
            @Override
            public void start(final java.util.function.Consumer<net.minecraft.network.protocol.Packet<?>> task) {
                CONFIGURE_POOL.execute(() -> {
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

// PlayerEvents.rideSneak @1.19.4..1.21.1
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

// PlayerEvents.linksSendJoined @1.21..1.21.6
    /**
     * PlayerLinksSendEvent。参加のとき(ログインの packet を送った直後、PlayerJoinEvent の前)。リンクが変わっていれば送り直す。
     * このバージョンの Paper はログインの段でプレイヤーを先に作り、設定フェーズの始めに出す。vanilla は設定フェーズにプレイヤーが
     * まだいないので、本物のプレイヤーができてから出す(Paper と同じく PlayerLoginEvent と PlayerJoinEvent の間)。
     * クライアントは設定フェーズで vanilla のリンクを受け取り、ここで送り直したリンクで置き換わる。設定のやり直しでは出さない。
     *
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

// PlayerEvents.fishBucket @1.16.5
    /**
     * PlayerBucketFishEvent(魚をバケツに入れる直前。PlayerBucketEntityEvent の子で、登録の表も同じ)。
     * 取り消されたら、持ち物と魚をクライアントへ送り直す(Paper と同じ。クライアントは魚が消えたと思っている)。
     *
     * <p>渡すバケツには、vanilla の {@code saveToBucketTag}(protected で呼べない)と同じ控えを写す。
     * 写すのは名前(AbstractFish)と熱帯魚の模様(TropicalFish の BucketVariantTag)で、このバージョンで上書きしているのはこの 2 つだけ。
     * 差し替えたバケツは vanilla の行が持つので使っていない。
     *
     *
     * @return 入れてよいか
     */
    public static boolean fishBucket(final net.minecraft.world.entity.animal.AbstractFish fish,
                                     final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.item.ItemStack water,
                                     final net.minecraft.world.item.ItemStack filled) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerBucketEntityEvent.getHandlerList())) {
            return true;
        }

        if (fish.hasCustomName()) {
            filled.setHoverName(fish.getCustomName());
        }
        if (fish instanceof net.minecraft.world.entity.animal.TropicalFish tropical) {
            filled.getOrCreateTag().putInt("BucketVariantTag", tropical.getVariant());
        }

        if (!org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerFishBucketEvent(fish, player, water, filled).isCancelled()) {
            return true;
        }

        serverPlayer.refreshContainer(serverPlayer.containerMenu);
        serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundAddMobPacket(fish));
        serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(fish.getId(), fish.getEntityData(), true));
        return false;
    }
}
