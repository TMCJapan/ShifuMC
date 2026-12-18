// MinecraftNamespace.java @1.20.6..
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.tree.CommandNode;
// @1.21.4..
import com.mojang.brigadier.tree.LiteralCommandNode;
// @end
import com.mojang.brigadier.tree.RootCommandNode;

import net.minecraft.commands.CommandSourceStack;

/**
 * vanilla のコマンドの {@code minecraft:<名前>} の別名を、プラグインの API から引けるようにする。
 *
 * <p>Paper は {@code Commands} の構築子の末尾で、根の全部の子に {@code minecraft:<名前>} の別名を足す。
 * {@code Bukkit.dispatchCommand} と {@code CommandMap}({@code BukkitBrigForwardingMap})は根の子を名前で
 * 引くので、Paper では {@code minecraft:list} で vanilla の list を引ける。
 *
 * <p>Shifu は vanilla の dispatcher の木に別名を足さない。足すと、プラグインが無くても {@code /help} の一覧、
 * 補完、クライアントへ送る木が vanilla と変わる。代わりに、Paper と同じ形の別名だけを根に持つ dispatcher を
 * 別に作り、API の側({@code ApiMirrorRootNode}、{@code VanillaCommandWrapper}、{@code CraftServer.dispatchCommand})
 * から引く。差し込む位置は {@code patches/adapter/minecraft-namespace.rules}。
 */
public final class MinecraftNamespace {
    /** 別名を作ったときの vanilla の dispatcher と、別名だけを根に持つ dispatcher。 */
    private record Made(CommandDispatcher<CommandSourceStack> vanilla, CommandDispatcher<CommandSourceStack> aliases) {
    }

    /**
     * いちばん新しい Commands と、その 1 つ前の分。データパックを読み直すと作り直す。
     * 読み直しに失敗すると、サーバーは前の Commands を使い続ける。
     */
    private static volatile Made made;
    private static volatile Made previous;

    private MinecraftNamespace() {
    }

// MinecraftNamespace.build @1.21.4..
    /**
     * {@code PaperCommands.setDispatcher} から。{@code Commands} を作った直後で、プラグインのコマンドはまだ無い。
     * 根の子のうち vanilla のコマンドに、1.21.4 からの Paper と同じ形の別名を作る。
     * ノードを丸ごと写した別名({@code PaperBrigadier.copyLiteral})。Paper はサーバーが使う {@code Commands}
     * ({@code ReloadableServerResources} が作るもの)の別名をこの形で作る。
     */
    public static void build(final CommandDispatcher<CommandSourceStack> dispatcher) {
        final CommandDispatcher<CommandSourceStack> aliases = new CommandDispatcher<>();

        for (final CommandNode<CommandSourceStack> node : dispatcher.getRoot().getChildren()) {
            if (node instanceof LiteralCommandNode<CommandSourceStack> literal && vanilla(node)) {
                aliases.getRoot().addChild(io.papermc.paper.command.brigadier.PaperBrigadier.copyLiteral(
                        "minecraft:" + node.getName(), literal));
            }
        }

        previous = made;
        made = new Made(dispatcher, aliases);
    }

// MinecraftNamespace.build @1.20.6..1.21.3
    /**
     * {@code PaperCommands.setDispatcher} から。{@code Commands} を作った直後で、プラグインのコマンドはまだ無い。
     * 根の子のうち vanilla のコマンドに、1.21.3 までの Paper と同じ形の別名を作る。
     * redirect をたどった先(最初の redirect しないノード)へ redirect する別名で、実行と述語もたどった先から取る。
     * brigadier は redirect の先の redirect をたどらない({@code tp} は {@code teleport} へ redirect している)。
     */
    public static void build(final CommandDispatcher<CommandSourceStack> dispatcher) {
        final CommandDispatcher<CommandSourceStack> aliases = new CommandDispatcher<>();

        for (final CommandNode<CommandSourceStack> node : dispatcher.getRoot().getChildren()) {
            if (!vanilla(node)) {
                continue;
            }

            CommandNode<CommandSourceStack> target = node;

            while (target.getRedirect() != null) {
                target = target.getRedirect();
            }

            aliases.register(com.mojang.brigadier.builder.LiteralArgumentBuilder
                    .<CommandSourceStack>literal("minecraft:" + node.getName())
                    .executes(target.getCommand())
                    .requires(target.getRequirement())
                    .redirect(target));
        }

        previous = made;
        made = new Made(dispatcher, aliases);
    }

    /** その dispatcher に作った別名の dispatcher。作っていなければ null。 */
    private static CommandDispatcher<CommandSourceStack> aliasesOf(final CommandDispatcher<CommandSourceStack> dispatcher) {
        for (final Made one : new Made[] {made, previous}) {
            if (one != null && one.vanilla() == dispatcher) {
                return one.aliases();
            }
        }

        return null;
    }

