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
    /**
     * Bukkit の Main が解析した起動時の引数。
     *
     * <p>Paper は MinecraftServer の構築子の引数を 1 つ増やして渡すが、vanilla の
     * 構築子の宣言は変えられない。アダプタ層(PaperBootstrap)が起動前にここへ置き、
     * 構築子の中で {@code this.options} に移す(patches/wire)。
     * CraftServer.getConfigFile() が this.console.options を読むので、これが無いと
     * CraftServer の構築中に NPE になる。
     *
     * <p>MinecraftServer の static 欄にしないのは、触ると MinecraftServer の初期化が
     * 走るため。1.21.11 の DEMO_SETTINGS は {@code new GameRules(...)} を作り、
     * ゲームルールの登録は BuiltInRegistries を触るので、{@code Bootstrap.bootStrap()}
     * より前に走ると「Not bootstrapped」で落ちる。
     */
    public static OptionSet options;

    private ShifuBootstrap() {
    }

    /**
     * 世界データを世界ごとに持つか。launcher が子プロセスへ {@code -Dshifu.worldData=vanilla|per-world} を渡す
     * (shifu-bootstrap の ServerLaunch)。Paper の世界を持ち込むと per-world になる。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla と同じく主世界の世界データを 3 つの次元で使う。
     * per-world は Paper と同じく、地獄と果ても自分の世界データを持ち、{@code world/DIM-1/level.dat}、
     * {@code world/DIM1/level.dat} を読み書きする(hand の {@code MinecraftServer.shifuCreateOwnDataLevel})。
     */
    public static final boolean perWorldData = "per-world".equals(System.getProperty("shifu.worldData"));

    /**
     * PlayerLoginEvent を出す段。launcher が子プロセスへ {@code -Dshifu.loginEvent=vanilla|paper} を渡す
     * (shifu-bootstrap の ServerLaunch。shifu.properties の login-event)。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla の禁止・ホワイトリスト・満員の判定と、同じ UUID の既存の
     * プレイヤーを切るのが済んだあと、placeNewPlayer の頭で出す(PlayerEvents.playerLogin)。
     * paper は PlayerLoginEvent に登録があるときだけ、Paper と同じくログインの段で出し、イベントに渡した
     * ServerPlayer を参加まで持ち回る(PlayerEvents.playerLoginCheck)。
     */
    public static final boolean paperLoginEvent = "paper".equals(System.getProperty("shifu.loginEvent"));

    /**
     * Bukkit が自分で登録するコマンド(help、reload、version、plugins、timings)の名前。launcher が子プロセスへ
     * {@code -Dshifu.bukkitCommands=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の bukkit-commands)。
     *
     * <p>vanilla(既定。渡されないときも含む)は {@code bukkit:<名前>} だけで登録する。プラグインがあるときは、
     * vanilla に無い名前を接頭辞なしでも足す。/help と /reload は vanilla のもの。
     * paper は Paper と同じく接頭辞なしでも登録し、/help と /reload は Bukkit のものになる。
     * 切り替える所は patches/adapter/org-bukkit-craftbukkit-command-CraftCommandMap.rules。
     */
    public static final boolean paperBukkitCommands = "paper".equals(System.getProperty("shifu.bukkitCommands"));

    /**
     * Paper がプロキシを前提に login へ足している処理を入れるか。launcher が子プロセスへ
     * {@code -Dshifu.proxyLogin=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の proxy-login)。
     *
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理を入れる
     * (規則は patches/events/proxy-login.rules)。
     */
    public static final boolean paperProxyLogin = "paper".equals(System.getProperty("shifu.proxyLogin"));

    /**
     * per-world のとき、この次元が自分の世界データを持つか。地獄と果てだけで、データパックの次元は vanilla のまま
     * (launcher が Paper の並びから移すのも地獄と果てだけ)。
     */
    public static boolean ownWorldData(final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return perWorldData
                && (dimension == net.minecraft.world.level.Level.NETHER || dimension == net.minecraft.world.level.Level.END);
    }

    /**
     * 主世界の level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (主世界の PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないと主世界の PDC が読む前に消える。
     * 控えたものは主世界の ServerLevel の構築子で World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.20.1 の vanilla の Main は読んだ level.dat を Dynamic で持たないので、vanilla が読んだのと同じファイル
     * (hand の {@code PrimaryLevelData.shifuLevelDataFile})を読み直す。level.dat が無ければ(新しい世界)何もしない。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.20.1): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:160-168、
     * Paper-Server HEAD 72ea7217f src/main/java/net/minecraft/server/Main.java:295-307、
     * Paper-Server HEAD 72ea7217f src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:322
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        if (!(worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData)) {
            return;
        }

        final Path file = net.minecraft.world.level.storage.PrimaryLevelData.shifuLevelDataFile(access.levelDirectory);

        if (file != null) {
            primaryLevelData.shifuPdc = net.minecraft.world.level.storage.PrimaryLevelData.shifuReadBukkitValues(file);
        }
    }

    /**
     * 世界の paper-world.yml を置くフォルダ。Level の構築子(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world の地獄と果ては次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world の地獄と果ての世界データにだけ入る)。
     * それ以外(vanilla のとき、主世界、データパックの次元、createWorld の世界)は今のまま主世界のフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level の構築子は ServerLevel の欄が入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.20.1): Paper-Server HEAD 72ea7217f src/main/java/net/minecraft/server/level/ServerLevel.java:650、
     * src/main/java/net/minecraft/server/MinecraftServer.java:478、515
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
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
     * stop のあと JVM を終える。Bukkit のスケジューラ({@code CraftAsyncScheduler})の
     * 管理スレッドが非デーモンなので、vanilla のように放っておくと JVM が残る。
     * Paper は {@code DedicatedServer.stopServer} の末尾で {@code System.exit} するが、
     * それはサーバースレッドの上で、vanilla の shutdown hook({@code halt(true)})が
     * サーバースレッドを待つので待ち合いになる(Paper は hook を外している)。
     * Shifu はサーバースレッドが終わるのを別のスレッドで待ってから exit する。
     * 他に非デーモンのスレッドが無ければ、その前に vanilla と同じく自然に終わる。
     */
    /**
     * Paper の設定(paper-global.yml と paper-world-defaults.yml)を読む。
     * {@code GlobalConfiguration.get()} はこれが済むまで null を返す。1.20.1 の版は 1.19.4 と同じく引数を取らない
     * (読んだ位置: Paper-Server(HEAD)src/main/java/io/papermc/paper/configuration/Configurations.java:100,142)。
     * 読んだあと、PROXY protocol を使う設定なら Paper と同じ行を出す({@link ProxyProtocol#logIfEnabled})。
     */
    public static void initializeConfigurations(final net.minecraft.server.MinecraftServer server) {
        try {
            server.paperConfigurations.initializeGlobalConfiguration();
            server.paperConfigurations.initializeWorldDefaultsConfiguration();
        } catch (final org.spongepowered.configurate.ConfigurateException e) {
            throw new IllegalStateException("Paper の設定を読めない", e);
        }

        ProxyProtocol.logIfEnabled();
    }

    /**
     * Bukkit の {@code Enchantment} と {@code PotionEffectType} の表を埋める。{@code Bootstrap.bootStrap()} の直後に呼ぶ。
     *
     * <p>1.20.1 の Paper は 1.19.4 と同じく vanilla の {@code Enchantments.register} / {@code MobEffects.register} の中で
     * 1 つずつ登録する。Shifu はその行を入れていないので、表が空のまま {@code CraftServer} の構築子で締め切られ、
     * {@code Enchantment.getByName} / {@code getByKey} と {@code PotionEffectType.getByName} が null を返す。
     * レジストリの順に回すので、登録の順は Paper と同じ。
     *
     * <p>読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/item/enchantment/Enchantments.java:55、
     * src/main/java/net/minecraft/world/effect/MobEffects.java:78
     */
    public static void registerBukkitEnchantmentsAndEffects() {
        for (final net.minecraft.world.item.enchantment.Enchantment enchantment : net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.enchantments.CraftEnchantment(enchantment));
        }

        for (final net.minecraft.world.effect.MobEffect effect : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT) {
            org.bukkit.potion.PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.potion.CraftPotionEffectType(effect));
        }
    }

    /**
     * {@code LootDataManager.lootTableToKey}。読み込んだ戦利品表から鍵を引く逆引きの表。
     * Paper は {@code LootDataManager.apply} の終わりにラムダで作る。vanilla のメソッドに
     * ラムダを足すと合成メソッドの番号がずれるので、ここで作って代入だけを差し込む。
     *
     * <p>読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/level/storage/loot/LootDataManager.java:108-113
     */
    public static java.util.Map<?, net.minecraft.resources.ResourceLocation> lootTableToKey(
            final java.util.Map<net.minecraft.world.level.storage.loot.LootDataId<?>, ?> elements) {
        final com.google.common.collect.ImmutableMap.Builder<Object, net.minecraft.resources.ResourceLocation> builder =
                com.google.common.collect.ImmutableMap.builder();

        for (final java.util.Map.Entry<net.minecraft.world.level.storage.loot.LootDataId<?>, ?> entry : elements.entrySet()) {
            builder.put(entry.getValue(), entry.getKey().location());
        }

        return builder.build();
    }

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
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel の構築子の終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>サーバーの storageSource の世界(主世界、ネザー、ジ・エンド、データパックの次元)は、次元のフォルダ
     * (主世界は世界の直下、ほかは {@code DIM-1}、{@code DIM1} など)の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} を使う。前は次元のフォルダ({@code <名前>/dimensions/<名前空間>/<鍵>})の {@code uid.dat} を使っていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに前の置き場の
     * {@code uid.dat} を世界のフォルダへ移すので、UUID は前と変わらない(CreatedWorldLayout)。
     * 読んだ位置: Paper-Server HEAD 72ea7217f src/main/java/net/minecraft/server/level/ServerLevel.java:653、
     * Paper-Server HEAD 72ea7217f src/main/java/org/bukkit/craftbukkit/generator/CraftWorldInfo.java:29
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelDirectory.path().toFile());
        }

        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension).toFile());
    }

    /**
     * createWorld の世界の名前。{@code ServerLevel.bukkitName} は vanilla の次元の名前から作るので、CraftServer.createWorld の
     * worlds.containsKey(名前) に当たらない。Paper の世界の名前はフォルダの名前。主世界の LevelStorageAccess でなければ
     * createWorld が作ったものなので、フォルダの名前にする。
     */
    public static void nameCreatedWorld(final net.minecraft.server.level.ServerLevel level,
                                        final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess session) {
        if (session != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            level.bukkitName = session.getLevelId();
        }
    }

    /** CraftServer.createWorld が読む(Paper の MinecraftServer.worldLoader)。Main の WorldLoader.load の中で入れる。 */
    public static net.minecraft.server.WorldLoader.DataLoadContext worldLoader;

    public static void keepWorldLoader(final net.minecraft.server.WorldLoader.DataLoadContext context) {
        worldLoader = context;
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
     * <p>読んだ位置(Paper 1.20.1): work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:158
     */
    public static void orderStartupWorlds(final net.minecraft.server.MinecraftServer server,
                                          final net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> stems) {
        final java.util.List<org.bukkit.World> order = new java.util.ArrayList<>();

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.server.level.ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, stems.getResourceKey(stem).orElseThrow().location()));

            if (level != null) {
                order.add(level.getWorld());
            }
        }

        ((org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer()).shifuOrderWorlds(order);

        // 起動時の地獄と果て(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(主世界だけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world の地獄と果ては、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // 読んだ位置(Paper 1.20.1): Paper-Server@72ea7217f src/main/java/net/minecraft/server/MinecraftServer.java:455、605、652
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
        // 読んだ位置(Paper 1.20.1): Paper-Server@72ea7217f src/main/java/org/bukkit/craftbukkit/CraftServer.java:947、1415、1433、src/main/java/net/minecraft/server/level/ServerLevel.java:731
        final boolean hide = ShifuEvents.listening(org.bukkit.event.world.WorldInitEvent.getHandlerList());
        final org.bukkit.craftbukkit.CraftServer craft = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();

        if (hide) {
            final java.util.List<org.bukkit.World> hidden = new java.util.ArrayList<>(order);
            hidden.remove(server.overworld().getWorld());
            craft.shifuHideWorlds(hidden);
        }

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION, stems.getResourceKey(stem).orElseThrow().location());
            final net.minecraft.server.level.ServerLevel level = server.getLevel(dimension);

            if (level == null || dimension == net.minecraft.world.level.Level.OVERWORLD) {
                continue;
            }

            if (hide) {
                craft.shifuShowWorld(level.getWorld());
            }

            if (ownWorldData(dimension)) {
                server.shifuInitOwnDataLevel(dimension);
            } else {
                ShifuEvents.worldInit(level);
            }
        }

        if (hide) {
            craft.shifuOrderWorlds(order);
        }
    }

    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにその版の pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     * <p>読んだ位置: Paper-Server@72ea7217f src/main/java/net/minecraft/server/Main.java:234
     */
    public static void bukkitDataPack(final File folder) {
        final File mcMeta = new File(folder, "pack.mcmeta");

        if (mcMeta.exists()) {
            return;
        }

        final String text = "{\n"
                + "    \"pack\": {\n"
                + "        \"description\": \"Data pack for resources provided by Bukkit plugins\",\n"
                + "        \"pack_format\": " + net.minecraft.SharedConstants.getCurrentVersion().getPackVersion(net.minecraft.server.packs.PackType.SERVER_DATA) + "\n"
                + "    }\n"
                + "}\n";

        try {
            folder.mkdirs();
            java.nio.file.Files.write(mcMeta.toPath(), text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (final java.io.IOException ex) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Could not initialize Bukkit datapack " + mcMeta, ex);
        }
    }
}
