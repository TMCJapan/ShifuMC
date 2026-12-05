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
import net.minecraft.server.MinecraftServer;
import org.bukkit.Bukkit;

/**
 * Paper 独自のコマンド(/paper、/mspt、/callback、/plugins、/version)を、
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
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources の構築子)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 1.21.5): Paper@39203a65e paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@39203a65e paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:114(呼ぶ所。プラグインを読むのは 167 行)、
 * Paper@39203a65e paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:35、
 * Paper@39203a65e paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@39203a65e paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
public final class PaperOwnCommands {

    /** 起動の atLoad と beforePlugins で足した根の子。afterPlugins で、vanilla でプラグインが無ければ外す */
    private static List<CommandNode<CommandSourceStack>> added = List.of();

    private PaperOwnCommands() {
    }

    /** DedicatedServer.initServer で、CraftServer を作ったあと、プラグインを読む直前に呼ぶ(patches/wire の DedicatedServer の規則)。 */
    public static void beforePlugins(final MinecraftServer server, final CommandDispatcher<CommandSourceStack> dispatcher) {
        final RootCommandNode<CommandSourceStack> root = dispatcher.getRoot();
        final Map<String, CommandNode<CommandSourceStack>> before = children(root);
        io.papermc.paper.command.PaperCommands.registerCommands(server);

        // atLoad が起動で足したもの(brigadier のもの)に続ける
        final List<CommandNode<CommandSourceStack>> mine = new ArrayList<>(added);
        mine.addAll(keepExisting(root, before));
        added = List.copyOf(mine);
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

    /** ReloadableServerResources の構築子で、PaperCommands.INSTANCE.setDispatcher のすぐあとに呼ぶ(patches/wire の規則)。 */
    public static void atLoad(final CommandDispatcher<CommandSourceStack> dispatcher) {
        // 起動では MinecraftServer がまだ無く、プラグインも読んでいない。読むプラグインの jar があるかで決める
        final boolean startup = MinecraftServer.getServer() == null;

        if (!ShifuBootstrap.paperBukkitCommands
                && (startup ? !hasPluginJars() : Bukkit.getPluginManager().getPlugins().length == 0)) {
            return;
        }

        final RootCommandNode<CommandSourceStack> root = dispatcher.getRoot();
        final Map<String, CommandNode<CommandSourceStack>> before = children(root);
        io.papermc.paper.command.PaperCommands.registerCommands();
        final List<CommandNode<CommandSourceStack>> mine = keepExisting(root, before);

        if (startup) {
            added = mine;
        }
    }

    /** loadPlugins(LaunchEntryPointHandler.enter(PLUGIN))が読む provider があるか。Main の PluginInitializerManager.load が登録する。 */
    private static boolean hasPluginJars() {
        return io.papermc.paper.plugin.entrypoint.LaunchEntryPointHandler.INSTANCE
                .get(io.papermc.paper.plugin.entrypoint.Entrypoint.PLUGIN).getRegisteredProviders().iterator().hasNext();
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
