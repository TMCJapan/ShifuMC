package dev.shifu.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import dev.shifu.event.ShifuBootstrap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import org.bukkit.Bukkit;

/**
 * Paper 独自のコマンド(/paper、/mspt、/callback、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドの木に入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときは木を vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>読んだ位置(Paper 1.21.4): Paper@12d8fe0be paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@12d8fe0be paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:160(呼ぶ所。プラグインを読むのは 214 行)
 */
public final class PaperOwnCommands {

    /** beforePlugins で足した根の子。afterPlugins で、vanilla でプラグインが無ければ外す */
    private static List<CommandNode<CommandSourceStack>> added = List.of();

    private PaperOwnCommands() {
    }

    /** DedicatedServer.initServer で、CraftServer を作ったあと、プラグインを読む直前に呼ぶ(patches/wire の DedicatedServer の規則)。 */
    public static void beforePlugins(final net.minecraft.server.MinecraftServer server, final CommandDispatcher<CommandSourceStack> dispatcher) {
        final RootCommandNode<CommandSourceStack> root = dispatcher.getRoot();
        final Map<String, CommandNode<CommandSourceStack>> before = children(root);
        io.papermc.paper.command.PaperCommands.registerCommands(server);

        added = keepExisting(root, before);
    }

    /** DedicatedServer.initServer の enablePlugins(POSTWORLD) のすぐあとに呼ぶ。プラグインの数はここで決まっている。 */
    public static void afterPlugins(final CommandDispatcher<CommandSourceStack> dispatcher) {
        final List<CommandNode<CommandSourceStack>> nodes = added;
        added = List.of();

        if (ShifuBootstrap.paperBukkitCommands || Bukkit.getPluginManager().getPlugins().length > 0) {
            return;
        }

        final RootCommandNode<CommandSourceStack> root = dispatcher.getRoot();

        for (final CommandNode<CommandSourceStack> node : nodes) {
            if (root.getChild(node.getName()) == node) {
                root.removeCommand(node.getName());
            }
        }
    }

    private static Map<String, CommandNode<CommandSourceStack>> children(final RootCommandNode<CommandSourceStack> root) {
        final Map<String, CommandNode<CommandSourceStack>> map = new HashMap<>();

        for (final CommandNode<CommandSourceStack> child : root.getChildren()) {
            map.put(child.getName(), child);
        }

        return map;
    }

    /** 登録で増えた根の子を返す。vanilla では、置き換わった vanilla と MOD のコマンドを元のノードに戻す。 */
    private static List<CommandNode<CommandSourceStack>> keepExisting(final RootCommandNode<CommandSourceStack> root,
                                                                      final Map<String, CommandNode<CommandSourceStack>> before) {
        final List<CommandNode<CommandSourceStack>> mine = new ArrayList<>();

        for (final CommandNode<CommandSourceStack> child : new ArrayList<>(root.getChildren())) {
            final CommandNode<CommandSourceStack> old = before.get(child.getName());

            if (old == child) {
                continue;
            }

            if (old != null && !ShifuBootstrap.paperBukkitCommands
                    && !((Object) old instanceof io.papermc.paper.command.brigadier.bukkit.BukkitCommandNode)) {
                root.removeCommand(child.getName());
                root.addChild(old);
                continue;
            }

            mine.add(child);
        }

        return List.copyOf(mine);
    }
}
