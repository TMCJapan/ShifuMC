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
     * <p>vanilla(既定。渡されないときも含む)は、vanilla と同じく地獄と果てが主世界の LevelData を包んだ DerivedLevelData を使う。
     * per-world は Paper と同じく、地獄と果ても自分の LevelData を持ち、{@code world/DIM-1/level.dat}、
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
     * per-world のとき、この次元が自分の世界データを持つか。地獄と果てだけで、ほかの次元の型(vanilla の createLevels が
     * DimensionType.getAllTypes() で回すもの)は vanilla のまま(launcher が Paper の並びから移すのも地獄と果てだけ)。
     */
    public static boolean ownWorldData(final net.minecraft.world.level.dimension.DimensionType dimension) {
        return perWorldData
                && (dimension == net.minecraft.world.level.dimension.DimensionType.NETHER
                        || dimension == net.minecraft.world.level.dimension.DimensionType.THE_END);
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
     * Paper が {@code Bootstrap.bootStrap} の中で読み替えの表に足す行(CraftBukkit の「easier than fixing the decompile」)。
     * CraftLegacy はこの表を読み、看板が vanilla の minecraft:sign のままだと AIR になって「No state for rotation」で落ちる。
     * Bootstrap は vanilla のままなので、ここで足す。
     *
     * <p>読んだ位置(Paper 1.14): Paper-Server の HEAD:src/main/java/net/minecraft/server/Bootstrap.java:61
     */
    public static void registerLegacyData() {
        net.minecraft.util.datafix.fixes.BlockStateData.register(1008, "{Name:'minecraft:oak_sign',Properties:{rotation:'0'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'0'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1009, "{Name:'minecraft:oak_sign',Properties:{rotation:'1'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'1'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1010, "{Name:'minecraft:oak_sign',Properties:{rotation:'2'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'2'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1011, "{Name:'minecraft:oak_sign',Properties:{rotation:'3'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'3'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1012, "{Name:'minecraft:oak_sign',Properties:{rotation:'4'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'4'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1013, "{Name:'minecraft:oak_sign',Properties:{rotation:'5'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'5'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1014, "{Name:'minecraft:oak_sign',Properties:{rotation:'6'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'6'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1015, "{Name:'minecraft:oak_sign',Properties:{rotation:'7'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'7'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1016, "{Name:'minecraft:oak_sign',Properties:{rotation:'8'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'8'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1017, "{Name:'minecraft:oak_sign',Properties:{rotation:'9'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'9'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1018, "{Name:'minecraft:oak_sign',Properties:{rotation:'10'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'10'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1019, "{Name:'minecraft:oak_sign',Properties:{rotation:'11'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'11'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1020, "{Name:'minecraft:oak_sign',Properties:{rotation:'12'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'12'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1021, "{Name:'minecraft:oak_sign',Properties:{rotation:'13'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'13'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1022, "{Name:'minecraft:oak_sign',Properties:{rotation:'14'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'14'}}");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1023, "{Name:'minecraft:oak_sign',Properties:{rotation:'15'}}", "{Name:'minecraft:standing_sign',Properties:{rotation:'15'}}");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(323, "minecraft:oak_sign");
        net.minecraft.util.datafix.fixes.BlockStateData.register(1440, "{Name:\'minecraft:portal\',Properties:{axis:\'x\'}}", new String[]{"{Name:\'minecraft:portal\',Properties:{axis:\'x\'}}"});
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(409, "minecraft:prismarine_shard");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(410, "minecraft:prismarine_crystals");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(411, "minecraft:rabbit");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(412, "minecraft:cooked_rabbit");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(413, "minecraft:rabbit_stew");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(414, "minecraft:rabbit_foot");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(415, "minecraft:rabbit_hide");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(416, "minecraft:armor_stand");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(423, "minecraft:mutton");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(424, "minecraft:cooked_mutton");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(425, "minecraft:banner");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(426, "minecraft:end_crystal");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(427, "minecraft:spruce_door");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(428, "minecraft:birch_door");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(429, "minecraft:jungle_door");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(430, "minecraft:acacia_door");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(431, "minecraft:dark_oak_door");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(432, "minecraft:chorus_fruit");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(433, "minecraft:chorus_fruit_popped");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(434, "minecraft:beetroot");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(435, "minecraft:beetroot_seeds");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(436, "minecraft:beetroot_soup");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(437, "minecraft:dragon_breath");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(438, "minecraft:splash_potion");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(439, "minecraft:spectral_arrow");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(440, "minecraft:tipped_arrow");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(441, "minecraft:lingering_potion");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(442, "minecraft:shield");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(443, "minecraft:elytra");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(444, "minecraft:spruce_boat");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(445, "minecraft:birch_boat");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(446, "minecraft:jungle_boat");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(447, "minecraft:acacia_boat");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(448, "minecraft:dark_oak_boat");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(449, "minecraft:totem_of_undying");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(450, "minecraft:shulker_shell");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(452, "minecraft:iron_nugget");
        net.minecraft.util.datafix.fixes.ItemIdFix.ITEM_NAMES.put(453, "minecraft:knowledge_book");
        net.minecraft.util.datafix.fixes.ItemSpawnEggFix.ID_TO_ENTITY[23] = "Arrow";
    }

    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel の構築子の終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel-worlds.rules)。
     *
     * <p>主世界の LevelStorage の世界(主世界、地獄、果て。per-world の地獄と果ても)は、次元のフォルダ
     * (主世界は世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(主世界と違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は構築子に渡された次元の型のフォルダの {@code uid.dat} を使っていた。1.14 の CraftServer.createWorld は
     * 次元の型を {@code new DimensionType(dimension, name, name, …)} で作り、vanilla の DimensionType は 3 つ目の引数をフォルダにするので、
     * environment に関わらず {@code <名前>/<名前>/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた
     * (run-dist-check の smoke_extra/smoke_extra/uid.dat と smoke_nether/smoke_nether/uid.dat)。
     * 前のフォルダに {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移したあとで前のフォルダが空なら消す。このフォルダは前の配線が worldUuid(File) で uid.dat を書くときに作ったもので、
     * Paper の世界には無い(Paper 1.14 の試しのサーバーの smoke_extra と smoke_nether)。中身があれば File.delete は消さない。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。
     * 前のフォルダは、構築子に渡された次元の型で決める。
     * 主世界は構築子の中ではまだ levels に無いので、主世界が見つからなければ主世界の LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.14): Paper-Server HEAD 0a81a414b src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、314-316、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:708-710、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:982、1000
     * <p>読んだ位置(vanilla): vanilla-src/minecraft/java 97e25eb net/minecraft/world/level/dimension/DimensionType.java:28-34、52-54
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorage storage,
                                           final net.minecraft.world.level.dimension.DimensionType dimension) {
        final net.minecraft.server.level.ServerLevel main =
                MinecraftServer.getServer().getLevel(net.minecraft.world.level.dimension.DimensionType.OVERWORLD);
        final File root = storage.getFolder();
        final File folder = dimension.getStorageFolder(root);

        if (main == null || storage == main.getLevelStorage()) {
            return worldUuid(folder);
        }

        final File old = new File(folder, "uid.dat");

        if (!folder.equals(root) && old.isFile()) {
            final File file = new File(root, "uid.dat");

            try {
                java.nio.file.Files.move(old.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                org.apache.logging.log4j.LogManager.getLogger().info("Moved {} to {} so that world {} keeps the UUID Shifu used before",
                        old, file, root.getName());
            } catch (final java.io.IOException exception) {
                org.apache.logging.log4j.LogManager.getLogger().warn("Could not move {} to {}; reading the old one", old, file, exception);
                return worldUuid(folder);
            }

            folder.delete();
        }

        return worldUuid(root);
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

    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびに、無ければこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。在るときは書き直さない。この版の Paper も無いときだけ書く(起動のたびに書き直すのは 1.14.4 から)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     * <p>folder(欄 MinecraftServer.bukkitDataPackFolder)は loadDataPacks で入る。それより前に走るプラグインの onLoad と、
     * load: STARTUP のプラグインの onEnable から呼ばれたときは null で、何もしない。CraftMagicNumbers はそのまま、サーバーの
     * フォルダの直下の data/ に進捗の JSON を書く。Paper もこのときは欄が null で同じ所に書き、パックは作らない(作るのは loadDataPacks)。
     * 読んだ位置: Paper-Server@c3c13878 src/main/java/net/minecraft/server/DedicatedServer.java:216、217
     *           Paper-Server@c3c13878 src/main/java/net/minecraft/server/MinecraftServer.java:524
     *           Paper-Server@c3c13878 src/main/java/org/bukkit/craftbukkit/util/CraftMagicNumbers.java:224-225
     *
     * <p>読んだ位置: Paper-Server@c3c13878 src/main/java/net/minecraft/server/MinecraftServer.java:524
     */
    public static void bukkitDataPack(final File folder) {
        if (folder == null) {
            return;
        }

        final File mcMeta = new File(folder, "pack.mcmeta");

        if (mcMeta.exists()) {
            return;
        }

        final String text = "{\n"
                + "    \"pack\": {\n"
                + "        \"description\": \"Data pack for resources provided by Bukkit plugins\",\n"
                + "        \"pack_format\": 1\n"
                + "    }\n"
                + "}";

        try {
            folder.mkdirs();
            java.nio.file.Files.write(mcMeta.toPath(), text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (final java.io.IOException ex) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Could not initialize Bukkit datapack " + mcMeta, ex);
        }
    }
}
