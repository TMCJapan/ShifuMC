// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

// @1.19..
import io.papermc.paper.configuration.PaperConfigurations;
// @end
import java.io.File;
// @1.19..
import java.nio.file.Path;
// @end
import joptsimple.OptionSet;
import net.minecraft.server.MinecraftServer;

// dev.shifu.event.ShifuBootstrap @..1.18.2
/**
 * Paper の設定を立ち上げる。
 *
 * <p>アダプタ層({@code CraftWorld} や {@code ChatProcessor})は
 * {@code PaperConfig} の static フィールドと {@code Level.paperConfig} が入っている
 * 前提で書かれている。Paper は {@code DedicatedServer.initServer} で読んでいるが、
 * vanilla の行の書き換えなので、配線({@code patches/wire})から呼ぶ形にした。
 *
 * <p>設定の値は vanilla の NMS からは読まれない(Paper のパッチは当てていない)。
 * 読むのはアダプタ層と、そこから呼ばれるプラグインだけ。
 *
 */
// dev.shifu.event.ShifuBootstrap @1.19..
/**
 * Paper の設定を立ち上げる。
 *
 * <p>アダプタ層({@code CraftWorld} や {@code ChatProcessor})は
 * {@code Level.paperConfig()} と {@code GlobalConfiguration.get()} が入っている
 * 前提で書かれている。Paper は {@code Services.create} と {@code Level} のコンストラクタで
 * 作っているが、どちらも vanilla の行の書き換えなので、配線
 * ({@code patches/wire})から呼ぶ形にした。
 *
 * <p>設定の値は vanilla の NMS からは読まれない(Paper のパッチは当てていない)。
 * 読むのはアダプタ層と、そこから呼ばれるプラグインだけ。
 *
 * <p>読んだ位置(Paper 26.2):
 * {@code paper-server patches/sources/net/minecraft/server/Services.java.patch:28},
 * {@code paper-server patches/sources/net/minecraft/server/dedicated/DedicatedServer.java.patch:105}
 */
