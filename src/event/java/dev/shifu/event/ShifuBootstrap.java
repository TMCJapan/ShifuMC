// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import io.papermc.paper.configuration.PaperConfigurations;
import java.io.File;
import java.nio.file.Path;
import joptsimple.OptionSet;
import net.minecraft.server.MinecraftServer;

/**
 * Paper の設定を立ち上げる。
 *
 * <p>アダプタ層({@code CraftWorld} や {@code ChatProcessor})は
 * {@code Level.paperConfig()} と {@code GlobalConfiguration.get()} が入っている
 * 前提で書かれている。Paper は {@code Services.create} と {@code Level} の構築子で
 * 作っているが、どちらも vanilla の行の書き換えなので、配線
 * ({@code patches/wire})から呼ぶ形にした。
 *
 * <p>設定の値は vanilla の NMS からは読まれない(Paper のパッチは当てていない)。
 * 読むのはアダプタ層と、そこから呼ばれるプラグインだけ。
 *
 * <p>参照した位置(Paper 26.2):
 * {@code paper-server patches/sources/net/minecraft/server/Services.java.patch:28},
 * {@code paper-server patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:105}
 */
public final class ShifuBootstrap {
    private ShifuBootstrap() {
    }

    /**
     * 世界データを世界ごとに持つか。launcher が子プロセスへ {@code -Dshifu.worldData=vanilla|per-world} を渡す
     * (shifu-bootstrap の ServerLaunch)。Paper の世界を持ち込むと per-world になる(WorldImport)。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla と同じく world/data の 1 組を主世界・地獄・果てで使う。
     * per-world は Paper 26.2 と同じく、主世界・地獄・果ても次元のフォルダに自分のゲームルール、天気、予約、時計を持ち、
     * 地獄と果ては難易度、スポーン、ゲーム時間(data/paper/level_overrides.dat)も持つ。主世界のそれらは level.dat のまま。
     */
    public static final boolean perWorldData = "per-world".equals(System.getProperty("shifu.worldData"));

    /**
     * PlayerLoginEvent を出す段。launcher が子プロセスへ {@code -Dshifu.loginEvent=vanilla|paper} を渡す
     * (shifu-bootstrap の ServerLaunch。shifu.properties の login-event)。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla の禁止・ホワイトリスト・満員の判定と、同じ UUID の既存の
     * プレイヤーを切るのが済んだあと、placeNewPlayer の頭で出す(ShifuEvents.playerLogin)。
     * paper は PlayerLoginEvent に登録があるときだけ、Paper と同じくログインの段で出し、イベントに渡した
     * ServerPlayer を参加まで持ち回る(ShifuEvents.playerLoginCheck)。
     */
    public static final boolean paperLoginEvent = "paper".equals(System.getProperty("shifu.loginEvent"));

    /**
     * Bukkit が自分で登録するコマンド(help、reload、version、plugins、timings)の名前。launcher が子プロセスへ
     * {@code -Dshifu.bukkitCommands=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の bukkit-commands)。
     *
     * <p>vanilla(既定。渡されないときも含む)は {@code bukkit:<名前>} だけで登録する。プラグインがあるときは、
     * vanilla に無い名前を接頭辞なしでも足す。/help と /reload は vanilla のもの。
     * paper は Paper と同じく接頭辞なしでも登録し、/help は Bukkit のものになる(この版の Paper は reload を
     * {@code bukkit:reload} だけで登録する)。
     * 切り替える所は patches/adapter/org-bukkit-craftbukkit-command-CraftCommandMap.rules。
     */
    public static final boolean paperBukkitCommands = "paper".equals(System.getProperty("shifu.bukkitCommands"));

    /**
     * Paper がプロキシを前提に login へ足している処理を入れるか。launcher が子プロセスへ
     * {@code -Dshifu.proxyLogin=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の proxy-login)。
     *
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理を入れる
     * (規則は patches/events/proxy-login.rules)。
     */
    public static final boolean paperProxyLogin = "paper".equals(System.getProperty("shifu.proxyLogin"));