    /**
     * {@code ApiMirrorRootNode.getChild} から。根に {@code name} が無く、別名にあればその別名。
     * 根にあるとき(プラグインが {@code minecraft:<名前>} を自分で登録したときも)は null で、根の子を使わせる。
     */
    public static CommandNode<CommandSourceStack> alias(final CommandDispatcher<CommandSourceStack> dispatcher, final String name) {
        final CommandDispatcher<CommandSourceStack> aliases = aliasesOf(dispatcher);

        if (aliases == null || dispatcher.getRoot().getChild(name) != null) {
            return null;
        }

        return aliases.getRoot().getChild(name);
    }

    /**
     * {@code ApiMirrorRootNode.getChildren} から。根の子のあとに、根に同じ名前が無い別名を並べた写し。
     * 別名を作っていなければ null。
     */
    public static Collection<CommandNode<CommandSourceStack>> children(final CommandDispatcher<CommandSourceStack> dispatcher) {
        final CommandDispatcher<CommandSourceStack> aliases = aliasesOf(dispatcher);

        if (aliases == null) {
            return null;
        }

        final RootCommandNode<CommandSourceStack> root = dispatcher.getRoot();
        final List<CommandNode<CommandSourceStack>> all = new ArrayList<>(root.getChildren());

        for (final CommandNode<CommandSourceStack> alias : aliases.getRoot().getChildren()) {
            if (root.getChild(alias.getName()) == null) {
                all.add(alias);
            }
        }

        return all;
    }

    /** {@code ApiMirrorRootNode.removeCommand} から。Paper では根から別名も消える。 */
    public static void remove(final CommandDispatcher<CommandSourceStack> dispatcher, final String name) {
        final CommandDispatcher<CommandSourceStack> aliases = aliasesOf(dispatcher);

        if (aliases != null) {
            aliases.getRoot().removeCommand(name);
        }
    }

    /** {@code ApiMirrorRootNode.clearAll} から。 */
    public static void clear(final CommandDispatcher<CommandSourceStack> dispatcher) {
        final CommandDispatcher<CommandSourceStack> aliases = aliasesOf(dispatcher);

        if (aliases != null) {
            aliases.getRoot().clearAll();
        }
    }

    /**
     * {@code CraftServer.dispatchCommand}(1.21.6 から)と {@code VanillaCommandWrapper.tabComplete} から。
     * 根で何も引けず、別名で引けるなら、別名で読み直した結果。
     * それ以外は渡された結果をそのまま返す。
     */
    public static ParseResults<CommandSourceStack> parse(final CommandDispatcher<CommandSourceStack> dispatcher,
                                                         final ParseResults<CommandSourceStack> results,
                                                         final String command, final CommandSourceStack source) {
        final CommandDispatcher<CommandSourceStack> aliases = aliasesOf(dispatcher);

        if (aliases == null || !results.getContext().getNodes().isEmpty()) {
            return results;
        }

        final ParseResults<CommandSourceStack> again = aliases.parse(command, source);
        return again.getContext().getNodes().isEmpty() ? results : again;
    }

    /**
     * {@code VanillaCommandWrapper.execute} から。最初の語が根に無く別名にあれば、別名で読んで実行して true。
     * それ以外は false で、元の {@code performPrefixedCommand} に任せる。
     */
    public static boolean perform(final net.minecraft.commands.Commands commands, final CommandSourceStack source,
                                  final String command) {
        final CommandDispatcher<CommandSourceStack> dispatcher = commands.getDispatcher();
        final int space = command.indexOf(' ');

        if (alias(dispatcher, space < 0 ? command : command.substring(0, space)) == null) {
            return false;
        }

        commands.performCommand(aliasesOf(dispatcher).parse(command, source), command);
        return true;
    }

    /**
     * Paper の別名の塊が対象にするのは、{@code Commands} の構築子が登録した vanilla のコマンド。Shifu の根には、
     * 同じ構築子の中({@code setConsumer} の呼び出しの直前)で Fabric API の {@code CommandRegistrationCallback} が
     * 足した MOD のコマンドも並ぶので、実行({@code executes})の型の名前で分ける。実行はラムダかメソッド参照で、
     * 型の名前はそれを書いたクラスの名前で始まる({@code net.minecraft.server.commands.ListPlayersCommand$$Lambda/...})。
     */
    private static boolean vanilla(final CommandNode<CommandSourceStack> node) {
        Command<CommandSourceStack> command = firstCommand(node);

        if (command == null && node.getRedirect() != null) {
            command = firstCommand(node.getRedirect());
        }

        return command != null && command.getClass().getName().startsWith("net.minecraft.");
    }

    /** そのノードか子孫で最初に見つかる実行。redirect はたどらない。 */
    private static Command<CommandSourceStack> firstCommand(final CommandNode<CommandSourceStack> node) {
        if (node.getCommand() != null) {
            return node.getCommand();
        }

        for (final CommandNode<CommandSourceStack> child : node.getChildren()) {
            final Command<CommandSourceStack> found = firstCommand(child);

            if (found != null) {
                return found;
            }
        }

        return null;
    }
}