public final class ShifuBootstrap {
// ShifuBootstrap.options @..1.18.2,1.19.3..1.21.11
    /**
     * Bukkit の Main が解析した起動時の引数。
     *
     * <p>Paper は MinecraftServer のコンストラクタの引数を 1 つ増やして渡すが、vanilla の
     * コンストラクタの宣言は変えられない。アダプタ層(PaperBootstrap)が起動前にここへ置き、
     * コンストラクタの中で {@code this.options} に移す(patches/wire)。
     * CraftServer.getConfigFile() が this.console.options を読むので、これが無いと
     * CraftServer の構築中に NPE になる。
     *
     * <p>MinecraftServer の static フィールドにしないのは、触ると MinecraftServer の初期化が
     * 走るため。1.21.11 の DEMO_SETTINGS は {@code new GameRules(...)} を作り、
     * ゲームルールの登録は BuiltInRegistries を触るので、{@code Bootstrap.bootStrap()}
     * より前に走ると「Not bootstrapped」で落ちる。
     */
    public static OptionSet options;
// ShifuBootstrap.options @1.19..1.19.2
    /**
     * Bukkit の Main が解析した起動時の引数。
     *
     * <p>Paper は MinecraftServer のコンストラクタの引数を 1 つ増やして渡すが、vanilla の
     * コンストラクタの宣言は変えられない。アダプタ層(PaperBootstrap)が起動前にここへ置き、
     * コンストラクタの中で {@code this.options} に移す(patches/wire)。
     * CraftServer.getConfigFile() が this.console.options を読むので、これが無いと
     * CraftServer の構築中に NPE になる。
     *
     * <p>MinecraftServer の static フィールドにしないのは、触ると MinecraftServer の初期化が
     * 走るため。1.21.11 の DEMO_SETTINGS は {@code new GameRules(...)} を作り、
     * ゲームルールの登録は登録表(1.19.1 は net.minecraft.core.Registry)を触るので、{@code Bootstrap.bootStrap()}
     * より前に走ると「Not bootstrapped」で落ちる。
     */
    public static OptionSet options;

// ShifuBootstrap.ShifuBootstrap @..1.21.11
    private ShifuBootstrap() {
    }
// ShifuBootstrap.ShifuBootstrap @26.1.1..
    private ShifuBootstrap() {
    }

// ShifuBootstrap.perWorldData @..1.15.2
    /**
     * 世界データを世界ごとに持つか。launcher が子プロセスへ {@code -Dshifu.worldData=vanilla|per-world} を渡す
     * (shifu-bootstrap の ServerLaunch)。Paper の世界を持ち込むと per-world になる。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla と同じくネザーとエンドがオーバーワールドの LevelData を包んだ DerivedLevelData を使う。
     * per-world は Paper と同じく、ネザーとエンドも自分の LevelData を持ち、{@code world/DIM-1/level.dat}、
     * {@code world/DIM1/level.dat} を読み書きする(hand の {@code MinecraftServer.shifuCreateOwnDataLevel})。
     */
    public static final boolean perWorldData = "per-world".equals(System.getProperty("shifu.worldData"));

// ShifuBootstrap.perWorldData @1.16.1..1.21.11
    /**
     * 世界データを世界ごとに持つか。launcher が子プロセスへ {@code -Dshifu.worldData=vanilla|per-world} を渡す
     * (shifu-bootstrap の ServerLaunch)。Paper の世界を持ち込むと per-world になる。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla と同じくオーバーワールドの世界データを 3 つの次元で使う。
     * per-world は Paper と同じく、ネザーとエンドも自分の世界データを持ち、{@code world/DIM-1/level.dat}、
     * {@code world/DIM1/level.dat} を読み書きする(hand の {@code MinecraftServer.shifuCreateOwnDataLevel})。
     */
    public static final boolean perWorldData = "per-world".equals(System.getProperty("shifu.worldData"));

// ShifuBootstrap.perWorldData @26.1.1
    /**
     * 世界データを世界ごとに持つか。launcher が子プロセスへ {@code -Dshifu.worldData=vanilla|per-world} を渡す
     * (shifu-bootstrap の ServerLaunch)。Paper の世界を持ち込むと per-world になる(WorldImport)。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla と同じく world/data の 1 組をオーバーワールド・ネザー・エンドで使う。
     * per-world は Paper 26.1.1 と同じく、オーバーワールド・ネザー・エンドも次元のフォルダに自分のゲームルール、天気、予約を持ち、
     * ネザーとエンドは難易度、スポーン、ゲーム時間(data/paper/level_overrides.dat)も持つ。オーバーワールドのそれらは level.dat のまま。
     * 時計は Paper 26.1.1 と同じくサーバーに 1 つ(world/data)。
     */
    public static final boolean perWorldData = "per-world".equals(System.getProperty("shifu.worldData"));

// ShifuBootstrap.perWorldData @26.1.2..
    /**
     * 世界データを世界ごとに持つか。launcher が子プロセスへ {@code -Dshifu.worldData=vanilla|per-world} を渡す
     * (shifu-bootstrap の ServerLaunch)。Paper の世界を持ち込むと per-world になる(WorldImport)。
     *
     * <p>vanilla(既定。渡されないときも含む)は、vanilla と同じく world/data の 1 組をオーバーワールド・ネザー・エンドで使う。
     * per-world は Paper と同じく、オーバーワールド・ネザー・エンドも次元のフォルダに自分のゲームルール、天気、予約、時計を持ち、
     * ネザーとエンドは難易度、スポーン、ゲーム時間(data/paper/level_overrides.dat)も持つ。オーバーワールドのそれらは level.dat のまま。
     */
    public static final boolean perWorldData = "per-world".equals(System.getProperty("shifu.worldData"));

// ShifuBootstrap.paperLoginEvent @..1.21.1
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

// ShifuBootstrap.paperLoginEvent @1.21.3..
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

// ShifuBootstrap.paperBukkitCommands @..1.21.6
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

// ShifuBootstrap.paperBukkitCommands @1.21.7..
    /**
     * Bukkit が自分で登録するコマンド(help、reload、version、plugins、timings)の名前。launcher が子プロセスへ
     * {@code -Dshifu.bukkitCommands=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の bukkit-commands)。
     *
     * <p>vanilla(既定。渡されないときも含む)は {@code bukkit:<名前>} だけで登録する。プラグインがあるときは、
     * vanilla に無い名前を接頭辞なしでも足す。/help と /reload は vanilla のもの。
     * paper は Paper と同じく接頭辞なしでも登録し、/help は Bukkit のものになる(このバージョンの Paper は reload を
     * {@code bukkit:reload} だけで登録する)。
     * 切り替える所は patches/adapter/org-bukkit-craftbukkit-command-CraftCommandMap.rules。
     */
    public static final boolean paperBukkitCommands = "paper".equals(System.getProperty("shifu.bukkitCommands"));

// ShifuBootstrap.paperProxyLogin @1.16.5..1.17
    /**
     * Paper がプロキシを前提に login へ足している処理を入れるか。launcher が子プロセスへ
     * {@code -Dshifu.proxyLogin=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の proxy-login)。
     *
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、オフラインのサーバーで名前から UUID を引かない処理を入れる
     * (rule は patches/events/proxy-login.rules)。
     */
    public static final boolean paperProxyLogin = "paper".equals(System.getProperty("shifu.proxyLogin"));

// ShifuBootstrap.paperProxyLogin @1.17.1
    /**
     * Paper がプロキシを前提に login へ足している処理を入れるか。launcher が子プロセスへ
     * {@code -Dshifu.proxyLogin=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の proxy-login)。
     *
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理を入れる
     * (rule は patches/events/proxy-login.rules)。
     */
    public static final boolean paperProxyLogin = "paper".equals(System.getProperty("shifu.proxyLogin"));

// ShifuBootstrap.paperProxyLogin @1.18
    /**
     * Paper がプロキシを前提に login へ足している処理を入れるか。launcher が子プロセスへ
     * {@code -Dshifu.proxyLogin=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の proxy-login)。
     *
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインのサーバーで名前から UUID を引かない処理を入れる
     * (rule は patches/events/proxy-login.rules)。
     */
    public static final boolean paperProxyLogin = "paper".equals(System.getProperty("shifu.proxyLogin"));

// ShifuBootstrap.paperProxyLogin @1.18.1..1.20.2
    /**
     * Paper がプロキシを前提に login へ足している処理を入れるか。launcher が子プロセスへ
     * {@code -Dshifu.proxyLogin=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の proxy-login)。
     *
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、online-mode のときに名前の字を Paper の範囲で確かめる処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理を入れる
     * (rule は patches/events/proxy-login.rules)。
     */
    public static final boolean paperProxyLogin = "paper".equals(System.getProperty("shifu.proxyLogin"));

// ShifuBootstrap.paperProxyLogin @1.20.4..
    /**
     * Paper がプロキシを前提に login へ足している処理を入れるか。launcher が子プロセスへ
     * {@code -Dshifu.proxyLogin=vanilla|paper} を渡す(shifu-bootstrap の ServerLaunch。shifu.properties の proxy-login)。
     *
     * <p>vanilla(既定。渡されないときも含む)は入れない。paper は ProxyForwarding が Paper と同じく、bungeecord が無効なのに転送の形のホスト名が来たときに切る処理("Unknown data in login hostname")、オフラインの login で名前の字を確かめない処理、同じ名前のプレイヤーを追い出す処理、オフラインのサーバーで名前から UUID を引かない処理を入れる
     * (rule は patches/events/proxy-login.rules)。
     */
    public static final boolean paperProxyLogin = "paper".equals(System.getProperty("shifu.proxyLogin"));

// ShifuBootstrap.ownWorldData @26.1.1..
    /** per-world のとき、この次元が自分の世界データを持つか。オーバーワールド・ネザー・エンドだけで、データパックの次元は vanilla のまま。 */
    public static boolean ownWorldData(final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return perWorldData && (dimension == net.minecraft.world.level.Level.OVERWORLD
                || dimension == net.minecraft.world.level.Level.NETHER || dimension == net.minecraft.world.level.Level.END);
    }

// ShifuBootstrap.ownWorldData @1.16.1..1.21.11
    /**
     * per-world のとき、この次元が自分の世界データを持つか。ネザーとエンドだけで、データパックの次元は vanilla のまま
     * (launcher が Paper の並びから移すのもネザーとエンドだけ)。
     */
    public static boolean ownWorldData(final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return perWorldData
                && (dimension == net.minecraft.world.level.Level.NETHER || dimension == net.minecraft.world.level.Level.END);
    }

// ShifuBootstrap.ownWorldData @..1.15.2
    /**
     * per-world のとき、この次元が自分の世界データを持つか。ネザーとエンドだけで、ほかの次元の型(vanilla の createLevels が
     * DimensionType.getAllTypes() で回すもの)は vanilla のまま(launcher が Paper の並びから移すのもネザーとエンドだけ)。
     */
    public static boolean ownWorldData(final net.minecraft.world.level.dimension.DimensionType dimension) {
        return perWorldData
                && (dimension == net.minecraft.world.level.dimension.DimensionType.NETHER
                        || dimension == net.minecraft.world.level.dimension.DimensionType.THE_END);
    }

// ShifuBootstrap.LOGGER @26.1.1..
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

// ShifuBootstrap.migratePerWorldData @26.1.2..
    /**
     * per-world のとき、世界を作る前に、world/data の 1 組を次元のフォルダへ写す。vanilla の置き方の世界を per-world に替えた
     * 最初の起動で、Paper の VanillaWorldMigration と同じものが次元に揃う。写し先に既にあるもの(Paper が書いたもの、前の
     * per-world の起動で書いたもの)は上書きしない。元はオーバーワールドの次元のフォルダ、world/data の順に探す(Paper と同じ)。
     * Paper と違い、world/data の元は消さない(vanilla の Main と MinecraftServer が world/data/minecraft/world_gen_settings.dat を読む)。
     * 呼ぶ所は patches/wire/net-minecraft-server-MinecraftServer-perworld-startup.rules(vanilla の createLevels の頭)。
     *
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

// ShifuBootstrap.migratePerWorldData @26.1.1
    /**
     * per-world のとき、世界を作る前に、world/data の 1 組を次元のフォルダへ写す。vanilla の置き方の世界を per-world に替えた
     * 最初の起動で、Paper の VanillaWorldMigration と同じものが次元に揃う。写し先に既にあるもの(Paper が書いたもの、前の
     * per-world の起動で書いたもの)は上書きしない。元はオーバーワールドの次元のフォルダ、world/data の順に探す(Paper と同じ)。
     * Paper と違い、world/data の元は消さない(vanilla の Main と MinecraftServer が world/data/minecraft/world_gen_settings.dat を読む)。
     * 呼ぶ所は patches/wire/net-minecraft-server-MinecraftServer-perworld-startup.rules(vanilla の createLevels の頭)。
     *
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
                net.minecraft.world.level.saveddata.WeatherData.TYPE);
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

// ShifuBootstrap.copySavedData @26.1.1..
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

// ShifuBootstrap.keepWorldPdc @1.20.4
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.20.4): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:162-170、
     * Paper-Server HEAD 2a3a710ac src/main/java/net/minecraft/server/Main.java:306-318、
     * Paper-Server HEAD 2a3a710ac src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:176
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final com.mojang.serialization.Dynamic<?> levelData) {
        if (levelData != null
                && worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData) {
            primaryLevelData.shifuPdc = (net.minecraft.nbt.Tag) levelData.getElement("BukkitValues", null);
        }
    }

// ShifuBootstrap.keepWorldPdc @1.20.5
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.20.5): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:163-171、
     * Paper-Server HEAD 0d7eef2d7 src/main/java/net/minecraft/server/Main.java:309-322、
     * Paper-Server HEAD 0d7eef2d7 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:169
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final com.mojang.serialization.Dynamic<?> levelData) {
        if (levelData != null
                && worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData) {
            primaryLevelData.shifuPdc = (net.minecraft.nbt.Tag) levelData.getElement("BukkitValues", null);
        }
    }

// ShifuBootstrap.keepWorldPdc @1.20.6
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.20.6): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:163-171、
     * Paper-Server HEAD 17a604cf7 src/main/java/net/minecraft/server/Main.java:309-322、
     * Paper-Server HEAD 17a604cf7 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:169
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final com.mojang.serialization.Dynamic<?> levelData) {
        if (levelData != null
                && worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData) {
            primaryLevelData.shifuPdc = (net.minecraft.nbt.Tag) levelData.getElement("BukkitValues", null);
        }
    }

// ShifuBootstrap.keepWorldPdc @1.21
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.21): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:163-171、
     * Paper-Server HEAD 15d8c54da src/main/java/net/minecraft/server/Main.java:310-323、
     * Paper-Server HEAD 15d8c54da src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:169
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final com.mojang.serialization.Dynamic<?> levelData) {
        if (levelData != null
                && worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData) {
            primaryLevelData.shifuPdc = (net.minecraft.nbt.Tag) levelData.getElement("BukkitValues", null);
        }
    }

// ShifuBootstrap.keepWorldPdc @1.21.1
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:163-171、
     * Paper-Server HEAD fb9c6c209 src/main/java/net/minecraft/server/Main.java:310-323、
     * Paper-Server HEAD fb9c6c209 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:169
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final com.mojang.serialization.Dynamic<?> levelData) {
        if (levelData != null
                && worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData) {
            primaryLevelData.shifuPdc = (net.minecraft.nbt.Tag) levelData.getElement("BukkitValues", null);
        }
    }

// ShifuBootstrap.keepWorldPdc @1.21.3..1.21.11
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final com.mojang.serialization.Dynamic<?> levelData) {
        if (levelData != null
                && worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData) {
            primaryLevelData.shifuPdc = (net.minecraft.nbt.Tag) levelData.getElement("BukkitValues", null);
        }
    }

// ShifuBootstrap.keepWorldPdc @1.19.3
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.19.3 の vanilla の Main は読んだ level.dat を Dynamic で持たないので、vanilla が読んだのと同じファイル
     * (hand の {@code PrimaryLevelData.shifuLevelDataFile})を読み直す。level.dat が無ければ(新しい世界)何もしない。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.19.3): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:153-161、
     * Paper-Server HEAD 42f369ca8 src/main/java/net/minecraft/server/Main.java:273-285、
     * Paper-Server HEAD 42f369ca8 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:255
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

// ShifuBootstrap.keepWorldPdc @1.19.4
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.19.4 の vanilla の Main は読んだ level.dat を Dynamic で持たないので、vanilla が読んだのと同じファイル
     * (hand の {@code PrimaryLevelData.shifuLevelDataFile})を読み直す。level.dat が無ければ(新しい世界)何もしない。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.19.4): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:160-168、
     * Paper-Server HEAD d24de6212 src/main/java/net/minecraft/server/Main.java:284-296、
     * Paper-Server HEAD d24de6212 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:254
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

// ShifuBootstrap.keepWorldPdc @1.20
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.20 の vanilla の Main は読んだ level.dat を Dynamic で持たないので、vanilla が読んだのと同じファイル
     * (hand の {@code PrimaryLevelData.shifuLevelDataFile})を読み直す。level.dat が無ければ(新しい世界)何もしない。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.20): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:160-168、
     * Paper-Server HEAD 83ffe88a0 src/main/java/net/minecraft/server/Main.java:284-296、
     * Paper-Server HEAD 83ffe88a0 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:322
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

// ShifuBootstrap.keepWorldPdc @1.20.1
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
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

// ShifuBootstrap.keepWorldPdc @1.20.2
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.20.2 の vanilla の Main は読んだ level.dat を Dynamic で持たないので、vanilla が読んだのと同じファイル
     * (hand の {@code PrimaryLevelData.shifuLevelDataFile})を読み直す。level.dat が無ければ(新しい世界)何もしない。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.20.2): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:161-169、
     * Paper-Server HEAD 5fcded562 src/main/java/net/minecraft/server/Main.java:292-304、
     * Paper-Server HEAD 5fcded562 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:345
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

// ShifuBootstrap.keepWorldPdc @1.19
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.19 の vanilla の Main は読んだ level.dat を Dynamic で持たず、level.dat が読めなければ level.dat_old を読む。どちらを読んだかを
     * 残さないので、vanilla と同じ読み手と同じ順で読み直し(hand の {@code PrimaryLevelData.shifuReadLevelData})、読めたファイルの
     * BukkitValues を控える。読み手に渡す ops とデータパックの設定は vanilla の Main と同じもの({@link #registryOps} と世界データの
     * データパックの設定)。lifecycle は読み直した世界データにしか入らず、それは捨てる。どちらも読めなければ(新しい世界)何もしない。
     * Paper 1.19 の loadWorld0 も、オーバーワールドの level.dat を同じ ops(registryreadops)で読み直す
     * (Paper-Server HEAD bb5013d4e src/main/java/net/minecraft/server/MinecraftServer.java:440)。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.19): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:132-140、
     * Paper-Server HEAD bb5013d4e src/main/java/net/minecraft/server/Main.java:245-258、
     * Paper-Server HEAD bb5013d4e src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:246
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        if (!(worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData)) {
            return;
        }

        final net.minecraft.world.level.storage.PrimaryLevelData read = net.minecraft.world.level.storage.PrimaryLevelData.shifuReadLevelData(
                access.levelDirectory, registryOps, primaryLevelData.getDataPackConfig(), com.mojang.serialization.Lifecycle.stable(),
                net.minecraft.util.datafix.DataFixers.getDataFixer());

        if (read != null) {
            primaryLevelData.shifuPdc = read.shifuPdc;
        }
    }

// ShifuBootstrap.keepWorldPdc @1.19.1
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.19.1 の vanilla の Main は読んだ level.dat を Dynamic で持たず、level.dat が読めなければ level.dat_old を読む。どちらを読んだかを
     * 残さないので、vanilla と同じ読み手と同じ順で読み直し(hand の {@code PrimaryLevelData.shifuReadLevelData})、読めたファイルの
     * BukkitValues を控える。読み手に渡す ops とデータパックの設定は vanilla の Main と同じもの({@link #registryOps} と世界データの
     * データパックの設定)。lifecycle は読み直した世界データにしか入らず、それは捨てる。どちらも読めなければ(新しい世界)何もしない。
     * Paper 1.19.1 の loadWorld0 も、オーバーワールドの level.dat を同じ ops(registryreadops)で読み直す
     * (Paper-Server HEAD 9e796c70a src/main/java/net/minecraft/server/MinecraftServer.java:442)。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.19.1): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:132-140、
     * Paper-Server HEAD 9e796c70a src/main/java/net/minecraft/server/Main.java:245-258、
     * Paper-Server HEAD 9e796c70a src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:246
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        if (!(worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData)) {
            return;
        }

        final net.minecraft.world.level.storage.PrimaryLevelData read = net.minecraft.world.level.storage.PrimaryLevelData.shifuReadLevelData(
                access.levelDirectory, registryOps, primaryLevelData.getDataPackConfig(), com.mojang.serialization.Lifecycle.stable(),
                net.minecraft.util.datafix.DataFixers.getDataFixer());

        if (read != null) {
            primaryLevelData.shifuPdc = read.shifuPdc;
        }
    }

// ShifuBootstrap.keepWorldPdc @1.19.2
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.19.2 の vanilla の Main は読んだ level.dat を Dynamic で持たず、level.dat が読めなければ level.dat_old を読む。どちらを読んだかを
     * 残さないので、vanilla と同じ読み手と同じ順で読み直し(hand の {@code PrimaryLevelData.shifuReadLevelData})、読めたファイルの
     * BukkitValues を控える。読み手に渡す ops とデータパックの設定は vanilla の Main と同じもの({@link #registryOps} と世界データの
     * データパックの設定)。lifecycle は読み直した世界データにしか入らず、それは捨てる。どちらも読めなければ(新しい世界)何もしない。
     * Paper 1.19.2 の loadWorld0 も、オーバーワールドの level.dat を同じ ops(registryreadops)で読み直す
     * (Paper-Server HEAD 4d7b9a645 src/main/java/net/minecraft/server/MinecraftServer.java:442)。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.19.2): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:148-156、
     * Paper-Server HEAD 4d7b9a645 src/main/java/net/minecraft/server/Main.java:274-287、
     * Paper-Server HEAD 4d7b9a645 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:246
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        if (!(worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData)) {
            return;
        }

        final net.minecraft.world.level.storage.PrimaryLevelData read = net.minecraft.world.level.storage.PrimaryLevelData.shifuReadLevelData(
                access.levelDirectory, registryOps, primaryLevelData.getDataPackConfig(), com.mojang.serialization.Lifecycle.stable(),
                net.minecraft.util.datafix.DataFixers.getDataFixer());

        if (read != null) {
            primaryLevelData.shifuPdc = read.shifuPdc;
        }
    }

// ShifuBootstrap.keepWorldPdc @1.18.2
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.18.2 の vanilla の Main は読んだ level.dat を Dynamic で持たず、level.dat が読めなければ level.dat_old を読む。どちらを読んだかを
     * 残さないので、vanilla と同じ読み手と同じ順で読み直し(hand の {@code PrimaryLevelData.shifuReadLevelData})、読めたファイルの
     * BukkitValues を控える。読み手に渡す ops とデータパックの設定は vanilla の Main と同じもの({@link #registryOps} と世界データの
     * データパックの設定)。lifecycle は読み直した世界データにしか入らず、それは捨てる。どちらも読めなければ(新しい世界)何もしない。
     * Paper 1.18.2 の loadWorld0 も、オーバーワールドの level.dat を同じ ops(registryreadops)で読み直す
     * (Paper-Server HEAD 9c28dabcf src/main/java/net/minecraft/server/MinecraftServer.java:452)。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.18.2): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:135-143、
     * Paper-Server HEAD 9c28dabcf src/main/java/net/minecraft/server/Main.java:250-263、
     * Paper-Server HEAD 9c28dabcf src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:237
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        if (!(worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData)) {
            return;
        }

        final net.minecraft.world.level.storage.PrimaryLevelData read = net.minecraft.world.level.storage.PrimaryLevelData.shifuReadLevelData(
                access.levelPath, registryOps, primaryLevelData.getDataPackConfig(), com.mojang.serialization.Lifecycle.stable(),
                net.minecraft.util.datafix.DataFixers.getDataFixer());

        if (read != null) {
            primaryLevelData.shifuPdc = read.shifuPdc;
        }
    }

// ShifuBootstrap.keepWorldPdc @1.18.1
    /**
     * オーバーワールドの level.dat の {@code Data.BukkitValues}(World の PDC)を世界データに控える。world-data の設定によらず控える
     * (オーバーワールドの PDC は Paper と同じく level.dat に置く)。BukkitValues が無ければ null のままで、level.dat は vanilla と同じ中身のまま。
     * vanilla の Main は世界を作る前に level.dat を書き直すので、ここで控えないとオーバーワールドの PDC が読む前に消える。
     * 控えたものはオーバーワールドの ServerLevel のコンストラクタで World に渡す(hand の {@code PrimaryLevelData.shifuSetWorld})。
     * Paper はこの書き直しをせず、level.dat を読む所で世界データに持たせる。
     * 1.18.1 の vanilla の Main は読んだ level.dat を Dynamic で持たず、level.dat が読めなければ level.dat_old を読む。どちらを読んだかを
     * 残さないので、vanilla と同じ読み手と同じ順で読み直し(hand の {@code PrimaryLevelData.shifuReadLevelData})、読めたファイルの
     * BukkitValues を控える。読み手に渡す ops とデータパックの設定は vanilla の Main と同じもの({@link #registryOps} と世界データの
     * データパックの設定)。1.18.1 の読み手は lifecycle を取らない。どちらも読めなければ(新しい世界)何もしない。
     * Paper 1.18.1 の loadWorld0 も、オーバーワールドの level.dat を同じ ops(registryreadops)で読み直す
     * (Paper-Server HEAD 6ea5bcff5 src/main/java/net/minecraft/server/MinecraftServer.java:523)。
     * 呼ぶ所は patches/wire/net-minecraft-server-Main-perworld.rules(vanilla の Main の saveDataTag の前)。
     *
     * <p>読んだ位置(Paper 1.18.1): Paper work/CraftBukkit/nms-patches/net/minecraft/server/Main.patch:112-120、
     * Paper-Server HEAD 6ea5bcff5 src/main/java/net/minecraft/server/Main.java:210-240、
     * Paper-Server HEAD 6ea5bcff5 src/main/java/net/minecraft/world/level/storage/LevelStorageSource.java:221
     */
    public static void keepWorldPdc(final net.minecraft.world.level.storage.WorldData worldData,
                                    final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        if (!(worldData instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData)) {
            return;
        }

        final net.minecraft.world.level.storage.PrimaryLevelData read = net.minecraft.world.level.storage.PrimaryLevelData.shifuReadLevelData(
                access.levelPath, registryOps, primaryLevelData.getDataPackConfig(),
                net.minecraft.util.datafix.DataFixers.getDataFixer());

        if (read != null) {
            primaryLevelData.shifuPdc = read.shifuPdc;
        }
    }

// ShifuBootstrap.worldUuid @1.21.5
    /**
     * Bukkit から見た世界の UUID。
     *
     * <p>CraftBukkit は世界ごとにフォルダを分け、その中の {@code uid.dat} を使う
     * ({@code WorldUUID.getOrCreate})。vanilla は 3 つの次元で 1 つのフォルダなので、
     * そのままでは 3 つとも同じ UUID になり、{@code CraftServer.addWorld} が
     * 2 つめ以降を「重複」として弾く。
     *
     * <p>オーバーワールドは CraftBukkit と同じく {@code uid.dat} を使い、それ以外はオーバーワールドの UUID と
     * 次元の id から導く。再起動しても同じ値になり、ファイルは増えない。
     *
     * <p>per-world のネザーとエンドは、Paper と同じく次元のフォルダの {@code uid.dat}({@code world/DIM-1/uid.dat}、
     * {@code world/DIM1/uid.dat})を使う。launcher が Paper の {@code world_nether/uid.dat} をそこへ移してある。
     * 無ければ作る。Paper は世界のフォルダ(LevelStorageAccess を作ったときにできる)に作るので、
     * フォルダがまだ無ければ先に作る。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} をそのまま使う。前はオーバーワールド以外と同じく {@code uid.dat} と次元の id から導いていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに
     * 導いていた UUID を {@code uid.dat} に書くので、UUID は前と変わらない(CreatedWorldLayout)。
     * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:160、
     * Paper paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:264、
     * Paper HEAD 39203a65e0 paper-server/src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-38
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        final java.util.UUID root = org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(access.levelDirectory.path().toFile());

        if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
            return root;
        }

        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return root;
        }

        if (ownWorldData(dimension) && access == net.minecraft.server.MinecraftServer.getServer().storageSource) {
            final java.io.File folder = access.getDimensionPath(dimension).toFile();
            folder.mkdirs();
            return org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(folder);
        }

        return dimensionUuid(root, dimension);
    }

// ShifuBootstrap.worldUuid @1.21.6
    /**
     * Bukkit から見た世界の UUID。
     *
     * <p>CraftBukkit は世界ごとにフォルダを分け、その中の {@code uid.dat} を使う
     * ({@code WorldUUID.getOrCreate})。vanilla は 3 つの次元で 1 つのフォルダなので、
     * そのままでは 3 つとも同じ UUID になり、{@code CraftServer.addWorld} が
     * 2 つめ以降を「重複」として弾く。
     *
     * <p>オーバーワールドは CraftBukkit と同じく {@code uid.dat} を使い、それ以外はオーバーワールドの UUID と
     * 次元の id から導く。再起動しても同じ値になり、ファイルは増えない。
     *
     * <p>per-world のネザーとエンドは、Paper と同じく次元のフォルダの {@code uid.dat}({@code world/DIM-1/uid.dat}、
     * {@code world/DIM1/uid.dat})を使う。launcher が Paper の {@code world_nether/uid.dat} をそこへ移してある。
     * 無ければ作る。Paper は世界のフォルダ(LevelStorageAccess を作ったときにできる)に作るので、
     * フォルダがまだ無ければ先に作る。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} をそのまま使う。前はオーバーワールド以外と同じく {@code uid.dat} と次元の id から導いていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに
     * 導いていた UUID を {@code uid.dat} に書くので、UUID は前と変わらない(CreatedWorldLayout)。
     * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:160、
     * Paper paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:264、
     * Paper HEAD 4d854e66b8 paper-server/src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-38
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        final java.util.UUID root = org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(access.levelDirectory.path().toFile());

        if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
            return root;
        }

        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return root;
        }

        if (ownWorldData(dimension) && access == net.minecraft.server.MinecraftServer.getServer().storageSource) {
            final java.io.File folder = access.getDimensionPath(dimension).toFile();
            folder.mkdirs();
            return org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(folder);
        }

        return dimensionUuid(root, dimension);
    }

// ShifuBootstrap.worldUuid @1.21.7
    /**
     * Bukkit から見た世界の UUID。
     *
     * <p>CraftBukkit は世界ごとにフォルダを分け、その中の {@code uid.dat} を使う
     * ({@code WorldUUID.getOrCreate})。vanilla は 3 つの次元で 1 つのフォルダなので、
     * そのままでは 3 つとも同じ UUID になり、{@code CraftServer.addWorld} が
     * 2 つめ以降を「重複」として弾く。
     *
     * <p>オーバーワールドは CraftBukkit と同じく {@code uid.dat} を使い、それ以外はオーバーワールドの UUID と
     * 次元の id から導く。再起動しても同じ値になり、ファイルは増えない。
     *
     * <p>per-world のネザーとエンドは、Paper と同じく次元のフォルダの {@code uid.dat}({@code world/DIM-1/uid.dat}、
     * {@code world/DIM1/uid.dat})を使う。launcher が Paper の {@code world_nether/uid.dat} をそこへ移してある。
     * 無ければ作る。Paper は世界のフォルダ(LevelStorageAccess を作ったときにできる)に作るので、
     * フォルダがまだ無ければ先に作る。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} をそのまま使う。前はオーバーワールド以外と同じく {@code uid.dat} と次元の id から導いていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに
     * 導いていた UUID を {@code uid.dat} に書くので、UUID は前と変わらない(CreatedWorldLayout)。
     * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:160、
     * Paper paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:264、
     * Paper HEAD e792779dd8 paper-server/src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-38
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        final java.util.UUID root = org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(access.levelDirectory.path().toFile());

        if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
            return root;
        }

        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return root;
        }

        if (ownWorldData(dimension) && access == net.minecraft.server.MinecraftServer.getServer().storageSource) {
            final java.io.File folder = access.getDimensionPath(dimension).toFile();
            folder.mkdirs();
            return org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(folder);
        }

        return dimensionUuid(root, dimension);
    }

// ShifuBootstrap.worldUuid @1.21.8
    /**
     * Bukkit から見た世界の UUID。
     *
     * <p>CraftBukkit は世界ごとにフォルダを分け、その中の {@code uid.dat} を使う
     * ({@code WorldUUID.getOrCreate})。vanilla は 3 つの次元で 1 つのフォルダなので、
     * そのままでは 3 つとも同じ UUID になり、{@code CraftServer.addWorld} が
     * 2 つめ以降を「重複」として弾く。
     *
     * <p>オーバーワールドは CraftBukkit と同じく {@code uid.dat} を使い、それ以外はオーバーワールドの UUID と
     * 次元の id から導く。再起動しても同じ値になり、ファイルは増えない。
     *
     * <p>per-world のネザーとエンドは、Paper と同じく次元のフォルダの {@code uid.dat}({@code world/DIM-1/uid.dat}、
     * {@code world/DIM1/uid.dat})を使う。launcher が Paper の {@code world_nether/uid.dat} をそこへ移してある。
     * 無ければ作る。Paper は世界のフォルダ(LevelStorageAccess を作ったときにできる)に作るので、
     * フォルダがまだ無ければ先に作る。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} をそのまま使う。前はオーバーワールド以外と同じく {@code uid.dat} と次元の id から導いていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに
     * 導いていた UUID を {@code uid.dat} に書くので、UUID は前と変わらない(CreatedWorldLayout)。
     * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:160、
     * Paper paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:264、
     * Paper HEAD 29c8822d90 paper-server/src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-38
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        final java.util.UUID root = org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(access.levelDirectory.path().toFile());

        if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
            return root;
        }

        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return root;
        }

        if (ownWorldData(dimension) && access == net.minecraft.server.MinecraftServer.getServer().storageSource) {
            final java.io.File folder = access.getDimensionPath(dimension).toFile();
            folder.mkdirs();
            return org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(folder);
        }

        return dimensionUuid(root, dimension);
    }

// ShifuBootstrap.worldUuid @1.21.9..1.21.11
    /**
     * Bukkit から見た世界の UUID。
     *
     * <p>CraftBukkit は世界ごとにフォルダを分け、その中の {@code uid.dat} を使う
     * ({@code WorldUUID.getOrCreate})。vanilla は 3 つの次元で 1 つのフォルダなので、
     * そのままでは 3 つとも同じ UUID になり、{@code CraftServer.addWorld} が
     * 2 つめ以降を「重複」として弾く。
     *
     * <p>オーバーワールドは CraftBukkit と同じく {@code uid.dat} を使い、それ以外はオーバーワールドの UUID と
     * 次元の id から導く。再起動しても同じ値になり、ファイルは増えない。
     *
     * <p>per-world のネザーとエンドは、Paper と同じく次元のフォルダの {@code uid.dat}({@code world/DIM-1/uid.dat}、
     * {@code world/DIM1/uid.dat})を使う。launcher が Paper の {@code world_nether/uid.dat} をそこへ移してある。
     * 無ければ作る。Paper は世界のフォルダ(LevelStorageAccess を作ったときにできる)に作るので、
     * フォルダがまだ無ければ先に作る。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} をそのまま使う。前はオーバーワールド以外と同じく {@code uid.dat} と次元の id から導いていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに
     * 導いていた UUID を {@code uid.dat} に書くので、UUID は前と変わらない(CreatedWorldLayout)。
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        final java.util.UUID root = org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(access.levelDirectory.path().toFile());

        if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
            return root;
        }

        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return root;
        }

        if (ownWorldData(dimension) && access == net.minecraft.server.MinecraftServer.getServer().storageSource) {
            final java.io.File folder = access.getDimensionPath(dimension).toFile();
            folder.mkdirs();
            return org.bukkit.craftbukkit.util.WorldUUID.getOrCreate(folder);
        }

        return dimensionUuid(root, dimension);
    }

// ShifuBootstrap.worldUuid @1.21.3
    /**
     * Bukkit から見た世界の UUID。
     *
     * <p>CraftBukkit は世界ごとにフォルダを分け、その中の {@code uid.dat} を使う
     * ({@code WorldUUID.getUUID})。vanilla は 3 つの次元で 1 つのフォルダなので、
     * そのままでは 3 つとも同じ UUID になり、{@code CraftServer.addWorld} が
     * 2 つめ以降を「重複」として弾く。
     *
     * <p>オーバーワールドは CraftBukkit と同じく {@code uid.dat} を使い、それ以外はオーバーワールドの UUID と
     * 次元の id から導く。再起動しても同じ値になり、ファイルは増えない。
     *
     * <p>per-world のネザーとエンドは、Paper と同じく次元のフォルダの {@code uid.dat}({@code world/DIM-1/uid.dat}、
     * {@code world/DIM1/uid.dat})を使う。launcher が Paper の {@code world_nether/uid.dat} をそこへ移してある。
     * 無ければ作る。Paper は世界のフォルダ(LevelStorageAccess を作ったときにできる)に作るので、
     * フォルダがまだ無ければ先に作る。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} をそのまま使う。前はオーバーワールド以外と同じく {@code uid.dat} と次元の id から導いていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに
     * 導いていた UUID を {@code uid.dat} に書くので、UUID は前と変わらない(CreatedWorldLayout)。
     * 読んだ位置: Paper-Server HEAD 5e54507af src/main/java/net/minecraft/server/level/ServerLevel.java:603、
     * Paper-Server HEAD 5e54507af src/main/java/net/minecraft/server/MinecraftServer.java:614、
     * Paper-Server HEAD 5e54507af src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-57
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        final java.util.UUID root = org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelDirectory.path().toFile());

        if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
            return root;
        }

        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return root;
        }

        if (ownWorldData(dimension) && access == net.minecraft.server.MinecraftServer.getServer().storageSource) {
            final java.io.File folder = access.getDimensionPath(dimension).toFile();
            folder.mkdirs();
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(folder);
        }

        return dimensionUuid(root, dimension);
    }

// ShifuBootstrap.worldUuid @1.21.4
    /**
     * Bukkit から見た世界の UUID。
     *
     * <p>CraftBukkit は世界ごとにフォルダを分け、その中の {@code uid.dat} を使う
     * ({@code WorldUUID.getUUID})。vanilla は 3 つの次元で 1 つのフォルダなので、
     * そのままでは 3 つとも同じ UUID になり、{@code CraftServer.addWorld} が
     * 2 つめ以降を「重複」として弾く。
     *
     * <p>オーバーワールドは CraftBukkit と同じく {@code uid.dat} を使い、それ以外はオーバーワールドの UUID と
     * 次元の id から導く。再起動しても同じ値になり、ファイルは増えない。
     *
     * <p>per-world のネザーとエンドは、Paper と同じく次元のフォルダの {@code uid.dat}({@code world/DIM-1/uid.dat}、
     * {@code world/DIM1/uid.dat})を使う。launcher が Paper の {@code world_nether/uid.dat} をそこへ移してある。
     * 無ければ作る。Paper は世界のフォルダ(LevelStorageAccess を作ったときにできる)に作るので、
     * フォルダがまだ無ければ先に作る。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} をそのまま使う。前はオーバーワールド以外と同じく {@code uid.dat} と次元の id から導いていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに
     * 導いていた UUID を {@code uid.dat} に書くので、UUID は前と変わらない(CreatedWorldLayout)。
     * 読んだ位置: Paper paper-server/patches/sources/net/minecraft/server/level/ServerLevel.java.patch:161、
     * Paper paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:264、
     * Paper HEAD 12d8fe0beb paper-server/src/main/java/org/bukkit/craftbukkit/util/WorldUUID.java:20-57
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        final java.util.UUID root = org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelDirectory.path().toFile());

        if (dimension == net.minecraft.world.level.Level.OVERWORLD) {
            return root;
        }

        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return root;
        }

        if (ownWorldData(dimension) && access == net.minecraft.server.MinecraftServer.getServer().storageSource) {
            final java.io.File folder = access.getDimensionPath(dimension).toFile();
            folder.mkdirs();
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(folder);
        }

        return dimensionUuid(root, dimension);
    }

// ShifuBootstrap.dimensionUuid @1.21.11
    /**
     * 世界のフォルダの UUID と次元の id から導く UUID。vanilla(既定)のネザー・エンドとデータパックの次元が使う。
     * 前の createWorld の世界もこれを使っていたので、CreatedWorldLayout が前の置き場から移すときにも使う。
     */
    static java.util.UUID dimensionUuid(final java.util.UUID root,
                                        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return java.util.UUID.nameUUIDFromBytes(
                (root + "/" + dimension.identifier()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

// ShifuBootstrap.dimensionUuid @1.21.3..1.21.10
    /**
     * 世界のフォルダの UUID と次元の id から導く UUID。vanilla(既定)のネザー・エンドとデータパックの次元が使う。
     * 前の createWorld の世界もこれを使っていたので、CreatedWorldLayout が前の置き場から移すときにも使う。
     */
    static java.util.UUID dimensionUuid(final java.util.UUID root,
                                        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        return java.util.UUID.nameUUIDFromBytes(
                (root + "/" + dimension.location()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

// ShifuBootstrap.worldConfigFolder @1.19
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.19): Paper-Server HEAD bb5013d4e src/main/java/net/minecraft/server/level/ServerLevel.java:491、
     * src/main/java/net/minecraft/server/MinecraftServer.java:483、520
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.19.1
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.19.1): Paper-Server HEAD 9e796c70a src/main/java/net/minecraft/server/level/ServerLevel.java:492、
     * src/main/java/net/minecraft/server/MinecraftServer.java:485、522
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.19.2
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.19.2): Paper-Server HEAD 4d7b9a645 src/main/java/net/minecraft/server/level/ServerLevel.java:529、
     * src/main/java/net/minecraft/server/MinecraftServer.java:485、522
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.19.3
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.19.3): Paper-Server HEAD 42f369ca8 src/main/java/net/minecraft/server/level/ServerLevel.java:530、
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

// ShifuBootstrap.worldConfigFolder @1.19.4
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.19.4): Paper-Server HEAD d24de6212 src/main/java/net/minecraft/server/level/ServerLevel.java:423、
     * src/main/java/net/minecraft/server/MinecraftServer.java:481、518
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.20
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.20): Paper-Server HEAD 83ffe88a0 src/main/java/net/minecraft/server/level/ServerLevel.java:650、
     * src/main/java/net/minecraft/server/MinecraftServer.java:479、516
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.20.1
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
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

// ShifuBootstrap.worldConfigFolder @1.20.2
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.20.2): Paper-Server HEAD 5fcded562 src/main/java/net/minecraft/server/level/ServerLevel.java:574、
     * src/main/java/net/minecraft/server/MinecraftServer.java:470、507
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.20.4
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.20.4): Paper-Server HEAD 2a3a710ac src/main/java/net/minecraft/server/level/ServerLevel.java:695、
     * src/main/java/net/minecraft/server/MinecraftServer.java:477、514
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.20.5
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.20.5): Paper-Server HEAD 0d7eef2d7 src/main/java/net/minecraft/server/level/ServerLevel.java:700、
     * src/main/java/net/minecraft/server/MinecraftServer.java:488、525
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.20.6
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.20.6): Paper-Server HEAD 17a604cf7 src/main/java/net/minecraft/server/level/ServerLevel.java:700、
     * src/main/java/net/minecraft/server/MinecraftServer.java:484、521
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.21
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.21): Paper-Server HEAD 15d8c54da src/main/java/net/minecraft/server/level/ServerLevel.java:506、
     * src/main/java/net/minecraft/server/MinecraftServer.java:563、600
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }

