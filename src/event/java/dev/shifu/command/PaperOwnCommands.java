// PaperOwnCommands.java @1.20.6..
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
// @1.21.5..
import net.minecraft.server.MinecraftServer;
// @end
import org.bukkit.Bukkit;

// dev.shifu.command.PaperOwnCommands @1.20.6..1.21.4
/**
 * Paper 独自のコマンド(/paper、/mspt、/callback、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 */
// dev.shifu.command.PaperOwnCommands @1.21.5
/**
 * Paper 独自のコマンド(/paper、/mspt、/callback、/plugins、/version)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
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
// dev.shifu.command.PaperOwnCommands @1.21.6
/**
 * Paper 独自のコマンド(/paper、/mspt、/plugins、/version)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 1.21.6): Paper@4d854e66b paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@4d854e66b paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:114(呼ぶ所。プラグインを読むのは 167 行)、
 * Paper@4d854e66b paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:34、
 * Paper@4d854e66b paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@4d854e66b paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @1.21.7
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 1.21.7): Paper@e792779dd paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@e792779dd paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:114(呼ぶ所。プラグインを読むのは 167 行)、
 * Paper@e792779dd paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:33、
 * Paper@e792779dd paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@e792779dd paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @1.21.8
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 1.21.8): Paper@29c8822d9 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@29c8822d9 paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:114(呼ぶ所。プラグインを読むのは 167 行)、
 * Paper@29c8822d9 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:33、
 * Paper@29c8822d9 paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@29c8822d9 paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @1.21.9
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 1.21.9): Paper@0ff899dae paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@0ff899dae paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:116(呼ぶ所。プラグインを読むのは 163 行)、
 * Paper@0ff899dae paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:33、
 * Paper@0ff899dae paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@0ff899dae paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @1.21.10
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 1.21.10): Paper@8043efd4d paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@8043efd4d paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:116(呼ぶ所。プラグインを読むのは 163 行)、
 * Paper@8043efd4d paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:33、
 * Paper@8043efd4d paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@8043efd4d paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @1.21.11
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 1.21.11): Paper@c5eb0790f paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@c5eb0790f paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:115(呼ぶ所。プラグインを読むのは 162 行)、
 * Paper@c5eb0790f paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:33、
 * Paper@c5eb0790f paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@c5eb0790f paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @26.1.1
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 26.1.1): Paper@77c0866f5 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@77c0866f5 paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:118(呼ぶ所。プラグインを読むのは 165 行)、
 * Paper@77c0866f5 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:33、
 * Paper@77c0866f5 paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@77c0866f5 paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @26.1.2
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 26.1.2): Paper@e4e17fc90 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@e4e17fc90 paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:118(呼ぶ所。プラグインを読むのは 165 行)、
 * Paper@e4e17fc90 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:33、
 * Paper@e4e17fc90 paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@e4e17fc90 paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @26.2
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 26.2): Paper@a2a42c5b1 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@a2a42c5b1 paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:118(呼ぶ所。プラグインを読むのは 165 行)、
 * Paper@a2a42c5b1 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:32、
 * Paper@a2a42c5b1 paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@a2a42c5b1 paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
// dev.shifu.command.PaperOwnCommands @26.3..
/**
 * Paper 独自のコマンド(/paper、/mspt、/version、/plugins)を、
 * Paper と同じ名前で、Paper と同じくプラグインを読む前に登録する。
 *
 * <p>knownCommands は dispatcher の根そのもので、入れた名前はクライアントへ送るコマンドツリーに入る。
 * bukkit-commands = vanilla(既定)でプラグインが無いときはツリーを vanilla のままにしたいが、プラグインの数は
 * プラグインを読むまで分からない。そこで読む前に登録し、enablePlugins(POSTWORLD) のあとで、
 * プラグインが無ければ足した名前を外す。プラグインの jar の数では決めない(読めない jar、--add-plugin、paper-plugin がある)。
 *
 * <p>vanilla では、根に既にある vanilla と MOD のコマンドを上書きしない。Bukkit のコマンド(BukkitCommandNode)は
 * Paper と同じく上書きする。bukkit-commands = paper は、どれも Paper と同じく上書きする。
 *
 * <p>brigadier で書いたもの(PaperCommands.registerCommands())は、Paper ではデータパックの関数を読む前
 * (ReloadableServerResources のコンストラクタ)に登録する。Shifu も同じ所で登録する({@link #atLoad})。
 * vanilla の起動ではプラグインをまだ読んでいないので、プラグインの jar(Main で PluginInitializerManager.load が
 * 登録した provider)があるときだけ登録し、読めたプラグインが無ければ afterPlugins で外す。
 * jar が無ければ loadPlugins が読むものも無いので、関数を読む時点の根は vanilla と同じになる。
 *
 * <p>読んだ位置(Paper 26.3): Paper@e415f5e03 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:24、
 * Paper@e415f5e03 paper-server/patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:118(呼ぶ所。プラグインを読むのは 165 行)、
 * Paper@e415f5e03 paper-server/src/main/java/io/papermc/paper/command/PaperCommands.java:32、
 * Paper@e415f5e03 paper-server/patches/sources/net/minecraft/server/ReloadableServerResources.java.patch:10(呼ぶ所)、
 * Paper@e415f5e03 paper-server/patches/sources/net/minecraft/server/Main.java.patch:34(jar を provider にする所。データパックを読む前)
 */
public final class PaperOwnCommands {

// PaperOwnCommands.added @1.20.6..1.21.4
    /** beforePlugins で足した根の子。afterPlugins で、vanilla でプラグインが無ければ外す */
    private static List<CommandNode<CommandSourceStack>> added = List.of();

// PaperOwnCommands.added @1.21.5..
    /** 起動の atLoad と beforePlugins で足した根の子。afterPlugins で、vanilla でプラグインが無ければ外す */
    private static List<CommandNode<CommandSourceStack>> added = List.of();

    private PaperOwnCommands() {
    }

// PaperOwnCommands.beforePlugins @1.21.5..
    /** DedicatedServer.initServer で、CraftServer を作ったあと、プラグインを読む直前に呼ぶ(patches/wire の DedicatedServer の rule)。 */
    public static void beforePlugins(final MinecraftServer server, final CommandDispatcher<CommandSourceStack> dispatcher) {
        final RootCommandNode<CommandSourceStack> root = dispatcher.getRoot();
        final Map<String, CommandNode<CommandSourceStack>> before = children(root);
        io.papermc.paper.command.PaperCommands.registerCommands(server);

        // atLoad が起動で足したもの(brigadier のもの)に続ける
        final List<CommandNode<CommandSourceStack>> mine = new ArrayList<>(added);
        mine.addAll(keepExisting(root, before));
        added = List.copyOf(mine);
    }

// PaperOwnCommands.beforePlugins @1.20.6..1.21.4
    /** DedicatedServer.initServer で、CraftServer を作ったあと、プラグインを読む直前に呼ぶ(patches/wire の DedicatedServer の rule)。 */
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

// PaperOwnCommands.atLoad @1.21.5..
    /** ReloadableServerResources のコンストラクタで、PaperCommands.INSTANCE.setDispatcher のすぐあとに呼ぶ(patches/wire の rule)。 */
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

// PaperOwnCommands.hasPluginJars @1.21.5..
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
