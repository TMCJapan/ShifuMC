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
     */
    public static void initializeConfigurations(final net.minecraft.server.MinecraftServer server) {
        try {
            server.paperConfigurations.initializeGlobalConfiguration();
            server.paperConfigurations.initializeWorldDefaultsConfiguration();
        } catch (final org.spongepowered.configurate.ConfigurateException e) {
            throw new IllegalStateException("Paper の設定を読めない", e);
        }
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
    }
}