// ShifuBootstrap.worldConfigFolder @1.21.1
    /**
     * 世界の paper-world.yml を置くフォルダ。Level のコンストラクタ(patches/wire/net-minecraft-world-level-Level.rules)が読む。
     * per-world のネザーとエンドは次元のフォルダ(world/DIM-1、world/DIM1)で、Paper の世界ごとのフォルダ(world_nether)にあたる。
     * launcher は Paper の世界を持ち込むとき、world_nether/paper-world.yml をここへ移す。フォルダは世界データが持つ
     * (hand の {@code PrimaryLevelData.shifuDimensionFolder}。per-world のネザーとエンドの世界データにだけ入る)。
     * それ以外(vanilla のとき、オーバーワールド、データパックの次元、createWorld の世界)は今のままオーバーワールドのフォルダで、
     * vanilla のときは 3 つの次元とも world/paper-world.yml を読む。
     * Level のコンストラクタは ServerLevel のフィールドが入る前に走るので、ServerLevel ではなく世界データから引く。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server HEAD fb9c6c209 src/main/java/net/minecraft/server/level/ServerLevel.java:506、
     * src/main/java/net/minecraft/server/MinecraftServer.java:562、599
     */
    public static Path worldConfigFolder(final net.minecraft.server.MinecraftServer server,
                                         final net.minecraft.world.level.storage.WritableLevelData data) {
        if (data instanceof net.minecraft.world.level.storage.PrimaryLevelData primaryLevelData
                && primaryLevelData.shifuDimensionFolder != null) {
            return primaryLevelData.shifuDimensionFolder;
        }

        return server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
    }


