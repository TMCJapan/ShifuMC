// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.io.File;
import joptsimple.OptionSet;
import net.minecraft.server.MinecraftServer;

/**
 * Paper の設定を立ち上げる。
 *
 * <p>アダプタ層({@code CraftWorld} や {@code ChatProcessor})は
 * {@code PaperConfig} の static 欄と {@code Level.paperConfig} が入っている
 * 前提で書かれている。Paper は {@code DedicatedServer.initServer} で読んでいるが、
 * vanilla の行の書き換えなので、配線({@code patches/wire})から呼ぶ形にした。
 *
 * <p>設定の値は vanilla の NMS からは読まれない(Paper のパッチは当てていない)。
 * 読むのはアダプタ層と、そこから呼ばれるプラグインだけ。
 *
 * <p>読んだ位置: Paper-Server
 * {@code src/main/java/net/minecraft/server/dedicated/DedicatedServer.java}(initServer),
 * {@code src/main/java/com/destroystokyo/paper/PaperConfig.java}(init)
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
     * Paper の設定({@code paper.yml})を読む。1.18.2 の Paper は
     * {@code PaperConfig} の static 欄に読み込むので、サーバーごとの持ち物は無い。
     * {@code Level} の構築子が {@code PaperWorldConfig} を作るため、世界を読む前に済ませる。
     */
    public static void initializeConfigurations(final MinecraftServer server) {
        com.destroystokyo.paper.PaperConfig.init((File) options.valueOf("paper-settings"));
        com.destroystokyo.paper.PaperConfig.registerCommands();
    }

    /**
     * Bukkit の {@code Enchantment} と {@code PotionEffectType} の表を埋める。{@code Bootstrap.bootStrap()} の直後に呼ぶ。
     *
     * <p>1.18.2 の Paper は vanilla の {@code Enchantments} / {@code MobEffects} の static ブロックで
     * レジストリを回して登録する。Shifu はそのブロックを入れていないので、表が空のまま {@code CraftServer} の
     * 構築子で締め切られ、{@code Enchantment.getByName} / {@code getByKey} と {@code PotionEffectType.getByName} が
     * null を返していた。レジストリの順に回すので、登録の順は Paper と同じ。
     *
     * <p>読んだ位置: Paper-Server src/main/java/net/minecraft/world/item/enchantment/Enchantments.java:49-53、
     * Paper-Server src/main/java/net/minecraft/world/effect/MobEffects.java:69-73
     */
    public static void registerBukkitEnchantmentsAndEffects() {
        for (final net.minecraft.world.item.enchantment.Enchantment enchantment : net.minecraft.core.Registry.ENCHANTMENT) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.enchantments.CraftEnchantment(enchantment));
        }

        for (final net.minecraft.world.effect.MobEffect effect : net.minecraft.core.Registry.MOB_EFFECT) {
            org.bukkit.potion.PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.potion.CraftPotionEffectType(effect));
        }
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
     * 世界の UUID。Paper は世界ごとのフォルダの uid.dat から作る({@code LevelStorage.getUUID})。Shifu は 1 つのフォルダに
     * 3 次元を置くので、次元ごとのフォルダから作る。次元のフォルダはチャンクを保存するときに作られるので、先に作る。
     */
    public static java.util.UUID worldUuid(final java.io.File dir) {
        dir.mkdirs();
        final java.io.File file = new java.io.File(dir, "uid.dat");
        if (file.exists()) {
            try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(file))) {
                return new java.util.UUID(in.readLong(), in.readLong());
            } catch (final java.io.IOException ex) {
                org.apache.logging.log4j.LogManager.getLogger().warn("Failed to read " + file + ", generating new random UUID", ex);
            }
        }
        final java.util.UUID uuid = java.util.UUID.randomUUID();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.FileOutputStream(file))) {
            out.writeLong(uuid.getMostSignificantBits());
            out.writeLong(uuid.getLeastSignificantBits());
        } catch (final java.io.IOException ex) {
            org.apache.logging.log4j.LogManager.getLogger().warn("Failed to write " + file, ex);
        }
        return uuid;
    }

    /**
     * createWorld の世界の名前。{@code ServerLevel.bukkitName} は vanilla の次元の名前から作るので、CraftServer.createWorld の
     * worlds.containsKey(名前) に当たらない。Paper の世界の名前は世界ごとの LevelData の名前。主世界の LevelStorage でなければ
     * createWorld が作ったものなので、その名前にする。
     */
    public static void nameCreatedWorld(final net.minecraft.server.level.ServerLevel level,
                                        final net.minecraft.world.level.storage.LevelStorage storage) {
        final net.minecraft.server.level.ServerLevel main =
                net.minecraft.server.MinecraftServer.getServer().getLevel(net.minecraft.world.level.dimension.DimensionType.OVERWORLD);

        if (main != null && storage != main.getLevelStorage()) {
            level.bukkitName = level.getLevelData().getLevelName();
        }
    }
}