    /** per-world のとき、この次元が自分の世界データを持つか。主世界・地獄・果てだけで、データパックの次元は vanilla のまま。 */
    public static boolean ownWorldData(final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return perWorldData && (dimension == net.minecraft.world.level.Level.OVERWORLD
                || dimension == net.minecraft.world.level.Level.NETHER || dimension == net.minecraft.world.level.Level.END);
    }

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /**
     * per-world のとき、世界を作る前に、world/data の 1 組を次元のフォルダへ写す。vanilla の置き方の世界を per-world に替えた
     * 最初の起動で、Paper の VanillaWorldMigration と同じものが次元に揃う。写し先に既にあるもの(Paper が書いたもの、前の
     * per-world の起動で書いたもの)は上書きしない。元は主世界の次元のフォルダ、world/data の順に探す(Paper と同じ)。
     * Paper と違い、world/data の元は消さない(vanilla の Main と MinecraftServer が world/data/minecraft/world_gen_settings.dat を読む)。
     * 呼ぶ所は patches/wire/net-minecraft-server-MinecraftServer-perworld-startup.rules(vanilla の createLevels の頭)。
     *
     * <p>読んだ位置(Paper 26.2): paper-server/src/main/java/io/papermc/paper/world/migration/VanillaWorldMigration.java:59-80、
     * paper-server/src/main/java/io/papermc/paper/world/migration/WorldMigrationSupport.java:161-202
     */
    public static void migratePerWorldData(final MinecraftServer server) {
        if (!perWorldData) {
            return;
        }

        final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access = server.storageSource;
        final String data = net.minecraft.world.level.storage.LevelResource.DATA.id();
        final java.util.List<Path> sources = java.util.List.of(
                access.getDimensionPath(net.minecraft.world.level.Level.OVERWORLD).resolve(data),
                access.getLevelPath(net.minecraft.world.level.storage.LevelResource.DATA));
        final java.util.List<net.minecraft.world.level.saveddata.SavedDataType<?>> everyWorld = java.util.List.of(
                net.minecraft.world.level.levelgen.WorldGenSettings.TYPE, net.minecraft.world.level.gamerules.GameRuleMap.TYPE,
                net.minecraft.world.level.saveddata.WeatherData.TYPE, net.minecraft.world.clock.ServerClockManager.TYPE);
        final java.util.List<net.minecraft.world.level.saveddata.SavedDataType<?>> overworldOnly = java.util.List.of(
                net.minecraft.world.level.timers.TimerQueue.TYPE, net.minecraft.world.level.saveddata.WanderingTraderData.TYPE);

        for (final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension : java.util.List.of(
                net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER, net.minecraft.world.level.Level.END)) {
            final Path target = access.getDimensionPath(dimension).resolve(data);

            for (final net.minecraft.world.level.saveddata.SavedDataType<?> type : everyWorld) {
                copySavedData(sources, target, type);
            }

            if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
                for (final net.minecraft.world.level.saveddata.SavedDataType<?> type : overworldOnly) {
                    copySavedData(sources, target, type);
                }
            }
        }
    }

    /** 写し先に無ければ、元の並びで最初に見つかったものを写す。 */
    private static void copySavedData(final java.util.List<Path> sources, final Path target,
                                      final net.minecraft.world.level.saveddata.SavedDataType<?> type) {
        final Path to = type.id().withSuffix(".dat").resolveAgainst(target);

        if (java.nio.file.Files.isRegularFile(to)) {
            return;
        }

        for (final Path root : sources) {
            final Path from = type.id().withSuffix(".dat").resolveAgainst(root);

            if (!from.equals(to) && java.nio.file.Files.isRegularFile(from)) {
                try {
                    java.nio.file.Files.createDirectories(to.getParent());
                    java.nio.file.Files.copy(from, to, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
                } catch (final java.io.IOException e) {
                    throw new IllegalStateException("世界ごとのデータを次元のフォルダへ写せない: " + from + " -> " + to, e);
                }

                LOGGER.info("world-data = per-world: copied {} to {}", from, to);
                return;
            }
        }
    }

    /** {@code paper.yml} / {@code config/} / {@code spigot.yml} の場所は Bukkit の Main が解析した引数から取る。 */
    public static PaperConfigurations paperConfigurations(final OptionSet options) {
        try {
            final Path legacy = ((File) options.valueOf("paper-settings")).toPath();
            final Path configDir = ((File) options.valueOf("paper-settings-directory")).toPath();
            final Path universe = ((File) options.valueOf("universe")).toPath();

            return PaperConfigurations.setup(legacy, configDir, universe, (File) options.valueOf("spigot-settings"));
        } catch (final Exception e) {
            throw new IllegalStateException("Paper の設定を用意できない", e);
        }
    }

    /**
     * 全体の設定とワールドの既定を読む。{@code GlobalConfiguration.get()} がここで入る。
     * ワールドごとの設定は {@code ServerLevel} が自分で作る({@code shifuCreateConfigs})。
     * 読んだあと、PROXY protocol を使う設定なら Paper と同じ警告を出す({@link ProxyProtocol#warnIfEnabled})。
     */
    public static void initializeConfigurations(final MinecraftServer server) {
        try {
            server.paperConfigurations.initializeGlobalConfiguration(server.registryAccess());
            server.paperConfigurations.initializeWorldDefaultsConfiguration(server.registryAccess());
        } catch (final org.spongepowered.configurate.ConfigurateException e) {
            throw new IllegalStateException("Paper の設定を読めない", e);
        }

        ProxyProtocol.warnIfEnabled();
    }

    /**
     * stop のあと JVM を終える。Bukkit のスケジューラ({@code CraftAsyncScheduler})の
     * 管理スレッドが非デーモンなので、vanilla のように放っておくと JVM が残る。
     * Paper は {@code DedicatedServer.stopServer} の末尾で {@code System.exit} するが、
     * それはサーバースレッドの上で、vanilla の shutdown hook({@code halt(true)})が
     * サーバースレッドを待つので待ち合いになる(Paper は hook を外している)。
     * Shifu はサーバースレッドが終わるのを別のスレッドで待ってから exit する。
     * 他に非デーモンのスレッドが無ければ、その前に vanilla と同じく自然に終わる。
     */
    /**
     * プラグインのログ(java.util.logging)を log4j に流し、System.out と System.err も向ける。
     *
     * <p>これが無いと、プラグインの {@code getLogger()} の出力が JUL の既定の書式で
     * 標準エラーに出るだけになり、{@code [HH:mm:ss INFO]:} の書式にも
     * {@code logs/latest.log} にも入らない。
     *
     * <p>読んだ位置: paper-server
     * patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:60-72
     */
    public static void forwardPluginLogs() {
        final java.util.logging.Logger global = java.util.logging.Logger.getLogger("");
        global.setUseParentHandlers(false);

        for (final java.util.logging.Handler handler : global.getHandlers()) {
            global.removeHandler(handler);
        }

        global.addHandler(new org.bukkit.craftbukkit.util.ForwardLogHandler());

        final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getRootLogger();
        System.setOut(org.apache.logging.log4j.io.IoBuilder.forLogger(logger)
                .setLevel(org.apache.logging.log4j.Level.INFO).buildPrintStream());
        System.setErr(org.apache.logging.log4j.io.IoBuilder.forLogger(logger)
                .setLevel(org.apache.logging.log4j.Level.WARN).buildPrintStream());
    }

    public static void exitAfterServerThread() {
        final Thread serverThread = Thread.currentThread();
        final Thread exit = new Thread(() -> {
            try {
                serverThread.join();
            } catch (final InterruptedException ignored) {
                return;
            }

            System.exit(0);
        }, "Shifu exit");
        exit.setDaemon(true);
        exit.start();
    }

    /**
     * Paper の watchdog({@code org.spigotmc.WatchdogThread})を起動したか。
     * {@code tickServer} の頭と起動の終わりは、これが立っているときだけ watchdog に知らせる。
     */
    public static boolean watchdog;

    /**
     * プラグインがあれば Paper の watchdog を起動する。プラグインを読んだあと、STARTUP の enable の前に呼ぶ。
     *
     * <p>プラグインが無ければ起動しない。vanilla の {@code ServerWatchdog}(max-tick-time)は Shifu では
     * 止めていない(Paper は {@code if (false && ...)} で止めて WatchdogThread に置き換える)ので、
     * vanilla と同じ watchdog が動いている。WatchdogThread も起動すると、10 秒止まった tick で
     * vanilla には無いスレッドの dump が 5 秒ごとにログに出る。起動するのは WorldEdit のように
     * {@code WatchdogThread.tick()} を呼ぶプラグインのため(instance が null だと //set が止まる)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch
     * ({@code if (false && this.getMaxTickLength() > 0L) { // Spigot - disable})、
     * paper-server src/main/java/org/spigotmc/WatchdogThread.java(run)、
     * paper-server src/main/java/io/papermc/paper/configuration/GlobalConfiguration.java:155-156(5000 / 10000 ms)
     */
    public static void startWatchdog(final org.bukkit.Server server) {
        if (server.getPluginManager().getPlugins().length == 0) {
            return;
        }

        org.spigotmc.WatchdogThread.doStart(org.spigotmc.SpigotConfig.timeoutTime, org.spigotmc.SpigotConfig.restartOnCrash);
        watchdog = true;
    }

    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} は主世界を作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * 地獄と果ての作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel の構築子の末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置(Paper 26.2): paper-server/src/main/java/io/papermc/paper/world/PaperWorldLoader.java:127
     */
    public static void orderStartupWorlds(final net.minecraft.server.MinecraftServer server,
                                          final net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> stems) {
        final java.util.List<org.bukkit.World> order = new java.util.ArrayList<>();

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.server.level.ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, stems.getResourceKey(stem).orElseThrow().identifier()));

            if (level != null) {
                order.add(level.getWorld());
            }
        }

        ((org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer()).shifuOrderWorlds(order);

        // 起動時の地獄と果て(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(主世界だけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world の地獄と果ては、
        // スポーンを探す前に出すため、スポーン決め(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // 読んだ位置(Paper 26.2): paper-server@a2a42c5b1 paper-server/src/main/java/io/papermc/paper/world/PaperWorldLoader.java:127、paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:406-407、419
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
        // 読んだ位置(Paper 26.2): paper-server@a2a42c5b1 paper-server/src/main/java/org/bukkit/craftbukkit/CraftServer.java:902、1382、1399、paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:258
        final boolean hide = ShifuEvents.listening(org.bukkit.event.world.WorldInitEvent.getHandlerList());
        final org.bukkit.craftbukkit.CraftServer craft = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();

        if (hide) {
            final java.util.List<org.bukkit.World> hidden = new java.util.ArrayList<>(order);
            hidden.remove(server.overworld().getWorld());
            craft.shifuHideWorlds(hidden);
        }

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, stems.getResourceKey(stem).orElseThrow().identifier());
            final net.minecraft.server.level.ServerLevel level = server.getLevel(dimension);

            if (level == null || dimension == net.minecraft.world.level.Level.OVERWORLD) {
                continue;
            }

            if (hide) {
                craft.shifuShowWorld(level.getWorld());
            }

            if (ownWorldData(dimension)) {
                server.shifuInitOwnDataLevel(level);
            } else {
                ShifuEvents.worldInit(level);
            }
        }

        if (hide) {
            craft.shifuOrderWorlds(order);
        }
    }
}