// ShifuBootstrap.paperConfigurations @1.19..1.21.1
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

// ShifuBootstrap.paperConfigurations @1.21.3..26.3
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

// ShifuBootstrap.paperConfigurations @26.4.1..
    /** {@code paper.yml} / {@code spigot.yml} / {@code bukkit.yml} が残っていれば {@code config/} へ移してから読む。Paper の Services.create と同じ。 */
    public static PaperConfigurations paperConfigurations(final OptionSet options) {
        try {
            return io.papermc.paper.configuration.PaperConfigurationsInitializer.create(options);
        } catch (final Exception e) {
            throw new IllegalStateException("Paper の設定を用意できない", e);
        }
    }

// ShifuBootstrap.initializeConfigurations @1.21.3..26.3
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


// ShifuBootstrap.initializeConfigurations @1.21.1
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
     * {@code GlobalConfiguration.get()} はこれが済むまで null を返す。
     * 読んだあと、PROXY protocol を使う設定なら Paper と同じ警告を出す({@link ProxyProtocol#warnIfEnabled})。
     */
    public static void initializeConfigurations(final net.minecraft.server.MinecraftServer server) {
        try {
            server.paperConfigurations.initializeGlobalConfiguration(server.registryAccess());
            server.paperConfigurations.initializeWorldDefaultsConfiguration(server.registryAccess());
        } catch (final org.spongepowered.configurate.ConfigurateException e) {
            throw new IllegalStateException("Paper の設定を読めない", e);
        }

        ProxyProtocol.warnIfEnabled();
    }


// ShifuBootstrap.initializeConfigurations @1.20.4..1.21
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
     * {@code GlobalConfiguration.get()} はこれが済むまで null を返す。
     */
    public static void initializeConfigurations(final net.minecraft.server.MinecraftServer server) {
        try {
            server.paperConfigurations.initializeGlobalConfiguration(server.registryAccess());
            server.paperConfigurations.initializeWorldDefaultsConfiguration(server.registryAccess());
        } catch (final org.spongepowered.configurate.ConfigurateException e) {
            throw new IllegalStateException("Paper の設定を読めない", e);
        }
    }


// ShifuBootstrap.initializeConfigurations @1.20.2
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
     * {@code GlobalConfiguration.get()} はこれが済むまで null を返す。
     * 読んだあと、PROXY protocol を使う設定なら Paper と同じ行を出す({@link ProxyProtocol#logIfEnabled})。
     */
    public static void initializeConfigurations(final net.minecraft.server.MinecraftServer server) {
        try {
            server.paperConfigurations.initializeGlobalConfiguration(server.registryAccess());
            server.paperConfigurations.initializeWorldDefaultsConfiguration(server.registryAccess());
        } catch (final org.spongepowered.configurate.ConfigurateException e) {
            throw new IllegalStateException("Paper の設定を読めない", e);
        }

        ProxyProtocol.logIfEnabled();
    }

// ShifuBootstrap.registryOps @1.16.1
    /**
     * vanilla の Main が作る RegistryReadOps(オーバーワールドの level.dat を読んだもの)。per-world のネザーとエンドの level.dat を読む ops に使う
     * (hand の {@code PrimaryLevelData.shifuLoadDimensionData})。Main で控える(patches/wire/net-minecraft-server-Main-registryops.rules)。
     * Paper 1.16.1 は Main の同じ式をコメントにし、MinecraftServer.loadWorld で世界ごとに RegistryAccess.builtin() で新しい登録を
     * 作って RegistryReadOps.create を呼び(オーバーワールド、world_nether、world_the_end の 3 回)、その ops でその世界の level.dat を読む。
     * 1.16.1 の create は登録を先に読み込まず、level.dat を読むときに、まだ無い要素をデータパックから読んで
     * ops の登録に足す。Shifu は vanilla の Main がオーバーワールドの level.dat を読んだこの ops(足す先はサーバーの registryHolder)で読み、
     * Paper 1.16.1 のように世界ごとの新しい登録は作らない。
     *
     */
    public static net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> registryOps;

// ShifuBootstrap.registryOps @1.16.2..1.16.4
    /**
     * vanilla の Main が作る RegistryReadOps(データパックの登録を読み込んだもの)。per-world のネザーとエンドの level.dat を読む ops に使う
     * (hand の {@code PrimaryLevelData.shifuLoadDimensionData})。Main で控える(patches/wire/net-minecraft-server-Main-registryops.rules)。
     * Paper は Main の同じ式をコメントにし、MinecraftServer.loadWorld で世界ごとに RegistryReadOps.create を呼んで
     * (オーバーワールド、world_nether、world_the_end の 3 回)、その ops でその世界の level.dat を読む。
     * create はデータパックの登録を registryHolder に読み込み直すので、
     * Shifu は呼び直さず、vanilla の Main が同じ引数で作ったこの 1 つめを使う。
     *
     */
    public static net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> registryOps;

// ShifuBootstrap.registryOps @1.16.5
    /**
     * vanilla の Main が作る RegistryReadOps(データパックの登録を読み込んだもの)。per-world のネザーとエンドの level.dat を読む ops に使う
     * (hand の {@code PrimaryLevelData.shifuLoadDimensionData})。Main で控える(patches/wire/net-minecraft-server-Main-registryops.rules)。
     * Paper 1.16.5 は Main の同じ式をコメントにし、MinecraftServer.loadWorld で RegistryReadOps.create を 1 回呼んで、その ops で
     * オーバーワールドと world_nether、world_the_end の level.dat を読む。create はデータパックの登録を registryHolder に読み込み直すので、
     * Shifu は呼び直さず、vanilla の Main が同じ引数で作ったこの 1 つめを使う。
     *
     * <p>読んだ位置(Paper 1.16.5): Paper-Server HEAD ce62a217e src/main/java/net/minecraft/server/Main.java:189(コメントの中)、
     * Paper-Server HEAD ce62a217e src/main/java/net/minecraft/server/MinecraftServer.java:407-408、497
     */
    public static net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> registryOps;

// ShifuBootstrap.registryOps @1.17
    /**
     * vanilla の Main が作る RegistryReadOps(データパックの登録を読み込んだもの)。per-world のネザーとエンドの level.dat を読む ops に使う
     * (hand の {@code PrimaryLevelData.shifuLoadDimensionData})。Main で控える(patches/wire/net-minecraft-server-Main-registryops.rules)。
     * Paper 1.17 は Main の同じ式をコメントにし、MinecraftServer.loadWorld で RegistryReadOps.createAndLoad を 1 回呼んで、その ops で
     * オーバーワールドと world_nether、world_the_end の level.dat を読む。createAndLoad はデータパックの登録を registryHolder に読み込み直すので、
     * Shifu は呼び直さず、vanilla の Main が同じ引数で作ったこの 1 つめを使う。
     *
     * <p>読んだ位置(Paper 1.17): Paper-Server HEAD ffe6e3ce7 src/main/java/net/minecraft/server/Main.java:201(コメントの中)、
     * Paper-Server HEAD ffe6e3ce7 src/main/java/net/minecraft/server/MinecraftServer.java:458-459、548
     */
    public static net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> registryOps;

// ShifuBootstrap.registryOps @1.17.1
    /**
     * vanilla の Main が作る RegistryReadOps(データパックの登録を読み込んだもの)。per-world のネザーとエンドの level.dat を読む ops に使う
     * (hand の {@code PrimaryLevelData.shifuLoadDimensionData})。Main で控える(patches/wire/net-minecraft-server-Main-registryops.rules)。
     * Paper 1.17.1 は Main の同じ式をコメントにし、MinecraftServer.loadWorld で RegistryReadOps.createAndLoad を 1 回呼んで、その ops で
     * オーバーワールドと world_nether、world_the_end の level.dat を読む。createAndLoad はデータパックの登録を registryHolder に読み込み直すので、
     * Shifu は呼び直さず、vanilla の Main が同じ引数で作ったこの 1 つめを使う。
     *
     * <p>読んだ位置(Paper 1.17.1): Paper-Server HEAD 267054901 src/main/java/net/minecraft/server/Main.java:201(コメントの中)、
     * Paper-Server HEAD 267054901 src/main/java/net/minecraft/server/MinecraftServer.java:527-528、618
     */
    public static net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> registryOps;

// ShifuBootstrap.keepRegistryOps @1.16.1..1.17.1
    public static void keepRegistryOps(final net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> ops) {
        registryOps = ops;
    }


// ShifuBootstrap.forwardPluginLogs @..1.18.2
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



// ShifuBootstrap.forwardPluginLogs @1.19..1.19.4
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

// ShifuBootstrap.exitAfterServerThread @..1.19.4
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

// ShifuBootstrap.initializeConfigurations @1.19..1.19.4
    /**
     * Paper の設定(paper-global.yml と paper-world-defaults.yml)を読む。
     * {@code GlobalConfiguration.get()} はこれが済むまで null を返す。1.19.4 のものは引数を取らない。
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


// ShifuBootstrap.initializeConfigurations @1.20..1.20.1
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
     * {@code GlobalConfiguration.get()} はこれが済むまで null を返す。1.20.1 のものは 1.19.4 と同じく引数を取らない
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

// ShifuBootstrap.initializeConfigurations @1.18.2
    /**
     * Paper の設定({@code paper.yml})を読む。1.18.2 の Paper は
     * {@code PaperConfig} の static フィールドに読み込むので、サーバーごとの持ち物は無い。
     * {@code Level} のコンストラクタが {@code PaperWorldConfig} を作るため、世界を読む前に済ませる。
     * 読んだあと、PROXY protocol を使う設定なら Paper と同じ行を出す({@link ProxyProtocol#logIfEnabled})。
     */
    public static void initializeConfigurations(final MinecraftServer server) {
        com.destroystokyo.paper.PaperConfig.init((File) options.valueOf("paper-settings"));
        com.destroystokyo.paper.PaperConfig.registerCommands();
        ProxyProtocol.logIfEnabled();
    }

// ShifuBootstrap.initializeConfigurations @..1.18.1
    /**
     * Paper の設定({@code paper.yml})を読む。1.18.2 の Paper は
     * {@code PaperConfig} の static フィールドに読み込むので、サーバーごとの持ち物は無い。
     * {@code Level} のコンストラクタが {@code PaperWorldConfig} を作るため、世界を読む前に済ませる。
     */
    public static void initializeConfigurations(final MinecraftServer server) {
        com.destroystokyo.paper.PaperConfig.init((File) options.valueOf("paper-settings"));
        com.destroystokyo.paper.PaperConfig.registerCommands();
    }

// ShifuBootstrap.initializeConfigurations @26.4.1..
    /**
     * 全体の設定とワールドの既定を読む。{@code GlobalConfiguration.get()} がここで入る。
     * ワールドごとの設定は {@code ServerLevel} が自分で作る({@code shifuCreateConfigs})。
     * 読んだあと、PROXY protocol を使う設定なら Paper と同じ警告を出す({@link ProxyProtocol#warnIfEnabled})。
     */
    public static void initializeConfigurations(final MinecraftServer server) {
        try {
            server.paperConfigurations.initializeGlobalConfiguration((net.minecraft.server.dedicated.DedicatedServer) server);
            server.paperConfigurations.initializeWorldDefaultsConfiguration(server.registryAccess());
        } catch (final org.spongepowered.configurate.ConfigurateException e) {
            throw new IllegalStateException("Paper の設定を読めない", e);
        }

        ProxyProtocol.warnIfEnabled();
    }

// ShifuBootstrap.lockReferenceHolders @26.4.1..
    /** {@code BuiltinRegistryBuilder} が登録表の中身を作ったあとに続ける処理。Bukkit の登録表に、中身が揃ったことを伝える。 */
    public static Runnable lockReferenceHolders(final net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> name) {
        return () -> io.papermc.paper.registry.PaperRegistryAccess.instance()
                .lockReferenceHolders(net.minecraft.resources.ResourceKey.createRegistryKey(name.identifier()));
    }

// ShifuBootstrap.registerBukkitEnchantmentsAndEffects @1.19.3..1.19.4
    /**
     * Bukkit の {@code Enchantment} と {@code PotionEffectType} の表を埋める。{@code Bootstrap.bootStrap()} の直後に呼ぶ。
     *
     * <p>1.19.4 の Paper は vanilla の {@code Enchantments.register} / {@code MobEffects.register} の中で
     * 1 つずつ登録する。Shifu はその行を入れていないので、表が空のまま {@code CraftServer} のコンストラクタで締め切られ、
     * {@code Enchantment.getByName} / {@code getByKey} と {@code PotionEffectType.getByName} が null を返していた
     * (ViaVersion の {@code PlayerChangeItemListener} が {@code getEnchantmentLevel(null)} で落ちる)。
     * レジストリの順に回すので、登録の順は Paper と同じ。
     *
     */
    public static void registerBukkitEnchantmentsAndEffects() {
        for (final net.minecraft.world.item.enchantment.Enchantment enchantment : net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.enchantments.CraftEnchantment(enchantment));
        }

        for (final net.minecraft.world.effect.MobEffect effect : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT) {
            org.bukkit.potion.PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.potion.CraftPotionEffectType(effect));
        }
    }

// ShifuBootstrap.registerBukkitEnchantmentsAndEffects @1.20..1.20.1
    /**
     * Bukkit の {@code Enchantment} と {@code PotionEffectType} の表を埋める。{@code Bootstrap.bootStrap()} の直後に呼ぶ。
     *
     * <p>1.20.1 の Paper は 1.19.4 と同じく vanilla の {@code Enchantments.register} / {@code MobEffects.register} の中で
     * 1 つずつ登録する。Shifu はその行を入れていないので、表が空のまま {@code CraftServer} のコンストラクタで締め切られ、
     * {@code Enchantment.getByName} / {@code getByKey} と {@code PotionEffectType.getByName} が null を返す。
     * レジストリの順に回すので、登録の順は Paper と同じ。
     *
     */
    public static void registerBukkitEnchantmentsAndEffects() {
        for (final net.minecraft.world.item.enchantment.Enchantment enchantment : net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.enchantments.CraftEnchantment(enchantment));
        }

        for (final net.minecraft.world.effect.MobEffect effect : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT) {
            org.bukkit.potion.PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.potion.CraftPotionEffectType(effect));
        }
    }

