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
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理を入れる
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
     * vanilla の Main が作る RegistryReadOps(データパックの登録を読み込んだもの)。per-world の地獄と果ての level.dat を読む ops に使う
     * (hand の {@code PrimaryLevelData.shifuLoadDimensionData})。Main で控える(patches/wire/net-minecraft-server-Main-registryops.rules)。
     * Paper 1.17.1 は Main の同じ式をコメントにし、MinecraftServer.loadWorld で RegistryReadOps.createAndLoad を 1 回呼んで、その ops で
     * 主世界と world_nether、world_the_end の level.dat を読む。createAndLoad はデータパックの登録を registryHolder に読み込み直すので、
     * Shifu は呼び直さず、vanilla の Main が同じ引数で作ったこの 1 つめを使う。
     *
     * <p>読んだ位置(Paper 1.17.1): Paper-Server HEAD 267054901 src/main/java/net/minecraft/server/Main.java:201(コメントの中)、
     * Paper-Server HEAD 267054901 src/main/java/net/minecraft/server/MinecraftServer.java:527-528、618
     */
    public static net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> registryOps;

    public static void keepRegistryOps(final net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> ops) {
        registryOps = ops;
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
     * 読んだ位置: Paper-Server HEAD 267054901 src/main/java/net/minecraft/server/level/ServerLevel.java:479、
     * Paper-Server HEAD 267054901 src/main/java/org/bukkit/craftbukkit/generator/CraftWorldInfo.java:23
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelPath.toFile());
        }

        // 1.17.1 の getDimensionPath は File を返す
        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension));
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

    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにその版の pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     * <p>読んだ位置: Paper-Server@267054901 src/main/java/net/minecraft/server/Main.java:170
     */
    public static void bukkitDataPack(final File folder) {
        final File mcMeta = new File(folder, "pack.mcmeta");

        if (mcMeta.exists()) {
            return;
        }

        final String text = "{\n"
                + "    \"pack\": {\n"
                + "        \"description\": \"Data pack for resources provided by Bukkit plugins\",\n"
                + "        \"pack_format\": " + net.minecraft.SharedConstants.getCurrentVersion().getPackVersion() + "\n"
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