// ShifuBootstrap.registerBukkitEnchantmentsAndEffects @1.20.2
    /**
     * Bukkit の {@code Enchantment} と {@code PotionEffectType} の表を埋める。{@code Bootstrap.bootStrap()} の直後に呼ぶ。
     *
     * <p>1.20.2 の Paper は 1.19.4 と同じく vanilla の {@code Enchantments.register} / {@code MobEffects.register} の中で
     * 1 つずつ登録する(1.20.3 からはレジストリで引くので登録しない)。Shifu はその行を入れていないので、
     * 表が空のまま {@code CraftServer} のコンストラクタで締め切られ、{@code Enchantment.getByName} / {@code getByKey} と
     * {@code PotionEffectType.getByName} が null を返す。レジストリの順に回すので、登録の順は Paper と同じ。
     *
     */
    public static void registerBukkitEnchantmentsAndEffects() {
        for (final net.minecraft.world.item.enchantment.Enchantment enchantment : net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.enchantments.CraftEnchantment(enchantment));
        }

        for (final net.minecraft.world.effect.MobEffect effect : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT) {
            org.bukkit.potion.PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.potion.CraftPotionEffectType(effect));
        }
    }

// ShifuBootstrap.registerBukkitEnchantmentsAndEffects @..1.18.2
    /**
     * Bukkit の {@code Enchantment} と {@code PotionEffectType} の表を埋める。{@code Bootstrap.bootStrap()} の直後に呼ぶ。
     *
     * <p>1.18.2 の Paper は vanilla の {@code Enchantments} / {@code MobEffects} の static ブロックで
     * レジストリを回して登録する。Shifu はそのブロックを入れていないので、表が空のまま {@code CraftServer} の
     * コンストラクタで締め切られ、{@code Enchantment.getByName} / {@code getByKey} と {@code PotionEffectType.getByName} が
     * null を返していた。レジストリの順に回すので、登録の順は Paper と同じ。
     *
     */
    public static void registerBukkitEnchantmentsAndEffects() {
        for (final net.minecraft.world.item.enchantment.Enchantment enchantment : net.minecraft.core.Registry.ENCHANTMENT) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.enchantments.CraftEnchantment(enchantment));
        }

        for (final net.minecraft.world.effect.MobEffect effect : net.minecraft.core.Registry.MOB_EFFECT) {
            org.bukkit.potion.PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.potion.CraftPotionEffectType(effect));
        }
    }

// ShifuBootstrap.registerBukkitEnchantmentsAndEffects @1.19..1.19.2
    /**
     * Bukkit の {@code Enchantment} と {@code PotionEffectType} の表を埋める。{@code Bootstrap.bootStrap()} の直後に呼ぶ。
     *
     * <p>1.19.4 の Paper は vanilla の {@code Enchantments.register} / {@code MobEffects.register} の中で
     * 1 つずつ登録する。Shifu はその行を入れていないので、表が空のまま {@code CraftServer} のコンストラクタで締め切られ、
     * {@code Enchantment.getByName} / {@code getByKey} と {@code PotionEffectType.getByName} が null を返していた
     * (ViaVersion の {@code PlayerChangeItemListener} が {@code getEnchantmentLevel(null)} で落ちる)。
     * レジストリの順に回すので、登録の順は Paper と同じ。
     *
     */
    public static void registerBukkitEnchantmentsAndEffects() {
        for (final net.minecraft.world.item.enchantment.Enchantment enchantment : net.minecraft.core.Registry.ENCHANTMENT) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.enchantments.CraftEnchantment(enchantment));
        }

        for (final net.minecraft.world.effect.MobEffect effect : net.minecraft.core.Registry.MOB_EFFECT) {
            org.bukkit.potion.PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.potion.CraftPotionEffectType(effect));
        }
    }

// ShifuBootstrap.lootTableToKey @1.20..1.20.1
    /**
     * {@code LootDataManager.lootTableToKey}。読み込んだ戦利品表からキーを引く逆引きの表。
     * Paper は {@code LootDataManager.apply} の終わりにラムダで作る。vanilla のメソッドに
     * ラムダを足すと合成メソッドの番号がずれるので、ここで作って代入だけを差し込む。
     *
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

// ShifuBootstrap.forwardPluginLogs @1.20..1.21.1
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

// ShifuBootstrap.forwardPluginLogs @1.21.3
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

// ShifuBootstrap.forwardPluginLogs @1.21.4..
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

// ShifuBootstrap.exitAfterServerThread @1.20..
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

// ShifuBootstrap.startWatchdog @..26.3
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

// ShifuBootstrap.startWatchdog @26.4.1..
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

        final io.papermc.paper.configuration.GlobalConfiguration.Watchdog config = io.papermc.paper.configuration.GlobalConfiguration.get().watchdog;
        org.spigotmc.WatchdogThread.doStart(config.timeoutSeconds, config.restartOnCrash);
        watchdog = true;
    }

// ShifuBootstrap.worldUuid @1.19..1.20.1
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>サーバーの storageSource の世界(オーバーワールド、ネザー、ジ・エンド、データパックの次元)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1} など)の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} を使う。前は次元のフォルダ({@code <名前>/dimensions/<名前空間>/<キー>})の {@code uid.dat} を使っていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに前の置き場の
     * {@code uid.dat} を世界のフォルダへ移すので、UUID は前と変わらない(CreatedWorldLayout)。
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelDirectory.path().toFile());
        }

        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension).toFile());
    }

// ShifuBootstrap.worldUuid @1.18..1.18.2
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>サーバーの storageSource の世界(オーバーワールド、ネザー、ジ・エンド、データパックの次元)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1} など)の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} を使う。前は次元のフォルダ({@code <名前>/dimensions/<名前空間>/<キー>})の {@code uid.dat} を使っていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに前の置き場の
     * {@code uid.dat} を世界のフォルダへ移すので、UUID は前と変わらない(CreatedWorldLayout)。
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelPath.toFile());
        }

        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension).toFile());
    }

// ShifuBootstrap.worldUuid @1.16.1..1.16.5
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>サーバーの storageSource の世界(オーバーワールド、ネザー、ジ・エンド、データパックの次元)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1} など)の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} を使う。前は次元のフォルダ({@code <名前>/dimensions/<名前空間>/<キー>})の {@code uid.dat} を使っていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに前の置き場の
     * {@code uid.dat} を世界のフォルダへ移すので、UUID は前と変わらない(CreatedWorldLayout)。
     * Paper に CraftWorldInfo は無く、uid.dat は ServerLevel のコンストラクタだけが読む。
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelPath.toFile());
        }

        // getDimensionPath は File を返す
        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension));
    }

// ShifuBootstrap.worldUuid @1.17
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>サーバーの storageSource の世界(オーバーワールド、ネザー、ジ・エンド、データパックの次元)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1} など)の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} を使う。前は次元のフォルダ({@code <名前>/dimensions/<名前空間>/<キー>})の {@code uid.dat} を使っていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに前の置き場の
     * {@code uid.dat} を世界のフォルダへ移すので、UUID は前と変わらない(CreatedWorldLayout)。
     * 1.17 の Paper に CraftWorldInfo は無く、uid.dat は ServerLevel のコンストラクタだけが読む。
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelPath.toFile());
        }

        // 1.17 の getDimensionPath は File を返す
        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension));
    }

// ShifuBootstrap.worldUuid @1.17.1
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>サーバーの storageSource の世界(オーバーワールド、ネザー、ジ・エンド、データパックの次元)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1} など)の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} を使う。前は次元のフォルダ({@code <名前>/dimensions/<名前空間>/<キー>})の {@code uid.dat} を使っていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに前の置き場の
     * {@code uid.dat} を世界のフォルダへ移すので、UUID は前と変わらない(CreatedWorldLayout)。
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelPath.toFile());
        }

        // 1.17.1 の getDimensionPath は File を返す
        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension));
    }

// ShifuBootstrap.nameCreatedWorld @1.16.1..1.20.1
    /**
     * createWorld の世界の名前。{@code ServerLevel.bukkitName} は vanilla の次元の名前から作るので、CraftServer.createWorld の
     * worlds.containsKey(名前) に当たらない。Paper の世界の名前はフォルダの名前。オーバーワールドの LevelStorageAccess でなければ
     * createWorld が作ったものなので、フォルダの名前にする。
     */
    public static void nameCreatedWorld(final net.minecraft.server.level.ServerLevel level,
                                        final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess session) {
        if (session != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            level.bukkitName = session.getLevelId();
        }
    }

// ShifuBootstrap.worldLoader @1.19.3..26.1.2
    /** CraftServer.createWorld が読む(Paper の MinecraftServer.worldLoader)。Main の WorldLoader.load の中で入れる。 */
    public static net.minecraft.server.WorldLoader.DataLoadContext worldLoader;

// ShifuBootstrap.keepWorldLoader @1.19.3..26.1.2
    public static void keepWorldLoader(final net.minecraft.server.WorldLoader.DataLoadContext context) {
        worldLoader = context;
    }

// ShifuBootstrap.orderStartupWorlds @26.1.1..
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、スポーン決め(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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

// ShifuBootstrap.worldUuid @1.20.2..1.21.1
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>サーバーの storageSource の世界(オーバーワールド、ネザー、ジ・エンド、データパックの次元)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1} など)の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(サーバーの storageSource でない LevelStorageAccess)は、Paper と同じく世界のフォルダの
     * {@code uid.dat} を使う。前は次元のフォルダ({@code <名前>/dimensions/<名前空間>/<キー>})の {@code uid.dat} を使っていたので、
     * Paper で作った世界を置くと Paper と違う UUID になっていた。前の置き場から移した世界は、移すときに前の置き場の
     * {@code uid.dat} を世界のフォルダへ移すので、UUID は前と変わらない(CreatedWorldLayout)。
     */
    public static java.util.UUID worldUuid(final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
                                           final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        if (access != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.levelDirectory.path().toFile());
        }

        return org.bukkit.craftbukkit.util.WorldUUID.getUUID(access.getDimensionPath(dimension).toFile());
    }

// ShifuBootstrap.worldUuid @..1.15.2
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

// ShifuBootstrap.nameCreatedWorld @1.20.2..1.21.11
    /**
     * createWorld の世界の名前。{@code ServerLevel.bukkitName} は vanilla の次元の名前から作るので、CraftServer.createWorld の
     * worlds.containsKey(名前) に当たらない。Paper の世界の名前はフォルダの名前。オーバーワールドの LevelStorageAccess でなければ
     * createWorld が作ったものなので、フォルダの名前にする。
     */
    public static void nameCreatedWorld(final net.minecraft.server.level.ServerLevel level,
                                        final net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess session) {
        if (session != net.minecraft.server.MinecraftServer.getServer().storageSource) {
            level.bukkitName = session.getLevelId();
        }
    }

// ShifuBootstrap.orderStartupWorlds @1.21.11
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、スポーン決め(hand の MinecraftServer.shifuInitOwnDataSpawn)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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
                server.shifuInitOwnDataSpawn(level);
            } else {
                ShifuEvents.worldInit(level);
            }
        }

        if (hide) {
            craft.shifuOrderWorlds(order);
        }
    }

// ShifuBootstrap.orderStartupWorlds @1.21.9..1.21.10
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、スポーン決め(hand の MinecraftServer.shifuInitOwnDataSpawn)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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
                server.shifuInitOwnDataSpawn(level);
            } else {
                ShifuEvents.worldInit(level);
            }
        }

        if (hide) {
            craft.shifuOrderWorlds(order);
        }
    }

// ShifuBootstrap.orderStartupWorlds @1.19.3..1.19.4,1.20.1..1.20.2
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置: work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:158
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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

// ShifuBootstrap.orderStartupWorlds @1.20
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置(Paper 1.20): work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:159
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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

// ShifuBootstrap.orderStartupWorlds @1.20.4
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置(Paper 1.20.4): work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:165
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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

// ShifuBootstrap.orderStartupWorlds @1.20.5..1.20.6
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置: work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:167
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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

// ShifuBootstrap.orderStartupWorlds @1.21..1.21.3
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置: work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:168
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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

// ShifuBootstrap.orderStartupWorlds @1.21.4..1.21.8
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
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

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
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

// ShifuBootstrap.bukkitDataPack @1.21.9..26.1.2
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、vanilla はこのフォルダをパック {@code file/bukkit} として読む。
     * ただし 1.21 から vanilla は進捗を {@code data/<名前空間>/advancement/} から読み、loadAdvancement は {@code advancements/} に
     * 書くので、プラグインが書いた進捗は次の起動でも読まれない(Paper も同じ)。Shifu は vanilla の世界にパックを足さないよう
     * 起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにそのバージョンの pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     */
    public static void bukkitDataPack(final File folder) {
        final File mcMeta = new File(folder, "pack.mcmeta");

        if (mcMeta.exists()) {
            return;
        }

        final int major = net.minecraft.SharedConstants.getCurrentVersion().packVersion(net.minecraft.server.packs.PackType.SERVER_DATA).major();
        final int minor = net.minecraft.SharedConstants.getCurrentVersion().packVersion(net.minecraft.server.packs.PackType.SERVER_DATA).minor();
        final String text = "{\n"
                + "    \"pack\": {\n"
                + "        \"description\": \"Data pack for resources provided by Bukkit plugins\",\n"
                + "        \"min_format\": [" + major + ", " + minor + "],\n"
                + "        \"max_format\": [" + major + ", " + minor + "]\n"
                + "    }\n"
                + "}\n";

        try {
            folder.mkdirs();
            java.nio.file.Files.write(mcMeta.toPath(), text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (final java.io.IOException ex) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Could not initialize Bukkit datapack " + mcMeta, ex);
        }
    }

// ShifuBootstrap.bukkitDataPack @1.21.6..1.21.8
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、vanilla はこのフォルダをパック {@code file/bukkit} として読む。
     * ただし 1.21 から vanilla は進捗を {@code data/<名前空間>/advancement/} から読み、loadAdvancement は {@code advancements/} に
     * 書くので、プラグインが書いた進捗は次の起動でも読まれない(Paper も同じ)。Shifu は vanilla の世界にパックを足さないよう
     * 起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにそのバージョンの pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     */
    public static void bukkitDataPack(final File folder) {
        final File mcMeta = new File(folder, "pack.mcmeta");

        if (mcMeta.exists()) {
            return;
        }

        final String text = "{\n"
                + "    \"pack\": {\n"
                + "        \"description\": \"Data pack for resources provided by Bukkit plugins\",\n"
                + "        \"pack_format\": " + net.minecraft.SharedConstants.getCurrentVersion().packVersion(net.minecraft.server.packs.PackType.SERVER_DATA) + "\n"
                + "    }\n"
                + "}\n";

        try {
            folder.mkdirs();
            java.nio.file.Files.write(mcMeta.toPath(), text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (final java.io.IOException ex) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Could not initialize Bukkit datapack " + mcMeta, ex);
        }
    }

// ShifuBootstrap.bukkitDataPack @1.19.4..1.20.6
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにそのバージョンの pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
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

// ShifuBootstrap.bukkitDataPack @1.21..1.21.5
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、vanilla はこのフォルダをパック {@code file/bukkit} として読む。
     * ただし 1.21 から vanilla は進捗を {@code data/<名前空間>/advancement/} から読み、loadAdvancement は {@code advancements/} に
     * 書くので、プラグインが書いた進捗は次の起動でも読まれない(Paper も同じ)。Shifu は vanilla の世界にパックを足さないよう
     * 起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにそのバージョンの pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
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

// ShifuBootstrap.bukkitDataPack @1.19.3
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにそのバージョンの pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     */
    public static void bukkitDataPack(final File folder) {
        final File mcMeta = new File(folder, "pack.mcmeta");

        if (mcMeta.exists()) {
            return;
        }

        final String text = "{\n"
                + "    \"pack\": {\n"
                + "        \"description\": \"Data pack for resources provided by Bukkit plugins\",\n"
                + "        \"pack_format\": " + net.minecraft.SharedConstants.getCurrentVersion().getPackVersion(com.mojang.bridge.game.PackType.DATA) + "\n"
                + "    }\n"
                + "}\n";

        try {
            folder.mkdirs();
            java.nio.file.Files.write(mcMeta.toPath(), text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (final java.io.IOException ex) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Could not initialize Bukkit datapack " + mcMeta, ex);
        }
    }

// ShifuBootstrap.registryOps @1.18.2..1.19.2
    /**
     * MinecraftServer.registryreadops(CraftBukkit が足したフィールド)に入れる値。CraftServer.createWorld が getDataTag に渡す。
     * Paper は Main の WorldStem.load に渡す関数の中で作った RegistryOps を控えてコンストラクタに渡す。vanilla の Main の
     * 同じ式の値をそこで控え、MinecraftServer のコンストラクタでフィールドに移す(どちらも patches/wire)。
     *
     */
    public static com.mojang.serialization.DynamicOps<net.minecraft.nbt.Tag> registryOps;

// ShifuBootstrap.registryOps @1.18..1.18.1
    /**
     * MinecraftServer.registryreadops(CraftBukkit が足したフィールド)に入れる値。CraftServer.createWorld が getDataTag に渡す。
     * vanilla の Main が作る RegistryReadOps を Main で控え、MinecraftServer のコンストラクタでフィールドに移す(どちらも patches/wire)。
     * Paper はコンストラクタで RegistryReadOps.createAndLoad をもう 1 回呼んで作るが、createAndLoad はデータパックの登録を
     * 読み込み直すので、呼ばずに Main の 1 つめ(同じ引数)を使う。
     *
     */
    public static net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> registryOps;

// ShifuBootstrap.keepRegistryOps @1.18.2..1.19.2
    public static void keepRegistryOps(final com.mojang.serialization.DynamicOps<net.minecraft.nbt.Tag> ops) {
        registryOps = ops;
    }

// ShifuBootstrap.keepRegistryOps @1.18..1.18.1
    public static void keepRegistryOps(final net.minecraft.resources.RegistryReadOps<net.minecraft.nbt.Tag> ops) {
        registryOps = ops;
    }

// ShifuBootstrap.orderStartupWorlds @1.18.2
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置(Paper 1.18.2): work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:193
     */
    public static void orderStartupWorlds(final net.minecraft.server.MinecraftServer server,
                                          final net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> stems) {
        final java.util.List<org.bukkit.World> order = new java.util.ArrayList<>();

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.server.level.ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.Registry.DIMENSION_REGISTRY, stems.getResourceKey(stem).orElseThrow().location()));

            if (level != null) {
                order.add(level.getWorld());
            }
        }

        ((org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer()).shifuOrderWorlds(order);

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
        final boolean hide = ShifuEvents.listening(org.bukkit.event.world.WorldInitEvent.getHandlerList());
        final org.bukkit.craftbukkit.CraftServer craft = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();

        if (hide) {
            final java.util.List<org.bukkit.World> hidden = new java.util.ArrayList<>(order);
            hidden.remove(server.overworld().getWorld());
            craft.shifuHideWorlds(hidden);
        }

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.Registry.DIMENSION_REGISTRY, stems.getResourceKey(stem).orElseThrow().location());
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

// ShifuBootstrap.orderStartupWorlds @1.19
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置(Paper 1.19): work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:194
     */
    public static void orderStartupWorlds(final net.minecraft.server.MinecraftServer server,
                                          final net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> stems) {
        final java.util.List<org.bukkit.World> order = new java.util.ArrayList<>();

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.server.level.ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.Registry.DIMENSION_REGISTRY, stems.getResourceKey(stem).orElseThrow().location()));

            if (level != null) {
                order.add(level.getWorld());
            }
        }

        ((org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer()).shifuOrderWorlds(order);

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
        final boolean hide = ShifuEvents.listening(org.bukkit.event.world.WorldInitEvent.getHandlerList());
        final org.bukkit.craftbukkit.CraftServer craft = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();

        if (hide) {
            final java.util.List<org.bukkit.World> hidden = new java.util.ArrayList<>(order);
            hidden.remove(server.overworld().getWorld());
            craft.shifuHideWorlds(hidden);
        }

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.Registry.DIMENSION_REGISTRY, stems.getResourceKey(stem).orElseThrow().location());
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

// ShifuBootstrap.orderStartupWorlds @1.19.1..1.19.2
    /**
     * 起動時の世界の Bukkit の並び({@code Bukkit.getWorlds()})を LEVEL_STEM の登録の順にする。
     *
     * <p>vanilla の {@code MinecraftServer.createLevels} はオーバーワールドを作ったあと LEVEL_STEM の {@code entrySet()} を回して
     * 残りの世界を作る。{@code MappedRegistry} の {@code byKey} は HashMap で {@code ResourceKey} は hashCode を持たないので、
     * ネザーとエンドの作られる順が起動ごとに変わる。{@code CraftServer.worlds} は ServerLevel のコンストラクタの末尾の
     * {@code addWorld}(patches/wire)で入るので、作られた順に並ぶ。Paper は LEVEL_STEM を登録の順に回して世界を作る。
     * vanilla が世界を作る順と tick の順は変えず、{@code createLevels} から戻ったところ(patches/wire)で
     * CraftServer の並びだけを変える。{@code createWorld} の世界はこのあとに作られ、{@code addWorld} で後ろに付く。
     *
     * <p>読んだ位置: work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:197
     */
    public static void orderStartupWorlds(final net.minecraft.server.MinecraftServer server,
                                          final net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> stems) {
        final java.util.List<org.bukkit.World> order = new java.util.ArrayList<>();

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.server.level.ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.Registry.DIMENSION_REGISTRY, stems.getResourceKey(stem).orElseThrow().location()));

            if (level != null) {
                order.add(level.getWorld());
            }
        }

        ((org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer()).shifuOrderWorlds(order);

        // 起動時のネザーとエンド(とデータパックの次元)の WorldInitEvent を、LEVEL_STEM の登録の順に出す。
        // vanilla の createLevels は作る順が決まらないので、作った所では出さない(オーバーワールドだけは作った所で出す。
        // patches/events/generated/net-minecraft-server-MinecraftServer-worldinit.rules)。per-world のネザーとエンドは、
        // スポーンを探す前に出すため、初期化(hand の MinecraftServer.shifuInitOwnDataLevel)ごとここで行う。
        // Paper は LEVEL_STEM を登録の順に回し、世界を作るたびに initWorld で出す。
        // Paper は世界を作るたびに出すので、ネザーの WorldInitEvent の時点でジ・エンドはまだ無い。登録があるときだけ、
        // 出すあいだ、まだ出していない世界を getWorld と getWorlds() から外し、出す直前に戻す
        // (CraftServer.shifuHideWorlds、patches/adapter/org-bukkit-craftbukkit-CraftServer-worldorder.rules)。
        final boolean hide = ShifuEvents.listening(org.bukkit.event.world.WorldInitEvent.getHandlerList());
        final org.bukkit.craftbukkit.CraftServer craft = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();

        if (hide) {
            final java.util.List<org.bukkit.World> hidden = new java.util.ArrayList<>(order);
            hidden.remove(server.overworld().getWorld());
            craft.shifuHideWorlds(hidden);
        }

        for (final net.minecraft.world.level.dimension.LevelStem stem : stems) {
            final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.Registry.DIMENSION_REGISTRY, stems.getResourceKey(stem).orElseThrow().location());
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

// ShifuBootstrap.bukkitDataPack @1.16.1..1.19.2
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにそのバージョンの pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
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

// ShifuBootstrap.registerLegacyData @..1.15.1
    /**
     * Paper が {@code Bootstrap.bootStrap} の中で読み替えの表に足す行(CraftBukkit の「easier than fixing the decompile」)。
     * CraftLegacy はこの表を読み、看板が vanilla の minecraft:sign のままだと AIR になって「No state for rotation」で落ちる。
     * Bootstrap は vanilla のままなので、ここで足す。
     *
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

// ShifuBootstrap.worldUuid @1.14.1
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は次元のフォルダの {@code uid.dat} を使っていたので、environment が NETHER と THE_END の世界は
     * {@code <名前>/DIM-1/uid.dat}、{@code <名前>/DIM1/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた。
     * 次元のフォルダに前の {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。NORMAL の世界は次元のフォルダが世界のフォルダなので、前と変わらない。
     * 次元のフォルダは、コンストラクタに渡された次元の型(createWorld が名前で登録した型)で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.14.1): Paper-Server HEAD 603035ab5 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、314-316、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:703-705、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:982、999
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
        }

        return worldUuid(root);
    }

// ShifuBootstrap.worldUuid @1.14.2
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は次元のフォルダの {@code uid.dat} を使っていたので、environment が NETHER と THE_END の世界は
     * {@code <名前>/DIM-1/uid.dat}、{@code <名前>/DIM1/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた。
     * 次元のフォルダに前の {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。NORMAL の世界は次元のフォルダが世界のフォルダなので、前と変わらない。
     * 次元のフォルダは、コンストラクタに渡された次元の型(createWorld が名前で登録した型)で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.14.2): Paper-Server HEAD 85437d8ee src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、314-316、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:719-721、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:982、999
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
        }

        return worldUuid(root);
    }

// ShifuBootstrap.worldUuid @1.14.3
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は次元のフォルダの {@code uid.dat} を使っていたので、environment が NETHER と THE_END の世界は
     * {@code <名前>/DIM-1/uid.dat}、{@code <名前>/DIM1/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた。
     * 次元のフォルダに前の {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。NORMAL の世界は次元のフォルダが世界のフォルダなので、前と変わらない。
     * 次元のフォルダは、コンストラクタに渡された次元の型(createWorld が名前で登録した型)で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.14.3): Paper-Server HEAD aebb49a09 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、314-316、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:827-829、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:987、1004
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
        }

        return worldUuid(root);
    }

// ShifuBootstrap.worldUuid @1.14.4
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は次元のフォルダの {@code uid.dat} を使っていたので、environment が NETHER と THE_END の世界は
     * {@code <名前>/DIM-1/uid.dat}、{@code <名前>/DIM1/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた。
     * 次元のフォルダに前の {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。NORMAL の世界は次元のフォルダが世界のフォルダなので、前と変わらない。
     * 次元のフォルダは、コンストラクタに渡された次元の型(createWorld が名前で登録した型)で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.14.4): Paper-Server HEAD 6953e0031 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、314-316、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:851-853、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:987、1004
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
        }

        return worldUuid(root);
    }

// ShifuBootstrap.worldUuid @1.15
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は次元のフォルダの {@code uid.dat} を使っていたので、environment が NETHER と THE_END の世界は
     * {@code <名前>/DIM-1/uid.dat}、{@code <名前>/DIM1/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた。
     * 次元のフォルダに前の {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。NORMAL の世界は次元のフォルダが世界のフォルダなので、前と変わらない。
     * 次元のフォルダは、コンストラクタに渡された次元の型(createWorld が名前で登録した型)で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.15): Paper-Server HEAD a6b110ba0 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:44、262-264、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:865-867、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:988、1005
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
        }

        return worldUuid(root);
    }

// ShifuBootstrap.worldUuid @1.15.1
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は次元のフォルダの {@code uid.dat} を使っていたので、environment が NETHER と THE_END の世界は
     * {@code <名前>/DIM-1/uid.dat}、{@code <名前>/DIM1/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた。
     * 次元のフォルダに前の {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。NORMAL の世界は次元のフォルダが世界のフォルダなので、前と変わらない。
     * 次元のフォルダは、コンストラクタに渡された次元の型(createWorld が名前で登録した型)で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.15.1): Paper-Server HEAD 90de801e5 src/main/java/net/minecraft/world/level/storage/LevelStorage.java:44、262-264、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:866-868、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:988、1005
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
        }

        return worldUuid(root);
    }

// ShifuBootstrap.worldUuid @1.15.2
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前は次元のフォルダの {@code uid.dat} を使っていたので、environment が NETHER と THE_END の世界は
     * {@code <名前>/DIM-1/uid.dat}、{@code <名前>/DIM1/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた。
     * 次元のフォルダに前の {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。NORMAL の世界は次元のフォルダが世界のフォルダなので、前と変わらない。
     * 次元のフォルダは、コンストラクタに渡された次元の型(createWorld が名前で登録した型)で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.15.2): Paper-Server HEAD 4409c673f src/main/java/net/minecraft/world/level/storage/LevelStorage.java:44、262-264、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:891-893、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:1047、1064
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
        }

        return worldUuid(root);
    }

// ShifuBootstrap.worldUuid @..1.14
    /**
     * Bukkit から見た世界の UUID({@code CraftWorld.getUID()})。ServerLevel のコンストラクタの終わりで入れる
     * (patches/wire/net-minecraft-server-level-ServerLevel.rules)。
     *
     * <p>オーバーワールドの LevelStorage の世界(オーバーワールド、ネザー、エンド。per-world のネザーとエンドも)は、次元のフォルダ
     * (オーバーワールドは世界の直下、ほかは {@code DIM-1}、{@code DIM1})の {@code uid.dat} を使う。CraftServer.addWorld は
     * UUID の同じ世界を重複として弾くので、次元ごとに違う必要がある。
     *
     * <p>createWorld の世界(オーバーワールドと違う LevelStorage)は、Paper と同じく世界のフォルダ({@code LevelStorage.getFolder()})の
     * {@code uid.dat} を使う。前はコンストラクタに渡された次元の型のフォルダの {@code uid.dat} を使っていた。1.14 の CraftServer.createWorld は
     * 次元の型を {@code new DimensionType(dimension, name, name, …)} で作り、vanilla の DimensionType は 3 つ目の引数をフォルダにするので、
     * environment に関わらず {@code <名前>/<名前>/uid.dat} を読み書きし、Paper で作った世界を置くと Paper と違う UUID になっていた
     * (run-dist-check の smoke_extra/smoke_extra/uid.dat と smoke_nether/smoke_nether/uid.dat)。
     * 前のフォルダに {@code uid.dat} があれば、読む前に世界のフォルダへ移し(あれば置き換える)、World.getUID() を前と同じにする。
     * 移したあとで前のフォルダが空なら消す。このフォルダは前の配線が worldUuid(File) で uid.dat を書くときに作ったもので、
     * Paper の世界には無い(Paper 1.14 の試しのサーバーの smoke_extra と smoke_nether)。中身があれば File.delete は消さない。
     * 移せなければ WARN を出し、前の {@code uid.dat} を読む。
     * 前のフォルダは、コンストラクタに渡された次元の型で決める。
     * オーバーワールドはコンストラクタの中ではまだ levels に無いので、オーバーワールドが見つからなければオーバーワールドの LevelStorage の世界として扱う
     * (nameCreatedWorld と同じ見分け方)。
     *
     * <p>読んだ位置(Paper 1.14): Paper-Server HEAD 0a81a414b src/main/java/net/minecraft/world/level/storage/LevelStorage.java:96、314-316、
     * src/main/java/org/bukkit/craftbukkit/CraftWorld.java:708-710、
     * src/main/java/org/bukkit/craftbukkit/CraftServer.java:982、1000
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

// ShifuBootstrap.nameCreatedWorld @..1.15.2
    /**
     * createWorld の世界の名前。{@code ServerLevel.bukkitName} は vanilla の次元の名前から作るので、CraftServer.createWorld の
     * worlds.containsKey(名前) に当たらない。Paper の世界の名前は世界ごとの LevelData の名前。オーバーワールドの LevelStorage でなければ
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

// ShifuBootstrap.bukkitDataPack @1.14.4..1.15.2
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびにこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。Paper と違い、在るときは書き直さない(Paper は起動のたびにそのバージョンの pack_format で書き直す)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     * <p>folder(フィールド MinecraftServer.bukkitDataPackFolder)は loadDataPacks で入る。それより前に走るプラグインの onLoad と、
     * load: STARTUP のプラグインの onEnable から呼ばれたときは null で、何もしない。CraftMagicNumbers はそのまま、サーバーの
     * フォルダの直下の data/ に進捗の JSON を書く。Paper もこのときはフィールドが null で同じ所に書き、パックは作らない(作るのは loadDataPacks)。
     *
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

// ShifuBootstrap.bukkitDataPack @..1.14.3
    /**
     * {@code world/datapacks/bukkit/pack.mcmeta} が無ければ作る。プラグインが {@code UnsafeValues.loadAdvancement} で
     * 進捗を保存するとき(CraftMagicNumbers、patches/adapter の CraftMagicNumbers-bukkitpack)に呼ぶ。
     *
     * <p>Paper は起動のたびに、無ければこのフォルダと pack.mcmeta を作るので、プラグインが書いた進捗は次の起動で vanilla がパック
     * {@code file/bukkit} として読む。Shifu は vanilla の世界にパックを足さないよう起動では作らず、初めて書くときに作る。
     * 中身は Paper と同じ文字列。在るときは書き直さない。このバージョンの Paper も無いときだけ書く(起動のたびに書き直すのは 1.14.4 から)。
     * 書けなかったときは Paper の loadAdvancement と同じく記録に残して続ける(Paper の起動時は例外で止まる)。
     *
     * <p>folder(フィールド MinecraftServer.bukkitDataPackFolder)は loadDataPacks で入る。それより前に走るプラグインの onLoad と、
     * load: STARTUP のプラグインの onEnable から呼ばれたときは null で、何もしない。CraftMagicNumbers はそのまま、サーバーの
     * フォルダの直下の data/ に進捗の JSON を書く。Paper もこのときはフィールドが null で同じ所に書き、パックは作らない(作るのは loadDataPacks)。
     *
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
