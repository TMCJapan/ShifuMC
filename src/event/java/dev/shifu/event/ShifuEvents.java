// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

// @1.16.5..
import io.papermc.paper.adventure.PaperAdventure;
// @end
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
// @1.21.3..
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
// @1.19.4..1.21.1
import net.minecraft.world.entity.RelativeMovement;
// @end
import net.minecraft.world.entity.item.ItemEntity;
// @1.21.3..
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.portal.TeleportTransition;
// @end
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.event.CraftEventFactory;
// @..1.21.1
import org.bukkit.craftbukkit.inventory.CraftItemStack;
// @1.19.4..
import org.bukkit.craftbukkit.util.CraftLocation;
// @end
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

// dev.shifu.event.ShifuEvents @..1.15.2,1.16.5..1.18.2,1.19.1..
/**
 * Bukkit のイベントを vanilla の処理から発火する。
 *
 * <p><b>条件:</b> そのイベントに登録が無ければ発火しない。発火しないとき、
 * 実行されるバイトコードは vanilla と同一になる。プラグインを入れていないサーバーが
 * vanilla と一致するのはこのため。判定は
 * {@link HandlerList#getRegisteredListeners()} の長さを見るだけで、
 * イベントの生成もしない。
 *
 * <p><b>返り値は「vanilla の処理を続けてよいか」。</b> 取り消されたら false。
 * Bukkit の {@link org.bukkit.event.Event#callEvent()} と同じ向きにしてある。
 * 呼ぶ側は 2 つの形のどちらかで使う。
 *
 * <pre>
 * // 途中で抜ける形
 * if (!ShifuEvents.blockBreak(this.player, pos)) {
 *     return false;
 * }
 *
 * // vanilla の行を囲む形。行そのものは 1 文字も変えない
 * if (ShifuEvents.playerJoin(player, component)) {
 * this.broadcastSystemMessage(component.withStyle(ChatFormatting.YELLOW), false);
 * }
 * </pre>
 *
 * <p>取り消しが結果の状態を必要とするイベント(ブロック設置など)は、
 * vanilla の処理を先に済ませてから発火し、取り消されたときだけ戻す。
 * 成功する経路を vanilla のままにするため。Paper のブロックキャプチャは使わない。
 * あれは更新順そのものを変える。
 *
 * <p>プレイヤーの移動・テレポート・チャット・インベントリ操作・死亡・
 * リスポーンは、Paper が vanilla のメソッドを作り変えて発火しているもの。
 * ここでは vanilla の行をそのままにして、前後に差し込む形で
 * 同じ位置に発火する。
 *
 * <p>参照した API の位置(Paper 26.2):
 * <ul>
 *   <li>{@code paper-api org/bukkit/event/HandlerList.java:203} getRegisteredListeners</li>
 *   <li>{@code paper-api org/bukkit/event/Event.java:44} callEvent</li>
 *   <li>{@code paper-api org/bukkit/event/block/BlockBreakEvent.java:38} コンストラクタ</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerJoinEvent.java:24,41} コンストラクタと joinMessage</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerQuitEvent.java:37,53} コンストラクタと quitMessage</li>
 *   <li>{@code paper-server org/bukkit/craftbukkit/block/CraftBlock.java:78} at</li>
 *   <li>{@code paper-server io/papermc/paper/adventure/PaperAdventure.java:174,200} 相互変換</li>
 *   <li>{@code paper-server net/minecraft/server/players/PlayerList.java:721} broadcastSystemMessage</li>
 *   <li>{@code paper-server net/minecraft/server/level/ServerLevel.java:1303} getServer</li>
 * </ul>
 */
// dev.shifu.event.ShifuEvents @1.16.1..1.16.4
/**
 * Bukkit のイベントを vanilla の処理から発火する。
 *
 * <p><b>条件:</b> そのイベントに登録が無ければ発火しない。発火しないとき、
 * 実行されるバイトコードは vanilla と同一になる。プラグインを入れていないサーバーが
 * vanilla と一致するのはこのため。判定は
 * {@link HandlerList#getRegisteredListeners()} の長さを見るだけで、
 * イベントの生成もしない。
 *
 * <p><b>返り値は「vanilla の処理を続けてよいか」。</b> 取り消されたら false。
 * Bukkit の {@link org.bukkit.event.Event#callEvent()} と同じ向きにしてある。
 * 呼ぶ側は 2 つの形のどちらかで使う。
 *
 * <pre>
 * // 途中で抜ける形
 * if (!ShifuEvents.blockBreak(this.player, pos)) {
 *     return false;
 * }
 *
 * // vanilla の行を囲む形。行そのものは 1 文字も変えない
 * if (ShifuEvents.playerJoin(player, component)) {
 * this.broadcastSystemMessage(component.withStyle(ChatFormatting.YELLOW), false);
 * }
 * </pre>
 *
 * <p>取り消しが結果の状態を必要とするイベント(ブロック設置など)は、
 * vanilla の処理を先に済ませてから発火し、取り消されたときだけ戻す。
 * 成功する経路を vanilla のままにするため。Paper のブロックキャプチャは使わない。
 * あれは更新順そのものを変える。
 *
 * <p>プレイヤーの移動・テレポート・チャット・インベントリ操作・死亡・
 * リスポーンは、Paper が vanilla のメソッドを作り変えて発火しているもの。
 * ここでは vanilla の行をそのままにして、前後に差し込む形で
 * 同じ位置に発火する。
 *
 * <p>参照した API の位置(Paper 26.2):
 * <ul>
 *   <li>{@code paper-api org/bukkit/event/HandlerList.java:203} getRegisteredListeners</li>
 *   <li>{@code paper-api org/bukkit/event/Event.java:44} callEvent</li>
 *   <li>{@code paper-api org/bukkit/event/block/BlockBreakEvent.java:38} コンストラクタ</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerJoinEvent.java:24,41} コンストラクタと joinMessage</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerQuitEvent.java:37,53} コンストラクタと quitMessage</li>
 *   <li>{@code paper-server org/bukkit/craftbukkit/block/CraftBlock.java:78} at</li>
 *   <li>{@code paper-server net/minecraft/server/players/PlayerList.java:721} broadcastSystemMessage</li>
 *   <li>{@code paper-server net/minecraft/server/level/ServerLevel.java:1303} getServer</li>
 * </ul>
 */
// dev.shifu.event.ShifuEvents @1.19
/**
 * Bukkit のイベントを vanilla の処理から発火する。
 *
 * <p><b>条件:</b> そのイベントに登録が無ければ発火しない。発火しないとき、
 * 実行されるバイトコードは vanilla と同一になる。プラグインを入れていないサーバーが
 * vanilla と一致するのはこのため。判定は
 * {@link HandlerList#getRegisteredListeners()} の長さを見るだけで、
 * イベントの生成もしない。
 *
 * <p><b>返り値は「vanilla の処理を続けてよいか」。</b> 取り消されたら false。
 * Bukkit の {@link org.bukkit.event.Event#callEvent()} と同じ向きにしてある。
 * 呼ぶ側は 2 つの形のどちらかで使う。
 *
 * <pre>
 * // 途中で抜ける形
 * if (!ShifuEvents.blockBreak(this.player, pos)) {
 *     return false;
 * }
 *
 * // vanilla の行を囲む形。行そのものは 1 文字も変えない
 * if (ShifuEvents.playerJoin(player, component)) {
 * this.broadcastSystemMessage(component.withStyle(ChatFormatting.YELLOW), ChatType.SYSTEM);
 * }
 * </pre>
 *
 * <p>取り消しが結果の状態を必要とするイベント(ブロック設置など)は、
 * vanilla の処理を先に済ませてから発火し、取り消されたときだけ戻す。
 * 成功する経路を vanilla のままにするため。Paper のブロックキャプチャは使わない。
 * あれは更新順そのものを変える。
 *
 * <p>プレイヤーの移動・テレポート・チャット・インベントリ操作・死亡・
 * リスポーンは、Paper が vanilla のメソッドを作り変えて発火しているもの。
 * ここでは vanilla の行をそのままにして、前後に差し込む形で
 * 同じ位置に発火する。
 *
 * <p>参照した API の位置(Paper 26.2):
 * <ul>
 *   <li>{@code paper-api org/bukkit/event/HandlerList.java:203} getRegisteredListeners</li>
 *   <li>{@code paper-api org/bukkit/event/Event.java:44} callEvent</li>
 *   <li>{@code paper-api org/bukkit/event/block/BlockBreakEvent.java:38} コンストラクタ</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerJoinEvent.java:24,41} コンストラクタと joinMessage</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerQuitEvent.java:37,53} コンストラクタと quitMessage</li>
 *   <li>{@code paper-server org/bukkit/craftbukkit/block/CraftBlock.java:78} at</li>
 *   <li>{@code paper-server io/papermc/paper/adventure/PaperAdventure.java:174,200} 相互変換</li>
 *   <li>{@code paper-server net/minecraft/server/players/PlayerList.java:721} broadcastSystemMessage</li>
 *   <li>{@code paper-server net/minecraft/server/level/ServerLevel.java:1303} getServer</li>
 * </ul>
 */
public final class ShifuEvents {
// ShifuEvents.registryProviderForBuilders @26.3..
    private static net.minecraft.core.HolderLookup.Provider registryProviderForBuilders;

// ShifuEvents.registryProviderForBuilders @26.3..
    /**
     * Paper の登録表の変更 API が値の写しに使う Provider を作って預ける(26.3 の RegistryDataLoader.createContext)。
     * Paper と同じく、文脈の登録表と読み込み中の登録表を並べる。
     */
    public static void registryProviderForBuilders(final List<net.minecraft.core.HolderLookup.RegistryLookup<?>> contextRegistries,
                                                   final List<net.minecraft.resources.RegistryLoadTask<?>> newRegistriesAndLoaders) {
        registryProviderForBuilders = net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.concat(
                contextRegistries.stream(), newRegistriesAndLoaders.stream().map(task -> task.registry)));
    }

// ShifuEvents.takeRegistryProviderForBuilders @26.3..
    /** 預けた Provider を受け取る(createContext が返す無名クラスのフィールドの初期化)。 */
    public static net.minecraft.core.HolderLookup.Provider takeRegistryProviderForBuilders() {
        final net.minecraft.core.HolderLookup.Provider provider = registryProviderForBuilders;
        registryProviderForBuilders = null;

        return provider;
    }
// ShifuEvents.ShifuEvents @..26.2
    private ShifuEvents() {
    }

// ShifuEvents.ShifuEvents @26.3..
    private ShifuEvents() {
    }

    /**
     * そのイベントを聞いている登録があるか。
     *
     * <p>イベントの本体はハンドラリストを親と共有することがある
     * ({@link BlockBreakEvent} は {@code BlockExpEvent} のものを使う)。
     * その場合、兄弟のイベントだけを聞いていても真になる。
     * 発火が余分になることはあっても、必要な発火を飛ばすことはない。
     */
    public static boolean listening(final HandlerList handlers) {
        return handlers.getRegisteredListeners().length != 0;
    }

// ShifuEvents.hand @..1.18.2
    /**
     * 使った手を Bukkit の枠へ。1.18.2 の {@code CraftEquipmentSlot} に
     * {@code getHand} は無いので、CraftBukkit と同じ判定をここに置く。
     *
     */
    public static org.bukkit.inventory.EquipmentSlot hand(final net.minecraft.world.InteractionHand hand) {
        if (hand == null) {
            return null;
        }

        return hand == net.minecraft.world.InteractionHand.OFF_HAND
                ? org.bukkit.inventory.EquipmentSlot.OFF_HAND : org.bukkit.inventory.EquipmentSlot.HAND;
    }

    /**
     * 参加を聞いている登録が無いか。
     *
     * <p>呼ぶ側で先に見るためのもの。告知のメッセージを組み立てる式は
     * 引数として渡すと必ず評価されてしまう。短絡でそれを避ける。
     */
    public static boolean silentJoin() {
        return !listening(PlayerJoinEvent.getHandlerList());
    }

    /** 退出を聞いている登録が無いか。 */
    public static boolean silentQuit() {
        return !listening(PlayerQuitEvent.getHandlerList());
    }

    /**
     * エンティティが世界に入るときのイベントを聞いている登録があるか。
     *
     * <p>{@code CraftEventFactory.doEntityAddEventCalling} は分類に関わらず
     * イベントを組み立てるので、登録が無くてもエンティティが 1 つ増えるたびに
     * 仕事が増える。ここで先に見て、無ければ vanilla のバイトコードのまま通す。
     *
     * <p>見るのは 3 つ。{@code CreatureSpawnEvent} と {@code ItemSpawnEvent} と
     * {@code ProjectileLaunchEvent} は自分の HandlerList を持たず、
     * {@code EntitySpawnEvent} のものを使う。
     *
     * <p>飛ばすと CraftBukkit が足した「spawn-animals / spawn-monsters が false なら
     * 捨てる」も飛ぶ。vanilla はそこを {@code ServerChunkCache.tickChunks} で見ているので、
     * 飛ばした方が vanilla に近い。
     */
    public static boolean entityAddListening() {
        return listening(org.bukkit.event.entity.EntitySpawnEvent.getHandlerList())
                || listening(org.bukkit.event.vehicle.VehicleCreateEvent.getHandlerList())
                || listening(org.bukkit.event.weather.LightningStrikeEvent.getHandlerList());
    }

    /** 次元を移る個体を {@code addDuringTeleport} が addEntity へ渡している間か。登録があるときだけ立てる。 */
    private static boolean teleportAdding;

// ShifuEvents.beginTeleportAdd @..1.16.5
    /**
     * {@code addDuringTeleport} の addEntity の前。次元を移る個体は新しく湧いたものではないので、
     * 間の addEntity ではスポーンのイベントを出さない。Paper は理由 null で addEntity を呼んで飛ばしている
     * (SPIGOT-6415)。出していたときは、取り消されると doEntityAddEventCalling が discard し、
     * 移る前の個体はもう消えているので、ポータルを抜けた MOB・アイテム・トロッコ・エンダーパールが
     * どこにも残らなかった。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/server/level/ServerLevel.java(addDuringTeleport、addEntity)
     */
    public static void beginTeleportAdd() {
        if (entityAddListening()) {
            teleportAdding = true;
        }
    }

// ShifuEvents.beginTeleportAdd @1.17..1.21.1,1.21.4..
    /**
     * {@code addDuringTeleport} の addEntity の前。次元を移る個体は新しく湧いたものではないので、
     * 間の addEntity ではスポーンのイベントを出さない。Paper は理由 null で addEntity を呼んで飛ばしている
     * (SPIGOT-6415)。出していたときは、取り消されると doEntityAddEventCalling が discard し、
     * 移る前の個体はもう消えているので、ポータルを抜けた MOB・アイテム・トロッコ・エンダーパールが
     * どこにも残らなかった。
     *
     */
    public static void beginTeleportAdd() {
        if (entityAddListening()) {
            teleportAdding = true;
        }
    }

// ShifuEvents.beginTeleportAdd @1.21.3
    /**
     * {@code addDuringTeleport} の addEntity の前。次元を移る個体は新しく湧いたものではないので、
     * 間の addEntity ではスポーンのイベントを出さない。Paper は理由 null で addEntity を呼んで飛ばしている
     * (SPIGOT-6415)。出していたときは、取り消されると doEntityAddEventCalling が discard し、
     * 移る前の個体はもう消えているので、ポータルを抜けた MOB・アイテム・トロッコ・エンダーパールが
     * どこにも残らなかった。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/level/ServerLevel.java.patch(addDuringTeleport、addEntity)
     */
    public static void beginTeleportAdd() {
        if (entityAddListening()) {
            teleportAdding = true;
        }
    }

    /** {@code addDuringTeleport} の addEntity の後。addEntity が途中で抜けても印を残さない。 */
    public static void endTeleportAdd() {
        if (teleportAdding) {
            teleportAdding = false;
        }
    }

    /** 次元を移る個体の addEntity の中か。そのときスポーンのイベントは出さない。 */
    public static boolean teleportAdding() {
        return teleportAdding;
    }

    // ------------------------------------------------------------ ブロック

// ShifuEvents.blockBreak @1.20..1.21.3
    /**
     * ブロックの破壊。
     *
     * <p>差し込む位置は、vanilla の権限判定が全て終わったあと、
     * 最初の書き換え({@code playerWillDestroy})の直前。
     *
     * <p>取り消されたら、ブロックエンティティの中身も送り直す。vanilla は
     * {@code destroyBlock} が false のときブロックの状態だけを送り直すので、
     * 看板の文字や旗の模様がクライアント側で消えたままになる。
     *
     * <p>未対応: {@code BlockBreakEvent#setExpToDrop}。
     * 経験値の量を vanilla の落下処理へ渡す経路がまだ無い。
     *
     * <p>{@code setDropItems(false)} は、この呼び出しの {@code playerDestroy} が出す
     * 落とし物(ItemEntity)を世界に入れない形で効かせる({@link #blockDropsBegin})。
     * Paper は {@code playerDestroy} に引数を足して落とさないが、vanilla の署名は変えられないので、
     * 出てきたものを {@link #addEntityGoesOn} で入れずに捨てる。道具の減り・統計・空腹・経験値は
     * Paper と同じく残る。
     *
     */
    public static boolean blockBreak(final ServerPlayer player, final BlockPos pos) {
        if (!listening(BlockBreakEvent.getHandlerList())) {
            return true;
        }

        final BlockBreakEvent event = new BlockBreakEvent(CraftBlock.at(player.level(), pos), player.getBukkitEntity());
        dropsDeniedPlayer = null;
        dropsDeniedPos = null;

        if (event.callEvent()) {
            if (!event.isDropItems()) {
                dropsDeniedPlayer = player;
                dropsDeniedPos = pos.immutable();
            }

            return true;
        }

        final net.minecraft.world.level.block.entity.BlockEntity blockEntity = player.level().getBlockEntity(pos);

        if (blockEntity != null) {
            final var packet = blockEntity.getUpdatePacket();

            if (packet != null) {
                player.connection.send(packet);
            }
        }

        return false;
    }

// ShifuEvents.blockBreak @1.21.4..
    /**
     * ブロックの破壊。
     *
     * <p>差し込む位置は、vanilla の権限判定が全て終わったあと、
     * 最初の書き換え({@code playerWillDestroy})の直前。
     *
     * <p>取り消されたら、ブロックエンティティの中身も送り直す。vanilla は
     * {@code destroyBlock} が false のときブロックの状態だけを送り直すので、
     * 看板の文字や旗の模様がクライアント側で消えたままになる。
     *
     * <p>未対応: {@code BlockBreakEvent#setExpToDrop}。
     * 経験値の量を vanilla の落下処理へ渡す経路がまだ無い。
     *
     * <p>{@code setDropItems(false)} は、この呼び出しの {@code playerDestroy} が出す
     * 落とし物(ItemEntity)を世界に入れない形で効かせる({@link #blockDropsBegin})。
     * Paper は {@code playerDestroy} に引数を足して落とさないが、vanilla の署名は変えられないので、
     * 出てきたものを {@link #addEntityGoesOn} で入れずに捨てる。道具の減り・統計・空腹・経験値は
     * Paper と同じく残る。
     *
     * <p>読んだ位置: Paper-Server
     * src/main/java/net/minecraft/server/level/ServerPlayerGameMode.java(destroyBlock、tileentity.getUpdatePacket)
     */
    public static boolean blockBreak(final ServerPlayer player, final BlockPos pos) {
        if (!listening(BlockBreakEvent.getHandlerList())) {
            return true;
        }

        final BlockBreakEvent event = new BlockBreakEvent(CraftBlock.at(player.level(), pos), player.getBukkitEntity());
        dropsDeniedPlayer = null;
        dropsDeniedPos = null;

        if (event.callEvent()) {
            if (!event.isDropItems()) {
                dropsDeniedPlayer = player;
                dropsDeniedPos = pos.immutable();
            }

            return true;
        }

        final net.minecraft.world.level.block.entity.BlockEntity blockEntity = player.level().getBlockEntity(pos);

        if (blockEntity != null) {
            final var packet = blockEntity.getUpdatePacket();

            if (packet != null) {
                player.connection.send(packet);
            }
        }

        return false;
    }

// ShifuEvents.blockBreak @..1.19.4
    /**
     * ブロックの破壊。
     *
     * <p>差し込む位置は、vanilla の権限判定が全て終わったあと、
     * 最初の書き換え({@code playerWillDestroy})の直前。
     *
     * <p>取り消されたら、ブロックエンティティの中身も送り直す。vanilla は
     * {@code destroyBlock} が false のときブロックの状態だけを送り直すので、
     * 看板の文字や旗の模様がクライアント側で消えたままになる。
     *
     * <p>未対応: {@code BlockBreakEvent#setExpToDrop}。
     * 経験値の量を vanilla の落下処理へ渡す経路がまだ無い。
     *
     * <p>{@code setDropItems(false)} は、この呼び出しの {@code playerDestroy} が出す
     * 落とし物(ItemEntity)を世界に入れない形で効かせる({@link #blockDropsBegin})。
     * Paper は {@code playerDestroy} に引数を足して落とさないが、vanilla の署名は変えられないので、
     * 出てきたものを {@link #addEntityGoesOn} で入れずに捨てる。道具の減り・統計・空腹・経験値は
     * Paper と同じく残る。
     *
     */
    public static boolean blockBreak(final ServerPlayer player, final BlockPos pos) {
        if (!listening(BlockBreakEvent.getHandlerList())) {
            return true;
        }

        final BlockBreakEvent event = new BlockBreakEvent(CraftBlock.at(player.level, pos), player.getBukkitEntity());
        dropsDeniedPlayer = null;
        dropsDeniedPos = null;

        if (event.callEvent()) {
            if (!event.isDropItems()) {
                dropsDeniedPlayer = player;
                dropsDeniedPos = pos.immutable();
            }

            return true;
        }

        final net.minecraft.world.level.block.entity.BlockEntity blockEntity = player.level.getBlockEntity(pos);

        if (blockEntity != null) {
            final var packet = blockEntity.getUpdatePacket();

            if (packet != null) {
                player.connection.send(packet);
            }
        }

        return false;
    }

    /** setDropItems(false) にされた破壊。{@link #blockDropsBegin} で使い切る。 */
    private static ServerPlayer dropsDeniedPlayer;
    private static BlockPos dropsDeniedPos;
    /** いま {@code playerDestroy} の中で、落とし物を捨てている。 */
    private static boolean discardBlockDrops;

    /**
     * {@code ServerPlayerGameMode.destroyBlock} の {@code playerDestroy} の直前。
     * 同じプレイヤー・同じ位置の {@link #blockBreak} が {@code setDropItems(false)} だったときだけ、
     * {@link #blockDropsEnd} までの落とし物を捨てる。位置まで見るのは、クリエイティブで
     * {@code playerDestroy} まで来ずに抜けた分の控えを、次の別の破壊で使わないため。
     */
    public static void blockDropsBegin(final ServerPlayer player, final BlockPos pos) {
        discardBlockDrops = dropsDeniedPlayer == player && pos.equals(dropsDeniedPos);
        dropsDeniedPlayer = null;
        dropsDeniedPos = null;
    }

    /** {@code playerDestroy} の直後。 */
    public static void blockDropsEnd() {
        discardBlockDrops = false;
    }

// ShifuEvents.blockPlace @..1.21.1
    /**
     * ブロックの設置。
     *
     * <p>Paper はブロックキャプチャで「置く前に発火して、通ったら置く」に
     * 作り変える。あれは設置そのものを遅らせるので、周囲への更新順が変わる。
     * Shifu は <b>vanilla のとおり先に置いてから</b>発火し、取り消された
     * ときだけ控えておいた元の状態に戻す。通る経路が vanilla のままになる。
     *
     * @param replaced 置く前にその場所から取った控え。{@code null} なら発火しない
     * @return vanilla の続き(音・gameEvent・手持ちの減り)へ進んでよいか
     */
    public static boolean blockPlace(final ServerLevel level,
                                     final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.InteractionHand hand,
                                     final org.bukkit.block.BlockState replaced,
                                     final BlockPos clickedPos) {
        if (replaced == null || player == null) {
            return true;
        }

        final org.bukkit.event.block.BlockPlaceEvent event;

        if (multiPlaced.isEmpty()) {
            event = CraftEventFactory.callBlockPlaceEvent(
                    level, player, hand, replaced, clickedPos.getX(), clickedPos.getY(), clickedPos.getZ());
        } else {
            final List<org.bukkit.block.BlockState> all = new ArrayList<>();
            all.add(replaced);
            all.addAll(multiPlaced);
            event = CraftEventFactory.callBlockMultiPlaceEvent(
                    level, player, hand, all, clickedPos.getX(), clickedPos.getY(), clickedPos.getZ());
        }

        return !event.isCancelled() && event.canBuild();
    }

    /** ブロックの設置を聞いている登録があるか。置く前の様子を控えるかの判断に使う。 */
    public static boolean blockPlaceListening() {
        return listening(org.bukkit.event.block.BlockPlaceEvent.getHandlerList());
    }

// ShifuEvents.blockPlace @1.21.5..
    /**
     * ブロックの設置。
     *
     * <p>Paper はブロックキャプチャで「置く前に発火して、通ったら置く」に
     * 作り変える。あれは設置そのものを遅らせるので、周囲への更新順が変わる。
     * Shifu は <b>vanilla のとおり先に置いてから</b>発火し、取り消された
     * ときだけ控えておいた元の状態に戻す。通る経路が vanilla のままになる。
     *
     * @param replaced 置く前にその場所から取った控え。{@code null} なら発火しない
     * @return vanilla の続き(音・gameEvent・手持ちの減り)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:519}
     */
    public static boolean blockPlace(final ServerLevel level,
                                     final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.InteractionHand hand,
                                     final org.bukkit.block.BlockState replaced,
                                     final BlockPos clickedPos) {
        if (replaced == null || player == null) {
            multiPlaced.clear();
            return true;
        }

        final org.bukkit.event.block.BlockPlaceEvent event;

        if (multiPlaced.isEmpty()) {
            event = CraftEventFactory.callBlockPlaceEvent(level, player, hand, replaced, clickedPos);
        } else {
            final List<org.bukkit.block.BlockState> all = new ArrayList<>();
            all.add(replaced);
            all.addAll(multiPlaced);
            event = CraftEventFactory.callBlockMultiPlaceEvent(level, player, hand, all, clickedPos);
        }

        if (event.isCancelled() || !event.canBuild()) {
            revertPlace(level);
            return false;
        }

        multiPlaced.clear();

        return true;
    }

// ShifuEvents.blockPlace @1.21.3..1.21.4
    /**
     * ブロックの設置。
     *
     * <p>Paper はブロックキャプチャで「置く前に発火して、通ったら置く」に
     * 作り変える。あれは設置そのものを遅らせるので、周囲への更新順が変わる。
     * Shifu は <b>vanilla のとおり先に置いてから</b>発火し、取り消された
     * ときだけ控えておいた元の状態に戻す。通る経路が vanilla のままになる。
     *
     * @param replaced 置く前にその場所から取った控え。{@code null} なら発火しない
     * @return vanilla の続き(音・gameEvent・手持ちの減り)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:519}
     */
    public static boolean blockPlace(final ServerLevel level,
                                     final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.InteractionHand hand,
                                     final org.bukkit.block.BlockState replaced,
                                     final BlockPos clickedPos) {
        if (replaced == null || player == null) {
            multiPlaced.clear();
            return true;
        }

        final org.bukkit.event.block.BlockPlaceEvent event;

        if (multiPlaced.isEmpty()) {
            event = CraftEventFactory.callBlockPlaceEvent(
                    level, player, hand, replaced, clickedPos.getX(), clickedPos.getY(), clickedPos.getZ());
        } else {
            final List<org.bukkit.block.BlockState> all = new ArrayList<>();
            all.add(replaced);
            all.addAll(multiPlaced);
            event = CraftEventFactory.callBlockMultiPlaceEvent(
                    level, player, hand, all, clickedPos.getX(), clickedPos.getY(), clickedPos.getZ());
        }

        if (event.isCancelled() || !event.canBuild()) {
            revertPlace(level);
            return false;
        }

        multiPlaced.clear();

        return true;
    }

// ShifuEvents.multiPlaced @..1.21.1
    /**
     * 1 回の設置で 2 つ目以降に置かれる場所の控え。ベッド・扉・背の高い草。
     *
     * <p>{@code BlockMultiPlaceEvent} は {@code BlockPlaceEvent} の派生なので、
     * 登録の判定は同じ {@link #blockPlaceListening()} で足りる。
     */
    private static final List<org.bukkit.block.BlockState> multiPlaced = new ArrayList<>();

// ShifuEvents.multiPlaced @1.21.3..
    /**
     * 1 回の設置で 2 つ目以降に置かれる場所の控え。ベッドの頭、扉と背の高い草花の上半分。
     *
     * <p>取るのは {@code setPlacedBy} が {@code setBlock} を呼ぶ直前
     * ({@code generated/net-minecraft-world-level-block-multiplace.rules})。
     * 使うのは同じ設置の {@link #blockPlace} で、そこで必ず空にする。
     * 控えがあれば {@code BlockPlaceEvent} の代わりに {@code BlockMultiPlaceEvent} を出す。
     * {@code BlockMultiPlaceEvent} は {@code BlockPlaceEvent} の派生なので、
     * 登録の判定は {@link #blockPlaceListening()} で足りる。
     *
     */
    private static final List<org.bukkit.block.BlockState> multiPlaced = new ArrayList<>();

// ShifuEvents.capturePlace @1.21.3..
    /** 2 つ目以降に置く場所の控えを取る。登録が無ければ何もしない。 */
    public static void capturePlace(final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!(level instanceof ServerLevel) || !blockPlaceListening()) {
            return;
        }

        multiPlaced.add(CraftBlock.at(level, pos).getState());
    }

// ShifuEvents.revertPlace @1.21.5..
    /**
     * 取り消されたとき、2 つ目以降に置いた分を控えへ戻す。1 つ目は呼ぶ側
     * ({@code block-place.rules})が戻す。
     *
     * <p>フラグは {@code block-place.rules} が 1 つ目を戻すのと同じ
     * {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE | UPDATE_SKIP_ON_PLACE}。
     * {@code UPDATE_ALL} で戻すと、残っているもう片方が {@code updateShape} で空気になり、
     * {@code destroyBlock(pos, true)} でドロップまで出る(1.20.6 で起きた)。
     */
    private static void revertPlace(final ServerLevel level) {
        for (final org.bukkit.block.BlockState one : multiPlaced) {
            level.setBlock(((org.bukkit.craftbukkit.block.CraftBlockState) one).getPosition(),
                    ((org.bukkit.craftbukkit.block.CraftBlockState) one).getHandle(),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                            | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE
                            | net.minecraft.world.level.block.Block.UPDATE_SKIP_ON_PLACE);
        }

        multiPlaced.clear();
    }

// ShifuEvents.revertPlace @1.21.3..1.21.4
    /**
     * 取り消されたとき、2 つ目以降に置いた分を控えへ戻す。1 つ目は呼ぶ側
     * ({@code block-place.rules})が戻す。
     *
     * <p>フラグは {@code block-place.rules} が 1 つ目を戻すのと同じ
     * {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE | UPDATE_SKIP_ON_PLACE}。
     * {@code UPDATE_ALL} で戻すと、残っているもう片方が {@code updateShape} で空気になり、
     * {@code destroyBlock(pos, true)} でドロップまで出る(1.20.6 で起きた)。
     */
    private static void revertPlace(final ServerLevel level) {
        for (final org.bukkit.block.BlockState one : multiPlaced) {
            level.setBlock(((org.bukkit.craftbukkit.block.CraftBlockState) one).getPosition(),
                    ((org.bukkit.craftbukkit.block.CraftBlockState) one).getHandle(),
                    // 1.21.4 に UPDATE_SKIP_ON_PLACE は無い(Paper の 1024 は vanilla が読まない)
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                            | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
        }

        multiPlaced.clear();
    }

// ShifuEvents.armPlace @1.16.2..1.21.1
    /**
     * 1 回の設置の始まり。登録があれば控えを空にして、置く前の様子を返す。無ければ null。
     *
     * <p>{@code BlockItem.place} の頭で 1 度だけ呼ぶ。置く前の様子を差し込み側の三項演算子で
     * 組み立てていたときは、登録が無くても判定の呼び出しと分岐が vanilla の行の間に入っていた。
     */
    public static org.bukkit.block.BlockState armPlace(
            final net.minecraft.world.item.context.BlockPlaceContext context) {
        if (!blockPlaceListening()) {
            return null;
        }

        multiPlaced.clear();

        return CraftBlock.at(context.getLevel(), context.getClickedPos()).getState();
    }

// ShifuEvents.armPlace @..1.16.1
    /**
     * 1 回の設置の始まり。登録があれば控えを空にして、置く前の様子を返す。無ければ null。
     *
     * <p>{@code BlockItem.place} の頭で 1 度だけ呼ぶ。置く前の様子を差し込み側の三項演算子で
     * 組み立てていたときは、登録が無くても判定の呼び出しと分岐が vanilla の行の間に入っていた。
     */
    public static org.bukkit.block.BlockState armPlace(
            final net.minecraft.world.item.BlockPlaceContext context) {
        if (!blockPlaceListening()) {
            return null;
        }

        multiPlaced.clear();

        return CraftBlock.at(context.getLevel(), context.getClickedPos()).getState();
    }

// ShifuEvents.capturePlace @..1.21.1
    /**
     * 2 つ目以降に置く場所の控えを取る。{@code setPlacedBy} が
     * {@code setBlock} を呼ぶ直前。登録が無ければ何もしない。
     */
    public static void capturePlace(final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!blockPlaceListening()) {
            return;
        }

        multiPlaced.add(CraftBlock.at(level, pos).getState());
    }

// ShifuEvents.revertPlace @1.17..1.21.1
    /**
     * 取り消されたとき、2 つ目以降に置いた分を控えへ戻す。
     *
     * <p>フラグは {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE}。{@code UPDATE_ALL} で
     * 戻すと形の更新が隣へ届き、まだ残っている下半分が {@code updateShape} で
     * 空気になって {@code destroyBlock(pos, true)} でドロップまで出る。
     * 手持ちは {@code FAIL} のまま減らないので、取り消すたびにブロックが増えていた。
     *
     */
    public static void revertPlace(final ServerLevel level) {
        for (final org.bukkit.block.BlockState one : multiPlaced) {
            level.setBlock(((org.bukkit.craftbukkit.block.CraftBlockState) one).getPosition(),
                    ((org.bukkit.craftbukkit.block.CraftBlockState) one).getHandle(),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                            | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
        }

        multiPlaced.clear();
    }

// ShifuEvents.revertPlace @..1.16.5
    /**
     * 取り消されたとき、2 つ目以降に置いた分を控えへ戻す。
     *
     * <p>フラグは {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE}。{@code UPDATE_ALL} で
     * 戻すと形の更新が隣へ届き、まだ残っている下半分が {@code updateShape} で
     * 空気になって {@code destroyBlock(pos, true)} でドロップまで出る。
     * 手持ちは {@code FAIL} のまま減らないので、取り消すたびにブロックが増えていた。
     *
     */
    public static void revertPlace(final ServerLevel level) {
        for (final org.bukkit.block.BlockState one : multiPlaced) {
            level.setBlock(((org.bukkit.craftbukkit.block.CraftBlockState) one).getPosition(),
                    ((org.bukkit.craftbukkit.block.CraftBlockState) one).getHandle(),
                    2 /* UPDATE_CLIENTS */
                            | 16 /* UPDATE_KNOWN_SHAPE */);
        }

        multiPlaced.clear();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ エンティティ

    /** {@link #regainReason} が控えた相手。null なら控えは無い。 */
    private static LivingEntity regainEntity;
    private static EntityRegainHealthEvent.RegainReason regainReason;
    private static boolean regainFast;
    private static int regainTick;

    /** {@link #regainReason(LivingEntity, EntityRegainHealthEvent.RegainReason, boolean)} の、速い回復でないもの。 */
    public static void regainReason(final LivingEntity entity, final EntityRegainHealthEvent.RegainReason reason) {
        regainReason(entity, reason, false);
    }

    /**
     * 次の回復の理由を控える。{@code heal} を呼ぶ直前に呼び、{@code finally} で {@link #regainReasonDone} を呼ぶ。
     * Paper は {@code heal} に理由の引数を足して渡すが、Shifu は vanilla の署名を変えない。
     *
     * <p>相手と tick も控え、{@link #entityRegainHealth} は両方が合うときだけ使う。MOD の mixin が {@code heal} の
     * 手前で {@code return} すると、その return は {@code finally} を通らず、控えが残る。
     *
     * @param fast 満腹の速い回復か({@code isFastRegen})
     */
    public static void regainReason(final LivingEntity entity, final EntityRegainHealthEvent.RegainReason reason,
                                    final boolean fast) {
        if (!listening(EntityRegainHealthEvent.getHandlerList())) {
            return;
        }

        regainEntity = entity;
        regainReason = reason;
        regainFast = fast;
        regainTick = net.minecraft.server.MinecraftServer.getServer().getTickCount();
    }

    /** {@link #regainReason} の控えを消す。{@code heal} が発火まで進まなかったときに残さない。 */
    public static void regainReasonDone() {
        regainEntity = null;
    }

    /** 控えた理由でイベントを作る。控えは発火の前に消すので、リスナーの中の {@code heal} には付かない。 */
    private static EntityRegainHealthEvent regainEvent(final LivingEntity entity, final float amount) {
        if (entity != regainEntity) {
            return new EntityRegainHealthEvent(entity.getBukkitEntity(), amount, EntityRegainHealthEvent.RegainReason.CUSTOM);
        }

        regainEntity = null;

        if (regainTick != net.minecraft.server.MinecraftServer.getServer().getTickCount()) {
            return new EntityRegainHealthEvent(entity.getBukkitEntity(), amount, EntityRegainHealthEvent.RegainReason.CUSTOM);
        }

        return new EntityRegainHealthEvent(entity.getBukkitEntity(), amount, regainReason, regainFast);
    }

// ShifuEvents.entityRegainHealth @1.21.3..
    /**
     * 体力の回復。
     *
     * <p><b>登録が無ければ null を返す。</b> 呼ぶ側は null のとき vanilla の
     * 行をそのまま通す。Paper はここで vanilla の {@code setHealth} を
     * 書き換えるが、Shifu は vanilla の行を残したまま前後で分岐する。
     *
     * <pre>
     * final EntityRegainHealthEvent event = ShifuEvents.entityRegainHealth(this, heal);
     * if (event == null) {
     * this.setHealth(health + heal);          // vanilla の行。1 文字も変えない
     * } else if (!event.isCancelled()) {
     *     this.setHealth((float) (this.getHealth() + event.getAmount()));
     * }
     * </pre>
     *
     * <p>理由は {@link #regainReason} が控えたもの。控えが無ければ {@code CUSTOM}
     * (Paper の {@code heal(float)} と同じ)。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:441}
     */
    public static EntityRegainHealthEvent entityRegainHealth(final LivingEntity entity, final float amount) {
        if (!listening(EntityRegainHealthEvent.getHandlerList())) {
            return null;
        }

        final EntityRegainHealthEvent event = regainEvent(entity, amount);
        event.callEvent();

        return event;
    }

// ShifuEvents.entityRegainHealth @..1.21.1
    /**
     * 体力の回復。
     *
     * <p><b>登録が無ければ null を返す。</b> 呼ぶ側は null のとき vanilla の
     * 行をそのまま通す。Paper はここで vanilla の {@code setHealth} を
     * 書き換えるが、Shifu は vanilla の行を残したまま前後で分岐する。
     *
     * <p>理由は {@link #regainReason} が控えたもの。控えが無ければ {@code CUSTOM}
     * (Paper の {@code heal(float)} と同じ)。
     */
    public static EntityRegainHealthEvent entityRegainHealth(final LivingEntity entity, final float amount) {
        if (!listening(EntityRegainHealthEvent.getHandlerList())) {
            return null;
        }

        final EntityRegainHealthEvent event = regainEvent(entity, amount);
        event.callEvent();

        return event;
    }

// ShifuEvents.DeathCapture @1.21.3..
    /**
     * 死んだときに世界へ出ようとする物の控え。{@link #beginDeathDrops} か
     * {@link #beginPlayerDeath} から、{@link #entityDeath} か {@link #playerDeath}
     * までの間だけ入っている。
     *
     * <p>静的で持てるのは、エンティティを世界に入れるのがサーバースレッドだけ
     * だから。{@code ServerLevel.addEntity} は
     * {@code AsyncCatcher} が別スレッドからの呼び出しを弾く。
     *
     * <p>イベントの中でプラグインが別のエンティティを殺すと入れ子になるので、
     * 1 つ前の控えを持って戻す。
     */
    private static final class DeathCapture {
        final List<Entity.DefaultDrop> drops = new ArrayList<>();
        final List<ExperienceOrb> orbs = new ArrayList<>();
        /** {@code ExperienceOrb.award} が既にあるオーブへ足そうとした分({@link #awardGoesOn})。 */
        final List<Award> awards = new ArrayList<>();
        final DeathCapture previous;
        DeathInventory inventory;

        DeathCapture(final DeathCapture previous) {
            this.previous = previous;
        }

        int experience() {
            int total = 0;

            for (ExperienceOrb orb : this.orbs) {
                total += orb.getValue();
            }

            for (Award award : this.awards) {
                total += award.value();
            }

            return total;
        }
    }

// ShifuEvents.Award @1.21.6..
    /** 控えた {@code ExperienceOrb.award} の 1 回分。 */
    private record Award(net.minecraft.world.phys.Vec3 pos, net.minecraft.world.phys.Vec3 direction, int value) {
    }

// ShifuEvents.awardGoesOn @1.21.6..
    /**
     * {@code ExperienceOrb.award} のループで、既にあるオーブへ足す判定({@code tryMergeToExisting})の手前。
     * 死亡の控えを取っている最中なら、その回の量を控えに入れて false を返し、呼ぶ側はその回を飛ばす。
     *
     * <p>足し込まれた経験値は新しいオーブにならず addFreshEntity を通らないので、{@link #addEntityGoesOn} では
     * 控えられない。そのため PlayerDeathEvent / EntityDeathEvent の {@code getDroppedExp} に入らず、
     * {@code setDroppedExp(0)} でも消せなかった。控えを取っていなければ参照 1 つの比較で true。
     *
     * <p>控えた分は {@link #releaseExperience} が、量が変えられていなければ同じ位置と向き({@code awardWithDirection})で
     * もう 1 度 award に通す(足し込むかどうかはそのとき vanilla が決める)。
     */
    public static boolean awardGoesOn(final net.minecraft.world.phys.Vec3 pos, final net.minecraft.world.phys.Vec3 direction, final int value) {
        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        current.awards.add(new Award(pos, direction, value));

        return false;
    }

// ShifuEvents.itemConsume @1.19.2..1.21.1
    /**
     * PlayerItemConsumeEvent。食べ終える直前。
     *
     * <p>未対応: {@code setItem} での差し替え(Paper は差し替えた物を消費するが、
     * それは vanilla の行の書き換えになる)。取り消しは効く。
     *
     * @return 消費してよいか
     */
    public static boolean itemConsume(final LivingEntity entity, final net.minecraft.world.InteractionHand hand) {
        if (!(entity instanceof ServerPlayer player)
                || !listening(org.bukkit.event.player.PlayerItemConsumeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerItemConsumeEvent event = new org.bukkit.event.player.PlayerItemConsumeEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(player.getUseItem()),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand));

        if (event.callEvent()) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();
        player.getBukkitEntity().updateScaledHealth();
        player.stopUsingItem();

        return false;
    }

// ShifuEvents.itemConsume @1.17..1.18.2
    /**
     * PlayerItemConsumeEvent。食べ終える直前。
     *
     * <p>未対応: {@code setItem} での差し替え(Paper は差し替えた物を消費するが、
     * それは vanilla の行の書き換えになる)。取り消しは効く。
     *
     * @return 消費してよいか
     */
    public static boolean itemConsume(final LivingEntity entity, final net.minecraft.world.InteractionHand hand) {
        if (!(entity instanceof ServerPlayer player)
                || !listening(org.bukkit.event.player.PlayerItemConsumeEvent.getHandlerList())) {
            return true;
        }

        // 1.18.2 のコンストラクタは使った手を取らない
        final org.bukkit.event.player.PlayerItemConsumeEvent event = new org.bukkit.event.player.PlayerItemConsumeEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(player.getUseItem()));

        if (event.callEvent()) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();
        player.getBukkitEntity().updateScaledHealth();
        player.stopUsingItem();

        return false;
    }

// ShifuEvents.itemConsume @1.19..1.19.1
    /**
     * PlayerItemConsumeEvent。食べ終える直前。
     *
     * <p>未対応: {@code setItem} での差し替え(Paper は差し替えた物を消費するが、
     * それは vanilla の行の書き換えになる)。取り消しは効く。
     *
     * @return 消費してよいか
     */
    public static boolean itemConsume(final LivingEntity entity, final net.minecraft.world.InteractionHand hand) {
        if (!(entity instanceof ServerPlayer player)
                || !listening(org.bukkit.event.player.PlayerItemConsumeEvent.getHandlerList())) {
            return true;
        }

        // 1.19.1 のコンストラクタは使った手を取らない
        final org.bukkit.event.player.PlayerItemConsumeEvent event = new org.bukkit.event.player.PlayerItemConsumeEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(player.getUseItem()));

        if (event.callEvent()) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();
        player.getBukkitEntity().updateScaledHealth();
        player.stopUsingItem();

        return false;
    }

// ShifuEvents.itemConsume @..1.16.5
    /**
     * PlayerItemConsumeEvent。食べ終える直前。
     *
     * <p>未対応: {@code setItem} での差し替え(Paper は差し替えた物を消費するが、
     * それは vanilla の行の書き換えになる)。取り消しは効く。
     *
     * @return 消費してよいか
     */
    public static boolean itemConsume(final LivingEntity entity, final net.minecraft.world.InteractionHand hand) {
        if (!(entity instanceof ServerPlayer player)
                || !listening(org.bukkit.event.player.PlayerItemConsumeEvent.getHandlerList())) {
            return true;
        }

        // 1.18.2 のコンストラクタは使った手を取らない
        final org.bukkit.event.player.PlayerItemConsumeEvent event = new org.bukkit.event.player.PlayerItemConsumeEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(player.getUseItem()));

        if (event.callEvent()) {
            return true;
        }

        ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();
        player.getBukkitEntity().updateScaledHealth();
        player.stopUsingItem();

        return false;
    }

// ShifuEvents.serverCommand @1.19..1.21.1
    /**
     * ServerCommandEvent。コンソールの入力を実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文をここで実行して false を返す。
     * 差し替えた入力を呼ぶ側の局所変数に入れると、公式に無い局所変数
     * (MixinExtras の {@code @Local} の候補が増える)か代入が増える。
     *
     * @return vanilla の行で実行するか。取り消されたとき、差し替えた文をここで実行したときは false
     */
    public static boolean serverCommand(final net.minecraft.server.MinecraftServer server,
                                        final net.minecraft.server.ConsoleInput input) {
        if (!listening(org.bukkit.event.server.ServerCommandEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.server.ServerCommandEvent event = new org.bukkit.event.server.ServerCommandEvent(server.console, input.msg);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getCommand().equals(input.msg)) {
            return true;
        }

        server.getCommands().performPrefixedCommand(input.source, event.getCommand());

        return false;
    }

// ShifuEvents.serverCommand @..1.18.2
    /**
     * ServerCommandEvent。コンソールの入力を実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文をここで実行して false を返す。
     * 差し替えた入力を呼ぶ側の局所変数に入れると、公式に無い局所変数
     * (MixinExtras の {@code @Local} の候補が増える)か代入が増える。
     *
     * @return vanilla の行で実行するか。取り消されたとき、差し替えた文をここで実行したときは false
     */
    public static boolean serverCommand(final net.minecraft.server.MinecraftServer server,
                                        final net.minecraft.server.ConsoleInput input) {
        if (!listening(org.bukkit.event.server.ServerCommandEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.server.ServerCommandEvent event = new org.bukkit.event.server.ServerCommandEvent(server.console, input.msg);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getCommand().equals(input.msg)) {
            return true;
        }

        server.getCommands().performCommand(input.source, event.getCommand());

        return false;
    }

// ShifuEvents.serverTickEnd @1.20..1.21.1
    /**
     * ServerTickEndEvent。{@code tickServer} の集計の直前。
     * 終わりの時刻をここで取る。呼ぶ側で局所変数に置くと、公式の {@code tickServer} にも
     * long があるので MixinExtras の {@code @Local long} の候補が増える。
     *
     */
    public static void serverTickEnd(final int tickCount, final long tickStart, final long nextTickTimeNanos) {
        final long endTime = System.nanoTime();
        new com.destroystokyo.paper.event.server.ServerTickEndEvent(
                tickCount, (double) (endTime - tickStart) / 1000000D, nextTickTimeNanos - endTime).callEvent();
    }


// ShifuEvents.DeathCapture @1.20.2..1.21.1
    /**
     * 死んだときに世界へ出ようとする物の控え。{@link #beginDeathDrops} か
     * {@link #beginPlayerDeath} から、{@link #entityDeath} か {@link #playerDeath}
     * までの間だけ入っている。
     *
     * <p>静的で持てるのは、エンティティを世界に入れるのがサーバースレッドだけ
     * だから。{@code ServerLevel.addEntity} は
     * {@code AsyncCatcher} が別スレッドからの呼び出しを弾く。
     *
     * <p>イベントの中でプラグインが別のエンティティを殺すと入れ子になるので、
     * 1 つ前の控えを持って戻す。
     */
    private static final class DeathCapture {
        final List<net.minecraft.world.entity.Entity.DefaultDrop> drops = new ArrayList<>();
        final List<ExperienceOrb> orbs = new ArrayList<>();
        /** {@code ExperienceOrb.award} が既にあるオーブへ足そうとした分({@link #awardGoesOn})。 */
        final List<Award> awards = new ArrayList<>();
        final DeathCapture previous;
        DeathInventory inventory;

        DeathCapture(final DeathCapture previous) {
            this.previous = previous;
        }

        int experience() {
            int total = 0;

            for (ExperienceOrb orb : this.orbs) {
                total += orb.getValue();
            }

            for (Award award : this.awards) {
                total += award.value();
            }

            return total;
        }
    }


// ShifuEvents.DeathCapture @..1.20.1
    /**
     * 死んだときに世界へ出ようとする物の控え。{@link #beginDeathDrops} か
     * {@link #beginPlayerDeath} から、{@link #entityDeath} か {@link #playerDeath}
     * までの間だけ入っている。
     *
     * <p>静的で持てるのは、エンティティを世界に入れるのがサーバースレッドだけ
     * だから。{@code ServerLevel.addEntity} は
     * {@code AsyncCatcher} が別スレッドからの呼び出しを弾く。
     *
     * <p>イベントの中でプラグインが別のエンティティを殺すと入れ子になるので、
     * 1 つ前の控えを持って戻す。
     */
    private static final class DeathCapture {
        final List<net.minecraft.world.entity.item.ItemEntity> drops = new ArrayList<>();
        final List<ExperienceOrb> orbs = new ArrayList<>();
        /** {@code ExperienceOrb.award} が既にあるオーブへ足そうとした分({@link #awardGoesOn})。 */
        final List<Award> awards = new ArrayList<>();
        final DeathCapture previous;
        DeathInventory inventory;

        DeathCapture(final DeathCapture previous) {
            this.previous = previous;
        }

        int experience() {
            int total = 0;

            for (ExperienceOrb orb : this.orbs) {
                total += orb.getValue();
            }

            for (Award award : this.awards) {
                total += award.value();
            }

            return total;
        }
    }

// ShifuEvents.Award @..1.21.5
    /** 控えた {@code ExperienceOrb.award} の 1 回分。 */
    private record Award(net.minecraft.world.phys.Vec3 pos, int value) {
    }

// ShifuEvents.awardGoesOn @..1.21.1
    /**
     * {@code ExperienceOrb.award} のループで、既にあるオーブへ足す判定({@code tryMergeToExisting})の手前。
     * 死亡の控えを取っている最中なら、その回の量を控えに入れて false を返し、呼ぶ側はその回を飛ばす。
     *
     * <p>足し込まれた経験値は新しいオーブにならず addFreshEntity を通らないので、{@link #addEntityGoesOn} では
     * 控えられない。そのため PlayerDeathEvent / EntityDeathEvent の {@code getDroppedExp} に入らず、
     * {@code setDroppedExp(0)} でも消せなかった。控えを取っていなければ参照 1 つの比較で true。
     *
     * <p>控えた分は {@link #releaseExperience} が、量が変えられていなければ同じ位置で
     * もう 1 度 award に通す(足し込むかどうかはそのとき vanilla が決める)。
     */
    public static boolean awardGoesOn(final net.minecraft.world.phys.Vec3 pos, final int value) {
        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        current.awards.add(new Award(pos, value));

        return false;
    }

// ShifuEvents.awardGoesOn @1.21.3..1.21.5
    /**
     * {@code ExperienceOrb.award} のループで、既にあるオーブへ足す判定({@code tryMergeToExisting})の手前。
     * 死亡の控えを取っている最中なら、その回の量を控えに入れて false を返し、呼ぶ側はその回を飛ばす。
     *
     * <p>足し込まれた経験値は新しいオーブにならず addFreshEntity を通らないので、{@link #addEntityGoesOn} では
     * 控えられない。そのため PlayerDeathEvent / EntityDeathEvent の {@code getDroppedExp} に入らず、
     * {@code setDroppedExp(0)} でも消せなかった。控えを取っていなければ参照 1 つの比較で true。
     *
     * <p>控えた分は {@link #releaseExperience} が、量が変えられていなければ同じ位置でもう 1 度 award に通す
     * (足し込むかどうかはそのとき vanilla が決める)。1.21.5 の award は向きを取らない。
     */
    public static boolean awardGoesOn(final net.minecraft.world.phys.Vec3 pos, final int value) {
        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        current.awards.add(new Award(pos, value));

        return false;
    }

    private static DeathCapture capture;

// ShifuEvents.beginDeathDrops @1.21.3..
    /**
     * 死亡ドロップを控え始める。
     *
     * <p>登録が無ければ null を返して何も控えない。そのとき落ちる物は
     * vanilla のとおりその場で世界に入る。
     */
    public static List<Entity.DefaultDrop> beginDeathDrops() {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return null;
        }

        capture = new DeathCapture(capture);

        return capture.drops;
    }

// ShifuEvents.addEntityGoesOn @1.21.3..1.21.11,26.1.2..
    /**
     * 世界に入ろうとしている物を控えに移す。移したら false(呼ぶ側は世界に入れずに抜ける)。
     *
     * <p>{@code ServerLevel.addEntity} から呼ぶ。控えている最中でなければ
     * 何もしないので、プラグインを入れていないときに増える仕事は
     * 参照 1 つの比較。
     *
     * <p>落とし物は vanilla が作った {@link ItemEntity} をそのまま控える。
     * プラグインが触らなければ、あとで同じものを世界に入れるので、
     * 速度や向きも vanilla が決めたままになる。差し替えられた分だけ
     * {@code CraftEventFactory} が作り直す。経験値オーブも同じ。
     */
    public static boolean addEntityGoesOn(final Entity entity) {
        if (discardBlockDrops && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // BlockBreakEvent#setDropItems(false)。世界に入れずに捨てる(呼び手の addEntity は true を返す)
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> broken = blockDrops;

        if (broken != null && entity instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
            // 壊したブロックの落とし物。世界へは vanilla のとおり入れる。控えるのは「どれが出たか」だけで、発火はあとから。
            broken.add(dropped);
        }

        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        if (entity instanceof ItemEntity item) {
            current.drops.add(new Entity.DefaultDrop(item.getItem(), stack -> {
                item.setItem(stack);
                item.level().addFreshEntity(item);
            }));

            return false;
        }

        if (entity instanceof ExperienceOrb orb) {
            current.orbs.add(orb);

            return false;
        }

        return true;
    }

// ShifuEvents.addEntityGoesOn @26.1.1
    /**
     * 世界に入ろうとしている物を控えに移す。移したら false(呼ぶ側は世界に入れずに抜ける)。
     *
     * <p>{@code ServerLevel.addEntity} から呼ぶ。控えている最中でなければ
     * 何もしないので、プラグインを入れていないときに増える仕事は
     * 参照 1 つの比較。
     *
     * <p>落とし物は vanilla が作った {@link ItemEntity} をそのまま控える。
     * プラグインが触らなければ、あとで同じものを世界に入れるので、
     * 速度や向きも vanilla が決めたままになる。差し替えられた分だけ
     * {@code CraftEventFactory} が作り直す。経験値オーブも同じ。
     */
    public static boolean addEntityGoesOn(final Entity entity) {
        EntityEvents.shoulderAdding(entity);

        if (discardBlockDrops && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // BlockBreakEvent#setDropItems(false)。世界に入れずに捨てる(呼び手の addEntity は true を返す)
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> broken = blockDrops;

        if (broken != null && entity instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
            // 壊したブロックの落とし物。世界へは vanilla のとおり入れる。控えるのは「どれが出たか」だけで、発火はあとから。
            broken.add(dropped);
        }

        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        if (entity instanceof ItemEntity item) {
            current.drops.add(new Entity.DefaultDrop(item.getItem(), stack -> {
                item.setItem(stack);
                item.level().addFreshEntity(item);
            }));

            return false;
        }

        if (entity instanceof ExperienceOrb orb) {
            current.orbs.add(orb);

            return false;
        }

        return true;
    }

// ShifuEvents.addEntityGoesOn @1.20.4..1.21.1
    /**
     * 世界に入ろうとしている物を控えに移す。移したら false(呼ぶ側は世界に入れずに抜ける)。
     *
     * <p>{@code ServerLevel.addEntity} から呼ぶ。控えている最中でなければ
     * 何もしないので、プラグインを入れていないときに増える仕事は参照 1 つの比較。
     *
     * <p>落とし物は vanilla が作った {@link net.minecraft.world.entity.item.ItemEntity} を
     * そのまま控える。プラグインが触らなければ、あとで同じものを世界に入れるので、
     * 速度や向きも vanilla が決めたままになる。経験値オーブも同じ。
     */
    public static boolean addEntityGoesOn(final net.minecraft.world.entity.Entity entity) {
        if (discardBlockDrops && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // BlockBreakEvent#setDropItems(false)。世界に入れずに捨てる(呼び手の addEntity は true を返す)
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> broken = blockDrops;

        if (broken != null && entity instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
            // 壊したブロックの落とし物。**世界へは vanilla のとおり入れる。**
            // 控えるのは「どれが出たか」だけで、発火はあとから。
            broken.add(dropped);
        }

        final List<net.minecraft.world.entity.Entity> byBlock = brokenByBlock;

        if (byBlock != null
                && (entity instanceof net.minecraft.world.entity.item.ItemEntity
                        || entity instanceof ExperienceOrb)) {
            byBlock.add(entity);
        }

        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) {
            current.drops.add(new net.minecraft.world.entity.Entity.DefaultDrop(item.getItem(), stack -> {
                item.setItem(stack);
                item.level().addFreshEntity(item);
            }));

            return false;
        }

        if (entity instanceof ExperienceOrb orb) {
            current.orbs.add(orb);

            return false;
        }

        return true;
    }

// ShifuEvents.addEntityGoesOn @1.20.2
    /**
     * 世界に入ろうとしている物を控えに移す。移したら false(呼ぶ側は世界に入れずに抜ける)。
     *
     * <p>{@code ServerLevel.addEntity} から呼ぶ。控えている最中でなければ
     * 何もしないので、プラグインを入れていないときに増える仕事は参照 1 つの比較。
     *
     * <p>落とし物は vanilla が作った {@link net.minecraft.world.entity.item.ItemEntity} を
     * そのまま控える。プラグインが触らなければ、あとで同じものを世界に入れるので、
     * 速度や向きも vanilla が決めたままになる。経験値オーブも同じ。
     */
    public static boolean addEntityGoesOn(final net.minecraft.world.entity.Entity entity) {
        if (discardBlockDrops && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // BlockBreakEvent#setDropItems(false)。世界に入れずに捨てる(呼び手の addEntity は true を返す)
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> broken = blockDrops;

        if (broken != null && entity instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
            // 壊したブロックの落とし物。**世界へは vanilla のとおり入れる。**
            // 控えるのは「どれが出たか」だけで、発火はあとから。
            broken.add(dropped);
        }

        final List<net.minecraft.world.entity.Entity> byBlock = brokenByBlock;

        // 1.20.2 の BlockBreakBlockEvent は経験値を持たないので、控えるのは落とし物だけ(オーブは vanilla のまま)
        if (byBlock != null && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            byBlock.add(entity);
        }

        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) {
            current.drops.add(new net.minecraft.world.entity.Entity.DefaultDrop(item.getItem(), stack -> {
                item.setItem(stack);
                item.level().addFreshEntity(item);
            }));

            return false;
        }

        if (entity instanceof ExperienceOrb orb) {
            current.orbs.add(orb);

            return false;
        }

        return true;
    }

// ShifuEvents.addEntityGoesOn @1.17.1..1.19.4
    /**
     * 世界に入ろうとしている物を控えに移す。移したら false(呼ぶ側は世界に入れずに抜ける)。
     *
     * <p>{@code ServerLevel.addEntity} から呼ぶ。控えている最中でなければ
     * 何もしないので、プラグインを入れていないときに増える仕事は参照 1 つの比較。
     *
     * <p>落とし物は vanilla が作った {@link net.minecraft.world.entity.item.ItemEntity} を
     * そのまま控える。プラグインが触らなければ、あとで同じものを世界に入れるので、
     * 速度や向きも vanilla が決めたままになる。経験値オーブも同じ。
     */
    public static boolean addEntityGoesOn(final net.minecraft.world.entity.Entity entity) {
        if (discardBlockDrops && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // BlockBreakEvent#setDropItems(false)。世界に入れずに捨てる(呼び手の addEntity は true を返す)
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> broken = blockDrops;

        if (broken != null && entity instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
            // 壊したブロックの落とし物。**世界へは vanilla のとおり入れる。**
            // 控えるのは「どれが出たか」だけで、発火はあとから。
            broken.add(dropped);
        }

        final List<net.minecraft.world.entity.Entity> byBlock = brokenByBlock;

        if (byBlock != null && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // 1.19.4 の BlockBreakBlockEvent に経験値のフィールドは無いので、オーブは控えない
            byBlock.add(entity);
        }

        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) {
            current.drops.add(item);

            return false;
        }

        if (entity instanceof ExperienceOrb orb) {
            current.orbs.add(orb);

            return false;
        }

        return true;
    }

// ShifuEvents.addEntityGoesOn @1.20..1.20.1
    /**
     * 世界に入ろうとしている物を控えに移す。移したら false(呼ぶ側は世界に入れずに抜ける)。
     *
     * <p>{@code ServerLevel.addEntity} から呼ぶ。控えている最中でなければ
     * 何もしないので、プラグインを入れていないときに増える仕事は参照 1 つの比較。
     *
     * <p>落とし物は vanilla が作った {@link net.minecraft.world.entity.item.ItemEntity} を
     * そのまま控える。プラグインが触らなければ、あとで同じものを世界に入れるので、
     * 速度や向きも vanilla が決めたままになる。経験値オーブも同じ。
     */
    public static boolean addEntityGoesOn(final net.minecraft.world.entity.Entity entity) {
        if (discardBlockDrops && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // BlockBreakEvent#setDropItems(false)。世界に入れずに捨てる(呼び手の addEntity は true を返す)
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> broken = blockDrops;

        if (broken != null && entity instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
            // 壊したブロックの落とし物。**世界へは vanilla のとおり入れる。**
            // 控えるのは「どれが出たか」だけで、発火はあとから。
            broken.add(dropped);
        }

        final List<net.minecraft.world.entity.Entity> byBlock = brokenByBlock;

        // 1.20.2 の BlockBreakBlockEvent は経験値を持たないので、控えるのは落とし物だけ(オーブは vanilla のまま)
        if (byBlock != null && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            byBlock.add(entity);
        }

        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) {
            current.drops.add(item);

            return false;
        }

        if (entity instanceof ExperienceOrb orb) {
            current.orbs.add(orb);

            return false;
        }

        return true;
    }

// ShifuEvents.addEntityGoesOn @..1.17
    /**
     * 世界に入ろうとしている物を控えに移す。移したら false(呼ぶ側は世界に入れずに抜ける)。
     *
     * <p>{@code ServerLevel.addEntity} から呼ぶ。控えている最中でなければ
     * 何もしないので、プラグインを入れていないときに増える仕事は参照 1 つの比較。
     *
     * <p>落とし物は vanilla が作った {@link net.minecraft.world.entity.item.ItemEntity} を
     * そのまま控える。プラグインが触らなければ、あとで同じものを世界に入れるので、
     * 速度や向きも vanilla が決めたままになる。経験値オーブも同じ。
     */
    public static boolean addEntityGoesOn(final net.minecraft.world.entity.Entity entity) {
        if (discardBlockDrops && entity instanceof net.minecraft.world.entity.item.ItemEntity) {
            // BlockBreakEvent#setDropItems(false)。世界に入れずに捨てる(呼び手の addEntity は true を返す)
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> broken = blockDrops;

        if (broken != null && entity instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
            // 壊したブロックの落とし物。**世界へは vanilla のとおり入れる。**
            // 控えるのは「どれが出たか」だけで、発火はあとから。
            broken.add(dropped);
        }

        final DeathCapture current = capture;

        if (current == null) {
            return true;
        }

        if (entity instanceof net.minecraft.world.entity.item.ItemEntity item) {
            current.drops.add(item);

            return false;
        }

        if (entity instanceof ExperienceOrb orb) {
            current.orbs.add(orb);

            return false;
        }

        return true;
    }

// ShifuEvents.endCapture @1.21.3..1.21.11
    /** 控えを閉じて返す。渡された落とし物の控えと食い違っていたら、それが見つかるまで戻す。 */
    private static DeathCapture endCapture(final List<Entity.DefaultDrop> drops) {
        DeathCapture current = capture;

        while (current != null && current.drops != drops) {
            current = current.previous;
        }

        capture = current == null ? null : current.previous;

        return current;
    }

// ShifuEvents.dropAllItems @1.21.3..1.21.11
    /**
     * 落とす物を実際に落とす。
     *
     * <p>プラグインが差し替えたものは Bukkit の側から、触っていないものは
     * vanilla が作った NMS の {@code ItemStack} のまま落とす({@code runConsumer} の判定)。
     *
     * <p>Paper の {@code CraftEventFactory} にも同じ形のメソッドがあるが、
     * 私有で、バージョンによって有ったり無かったりする(1.21.11 には無い)。
     * ここに置けばどのバージョンでも同じものを使える。
     */
    private static void dropAllItems(final List<Entity.DefaultDrop> drops,
            final java.util.function.Consumer<net.minecraft.world.item.ItemStack> fallback) {
        for (Entity.DefaultDrop drop : drops) {
            if (drop == null) {
                continue;
            }

            final org.bukkit.inventory.ItemStack stack = drop.stack();

            if (stack.isEmpty()) {
                continue;
            }

            drop.runConsumer(item -> fallback.accept(
                    org.bukkit.craftbukkit.inventory.CraftItemStack.unwrap(item)));
        }
    }

// ShifuEvents.dropAllItems @26.1.1..26.1.2
    /**
     * 落とす物を実際に落とす。
     *
     * <p>プラグインが差し替えたものは Bukkit の側から、触っていないものは
     * vanilla が作った NMS の {@code ItemStack} のまま落とす({@code runConsumer} の判定)。
     *
     * <p>Paper の {@code CraftEventFactory} にも同じ形のメソッドがあるが、
     * 私有で、バージョンによって有ったり無かったりする(1.21.11 と 26.1.2 には無い)。
     * ここに置けばどのバージョンでも同じものを使える。
     */
    private static void dropAllItems(final List<Entity.DefaultDrop> drops,
            final java.util.function.Consumer<net.minecraft.world.item.ItemStack> fallback) {
        for (Entity.DefaultDrop drop : drops) {
            if (drop == null) {
                continue;
            }

            final org.bukkit.inventory.ItemStack stack = drop.stack();

            if (stack.isEmpty()) {
                continue;
            }

            drop.runConsumer(item -> fallback.accept(
                    org.bukkit.craftbukkit.inventory.CraftItemStack.unwrap(item)));
        }
    }

// ShifuEvents.endCapture @26.1.1..
    /** 控えを閉じて返す。渡された落とし物の控えと食い違っていたら、それが見つかるまで戻す。 */
    private static DeathCapture endCapture(final List<Entity.DefaultDrop> drops) {
        DeathCapture current = capture;

        while (current != null && current.drops != drops) {
            current = current.previous;
        }

        capture = current == null ? null : current.previous;

        return current;
    }

// ShifuEvents.endCapture @1.20.2..1.21.1
    /** 控えを閉じて返す。渡された落とし物の控えと食い違っていたら、それが見つかるまで戻す。 */
    private static DeathCapture endCapture(final List<net.minecraft.world.entity.Entity.DefaultDrop> drops) {
        DeathCapture current = capture;

        while (current != null && current.drops != drops) {
            current = current.previous;
        }

        capture = current == null ? null : current.previous;

        return current;
    }

// ShifuEvents.endCapture @..1.20.1
    /** 控えを閉じて返す。渡された落とし物の控えと食い違っていたら、それが見つかるまで戻す。 */
    private static DeathCapture endCapture(final List<net.minecraft.world.entity.item.ItemEntity> drops) {
        DeathCapture current = capture;

        while (current != null && current.drops != drops) {
            current = current.previous;
        }

        capture = current == null ? null : current.previous;

        return current;
    }

// ShifuEvents.releaseExperience @1.21.6..
    /**
     * 控えた経験値オーブを世界へ出す。
     *
     * <p>プラグインが量を変えていなければ vanilla が作ったオーブをそのまま入れる。
     * 変えていれば作り直す。
     */
    private static void releaseExperience(final LivingEntity victim, final DeathCapture current, final int wanted) {
        if (wanted == current.experience()) {
            for (ExperienceOrb orb : current.orbs) {
                victim.level().addFreshEntity(orb);
            }

            for (Award award : current.awards) {
                ExperienceOrb.awardWithDirection((ServerLevel) victim.level(), award.pos(), award.direction(), award.value());
            }
        } else if (wanted > 0) {
            ExperienceOrb.award((ServerLevel) victim.level(), victim.position(), wanted);
        }
    }

// ShifuEvents.entityDeath @26.2..
    /**
     * 死亡。控えた落とし物を渡して発火し、プラグインが直したものを世界へ出す。
     *
     * <p><b>未対応:</b> 取り消しによる蘇生({@code setReviveHealth})。
     * vanilla の {@code die} は既に走り終えているので戻せない。取り消されたときは
     * 落とし物と経験値を vanilla のとおり世界に出す。
     *
     * <p>ゾンビが村人をゾンビ村人に変えた死亡({@link #killedEntity} から呼ぶ)も蘇生しない。ここに来たときは
     * vanilla の {@code killedEntity} が変身を済ませている。Paper は取り消されると {@code killedEntity} を呼ばないので、
     * 村人は変身せずに生き返る。変身のあとでは、出し済みの EntityTransformEvent と湧きのイベント、感染の音、
     * 変身を決めた乱数を戻せない。
     *
     * <p>ただし登録があれば、ゾンビが村人を殺した死亡(村人がゾンビ村人に変わりうるもの)は {@link #infectionDeathEvent} が
     * die の頭で出し、取り消されたら村人を生き返らせる(Paper と同じく変身しない)。取り消されなかったその死亡が
     * このあとここに来たときは、イベントを出さない。変身していなければイベントの落とし物と経験値をここで出し、ここで捕まえた分は捨てる。変身していれば(村人が世界から外れている)出さない。
     *
     * <p>落ちる経験値({@code setDroppedExp})は、vanilla が
     * {@code dropAllDeathLoot} の中で出したオーブを控えて、イベントの値と
     * 突き合わせてから出す。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:968}
     */
    public static void entityDeath(final ServerLevel level, final LivingEntity victim,
                                   final net.minecraft.world.damagesource.DamageSource source,
                                   final List<Entity.DefaultDrop> drops) {
        if (drops == null) {
            return;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return;
        }

        final int experience = current.experience();
        if (infectionFired == victim) {
            final org.bukkit.event.entity.EntityDeathEvent later = infectionEvent;
            final List<Entity.DefaultDrop> laterDrops = infectionDrops;
            final DeathCapture laterCapture = infectionCapture;
            final java.util.List<net.minecraft.world.entity.EquipmentSlot> laterCleared = infectionCleared;
            infectionFired = null;
            infectionEvent = null;
            infectionDrops = null;
            infectionCapture = null;
            infectionCleared = null;

            if (!victim.isRemoved()) {
                for (final net.minecraft.world.entity.EquipmentSlot slot : laterCleared) {
                    victim.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
                }

                victim.expToDrop = later.getDroppedExp();
                CraftEventFactory.dropAllItems(laterDrops, item -> victim.spawnAtLocation(level, item));
                releaseExperience(victim, laterCapture, later.getDroppedExp());
            }

            return;
        }

        org.bukkit.event.entity.EntityDeathEvent event = new org.bukkit.event.entity.EntityDeathEvent(
                (org.bukkit.entity.LivingEntity) victim.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience);
        CraftEventFactory.populateFields(victim, event);
        event.callEvent();

        if (infectionVictim == victim) {
            infectionEvent = event;
            infectionCapture = current;

            return;
        }

        if (event.isCancelled()) {
            CraftEventFactory.dropAllItems(drops, item -> victim.spawnAtLocation(level, item));
            releaseExperience(victim, current, experience);

            return;
        }

        victim.expToDrop = event.getDroppedExp();
        CraftEventFactory.dropAllItems(drops, item -> victim.spawnAtLocation(level, item));
        releaseExperience(victim, current, event.getDroppedExp());
    }

// ShifuEvents.dropAllItems @1.21.1
    /**
     * 落とす物を実際に落とす。
     *
     * <p>プラグインが差し替えたものは Bukkit の側から、触っていないものは
     * vanilla が作った NMS の {@code ItemStack} のまま落とす({@code runConsumer} の判定)。
     */
    private static void dropAllItems(final List<net.minecraft.world.entity.Entity.DefaultDrop> drops,
                                     final org.bukkit.World world, final org.bukkit.Location at) {
        for (final net.minecraft.world.entity.Entity.DefaultDrop drop : drops) {
            if (drop == null || drop.stack() == null || drop.stack().getType() == org.bukkit.Material.AIR) {
                continue;
            }

            // 1.21.1 の DefaultDrop は Bukkit の側から落とす手を受け取る(Paper の CraftEventFactory と同じ形)
            drop.runConsumer(s -> world.dropItem(at, s));
        }
    }

// ShifuEvents.dropAllItems @1.20.2..1.21
    /**
     * 落とす物を実際に落とす。
     *
     * <p>プラグインが差し替えたものは Bukkit の側から、触っていないものは
     * vanilla が作った NMS の {@code ItemStack} のまま落とす({@code runConsumer} の判定)。
     */
    private static void dropAllItems(final List<net.minecraft.world.entity.Entity.DefaultDrop> drops,
                                     final org.bukkit.World world, final org.bukkit.Location at) {
        for (final net.minecraft.world.entity.Entity.DefaultDrop drop : drops) {
            if (drop == null || drop.stack() == null || drop.stack().getType() == org.bukkit.Material.AIR) {
                continue;
            }

            drop.runConsumer(world, at);
        }
    }

// ShifuEvents.dropAllItems @1.20..1.20.1
    /**
     * 落とす物を実際に落とす。
     *
     * <p>プラグインが並びに残したものは vanilla が作った {@code ItemEntity} をそのまま
     * 世界へ入れる。中身を書き換えられていても、{@code asCraftMirror} は同じ
     * NMS の {@code ItemStack} を指しているので、書き換えはその物に載っている。
     * 差し替えられた物と足された物だけ Bukkit の側から落とす。
     * 1.20.1 の Paper に Entity.DefaultDrop は無い(1.20.2 から)ので、1.19.4 と同じ形。
     *
     * @param mirrors 発火の前に作った控え。並びは {@code drops} と同じ
     * @param wanted イベントが返した並び
     */
    private static void dropAllItems(final List<net.minecraft.world.entity.item.ItemEntity> drops,
                                     final List<org.bukkit.inventory.ItemStack> mirrors,
                                     final List<org.bukkit.inventory.ItemStack> wanted,
                                     final org.bukkit.World world, final org.bukkit.Location at) {
        for (int i = 0; i < drops.size(); i++) {
            if (sameIn(wanted, mirrors.get(i))) {
                drops.get(i).level().addFreshEntity(drops.get(i));
            }
        }

        for (final org.bukkit.inventory.ItemStack stack : wanted) {
            if (stack == null || stack.getType() == org.bukkit.Material.AIR || sameIn(mirrors, stack)) {
                continue;
            }

            world.dropItem(at, stack);
        }
    }

// ShifuEvents.dropAllItems @..1.19.4
    /**
     * 落とす物を実際に落とす。
     *
     * <p>プラグインが並びに残したものは vanilla が作った {@code ItemEntity} をそのまま
     * 世界へ入れる。中身を書き換えられていても、{@code asCraftMirror} は同じ
     * NMS の {@code ItemStack} を指しているので、書き換えはその物に載っている。
     * 差し替えられた物と足された物だけ Bukkit の側から落とす。
     *
     * @param mirrors 発火の前に作った控え。並びは {@code drops} と同じ
     * @param wanted イベントが返した並び
     */
    private static void dropAllItems(final List<net.minecraft.world.entity.item.ItemEntity> drops,
                                     final List<org.bukkit.inventory.ItemStack> mirrors,
                                     final List<org.bukkit.inventory.ItemStack> wanted,
                                     final org.bukkit.World world, final org.bukkit.Location at) {
        for (int i = 0; i < drops.size(); i++) {
            if (sameIn(wanted, mirrors.get(i))) {
                drops.get(i).level.addFreshEntity(drops.get(i));
            }
        }

        for (final org.bukkit.inventory.ItemStack stack : wanted) {
            if (stack == null || stack.getType() == org.bukkit.Material.AIR || sameIn(mirrors, stack)) {
                continue;
            }

            world.dropItem(at, stack);
        }
    }

// ShifuEvents.sameIn @..1.20.1
    /** 同じ物が並びに入っているか。{@code equals} は中身の同じ別の物にも当たるので参照で見る。 */
    private static boolean sameIn(final List<org.bukkit.inventory.ItemStack> list,
                                  final org.bukkit.inventory.ItemStack stack) {
        for (final org.bukkit.inventory.ItemStack one : list) {
            if (one == stack) {
                return true;
            }
        }

        return false;
    }


// ShifuEvents.releaseExperience @1.20..1.21.1
    /**
     * 控えた経験値オーブを世界へ出す。
     *
     * <p>プラグインが量を変えていなければ vanilla が作ったオーブをそのまま入れる。
     * 変えていれば作り直す。
     */
    private static void releaseExperience(final LivingEntity victim, final DeathCapture current, final int wanted) {
        if (wanted == current.experience()) {
            for (ExperienceOrb orb : current.orbs) {
                victim.level().addFreshEntity(orb);
            }

            for (Award award : current.awards) {
                ExperienceOrb.award((ServerLevel) victim.level(), award.pos(), award.value());
            }
        } else if (wanted > 0) {
            ExperienceOrb.award((ServerLevel) victim.level(), victim.position(), wanted);
        }
    }

// ShifuEvents.releaseExperience @1.21.3..1.21.5
    /**
     * 控えた経験値オーブを世界へ出す。
     *
     * <p>プラグインが量を変えていなければ vanilla が作ったオーブをそのまま入れる。
     * 変えていれば作り直す。
     */
    private static void releaseExperience(final LivingEntity victim, final DeathCapture current, final int wanted) {
        if (wanted == current.experience()) {
            for (ExperienceOrb orb : current.orbs) {
                victim.level().addFreshEntity(orb);
            }

            for (Award award : current.awards) {
                ExperienceOrb.award((ServerLevel) victim.level(), award.pos(), award.value());
            }
        } else if (wanted > 0) {
            ExperienceOrb.award((ServerLevel) victim.level(), victim.position(), wanted);
        }
    }


// ShifuEvents.releaseExperience @1.17..1.19.4
    /**
     * 控えた経験値オーブを世界へ出す。
     *
     * <p>プラグインが量を変えていなければ vanilla が作ったオーブをそのまま入れる。
     * 変えていれば作り直す。
     */
    private static void releaseExperience(final LivingEntity victim, final DeathCapture current, final int wanted) {
        if (wanted == current.experience()) {
            for (ExperienceOrb orb : current.orbs) {
                victim.level.addFreshEntity(orb);
            }

            for (Award award : current.awards) {
                ExperienceOrb.award((ServerLevel) victim.level, award.pos(), award.value());
            }
        } else if (wanted > 0) {
            ExperienceOrb.award((ServerLevel) victim.level, victim.position(), wanted);
        }
    }


// ShifuEvents.releaseExperience @..1.16.5
    /**
     * 控えた経験値オーブを世界へ出す。
     *
     * <p>プラグインが量を変えていなければ vanilla が作ったオーブをそのまま入れる。
     * 変えていれば作り直す。
     */
    private static void releaseExperience(final LivingEntity victim, final DeathCapture current, final int wanted) {
        if (wanted == current.experience()) {
            for (ExperienceOrb orb : current.orbs) {
                victim.level.addFreshEntity(orb);
            }

            for (Award award : current.awards) {
                awardExperience((ServerLevel) victim.level, award.pos(), award.value());
            }
        } else if (wanted > 0) {
            awardExperience((ServerLevel) victim.level, victim.position(), wanted);
        }
    }

// ShifuEvents.entityDeath @1.21.3..26.1.2
    /**
     * 死亡。控えた落とし物を渡して発火し、プラグインが直したものを世界へ出す。
     *
     * <p><b>未対応:</b> 取り消しによる蘇生({@code setReviveHealth})。
     * vanilla の {@code die} は既に走り終えているので戻せない。取り消されたときは
     * 落とし物と経験値を vanilla のとおり世界に出す。
     *
     * <p>ゾンビが村人をゾンビ村人に変えた死亡({@link #killedEntity} から呼ぶ)も蘇生しない。ここに来たときは
     * vanilla の {@code killedEntity} が変身を済ませている。Paper は取り消されると {@code killedEntity} を呼ばないので、
     * 村人は変身せずに生き返る。変身のあとでは、出し済みの EntityTransformEvent と湧きのイベント、感染の音、
     * 変身を決めた乱数を戻せない。
     *
     * <p>ただし登録があれば、ゾンビが村人を殺した死亡(村人がゾンビ村人に変わりうるもの)は {@link #infectionDeathEvent} が
     * die の頭で出し、取り消されたら村人を生き返らせる(Paper と同じく変身しない)。取り消されなかったその死亡が
     * このあとここに来たときは、イベントを出さない。落とし物と経験値はイベントのすぐあとに出し終えているので、ここで捕まえた分は捨てる。
     *
     * <p>落ちる経験値({@code setDroppedExp})は、vanilla が
     * {@code dropAllDeathLoot} の中で出したオーブを控えて、イベントの値と
     * 突き合わせてから出す。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:968}
     */
    public static void entityDeath(final ServerLevel level, final LivingEntity victim,
                                   final net.minecraft.world.damagesource.DamageSource source,
                                   final List<Entity.DefaultDrop> drops) {
        if (drops == null) {
            return;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return;
        }

        final int experience = current.experience();
        if (infectionFired == victim) {
            infectionFired = null;

            return;
        }

        org.bukkit.event.entity.EntityDeathEvent event = new org.bukkit.event.entity.EntityDeathEvent(
                (org.bukkit.entity.LivingEntity) victim.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience);
        CraftEventFactory.populateFields(victim, event);
        event.callEvent();

        if (event.isCancelled() && infectionVictim == victim) {
            infectionEvent = event;

            return;
        }

        if (event.isCancelled()) {
            dropAllItems(drops, item -> victim.spawnAtLocation(level, item));
            releaseExperience(victim, current, experience);

            return;
        }

        victim.expToDrop = event.getDroppedExp();
        dropAllItems(drops, item -> victim.spawnAtLocation(level, item));
        releaseExperience(victim, current, event.getDroppedExp());
    }

// ShifuEvents.infectionVictim @1.21.3..
    /** {@link #infectionDeath} が控えた村人、捕まえている落とし物、死ぬ前の装備。{@link #infectionDeathEvent} が使う。 */
    private static LivingEntity infectionVictim;
// ShifuEvents.infectionDrops @1.21.3..
    private static List<Entity.DefaultDrop> infectionDrops;
// ShifuEvents.infectionEquipment @1.21.3..
    private static net.minecraft.world.item.ItemStack[] infectionEquipment;

// ShifuEvents.infectionEvent @1.21.3..26.1.2
    /** {@link #entityDeath} が {@link #infectionVictim} のイベントを返すフィールド。取り消されたときだけ入る。 */
    private static org.bukkit.event.entity.EntityDeathEvent infectionEvent;

// ShifuEvents.infectionEvent @26.2..
    /** {@link #entityDeath} が {@link #infectionVictim} のイベントを返すフィールド。取り消されなかったときは、あとで出す落とし物の控えにもなる。 */
    private static org.bukkit.event.entity.EntityDeathEvent infectionEvent;
// ShifuEvents.infectionCapture @26.2..
    private static DeathCapture infectionCapture;

// ShifuEvents.infectionCleared @26.2..
    /** 取り消されなかったときに戻した装備の場所。変身しなかったら {@link #entityDeath} が外す(Paper の postDeathEventTasks)。 */
    private static java.util.List<net.minecraft.world.entity.EquipmentSlot> infectionCleared;

// ShifuEvents.infectionLootTable @26.1.2..
    /**
     * 死ぬ前の村人の Mob.lootTable。vanilla の dropFromLootTable が空にするが、Paper はこのバージョンでは、死亡のイベントが
     * 取り消されたら空にしない。{@link #infectionDeathEvent} が取り消されたときに戻す。
     *
     */
    private static java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> infectionLootTable;

// ShifuEvents.infectionFired @1.21.3..
    /** {@link #infectionDeathEvent} が出し終えた村人。このあと vanilla の道で {@link #entityDeath} に来ても、もう出さない。 */
    private static LivingEntity infectionFired;

// ShifuEvents.infectionDeath @26.1.2..
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 1 段目。vanilla の {@code die} の頭。
     * ゾンビの {@code killedEntity} は村人をゾンビ村人に変えることがある。Paper はイベントを {@code killedEntity} と
     * die の頭の処理(awardKillScore、stopSleeping、名前付きの死亡のログなど)より前に出し、取り消されたらどれもしない。
     * 同じ順にするため、変身を試す死亡(殺した側がゾンビ、死んだのが村人、難易度がノーマルかハード)だけ、
     * ここで装備を控えて落とし物を捕まえ始める。呼び手はこのあと {@code dropAllDeathLoot} を呼んで
     * {@link #infectionDeathEvent} を呼ぶ。
     *
     *
     * @return 捕まえ始めたか。登録が無ければ false
     */
    public static boolean infectionDeath(final LivingEntity victim, final net.minecraft.world.entity.Entity killer) {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return false;
        }

        if (!(killer instanceof net.minecraft.world.entity.monster.zombie.Zombie) || !(victim instanceof net.minecraft.world.entity.npc.villager.Villager)
                || victim.level().getDifficulty() != net.minecraft.world.Difficulty.NORMAL
                && victim.level().getDifficulty() != net.minecraft.world.Difficulty.HARD) {
            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();
        infectionEquipment = new net.minecraft.world.item.ItemStack[slots.length];

        for (int i = 0; i < slots.length; i++) {
            infectionEquipment[i] = victim.getItemBySlot(slots[i]);
        }

        infectionVictim = victim;
        infectionDrops = beginDeathDrops();
        infectionLootTable = ((net.minecraft.world.entity.Mob) victim).lootTable;

        return true;
    }

// ShifuEvents.infectionDeath @1.21.11..26.1.1
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 1 段目。vanilla の {@code die} の頭。
     * ゾンビの {@code killedEntity} は村人をゾンビ村人に変えることがある。Paper はイベントを {@code killedEntity} と
     * die の頭の処理(awardKillScore、stopSleeping、名前付きの死亡のログなど)より前に出し、取り消されたらどれもしない。
     * 同じ順にするため、変身を試す死亡(殺した側がゾンビ、死んだのが村人、難易度がノーマルかハード)だけ、
     * ここで装備を控えて落とし物を捕まえ始める。呼び手はこのあと {@code dropAllDeathLoot} を呼んで
     * {@link #infectionDeathEvent} を呼ぶ。
     *
     *
     * @return 捕まえ始めたか。登録が無ければ false
     */
    public static boolean infectionDeath(final LivingEntity victim, final net.minecraft.world.entity.Entity killer) {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return false;
        }

        if (!(killer instanceof net.minecraft.world.entity.monster.zombie.Zombie) || !(victim instanceof net.minecraft.world.entity.npc.villager.Villager)
                || victim.level().getDifficulty() != net.minecraft.world.Difficulty.NORMAL
                && victim.level().getDifficulty() != net.minecraft.world.Difficulty.HARD) {
            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();
        infectionEquipment = new net.minecraft.world.item.ItemStack[slots.length];

        for (int i = 0; i < slots.length; i++) {
            infectionEquipment[i] = victim.getItemBySlot(slots[i]);
        }

        infectionVictim = victim;
        infectionDrops = beginDeathDrops();

        return true;
    }

// ShifuEvents.infectionDeath @1.21.3..1.21.10
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 1 段目。vanilla の {@code die} の頭。
     * ゾンビの {@code killedEntity} は村人をゾンビ村人に変えることがある。Paper はイベントを {@code killedEntity} と
     * die の頭の処理(awardKillScore、stopSleeping、名前付きの死亡のログなど)より前に出し、取り消されたらどれもしない。
     * 同じ順にするため、変身を試す死亡(殺した側がゾンビ、死んだのが村人、難易度がノーマルかハード)だけ、
     * ここで装備を控えて落とし物を捕まえ始める。呼び手はこのあと {@code dropAllDeathLoot} を呼んで
     * {@link #infectionDeathEvent} を呼ぶ。
     *
     *
     * @return 捕まえ始めたか。登録が無ければ false
     */
    public static boolean infectionDeath(final LivingEntity victim, final net.minecraft.world.entity.Entity killer) {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return false;
        }

        if (!(killer instanceof net.minecraft.world.entity.monster.Zombie) || !(victim instanceof net.minecraft.world.entity.npc.Villager)
                || victim.level().getDifficulty() != net.minecraft.world.Difficulty.NORMAL
                && victim.level().getDifficulty() != net.minecraft.world.Difficulty.HARD) {
            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();
        infectionEquipment = new net.minecraft.world.item.ItemStack[slots.length];

        for (int i = 0; i < slots.length; i++) {
            infectionEquipment[i] = victim.getItemBySlot(slots[i]);
        }

        infectionVictim = victim;
        infectionDrops = beginDeathDrops();

        return true;
    }

// ShifuEvents.infectionDeathEvent @26.2
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、装備を戻し、落とし物と経験値は控えておく。vanilla の {@code dropAllDeathLoot} が来たとき
     * (変身しなかったとき)に {@link #entityDeath} が出す(Paper はこのバージョンでは変身したら出さず、装備も外さない)。
     *
     * <p>落とし物を遅らせる所(Paper 26.2): paper-server@a2a42c5b1 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:987、paper-server@a2a42c5b1 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:824、装備を外すのも遅らせる: paper-server@a2a42c5b1 patches/sources/net/minecraft/world/entity/Mob.java.patch:306,319,335
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionEquipment = null;
        infectionEvent = null;
        infectionCapture = null;
        entityDeath(level, victim, source, infectionDrops);
        infectionVictim = null;
        final java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> lootTable = infectionLootTable;
        infectionLootTable = null;

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();
        final java.util.List<net.minecraft.world.entity.EquipmentSlot> cleared = new java.util.ArrayList<>();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
                cleared.add(slots[i]);
            }
        }

        final org.bukkit.event.entity.EntityDeathEvent event = infectionEvent;

        if (!event.isCancelled()) {
            infectionFired = victim;
            infectionCleared = cleared;

            return false;
        }

        infectionEvent = null;
        infectionDrops = null;
        infectionCapture = null;
        ((net.minecraft.world.entity.Mob) victim).lootTable = lootTable;
        victim.setHealth((float) event.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @26.3..
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、装備を戻し、落とし物と経験値は控えておく。vanilla の {@code dropAllDeathLoot} が来たとき
     * (変身しなかったとき)に {@link #entityDeath} が出す(Paper はこのバージョンでは変身したら出さず、装備も外さない)。
     *
     * <p>落とし物を遅らせる所(Paper 26.3): paper-server@e415f5e03 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:993、paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:823、装備を外すのも遅らせる: paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/Mob.java.patch:332,345,361
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionEquipment = null;
        infectionEvent = null;
        infectionCapture = null;
        entityDeath(level, victim, source, infectionDrops);
        infectionVictim = null;
        final java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> lootTable = infectionLootTable;
        infectionLootTable = null;

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();
        final java.util.List<net.minecraft.world.entity.EquipmentSlot> cleared = new java.util.ArrayList<>();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
                cleared.add(slots[i]);
            }
        }

        final org.bukkit.event.entity.EntityDeathEvent event = infectionEvent;

        if (!event.isCancelled()) {
            infectionFired = victim;
            infectionCleared = cleared;

            return false;
        }

        infectionEvent = null;
        infectionDrops = null;
        infectionCapture = null;
        ((net.minecraft.world.entity.Mob) victim).lootTable = lootTable;
        victim.setHealth((float) event.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @26.1.2
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 26.1.2): paper-server@e4e17fc90 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:993、取り消されなかったら装備を外す: paper-server@e4e17fc90 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:836,919
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;
        final java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> lootTable = infectionLootTable;
        infectionLootTable = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        ((net.minecraft.world.entity.Mob) victim).lootTable = lootTable;
        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.3
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.3): Paper-Server@5e54507af src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1014、取り消されなかったら装備を外す: Paper-Server@5e54507af src/main/java/net/minecraft/world/entity/LivingEntity.java:1834,1917
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.4
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.4): paper-server@12d8fe0be src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1014、取り消されなかったら装備を外す: paper-server@12d8fe0be patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:738,818
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.5
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.5): paper-server@39203a65e src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:874、取り消されなかったら装備を外す: paper-server@39203a65e patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:826,905
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.6
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.6): paper-server@4d854e66b src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:875、取り消されなかったら装備を外す: paper-server@4d854e66b patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:825,904
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.7
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.7): paper-server@e792779dd src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:885、取り消されなかったら装備を外す: paper-server@e792779dd patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:825,904
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.8
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.8): paper-server@29c8822d9 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:885、取り消されなかったら装備を外す: paper-server@29c8822d9 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:825,904
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.9
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.9): paper-server@0ff899dae src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:878、取り消されなかったら装備を外す: paper-server@0ff899dae patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:824,903
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.10
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.10): paper-server@8043efd4d src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:871、取り消されなかったら装備を外す: paper-server@8043efd4d patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:827,909
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.11
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.11): paper-server@c5eb0790f src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1003、取り消されなかったら装備を外す: paper-server@c5eb0790f patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:837,919
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @26.1.1
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 26.1.1): paper-server@77c0866f5 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:990、取り消されなかったら装備を外す: paper-server@77c0866f5 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:837,920
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final ServerLevel level,
                                              final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(level, victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDropped @1.21.3..
    /**
     * 取り消されなかった死亡で、vanilla の die が {@code dropAllDeathLoot} をもう一度呼ぶ直前(変身しなかったとき)。
     * {@link #infectionDeathEvent} が出し終えた村人なら true を返し、呼び手(entity.rules の rule)に飛ばさせる。
     * Paper は {@code dropAllDeathLoot} をイベントの前に 1 回だけ呼ぶ。2 回目の落とし物と経験値は捕まえて捨てていたが、
     * 装備を落とすかの乱数と戦利品の表の乱数(データパックで村人の表に中身を足したとき)をもう一度引き、
     * 2 回目に当たった装備を外していた。登録が無ければ {@link #infectionFired} は null で false。
     *
     */
    public static boolean infectionDropped(final LivingEntity victim) {
        return infectionFired == victim;
    }

// ShifuEvents.killedEntity @1.21.3..
    /**
     * EntityDeathEvent(殺した側の {@code killedEntity} が false を返した死亡。ゾンビが村人をゾンビ村人に変えたとき)。
     * vanilla の {@code die} は {@code killedEntity} が true のときだけ {@code dropAllDeathLoot} を呼ぶので、
     * {@link #entityDeath} の差し込みを通らない。Paper は EntityDeathEvent を {@code killedEntity} より前に出すので出る。
     * 落とし物は vanilla が出さないので空で出す。
     * 取り消しによる蘇生はしない({@link #entityDeath} と同じ)。
     *
     *
     * @return {@code killedEntity} の値をそのまま
     */
    public static boolean killedEntity(final boolean killed,
                                       final ServerLevel level,
                                       final LivingEntity victim,
                                       final net.minecraft.world.damagesource.DamageSource source) {
        if (killed || !listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return killed;
        }

        entityDeath(level, victim, source, beginDeathDrops());

        return killed;
    }


// ShifuEvents.awardExperience @..1.16.5
    /**
     * 経験値オーブを出す。1.16.5 に {@code ExperienceOrb.award} は無く、vanilla は呼ぶ側で
     * {@code getExperienceValue} で分けて 1 つずつ足す({@code LivingEntity.dropExperience} と同じ形)。
     */
    public static void awardExperience(final ServerLevel level, final net.minecraft.world.phys.Vec3 pos, int amount) {
        while (amount > 0) {
            final int value = ExperienceOrb.getExperienceValue(amount);
            amount -= value;
            level.addFreshEntity(new ExperienceOrb(level, pos.x, pos.y, pos.z, value));
        }
    }


// ShifuEvents.pendingDamage @..1.21.1
    /** {@link #entityDamageBefore} が発火して、まだ {@code actuallyHurt} に渡していないイベントと、その相手。 */
    private static org.bukkit.event.entity.EntityDamageEvent pendingDamage;

// ShifuEvents.pendingDamage @1.21.3..
    /** {@link #entityDamageBefore} が発火して、まだ {@code actuallyHurt} に渡していないイベントと、その相手。 */
    private static org.bukkit.event.entity.EntityDamageEvent pendingDamage;
    private static LivingEntity pendingDamaged;

// ShifuEvents.entityDamageBefore @26.3..
    /**
     * EntityDamageEvent。{@code hurtServer} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity, final ServerLevel level,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount < 0.0F ? 0.0F : amount;
        damage -= blockedDamage(entity, source, damage);

        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FREEZING) && entity.is(net.minecraft.tags.EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
            damage *= 5.0F;
        }

        if (source.is(net.minecraft.tags.DamageTypeTags.DAMAGES_HELMET) && !entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
            damage *= 0.75F;
        }

        if (Float.isNaN(damage) || Float.isInfinite(damage)) {
            damage = Float.MAX_VALUE;
        }

        if (entity.damageCooldownTime > 10.0F && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        final org.bukkit.event.entity.EntityDamageEvent event =
                CraftEventFactory.callNonLivingEntityDamageEvent(entity, source, damage, false);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @26.1.1..26.2
    /**
     * EntityDamageEvent。{@code hurtServer} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity, final ServerLevel level,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount < 0.0F ? 0.0F : amount;
        damage -= blockedDamage(entity, source, damage);

        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FREEZING) && entity.is(net.minecraft.tags.EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
            damage *= 5.0F;
        }

        if (source.is(net.minecraft.tags.DamageTypeTags.DAMAGES_HELMET) && !entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
            damage *= 0.75F;
        }

        if (Float.isNaN(damage) || Float.isInfinite(damage)) {
            damage = Float.MAX_VALUE;
        }

        if (entity.invulnerableTime > 10.0F && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        final org.bukkit.event.entity.EntityDamageEvent event =
                CraftEventFactory.callNonLivingEntityDamageEvent(entity, source, damage, false);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.21.3
    /**
     * EntityDamageEvent。{@code hurtServer} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch(hurtServer)、
     * CraftEventFactory.callNonLivingEntityDamageEvent(名前に反して中身は生死を問わない)
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity, final ServerLevel level,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount < 0.0F ? 0.0F : amount;
        damage -= blockedDamage(entity, source, damage);

        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FREEZING) && entity.getType().is(net.minecraft.tags.EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
            damage *= 5.0F;
        }

        if (source.is(net.minecraft.tags.DamageTypeTags.DAMAGES_HELMET) && !entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
            damage *= 0.75F;
        }

        if (Float.isNaN(damage) || Float.isInfinite(damage)) {
            damage = Float.MAX_VALUE;
        }

        if (entity.invulnerableTime > 10.0F && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        final org.bukkit.event.entity.EntityDamageEvent event =
                CraftEventFactory.callNonLivingEntityDamageEvent(entity, source, damage, false);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.21.4..1.21.11
    /**
     * EntityDamageEvent。{@code hurtServer} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity, final ServerLevel level,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount < 0.0F ? 0.0F : amount;
        damage -= blockedDamage(entity, source, damage);

        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FREEZING) && entity.getType().is(net.minecraft.tags.EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
            damage *= 5.0F;
        }

        if (source.is(net.minecraft.tags.DamageTypeTags.DAMAGES_HELMET) && !entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
            damage *= 0.75F;
        }

        if (Float.isNaN(damage) || Float.isInfinite(damage)) {
            damage = Float.MAX_VALUE;
        }

        if (entity.invulnerableTime > 10.0F && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        final org.bukkit.event.entity.EntityDamageEvent event =
                CraftEventFactory.callNonLivingEntityDamageEvent(entity, source, damage, false);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.20..1.21.1
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FREEZING) && entity.getType().is(net.minecraft.tags.EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
            damage *= 5.0F;
        }

        if (source.is(net.minecraft.tags.DamageTypeTags.DAMAGES_HELMET) && !entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
            damage *= 0.75F;
        }

        if ((float) entity.invulnerableTime > 10.0F && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        final org.bukkit.event.entity.EntityDamageEvent event =
                CraftEventFactory.callNonLivingEntityDamageEvent(entity, source, damage, false);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.19.4
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FREEZING) && entity.getType().is(net.minecraft.tags.EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
            damage *= 5.0F;
        }

        if (entity.invulnerableTime > 10.0F && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_COOLDOWN)) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        final org.bukkit.event.entity.EntityDamageEvent event =
                CraftEventFactory.callNonLivingEntityDamageEvent(entity, source, damage, false);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.17..1.18.2
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.18.2 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.19..1.19.3
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        // 1.19.3 の LivingEntity.hurt は凍えの 5 倍(1.19.4 から)も、無敵時間を越えるダメージの種類も持たない
        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.19.3 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @..1.14.4
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        // remove() 済みの実体には出さない。vanilla は removed を見ずに hurt を続けるので、発火だけを飛ばして
        // 続きは vanilla のまま走らせる。CraftBukkit は hurt の入口で dead(vanilla の removed)を見て、
        // イベントの前に false を返す。爆発は Paper がそもそも拾わない。
        // remove() した同じ tick のうちは、vanilla では実体がチャンクの一覧に残り、爆発に拾われる。
        // src/main/java/net/minecraft/server/Explosion.java:153
        if (entity.removed) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.18.2 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.15..1.15.1
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        // remove() 済みの実体には出さない。vanilla は removed を見ずに hurt を続けるので、発火だけを飛ばして
        // 続きは vanilla のまま走らせる。CraftBukkit は hurt の入口で dead(vanilla の removed)を見て、
        // イベントの前に false を返す。爆発は Paper がそもそも拾わない。
        // remove() した同じ tick のうちは、vanilla では実体がチャンクの一覧に残り、爆発に拾われる。
        // src/main/java/net/minecraft/server/Explosion.java:158
        if (entity.removed) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.18.2 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.15.2
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        // remove() 済みの実体には出さない。vanilla は removed を見ずに hurt を続けるので、発火だけを飛ばして
        // 続きは vanilla のまま走らせる。CraftBukkit は hurt の入口で dead(vanilla の removed)を見て、
        // イベントの前に false を返す。爆発は Paper がそもそも拾わない。
        // remove() した同じ tick のうちは、vanilla 1.15.2 では実体がチャンクの一覧に残り、爆発に拾われる。
        // src/main/java/net/minecraft/server/Explosion.java:159
        if (entity.removed) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.18.2 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.16.1
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        // remove() 済みの実体には出さない。vanilla は removed を見ずに hurt を続けるので、発火だけを飛ばして
        // 続きは vanilla のまま走らせる。CraftBukkit は hurt の入口で dead(vanilla の removed)を見て、
        // イベントの前に false を返す。爆発は Paper がそもそも拾わない。
        // remove() した同じ tick のうちは、vanilla 1.16.1 では実体がチャンクの一覧に残り、爆発に拾われる。
        // src/main/java/net/minecraft/server/Explosion.java:157
        if (entity.removed) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.18.2 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.16.2..1.16.4
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        // remove() 済みの実体には出さない。vanilla は removed を見ずに hurt を続けるので、発火だけを飛ばして
        // 続きは vanilla のまま走らせる。CraftBukkit は hurt の入口で dead(vanilla の removed)を見て、
        // イベントの前に false を返す。爆発は Paper がそもそも拾わない。
        // remove() した同じ tick のうちは、vanilla では実体がチャンクの一覧に残り、爆発に拾われる。
        // src/main/java/net/minecraft/server/Explosion.java:167
        if (entity.removed) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.18.2 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.entityDamageBefore @1.16.5
    /**
     * EntityDamageEvent。{@code hurt} で眠りを覚ます行の手前。
     *
     * <p>vanilla はこの先で、盾の耐久を減らし、盾で防いだ攻撃者を弾き(盾を割る)、兜の耐久を減らしてから
     * {@code actuallyHurt} を呼ぶ。以前は {@code actuallyHurt} の手前で発火していたので、取り消しても
     * それらと眠りの解除は済んでいた。Paper は盾の計算を dryRun で先に済ませて発火し、取り消しなら
     * 何もせずに抜ける。同じ形にするため、ここで vanilla と同じ式でダメージを先に求めて発火する。
     *
     * <p>{@code actuallyHurt} が呼ばれない場合(無敵時間中で前回以下)は発火しない(Paper と同じ)。
     * 取り消されなければイベントを控えて、{@code actuallyHurt} の手前で {@link #takeDamage} が渡す。
     *
     * <p><b>差分の内訳は載らない。</b> Paper は防具・耐性・吸収・受け流しの
     * 減衰を先に計算して {@code DamageModifier} ごとに詰め、減衰後の値を
     * {@code actuallyHurt} に渡す。Shifu は vanilla の {@code actuallyHurt} が
     * 中で減衰するのをそのままにするので、イベントに載るのは <b>減衰前</b>の
     * 素の値 1 つ({@code BASE})だけ。{@code getFinalDamage()} は
     * {@code getDamage()} と同じ値を返す。
     * {@code getDamage(DamageModifier.ARMOR)} などは 0。
     *
     *
     * @return vanilla の続きへ進んでよいか。取り消されたら false
     */
    public static boolean entityDamageBefore(
            final LivingEntity entity,
            final net.minecraft.world.damagesource.DamageSource source, final float amount) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return true;
        }

        // remove() 済みの実体には出さない。vanilla は removed を見ずに hurt を続けるので、発火だけを飛ばして
        // 続きは vanilla のまま走らせる。CraftBukkit は hurt の入口で dead(vanilla の removed)を見て、
        // イベントの前に false を返す。爆発は Paper がそもそも拾わない。
        // remove() した同じ tick のうちは、vanilla 1.16.5 では実体がチャンクの一覧に残り、爆発に拾われる。
        // src/main/java/net/minecraft/world/level/Explosion.java:198
        if (entity.removed) {
            return true;
        }

        float damage = amount;

        if (damage > 0.0F && entity.isDamageSourceBlocked(source)) {
            damage = 0.0F;
        }

        if (entity.invulnerableTime > 10.0F) {
            if (damage <= entity.lastHurt) {
                return true;
            }

            damage -= entity.lastHurt;
        }

        // 1.18.2 の handleNonLivingEntityDamageEvent は boolean しか返さないので、イベントそのものを返す
        // handleLivingEntityDamageEvent を使う。防具・抵抗・魔法・吸収の補正は actuallyHurt の中で出る値なので
        // 外からは出せない。渡しているのは BASE だけで、残りは 0 を置く。
        final com.google.common.base.Function<Double, Double> zero = value -> -0.0;
        final org.bukkit.event.entity.EntityDamageEvent event = CraftEventFactory.handleLivingEntityDamageEvent(
                entity, source, damage, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, zero, zero, zero, zero, zero, zero);

        if (event.isCancelled()) {
            return false;
        }

        pendingDamage = event;
        pendingDamaged = entity;

        return true;
    }

// ShifuEvents.blockedDamage @26.1.1..26.3
    /**
     * {@code applyItemBlocking} のうち、防いだ量を求める部分だけ。盾の耐久と攻撃者への反動
     * ({@code hurtBlockingItem}、{@code blockUsingItem})は通さない。Paper の dryRun と同じ。
     *
     */
    private static float blockedDamage(final LivingEntity entity, final net.minecraft.world.damagesource.DamageSource source,
                                       final float damage) {
        if (damage <= 0.0F) {
            return 0.0F;
        }

        final net.minecraft.world.item.ItemStack blockingWith = entity.getItemBlockingWith();

        if (blockingWith == null) {
            return 0.0F;
        }

        final net.minecraft.world.item.component.BlocksAttacks blocksAttacks =
                blockingWith.get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS);

        if (blocksAttacks == null || blocksAttacks.bypassedBy().map(t -> t.contains(source.typeHolder())).orElse(false)) {
            return 0.0F;
        }

        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow
                && arrow.getPierceLevel() > 0) {
            return 0.0F;
        }

        final net.minecraft.world.phys.Vec3 sourcePosition = source.getSourcePosition();
        final double angle;

        if (sourcePosition != null) {
            final net.minecraft.world.phys.Vec3 viewVector = entity.calculateViewVector(0.0F, entity.getYHeadRot());
            net.minecraft.world.phys.Vec3 vectorTo = sourcePosition.subtract(entity.position());
            vectorTo = new net.minecraft.world.phys.Vec3(vectorTo.x, 0.0, vectorTo.z).normalize();
            angle = Math.acos(vectorTo.dot(viewVector));
        } else {
            angle = (float) Math.PI;
        }

        return blocksAttacks.resolveBlockedDamage(source, damage, angle);
    }

// ShifuEvents.blockedDamage @1.21.11
    /**
     * {@code applyItemBlocking} のうち、防いだ量を求める部分だけ。盾の耐久と攻撃者への反動
     * ({@code hurtBlockingItem}、{@code blockUsingItem})は通さない。Paper の dryRun と同じ。
     *
     */
    private static float blockedDamage(final LivingEntity entity, final net.minecraft.world.damagesource.DamageSource source,
                                       final float damage) {
        if (damage <= 0.0F) {
            return 0.0F;
        }

        final net.minecraft.world.item.ItemStack blockingWith = entity.getItemBlockingWith();

        if (blockingWith == null) {
            return 0.0F;
        }

        final net.minecraft.world.item.component.BlocksAttacks blocksAttacks =
                blockingWith.get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS);

        if (blocksAttacks == null || blocksAttacks.bypassedBy().map(source::is).orElse(false)) {
            return 0.0F;
        }

        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow
                && arrow.getPierceLevel() > 0) {
            return 0.0F;
        }

        final net.minecraft.world.phys.Vec3 sourcePosition = source.getSourcePosition();
        final double angle;

        if (sourcePosition != null) {
            final net.minecraft.world.phys.Vec3 viewVector = entity.calculateViewVector(0.0F, entity.getYHeadRot());
            net.minecraft.world.phys.Vec3 vectorTo = sourcePosition.subtract(entity.position());
            vectorTo = new net.minecraft.world.phys.Vec3(vectorTo.x, 0.0, vectorTo.z).normalize();
            angle = Math.acos(vectorTo.dot(viewVector));
        } else {
            angle = (float) Math.PI;
        }

        return blocksAttacks.resolveBlockedDamage(source, damage, angle);
    }

// ShifuEvents.blockedDamage @1.21.5..1.21.10
    /**
     * {@code applyItemBlocking} のうち、防いだ量を求める部分だけ。盾の耐久と攻撃者への反動
     * ({@code hurtBlockingItem}、{@code blockUsingItem})は通さない。Paper の dryRun と同じ。
     *
     */
    private static float blockedDamage(final LivingEntity entity, final net.minecraft.world.damagesource.DamageSource source,
                                       final float damage) {
        if (damage <= 0.0F) {
            return 0.0F;
        }

        final net.minecraft.world.item.ItemStack blockingWith = entity.getItemBlockingWith();

        if (blockingWith == null) {
            return 0.0F;
        }

        final net.minecraft.world.item.component.BlocksAttacks blocksAttacks =
                blockingWith.get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS);

        if (blocksAttacks == null || blocksAttacks.bypassedBy().map(source::is).orElse(false)) {
            return 0.0F;
        }

        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow
                && arrow.getPierceLevel() > 0) {
            return 0.0F;
        }

        final net.minecraft.world.phys.Vec3 sourcePosition = source.getSourcePosition();
        final double angle;

        if (sourcePosition != null) {
            final net.minecraft.world.phys.Vec3 viewVector = entity.calculateViewVector(0.0F, entity.getYHeadRot());
            net.minecraft.world.phys.Vec3 vectorTo = sourcePosition.subtract(entity.position());
            vectorTo = new net.minecraft.world.phys.Vec3(vectorTo.x, 0.0, vectorTo.z).normalize();
            angle = Math.acos(vectorTo.dot(viewVector));
        } else {
            angle = (float) Math.PI;
        }

        return blocksAttacks.resolveBlockedDamage(source, damage, angle);
    }

// ShifuEvents.blockedDamage @1.21.3
    /**
     * 盾で防いだ量。1.21.4 の盾は全部防ぐか防がないかで、判定は {@code isDamageSourceBlocked}。
     * 盾の耐久({@code hurtCurrentlyUsedShield})は通さない。
     *
     * <p>読んだ位置(Paper 1.21.4): paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch(hurtServer)
     */
    private static float blockedDamage(final LivingEntity entity, final net.minecraft.world.damagesource.DamageSource source,
                                       final float damage) {
        return damage > 0.0F && entity.isDamageSourceBlocked(source) ? damage : 0.0F;
    }

// ShifuEvents.blockedDamage @1.21.4
    /**
     * 盾で防いだ量。1.21.4 の盾は全部防ぐか防がないかで、判定は {@code isDamageSourceBlocked}。
     * 盾の耐久({@code hurtCurrentlyUsedShield})は通さない。
     *
     */
    private static float blockedDamage(final LivingEntity entity, final net.minecraft.world.damagesource.DamageSource source,
                                       final float damage) {
        return damage > 0.0F && entity.isDamageSourceBlocked(source) ? damage : 0.0F;
    }

// ShifuEvents.blockedDamage @26.4.1..
    /**
     * {@code applyItemBlocking} のうち、防いだ量を求める部分だけ。盾の耐久と攻撃者への反動
     * ({@code hurtBlockingItem}、{@code blockUsingItem})は通さない。Paper の dryRun と同じ。
     *
     */
    private static float blockedDamage(final LivingEntity entity, final net.minecraft.world.damagesource.DamageSource source,
                                       final float damage) {
        if (damage <= 0.0F) {
            return 0.0F;
        }

        final net.minecraft.world.item.ItemStack blockingWith = entity.getItemBlockingWith();

        if (blockingWith == null) {
            return 0.0F;
        }

        final net.minecraft.world.item.component.BlocksAttacks blocksAttacks =
                blockingWith.get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS);

        if (blocksAttacks == null || blocksAttacks.bypassedBy().map(t -> t.contains(source.typeHolder())).orElse(false)) {
            return 0.0F;
        }

        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow
                && arrow.getPierceLevel() > 0) {
            return 0.0F;
        }

        final net.minecraft.world.phys.Vec3 sourcePosition = source.getSourcePosition();
        final double angle;

        if (sourcePosition != null) {
            final net.minecraft.world.phys.Vec3 viewVector = entity.calculateViewVector(0.0F, entity.getYHeadRot());
            net.minecraft.world.phys.Vec3 vectorTo = sourcePosition.subtract(entity.position());
            vectorTo = new net.minecraft.world.phys.Vec3(vectorTo.x, 0.0, vectorTo.z).normalize();
            angle = Math.acos(vectorTo.dot(viewVector));
        } else {
            angle = (float) Math.PI;
        }

        return blocksAttacks.resolveBlockedDamage(source, damage, angle).orElse(0.0F);
    }

// ShifuEvents.entityLand @26.4.1..
    /** EntityLandEvent。@return 着地の処理をしてよいか(Paper と同じく、距離が 0 以下に差し替えられたときもしない) */
    public static boolean entityLand(final Entity entity, final BlockPos pos) {
        final double distance = CraftEventFactory.callEntityLandEvent(entity.level(), pos, entity, entity.fallDistance);

        if (distance <= 0) {
            return false;
        }

        entity.fallDistance = distance;

        return true;
    }

    /**
     * {@link #entityDamageBefore} が控えたイベント。{@code actuallyHurt} の手前で読む。
     * 登録が無かった、または別の相手のものなら null で、呼ぶ側は vanilla の {@code actuallyHurt} を通す。
     */
    public static org.bukkit.event.entity.EntityDamageEvent takeDamage(final LivingEntity entity) {
        final org.bukkit.event.entity.EntityDamageEvent event = pendingDamage;

        if (event == null) {
            return null;
        }

        final LivingEntity damaged = pendingDamaged;
        pendingDamage = null;
        pendingDamaged = null;

        return damaged == entity ? event : null;
    }

    /**
     * 満腹度の変化。
     *
     * <p>{@link #entityRegainHealth} と同じで、登録が無ければ null。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1315}
     */
    public static FoodLevelChangeEvent foodLevelChange(
            final net.minecraft.world.entity.player.Player player, final int level) {
        if (!listening(FoodLevelChangeEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callFoodLevelChangeEvent(player, level);
    }

// ShifuEvents.cancelledExplosion @1.21.3..
    /** 取り消された爆発。{@code ServerLevel.explode} が続きの告知を飛ばすために見る。 */
    private static ServerExplosion cancelledExplosion;

// ShifuEvents.explode @1.21.9..
    /**
     * 爆発。{@code ServerExplosion.interactWithBlocks} で、壊す位置の並びが
     * 決まって並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     * @return 壊してよいか。取り消されたら false
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/world/level/ServerExplosion.java.patch:215}
     */
    public static boolean explode(final ServerExplosion explosion, final List<BlockPos> targetBlocks) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final ServerLevel level = explosion.level();
        final List<org.bukkit.block.Block> blockList = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        // Paper が ServerExplosion のコンストラクタで決めている既定の yield と同じ式
        float yield = explosion.getBlockInteraction() == net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY
                ? 1.0F / explosion.radius()
                : 1.0F;
        yield = Float.isFinite(yield) ? yield : 0.0F;

        final boolean cancelled;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            org.bukkit.event.entity.EntityExplodeEvent event = CraftEventFactory
                    .callEntityExplodeEvent(source, blockList, yield, explosion.getBlockInteraction());
            cancelled = event.isCancelled();
            result = event.blockList();
        } else {
            org.bukkit.block.Block block = CraftLocation.toBukkit(explosion.center(), level).getBlock();
            org.bukkit.event.block.BlockExplodeEvent event = CraftEventFactory
                    .callBlockExplodeEvent(block, block.getState(), blockList, yield, explosion.getBlockInteraction());
            cancelled = event.isCancelled();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        if (cancelled) {
            cancelledExplosion = explosion;
        }

        return !cancelled;
    }

// ShifuEvents.explode @1.21.3..1.21.8
    /**
     * 爆発。{@code ServerExplosion.interactWithBlocks} で、壊す位置の並びが
     * 決まって並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     * @return 壊してよいか。取り消されたら false
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/world/level/ServerExplosion.java.patch:215}
     */
    public static boolean explode(final ServerExplosion explosion, final List<BlockPos> targetBlocks) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final ServerLevel level = explosion.level();
        final List<org.bukkit.block.Block> blockList = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        // Paper が ServerExplosion のコンストラクタで決めている既定の yield と同じ式
        float yield = explosion.getBlockInteraction() == net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY
                ? 1.0F / explosion.radius()
                : 1.0F;
        yield = Float.isFinite(yield) ? yield : 0.0F;

        final boolean cancelled;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            org.bukkit.event.entity.EntityExplodeEvent event = CraftEventFactory
                    .callEntityExplodeEvent(source, blockList, yield, explosion.getBlockInteraction());
            cancelled = event.isCancelled();
            result = event.blockList();
        } else {
            org.bukkit.block.Block block = CraftLocation.toBukkit(explosion.center(), level.getWorld()).getBlock();
            org.bukkit.event.block.BlockExplodeEvent event = CraftEventFactory
                    .callBlockExplodeEvent(block, block.getState(), blockList, yield, explosion.getBlockInteraction());
            cancelled = event.isCancelled();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        if (cancelled) {
            cancelledExplosion = explosion;
        }

        return !cancelled;
    }

// ShifuEvents.explosionCancelled @1.21.3..
    /** その爆発が取り消されていたか。1 度読んだら消える。 */
    public static boolean explosionCancelled(final ServerExplosion explosion) {
        if (cancelledExplosion != explosion) {
            return false;
        }

        cancelledExplosion = null;

        return true;
    }
// @..1.21.1

    /** 取り消された爆発。{@code ServerLevel.explode} が続きの告知を飛ばすために見る。 */


// @end

    // ------------------------------------------------------------ プレイヤー

// ShifuEvents.playerJoin @1.16.5..
    /**
     * 参加。
     *
     * <p>取り消せないが、メッセージは差し替えられる。
     * 差し替えられていなければ true を返し、vanilla の告知をそのまま通す。
     * 差し替えられたときはここで送って false を返す。
     */
    public static boolean playerJoin(final ServerPlayer player, final Component message) {
        if (!listening(PlayerJoinEvent.getHandlerList())) {
            return true;
        }

        net.kyori.adventure.text.Component original = PaperAdventure.asAdventure(message);
        PlayerJoinEvent event = new PlayerJoinEvent(player.getBukkitEntity(), original);
        event.callEvent();

        return announce(player, original, event.joinMessage());
    }

// ShifuEvents.playerJoin @..1.16.4
    /**
     * 参加。
     *
     * <p>取り消せないが、メッセージは差し替えられる。
     * 差し替えられていなければ true を返し、vanilla の告知をそのまま通す。
     * 差し替えられたときはここで送って false を返す。
     */
    public static boolean playerJoin(final ServerPlayer player, final Component message) {
        if (!listening(PlayerJoinEvent.getHandlerList())) {
            return true;
        }

        final String original = org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(message);
        PlayerJoinEvent event = new PlayerJoinEvent(player.getBukkitEntity(), original);
        event.callEvent();

        return announce(player, original, event.getJoinMessage());
    }

// ShifuEvents.playerQuit @1.16.5..1.21.1,1.21.4..
    /**
     * 退出。
     *
     * <p>参加と同じで、取り消せないがメッセージは差し替えられる。
     */
    public static boolean playerQuit(final ServerPlayer player, final Component message) {
        // PlayerKickEvent で抜けたなら QuitReason.KICKED、退出の文を変えられていればそれを使う(Paper と同じ)。
        final boolean kicked = PlayerEvents.takeKicked(player);
        final net.kyori.adventure.text.Component kickLeave = PlayerEvents.takeKickLeave(player);
        net.kyori.adventure.text.Component original = PaperAdventure.asAdventure(message);
        final net.kyori.adventure.text.Component leave = kickLeave == null
                ? original
                : kickLeave.equals(net.kyori.adventure.text.Component.empty()) ? null : kickLeave;

        if (!listening(PlayerQuitEvent.getHandlerList())) {
            return kickLeave == null || announce(player, original, leave);
        }

        PlayerQuitEvent event = new PlayerQuitEvent(player.getBukkitEntity(), leave, kicked
                ? PlayerQuitEvent.QuitReason.KICKED : PlayerQuitEvent.QuitReason.DISCONNECTED);
        event.callEvent();

        return announce(player, original, event.quitMessage());
    }

// ShifuEvents.playerQuit @1.21.3
    /**
     * 退出。
     *
     * <p>参加と同じで、取り消せないがメッセージは差し替えられる。
     */
    public static boolean playerQuit(final ServerPlayer player, final Component message) {
        // PlayerKickEvent で抜けたなら QuitReason.KICKED、退出の文を変えられていればそれを使う(Paper と同じ)。
        // 読んだ位置(Paper 1.21.3): paper-server patches/sources/net/minecraft/server/players/PlayerList.java.patch(remove)
        final boolean kicked = PlayerEvents.takeKicked(player);
        final net.kyori.adventure.text.Component kickLeave = PlayerEvents.takeKickLeave(player);
        net.kyori.adventure.text.Component original = PaperAdventure.asAdventure(message);
        final net.kyori.adventure.text.Component leave = kickLeave == null
                ? original
                : kickLeave.equals(net.kyori.adventure.text.Component.empty()) ? null : kickLeave;

        if (!listening(PlayerQuitEvent.getHandlerList())) {
            return kickLeave == null || announce(player, original, leave);
        }

        PlayerQuitEvent event = new PlayerQuitEvent(player.getBukkitEntity(), leave, kicked
                ? PlayerQuitEvent.QuitReason.KICKED : PlayerQuitEvent.QuitReason.DISCONNECTED);
        event.callEvent();

        return announce(player, original, event.quitMessage());
    }

// ShifuEvents.playerQuit @1.16.4
    /**
     * 退出。
     *
     * <p>参加と同じで、取り消せないがメッセージは差し替えられる。
     */
    public static boolean playerQuit(final ServerPlayer player, final Component message) {
        // PlayerKickEvent で抜けたなら QuitReason.KICKED、退出の文を変えられていればそれを使う(Paper と同じ)。
        final boolean kicked = PlayerEvents.takeKicked(player);
        final String kickLeave = PlayerEvents.takeKickLeave(player);
        final String original = org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(message);
        final String leave = kickLeave == null ? original : kickLeave.isEmpty() ? null : kickLeave;

        if (!listening(PlayerQuitEvent.getHandlerList())) {
            return kickLeave == null || announce(player, original, leave);
        }

        PlayerQuitEvent event = new PlayerQuitEvent(player.getBukkitEntity(), leave, kicked
                ? PlayerQuitEvent.QuitReason.KICKED : PlayerQuitEvent.QuitReason.DISCONNECTED);
        event.callEvent();

        return announce(player, original, event.getQuitMessage());
    }

// ShifuEvents.playerQuit @..1.16.3
    /**
     * 退出。
     *
     * <p>参加と同じで、取り消せないがメッセージは差し替えられる。
     */
    public static boolean playerQuit(final ServerPlayer player, final Component message) {
        // PlayerKickEvent で退出の文を変えられていればそれを使う(Paper と同じ)。
        PlayerEvents.takeKicked(player);
        final String kickLeave = PlayerEvents.takeKickLeave(player);
        final String original = org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(message);
        final String leave = kickLeave == null ? original : kickLeave.isEmpty() ? null : kickLeave;

        if (!listening(PlayerQuitEvent.getHandlerList())) {
            return kickLeave == null || announce(player, original, leave);
        }

        // PlayerQuitEvent は QuitReason を受けない(1.16.4 から)
        PlayerQuitEvent event = new PlayerQuitEvent(player.getBukkitEntity(), leave);
        event.callEvent();

        return announce(player, original, event.getQuitMessage());
    }

// ShifuEvents.announce @1.20..
    /**
     * 差し替えられたメッセージを送る。
     *
     * <p>差し替えが無ければ true を返し、vanilla の告知にそのまま任せる。
     * vanilla 側は色付けなどを行うので、触られていないものを送り直すと
     * 見た目が変わってしまう。触られたかどうかは、渡した参照と
     * 同じものが返ってきたかで見る。プラグインが触らなければ同一。
     *
     * <p>消されていれば何も送らずに false。
     */
    private static boolean announce(final ServerPlayer player,
                                    final net.kyori.adventure.text.Component original,
                                    final net.kyori.adventure.text.Component replaced) {
        if (replaced == original) {
            return true;
        }

        if (replaced != null) {
            player.level().getServer().getPlayerList()
                    .broadcastSystemMessage(PaperAdventure.asVanilla(replaced), false);
        }

        return false;
    }

// ShifuEvents.announce @1.19.1..1.19.4
    /**
     * 差し替えられたメッセージを送る。
     *
     * <p>差し替えが無ければ true を返し、vanilla の告知にそのまま任せる。
     * vanilla 側は色付けなどを行うので、触られていないものを送り直すと
     * 見た目が変わってしまう。触られたかどうかは、渡した参照と
     * 同じものが返ってきたかで見る。プラグインが触らなければ同一。
     *
     * <p>消されていれば何も送らずに false。
     */
    private static boolean announce(final ServerPlayer player,
                                    final net.kyori.adventure.text.Component original,
                                    final net.kyori.adventure.text.Component replaced) {
        if (replaced == original) {
            return true;
        }

        if (replaced != null) {
            player.level.getServer().getPlayerList()
                    .broadcastSystemMessage(PaperAdventure.asVanilla(replaced), false);
        }

        return false;
    }

// ShifuEvents.announce @1.19
    /**
     * 差し替えられたメッセージを送る。
     *
     * <p>差し替えが無ければ true を返し、vanilla の告知にそのまま任せる。
     * vanilla 側は色付けなどを行うので、触られていないものを送り直すと
     * 見た目が変わってしまう。触られたかどうかは、渡した参照と
     * 同じものが返ってきたかで見る。プラグインが触らなければ同一。
     *
     * <p>消されていれば何も送らずに false。
     */
    private static boolean announce(final ServerPlayer player,
                                    final net.kyori.adventure.text.Component original,
                                    final net.kyori.adventure.text.Component replaced) {
        if (replaced == original) {
            return true;
        }

        if (replaced != null) {
            player.level.getServer().getPlayerList()
                    .broadcastSystemMessage(PaperAdventure.asVanilla(replaced), net.minecraft.network.chat.ChatType.SYSTEM);
        }

        return false;
    }

// ShifuEvents.announce @1.16.5..1.18.2
    /**
     * 差し替えられたメッセージを送る。
     *
     * <p>差し替えが無ければ true を返し、vanilla の告知にそのまま任せる。
     * vanilla 側は色付けなどを行うので、触られていないものを送り直すと
     * 見た目が変わってしまう。触られたかどうかは、渡した参照と
     * 同じものが返ってきたかで見る。プラグインが触らなければ同一。
     *
     * <p>消されていれば何も送らずに false。
     */
    private static boolean announce(final ServerPlayer player,
                                    final net.kyori.adventure.text.Component original,
                                    final net.kyori.adventure.text.Component replaced) {
        if (replaced == original) {
            return true;
        }

        if (replaced != null) {
            player.level.getServer().getPlayerList()
                    .broadcastMessage(PaperAdventure.asVanilla(replaced),
                            net.minecraft.network.chat.ChatType.SYSTEM, net.minecraft.Util.NIL_UUID);
        }

        return false;
    }

// ShifuEvents.announce @1.16.1..1.16.4
    /**
     * 差し替えられたメッセージを送る。
     *
     * <p>差し替えが無ければ true を返し、vanilla の告知にそのまま任せる。
     * vanilla 側は色付けなどを行うので、触られていないものを送り直すと
     * 見た目が変わってしまう。触られたかどうかは、渡した参照と
     * 同じものが返ってきたかで見る。プラグインが触らなければ同一。
     *
     * <p>消されていれば何も送らずに false。
     */
    private static boolean announce(final ServerPlayer player, final String original, final String replaced) {
        if (replaced == original) {
            return true;
        }

        // 1.16.4 の Paper と同じく、空の文は送らない。改行で分けた行ごとに送る
        if (replaced != null && !replaced.isEmpty()) {
            for (final Component line : org.bukkit.craftbukkit.util.CraftChatMessage.fromString(replaced)) {
                player.level.getServer().getPlayerList()
                        .broadcastMessage(line, net.minecraft.network.chat.ChatType.SYSTEM, net.minecraft.Util.NIL_UUID);
            }
        }

        return false;
    }

// ShifuEvents.announce @..1.15.2
    /**
     * 差し替えられたメッセージを送る。
     *
     * <p>差し替えが無ければ true を返し、vanilla の告知にそのまま任せる。
     * vanilla 側は色付けなどを行うので、触られていないものを送り直すと
     * 見た目が変わってしまう。触られたかどうかは、渡した参照と
     * 同じものが返ってきたかで見る。プラグインが触らなければ同一。
     *
     * <p>消されていれば何も送らずに false。
     */
    private static boolean announce(final ServerPlayer player, final String original, final String replaced) {
        if (replaced == original) {
            return true;
        }

        // 1.15.2 の CraftBukkit と同じく、空の文は送らない。改行で分けた行ごとに送る
        if (replaced != null && !replaced.isEmpty()) {
            for (final Component line : org.bukkit.craftbukkit.util.CraftChatMessage.fromString(replaced)) {
                player.level.getServer().getPlayerList().broadcastMessage(line);
            }
        }

        return false;
    }

// ShifuEvents.toggleFlight @1.17..1.21.1
    /**
     * PlayerToggleFlightEvent。飛行の切り替えの packet で、vanilla が書き換える直前。
     * 飛べない・変わらないなら発火しない(Paper と同じ)。取り消されたらクライアントに能力を送り直す。
     *
     * @return vanilla の代入へ進んでよいか
     */
    public static boolean toggleFlight(final ServerPlayer player, final boolean flying) {
        if (!listening(org.bukkit.event.player.PlayerToggleFlightEvent.getHandlerList())) {
            return true;
        }

        if (!player.getAbilities().mayfly || player.getAbilities().flying == flying) {
            return true;
        }

        if (new org.bukkit.event.player.PlayerToggleFlightEvent(player.getBukkitEntity(), flying).callEvent()) {
            return true;
        }

        player.onUpdateAbilities();

        return false;
    }

// ShifuEvents.toggleFlight @..1.16.5
    /**
     * PlayerToggleFlightEvent。飛行の切り替えの packet で、vanilla が書き換える直前。
     * 飛べない・変わらないなら発火しない(Paper と同じ)。取り消されたらクライアントに能力を送り直す。
     *
     * @return vanilla の代入へ進んでよいか
     */
    public static boolean toggleFlight(final ServerPlayer player, final boolean flying) {
        if (!listening(org.bukkit.event.player.PlayerToggleFlightEvent.getHandlerList())) {
            return true;
        }

        if (!player.abilities.mayfly || player.abilities.flying == flying) {
            return true;
        }

        if (new org.bukkit.event.player.PlayerToggleFlightEvent(player.getBukkitEntity(), flying).callEvent()) {
            return true;
        }

        player.onUpdateAbilities();

        return false;
    }

// ShifuEvents.playerDropItem @1.16.1..1.21.1
    /**
     * 手放し。{@code ServerPlayer.drop} で {@code ItemEntity} を作ったあと、
     * 世界に入れる直前。死んで落とす分では発火しない。
     *
     * <p>取り消されたら Paper と同じ手順で手元に戻す。
     *
     * @return 世界に入れてよいか
     */
    public static boolean playerDropItem(final ServerPlayer player,
                                         final net.minecraft.world.entity.item.ItemEntity entity,
                                         final boolean thrownFromHand) {
        if (player.isDeadOrDying()
                || !listening(org.bukkit.event.player.PlayerDropItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.entity.Item drop = (org.bukkit.entity.Item) entity.getBukkitEntity();

        if (new org.bukkit.event.player.PlayerDropItemEvent(bukkit, drop).callEvent()) {
            return true;
        }

        final org.bukkit.inventory.ItemStack inHand = bukkit.getInventory().getItemInMainHand();

        if (thrownFromHand && inHand.getAmount() == 0) {
            // 手に持っていた分を丸ごと落とした
            bukkit.getInventory().setItemInMainHand(drop.getItemStack());
        } else if (thrownFromHand && inHand.isSimilar(drop.getItemStack())
                && inHand.getAmount() < inHand.getMaxStackSize() && drop.getItemStack().getAmount() == 1) {
            // 1 個だけ落とした
            inHand.setAmount(inHand.getAmount() + 1);
            bukkit.getInventory().setItemInMainHand(inHand);
        } else {
            bukkit.getInventory().addItem(drop.getItemStack());
        }

        return false;
    }

// ShifuEvents.playerDropItem @..1.15.2
    /**
     * 手放し。{@code ServerPlayer.drop} で {@code ItemEntity} を作ったあと、
     * 世界に入れる直前。死んで落とす分では発火しない。
     *
     * <p>取り消されたら Paper と同じ手順で手元に戻す。
     *
     * @return 世界に入れてよいか
     */
    public static boolean playerDropItem(final ServerPlayer player,
                                         final net.minecraft.world.entity.item.ItemEntity entity,
                                         final boolean thrownFromHand) {
        if (player.getHealth() <= 0.0F
                || !listening(org.bukkit.event.player.PlayerDropItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.entity.Item drop = (org.bukkit.entity.Item) entity.getBukkitEntity();

        if (new org.bukkit.event.player.PlayerDropItemEvent(bukkit, drop).callEvent()) {
            return true;
        }

        final org.bukkit.inventory.ItemStack inHand = bukkit.getInventory().getItemInMainHand();

        if (thrownFromHand && inHand.getAmount() == 0) {
            // 手に持っていた分を丸ごと落とした
            bukkit.getInventory().setItemInMainHand(drop.getItemStack());
        } else if (thrownFromHand && inHand.isSimilar(drop.getItemStack())
                && inHand.getAmount() < inHand.getMaxStackSize() && drop.getItemStack().getAmount() == 1) {
            // 1 個だけ落とした
            inHand.setAmount(inHand.getAmount() + 1);
            bukkit.getInventory().setItemInMainHand(inHand);
        } else {
            bukkit.getInventory().addItem(drop.getItemStack());
        }

        return false;
    }

    // ------------------------------------------------------------ 移動

// ShifuEvents.playerMove @1.21.5..
    /**
     * 移動。
     *
     * <p>{@code handleMovePlayer} の中で、vanilla が
     * {@code player.absSnapTo(target...)} で位置を確定させる直前。
     * その時点で位置は {@code move()} で動いたあと、回転は動く前のまま。
     *
     * <p>Paper と同じく、発火の前に位置を packet を受ける前の場所へ戻し、
     * {@code from} は直前に発火した {@code to} か、そのあとのテレポートの行き先(接続が控えている)にする。
     * 1/256 ブロック・10 度に満たない動きでは発火しない。これも Paper と同じ。
     *
     * <p>取り消されたら packet を受ける前の場所へ戻すテレポートを送る。
     * {@code setTo} で行き先を変えられたら、そこへテレポートする。
     * どちらも vanilla の {@code absSnapTo(target...)} 以降は走らない。
     *
     * <p>乗り物に乗っている間の移動({@code handleMoveVehicle})では発火しない。
     * Paper はそこでプレイヤーを乗り物の位置へ動かす細工をしてから発火していて、
     * 細工そのものが vanilla の位置を変える。
     *
     * @return vanilla の {@code absSnapTo(target...)} へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:889}
     */
    public static boolean playerMove(final ServerGamePacketListenerImpl connection,
                                     final double startX, final double startY, final double startZ,
                                     final double targetX, final double targetY, final double targetZ,
                                     final float targetYRot, final float targetXRot) {
        final boolean moveListening = listening(PlayerMoveEvent.getHandlerList());

        // PlayerJumpEvent(生成した rule)と PlayerFailMoveEvent も、接続が控えている直前の位置を from に使う
        if (!moveListening
                && !listening(com.destroystokyo.paper.event.player.PlayerJumpEvent.getHandlerList())
                && !listening(io.papermc.paper.event.player.PlayerFailMoveEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;
        final float startYRot = player.getYRot();
        final float startXRot = player.getXRot();
        final Location from = connection.shifuMoveFrom(startX, startY, startZ, startYRot, startXRot);
        final Location to = new Location(player.level().getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);

        // 1 ピクセルに満たない動きで 40 回発火するのを防ぐ(Paper と同じ閾値)
        final double delta = net.minecraft.util.Mth.square(from.getX() - to.getX())
                + net.minecraft.util.Mth.square(from.getY() - to.getY())
                + net.minecraft.util.Mth.square(from.getZ() - to.getZ());
        final float deltaAngle = Math.abs(from.getYaw() - to.getYaw()) + Math.abs(from.getPitch() - to.getPitch());

        if (!(delta > 1f / 256 || deltaAngle > 10.0F) || player.isImmobile()) {
            return true;
        }

        connection.shifuRememberMove(to);

        if (!moveListening) {
            return true;
        }

        // 発火の前に packet を受ける前の場所へ戻す(Paper と同じ)
        player.absSnapTo(startX, startY, startZ, startYRot, startXRot);

        final Location oldTo = to.clone();
        final PlayerMoveEvent event = new PlayerMoveEvent(player.getBukkitEntity(), from, to);
        event.callEvent();

        if (event.isCancelled()) {
            connection.internalTeleport(from);

            return false;
        }

        if (!oldTo.equals(event.getTo())) {
            player.getBukkitEntity().teleport(event.getTo(), TeleportCause.PLUGIN);

            return false;
        }

        // イベントの中でプラグインがテレポートさせたなら、この packet の位置は使わない
        return from.equals(player.getBukkitEntity().getLocation()) || !connection.shifuTakeJustTeleported();
    }

// ShifuEvents.playerMove @1.21.3..1.21.4
    /**
     * 移動。
     *
     * <p>{@code handleMovePlayer} の中で、vanilla が
     * {@code player.absMoveTo(target...)} で位置を確定させる直前。
     * その時点で位置は {@code move()} で動いたあと、回転は動く前のまま。
     *
     * <p>Paper と同じく、発火の前に位置を packet を受ける前の場所へ戻し、
     * {@code from} は直前に発火した {@code to} か、そのあとのテレポートの行き先(接続が控えている)にする。
     * 1/256 ブロック・10 度に満たない動きでは発火しない。これも Paper と同じ。
     *
     * <p>取り消されたら packet を受ける前の場所へ戻すテレポートを送る。
     * {@code setTo} で行き先を変えられたら、そこへテレポートする。
     * どちらも vanilla の {@code absSnapTo(target...)} 以降は走らない。
     *
     * <p>乗り物に乗っている間の移動({@code handleMoveVehicle})では発火しない。
     * Paper はそこでプレイヤーを乗り物の位置へ動かす細工をしてから発火していて、
     * 細工そのものが vanilla の位置を変える。
     *
     * @return vanilla の {@code absSnapTo(target...)} へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:889}
     */
    public static boolean playerMove(final ServerGamePacketListenerImpl connection,
                                     final double startX, final double startY, final double startZ,
                                     final double targetX, final double targetY, final double targetZ,
                                     final float targetYRot, final float targetXRot) {
        final boolean moveListening = listening(PlayerMoveEvent.getHandlerList());

        // PlayerJumpEvent(生成した rule)と PlayerFailMoveEvent も、接続が控えている直前の位置を from に使う
        if (!moveListening
                && !listening(com.destroystokyo.paper.event.player.PlayerJumpEvent.getHandlerList())
                && !listening(io.papermc.paper.event.player.PlayerFailMoveEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;
        final float startYRot = player.getYRot();
        final float startXRot = player.getXRot();
        final Location from = connection.shifuMoveFrom(startX, startY, startZ, startYRot, startXRot);
        final Location to = new Location(player.level().getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);

        // 1 ピクセルに満たない動きで 40 回発火するのを防ぐ(Paper と同じ閾値)
        final double delta = net.minecraft.util.Mth.square(from.getX() - to.getX())
                + net.minecraft.util.Mth.square(from.getY() - to.getY())
                + net.minecraft.util.Mth.square(from.getZ() - to.getZ());
        final float deltaAngle = Math.abs(from.getYaw() - to.getYaw()) + Math.abs(from.getPitch() - to.getPitch());

        if (!(delta > 1f / 256 || deltaAngle > 10.0F) || player.isImmobile()) {
            return true;
        }

        connection.shifuRememberMove(to);

        if (!moveListening) {
            return true;
        }

        // 発火の前に packet を受ける前の場所へ戻す(Paper と同じ)
        player.absMoveTo(startX, startY, startZ, startYRot, startXRot);

        final Location oldTo = to.clone();
        final PlayerMoveEvent event = new PlayerMoveEvent(player.getBukkitEntity(), from, to);
        event.callEvent();

        if (event.isCancelled()) {
            connection.internalTeleport(from);

            return false;
        }

        if (!oldTo.equals(event.getTo())) {
            player.getBukkitEntity().teleport(event.getTo(), TeleportCause.PLUGIN);

            return false;
        }

        // イベントの中でプラグインがテレポートさせたなら、この packet の位置は使わない
        return from.equals(player.getBukkitEntity().getLocation()) || !connection.shifuTakeJustTeleported();
    }
// @..1.21.1


    // ------------------------------------------------------------ 移動
// @end

// ShifuEvents.playerMove @1.20.1..1.21.1
    /**
     * 移動。
     *
     * <p>{@code handleMovePlayer} の中で、vanilla が {@code absMoveTo(target...)} で
     * 位置を確定させる直前。その時点で位置は {@code move()} で動いたあと、
     * 回転は動く前のまま。
     *
     * <p>Paper と同じく、発火の前に位置を packet を受ける前の場所へ戻し、
     * {@code from} は直前に発火した {@code to} か、そのあとのテレポートの行き先(接続が控えている)にする。
     * 1/256 ブロック・10 度に満たない動きでは発火しない。これも Paper と同じ。
     *
     * <p>乗り物に乗っている間の移動では発火しない。Paper はそこでプレイヤーを
     * 乗り物の位置へ動かす細工をしてから発火していて、細工そのものが vanilla の位置を変える。
     *
     * @return vanilla の {@code absMoveTo(target...)} へ進んでよいか
     */
    public static boolean playerMove(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                     final double startX, final double startY, final double startZ,
                                     final double targetX, final double targetY, final double targetZ,
                                     final float targetYRot, final float targetXRot) {
        final boolean moveListening = listening(org.bukkit.event.player.PlayerMoveEvent.getHandlerList());

        // PlayerJumpEvent(生成した rule)と PlayerFailMoveEvent も、接続が控えている直前の位置を from に使う
        if (!moveListening
                && !listening(com.destroystokyo.paper.event.player.PlayerJumpEvent.getHandlerList())
                && !listening(io.papermc.paper.event.player.PlayerFailMoveEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;
        final float startYRot = player.getYRot();
        final float startXRot = player.getXRot();
        final org.bukkit.Location from = connection.shifuMoveFrom(startX, startY, startZ, startYRot, startXRot);
        final org.bukkit.Location to = new org.bukkit.Location(
                player.level().getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);

        // 1 ピクセルに満たない動きで 40 回発火するのを防ぐ(Paper と同じ閾値)
        final double delta = net.minecraft.util.Mth.square(from.getX() - to.getX())
                + net.minecraft.util.Mth.square(from.getY() - to.getY())
                + net.minecraft.util.Mth.square(from.getZ() - to.getZ());
        final float deltaAngle = Math.abs(from.getYaw() - to.getYaw()) + Math.abs(from.getPitch() - to.getPitch());

        if (!(delta > 1f / 256 || deltaAngle > 10.0F) || player.isImmobile()) {
            return true;
        }

        connection.shifuRememberMove(to);

        if (!moveListening) {
            return true;
        }

        // 発火の前に packet を受ける前の場所へ戻す(Paper と同じ)
        player.absMoveTo(startX, startY, startZ, startYRot, startXRot);

        final org.bukkit.Location oldTo = to.clone();
        final org.bukkit.event.player.PlayerMoveEvent event =
                new org.bukkit.event.player.PlayerMoveEvent(player.getBukkitEntity(), from, to);
        event.callEvent();

        if (event.isCancelled()) {
            connection.internalTeleport(from);

            return false;
        }

        if (!oldTo.equals(event.getTo())) {
            player.getBukkitEntity().teleport(event.getTo(), TeleportCause.PLUGIN);

            return false;
        }

        // イベントの中でプラグインがテレポートさせたなら、この packet の位置は使わない
        return from.equals(player.getBukkitEntity().getLocation()) || !connection.shifuTakeJustTeleported();
    }

// ShifuEvents.playerMove @1.20
    /**
     * 移動。
     *
     * <p>{@code handleMovePlayer} の中で、vanilla が {@code absMoveTo(target...)} で
     * 位置を確定させる直前。その時点で位置は {@code move()} で動いたあと、
     * 回転は動く前のまま。
     *
     * <p>Paper と同じく、発火の前に位置を packet を受ける前の場所へ戻し、
     * {@code from} は直前に発火した {@code to}(接続が控えている)にする。
     * 1/256 ブロック・10 度に満たない動きでは発火しない。これも Paper と同じ。
     *
     * <p>乗り物に乗っている間の移動では発火しない。Paper はそこでプレイヤーを
     * 乗り物の位置へ動かす細工をしてから発火していて、細工そのものが vanilla の位置を変える。
     *
     * @return vanilla の {@code absMoveTo(target...)} へ進んでよいか
     */
    public static boolean playerMove(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                     final double startX, final double startY, final double startZ,
                                     final double targetX, final double targetY, final double targetZ,
                                     final float targetYRot, final float targetXRot) {
        final boolean moveListening = listening(org.bukkit.event.player.PlayerMoveEvent.getHandlerList());

        if (!moveListening
                && !listening(com.destroystokyo.paper.event.player.PlayerJumpEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;
        final float startYRot = player.getYRot();
        final float startXRot = player.getXRot();
        final org.bukkit.Location from = connection.shifuMoveFrom(startX, startY, startZ, startYRot, startXRot);
        final org.bukkit.Location to = new org.bukkit.Location(
                player.level().getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);

        // 1 ピクセルに満たない動きで 40 回発火するのを防ぐ(Paper と同じ閾値)
        final double delta = net.minecraft.util.Mth.square(from.getX() - to.getX())
                + net.minecraft.util.Mth.square(from.getY() - to.getY())
                + net.minecraft.util.Mth.square(from.getZ() - to.getZ());
        final float deltaAngle = Math.abs(from.getYaw() - to.getYaw()) + Math.abs(from.getPitch() - to.getPitch());

        if (!(delta > 1f / 256 || deltaAngle > 10.0F) || player.isImmobile()) {
            return true;
        }

        connection.shifuRememberMove(to);

        if (!moveListening) {
            return true;
        }

        // 発火の前に packet を受ける前の場所へ戻す(Paper と同じ)
        player.absMoveTo(startX, startY, startZ, startYRot, startXRot);

        final org.bukkit.Location oldTo = to.clone();
        final org.bukkit.event.player.PlayerMoveEvent event =
                new org.bukkit.event.player.PlayerMoveEvent(player.getBukkitEntity(), from, to);
        event.callEvent();

        if (event.isCancelled()) {
            connection.internalTeleport(from);

            return false;
        }

        if (!oldTo.equals(event.getTo())) {
            player.getBukkitEntity().teleport(event.getTo(), TeleportCause.PLUGIN);

            return false;
        }

        // イベントの中でプラグインがテレポートさせたなら、この packet の位置は使わない
        return from.equals(player.getBukkitEntity().getLocation()) || !connection.shifuTakeJustTeleported();
    }

// ShifuEvents.playerMove @1.17..1.19.4
    /**
     * 移動。
     *
     * <p>{@code handleMovePlayer} の中で、vanilla が {@code absMoveTo(target...)} で
     * 位置を確定させる直前。その時点で位置は {@code move()} で動いたあと、
     * 回転は動く前のまま。
     *
     * <p>Paper と同じく、発火の前に位置を packet を受ける前の場所へ戻し、
     * {@code from} は直前に発火した {@code to}(接続が控えている)にする。
     * 1/256 ブロック・10 度に満たない動きでは発火しない。これも Paper と同じ。
     *
     * <p>乗り物に乗っている間の移動では発火しない。Paper はそこでプレイヤーを
     * 乗り物の位置へ動かす細工をしてから発火していて、細工そのものが vanilla の位置を変える。
     *
     * @return vanilla の {@code absMoveTo(target...)} へ進んでよいか
     */
    public static boolean playerMove(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                     final double startX, final double startY, final double startZ,
                                     final double targetX, final double targetY, final double targetZ,
                                     final float targetYRot, final float targetXRot) {
        final boolean moveListening = listening(org.bukkit.event.player.PlayerMoveEvent.getHandlerList());

        if (!moveListening
                && !listening(com.destroystokyo.paper.event.player.PlayerJumpEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;
        final float startYRot = player.getYRot();
        final float startXRot = player.getXRot();
        final org.bukkit.Location from = connection.shifuMoveFrom(startX, startY, startZ, startYRot, startXRot);
        final org.bukkit.Location to = new org.bukkit.Location(
                player.level.getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);

        // 1 ピクセルに満たない動きで 40 回発火するのを防ぐ(Paper と同じ閾値)
        final double delta = net.minecraft.util.Mth.square(from.getX() - to.getX())
                + net.minecraft.util.Mth.square(from.getY() - to.getY())
                + net.minecraft.util.Mth.square(from.getZ() - to.getZ());
        final float deltaAngle = Math.abs(from.getYaw() - to.getYaw()) + Math.abs(from.getPitch() - to.getPitch());

        if (!(delta > 1f / 256 || deltaAngle > 10.0F) || player.isImmobile()) {
            return true;
        }

        connection.shifuRememberMove(to);

        if (!moveListening) {
            return true;
        }

        // 発火の前に packet を受ける前の場所へ戻す(Paper と同じ)
        player.absMoveTo(startX, startY, startZ, startYRot, startXRot);

        final org.bukkit.Location oldTo = to.clone();
        final org.bukkit.event.player.PlayerMoveEvent event =
                new org.bukkit.event.player.PlayerMoveEvent(player.getBukkitEntity(), from, to);
        event.callEvent();

        if (event.isCancelled()) {
            connection.internalTeleport(from);

            return false;
        }

        if (!oldTo.equals(event.getTo())) {
            player.getBukkitEntity().teleport(event.getTo(), TeleportCause.PLUGIN);

            return false;
        }

        // イベントの中でプラグインがテレポートさせたなら、この packet の位置は使わない
        return from.equals(player.getBukkitEntity().getLocation()) || !connection.shifuTakeJustTeleported();
    }

// ShifuEvents.playerMove @..1.16.5
    /**
     * 移動。
     *
     * <p>{@code handleMovePlayer} の中で、vanilla が {@code absMoveTo(target...)} で
     * 位置を確定させる直前。その時点で位置は {@code move()} で動いたあと、
     * 回転は動く前のまま。
     *
     * <p>Paper と同じく、発火の前に位置を packet を受ける前の場所へ戻し、
     * {@code from} は直前に発火した {@code to}(接続が控えている)にする。
     * 1/256 ブロック・10 度に満たない動きでは発火しない。これも Paper と同じ。
     *
     * <p>乗り物に乗っている間の移動では発火しない。Paper はそこでプレイヤーを
     * 乗り物の位置へ動かす細工をしてから発火していて、細工そのものが vanilla の位置を変える。
     *
     * @return vanilla の {@code absMoveTo(target...)} へ進んでよいか
     */
    public static boolean playerMove(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                     final double startX, final double startY, final double startZ,
                                     final double targetX, final double targetY, final double targetZ,
                                     final float targetYRot, final float targetXRot) {
        final boolean moveListening = listening(org.bukkit.event.player.PlayerMoveEvent.getHandlerList());

        if (!moveListening
                && !listening(com.destroystokyo.paper.event.player.PlayerJumpEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;
        final float startYRot = player.yRot;
        final float startXRot = player.xRot;
        final org.bukkit.Location from = connection.shifuMoveFrom(startX, startY, startZ, startYRot, startXRot);
        final org.bukkit.Location to = new org.bukkit.Location(
                player.level.getWorld(), targetX, targetY, targetZ, targetYRot, targetXRot);

        // 1 ピクセルに満たない動きで 40 回発火するのを防ぐ(Paper と同じ閾値)
        final double dx = from.getX() - to.getX();
        final double dy = from.getY() - to.getY();
        final double dz = from.getZ() - to.getZ();
        final double delta = dx * dx + dy * dy + dz * dz;
        final float deltaAngle = Math.abs(from.getYaw() - to.getYaw()) + Math.abs(from.getPitch() - to.getPitch());

        if (!(delta > 1f / 256 || deltaAngle > 10.0F) || player.isImmobile()) {
            return true;
        }

        connection.shifuRememberMove(to);

        if (!moveListening) {
            return true;
        }

        // 発火の前に packet を受ける前の場所へ戻す(Paper と同じ)
        player.absMoveTo(startX, startY, startZ, startYRot, startXRot);

        final org.bukkit.Location oldTo = to.clone();
        final org.bukkit.event.player.PlayerMoveEvent event =
                new org.bukkit.event.player.PlayerMoveEvent(player.getBukkitEntity(), from, to);
        event.callEvent();

        if (event.isCancelled()) {
            connection.internalTeleport(from);

            return false;
        }

        if (!oldTo.equals(event.getTo())) {
            player.getBukkitEntity().teleport(event.getTo(), TeleportCause.PLUGIN);

            return false;
        }

        // イベントの中でプラグインがテレポートさせたなら、この packet の位置は使わない
        return from.equals(player.getBukkitEntity().getLocation()) || !connection.shifuTakeJustTeleported();
    }

// ShifuEvents.vehicleMove @1.15..1.19.4
    /**
     * PlayerMoveEvent(乗り物に乗っている間)。vanilla が乗り物を動かして、ぶつかったら戻す判定を
     * 済ませたあと({@code handleMoveVehicle})。中身は {@link #playerMove} と同じ。
     * Paper がプレイヤーを乗り物の位置へ動かす細工は使わないので、イベントの中で
     * {@code player.getLocation()} を読むと動く前の位置。
     *
     * <p>vanilla を続けないとき、プレイヤーがまだ同じ乗り物に乗っていれば(取り消されて
     * internalTeleport で戻った)、乗り物も動く前の位置へ戻して送る。vanilla がぶつかったときに
     * 戻すのと同じ 2 行。行き先を変えられたときは CraftPlayer.teleport が降ろすので戻さない。
     *
     * @return vanilla の続きへ進んでよいか
     */
    public static boolean vehicleMove(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                      final Entity vehicle,
                                      final double startX, final double startY, final double startZ,
                                      final double targetX, final double targetY, final double targetZ,
                                      final float targetYRot, final float targetXRot) {
        if (!listening(org.bukkit.event.player.PlayerMoveEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;

        if (playerMove(connection, player.getX(), player.getY(), player.getZ(),
                targetX, targetY, targetZ, targetYRot, targetXRot)) {
            return true;
        }

        if (player.getRootVehicle() == vehicle) {
            vehicle.absMoveTo(startX, startY, startZ, targetYRot, targetXRot);
            connection.send(new net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket(vehicle));
        }

        return false;
    }

// ShifuEvents.vehicleMove @..1.14.4
    /**
     * PlayerMoveEvent(乗り物に乗っている間)。vanilla が乗り物を動かして、ぶつかったら戻す判定を
     * 済ませたあと({@code handleMoveVehicle})。中身は {@link #playerMove} と同じ。
     * Paper がプレイヤーを乗り物の位置へ動かす細工は使わないので、イベントの中で
     * {@code player.getLocation()} を読むと動く前の位置。
     *
     * <p>vanilla を続けないとき、プレイヤーがまだ同じ乗り物に乗っていれば(取り消されて
     * internalTeleport で戻った)、乗り物も動く前の位置へ戻して送る。vanilla がぶつかったときに
     * 戻すのと同じ 2 行。行き先を変えられたときは CraftPlayer.teleport が降ろすので戻さない。
     *
     * @return vanilla の続きへ進んでよいか
     */
    public static boolean vehicleMove(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                      final Entity vehicle,
                                      final double startX, final double startY, final double startZ,
                                      final double targetX, final double targetY, final double targetZ,
                                      final float targetYRot, final float targetXRot) {
        if (!listening(org.bukkit.event.player.PlayerMoveEvent.getHandlerList())) {
            return true;
        }

        final ServerPlayer player = connection.player;

        if (playerMove(connection, player.x, player.y, player.z,
                targetX, targetY, targetZ, targetYRot, targetXRot)) {
            return true;
        }

        if (player.getRootVehicle() == vehicle) {
            vehicle.absMoveTo(startX, startY, startZ, targetYRot, targetXRot);
            connection.send(new net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket(vehicle));
        }

        return false;
    }

// ShifuEvents.restoreSelf @1.17..1.21.1
    /**
     * PlayerList.respawn の restoreFrom の代わり。CraftBukkit の respawn は新しい ServerPlayer を作らず
     * 同じオブジェクトを使い回すので、vanilla の {@code restoreFrom(自分)} は
     * {@code recipeBook.copyOverData(自分)} で states を clear してから読んで NPE になる
     * (CraftBukkit はその 1 行をコメントアウトしている。Shifu は vanilla の行を触らない)。
     * 同じオブジェクトならフィールドの写しは全部 no-op なので、効果のある 5 つだけを行う。
     *
     * <p>先頭の 1 行は restoreFrom の {@code gameMode.setGameModeForPlayer(今のモード, 前のモード)} の効果。
     * モードは同じなので、残る効果は能力の付け直し(サバイバルなら飛行を切る)だけ。
     * これが無いと、飛んでいるプレイヤーを別の世界へテレポートさせたとき飛行が残った。
     * setGameModeForPlayer は protected なので、中で呼んでいる {@code updatePlayerAbilities} を直接呼ぶ。
     */
    public static void restoreSelf(final ServerPlayer player) {
        player.gameMode.getGameModeForPlayer().updatePlayerAbilities(player.getAbilities());
        player.onUpdateAbilities();
        player.lastSentExp = -1;
        player.lastSentHealth = -1.0F;
        player.lastSentFood = -1;
    }

// ShifuEvents.restoreSelf @..1.16.5
    /**
     * PlayerList.respawn の restoreFrom の代わり。CraftBukkit の respawn は新しい ServerPlayer を作らず
     * 同じオブジェクトを使い回すので、vanilla の {@code restoreFrom(自分)} は
     * {@code recipeBook.copyOverData(自分)} で states を clear してから読んで NPE になる
     * (CraftBukkit はその 1 行をコメントアウトしている。Shifu は vanilla の行を触らない)。
     * 同じオブジェクトならフィールドの写しは全部 no-op なので、効果のある 5 つだけを行う。
     *
     * <p>先頭の 1 行は restoreFrom の {@code gameMode.setGameModeForPlayer(今のモード, 前のモード)} の効果。
     * モードは同じなので、残る効果は能力の付け直し(サバイバルなら飛行を切る)だけ。
     * これが無いと、飛んでいるプレイヤーを別の世界へテレポートさせたとき飛行が残った。
     * setGameModeForPlayer は protected なので、中で呼んでいる {@code updatePlayerAbilities} を直接呼ぶ。
     */
    public static void restoreSelf(final ServerPlayer player) {
        player.gameMode.getGameModeForPlayer().updatePlayerAbilities(player.abilities);
        player.onUpdateAbilities();
        player.lastSentExp = -1;
        player.lastSentHealth = -1.0F;
        player.lastSentFood = -1;
    }

    // ------------------------------------------------------------ テレポート

    /** 次に {@code connection.teleport} を通る相手のうち、発火しないもの。 */
    private static ServerPlayer silentTeleport;
// @1.16.5..

    // ------------------------------------------------------------ randomTeleport とコーラスフルーツ
// @end

// ShifuEvents.chorusEntity @1.16.5..
    /** {@link #chorusAttempt} が置いた、試している相手と理由。{@link #chorusStop} が取り消しの印を立てる。 */
    private static java.lang.ref.WeakReference<Entity> chorusEntity;

// ShifuEvents.chorusReason @1.16.5..
    private static TeleportCause chorusReason;

// ShifuEvents.chorusBroken @1.16.5..
    private static boolean chorusBroken;

// ShifuEvents.chorusAttempt @1.16.5..
    /**
     * コーラスフルーツが randomTeleport を呼ぶ直前。試す相手と理由を置く。
     * Paper は randomTeleport に理由を渡し、プレイヤーなら PlayerTeleportEvent の理由にする。登録が無ければ何もしない。
     *
     */
    public static void chorusAttempt(final Entity user, final TeleportCause reason) {
        if (!listening(PlayerTeleportEvent.getHandlerList())
                && !listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return;
        }

        chorusEntity = new java.lang.ref.WeakReference<>(user);
        chorusReason = reason;
    }

// ShifuEvents.chorusCancelled @1.16.5..
    /**
     * コーラスフルーツの繰り返しの頭。前の回の EntityTeleportEvent か PlayerTeleportEvent が取り消されていたら true。
     * Paper はそのとき、もう試さずに繰り返しを抜ける。最初の回は、前に食べたときの控えを消すだけ。
     *
     * @return 抜けるか。登録が無ければ控えが無く false
     */
    public static boolean chorusCancelled(final Entity user, final int attempt) {
        if (chorusEntity == null) {
            return false;
        }

        final boolean stop = chorusBroken && attempt > 0 && chorusEntity.get() == user;
        chorusEntity = null;
        chorusReason = null;
        chorusBroken = false;
        return stop;
    }

// ShifuEvents.chorusStop @1.16.5..
    /** randomTeleport のイベントが取り消された。{@link #chorusAttempt} が置いた相手なら、繰り返しを抜ける印を立てる。 */
    static void chorusStop(final Entity entity) {
        if (chorusEntity == null || chorusEntity.get() != entity) {
            return;
        }

        chorusBroken = true;
    }

// ShifuEvents.randomTeleportSilent @1.16.5..
    /**
     * randomTeleport の中で、vanilla がプレイヤーを動かす connection.teleport では発火しない印を置く。
     * Paper は行き先を確かめるあいだ setPos で動かすだけで、PlayerTeleportEvent は確かめが通ったあと 1 回だけ出す
     * ({@link #randomTeleportPlayer})。登録が無ければ何もしない。
     *
     */
    public static void randomTeleportSilent(final net.minecraft.world.entity.LivingEntity entity) {
        if (!(entity instanceof ServerPlayer) || !listening(PlayerTeleportEvent.getHandlerList())) {
            return;
        }

        silentTeleport = (ServerPlayer) entity;
    }

// ShifuEvents.randomTeleportPlayer @1.16.5..26.2
    /**
     * PlayerTeleportEvent(randomTeleport のプレイヤー。コーラスフルーツなど)。行き先を確かめたあと。
     * Paper は元の位置にいる状態で connection.teleport(..., 理由) から出し、取り消されたら移さない。
     * 通ればイベントの行き先へ internalTeleport で移す(Paper の connection.teleport も同じ)。
     * 取り消されたとき、back が true なら元の位置(getFrom)へ internalTeleport して、元の位置の packet を送る
     * (Paper の connection.teleport も同じ)。26.3 で使う。26.2 以下は呼び手の vanilla が元の位置へ teleportTo するので false。
     * 理由は {@link #chorusAttempt} が置いたもの。置かれていなければ UNKNOWN(Paper の 4 引数の randomTeleport と同じ)。
     * 取り消されたら {@link #chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
     *
     * @return 0 は登録が無い(呼び手は vanilla のまま)、1 は取り消された(元の位置にいる)、2 はイベントの行き先へ移した
     */
    public static int randomTeleportPlayer(final ServerPlayer player, final double fromX, final double fromY, final double fromZ,
                                           final double x, final double y, final double z, final boolean back) {
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return 0;
        }

        player.setPos(fromX, fromY, fromZ);
        final Location from = player.getBukkitEntity().getLocation();
        final TeleportCause reason = chorusEntity != null && chorusEntity.get() == player ? chorusReason : TeleportCause.UNKNOWN;
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from,
                new Location(from.getWorld(), x, y, z, from.getYaw(), from.getPitch()), reason);

        if (!event.callEvent() || event.getTo() == null) {
            chorusStop(player);

            if (back) {
                player.connection.internalTeleport(event.getFrom());
            }

            return 1;
        }

        player.connection.internalTeleport(event.getTo());
        return 2;
    }

// ShifuEvents.randomTeleportPlayer @26.3..
    /**
     * PlayerTeleportEvent(randomTeleport のプレイヤー。コーラスフルーツなど)。行き先を確かめたあと。
     * Paper は元の位置にいる状態で connection.teleport(..., 理由) から出し、取り消されたら移さない。
     * 通ればイベントの行き先へ internalTeleport で移す(Paper の connection.teleport も同じ)。
     * 取り消されたとき、back が true なら元の位置(getFrom)へ internalTeleport して、元の位置の packet を送る
     * (Paper の connection.teleport も同じ)。26.3 で使う。26.2 以下は呼び手の vanilla が元の位置へ teleportTo するので false。
     * 読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:994
     * 理由は {@link #chorusAttempt} が置いたもの。置かれていなければ UNKNOWN(Paper の 4 引数の randomTeleport と同じ)。
     * 取り消されたら {@link #chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
     *
     * @return 0 は登録が無い(呼び手は vanilla のまま)、1 は取り消された(元の位置にいる)、2 はイベントの行き先へ移した
     */
    public static int randomTeleportPlayer(final ServerPlayer player, final double fromX, final double fromY, final double fromZ,
                                           final double x, final double y, final double z, final boolean back) {
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return 0;
        }

        player.setPos(fromX, fromY, fromZ);
        final Location from = player.getBukkitEntity().getLocation();
        final TeleportCause reason = chorusEntity != null && chorusEntity.get() == player ? chorusReason : TeleportCause.UNKNOWN;
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from,
                new Location(from.getWorld(), x, y, z, from.getYaw(), from.getPitch()), reason);

        if (!event.callEvent() || event.getTo() == null) {
            chorusStop(player);

            if (back) {
                player.connection.internalTeleport(event.getFrom());
            }

            return 1;
        }

        player.connection.internalTeleport(event.getTo());
        return 2;
    }

// ShifuEvents.suppressTransition @..1.21.1
    /** 行き先を変えられた {@code teleportTo(ServerLevel, ...)} の、入れ子の呼び出しの相手。 */
    private static ServerPlayer suppressTransition;

// ShifuEvents.suppressTransition @1.21.3..
    /** 行き先を変えられた {@code teleport(transition)} の、入れ子の呼び出しの相手。 */
    private static ServerPlayer suppressTransition;

// ShifuEvents.redirectTransition @1.21.3..
    /** 行き先を変えられた {@code teleport(transition)} の、作り直した行き先。{@link #teleportRedirected} が取り出す。 */
    private static TeleportTransition redirectTransition;

    /**
     * 呼び出し側が先に置いた理由。vanilla の署名には理由を運ぶ引数が無い。
     *
     * <p>相手は弱い参照で持つ。コーラスフルーツは理由を置いたあと {@code randomTeleport} が
     * 失敗するとテレポートが起きないので、次に誰かがテレポートするまで、退出した
     * ServerPlayer もこのフィールドに残った。
     */
    private static java.lang.ref.WeakReference<Entity> causeEntity;
    private static TeleportCause cause;

    /**
     * 次のテレポートの理由を置く。
     *
     * <p>Paper はテレポートの署名を増やして理由を渡しているが、Shifu は
     * vanilla の署名を変えない。代わりに呼び出す直前で置いておき、
     * 発火するときに読む。登録が無ければ何もしない。
     */
    public static void teleportCause(final Entity entity, final TeleportCause reason) {
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return;
        }

        causeEntity = new java.lang.ref.WeakReference<>(entity);
        cause = reason;
    }

// ShifuEvents.silentTransition @1.21.3..1.21.9
    /**
     * 次の {@code teleport(transition)} と、その先の {@code connection.teleport} では発火しない。
     *
     * <p>1.21.9 の CraftPlayer.teleport は PlayerTeleportEvent を自分で出してから別の世界へ移す
     * (patches/adapter の CraftPlayer)。
     */
    public static void silentTransition(final ServerPlayer player) {
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return;
        }

        suppressTransition = player;
    }

// ShifuEvents.silentTeleport @..1.21.1
    /**
     * 次の {@code connection.teleport} では発火しない。
     *
     * <p>Paper が {@code internalTeleport} を使っている場所
     * (位置がずれたときの戻し、イベントの取り消し、リスポーン、ポータル)で使う。
     */
    public static void silentTeleport(final ServerGamePacketListenerImpl connection) {
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return;
        }

        silentTeleport = connection.player;
    }

// ShifuEvents.silentTeleport @1.21.3..
    /**
     * 次の {@code connection.teleport} では発火しない。
     *
     * <p>Paper が {@code internalTeleport} を使っている場所
     * (位置がずれたときの戻し、イベントの取り消し)で使う。
     */
    public static void silentTeleport(final ServerGamePacketListenerImpl connection) {
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return;
        }

        silentTeleport = connection.player;
    }

// ShifuEvents.takeCause @1.21.3..
    private static TeleportCause takeCause(final ServerPlayer player) {
        final TeleportCause placed = causeEntity != null && causeEntity.get() == player ? cause : null;
        causeEntity = null;
        cause = null;

        if (placed != null) {
            return placed;
        }

        final net.minecraft.world.entity.PortalProcessor portal = player.portalProcess;

        if (portal != null) {
            if (portal.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.NETHER_PORTAL)) {
                return TeleportCause.NETHER_PORTAL;
            }

            if (portal.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_PORTAL)) {
                return TeleportCause.END_PORTAL;
            }

            if (portal.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_GATEWAY)) {
                return TeleportCause.END_GATEWAY;
            }
        }

        return TeleportCause.UNKNOWN;
    }

// ShifuEvents.takeCause @..1.21.1
    /** 置かれた理由を読んで消す。その相手のものでなければ UNKNOWN。 */
    private static TeleportCause takeCause(final ServerPlayer player) {
        final TeleportCause placed = causeEntity != null && causeEntity.get() == player ? cause : null;
        causeEntity = null;
        cause = null;

        return placed != null ? placed : TeleportCause.UNKNOWN;
    }
// @1.15..1.16.4

    // ------------------------------------------------------------ コーラスフルーツ
// @end

// ShifuEvents.chorusPlayer @1.15..1.16.4
    /** {@link #chorusTeleport} が通したプレイヤーと、イベントの行き先。{@link #chorusZ} が受け取って消す。 */
    private static ServerPlayer chorusPlayer;
// ShifuEvents.chorusTo @1.15..1.16.4
    private static Location chorusTo;

// ShifuEvents.chorusTeleport @1.15..1.16.4
    /**
     * PlayerTeleportEvent(CHORUS_FRUIT)。コーラスフルーツが行き先の候補を決めた直後、乗り物から降ろす前。
     * Paper はこのバージョンでここで出し、取り消されたら試すのをやめ、行き先を変えられたらその行き先で randomTeleport を呼ぶ。
     * 行き先は {@link #chorusX} / {@link #chorusY} / {@link #chorusZ} で受け取る。
     *
     *
     * @return 取り消されたか(呼び手は試す繰り返しを抜ける)。登録が無いときとプレイヤー以外は false
     */
    public static boolean chorusTeleport(final net.minecraft.world.entity.LivingEntity user,
                                         final double x, final double y, final double z) {
        if (!(user instanceof ServerPlayer) || !listening(PlayerTeleportEvent.getHandlerList())) {
            return false;
        }

        final ServerPlayer player = (ServerPlayer) user;
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), player.getBukkitEntity().getLocation(),
                new Location(player.getBukkitEntity().getWorld(), x, y, z), TeleportCause.CHORUS_FRUIT);

        if (!event.callEvent()) {
            return true;
        }

        chorusPlayer = player;
        chorusTo = event.getTo();
        return false;
    }

// ShifuEvents.chorusX @1.15..1.16.4
    /** {@link #chorusTeleport} のあとの行き先の x。通したプレイヤーでなければ渡された値のまま。 */
    public static double chorusX(final net.minecraft.world.entity.LivingEntity user, final double x) {
        if (chorusPlayer != user) {
            return x;
        }

        return chorusTo.getX();
    }

// ShifuEvents.chorusY @1.15..1.16.4
    /** {@link #chorusTeleport} のあとの行き先の y。通したプレイヤーでなければ渡された値のまま。 */
    public static double chorusY(final net.minecraft.world.entity.LivingEntity user, final double y) {
        if (chorusPlayer != user) {
            return y;
        }

        return chorusTo.getY();
    }

// ShifuEvents.chorusZ @1.15..1.16.4
    /** {@link #chorusTeleport} のあとの行き先の z。通したプレイヤーでなければ渡された値のまま。受け取ったら控えを消す。 */
    public static double chorusZ(final net.minecraft.world.entity.LivingEntity user, final double z) {
        if (chorusPlayer != user) {
            return z;
        }

        final double to = chorusTo.getZ();
        chorusPlayer = null;
        chorusTo = null;
        return to;
    }

    // ------------------------------------------------------------ エンダーパール

    /** {@link #pearlLanding} が通したプレイヤーと、変えられた行き先(変わらなければ null)。 */
    private static ServerPlayer pearlPlayer;
    private static Location pearlTo;

// ShifuEvents.pearlLanding @1.21.3
    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側はどれも飛ばす。通ったら、続く vanilla の {@code teleport} では出さない。
     * 行き先が変えられたら、{@link #pearlRedirect} でその場所へ動かし直す。
     *
     *
     * @return 続けてよいか
     */
    public static boolean pearlLanding(final ServerPlayer player, final ServerLevel level, final Vec3 pos) {
        pearlPlayer = null;
        pearlTo = null;
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location from = player.getBukkitEntity().getLocation();
        final Location to = CraftLocation.toBukkit(pos, level.getWorld(), from.getYaw(), from.getPitch());
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from, to.clone(), TeleportCause.ENDER_PEARL);
        if (!event.callEvent()) {
            return false;
        }

        suppressTransition = player;
        pearlPlayer = player;
        pearlTo = to.equals(event.getTo()) ? null : event.getTo();
        return true;
    }

// ShifuEvents.pearlLanding @1.21.4..1.21.10
    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側はどれも飛ばす。通ったら、続く vanilla の {@code teleport} では出さない。
     * 行き先が変えられたら、{@link #pearlRedirect} でその場所へ動かし直す。
     *
     * <p>読んだ位置: paper-server/patches/sources/net/minecraft/world/entity/projectile/ThrownEnderpearl.java.patch(onHit)
     *
     * @return 続けてよいか
     */
    public static boolean pearlLanding(final ServerPlayer player, final ServerLevel level, final Vec3 pos) {
        pearlPlayer = null;
        pearlTo = null;
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location from = player.getBukkitEntity().getLocation();
        final Location to = CraftLocation.toBukkit(pos, level.getWorld(), from.getYaw(), from.getPitch());
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from, to.clone(), TeleportCause.ENDER_PEARL);
        if (!event.callEvent()) {
            return false;
        }

        suppressTransition = player;
        pearlPlayer = player;
        pearlTo = to.equals(event.getTo()) ? null : event.getTo();
        return true;
    }

// ShifuEvents.pearlLanding @1.21.11..
    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側はどれも飛ばす。通ったら、続く vanilla の {@code teleport} では出さない。
     * 行き先が変えられたら、{@link #pearlRedirect} でその場所へ動かし直す。
     *
     * <p>読んだ位置: paper-server/patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownEnderpearl.java.patch(onHit)
     *
     * @return 続けてよいか
     */
    public static boolean pearlLanding(final ServerPlayer player, final ServerLevel level, final Vec3 pos) {
        pearlPlayer = null;
        pearlTo = null;
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location from = player.getBukkitEntity().getLocation();
        final Location to = CraftLocation.toBukkit(pos, level.getWorld(), from.getYaw(), from.getPitch());
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from, to.clone(), TeleportCause.ENDER_PEARL);
        if (!event.callEvent()) {
            return false;
        }

        suppressTransition = player;
        pearlPlayer = player;
        pearlTo = to.equals(event.getTo()) ? null : event.getTo();
        return true;
    }

// ShifuEvents.pearlLanding @1.21
    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側は 3 つとも飛ばす。通ったら、続く vanilla の転移では出さない。
     * 行き先が変えられたら、{@link #pearlMove} が vanilla の転移の代わりにその場所へ 1 回で動かす。
     *
     *
     * @return 続けてよいか
     */
    public static boolean pearlLanding(final ServerPlayer player, final Entity pearl) {
        pearlPlayer = null;
        pearlTo = null;
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location from = player.getBukkitEntity().getLocation();
        final Location to = pearl.getBukkitEntity().getLocation();
        to.setPitch(from.getPitch());
        to.setYaw(from.getYaw());
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from, to.clone(), TeleportCause.ENDER_PEARL);
        if (!event.callEvent()) {
            return false;
        }

        silentTeleport = player;
        pearlPlayer = player;
        pearlTo = to.equals(event.getTo()) ? null : event.getTo();
        if (pearlTo != null && to.getWorld() == from.getWorld()) {
            // パールと同じ世界にいれば、Paper は connection.teleport で動かし、指された世界を見ない
            // (Paper 1.21: Paper-Server@15d8c54da src/main/java/net/minecraft/server/level/ServerPlayer.java:1340、
            // src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:1654)
            pearlTo = pearlTo.clone();
            pearlTo.setWorld(to.getWorld());
        }
        return true;
    }

// ShifuEvents.pearlLanding @1.21.1
    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側は 3 つとも飛ばす。通ったら、続く vanilla の転移では出さない。
     * 行き先が変えられたら、{@link #pearlMove} が vanilla の転移の代わりにその場所へ 1 回で動かす。
     *
     *
     * @return 続けてよいか
     */
    public static boolean pearlLanding(final ServerPlayer player, final Entity pearl) {
        pearlPlayer = null;
        pearlTo = null;
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location from = player.getBukkitEntity().getLocation();
        final Location to = pearl.getBukkitEntity().getLocation();
        to.setPitch(from.getPitch());
        to.setYaw(from.getYaw());
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from, to.clone(), TeleportCause.ENDER_PEARL);
        if (!event.callEvent()) {
            return false;
        }

        silentTeleport = player;
        pearlPlayer = player;
        pearlTo = to.equals(event.getTo()) ? null : event.getTo();
        if (pearlTo != null && to.getWorld() == from.getWorld()) {
            // パールと同じ世界にいれば、Paper は connection.teleport で動かし、指された世界を見ない
            // (Paper 1.21.1: Paper-Server@fb9c6c209 src/main/java/net/minecraft/server/level/ServerPlayer.java:1339、
            // src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:1725)
            pearlTo = pearlTo.clone();
            pearlTo.setWorld(to.getWorld());
        }
        return true;
    }

// ShifuEvents.pearlLanding @..1.20.6
    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側は 3 つとも飛ばす。通ったら、続く vanilla の転移では出さない。
     * 行き先が変えられたら、{@link #pearlMove} が vanilla の転移の代わりにその場所へ 1 回で動かす。
     *
     *
     * @return 続けてよいか
     */
    public static boolean pearlLanding(final ServerPlayer player, final Entity pearl) {
        pearlPlayer = null;
        pearlTo = null;
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location from = player.getBukkitEntity().getLocation();
        final Location to = pearl.getBukkitEntity().getLocation();
        to.setPitch(from.getPitch());
        to.setYaw(from.getYaw());
        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from, to.clone(), TeleportCause.ENDER_PEARL);
        if (!event.callEvent()) {
            return false;
        }

        silentTeleport = player;
        pearlPlayer = player;
        pearlTo = to.equals(event.getTo()) ? null : event.getTo();
        return true;
    }

// ShifuEvents.pearlRedirect @1.21.5..
    /** {@link #pearlLanding} で行き先が変えられていたら、その場所へ動かす(発火しない)。落下の 5 ダメージの前。 */
    public static void pearlRedirect(final ServerPlayer player) {
        if (pearlPlayer != player || pearlTo == null) {
            return;
        }

        final Location to = pearlTo;
        pearlTo = null;
        suppressTransition = player;
        player.teleport(new TeleportTransition(((CraftWorld) to.getWorld()).getHandle(), CraftLocation.toVec3(to), Vec3.ZERO,
                to.getYaw(), to.getPitch(), TeleportTransition.DO_NOTHING));
    }

// ShifuEvents.pearlRedirect @1.21.3..1.21.4
    /** {@link #pearlLanding} で行き先が変えられていたら、その場所へ動かす(発火しない)。落下の 5 ダメージの前。 */
    public static void pearlRedirect(final ServerPlayer player) {
        if (pearlPlayer != player || pearlTo == null) {
            return;
        }

        final Location to = pearlTo;
        pearlTo = null;
        suppressTransition = player;
        player.teleport(new TeleportTransition(((CraftWorld) to.getWorld()).getHandle(), CraftLocation.toVec3D(to), Vec3.ZERO,
                to.getYaw(), to.getPitch(), TeleportTransition.DO_NOTHING));
    }

// ShifuEvents.pearlLandingEnd @1.21.3..
    /** パールの着地の終わり。出さずに済ませた印と、転移の rule が置いた理由を外す。 */
    public static void pearlLandingEnd(final ServerPlayer player) {
        if (pearlPlayer != player) {
            return;
        }

        pearlPlayer = null;
        pearlTo = null;
        if (suppressTransition == player) {
            suppressTransition = null;
        }

        if (silentTeleport == player) {
            silentTeleport = null;
        }

        takeCause(player);
    }

// ShifuEvents.playerTeleport @26.3..
    /**
     * {@code ServerPlayer.teleport(TeleportTransition)} の入口。
     * 同じ世界の中でも別の世界へでも、ここを通る。
     *
     * <p>Paper と同じく、動かす前に発火する。取り消されたら null を返して
     * 呼ぶ側は何もせずに抜ける。行き先を変えられたら作り直した
     * {@code TeleportTransition} を返し、呼ぶ側は {@link #teleportRedirected} で自分を呼び直す。
     * 呼び直しでは発火しない。どちらでもなければ渡されたものをそのまま返す。
     *
     * <p>呼ぶ側は戻り値を局所変数に置かず、渡したものと同じかだけを見る。公式の
     * {@code teleport} にも TeleportTransition の引数があり、局所変数を足すと
     * MixinExtras の {@code @Local TeleportTransition} の候補が 2 つになる。
     *
     * <p>この先の {@code connection.teleport} でも発火しないよう印を付ける。
     * Paper はそこを {@code internalTeleport} に向け替えているが、
     * Shifu は vanilla の行を変えないので印で代える。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:740}
     */
    public static TeleportTransition playerTeleport(final ServerPlayer player, final TeleportTransition transition) {
        if (suppressTransition == player) {
            suppressTransition = null;
            silentTeleport = player;

            return transition;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return transition;
        }

        final TeleportCause reason = takeCause(player);
        final Location enter = player.getBukkitEntity().getLocation();
        final PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(
                PositionMoveRotation.of(player), PositionMoveRotation.of(transition), transition.relatives());
        final Location exit = CraftLocation.toBukkit(
                absolute.position(), transition.newLevel(), absolute.yRot(), absolute.xRot());
        // end gateway の中からなら PlayerTeleportEndGatewayEvent(PlayerTeleportEvent の子。同じ登録に届く)。
        // 読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch
        //   (gateway-specific teleport event)
        final PlayerTeleportEvent event;

        if (player.portalProcess != null
                && player.portalProcess.isSamePortal((net.minecraft.world.level.block.EndGatewayBlock) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                && player.level().getBlockEntity(player.portalProcess.getEntryPosition())
                        instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
            event = new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player.getBukkitEntity(),
                    enter, exit.clone(), new org.bukkit.craftbukkit.block.CraftEndGateway(player.level().getWorld(), gateway, true));
        } else {
            event = new PlayerTeleportEvent(player.getBukkitEntity(), enter, exit.clone(), reason);
        }

        event.callEvent();
        redirectTransition = null;

        if (event.isCancelled()) {
            return null;
        }

        silentTeleport = player;

        final Location to = event.getTo();

        if (to == null || to.equals(exit)) {
            return transition;
        }

        suppressTransition = player;
        redirectTransition = new TeleportTransition(
                ((CraftWorld) to.getWorld()).getHandle(),
                CraftLocation.toVec3(to),
                Vec3.ZERO,
                to.getYaw(),
                to.getPitch(),
                transition.missingRespawnBlock(),
                transition.asPassenger(),
                java.util.Set.of(),
                transition.postTeleportTransition());

        return redirectTransition;
    }

// ShifuEvents.playerTeleport @1.21.9..26.1.2
    /**
     * {@code ServerPlayer.teleport(TeleportTransition)} の入口。
     * 同じ世界の中でも別の世界へでも、ここを通る。
     *
     * <p>Paper と同じく、動かす前に発火する。取り消されたら null を返して
     * 呼ぶ側は何もせずに抜ける。行き先を変えられたら作り直した
     * {@code TeleportTransition} を返し、呼ぶ側は {@link #teleportRedirected} で自分を呼び直す。
     * 呼び直しでは発火しない。どちらでもなければ渡されたものをそのまま返す。
     *
     * <p>呼ぶ側は戻り値を局所変数に置かず、渡したものと同じかだけを見る。公式の
     * {@code teleport} にも TeleportTransition の引数があり、局所変数を足すと
     * MixinExtras の {@code @Local TeleportTransition} の候補が 2 つになる。
     *
     * <p>この先の {@code connection.teleport} でも発火しないよう印を付ける。
     * Paper はそこを {@code internalTeleport} に向け替えているが、
     * Shifu は vanilla の行を変えないので印で代える。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:740}
     */
    public static TeleportTransition playerTeleport(final ServerPlayer player, final TeleportTransition transition) {
        if (suppressTransition == player) {
            suppressTransition = null;
            silentTeleport = player;

            return transition;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return transition;
        }

        final TeleportCause reason = takeCause(player);
        final Location enter = player.getBukkitEntity().getLocation();
        final PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(
                PositionMoveRotation.of(player), PositionMoveRotation.of(transition), transition.relatives());
        final Location exit = CraftLocation.toBukkit(
                absolute.position(), transition.newLevel(), absolute.yRot(), absolute.xRot());
        // end gateway の中からなら PlayerTeleportEndGatewayEvent(PlayerTeleportEvent の子。同じ登録に届く)。
        // 読んだ位置: paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch
        //   (gateway-specific teleport event)
        final PlayerTeleportEvent event;

        if (player.portalProcess != null
                && player.portalProcess.isSamePortal((net.minecraft.world.level.block.EndGatewayBlock) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                && player.level().getBlockEntity(player.portalProcess.getEntryPosition())
                        instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
            event = new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player.getBukkitEntity(),
                    enter, exit.clone(), new org.bukkit.craftbukkit.block.CraftEndGateway(player.level().getWorld(), gateway));
        } else {
            event = new PlayerTeleportEvent(player.getBukkitEntity(), enter, exit.clone(), reason);
        }

        event.callEvent();
        redirectTransition = null;

        if (event.isCancelled()) {
            return null;
        }

        silentTeleport = player;

        final Location to = event.getTo();

        if (to == null || to.equals(exit)) {
            return transition;
        }

        suppressTransition = player;
        redirectTransition = new TeleportTransition(
                ((CraftWorld) to.getWorld()).getHandle(),
                CraftLocation.toVec3(to),
                Vec3.ZERO,
                to.getYaw(),
                to.getPitch(),
                transition.missingRespawnBlock(),
                transition.asPassenger(),
                java.util.Set.of(),
                transition.postTeleportTransition());

        return redirectTransition;
    }

// ShifuEvents.playerTeleport @26.2
    /**
     * {@code ServerPlayer.teleport(TeleportTransition)} の入口。
     * 同じ世界の中でも別の世界へでも、ここを通る。
     *
     * <p>Paper と同じく、動かす前に発火する。取り消されたら null を返して
     * 呼ぶ側は何もせずに抜ける。行き先を変えられたら作り直した
     * {@code TeleportTransition} を返し、呼ぶ側は {@link #teleportRedirected} で自分を呼び直す。
     * 呼び直しでは発火しない。どちらでもなければ渡されたものをそのまま返す。
     *
     * <p>呼ぶ側は戻り値を局所変数に置かず、渡したものと同じかだけを見る。公式の
     * {@code teleport} にも TeleportTransition の引数があり、局所変数を足すと
     * MixinExtras の {@code @Local TeleportTransition} の候補が 2 つになる。
     *
     * <p>この先の {@code connection.teleport} でも発火しないよう印を付ける。
     * Paper はそこを {@code internalTeleport} に向け替えているが、
     * Shifu は vanilla の行を変えないので印で代える。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:740}
     */
    public static TeleportTransition playerTeleport(final ServerPlayer player, final TeleportTransition transition) {
        if (suppressTransition == player) {
            suppressTransition = null;
            silentTeleport = player;

            return transition;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return transition;
        }

        final TeleportCause reason = takeCause(player);
        final Location enter = player.getBukkitEntity().getLocation();
        final PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(
                PositionMoveRotation.of(player), PositionMoveRotation.of(transition), transition.relatives());
        final Location exit = CraftLocation.toBukkit(
                absolute.position(), transition.newLevel(), absolute.yRot(), absolute.xRot());
        // end gateway の中からなら PlayerTeleportEndGatewayEvent(PlayerTeleportEvent の子。同じ登録に届く)。
        // 読んだ位置(Paper 26.2): paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch
        //   (gateway-specific teleport event)
        final PlayerTeleportEvent event;

        if (player.portalProcess != null
                && player.portalProcess.isSamePortal((net.minecraft.world.level.block.EndGatewayBlock) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                && player.level().getBlockEntity(player.portalProcess.getEntryPosition())
                        instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
            event = new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player.getBukkitEntity(),
                    enter, exit.clone(), new org.bukkit.craftbukkit.block.CraftEndGateway(player.level().getWorld(), gateway));
        } else {
            event = new PlayerTeleportEvent(player.getBukkitEntity(), enter, exit.clone(), reason);
        }

        event.callEvent();
        redirectTransition = null;

        if (event.isCancelled()) {
            return null;
        }

        silentTeleport = player;

        final Location to = event.getTo();

        if (to == null || to.equals(exit)) {
            return transition;
        }

        suppressTransition = player;
        redirectTransition = new TeleportTransition(
                ((CraftWorld) to.getWorld()).getHandle(),
                CraftLocation.toVec3(to),
                Vec3.ZERO,
                to.getYaw(),
                to.getPitch(),
                transition.missingRespawnBlock(),
                transition.asPassenger(),
                java.util.Set.of(),
                transition.postTeleportTransition());

        return redirectTransition;
    }

// ShifuEvents.playerTeleport @1.21.5..1.21.8
    /**
     * {@code ServerPlayer.teleport(TeleportTransition)} の入口。
     * 同じ世界の中でも別の世界へでも、ここを通る。
     *
     * <p>Paper と同じく、動かす前に発火する。取り消されたら null を返して
     * 呼ぶ側は何もせずに抜ける。行き先を変えられたら作り直した
     * {@code TeleportTransition} を返し、呼ぶ側は {@link #teleportRedirected} で自分を呼び直す。
     * 呼び直しでは発火しない。どちらでもなければ渡されたものをそのまま返す。
     *
     * <p>呼ぶ側は戻り値を局所変数に置かず、渡したものと同じかだけを見る。公式の
     * {@code teleport} にも TeleportTransition の引数があり、局所変数を足すと
     * MixinExtras の {@code @Local TeleportTransition} の候補が 2 つになる。
     *
     * <p>この先の {@code connection.teleport} でも発火しないよう印を付ける。
     * Paper はそこを {@code internalTeleport} に向け替えているが、
     * Shifu は vanilla の行を変えないので印で代える。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:740}
     */
    public static TeleportTransition playerTeleport(final ServerPlayer player, final TeleportTransition transition) {
        if (suppressTransition == player) {
            suppressTransition = null;
            silentTeleport = player;

            return transition;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return transition;
        }

        final TeleportCause reason = takeCause(player);
        final Location enter = player.getBukkitEntity().getLocation();
        final PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(
                PositionMoveRotation.of(player), PositionMoveRotation.of(transition), transition.relatives());
        final Location exit = CraftLocation.toBukkit(
                absolute.position(), transition.newLevel().getWorld(), absolute.yRot(), absolute.xRot());
        // end gateway の中からなら PlayerTeleportEndGatewayEvent(PlayerTeleportEvent の子。同じ登録に届く)。
        // 読んだ位置: paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch
        //   (gateway-specific teleport event)
        final PlayerTeleportEvent event;

        if (player.portalProcess != null
                && player.portalProcess.isSamePortal((net.minecraft.world.level.block.EndGatewayBlock) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                && player.level().getBlockEntity(player.portalProcess.getEntryPosition())
                        instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
            event = new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player.getBukkitEntity(),
                    enter, exit.clone(), new org.bukkit.craftbukkit.block.CraftEndGateway(player.level().getWorld(), gateway));
        } else {
            event = new PlayerTeleportEvent(player.getBukkitEntity(), enter, exit.clone(), reason);
        }

        event.callEvent();
        redirectTransition = null;

        if (event.isCancelled()) {
            return null;
        }

        silentTeleport = player;

        final Location to = event.getTo();

        if (to == null || to.equals(exit)) {
            return transition;
        }

        suppressTransition = player;
        redirectTransition = new TeleportTransition(
                ((CraftWorld) to.getWorld()).getHandle(),
                CraftLocation.toVec3(to),
                Vec3.ZERO,
                to.getYaw(),
                to.getPitch(),
                transition.missingRespawnBlock(),
                transition.asPassenger(),
                java.util.Set.of(),
                transition.postTeleportTransition());

        return redirectTransition;
    }

// ShifuEvents.playerTeleport @1.21.3..1.21.4
    /**
     * {@code ServerPlayer.teleport(TeleportTransition)} の入口。
     * 同じ世界の中でも別の世界へでも、ここを通る。
     *
     * <p>Paper と同じく、動かす前に発火する。取り消されたら null を返して
     * 呼ぶ側は何もせずに抜ける。行き先を変えられたら作り直した
     * {@code TeleportTransition} を返し、呼ぶ側は {@link #teleportRedirected} で自分を呼び直す。
     * 呼び直しでは発火しない。どちらでもなければ渡されたものをそのまま返す。
     *
     * <p>呼ぶ側は戻り値を局所変数に置かず、渡したものと同じかだけを見る。公式の
     * {@code teleport} にも TeleportTransition の引数があり、局所変数を足すと
     * MixinExtras の {@code @Local TeleportTransition} の候補が 2 つになる。
     *
     * <p>この先の {@code connection.teleport} でも発火しないよう印を付ける。
     * Paper はそこを {@code internalTeleport} に向け替えているが、
     * Shifu は vanilla の行を変えないので印で代える。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:740}
     */
    public static TeleportTransition playerTeleport(final ServerPlayer player, final TeleportTransition transition) {
        if (suppressTransition == player) {
            suppressTransition = null;
            silentTeleport = player;

            return transition;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return transition;
        }

        final TeleportCause reason = takeCause(player);
        final Location enter = player.getBukkitEntity().getLocation();
        final PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(
                PositionMoveRotation.of(player), PositionMoveRotation.of(transition), transition.relatives());
        final Location exit = CraftLocation.toBukkit(
                absolute.position(), transition.newLevel().getWorld(), absolute.yRot(), absolute.xRot());
        // end gateway の中からなら PlayerTeleportEndGatewayEvent(PlayerTeleportEvent の子。同じ登録に届く)。
        // 読んだ位置: paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch
        //   (gateway-specific teleport event)
        final PlayerTeleportEvent event;

        if (player.portalProcess != null
                && player.portalProcess.isSamePortal((net.minecraft.world.level.block.EndGatewayBlock) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                && player.level().getBlockEntity(player.portalProcess.getEntryPosition())
                        instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
            event = new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player.getBukkitEntity(),
                    enter, exit.clone(), new org.bukkit.craftbukkit.block.CraftEndGateway(player.level().getWorld(), gateway));
        } else {
            event = new PlayerTeleportEvent(player.getBukkitEntity(), enter, exit.clone(), reason);
        }

        event.callEvent();
        redirectTransition = null;

        if (event.isCancelled()) {
            return null;
        }

        silentTeleport = player;

        final Location to = event.getTo();

        if (to == null || to.equals(exit)) {
            return transition;
        }

        suppressTransition = player;
        redirectTransition = new TeleportTransition(
                ((CraftWorld) to.getWorld()).getHandle(),
                CraftLocation.toVec3D(to),
                Vec3.ZERO,
                to.getYaw(),
                to.getPitch(),
                transition.missingRespawnBlock(),
                transition.asPassenger(),
                java.util.Set.of(),
                transition.postTeleportTransition());

        return redirectTransition;
    }

// ShifuEvents.teleportRedirected @1.21.3..
    /**
     * {@link #playerTeleport} が渡されたものと違う値を返したときに呼ぶ。取り消しなら null、
     * 行き先を変えられたなら作り直した行き先で {@code teleport} を呼び直した結果を返す。
     */
    public static ServerPlayer teleportRedirected(final ServerPlayer player) {
        final TeleportTransition changed = redirectTransition;
        redirectTransition = null;

        return changed == null ? null : player.teleport(changed);
    }

// ShifuEvents.teleportFrom @1.21.3..
    /**
     * {@code connection.teleport(destination, relatives)} の入口。
     * 動かす前の場所を返す。発火しないときは null。
     *
     * <p>同じ世界の中のテレポートは全部ここを通る(コマンド、コーラスフルーツ、
     * 位置がずれたときの戻し、参加、リスポーン)。
     */
    public static Location teleportFrom(final ServerGamePacketListenerImpl connection) {
        final ServerPlayer player = connection.player;

        if (silentTeleport == player) {
            silentTeleport = null;

            return null;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return null;
        }

        return player.getBukkitEntity().getLocation();
    }

// ShifuEvents.playerTeleported @1.21.3..
    /**
     * {@code connection.teleport(destination, relatives)} の出口。
     * vanilla が位置を確定させて packet を送ったあと。
     *
     * <p>Shifu は vanilla の行を残すので、動かしてから発火する。
     * 取り消されたら元の場所へ、行き先を変えられたらそこへ、
     * もう 1 度(発火せずに)テレポートさせる。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171: 参加時など)。
     */
    public static void playerTeleported(final ServerGamePacketListenerImpl connection, final Location from) {
        // 行き先を控える(Paper の internalTeleport と同じく、次の PlayerMoveEvent と PlayerFailMoveEvent の from になる)
        connection.shifuRememberTeleport(connection.player.getX(), connection.player.getY(), connection.player.getZ(),
                connection.player.getYRot(), connection.player.getXRot());

        if (from == null) {
            return;
        }

        final ServerPlayer player = connection.player;
        final Location to = player.getBukkitEntity().getLocation();

        if (from.equals(to)) {
            return;
        }

        final PlayerTeleportEvent event = new PlayerTeleportEvent(player.getBukkitEntity(), from, to.clone(), takeCause(player));
        event.callEvent();

        if (event.isCancelled()) {
            connection.internalTeleport(from);

            return;
        }

        final Location changed = event.getTo();

        if (changed != null && !changed.equals(to)) {
            connection.internalTeleport(changed);
        }
    }

// ShifuEvents.playerChangedWorld @1.21.3..
    /** 別の世界へ移ったあと。Paper は {@code teleport(transition)} の末尾で発火する。 */
    public static void playerChangedWorld(final ServerPlayer player, final ServerLevel oldLevel) {
        if (!listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), oldLevel.getWorld()).callEvent();
    }

// ShifuEvents.pearlMove @1.21..1.21.1
    /**
     * パールの転移の文の前。{@link #pearlLanding} が通したプレイヤーなら、続く vanilla の転移では出さない印を付ける。
     * 行き先が変えられていなければ true を返し、呼ぶ側は vanilla の転移へ進む。変えられていたら、その場所へ出さずに動かして
     * false を返し、呼ぶ側は vanilla の転移の文を飛ばす(Paper と同じく 1 回で動かす)。
     * 動かすのは vanilla と同じく changeDimension(行き先だけ差し替える)。
     * パールと同じ世界にいれば、別の世界を指されても {@link #pearlLanding} が今の世界に戻してある(Paper と同じ)。
     * 別の世界から投げたパールなら、Paper と同じく指された世界へ移す。
     *
     * <p>読んだ位置: Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/projectile/ThrownEnderpearl.java(onHit)、
     * HEAD:src/main/java/net/minecraft/server/level/ServerPlayer.java(changeDimension の同じ世界の道)、
     * HEAD:src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java(teleport(..., TeleportCause))
     *
     * @return vanilla の転移へ進んでよいか
     */
    public static boolean pearlMove(final ServerPlayer player) {
        if (pearlPlayer != player) {
            return true;
        }

        silentTeleport = player;
        if (pearlTo == null) {
            return true;
        }

        final Location to = pearlTo;
        pearlTo = null;
        player.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(((CraftWorld) to.getWorld()).getHandle(),
                new net.minecraft.world.phys.Vec3(to.getX(), to.getY(), to.getZ()), player.getDeltaMovement(), to.getYaw(), to.getPitch(),
                net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING));

        return false;
    }

// ShifuEvents.pearlMove @1.17..1.20.6
    /**
     * パールの転移の文の前。{@link #pearlLanding} が通したプレイヤーなら、続く vanilla の転移では出さない印を付ける。
     * 行き先が変えられていなければ true を返し、呼ぶ側は vanilla の転移へ進む。変えられていたら、その場所へ出さずに動かして
     * false を返し、呼ぶ側は vanilla の転移の文を飛ばす(Paper と同じく 1 回で動かす)。
     * 乗っていたら、Paper と同じく先に stopRiding で降ろす(vanilla の dismountTo は飛ばす)。
     * 別の世界を指されても、Paper と同じく世界を見ずに今の世界の同じ座標へ動かす。
     *
     *
     * @return vanilla の転移へ進んでよいか
     */
    public static boolean pearlMove(final ServerPlayer player) {
        if (pearlPlayer != player) {
            return true;
        }

        silentTeleport = player;
        if (pearlTo == null) {
            return true;
        }

        final Location to = pearlTo;
        pearlTo = null;
        if (player.isPassenger()) {
            player.stopRiding();
            silentTeleport = player;
        }

        player.connection.teleport(to.getX(), to.getY(), to.getZ(), to.getYaw(), to.getPitch());

        return false;
    }

// ShifuEvents.pearlMove @..1.16.5
    /**
     * パールの転移の文の前。{@link #pearlLanding} が通したプレイヤーなら、続く vanilla の転移では出さない印を付ける。
     * 行き先が変えられていなければ true を返し、呼ぶ側は vanilla の転移へ進む。変えられていたら、その場所へ出さずに動かして
     * false を返し、呼ぶ側は vanilla の転移の文を飛ばす(Paper と同じく 1 回で動かす)。
     * 乗っていると vanilla の stopRiding の転移が {@link #pearlLanding} の印を先に使うので、ここで付け直す。
     * 別の世界を指されても、Paper と同じく世界を見ずに今の世界の同じ座標へ動かす。
     *
     *
     * @return vanilla の転移へ進んでよいか
     */
    public static boolean pearlMove(final ServerPlayer player) {
        if (pearlPlayer != player) {
            return true;
        }

        silentTeleport = player;
        if (pearlTo == null) {
            return true;
        }

        final Location to = pearlTo;
        pearlTo = null;
        player.connection.teleport(to.getX(), to.getY(), to.getZ(), to.getYaw(), to.getPitch());

        return false;
    }

// ShifuEvents.pearlLandingEnd @..1.21.1
    /**
     * パールの着地の終わり。出さずに済ませた印と、転移の rule が置いた理由を外す
     * (乗り物から降ろす dismountTo のように connection.teleport を通らないと残るため)。
     */
    public static void pearlLandingEnd(final ServerPlayer player) {
        if (pearlPlayer != player) {
            return;
        }

        pearlPlayer = null;
        pearlTo = null;
        if (silentTeleport == player) {
            silentTeleport = null;
        }

        if (suppressTransition == player) {
            suppressTransition = null;
        }

        takeCause(player);
    }

// ShifuEvents.playerTeleport @1.20.1..1.21.1
    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, flags)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足したメソッドで発火し、動かすのは internalTeleport に任せている。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla のメソッドを呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper のメソッドの中で見ている)。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleport(final ServerGamePacketListenerImpl connection,
                                         final double x, final double y, final double z, final float yaw, final float pitch,
                                         final java.util.Set<RelativeMovement> flags) {
        final ServerPlayer player = connection.player;

        // 本体へ進むときは行き先を控える(Paper の internalTeleport と同じく、次の PlayerMoveEvent と
        // PlayerFailMoveEvent の from になる)
        if (silentTeleport == player) {
            silentTeleport = null;
            connection.shifuRememberTeleport(x, y, z, yaw, pitch);

            return true;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            connection.shifuRememberTeleport(x, y, z, yaw, pitch);

            return true;
        }

        connection.teleport(x, y, z, yaw, pitch, flags, takeCause(player));

        return false;
    }

// ShifuEvents.playerTeleport @1.19.4
    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, set)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足したメソッドで発火し、動かすのは internalTeleport に任せている。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla のメソッドを呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper のメソッドの中で見ている)。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleport(final ServerGamePacketListenerImpl connection,
                                         final double x, final double y, final double z, final float yaw, final float pitch,
                                         final java.util.Set<RelativeMovement> flags) {
        final ServerPlayer player = connection.player;

        if (silentTeleport == player) {
            silentTeleport = null;

            return true;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        connection.teleport(x, y, z, yaw, pitch, flags, takeCause(player));

        return false;
    }

// ShifuEvents.playerTeleport @1.20
    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, flags)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足したメソッドで発火し、動かすのは internalTeleport に任せている。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla のメソッドを呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper のメソッドの中で見ている)。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleport(final ServerGamePacketListenerImpl connection,
                                         final double x, final double y, final double z, final float yaw, final float pitch,
                                         final java.util.Set<RelativeMovement> flags) {
        final ServerPlayer player = connection.player;

        if (silentTeleport == player) {
            silentTeleport = null;

            return true;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        connection.teleport(x, y, z, yaw, pitch, flags, takeCause(player));

        return false;
    }

// ShifuEvents.playerTeleport @1.18..1.18.2
    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, flags, shouldDismount)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足したメソッドで発火し、動かすのは internalTeleport に任せている。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla のメソッドを呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper のメソッドの中で見ている)。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleport(final ServerGamePacketListenerImpl connection,
                                         final double x, final double y, final double z, final float yaw, final float pitch,
                                         final java.util.Set<net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket.RelativeArgument> flags,
                                         final boolean shouldDismount) {
        final ServerPlayer player = connection.player;

        if (silentTeleport == player) {
            silentTeleport = null;

            return true;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        connection.teleport(x, y, z, yaw, pitch, flags, shouldDismount, takeCause(player));

        return false;
    }

// ShifuEvents.playerTeleport @1.19..1.19.3
    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, set)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足したメソッドで発火し、動かすのは internalTeleport に任せている。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla のメソッドを呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper のメソッドの中で見ている)。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleport(final ServerGamePacketListenerImpl connection,
                                         final double x, final double y, final double z, final float yaw, final float pitch,
                                         final java.util.Set<net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket.RelativeArgument> flags,
                                         final boolean shouldDismount) {
        final ServerPlayer player = connection.player;

        if (silentTeleport == player) {
            silentTeleport = null;

            return true;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        connection.teleport(x, y, z, yaw, pitch, flags, shouldDismount, takeCause(player));

        return false;
    }

// ShifuEvents.playerTeleport @1.17..1.17.1
    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, flags, shouldDismount)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足したメソッドで発火し、動かすのは internalTeleport に任せている。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla のメソッドを呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper のメソッドの中で見ている)。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleport(final ServerGamePacketListenerImpl connection,
                                         final double x, final double y, final double z, final float yaw, final float pitch,
                                         final java.util.Set<net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket.RelativeArgument> flags,
                                         final boolean shouldDismount) {
        final ServerPlayer player = connection.player;

        if (silentTeleport == player) {
            silentTeleport = null;

            return true;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        // 1.17.1 の CraftBukkit はこのメソッドを a と呼ぶ(1.18.2 からは teleport)
        connection.a(x, y, z, yaw, pitch, flags, shouldDismount, takeCause(player));

        return false;
    }

// ShifuEvents.playerTeleport @..1.16.5
    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, flags)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足したメソッドで発火し、動かすのは internalTeleport に任せている。
     * そのメソッドは shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla のメソッドを呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper のメソッドの中で見ている)。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleport(final ServerGamePacketListenerImpl connection,
                                         final double x, final double y, final double z, final float yaw, final float pitch,
                                         final java.util.Set<net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket.RelativeArgument> flags) {
        final ServerPlayer player = connection.player;

        if (silentTeleport == player) {
            silentTeleport = null;

            return true;
        }

        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        // 1.16.5 / 1.17.1 の CraftBukkit はこのメソッドを a と呼ぶ(1.18.2 からは teleport)
        connection.a(x, y, z, yaw, pitch, flags, takeCause(player));

        return false;
    }

// ShifuEvents.playerTeleportWorld @1.20..1.21.1
    /**
     * PlayerTeleportEvent(別の世界へ)。vanilla の {@code teleportTo(ServerLevel, x, y, z, yaw, pitch)} の先頭。
     * 同じ世界なら何もしない(中の {@code connection.teleport} で出る)。
     *
     * <p>vanilla は世界を移してから {@code connection.teleport} を呼ぶので、そこでは動かす前の場所が取れない。
     * Paper はこのメソッドを CraftPlayer.teleport へ向け替えて、動かす前に発火している。
     * Shifu は動かす処理を vanilla のまま残し、発火だけを先に済ませる。取り消されたら何もせずに抜ける。
     * 行き先が変えられたら、その世界と位置で自分を呼び直す(呼び直しでは発火しない)。
     * どちらでも、続けて vanilla が呼ぶ {@code connection.teleport} では発火しない。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleportWorld(final ServerPlayer player, final ServerLevel level,
                                              final double x, final double y, final double z, final float yaw, final float pitch) {
        if (suppressTransition == player) {
            suppressTransition = null;

            return true;
        }

        if (level == player.level() || !listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location to = new Location(level.getWorld(), x, y, z, yaw, pitch);
        final PlayerTeleportEvent event = new PlayerTeleportEvent(
                player.getBukkitEntity(), player.getBukkitEntity().getLocation(), to.clone(), takeCause(player));

        if (!event.callEvent()) {
            return false;
        }

        silentTeleport = player;

        final Location dest = event.getTo();

        if (to.equals(dest)) {
            return true;
        }

        suppressTransition = player;
        player.teleportTo(((CraftWorld) dest.getWorld()).getHandle(),
                dest.getX(), dest.getY(), dest.getZ(), dest.getYaw(), dest.getPitch());

        return false;
    }

// ShifuEvents.playerTeleportWorld @..1.19.4
    /**
     * PlayerTeleportEvent(別の世界へ)。vanilla の {@code teleportTo(ServerLevel, x, y, z, yaw, pitch)} の先頭。
     * 同じ世界なら何もしない(中の {@code connection.teleport} で出る)。
     *
     * <p>vanilla は世界を移してから {@code connection.teleport} を呼ぶので、そこでは動かす前の場所が取れない。
     * Paper はこのメソッドを CraftPlayer.teleport へ向け替えて、動かす前に発火している。
     * Shifu は動かす処理を vanilla のまま残し、発火だけを先に済ませる。取り消されたら何もせずに抜ける。
     * 行き先が変えられたら、その世界と位置で自分を呼び直す(呼び直しでは発火しない)。
     * どちらでも、続けて vanilla が呼ぶ {@code connection.teleport} では発火しない。
     *
     *
     * @return vanilla の本体へ進んでよいか。false なら済ませてあるので、呼ぶ側は本体を飛ばして抜ける
     */
    public static boolean playerTeleportWorld(final ServerPlayer player, final ServerLevel level,
                                              final double x, final double y, final double z, final float yaw, final float pitch) {
        if (suppressTransition == player) {
            suppressTransition = null;

            return true;
        }

        if (level == player.level || !listening(PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        final Location to = new Location(level.getWorld(), x, y, z, yaw, pitch);
        final PlayerTeleportEvent event = new PlayerTeleportEvent(
                player.getBukkitEntity(), player.getBukkitEntity().getLocation(), to.clone(), takeCause(player));

        if (!event.callEvent()) {
            return false;
        }

        silentTeleport = player;

        final Location dest = event.getTo();

        if (to.equals(dest)) {
            return true;
        }

        suppressTransition = player;
        player.teleportTo(((CraftWorld) dest.getWorld()).getHandle(),
                dest.getX(), dest.getY(), dest.getZ(), dest.getYaw(), dest.getPitch());

        return false;
    }






// ShifuEvents.redirectDimension @1.21..1.21.1
    /** {@link #playerChangeDimension} が作り直した行き先(取り消しは null)。 */
    private static net.minecraft.world.level.portal.DimensionTransition redirectDimension;

// ShifuEvents.playerChangeDimension @1.21..1.21.1
    /**
     * PlayerTeleportEvent(別の世界へ)と PlayerTeleportEndGatewayEvent(end gateway。同じ世界の中)。
     * {@code ServerPlayer.changeDimension} の入口。ポータル・エンダーパールで次元を移るときはここを通る。
     *
     * <p>Paper と同じく動かす前に出す。同じ世界の中で end gateway でなければ何もしない
     * (中の {@code connection.teleport} で出る)。{@code teleportTo(ServerLevel, ...)} から来たときは
     * {@link #playerTeleportWorld} が出し終えているので出さない。取り消されたら null を返し、
     * 呼ぶ側は何もせずに抜ける(Paper と同じ)。行き先を変えられたら作り直した行き先を返し、
     * 呼ぶ側は {@link #playerChangeDimensionRedirected} で自分を呼び直す(呼び直しでは出さない)。
     * どちらでも、この先の {@code connection.teleport} では出さない。
     *
     * <p>理由は置かれていればそれ(エンダーパール)、無ければ通っているポータルから決める
     * (Paper はポータルごとに DimensionTransition に理由を持たせている)。
     *
     * <p>読んだ位置: Paper-Server の net/minecraft/server/level/ServerPlayer.java(changeDimension)、
     * net/minecraft/world/level/block/NetherPortalBlock.java・EndPortalBlock.java・EndGatewayBlock.java(getPortalDestination)
     *
     * @return 行き先。取り消されたら null。変わらなければ渡されたもの
     */
    public static net.minecraft.world.level.portal.DimensionTransition playerChangeDimension(final ServerPlayer player, final net.minecraft.world.level.portal.DimensionTransition transition) {
        if (suppressTransition == player) {
            suppressTransition = null;
            silentTeleport = player;

            return transition;
        }

        if (silentTeleport == player || player.isRemoved() || !listening(PlayerTeleportEvent.getHandlerList())) {
            return transition;
        }

        final boolean sameWorld = transition.newLevel().dimension() == player.serverLevel().dimension();
        final net.minecraft.world.entity.PortalProcessor portal = player.portalProcess;
        final net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway = sameWorld && portal != null
                && portal.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                && player.serverLevel().getBlockEntity(portal.getEntryPosition())
                        instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity entry ? entry : null;

        if (sameWorld && gateway == null) {
            return transition;
        }

        final Location enter = player.getBukkitEntity().getLocation();
        final Location exit = CraftLocation.toBukkit(
                transition.pos(), transition.newLevel().getWorld(), transition.yRot(), transition.xRot());
        final PlayerTeleportEvent event;

        if (gateway != null) {
            event = new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player.getBukkitEntity(),
                    enter, exit.clone(), new org.bukkit.craftbukkit.block.CraftEndGateway(exit.getWorld(), gateway));
        } else {
            TeleportCause reason = takeCause(player);

            if (reason == TeleportCause.UNKNOWN && portal != null) {
                if (portal.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.NETHER_PORTAL)) {
                    reason = TeleportCause.NETHER_PORTAL;
                } else if (portal.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_PORTAL)
                        && player.serverLevel().dimension() != net.minecraft.world.level.Level.END) {
                    // エンドから出るポータルは Paper もリスポーン先の決め方を通すので、理由が UNKNOWN のまま
                    reason = TeleportCause.END_PORTAL;
                } else if (portal.isSamePortal((net.minecraft.world.level.block.Portal) net.minecraft.world.level.block.Blocks.END_GATEWAY)) {
                    reason = TeleportCause.END_GATEWAY;
                }
            }

            event = new PlayerTeleportEvent(player.getBukkitEntity(), enter, exit.clone(), reason);
        }

        event.callEvent();
        redirectDimension = null;

        if (event.isCancelled() || event.getTo() == null) {
            return null;
        }

        silentTeleport = player;

        final Location to = event.getTo();

        if (to.equals(exit)) {
            return transition;
        }

        suppressTransition = player;
        redirectDimension = new net.minecraft.world.level.portal.DimensionTransition(
                ((CraftWorld) to.getWorld()).getHandle(),
                CraftLocation.toVec3D(to),
                transition.speed(),
                to.getYaw(),
                to.getPitch(),
                transition.missingRespawnBlock(),
                transition.postDimensionTransition());

        return redirectDimension;
    }

// ShifuEvents.endExitRespawn @1.21..1.21.1
    /**
     * PlayerRespawnEvent(END_PORTAL)。クレジットを見たプレイヤーがエンドの出口のポータルを通るとき、
     * vanilla がリスポーン先を決めた直後(Paper と同じ。PlayerList.respawn は通らない)。
     *
     *
     * @return 行き先。変えられていなければ渡されたもの
     */
    public static net.minecraft.world.level.portal.DimensionTransition endExitRespawn(final net.minecraft.world.level.portal.DimensionTransition transition, final ServerPlayer player) {
        return playerRespawn(player, transition, true) ? changedRespawn() : transition;
    }

// ShifuEvents.playerChangeDimensionRedirected @1.21..1.21.1
    /** {@link #playerChangeDimension} が渡されたものと違う値を返したときに呼ぶ。取り消しなら null、変わったなら呼び直した結果。 */
    public static Entity playerChangeDimensionRedirected(final ServerPlayer player) {
        final net.minecraft.world.level.portal.DimensionTransition changed = redirectDimension;
        redirectDimension = null;

        return changed == null ? null : player.changeDimension(changed);
    }
// @..1.20.6





// @end

    // ------------------------------------------------------------ チャット

// ShifuEvents.silentChat @1.16.5..
    /**
     * チャットを聞いている登録が無いか。
     *
     * <p>Paper の {@code ChatProcessor} が扱う 4 つ(新旧 × 同期/非同期)を全部見る。
     */
    public static boolean silentChat() {
        return !listening(io.papermc.paper.event.player.AsyncChatEvent.getHandlerList())
                && !listening(io.papermc.paper.event.player.ChatEvent.getHandlerList())
                && !listening(org.bukkit.event.player.AsyncPlayerChatEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerChatEvent.getHandlerList());
    }

// ShifuEvents.silentChat @..1.15.2
    /**
     * チャットを聞いている登録が無いか。
     *
     * <p>1.15.2 の CraftBukkit が出す 2 つ(AsyncPlayerChatEvent と PlayerChatEvent)を見る。
     */
    public static boolean silentChat() {
        return !listening(org.bukkit.event.player.AsyncPlayerChatEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerChatEvent.getHandlerList());
    }

// ShifuEvents.silentChat @1.16.1..1.16.4
    /** チャットを聞いている登録が無いか。 */
    public static boolean silentChat() {
        return !listening(org.bukkit.event.player.AsyncPlayerChatEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerChatEvent.getHandlerList());
    }

// ShifuEvents.playerChat @1.19.1..
    /**
     * チャット。vanilla が全員へ送る行の代わりに Paper の {@code ChatProcessor} へ渡す。
     * 発火と送信は {@code ChatProcessor} が全部行うので、常に false を返して
     * vanilla の送信は飛ばす。
     *
     * <p><b>同期で発火する。</b> vanilla はチャットの送信をサーバースレッドで
     * 行う({@code FutureChain} がサーバーで実行する)ので、その順序を保つ。
     * {@code AsyncChatEvent} は {@code isAsynchronous()} が false になる。
     * Paper は受信スレッドで処理するように書き換えているが、それは
     * vanilla の順序を変える。
     *
     * <p>未対応: Bukkit の Conversation API({@code Player.isConversing()})。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:1709}
     */
    public static boolean playerChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                     final net.minecraft.network.chat.PlayerChatMessage message) {
        new io.papermc.paper.adventure.ChatProcessor(server, player, message, false).process();

        return false;
    }

// ShifuEvents.playerChat @1.16.5..1.18.2
    /**
     * チャット。vanilla が全員へ送る行の代わりに Paper の {@code ChatProcessor} へ渡す。
     * 発火と送信は {@code ChatProcessor} が全部行うので、常に false を返して
     * vanilla の送信は飛ばす。
     *
     * <p><b>同期で発火する。</b> vanilla はチャットの送信をサーバースレッドで
     * 行う({@code FutureChain} がサーバーで実行する)ので、その順序を保つ。
     * {@code AsyncChatEvent} は {@code isAsynchronous()} が false になる。
     * Paper は受信スレッドで処理するように書き換えているが、それは
     * vanilla の順序を変える。
     *
     * <p>未対応: Bukkit の Conversation API({@code Player.isConversing()})。
     *
     * <p>1.18.2 に署名付きチャット({@code PlayerChatMessage})は無い。
     * {@code ChatProcessor} は生の文字列を受け取る。
     *
     */
    public static boolean playerChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                     final String message) {
        new io.papermc.paper.adventure.ChatProcessor(server, player, message, false).process();

        return false;
    }

// ShifuEvents.playerChat @1.19
    /**
     * チャット。vanilla が全員へ送る行の代わりに Paper の {@code ChatProcessor} へ渡す。
     * 発火と送信は {@code ChatProcessor} が全部行うので、常に false を返して
     * vanilla の送信は飛ばす。
     *
     * <p><b>同期で発火する。</b> vanilla はチャットの送信をサーバースレッドで
     * 行う({@code FutureChain} がサーバーで実行する)ので、その順序を保つ。
     * {@code AsyncChatEvent} は {@code isAsynchronous()} が false になる。
     * Paper は受信スレッドで処理するように書き換えているが、それは
     * vanilla の順序を変える。
     *
     * <p>未対応: Bukkit の Conversation API({@code Player.isConversing()})。
     *
     * <p>1.19 の Paper の {@code ChatProcessor} は(1.18.2 と同じく)生の文字列を受け取る。
     * Paper は packet の文字列を渡す。vanilla の {@code broadcastChatMessage} が受けるのは装飾したあとの
     * {@code PlayerChatMessage} だが、1.19 の装飾は {@code ChatDecorator.PLAIN}(Paper も同じ)なので
     * 署名した本文の文字列は packet の文字列と同じ。
     *
     * <p>読んだ位置: Paper-Server HEAD
     * src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:2235-2263、
     * src/main/java/io/papermc/paper/adventure/ChatProcessor.java:52、
     * src/main/java/net/minecraft/server/MinecraftServer.java:2590
     */
    public static boolean playerChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                     final String message) {
        new io.papermc.paper.adventure.ChatProcessor(server, player, message, false).process();

        return false;
    }

// ShifuEvents.playerChat @1.16.1..1.16.2
    /**
     * チャット。vanilla が全員へ送る行の代わりに、1.16.4 の CraftBukkit の
     * {@code ServerGamePacketListenerImpl.chat} と同じ手順で発火して送る。常に false を返して
     * vanilla の送信は飛ばす。
     *
     * <p><b>同期で発火する。</b> vanilla はチャットの送信をサーバースレッドで
     * 行う({@code FutureChain} がサーバーで実行する)ので、その順序を保つ。
     * {@code AsyncPlayerChatEvent} は {@code isAsynchronous()} が false になる。
     * Paper は受信スレッドで処理するように書き換えているが、それは
     * vanilla の順序を変える。
     *
     * <p>未対応: Bukkit の Conversation API({@code Player.isConversing()})と、
     * Paper の設定 use-vanilla-world-scoreboard-name-coloring。
     *
     * <p>読んだ位置(Paper 1.16.4): <Paper の作業ディレクトリ>/spigot/Paper-Server HEAD
     *   src/main/java/net/minecraft/server/PlayerConnection.java:1899-1998(chat)。1.16.2 は送り主を付けない
     *   (<Paper の作業ディレクトリ>/spigot/Paper-Server HEAD の同じファイル:1836-1885)
     */
    public static boolean playerChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                     final String message) {
        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.event.player.AsyncPlayerChatEvent event = new org.bukkit.event.player.AsyncPlayerChatEvent(
                false, bukkit, message, new org.bukkit.craftbukkit.util.LazyPlayerSet(server));
        event.callEvent();

        if (listening(org.bukkit.event.player.PlayerChatEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerChatEvent queued = new org.bukkit.event.player.PlayerChatEvent(
                    bukkit, event.getMessage(), event.getFormat(), event.getRecipients());
            queued.setCancelled(event.isCancelled());
            queued.callEvent();

            if (!queued.isCancelled()) {
                sendChat(server, player, queued.getFormat(), queued.getPlayer(), queued.getMessage(),
                        queued.getRecipients());
            }

            return false;
        }

        if (!event.isCancelled()) {
            sendChat(server, player, event.getFormat(), event.getPlayer(), event.getMessage(), event.getRecipients());
        }

        return false;
    }

// ShifuEvents.playerChat @1.16.3..1.16.4
    /**
     * チャット。vanilla が全員へ送る行の代わりに、1.16.4 の CraftBukkit の
     * {@code ServerGamePacketListenerImpl.chat} と同じ手順で発火して送る。常に false を返して
     * vanilla の送信は飛ばす。
     *
     * <p><b>同期で発火する。</b> vanilla はチャットの送信をサーバースレッドで
     * 行う({@code FutureChain} がサーバーで実行する)ので、その順序を保つ。
     * {@code AsyncPlayerChatEvent} は {@code isAsynchronous()} が false になる。
     * Paper は受信スレッドで処理するように書き換えているが、それは
     * vanilla の順序を変える。
     *
     * <p>未対応: Bukkit の Conversation API({@code Player.isConversing()})と、
     * Paper の設定 use-vanilla-world-scoreboard-name-coloring。
     *
     * <p>読んだ位置(Paper 1.16.4): <Paper の作業ディレクトリ>/spigot/Paper-Server HEAD
     *   src/main/java/net/minecraft/server/PlayerConnection.java:1899-1998(chat)
     */
    public static boolean playerChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                     final String message) {
        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.event.player.AsyncPlayerChatEvent event = new org.bukkit.event.player.AsyncPlayerChatEvent(
                false, bukkit, message, new org.bukkit.craftbukkit.util.LazyPlayerSet(server));
        event.callEvent();

        if (listening(org.bukkit.event.player.PlayerChatEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerChatEvent queued = new org.bukkit.event.player.PlayerChatEvent(
                    bukkit, event.getMessage(), event.getFormat(), event.getRecipients());
            queued.setCancelled(event.isCancelled());
            queued.callEvent();

            if (!queued.isCancelled()) {
                sendChat(server, player, queued.getFormat(), queued.getPlayer(), queued.getMessage(),
                        queued.getRecipients());
            }

            return false;
        }

        if (!event.isCancelled()) {
            sendChat(server, player, event.getFormat(), event.getPlayer(), event.getMessage(), event.getRecipients());
        }

        return false;
    }

// ShifuEvents.playerChat @..1.15.2
    /**
     * チャット。vanilla が全員へ送る行の代わりに、1.15.2 の CraftBukkit の
     * {@code ServerGamePacketListenerImpl.chat} と同じ手順で発火して送る。常に false を返して
     * vanilla の送信は飛ばす。
     *
     * <p><b>同期で発火する。</b> vanilla はチャットの送信をサーバースレッドで
     * 行う({@code FutureChain} がサーバーで実行する)ので、その順序を保つ。
     * {@code AsyncPlayerChatEvent} は {@code isAsynchronous()} が false になる。
     * Paper は受信スレッドで処理するように書き換えているが、それは
     * vanilla の順序を変える。
     *
     * <p>未対応: Bukkit の Conversation API({@code Player.isConversing()})。
     *
     */
    public static boolean playerChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                     final String message) {
        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.event.player.AsyncPlayerChatEvent event = new org.bukkit.event.player.AsyncPlayerChatEvent(
                false, bukkit, message, new org.bukkit.craftbukkit.util.LazyPlayerSet(server));
        event.callEvent();

        if (listening(org.bukkit.event.player.PlayerChatEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerChatEvent queued = new org.bukkit.event.player.PlayerChatEvent(
                    bukkit, event.getMessage(), event.getFormat(), event.getRecipients());
            queued.setCancelled(event.isCancelled());
            queued.callEvent();

            if (!queued.isCancelled()) {
                sendChat(server, queued.getFormat(), queued.getPlayer(), queued.getMessage(), queued.getRecipients());
            }

            return false;
        }

        if (!event.isCancelled()) {
            sendChat(server, event.getFormat(), event.getPlayer(), event.getMessage(), event.getRecipients());
        }

        return false;
    }

// ShifuEvents.sendChat @1.16.3..1.16.4
    /**
     * 書式を当てた行を卓と受け手に送る。受け手を誰も触っていなければ全員(CraftBukkit と同じ)。
     * 送り主の UUID は CraftBukkit と同じく付ける(全員へは SYSTEM、受け手を選んだときは
     * {@code Player.sendMessage(UUID, String)})。
     */
    private static void sendChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                 final String format, final org.bukkit.entity.Player sender, final String message,
                                 final java.util.Set<org.bukkit.entity.Player> recipients) {
        final String line = String.format(format, sender.getDisplayName(), message);
        server.console.sendMessage(line);

        if (((org.bukkit.craftbukkit.util.LazyPlayerSet) recipients).isLazy()) {
            for (final ServerPlayer one : server.getPlayerList().getPlayers()) {
                for (final Component part : org.bukkit.craftbukkit.util.CraftChatMessage.fromString(line)) {
                    one.sendMessage(part, player.getUUID());
                }
            }
        } else {
            for (final org.bukkit.entity.Player one : recipients) {
                one.sendMessage(player.getUUID(), line);
            }
        }
    }

// ShifuEvents.sendChat @1.16.1..1.16.2
    /**
     * 書式を当てた行を卓と受け手に送る。受け手を誰も触っていなければ全員(CraftBukkit と同じ)。
     * 1.16.2 の CraftBukkit は送り主の UUID を付けない。
     */
    private static void sendChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                 final String format, final org.bukkit.entity.Player sender, final String message,
                                 final java.util.Set<org.bukkit.entity.Player> recipients) {
        final String line = String.format(format, sender.getDisplayName(), message);
        server.console.sendMessage(line);

        if (((org.bukkit.craftbukkit.util.LazyPlayerSet) recipients).isLazy()) {
            for (final ServerPlayer one : server.getPlayerList().getPlayers()) {
                one.sendMessage(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(line));
            }
        } else {
            for (final org.bukkit.entity.Player one : recipients) {
                one.sendMessage(line);
            }
        }
    }

// ShifuEvents.sendChat @..1.15.2
    /** 書式を当てた行を卓と受け手に送る。受け手を誰も触っていなければ全員(CraftBukkit と同じ)。 */
    private static void sendChat(final net.minecraft.server.MinecraftServer server, final String format,
                                 final org.bukkit.entity.Player sender, final String message,
                                 final java.util.Set<org.bukkit.entity.Player> recipients) {
        final String line = String.format(format, sender.getDisplayName(), message);
        server.console.sendMessage(line);

        if (((org.bukkit.craftbukkit.util.LazyPlayerSet) recipients).isLazy()) {
            for (final ServerPlayer one : server.getPlayerList().getPlayers()) {
                one.getBukkitEntity().sendMessage(line);
            }
        } else {
            for (final org.bukkit.entity.Player one : recipients) {
                one.sendMessage(line);
            }
        }
    }

    // ------------------------------------------------------------ インベントリ

    /** 直前に発火したときに開いていた画面。イベントの中で閉じられたかを見る。 */
    private static net.minecraft.world.inventory.AbstractContainerMenu clickedMenu;

// ShifuEvents.inventoryClick @1.21.3..
    /**
     * インベントリのクリック。vanilla の {@code containerMenu.clicked(...)} の直前。
     *
     * <p>Paper と同じ手順で {@code ClickType} と {@code InventoryAction} を導き、
     * {@code InventoryClickEvent}(作業台・鍛冶台・製図台では
     * {@code CraftItemEvent} / {@code SmithItemEvent} / {@code CartographyItemEvent})を
     * 発火する。ドラッグ({@code QUICK_CRAFT})では発火しない。Paper も
     * ここでは発火せず、1 マスだけのドラッグを普通のクリックに読み替えているが、
     * その読み替えは vanilla の処理を変えるので入れない。
     *
     * <p>観戦者のクリックは vanilla が {@code clicked} へ届く前に弾くので、
     * 発火しない。Paper は取り消し済みのイベントを発火している。
     *
     * @return 発火したイベント。登録が無ければ null で、vanilla のまま
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:1989}
     */
    public static org.bukkit.event.inventory.InventoryClickEvent inventoryClick(
            final ServerPlayer player,
            final net.minecraft.network.protocol.game.ServerboundContainerClickPacket packet,
            final int slotIndex) {
        if (!listening(org.bukkit.event.inventory.InventoryClickEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.event.inventory.InventoryClickEvent event = InventoryClicks.build(player, packet, slotIndex);

        if (event == null) {
            return null;
        }

        clickedMenu = player.containerMenu;
        event.callEvent();

        return event;
    }


// ShifuEvents.containerKept @..1.21.1
    /** イベントの中で別の画面が開かれていなければ true(SPIGOT-1224)。 */
    public static boolean containerKept(final ServerPlayer player,
                                        final org.bukkit.event.inventory.InventoryClickEvent event) {
        return event == null || player.containerMenu == clickedMenu;
    }

// ShifuEvents.containerKept @1.21.3..
    /** イベントの中で別の画面が開かれていなければ true(SPIGOT-1224)。 */
    public static boolean containerKept(final ServerPlayer player,
                                        final org.bukkit.event.inventory.InventoryClickEvent event) {
        return event == null || player.containerMenu == clickedMenu;
    }

// ShifuEvents.afterInventoryClick @1.17..
    /** クリックの処理が済んだあと。作業台と鍛冶台は中身を送り直す(Paper と同じ)。 */
    public static void afterInventoryClick(final ServerPlayer player,
                                           final org.bukkit.event.inventory.InventoryClickEvent event) {
        if (event instanceof org.bukkit.event.inventory.CraftItemEvent
                || event instanceof org.bukkit.event.inventory.SmithItemEvent) {
            player.containerMenu.sendAllDataToRemote();
        }
    }

// ShifuEvents.afterInventoryClick @1.16.5
    /** クリックの処理が済んだあと。作業台と鍛冶台は中身を送り直す(Paper と同じ)。 */
    public static void afterInventoryClick(final ServerPlayer player,
                                           final org.bukkit.event.inventory.InventoryClickEvent event) {
        if (event instanceof org.bukkit.event.inventory.CraftItemEvent
                || event instanceof org.bukkit.event.inventory.SmithItemEvent) {
            ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();
        }
    }

// ShifuEvents.afterInventoryClick @..1.15.2
    /** クリックの処理が済んだあと。作業台は中身を送り直す(Paper と同じ。鍛冶台は 1.16 から)。 */
    public static void afterInventoryClick(final ServerPlayer player,
                                           final org.bukkit.event.inventory.InventoryClickEvent event) {
        if (event instanceof org.bukkit.event.inventory.CraftItemEvent) {
            ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();
        }
    }

// ShifuEvents.afterInventoryClick @1.16.1..1.16.4
    /** クリックの処理が済んだあと。作業台は中身を送り直す(Paper と同じ)。 */
    public static void afterInventoryClick(final ServerPlayer player,
                                           final org.bukkit.event.inventory.InventoryClickEvent event) {
        if (event instanceof org.bukkit.event.inventory.CraftItemEvent) {
            ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();
        }
    }

// ShifuEvents.playerDropItem @1.21.3..1.21.4,1.21.6,1.21.11,26.2..
    /**
     * 手放し。{@code LivingEntity.drop} で {@link ItemEntity} を作ったあと、
     * 世界に入れる直前。プレイヤー以外と、死んで落とす分では発火しない。
     *
     * <p>取り消されたら Paper と同じ手順で手元に戻す。
     *
     * @return 世界に入れてよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:148}
     */
    public static boolean playerDropItem(final LivingEntity dropper, final ItemEntity entity, final boolean thrownFromHand) {
        if (!(dropper instanceof ServerPlayer player)
                || player.isDeadOrDying()
                || !listening(org.bukkit.event.player.PlayerDropItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.entity.Item drop = (org.bukkit.entity.Item) entity.getBukkitEntity();

        if (new org.bukkit.event.player.PlayerDropItemEvent(bukkit, drop).callEvent()) {
            return true;
        }

        final org.bukkit.inventory.ItemStack inHand = bukkit.getInventory().getItemInMainHand();

        if (thrownFromHand && inHand.getAmount() == 0) {
            // 手に持っていた分を丸ごと落とした
            bukkit.getInventory().setItemInMainHand(drop.getItemStack());
        } else if (thrownFromHand && inHand.isSimilar(drop.getItemStack())
                && inHand.getAmount() < inHand.getMaxStackSize() && drop.getItemStack().getAmount() == 1) {
            // 1 個だけ落とした
            inHand.setAmount(inHand.getAmount() + 1);
            bukkit.getInventory().setItemInMainHand(inHand);
        } else {
            bukkit.getInventory().addItem(drop.getItemStack());
        }

        return false;
    }

// ShifuEvents.givingDrops @1.21.5,1.21.7..1.21.10,26.1.1..26.1.2
    /** いま {@code GiveCommand} が入りきらない分を落としている。 */
    private static boolean givingDrops;

// ShifuEvents.giveDropsBegin @1.21.5,1.21.7..1.21.10,26.1.1..26.1.2
    /**
     * {@code GiveCommand} の {@code drop} の直前。Paper はこの落とし物で PlayerDropItemEvent を出さない。
     *
     * <p>読んだ位置: {@code paper-server patches/sources/net/minecraft/server/commands/GiveCommand.java.patch}
     */
    public static void giveDropsBegin() {
        givingDrops = true;
    }

// ShifuEvents.giveDropsEnd @1.21.5,1.21.7..1.21.10,26.1.1..26.1.2
    /** {@code GiveCommand} の {@code drop} の直後。 */
    public static void giveDropsEnd() {
        givingDrops = false;
    }

// ShifuEvents.playerDropItem @1.21.5,1.21.7..1.21.10,26.1.1..26.1.2
    /**
     * 手放し。{@code LivingEntity.drop} で {@link ItemEntity} を作ったあと、
     * 世界に入れる直前。プレイヤー以外と、死んで落とす分では発火しない。
     *
     * <p>取り消されたら Paper と同じ手順で手元に戻す。
     *
     * @return 世界に入れてよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:148}
     */
    public static boolean playerDropItem(final LivingEntity dropper, final ItemEntity entity, final boolean thrownFromHand) {
        if (!(dropper instanceof ServerPlayer player)
                || givingDrops
                || player.isDeadOrDying()
                || !listening(org.bukkit.event.player.PlayerDropItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Player bukkit = player.getBukkitEntity();
        final org.bukkit.entity.Item drop = (org.bukkit.entity.Item) entity.getBukkitEntity();

        if (new org.bukkit.event.player.PlayerDropItemEvent(bukkit, drop).callEvent()) {
            return true;
        }

        final org.bukkit.inventory.ItemStack inHand = bukkit.getInventory().getItemInMainHand();

        if (thrownFromHand && inHand.getAmount() == 0) {
            // 手に持っていた分を丸ごと落とした
            bukkit.getInventory().setItemInMainHand(drop.getItemStack());
        } else if (thrownFromHand && inHand.isSimilar(drop.getItemStack())
                && inHand.getAmount() < inHand.getMaxStackSize() && drop.getItemStack().getAmount() == 1) {
            // 1 個だけ落とした
            inHand.setAmount(inHand.getAmount() + 1);
            bukkit.getInventory().setItemInMainHand(inHand);
        } else {
            bukkit.getInventory().addItem(drop.getItemStack());
        }

        return false;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 死亡とリスポーン

// ShifuEvents.beginPlayerDeath @1.21.3..
    /**
     * プレイヤーが死んで落とし物を出す直前。登録が無ければ null で vanilla のまま。
     *
     * <p>{@code setKeepInventory} と {@code getItemsToKeep} を後から効かせられるよう、
     * 落とす前の持ち物を控える。Paper は先に発火して、通ってから落としているが、
     * その順序は vanilla と違う。
     */
    public static List<Entity.DefaultDrop> beginPlayerDeath(final ServerPlayer player) {
        if (!listening(org.bukkit.event.entity.PlayerDeathEvent.getHandlerList())) {
            return null;
        }

        capture = new DeathCapture(capture);
        capture.inventory = new DeathInventory(player.getInventory());

        return capture.drops;
    }

// ShifuEvents.beginPlayerDeath @1.20.2..1.21.1
    /**
     * プレイヤーが死んで落とし物を出す直前。登録が無ければ null で vanilla のまま。
     *
     * <p>{@code setKeepInventory} と {@code getItemsToKeep} を後から効かせられるよう、
     * 落とす前の持ち物を控える。Paper は先に発火して、通ってから落としているが、
     * その順序は vanilla と違う。
     */
    public static List<net.minecraft.world.entity.Entity.DefaultDrop> beginPlayerDeath(final ServerPlayer player) {
        if (!listening(org.bukkit.event.entity.PlayerDeathEvent.getHandlerList())) {
            return null;
        }

        capture = new DeathCapture(capture);
        capture.inventory = new DeathInventory(player.getInventory());

        return capture.drops;
    }

// ShifuEvents.beginPlayerDeath @1.17..1.20.1
    /**
     * プレイヤーが死んで落とし物を出す直前。登録が無ければ null で vanilla のまま。
     *
     * <p>{@code setKeepInventory} と {@code getItemsToKeep} を後から効かせられるよう、
     * 落とす前の持ち物を控える。Paper は先に発火して、通ってから落としているが、
     * その順序は vanilla と違う。
     */
    public static List<net.minecraft.world.entity.item.ItemEntity> beginPlayerDeath(final ServerPlayer player) {
        if (!listening(org.bukkit.event.entity.PlayerDeathEvent.getHandlerList())) {
            return null;
        }

        capture = new DeathCapture(capture);
        capture.inventory = new DeathInventory(player.getInventory());

        return capture.drops;
    }

// ShifuEvents.beginPlayerDeath @..1.16.5
    /**
     * プレイヤーが死んで落とし物を出す直前。登録が無ければ null で vanilla のまま。
     *
     * <p>{@code setKeepInventory} と {@code getItemsToKeep} を後から効かせられるよう、
     * 落とす前の持ち物を控える。Paper は先に発火して、通ってから落としているが、
     * その順序は vanilla と違う。
     */
    public static List<net.minecraft.world.entity.item.ItemEntity> beginPlayerDeath(final ServerPlayer player) {
        if (!listening(org.bukkit.event.entity.PlayerDeathEvent.getHandlerList())) {
            return null;
        }

        capture = new DeathCapture(capture);
        capture.inventory = new DeathInventory(player.inventory);

        return capture.drops;
    }

// ShifuEvents.playerDeath @26.3..
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>{@code getKeepLevel} / {@code getNewLevel} などリスポーン後の経験値は
     * {@link #playerRespawned} で新しいプレイヤーへ写す。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:448},
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005}
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule = player.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                showDeathMessage);
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        CraftEventFactory.populateFields(player, event);
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        // 26.3 の vanilla(Inventory.dropAll)と同じく、ばらまく形で作って世界に入れる
        CraftEventFactory.dropAllItems(drops, item -> {
            final ItemEntity drop = player.createItemStackToDrop(item, true, false);
            if (drop != null) {
                player.level().addFreshEntity(drop);
            }
        });
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event);

        return true;
    }

// ShifuEvents.playerDeath @26.2
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>{@code getKeepLevel} / {@code getNewLevel} などリスポーン後の経験値は
     * {@link #playerRespawned} で新しいプレイヤーへ写す。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:448},
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005}
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule = player.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                showDeathMessage);
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        CraftEventFactory.populateFields(player, event);
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        CraftEventFactory.dropAllItems(drops, item -> player.drop(item, true, false));
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event);

        return true;
    }

// ShifuEvents.playerDeath @1.21.11..26.1.2
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>{@code getKeepLevel} / {@code getNewLevel} などリスポーン後の経験値は
     * {@link #playerRespawned} で新しいプレイヤーへ写す。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:448},
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005}
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule = player.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                showDeathMessage);
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        CraftEventFactory.populateFields(player, event);
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, item -> player.drop(item, true, false));
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event);

        return true;
    }

// ShifuEvents.playerDeath @1.21.6..1.21.10
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>{@code getKeepLevel} / {@code getNewLevel} などリスポーン後の経験値は
     * {@link #playerRespawned} で新しいプレイヤーへ写す。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:448},
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005}
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule = player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                showDeathMessage);
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        CraftEventFactory.populateFields(player, event);
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, item -> player.drop(item, true, false));
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event);

        return true;
    }

// ShifuEvents.playerDeath @1.21.5
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>{@code getKeepLevel} / {@code getNewLevel} などリスポーン後の経験値は
     * {@link #playerRespawned} で新しいプレイヤーへ写す。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:448},
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005}
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule = player.serverLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                showDeathMessage);
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        CraftEventFactory.populateFields(player, event);
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, item -> player.drop(item, true, false));
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event);

        return true;
    }

// ShifuEvents.playerDeath @1.21.3..1.21.4
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>{@code getKeepLevel} / {@code getNewLevel} などリスポーン後の経験値は
     * {@link #playerRespawned} で新しいプレイヤーへ写す。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:448},
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005}
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule = player.serverLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, Entity.DefaultDrop::stack, CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage));
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        CraftEventFactory.populateFields(player, event);
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, item -> player.drop(item, true, false));
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @1.20.6..1.21.1
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, net.minecraft.world.entity.Entity.DefaultDrop::stack,
                        org.bukkit.craftbukkit.event.CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage));
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @1.20.4..1.20.5
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, net.minecraft.world.entity.Entity.DefaultDrop::stack,
                        org.bukkit.craftbukkit.event.CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage));
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @1.20.2
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.Entity.DefaultDrop> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new io.papermc.paper.util.TransformingRandomAccessList<>(
                        drops, net.minecraft.world.entity.Entity.DefaultDrop::stack,
                        org.bukkit.craftbukkit.event.CraftEventFactory.FROM_FUNCTION),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                defaultMessage.getString()); // 1.20.2 は文字列の死亡メッセージも並べて渡す形
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @1.20..1.20.1
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.item.ItemEntity> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();
        final List<org.bukkit.inventory.ItemStack> mirrors = new ArrayList<>(drops.size());

        for (final net.minecraft.world.entity.item.ItemEntity one : drops) {
            mirrors.add(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(one.getItem()));
        }

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new ArrayList<>(mirrors),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                defaultMessage.getString()); // 1.20.1 は文字列の死亡メッセージも並べて渡す形
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, mirrors, event.getDrops(),
                player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @1.17..1.19.4
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * <p>1.19.4 の {@code PlayerDeathEvent} に原因を載せるフィールドは無い。{@code source} は
     * 呼ぶ側の形を 1.20.6 と揃えるために取る。
     *
     * <p>読んだ位置(Paper 1.19.4):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:918}
     * ({@code callPlayerDeathEvent})、
     * {@code paper-server src/main/java/net/minecraft/server/level/ServerPlayer.java} ({@code die})
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.item.ItemEntity> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();
        final List<org.bukkit.inventory.ItemStack> mirrors = new ArrayList<>(drops.size());

        for (final net.minecraft.world.entity.item.ItemEntity one : drops) {
            mirrors.add(CraftItemStack.asCraftMirror(one.getItem()));
        }

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new ArrayList<>(mirrors),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                defaultMessage.getString());
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.getInventory());

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.getInventory());
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.getInventory(), event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.getInventory(), event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, mirrors, event.getDrops(),
                player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @1.16.5
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * <p>1.19.4 の {@code PlayerDeathEvent} に原因を載せるフィールドは無い。{@code source} は
     * 呼ぶ側の形を 1.20.6 と揃えるために取る。
     *
     * <p>読んだ位置(Paper 1.19.4):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:918}
     * ({@code callPlayerDeathEvent})、
     * {@code paper-server src/main/java/net/minecraft/server/level/ServerPlayer.java} ({@code die})
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.item.ItemEntity> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();
        final List<org.bukkit.inventory.ItemStack> mirrors = new ArrayList<>(drops.size());

        for (final net.minecraft.world.entity.item.ItemEntity one : drops) {
            mirrors.add(CraftItemStack.asCraftMirror(one.getItem()));
        }

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new ArrayList<>(mirrors),
                experience,
                0,
                PaperAdventure.asAdventure(defaultMessage),
                defaultMessage.getString());
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.inventory);

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.inventory);
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.inventory, event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.inventory, event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, mirrors, event.getDrops(),
                player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @1.14.3..1.16.4
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * <p>1.19.4 の {@code PlayerDeathEvent} に原因を載せるフィールドは無い。{@code source} は
     * 呼ぶ側の形を 1.20.6 と揃えるために取る。
     *
     * <p>読んだ位置(Paper 1.19.4):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:918}
     * ({@code callPlayerDeathEvent})、
     * {@code paper-server src/main/java/net/minecraft/server/level/ServerPlayer.java} ({@code die})
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.item.ItemEntity> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();
        final List<org.bukkit.inventory.ItemStack> mirrors = new ArrayList<>(drops.size());

        for (final net.minecraft.world.entity.item.ItemEntity one : drops) {
            mirrors.add(CraftItemStack.asCraftMirror(one.getItem()));
        }

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new ArrayList<>(mirrors),
                experience,
                0,
                defaultMessage.getString());
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.inventory);

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.inventory);
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.inventory, event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.inventory, event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, mirrors, event.getDrops(),
                player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.playerDeath @..1.14.2
    /**
     * プレイヤーの死亡。vanilla が落とし物と経験値を出し終えた直後。
     *
     * <p>死亡メッセージの告知は、発火する前に vanilla が済ませないよう
     * 呼ぶ側で飛ばしてある。ここでイベントの結果に従って送る。
     *
     * <p>取り消されたら控えた持ち物を戻し、落とし物と経験値は捨て、
     * 体力を戻して false を返す。呼ぶ側は統計や死亡地点の記録へ進まない。
     * その前に走った肩の生き物の解放と、周りの生き物への通知は戻せない。
     *
     * <p>死亡音は vanilla の {@code LivingEntity.die} が鳴らしているので、ここでは鳴らさない
     * (Paper はイベントのあとに鳴らす形に変えていて、{@code setDeathSound} が効く)。
     *
     * <p>1.19.4 の {@code PlayerDeathEvent} に原因を載せるフィールドは無い。{@code source} は
     * 呼ぶ側の形を 1.20.6 と揃えるために取る。
     *
     * <p>読んだ位置(Paper 1.19.4):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:918}
     * ({@code callPlayerDeathEvent})、
     * {@code paper-server src/main/java/net/minecraft/server/level/ServerPlayer.java} ({@code die})
     *
     * @return vanilla の続き(統計・死亡地点)へ進んでよいか
     */
    public static boolean playerDeath(final ServerPlayer player,
                                      final net.minecraft.world.damagesource.DamageSource source,
                                      final List<net.minecraft.world.entity.item.ItemEntity> drops,
                                      final boolean showDeathMessage) {
        if (drops == null) {
            return true;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return true;
        }

        final int experience = current.experience();
        final boolean keepInventoryRule =
                player.level.getGameRules().getBoolean("keepInventory"); // 1.14.2 の gamerule は文字列のキー
        final boolean keepInventory = keepInventoryRule || player.isSpectator();
        final Component defaultMessage = player.getCombatTracker().getDeathMessage();
        final List<org.bukkit.inventory.ItemStack> mirrors = new ArrayList<>(drops.size());

        for (final net.minecraft.world.entity.item.ItemEntity one : drops) {
            mirrors.add(CraftItemStack.asCraftMirror(one.getItem()));
        }

        player.keepLevel = keepInventory; // SPIGOT-2222: Paper と同じく先に入れておく

        final org.bukkit.event.entity.PlayerDeathEvent event = new org.bukkit.event.entity.PlayerDeathEvent(
                player.getBukkitEntity(),
                new ArrayList<>(mirrors),
                experience,
                0,
                defaultMessage.getString());
        event.setKeepInventory(keepInventory);
        event.setKeepLevel(player.keepLevel);
        event.setReviveHealth(player.getBukkitEntity()
                .getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue());
        event.callEvent();

        if (event.isCancelled()) {
            current.inventory.restore(player.inventory);

            if (player.getHealth() <= 0) {
                player.setHealth((float) event.getReviveHealth());
            }

            return false;
        }

        player.keepLevel = event.getKeepLevel();
        player.newLevel = event.getNewLevel();
        player.newTotalExp = event.getNewTotalExp();
        player.expToDrop = event.getDroppedExp();
        player.newExp = event.getNewExp();
        player.shifuDeathEvent = true;

        if (event.getKeepInventory()) {
            if (!keepInventory) {
                // vanilla は落とし終えている。控えから戻す
                current.inventory.restore(player.inventory);
            }
        } else if (keepInventory) {
            // vanilla は残している。Paper と同じく空にする(残す指定の物は除く)
            current.inventory.clear(player.inventory, event.getItemsToKeep());
        } else {
            current.inventory.restoreKept(player.inventory, event.getItemsToKeep());
        }

        // 残す指定に入っていて持ち物に無かった物(Paper と同じ扱い)
        for (final org.bukkit.inventory.ItemStack stack : event.getItemsToKeep()) {
            player.getBukkitEntity().getInventory().addItem(stack);
        }

        dropAllItems(drops, mirrors, event.getDrops(),
                player.getBukkitEntity().getWorld(), player.getBukkitEntity().getLocation());
        releaseExperience(player, current, event.getDroppedExp());
        announceDeath(player, event, showDeathMessage);

        return true;
    }

// ShifuEvents.announceDeath @1.21.5..
    /**
     * 死亡メッセージを送る。vanilla の {@code ServerPlayer.die} の前半と同じ手順で、
     * 文だけをイベントのものにする。
     */
    private static void announceDeath(final ServerPlayer player, final org.bukkit.event.entity.PlayerDeathEvent event) {
        final net.kyori.adventure.text.Component apiMessage = event.deathMessage() != null
                ? event.deathMessage()
                : net.kyori.adventure.text.Component.empty();
        final Component screenMessage = PaperAdventure.asVanilla(
                event.deathScreenMessageOverride() != null ? event.deathScreenMessageOverride() : apiMessage);

        if (apiMessage != net.kyori.adventure.text.Component.empty() && event.getShowDeathMessages()) {
            final Component deathMessage = PaperAdventure.asVanilla(apiMessage);
            sendCombatKill(player, true, screenMessage);

            final net.minecraft.world.scores.Team team = player.getTeam();
            final net.minecraft.server.players.PlayerList list = player.level().getServer().getPlayerList();

            if (team == null || team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.ALWAYS) {
                list.broadcastSystemMessage(deathMessage, false);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OTHER_TEAMS) {
                list.broadcastSystemToTeam(player, deathMessage);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM) {
                list.broadcastSystemToAllExceptTeam(player, deathMessage);
            }
        } else {
            sendCombatKill(player, event.getShowDeathMessages(), screenMessage);
        }
    }

// ShifuEvents.announceDeath @1.21.3..1.21.4
    /**
     * 死亡メッセージを送る。vanilla の {@code ServerPlayer.die} の前半と同じ手順で、
     * 文だけをイベントのものにする。1.21.4 の PlayerDeathEvent には死亡画面の文の差し替えと
     * 告知のフラグが無いので、告知するかはゲームルールのまま(1.20.6 と同じ)。
     */
    private static void announceDeath(final ServerPlayer player, final org.bukkit.event.entity.PlayerDeathEvent event,
                                      final boolean showDeathMessage) {
        final net.kyori.adventure.text.Component apiMessage = event.deathMessage() != null
                ? event.deathMessage()
                : net.kyori.adventure.text.Component.empty();
        final Component message = PaperAdventure.asVanilla(apiMessage);

        if (apiMessage != net.kyori.adventure.text.Component.empty() && showDeathMessage) {
            sendCombatKill(player, true, message);

            final net.minecraft.world.scores.Team team = player.getTeam();
            final net.minecraft.server.players.PlayerList list = player.level().getServer().getPlayerList();

            if (team == null || team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.ALWAYS) {
                list.broadcastSystemMessage(message, false);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OTHER_TEAMS) {
                list.broadcastSystemToTeam(player, message);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM) {
                list.broadcastSystemToAllExceptTeam(player, message);
            }
        } else {
            sendCombatKill(player, showDeathMessage, message);
        }
    }

// ShifuEvents.announceDeath @1.19.1..1.21.1
    /**
     * 死亡メッセージを送る。vanilla の {@code ServerPlayer.die} の前半と同じ手順で、
     * 文だけをイベントのものにする。
     */
    private static void announceDeath(final ServerPlayer player,
                                      final org.bukkit.event.entity.PlayerDeathEvent event,
                                      final boolean showDeathMessage) {
        final net.kyori.adventure.text.Component apiMessage = event.deathMessage() != null
                ? event.deathMessage()
                : net.kyori.adventure.text.Component.empty();
        final Component message = PaperAdventure.asVanilla(apiMessage);

        if (apiMessage != net.kyori.adventure.text.Component.empty() && showDeathMessage) {
            sendCombatKill(player, true, message);

            final net.minecraft.world.scores.Team team = player.getTeam();
            final net.minecraft.server.players.PlayerList list = player.server.getPlayerList();

            if (team == null || team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.ALWAYS) {
                list.broadcastSystemMessage(message, false);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OTHER_TEAMS) {
                list.broadcastSystemToTeam(player, message);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM) {
                list.broadcastSystemToAllExceptTeam(player, message);
            }
        } else {
            sendCombatKill(player, showDeathMessage, message);
        }
    }

// ShifuEvents.announceDeath @1.19
    /**
     * 死亡メッセージを送る。vanilla の {@code ServerPlayer.die} の前半と同じ手順で、
     * 文だけをイベントのものにする。
     */
    private static void announceDeath(final ServerPlayer player,
                                      final org.bukkit.event.entity.PlayerDeathEvent event,
                                      final boolean showDeathMessage) {
        final net.kyori.adventure.text.Component apiMessage = event.deathMessage() != null
                ? event.deathMessage()
                : net.kyori.adventure.text.Component.empty();
        final Component message = PaperAdventure.asVanilla(apiMessage);

        if (apiMessage != net.kyori.adventure.text.Component.empty() && showDeathMessage) {
            sendCombatKill(player, true, message);

            final net.minecraft.world.scores.Team team = player.getTeam();
            final net.minecraft.server.players.PlayerList list = player.server.getPlayerList();

            if (team == null || team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.ALWAYS) {
                list.broadcastSystemMessage(message, net.minecraft.network.chat.ChatType.SYSTEM);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OTHER_TEAMS) {
                list.broadcastSystemToTeam(player, message);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM) {
                list.broadcastSystemToAllExceptTeam(player, message);
            }
        } else {
            sendCombatKill(player, showDeathMessage, message);
        }
    }

// ShifuEvents.announceDeath @1.16.5..1.18.2
    /**
     * 死亡メッセージを送る。vanilla の {@code ServerPlayer.die} の前半と同じ手順で、
     * 文だけをイベントのものにする。
     */
    private static void announceDeath(final ServerPlayer player,
                                      final org.bukkit.event.entity.PlayerDeathEvent event,
                                      final boolean showDeathMessage) {
        final net.kyori.adventure.text.Component apiMessage = event.deathMessage() != null
                ? event.deathMessage()
                : net.kyori.adventure.text.Component.empty();
        final Component message = PaperAdventure.asVanilla(apiMessage);

        if (apiMessage != net.kyori.adventure.text.Component.empty() && showDeathMessage) {
            sendCombatKill(player, true, message);

            final net.minecraft.world.scores.Team team = player.getTeam();
            final net.minecraft.server.players.PlayerList list = player.server.getPlayerList();

            if (team == null || team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.ALWAYS) {
                list.broadcastMessage(message, net.minecraft.network.chat.ChatType.SYSTEM,
                        net.minecraft.Util.NIL_UUID);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OTHER_TEAMS) {
                list.broadcastToTeam(player, message);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM) {
                list.broadcastToAllExceptTeam(player, message);
            }
        } else {
            sendCombatKill(player, showDeathMessage, message);
        }
    }

// ShifuEvents.announceDeath @1.16.1..1.16.4
    /**
     * 死亡メッセージを送る。vanilla の {@code ServerPlayer.die} の前半と同じ手順で、
     * 文だけをイベントのものにする。
     */
    private static void announceDeath(final ServerPlayer player,
                                      final org.bukkit.event.entity.PlayerDeathEvent event,
                                      final boolean showDeathMessage) {
        // 1.16.4 の CraftBukkit と同じく、文が変わっていなければ vanilla の文(翻訳のキーのまま)を送る
        final String apiMessage = event.getDeathMessage();
        final Component vanillaMessage = player.getCombatTracker().getDeathMessage();
        final Component message = apiMessage == null || apiMessage.isEmpty() ? null
                : apiMessage.equals(vanillaMessage.getString()) ? vanillaMessage
                : org.bukkit.craftbukkit.util.CraftChatMessage.fromStringOrNull(apiMessage);

        if (message != null && showDeathMessage) {
            sendCombatKill(player, true, message);

            final net.minecraft.world.scores.Team team = player.getTeam();
            final net.minecraft.server.players.PlayerList list = player.server.getPlayerList();

            if (team == null || team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.ALWAYS) {
                list.broadcastMessage(message, net.minecraft.network.chat.ChatType.SYSTEM,
                        net.minecraft.Util.NIL_UUID);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OTHER_TEAMS) {
                list.broadcastToTeam(player, message);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM) {
                list.broadcastToAllExceptTeam(player, message);
            }
        } else {
            sendCombatKill(player, showDeathMessage, message);
        }
    }

// ShifuEvents.announceDeath @..1.15.2
    /**
     * 死亡メッセージを送る。vanilla の {@code ServerPlayer.die} の前半と同じ手順で、
     * 文だけをイベントのものにする。
     */
    private static void announceDeath(final ServerPlayer player,
                                      final org.bukkit.event.entity.PlayerDeathEvent event,
                                      final boolean showDeathMessage) {
        // 1.15.2 の CraftBukkit と同じく、文が変わっていなければ vanilla の文(翻訳のキーのまま)を送る
        final String apiMessage = event.getDeathMessage();
        final Component vanillaMessage = player.getCombatTracker().getDeathMessage();
        final Component message = apiMessage == null || apiMessage.isEmpty() ? null
                : apiMessage.equals(vanillaMessage.getString()) ? vanillaMessage
                : org.bukkit.craftbukkit.util.CraftChatMessage.fromStringOrNull(apiMessage);

        if (message != null && showDeathMessage) {
            sendCombatKill(player, true, message);

            final net.minecraft.world.scores.Team team = player.getTeam();
            final net.minecraft.server.players.PlayerList list = player.server.getPlayerList();

            if (team == null || team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.ALWAYS) {
                list.broadcastMessage(message);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OTHER_TEAMS) {
                list.broadcastToTeam(player, message);
            } else if (team.getDeathMessageVisibility() == net.minecraft.world.scores.Team.Visibility.HIDE_FOR_OWN_TEAM) {
                list.broadcastToAllExceptTeam(player, message);
            }
        } else {
            sendCombatKill(player, showDeathMessage, message);
        }
    }

// ShifuEvents.sendCombatKill @1.21.5..
    /** 死亡画面の packet。vanilla の {@code die} と同じく、長すぎる文は差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == net.minecraft.network.chat.CommonComponents.EMPTY) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                    player.getId(), net.minecraft.network.chat.CommonComponents.EMPTY));

            return;
        }

        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getId(), message),
                net.minecraft.network.PacketSendListener.exceptionallySend(() -> {
                    String truncated = message.getString(256);
                    Component explanation = Component.translatable(
                            "death.attack.message_too_long",
                            Component.literal(truncated).withStyle(net.minecraft.ChatFormatting.YELLOW));
                    Component fake = Component.translatable("death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.withHoverEvent(
                                    new net.minecraft.network.chat.HoverEvent.ShowText(explanation)));

                    return new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getId(), fake);
                }));
    }

// ShifuEvents.sendCombatKill @1.21.3..1.21.4
    /** 死亡画面の packet。vanilla の {@code die} と同じく、長すぎる文は差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == net.minecraft.network.chat.CommonComponents.EMPTY) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                    player.getId(), net.minecraft.network.chat.CommonComponents.EMPTY));

            return;
        }

        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getId(), message),
                net.minecraft.network.PacketSendListener.exceptionallySend(() -> {
                    String truncated = message.getString(256);
                    Component explanation = Component.translatable(
                            "death.attack.message_too_long",
                            Component.literal(truncated).withStyle(net.minecraft.ChatFormatting.YELLOW));
                    Component fake = Component.translatable("death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.withHoverEvent(
                                    new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, explanation)));

                    return new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getId(), fake);
                }));
    }

// ShifuEvents.sendCombatKill @1.20..1.21.1
    /** 死亡画面の packet。vanilla の {@code die} と同じく、長すぎる文は差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == net.minecraft.network.chat.CommonComponents.EMPTY) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                    player.getId(), net.minecraft.network.chat.CommonComponents.EMPTY));

            return;
        }

        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getId(), message),
                net.minecraft.network.PacketSendListener.exceptionallySend(() -> {
                    final String cut = message.getString(256);
                    final Component tooLong = Component.translatable("death.attack.message_too_long",
                            Component.literal(cut).withStyle(net.minecraft.ChatFormatting.YELLOW));
                    final Component fallback = Component.translatable("death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, tooLong)));

                    return new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getId(), fallback);
                }));
    }

// ShifuEvents.playerRespawn @1.21.9..
    /**
     * リスポーン先。vanilla が寝床・リスポーンアンカー・既定から決めた直後。
     *
     * <p>Paper と同じ位置で発火する。変えられていなければ false を返し、
     * 呼ぶ側は vanilla が決めたものをそのまま使う。変えられたら true を返し、
     * 呼ぶ側は {@link #changedRespawn} で作り直した行き先を受け取る(戻り値で渡して
     * 局所変数に受けると、公式の {@code respawn} にもある TeleportTransition の
     * MixinExtras {@code @Local} の候補が 2 つになる)。
     *
     * <p>リスポーンアンカーの残量は vanilla が先に減らしている。
     * Paper は行き先が変わらなかったときだけ減らすが、その順序は vanilla と違う。
     *
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:607}
     */
    public static boolean playerRespawn(final ServerPlayer player, final TeleportTransition vanilla,
                                        final boolean keepAllPlayerData) {
        if (!listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList())) {
            return false;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!vanilla.missingRespawnBlock()) {
            final ServerPlayer.RespawnConfig config = player.getRespawnConfig();
            final ServerLevel level = config == null
                    ? null
                    : player.level().getServer().getLevel(config.respawnData().dimension());

            if (level != null) {
                final net.minecraft.world.level.block.Block block =
                        level.getBlockState(config.respawnData().pos()).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        final Location location = CraftLocation.toBukkit(
                vanilla.position(), vanilla.newLevel(), vanilla.yRot(), vanilla.xRot());
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                bed,
                anchor,
                vanilla.missingRespawnBlock(),
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH);
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        changedRespawn = new TeleportTransition(
                ((CraftWorld) changed.getWorld()).getHandle(),
                CraftLocation.toVec3(changed),
                vanilla.deltaMovement(),
                changed.getYaw(),
                changed.getPitch(),
                vanilla.missingRespawnBlock(),
                vanilla.asPassenger(),
                vanilla.relatives(),
                vanilla.postTeleportTransition());

        return true;
    }

// ShifuEvents.playerRespawn @1.21.5..1.21.8
    /**
     * リスポーン先。vanilla が寝床・リスポーンアンカー・既定から決めた直後。
     *
     * <p>Paper と同じ位置で発火する。変えられていなければ false を返し、
     * 呼ぶ側は vanilla が決めたものをそのまま使う。変えられたら true を返し、
     * 呼ぶ側は {@link #changedRespawn} で作り直した行き先を受け取る(戻り値で渡して
     * 局所変数に受けると、公式の {@code respawn} にもある TeleportTransition の
     * MixinExtras {@code @Local} の候補が 2 つになる)。
     *
     * <p>リスポーンアンカーの残量は vanilla が先に減らしている。
     * Paper は行き先が変わらなかったときだけ減らすが、その順序は vanilla と違う。
     *
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:607}
     */
    public static boolean playerRespawn(final ServerPlayer player, final TeleportTransition vanilla,
                                        final boolean keepAllPlayerData) {
        if (!listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList())) {
            return false;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!vanilla.missingRespawnBlock()) {
            final ServerPlayer.RespawnConfig config = player.getRespawnConfig();
            final ServerLevel level = config == null
                    ? null
                    : player.level().getServer().getLevel(config.dimension());

            if (level != null) {
                final net.minecraft.world.level.block.Block block =
                        level.getBlockState(config.pos()).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        final Location location = CraftLocation.toBukkit(
                vanilla.position(), vanilla.newLevel().getWorld(), vanilla.yRot(), vanilla.xRot());
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                bed,
                anchor,
                vanilla.missingRespawnBlock(),
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH);
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        changedRespawn = new TeleportTransition(
                ((CraftWorld) changed.getWorld()).getHandle(),
                CraftLocation.toVec3(changed),
                vanilla.deltaMovement(),
                changed.getYaw(),
                changed.getPitch(),
                vanilla.missingRespawnBlock(),
                vanilla.asPassenger(),
                vanilla.relatives(),
                vanilla.postTeleportTransition());

        return true;
    }

// ShifuEvents.playerRespawn @1.21.4
    /**
     * リスポーン先。vanilla が寝床・リスポーンアンカー・既定から決めた直後。
     *
     * <p>Paper と同じ位置で発火する。変えられていなければ false を返し、
     * 呼ぶ側は vanilla が決めたものをそのまま使う。変えられたら true を返し、
     * 呼ぶ側は {@link #changedRespawn} で作り直した行き先を受け取る(戻り値で渡して
     * 局所変数に受けると、公式の {@code respawn} にもある TeleportTransition の
     * MixinExtras {@code @Local} の候補が 2 つになる)。
     *
     * <p>リスポーンアンカーの残量は vanilla が先に減らしている。
     * Paper は行き先が変わらなかったときだけ減らすが、その順序は vanilla と違う。
     *
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:607}
     */
    public static boolean playerRespawn(final ServerPlayer player, final TeleportTransition vanilla,
                                        final boolean keepAllPlayerData) {
        if (!listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList())) {
            return false;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!vanilla.missingRespawnBlock()) {
            // 1.21.4 は RespawnConfig が無く、次元と位置を別に持つ
            final BlockPos respawnPos = player.getRespawnPosition();
            final ServerLevel level = respawnPos == null
                    ? null
                    : player.level().getServer().getLevel(player.getRespawnDimension());

            if (level != null) {
                final net.minecraft.world.level.block.Block block =
                        level.getBlockState(respawnPos).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        final Location location = CraftLocation.toBukkit(
                vanilla.position(), vanilla.newLevel().getWorld(), vanilla.yRot(), vanilla.xRot());
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                bed,
                anchor,
                vanilla.missingRespawnBlock(),
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH,
                // 1.21.4 の API はフラグの組を受ける。Paper と同じくエンドから戻るときだけ END_PORTAL
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        changedRespawn = new TeleportTransition(
                ((CraftWorld) changed.getWorld()).getHandle(),
                CraftLocation.toVec3D(changed),
                vanilla.deltaMovement(),
                changed.getYaw(),
                changed.getPitch(),
                vanilla.missingRespawnBlock(),
                vanilla.asPassenger(),
                vanilla.relatives(),
                vanilla.postTeleportTransition());

        return true;
    }

// ShifuEvents.playerRespawn @1.21.3
    /**
     * リスポーン先。vanilla が寝床・リスポーンアンカー・既定から決めた直後。
     *
     * <p>Paper と同じ位置で発火する。変えられていなければ false を返し、
     * 呼ぶ側は vanilla が決めたものをそのまま使う。変えられたら true を返し、
     * 呼ぶ側は {@link #changedRespawn} で作り直した行き先を受け取る(戻り値で渡して
     * 局所変数に受けると、公式の {@code respawn} にもある TeleportTransition の
     * MixinExtras {@code @Local} の候補が 2 つになる)。
     *
     * <p>リスポーンアンカーの残量は vanilla が先に減らしている。
     * Paper は行き先が変わらなかったときだけ減らすが、その順序は vanilla と違う。
     *
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:607}
     */
    public static boolean playerRespawn(final ServerPlayer player, final TeleportTransition vanilla,
                                        final boolean keepAllPlayerData) {
        if (!listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList())) {
            return false;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!vanilla.missingRespawnBlock()) {
            // 1.21.4 は RespawnConfig が無く、次元と位置を別に持つ
            final BlockPos respawnPos = player.getRespawnPosition();
            final ServerLevel level = respawnPos == null
                    ? null
                    : player.level().getServer().getLevel(player.getRespawnDimension());

            if (level != null) {
                final net.minecraft.world.level.block.Block block =
                        level.getBlockState(respawnPos).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        final Location location = CraftLocation.toBukkit(
                vanilla.position(), vanilla.newLevel().getWorld(), vanilla.yRot(), vanilla.xRot());
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                bed,
                anchor,
                // 1.21.3 の API のコンストラクタは寝床が無くなったかを受けない
                // (読んだ位置: Paper-API HEAD:src/main/java/org/bukkit/event/player/PlayerRespawnEvent.java:39)
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH,
                // 1.21.4 の API はフラグの組を受ける。Paper と同じくエンドから戻るときだけ END_PORTAL
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        changedRespawn = new TeleportTransition(
                ((CraftWorld) changed.getWorld()).getHandle(),
                CraftLocation.toVec3D(changed),
                vanilla.deltaMovement(),
                changed.getYaw(),
                changed.getPitch(),
                vanilla.missingRespawnBlock(),
                vanilla.asPassenger(),
                vanilla.relatives(),
                vanilla.postTeleportTransition());

        return true;
    }

// ShifuEvents.changedRespawn @1.21.3..
    private static TeleportTransition changedRespawn;

// ShifuEvents.changedRespawn @1.21.3..
    /** {@link #playerRespawn} が true を返したときの、作り直した行き先。 */
    public static TeleportTransition changedRespawn() {
        final TeleportTransition transition = changedRespawn;
        changedRespawn = null;

        return transition;
    }

// ShifuEvents.endExitRespawn @1.21.3..
    /**
     * PlayerRespawnEvent(END_PORTAL)。クレジットを見たプレイヤーがエンドの出口のポータルを通るとき、vanilla がリスポーン先を
     * 決めた直後。Paper は決める側のメソッドに理由を渡して中で出す。1.21.1 以下の endExitRespawn と同じ。
     *
     *
     * @return 行き先。変えられていなければ渡されたもの
     */
    public static TeleportTransition endExitRespawn(final TeleportTransition transition, final ServerPlayer player) {
        return playerRespawn(player, transition, true) ? changedRespawn() : transition;
    }

// ShifuEvents.playerRespawned @1.21.11..
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.getInventory().replaceWith(old.getInventory());
        fresh.getInventory().setSelectedSlot(old.getInventory().getSelectedSlot());

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.playerRespawned @1.21.6..1.21.10
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.getInventory().replaceWith(old.getInventory());
        fresh.getInventory().setSelectedSlot(old.getInventory().getSelectedSlot());

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.playerRespawned @1.21.5
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.serverLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.getInventory().replaceWith(old.getInventory());
        fresh.getInventory().setSelectedSlot(old.getInventory().getSelectedSlot());

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.playerRespawned @1.21.3..1.21.4
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.serverLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.getInventory().replaceWith(old.getInventory());
        fresh.getInventory().selected = old.getInventory().selected;

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }
// @..1.19.4

// @end

    // ------------------------------------------------------------ ブロックの変化

// ShifuEvents.blockChangeBefore @1.17.1..
    /**
     * ブロックを置き換える直前の控え。登録が無ければ null。
     *
     * <p>Paper は {@code handleBlockGrowEvent} などで「発火して、通ったら置く」に
     * 作り変える。Shifu は vanilla の {@code setBlock} をそのまま走らせ、
     * 置いたあとに発火して、取り消されたときだけこの控えに戻す。
     * 世界生成の途中({@code WorldGenRegion})では Paper と同じく発火しない。
     *
     * <p>rule は patches/events/block-change.rules にある。
     */
    public static org.bukkit.craftbukkit.block.CraftBlockState blockChangeBefore(
            final net.minecraft.world.level.LevelAccessor level, final BlockPos pos, final HandlerList handlers) {
        if (!(level instanceof net.minecraft.world.level.Level) || !listening(handlers)) {
            return null;
        }

        return org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
    }

// ShifuEvents.blockChangeBefore @..1.17
    /**
     * ブロックを置き換える直前の控え。登録が無ければ null。
     *
     * <p>Paper は {@code handleBlockGrowEvent} などで「発火して、通ったら置く」に
     * 作り変える。Shifu は vanilla の {@code setBlock} をそのまま走らせ、
     * 置いたあとに発火して、取り消されたときだけこの控えに戻す。
     * 世界生成の途中({@code WorldGenRegion})では Paper と同じく発火しない。
     *
     * <p>rule は patches/events/block-change.rules にある。
     */
    public static org.bukkit.craftbukkit.block.CraftBlockState blockChangeBefore(
            final net.minecraft.world.level.LevelAccessor level, final BlockPos pos, final HandlerList handlers) {
        if (!(level instanceof net.minecraft.world.level.Level) || !listening(handlers)) {
            return null;
        }

        return org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
    }

// ShifuEvents.finishBlockChange @1.21.5..
    /**
     * 発火のあと。取り消されたら控えに戻す。プラグインが {@code getNewState()} を
     * 書き換えていたら、その状態で置き直す(Paper はイベント後の snapshot を置く)。
     */
    private static void finishBlockChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                          final org.bukkit.craftbukkit.block.CraftBlockState before,
                                          final org.bukkit.craftbukkit.block.CraftBlockState placed,
                                          final boolean allowed, final int flags) {
        if (!allowed) {
            before.place(flags);

            return;
        }

        if (placed.getHandle() != level.getBlockState(pos)) {
            placed.place(flags);
        }
    }

// ShifuEvents.placeState @1.21.3..1.21.4
    /**
     * 控えた状態をそのフラグで置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && state.getWorldHandle().setBlock(state.getPosition(), state.getHandle(), flags);
    }

// ShifuEvents.finishBlockChange @1.21.3..1.21.4
    /**
     * 発火のあと。取り消されたら控えに戻す。プラグインが {@code getNewState()} を
     * 書き換えていたら、その状態で置き直す(Paper はイベント後の snapshot を置く)。
     */
    private static void finishBlockChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                          final org.bukkit.craftbukkit.block.CraftBlockState before,
                                          final org.bukkit.craftbukkit.block.CraftBlockState placed,
                                          final boolean allowed, final int flags) {
        if (!allowed) {
            placeState(before, flags);

            return;
        }

        if (placed.getHandle() != level.getBlockState(pos)) {
            placeState(placed, flags);
        }
    }

// ShifuEvents.finishBlockChange @..1.21.1
    /**
     * 発火のあと。取り消されたら控えに戻す。プラグインが {@code getNewState()} を
     * 書き換えていたら、その状態で置き直す(Paper はイベント後の snapshot を置く)。
     */
    private static void finishBlockChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                          final org.bukkit.craftbukkit.block.CraftBlockState before,
                                          final org.bukkit.craftbukkit.block.CraftBlockState placed,
                                          final boolean allowed, final int flags) {
        // 1.20.6 の CraftBlockState に place(int) は無い(26.2 の追加)。
        // 直に置き直す。この 5 つのイベントが相手にするのはどれも
        // ブロックエンティティを持たないブロックなので、状態だけで足りる。
        if (!allowed) {
            level.setBlock(pos, before.getHandle(), flags);

            return;
        }

        if (placed.getHandle() != level.getBlockState(pos)) {
            level.setBlock(pos, placed.getHandle(), flags);
        }
    }

// ShifuEvents.blockGrow @1.21.3..
    /**
     * BlockGrowEvent。vanilla が置いたあと。
     *
     * @return 取り消されなかったか。茎は実を置いたあとに自分を「実つき」に変えるので、
     *         取り消されたらそこで抜ける(抜けないと、実が無いのに茎だけ空を向いた)
     */
    public static boolean blockGrow(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                    final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.BlockGrowEvent event = new org.bukkit.event.block.BlockGrowEvent(placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);

        return allowed;
    }

// ShifuEvents.blockGrow @1.17.1..1.21.1
    /** BlockGrowEvent。vanilla が置いたあと。 */
    public static boolean blockGrow(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                 final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.BlockGrowEvent event =
                new org.bukkit.event.block.BlockGrowEvent(placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.blockGrow @..1.17
    /** BlockGrowEvent。vanilla が置いたあと。 */
    public static boolean blockGrow(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                 final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
        final org.bukkit.event.block.BlockGrowEvent event =
                new org.bukkit.event.block.BlockGrowEvent(placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.blockSpread @1.21.3..
    /** BlockSpreadEvent。vanilla が置いたあと。 */
    public static boolean blockSpread(final net.minecraft.world.level.LevelAccessor level, final BlockPos source, final BlockPos pos,
                                      final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final BlockPos from = CraftEventFactory.sourceBlockOverride != null ? CraftEventFactory.sourceBlockOverride : source;
        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.BlockSpreadEvent event = new org.bukkit.event.block.BlockSpreadEvent(
                placed.getBlock(), CraftBlock.at(level, from), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);

        return allowed;
    }

// ShifuEvents.blockSpread @1.19..1.21.1
    /** BlockSpreadEvent。vanilla が置いたあと。 */
    public static boolean blockSpread(final net.minecraft.world.level.LevelAccessor level, final BlockPos source,
                                   final BlockPos pos,
                                   final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final BlockPos from = CraftEventFactory.sourceBlockOverride != null
                ? CraftEventFactory.sourceBlockOverride : source;
        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.BlockSpreadEvent event = new org.bukkit.event.block.BlockSpreadEvent(
                placed.getBlock(), CraftBlock.at(level, from), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.blockSpread @1.17.1..1.18.2
    /** BlockSpreadEvent。vanilla が置いたあと。 */
    public static boolean blockSpread(final net.minecraft.world.level.LevelAccessor level, final BlockPos source,
                                   final BlockPos pos,
                                   final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        // 1.18.2 の CraftEventFactory に sourceBlockOverride は無い
        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.BlockSpreadEvent event = new org.bukkit.event.block.BlockSpreadEvent(
                placed.getBlock(), CraftBlock.at(level, source), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.blockSpread @..1.17
    /** BlockSpreadEvent。vanilla が置いたあと。 */
    public static boolean blockSpread(final net.minecraft.world.level.LevelAccessor level, final BlockPos source,
                                   final BlockPos pos,
                                   final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        // 1.18.2 の CraftEventFactory に sourceBlockOverride は無い
        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
        final org.bukkit.event.block.BlockSpreadEvent event = new org.bukkit.event.block.BlockSpreadEvent(
                placed.getBlock(), CraftBlock.at(level, source), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.blockForm @1.21.3..
    /** BlockFormEvent / EntityBlockFormEvent。vanilla が置いたあと。 */
    public static boolean blockForm(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                    final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags, final Entity entity) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.BlockFormEvent event = entity == null
                ? new org.bukkit.event.block.BlockFormEvent(placed.getBlock(), placed)
                : new org.bukkit.event.block.EntityBlockFormEvent(entity.getBukkitEntity(), placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);

        return allowed;
    }

// ShifuEvents.moistureChange @1.21.3..
    /** MoistureChangeEvent。vanilla が置いたあと。 */
    public static boolean moistureChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                         final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.MoistureChangeEvent event = new org.bukkit.event.block.MoistureChangeEvent(placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);

        return allowed;
    }

// ShifuEvents.cauldronListening @26.1.1..
    /** 大釜の水位の変化を聞いている登録があるか。新しい状態を作る前の判断に使う。 */
    public static boolean cauldronListening() {
        return listening(org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList());
    }

// ShifuEvents.cauldronLevelChangeBefore @26.1.1..
    /**
     * CauldronLevelChangeEvent を、vanilla が手持ちを入れ替える手前で出す。
     *
     * <p>{@code CauldronInteractions} の 4 箇所は {@code setBlockAndUpdate} より先に
     * {@code player.setItemInHand} を済ませるので、置いたあとに発火して戻す形にすると、
     * 取り消したときにブロックだけ戻って手持ちは入れ替わったままになる。
     * 水入り瓶が増え、バケツの中身が消えた。
     *
     * <p>未対応: {@code getNewState()} の書き換え。vanilla の {@code setBlockAndUpdate} が
     * そのあとに走るので、書き換えても上書きされる。
     *
     *
     * @return vanilla の続き(手持ちの入れ替え・ブロックの置き換え・音)へ進んでよいか
     */
    public static boolean cauldronLevelChangeBefore(final net.minecraft.world.level.Level level, final BlockPos pos,
                                                    final net.minecraft.world.level.block.state.BlockState newState,
                                                    final Entity entity,
                                                    final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        final org.bukkit.craftbukkit.block.CraftBlockState snapshot =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        snapshot.setBlock(newState);

        return new org.bukkit.event.block.CauldronLevelChangeEvent(CraftBlock.at(level, pos),
                entity == null ? null : entity.getBukkitEntity(), reason, snapshot).callEvent();
    }

// ShifuEvents.cauldronLevelChange @1.21.3..
    /** CauldronLevelChangeEvent。vanilla が置いたあと。 */
    public static boolean cauldronLevelChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                              final org.bukkit.craftbukkit.block.CraftBlockState before, final Entity entity,
                                              final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.CauldronLevelChangeEvent event = new org.bukkit.event.block.CauldronLevelChangeEvent(
                CraftBlock.at(level, pos), entity == null ? null : entity.getBukkitEntity(), reason, placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, net.minecraft.world.level.block.Block.UPDATE_ALL);

        return allowed;
    }

// ShifuEvents.entityChangeBlock @1.17.1..1.21.1
    /** EntityChangeBlockEvent。vanilla が置いたあと。Paper は置く前に発火するが、形は同じ。 */
    public static boolean entityChangeBlock(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                            final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags,
                                            final net.minecraft.world.entity.Entity entity) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.entity.EntityChangeBlockEvent event = new org.bukkit.event.entity.EntityChangeBlockEvent(
                entity.getBukkitEntity(), placed.getBlock(), placed.getBlockData());
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);

        return allowed;
    }

// ShifuEvents.entityChangeBlock @..1.17
    /** EntityChangeBlockEvent。vanilla が置いたあと。Paper は置く前に発火するが、形は同じ。 */
    public static boolean entityChangeBlock(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                            final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags,
                                            final net.minecraft.world.entity.Entity entity) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
        final org.bukkit.event.entity.EntityChangeBlockEvent event = new org.bukkit.event.entity.EntityChangeBlockEvent(
                entity.getBukkitEntity(), placed.getBlock(), placed.getBlockData());
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);

        return allowed;
    }

// ShifuEvents.blockForm @1.17.1..1.21.1
    /** BlockFormEvent / EntityBlockFormEvent。vanilla が置いたあと。 */
    public static boolean blockForm(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                 final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags,
                                 final net.minecraft.world.entity.Entity entity) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.BlockFormEvent event = entity == null
                ? new org.bukkit.event.block.BlockFormEvent(placed.getBlock(), placed)
                : new org.bukkit.event.block.EntityBlockFormEvent(entity.getBukkitEntity(), placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.blockForm @..1.17
    /** BlockFormEvent / EntityBlockFormEvent。vanilla が置いたあと。 */
    public static boolean blockForm(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                 final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags,
                                 final net.minecraft.world.entity.Entity entity) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
        final org.bukkit.event.block.BlockFormEvent event = entity == null
                ? new org.bukkit.event.block.BlockFormEvent(placed.getBlock(), placed)
                : new org.bukkit.event.block.EntityBlockFormEvent(entity.getBukkitEntity(), placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.moistureChange @1.17.1..1.21.1
    /** MoistureChangeEvent。vanilla が置いたあと。 */
    public static boolean moistureChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                      final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.MoistureChangeEvent event =
                new org.bukkit.event.block.MoistureChangeEvent(placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.moistureChange @..1.17
    /** MoistureChangeEvent。vanilla が置いたあと。 */
    public static boolean moistureChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                      final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
        final org.bukkit.event.block.MoistureChangeEvent event =
                new org.bukkit.event.block.MoistureChangeEvent(placed.getBlock(), placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);
    

        return allowed;
    }

// ShifuEvents.cauldronLevelChange @1.17.1..1.21.1
    /** CauldronLevelChangeEvent。vanilla が置いたあと。 */
    public static boolean cauldronLevelChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                           final org.bukkit.craftbukkit.block.CraftBlockState before,
                                           final net.minecraft.world.entity.Entity entity,
                                           final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.block.CauldronLevelChangeEvent event =
                new org.bukkit.event.block.CauldronLevelChangeEvent(
                        CraftBlock.at(level, pos), entity == null ? null : entity.getBukkitEntity(), reason, placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed,
                net.minecraft.world.level.block.Block.UPDATE_ALL);
    

        return allowed;
    }

// ShifuEvents.cauldronLevelChange @1.17
    /** CauldronLevelChangeEvent。vanilla が置いたあと。 */
    public static boolean cauldronLevelChange(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                           final org.bukkit.craftbukkit.block.CraftBlockState before,
                                           final net.minecraft.world.entity.Entity entity,
                                           final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed =
                org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
        final org.bukkit.event.block.CauldronLevelChangeEvent event =
                new org.bukkit.event.block.CauldronLevelChangeEvent(
                        CraftBlock.at(level, pos), entity == null ? null : entity.getBukkitEntity(), reason, placed);
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed,
                net.minecraft.world.level.block.Block.UPDATE_ALL);
    

        return allowed;
    }
// @..1.16.5

    // 1.17.1 の大釜(水・溶岩・粉雪の段の別々のブロック)の CauldronLevelChangeEvent は 1.16.5 に無い
// @end

    // ------------------------------------------------------------ クリック

// ShifuEvents.interactBlock @1.21.3..
    /**
     * ブロックへの右クリック。{@code useItemOn} の先頭、状態を読んだ直後で、
     * まだ何も起きていない。Paper と同じ位置・同じ引数で発火する。
     *
     * @return 発火したイベント。登録が無ければ null
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayerGameMode.java.patch:340}
     */
    public static org.bukkit.event.player.PlayerInteractEvent interactBlock(
            final net.minecraft.server.level.ServerPlayerGameMode gameMode, final ServerPlayer player,
            final net.minecraft.world.level.Level level, final net.minecraft.world.item.ItemStack itemStack,
            final net.minecraft.world.InteractionHand hand, final net.minecraft.world.phys.BlockHitResult hitResult,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return null;
        }

        final BlockPos pos = hitResult.getBlockPos();
        final boolean cancelledBlock = gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SPECTATOR
                && state.getMenuProvider(level, pos) == null;
        final boolean cancelledItem = player.getCooldowns().isOnCooldown(itemStack);
        final org.bukkit.event.player.PlayerInteractEvent event = CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK, pos, hitResult.getDirection(), itemStack,
                cancelledBlock, cancelledItem, hand, hitResult.getLocation());
        gameMode.firedInteract = true;
        gameMode.interactResult = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;
        gameMode.interactPosition = pos.immutable();
        gameMode.interactHand = hand;
        gameMode.interactItemStack = itemStack.copy();

        return event;
    }



// ShifuEvents.interactBlock @1.19.2..1.21.1
    /** 右クリックのうち、手に持った物の使用だけが拒まれたか。拒まれていれば手元を送り直す。 */
    /**
     * PlayerInteractEvent(ブロックへの右クリック)。{@code useItemOn} の先頭、
     * ブロックの状態を読んだ直後。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     *
     * <p>Paper は {@code firedInteract} などのフィールドに控えて packet 側の二重発火を避けるが、
     * Shifu はその経路を持たないので控えない。
     */
    public static org.bukkit.event.player.PlayerInteractEvent interactBlock(
            final net.minecraft.server.level.ServerPlayerGameMode gameMode, final ServerPlayer player,
            final net.minecraft.world.level.Level level, final net.minecraft.world.item.ItemStack itemStack,
            final net.minecraft.world.InteractionHand hand, final net.minecraft.world.phys.BlockHitResult hitResult,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return null;
        }

        final BlockPos pos = hitResult.getBlockPos();
        final boolean cancelledBlock = gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SPECTATOR
                && state.getMenuProvider(level, pos) == null;
        final boolean cancelledItem = player.getCooldowns().isOnCooldown(itemStack.getItem());

        final org.bukkit.event.player.PlayerInteractEvent shifuEvent = CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK, pos, hitResult.getDirection(), itemStack,
                cancelledBlock, cancelledItem, hand, hitResult.getLocation());
        PlayerEvents.recordInteract(player, pos, hand, itemStack,
                shifuEvent.useItemInHand() == org.bukkit.event.Event.Result.DENY);
        return shifuEvent;
    }



// ShifuEvents.interactBlock @1.16.4..1.18.2
    /** 右クリックのうち、手に持った物の使用だけが拒まれたか。拒まれていれば手元を送り直す。 */
    /**
     * PlayerInteractEvent(ブロックへの右クリック)。{@code useItemOn} の先頭、
     * ブロックの状態を読んだ直後。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     *
     * <p>Paper は {@code firedInteract} などのフィールドに控えて packet 側の二重発火を避けるが、
     * Shifu はその経路を持たないので控えない。
     */
    public static org.bukkit.event.player.PlayerInteractEvent interactBlock(
            final net.minecraft.server.level.ServerPlayerGameMode gameMode, final ServerPlayer player,
            final net.minecraft.world.level.Level level, final net.minecraft.world.item.ItemStack itemStack,
            final net.minecraft.world.InteractionHand hand, final net.minecraft.world.phys.BlockHitResult hitResult,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return null;
        }

        final BlockPos pos = hitResult.getBlockPos();
        // 1.18.2 の callPlayerInteractEvent は「品を使わせない」を別の引数で取らない。
        // Paper と同じく、クールダウン中はブロック側の拒否に混ぜる
        // (Paper-Server src/main/java/net/minecraft/server/level/ServerPlayerGameMode.java:559)
        final boolean cancelledBlock =
                (gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SPECTATOR
                        && state.getMenuProvider(level, pos) == null)
                        || player.getCooldowns().isOnCooldown(itemStack.getItem());

        final org.bukkit.event.player.PlayerInteractEvent shifuEvent = CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK, pos, hitResult.getDirection(), itemStack,
                cancelledBlock, hand, hitResult.getLocation());
        PlayerEvents.recordInteract(player, pos, hand, itemStack,
                shifuEvent.useItemInHand() == org.bukkit.event.Event.Result.DENY);
        return shifuEvent;
    }



// ShifuEvents.interactBlock @1.19..1.19.1
    /** 右クリックのうち、手に持った物の使用だけが拒まれたか。拒まれていれば手元を送り直す。 */
    /**
     * PlayerInteractEvent(ブロックへの右クリック)。{@code useItemOn} の先頭、
     * ブロックの状態を読んだ直後。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     *
     * <p>Paper は {@code firedInteract} などのフィールドに控えて packet 側の二重発火を避けるが、
     * Shifu はその経路を持たないので控えない。
     */
    public static org.bukkit.event.player.PlayerInteractEvent interactBlock(
            final net.minecraft.server.level.ServerPlayerGameMode gameMode, final ServerPlayer player,
            final net.minecraft.world.level.Level level, final net.minecraft.world.item.ItemStack itemStack,
            final net.minecraft.world.InteractionHand hand, final net.minecraft.world.phys.BlockHitResult hitResult,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return null;
        }

        final BlockPos pos = hitResult.getBlockPos();
        // 1.19.1 の callPlayerInteractEvent は「品を使わせない」を別の引数で取らない。
        // Paper と同じく、クールダウン中はブロック側の拒否に混ぜる
        // (Paper-Server HEAD src/main/java/net/minecraft/server/level/ServerPlayerGameMode.java:521-525)
        final boolean cancelledBlock =
                (gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SPECTATOR
                        && state.getMenuProvider(level, pos) == null)
                        || player.getCooldowns().isOnCooldown(itemStack.getItem());

        final org.bukkit.event.player.PlayerInteractEvent shifuEvent = CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK, pos, hitResult.getDirection(), itemStack,
                cancelledBlock, hand, hitResult.getLocation());
        PlayerEvents.recordInteract(player, pos, hand, itemStack,
                shifuEvent.useItemInHand() == org.bukkit.event.Event.Result.DENY);
        return shifuEvent;
    }



// ShifuEvents.interactBlock @..1.16.3
    /** 右クリックのうち、手に持った物の使用だけが拒まれたか。拒まれていれば手元を送り直す。 */
    /**
     * PlayerInteractEvent(ブロックへの右クリック)。{@code useItemOn} の先頭、
     * ブロックの状態を読んだ直後。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     *
     * <p>Paper は {@code firedInteract} などのフィールドに控えて packet 側の二重発火を避けるが、
     * Shifu はその経路を持たないので控えない。
     */
    public static org.bukkit.event.player.PlayerInteractEvent interactBlock(
            final net.minecraft.server.level.ServerPlayerGameMode gameMode, final ServerPlayer player,
            final net.minecraft.world.level.Level level, final net.minecraft.world.item.ItemStack itemStack,
            final net.minecraft.world.InteractionHand hand, final net.minecraft.world.phys.BlockHitResult hitResult,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return null;
        }

        final BlockPos pos = hitResult.getBlockPos();
        // 1.18.2 の callPlayerInteractEvent は「品を使わせない」を別の引数で取らない。
        // Paper と同じく、クールダウン中はブロック側の拒否に混ぜる
        // (Paper-Server src/main/java/net/minecraft/server/level/ServerPlayerGameMode.java:559)
        final boolean cancelledBlock =
                (gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SPECTATOR
                        && state.getMenuProvider(level, pos) == null)
                        || player.getCooldowns().isOnCooldown(itemStack.getItem());

        final org.bukkit.event.player.PlayerInteractEvent shifuEvent = CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK, pos, hitResult.getDirection(), itemStack,
                cancelledBlock, hand);
        PlayerEvents.recordInteract(player, pos, hand, itemStack,
                shifuEvent.useItemInHand() == org.bukkit.event.Event.Result.DENY);
        return shifuEvent;
    }

// ShifuEvents.interactBlockDenied @1.17..
    /**
     * ブロックへの右クリックが拒まれたとき。Paper と同じくクライアントの画面を直して返る。
     */
    public static net.minecraft.world.InteractionResult interactBlockDenied(
            final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof net.minecraft.world.level.block.CakeBlock) {
            player.getBukkitEntity().sendHealthUpdate(); // SPIGOT-1341 - ケーキの分の体力を戻す
        } else if (state.is(net.minecraft.world.level.block.Blocks.JIGSAW)
                || state.is(net.minecraft.world.level.block.Blocks.STRUCTURE_BLOCK)
                || state.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerClosePacket(player.containerMenu.containerId));
        }

        player.containerMenu.sendAllDataToRemote();

        return event.useItemInHand() != org.bukkit.event.Event.Result.ALLOW
                ? net.minecraft.world.InteractionResult.SUCCESS
                : net.minecraft.world.InteractionResult.PASS;
    }

// ShifuEvents.interactBlockDenied @1.16.1..1.16.5
    /**
     * ブロックへの右クリックが拒まれたとき。Paper と同じくクライアントの画面を直して返る。
     */
    public static net.minecraft.world.InteractionResult interactBlockDenied(
            final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof net.minecraft.world.level.block.CakeBlock) {
            player.getBukkitEntity().sendHealthUpdate(); // SPIGOT-1341 - ケーキの分の体力を戻す
        } else if (state.is(net.minecraft.world.level.block.Blocks.JIGSAW)
                || state.is(net.minecraft.world.level.block.Blocks.STRUCTURE_BLOCK)
                || state.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerClosePacket(player.containerMenu.containerId));
        }

        ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();

        return event.useItemInHand() != org.bukkit.event.Event.Result.ALLOW
                ? net.minecraft.world.InteractionResult.SUCCESS
                : net.minecraft.world.InteractionResult.PASS;
    }

// ShifuEvents.interactBlockDenied @1.15..1.15.2
    /**
     * ブロックへの右クリックが拒まれたとき。Paper と同じくクライアントの画面を直して返る。
     */
    public static net.minecraft.world.InteractionResult interactBlockDenied(
            final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof net.minecraft.world.level.block.CakeBlock) {
            player.getBukkitEntity().sendHealthUpdate(); // SPIGOT-1341 - ケーキの分の体力を戻す
        } else if (state.getBlock() == net.minecraft.world.level.block.Blocks.JIGSAW
                || state.getBlock() == net.minecraft.world.level.block.Blocks.STRUCTURE_BLOCK
                || state.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerClosePacket(player.containerMenu.containerId));
        }

        ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();

        return event.useItemInHand() != org.bukkit.event.Event.Result.ALLOW
                ? net.minecraft.world.InteractionResult.SUCCESS
                : net.minecraft.world.InteractionResult.PASS;
    }

// ShifuEvents.interactBlockDenied @..1.14.4
    /**
     * ブロックへの右クリックが拒まれたとき。Paper と同じくクライアントの画面を直して返る。
     */
    public static net.minecraft.world.InteractionResult interactBlockDenied(
            final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player,
            final net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof net.minecraft.world.level.block.CakeBlock) {
            player.getBukkitEntity().sendHealthUpdate(); // SPIGOT-1341 - ケーキの分の体力を戻す
        } else if (state.getBlock() == net.minecraft.world.level.block.Blocks.JIGSAW_BLOCK
                || state.getBlock() == net.minecraft.world.level.block.Blocks.STRUCTURE_BLOCK
                || state.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerClosePacket(player.containerMenu.containerId));
        }

        ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();

        return event.useItemInHand() != org.bukkit.event.Event.Result.ALLOW
                ? net.minecraft.world.InteractionResult.SUCCESS
                : net.minecraft.world.InteractionResult.PASS;
    }

// ShifuEvents.interactItemAllowed @1.17..1.21.1
    public static boolean interactItemAllowed(final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player) {
        if (event == null || event.useItemInHand() != org.bukkit.event.Event.Result.DENY) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();

        return false;
    }

// ShifuEvents.interactItemAllowed @1.21.3..
    /** 右クリックのうち、手に持った物の使用が拒まれていなければ true。拒まれていれば手元を送り直して false。 */
    public static boolean interactItemAllowed(final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player) {
        if (event == null || event.useItemInHand() != org.bukkit.event.Event.Result.DENY) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();

        return false;
    }

// ShifuEvents.interactItemAllowed @..1.16.5
    public static boolean interactItemAllowed(final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player) {
        if (event == null || event.useItemInHand() != org.bukkit.event.Event.Result.DENY) {
            return true;
        }

        ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();

        return false;
    }

// ShifuEvents.interactBlockLeft @1.21.5..
    /**
     * ブロックへの左クリック(壊し始め)。vanilla の権限判定のあと、
     * クリエイティブの即時破壊より前。Paper と同じ位置。
     *
     * @return 続けてよいか
     */
    public static boolean interactBlockLeft(final ServerPlayer player, final BlockPos pos, final net.minecraft.core.Direction direction) {
        leftItemDenied = false;

        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerInteractEvent event = CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.LEFT_CLICK_BLOCK, pos, direction,
                player.getInventory().getSelectedItem(), net.minecraft.world.InteractionHand.MAIN_HAND);
        leftItemDenied = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;

        return !event.isCancelled();
    }

// ShifuEvents.interactBlockLeft @1.21.3..1.21.4
    /**
     * ブロックへの左クリック(壊し始め)。vanilla の権限判定のあと、
     * クリエイティブの即時破壊より前。Paper と同じ位置。
     *
     * @return 続けてよいか
     */
    public static boolean interactBlockLeft(final ServerPlayer player, final BlockPos pos, final net.minecraft.core.Direction direction) {
        leftItemDenied = false;

        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerInteractEvent event = CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.LEFT_CLICK_BLOCK, pos, direction,
                player.getInventory().getSelected(), net.minecraft.world.InteractionHand.MAIN_HAND);
        leftItemDenied = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;

        return !event.isCancelled();
    }

// ShifuEvents.leftItemDenied @1.21.3..
    /** {@link #interactBlockLeft} が出したイベントで、手の物の使用が DENY にされたか。出さなければ false。 */
    private static boolean leftItemDenied;

// ShifuEvents.leftItemDenied @1.21.3..
    /**
     * 左クリックで壊し始めるとき、ブロックを叩いたあと(BlockDamageEvent の前)。{@link #interactBlockLeft} の
     * イベントで手の物の使用が DENY なら、Paper と同じくそこで抜ける。
     *
     * @return 抜けるか
     */
    public static boolean leftItemDenied() {
        final boolean denied = leftItemDenied;
        leftItemDenied = false;

        return denied;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ ログイン

    private static final java.util.concurrent.atomic.AtomicInteger PRE_LOGIN_THREADS = new java.util.concurrent.atomic.AtomicInteger();

// ShifuEvents.preLogin @1.21.9
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.9):
     * Paper@0ff899dae3 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:228(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.name(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.10
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.10):
     * Paper@8043efd4d0 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:228(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.name(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.11
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.11):
     * Paper@c5eb0790f1 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:229(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.name(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @26.1.1
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 26.1.1):
     * Paper@77c0866f5f paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:229(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.name(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @26.1.2
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 26.1.2):
     * Paper@e4e17fc90d paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:237(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.name(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @26.2
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:251}
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.name(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @26.3..
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 26.3):
     * Paper@e415f5e030 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:248(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.name(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.3
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.3):
     * Paper-Server@5e54507af src/main/java/net/minecraft/server/network/ServerLoginPacketListenerImpl.java:356(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.getName(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.4
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.4):
     * Paper@12d8fe0beb paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:244(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.getName(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.5
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.5):
     * Paper@39203a65e0 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:242(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.getName(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.6
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.6):
     * Paper@4d854e66b8 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:242(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.getName(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.7
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.7):
     * Paper@e792779dd8 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:211(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.getName(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.preLogin @1.21.8
    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>読んだ位置(Paper 1.21.8):
     * Paper@29c8822d90 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:211(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        if (!listener.shifuConnection().channel.eventLoop().inEventLoop() && !listener.shifuConnection().isConnected()) {
            return false;
        }

        final Thread thread = new Thread("Shifu pre-login #" + PRE_LOGIN_THREADS.incrementAndGet()) {
            @Override
            public void run() {
                try {
                    final com.mojang.authlib.GameProfile accepted = callPreLoginEvents(listener, profile);

                    if (accepted != null) {
                        listener.shifuStartClientVerification(accepted);
                    }
                } catch (final Exception e) {
                    listener.disconnect(Component.literal("Failed to verify username!"));
                    org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING, "Exception verifying " + profile.getName(), e);
                }
            }
        };
        thread.setUncaughtExceptionHandler(new net.minecraft.DefaultUncaughtExceptionHandler(org.slf4j.LoggerFactory.getLogger("Shifu")));
        thread.start();

        return false;
    }

// ShifuEvents.callPreLoginEvents @26.3..
    /** Paper の {@code callPlayerPreLoginEvents} と同じ手順。弾かれたら切断して null。 */
    private static com.mojang.authlib.GameProfile callPreLoginEvents(
            final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
            final com.mojang.authlib.GameProfile original)
            throws InterruptedException, java.util.concurrent.ExecutionException {
        final net.minecraft.network.Connection connection = listener.shifuConnection();
        final org.bukkit.craftbukkit.CraftServer server = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();
        final java.net.InetAddress address = inetAddress(connection.getRemoteAddress());
        final java.net.SocketAddress rawAddress = connection.channel.remoteAddress();

        com.destroystokyo.paper.profile.PlayerProfile profile = com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(original);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent asyncEvent = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                original.name(), address, rawAddress, original.id(), listener.transferred, profile,
                connection.hostname, listener.paperLoginConnection);
        server.getPluginManager().callEvent(asyncEvent);
        profile = asyncEvent.getPlayerProfile();
        profile.complete(true);

        final com.mojang.authlib.GameProfile accepted = com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(profile);

        if (listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerPreLoginEvent event =
                    new org.bukkit.event.player.PlayerPreLoginEvent(accepted.name(), address, accepted.id());

            if (asyncEvent.getResult() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                event.disallow(asyncEvent.getResult(), asyncEvent.kickMessage());
            }

            final org.bukkit.craftbukkit.util.Waitable<org.bukkit.event.player.PlayerPreLoginEvent.Result> waitable =
                    new org.bukkit.craftbukkit.util.Waitable<>() {
                        @Override
                        protected org.bukkit.event.player.PlayerPreLoginEvent.Result evaluate() {
                            server.getPluginManager().callEvent(event);

                            return event.getResult();
                        }
                    };
            server.getServer().processQueue.add(waitable);

            // 待つあいだの例外は包まずに投げる。呼び元が Paper と同じく切って、その例外を記録に出す
            if (waitable.get() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                listener.disconnect(PaperAdventure.asVanilla(event.kickMessage()));

                return null;
            }
        } else if (asyncEvent.getLoginResult() != org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            listener.disconnect(PaperAdventure.asVanilla(asyncEvent.kickMessage()));

            return null;
        }

        return accepted;
    }

// ShifuEvents.callPreLoginEvents @1.21.9..26.2
    /** Paper の {@code callPlayerPreLoginEvents} と同じ手順。弾かれたら切断して null。 */
    private static com.mojang.authlib.GameProfile callPreLoginEvents(
            final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
            final com.mojang.authlib.GameProfile original)
            throws InterruptedException, java.util.concurrent.ExecutionException {
        final net.minecraft.network.Connection connection = listener.shifuConnection();
        final org.bukkit.craftbukkit.CraftServer server = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();
        final java.net.InetAddress address = inetAddress(connection.getRemoteAddress());
        final java.net.InetAddress rawAddress = inetAddress(connection.channel.remoteAddress());

        com.destroystokyo.paper.profile.PlayerProfile profile = com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(original);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent asyncEvent = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                original.name(), address, rawAddress, original.id(), listener.transferred, profile,
                connection.hostname, listener.paperLoginConnection);
        server.getPluginManager().callEvent(asyncEvent);
        profile = asyncEvent.getPlayerProfile();
        profile.complete(true);

        final com.mojang.authlib.GameProfile accepted = com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(profile);

        if (listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerPreLoginEvent event =
                    new org.bukkit.event.player.PlayerPreLoginEvent(accepted.name(), address, accepted.id());

            if (asyncEvent.getResult() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                event.disallow(asyncEvent.getResult(), asyncEvent.kickMessage());
            }

            final org.bukkit.craftbukkit.util.Waitable<org.bukkit.event.player.PlayerPreLoginEvent.Result> waitable =
                    new org.bukkit.craftbukkit.util.Waitable<>() {
                        @Override
                        protected org.bukkit.event.player.PlayerPreLoginEvent.Result evaluate() {
                            server.getPluginManager().callEvent(event);

                            return event.getResult();
                        }
                    };
            server.getServer().processQueue.add(waitable);

            // 待つあいだの例外は包まずに投げる。呼び元が Paper と同じく切って、その例外を記録に出す
            if (waitable.get() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                listener.disconnect(PaperAdventure.asVanilla(event.kickMessage()));

                return null;
            }
        } else if (asyncEvent.getLoginResult() != org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            listener.disconnect(PaperAdventure.asVanilla(asyncEvent.kickMessage()));

            return null;
        }

        return accepted;
    }

// ShifuEvents.callPreLoginEvents @1.21.7..1.21.8
    /** Paper の {@code callPlayerPreLoginEvents} と同じ手順。弾かれたら切断して null。 */
    private static com.mojang.authlib.GameProfile callPreLoginEvents(
            final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
            final com.mojang.authlib.GameProfile original)
            throws InterruptedException, java.util.concurrent.ExecutionException {
        final net.minecraft.network.Connection connection = listener.shifuConnection();
        final org.bukkit.craftbukkit.CraftServer server = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();
        final java.net.InetAddress address = inetAddress(connection.getRemoteAddress());
        final java.net.InetAddress rawAddress = inetAddress(connection.channel.remoteAddress());

        com.destroystokyo.paper.profile.PlayerProfile profile = com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(original);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent asyncEvent = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                original.getName(), address, rawAddress, original.getId(), listener.transferred, profile,
                connection.hostname, listener.paperLoginConnection);
        server.getPluginManager().callEvent(asyncEvent);
        profile = asyncEvent.getPlayerProfile();
        profile.complete(true);

        final com.mojang.authlib.GameProfile accepted = com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(profile);

        if (listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerPreLoginEvent event =
                    new org.bukkit.event.player.PlayerPreLoginEvent(accepted.getName(), address, accepted.getId());

            if (asyncEvent.getResult() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                event.disallow(asyncEvent.getResult(), asyncEvent.kickMessage());
            }

            final org.bukkit.craftbukkit.util.Waitable<org.bukkit.event.player.PlayerPreLoginEvent.Result> waitable =
                    new org.bukkit.craftbukkit.util.Waitable<>() {
                        @Override
                        protected org.bukkit.event.player.PlayerPreLoginEvent.Result evaluate() {
                            server.getPluginManager().callEvent(event);

                            return event.getResult();
                        }
                    };
            server.getServer().processQueue.add(waitable);

            // 待つあいだの例外は包まずに投げる。呼び元が Paper と同じく切って、その例外を記録に出す
            if (waitable.get() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                listener.disconnect(PaperAdventure.asVanilla(event.kickMessage()));

                return null;
            }
        } else if (asyncEvent.getLoginResult() != org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            listener.disconnect(PaperAdventure.asVanilla(asyncEvent.kickMessage()));

            return null;
        }

        return accepted;
    }

// ShifuEvents.callPreLoginEvents @1.21.3..1.21.6
    /** Paper の {@code callPlayerPreLoginEvents} と同じ手順。弾かれたら切断して null。 */
    private static com.mojang.authlib.GameProfile callPreLoginEvents(
            final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
            final com.mojang.authlib.GameProfile original)
            throws InterruptedException, java.util.concurrent.ExecutionException {
        final net.minecraft.network.Connection connection = listener.shifuConnection();
        final org.bukkit.craftbukkit.CraftServer server = (org.bukkit.craftbukkit.CraftServer) org.bukkit.Bukkit.getServer();
        final java.net.InetAddress address = inetAddress(connection.getRemoteAddress());
        final java.net.InetAddress rawAddress = inetAddress(connection.channel.remoteAddress());

        com.destroystokyo.paper.profile.PlayerProfile profile = com.destroystokyo.paper.profile.CraftPlayerProfile.asBukkitCopy(original);
        final org.bukkit.event.player.AsyncPlayerPreLoginEvent asyncEvent = new org.bukkit.event.player.AsyncPlayerPreLoginEvent(
                original.getName(), address, rawAddress, original.getId(), listener.transferred, profile,
                connection.hostname);
        server.getPluginManager().callEvent(asyncEvent);
        profile = asyncEvent.getPlayerProfile();
        profile.complete(true);

        final com.mojang.authlib.GameProfile accepted = com.destroystokyo.paper.profile.CraftPlayerProfile.asAuthlibCopy(profile);

        if (listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerPreLoginEvent event =
                    new org.bukkit.event.player.PlayerPreLoginEvent(accepted.getName(), address, accepted.getId());

            if (asyncEvent.getResult() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                event.disallow(asyncEvent.getResult(), asyncEvent.kickMessage());
            }

            final org.bukkit.craftbukkit.util.Waitable<org.bukkit.event.player.PlayerPreLoginEvent.Result> waitable =
                    new org.bukkit.craftbukkit.util.Waitable<>() {
                        @Override
                        protected org.bukkit.event.player.PlayerPreLoginEvent.Result evaluate() {
                            server.getPluginManager().callEvent(event);

                            return event.getResult();
                        }
                    };
            server.getServer().processQueue.add(waitable);

            // 待つあいだの例外は包まずに投げる。呼び元が Paper と同じく切って、その例外を記録に出す
            if (waitable.get() != org.bukkit.event.player.PlayerPreLoginEvent.Result.ALLOWED) {
                listener.disconnect(PaperAdventure.asVanilla(event.kickMessage()));

                return null;
            }
        } else if (asyncEvent.getLoginResult() != org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            listener.disconnect(PaperAdventure.asVanilla(asyncEvent.kickMessage()));

            return null;
        }

        return accepted;
    }



// ShifuEvents.inetAddress @..1.21.1
    private static java.net.InetAddress inetAddress(final java.net.SocketAddress address) {
        return address instanceof java.net.InetSocketAddress inet ? inet.getAddress() : java.net.InetAddress.getLoopbackAddress();
    }

// ShifuEvents.inetAddress @1.21.3..
    private static java.net.InetAddress inetAddress(final java.net.SocketAddress address) {
        return address instanceof java.net.InetSocketAddress inet ? inet.getAddress() : java.net.InetAddress.getLoopbackAddress();
    }

// ShifuEvents.refusedConnection @1.21.9..
    /** placeNewPlayer の頭で PlayerLoginEvent が断った接続。{@link #loginRefused} が 1 回だけ読む。 */
    private static net.minecraft.network.Connection refusedConnection;

// ShifuEvents.loginRefused @1.21.9..
    /**
     * placeNewPlayer の頭で PlayerLoginEvent が断ったか。読んだら控えを消す。
     * 1.21.9 から vanilla は PrepareSpawnTask.Ready.spawn で placeNewPlayer のあとに
     * loadAndSpawnEnderPearls と loadAndSpawnParentVehicle を続けるので、断った接続ではそこを飛ばす。
     */
    public static boolean loginRefused(final net.minecraft.network.Connection connection) {
        if (refusedConnection != connection) {
            return false;
        }

        refusedConnection = null;

        return true;
    }

// ShifuEvents.playerLogin @26.3..
    /**
     * PlayerLoginEvent。世界に入れる直前({@code placeNewPlayer} の先頭)で、
     * 禁止・ホワイトリスト・満員の判定は vanilla が済ませている。
     * Paper はログインの段(成功のパケットと、同じ UUID の既存のプレイヤーを切る前)で出し、
     * そこは vanilla では ServerPlayer がまだ無いので、Paper は自分で作って参加まで持ち回る。
     *
     * <p>ここで出すのは login-event = vanilla(既定)のとき。login-event = paper({@link ShifuBootstrap#paperLoginEvent})
     * のときは、PlayerLoginEvent に登録があれば {@link #playerLoginCheck} が Paper と同じくログインの段で出すので、
     * ここでは出さない。ログインの段を通らずに placeNewPlayer へ来たもの(ログインの段のあとに登録されたときなど)だけ、
     * ここで出して、断られたら接続を切る。
     *
     * @return 続けてよいか。弾かれたら切断して false
     */
    public static boolean playerLogin(final net.minecraft.network.Connection connection, final ServerPlayer player) {
        if (!listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return true;
        }

        // login-event = paper のとき、ログインの段で PlayerLoginEvent を出して通した接続(playerLoginCheck)。ここではもう出さない
        if (LOGIN_STAGE.remove(connection) != null) {
            return true;
        }

        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname,
                // realAddress は Paper と同じく接続そのものの IP アドレス(port を含む。HorriblePlayerLoginEventHack)
                inetAddress(connection.getRemoteAddress()), connection.channel.remoteAddress());
        event.callEvent();

        if (event.getResult() != org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            // vanilla も同じ場面(handleConfigurationFinished で canPlayerLogin が断ったとき)は設定の段の
            // listener の disconnect で切る。理由のパケットを送ってから閉じる
            if (connection.getPacketListener()
                    instanceof net.minecraft.server.network.ServerCommonPacketListenerImpl common) {
                common.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
            } else {
                connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
            }

            // 呼び元が placeNewPlayer のあとに続く真珠と乗り物の読み込みを飛ばせるように控える(loginRefused)
            refusedConnection = connection;

            return false;
        }

        return true;
    }

// ShifuEvents.playerLogin @1.21.9..26.2
    /**
     * PlayerLoginEvent。世界に入れる直前({@code placeNewPlayer} の先頭)で、
     * 禁止・ホワイトリスト・満員の判定は vanilla が済ませている。
     * Paper はログインの段(成功のパケットと、同じ UUID の既存のプレイヤーを切る前)で出し、
     * そこは vanilla では ServerPlayer がまだ無いので、Paper は自分で作って参加まで持ち回る。
     *
     * <p>ここで出すのは login-event = vanilla(既定)のとき。login-event = paper({@link ShifuBootstrap#paperLoginEvent})
     * のときは、PlayerLoginEvent に登録があれば {@link #playerLoginCheck} が Paper と同じくログインの段で出すので、
     * ここでは出さない。ログインの段を通らずに placeNewPlayer へ来たもの(ログインの段のあとに登録されたときなど)だけ、
     * ここで出して、断られたら接続を切る。
     *
     * @return 続けてよいか。弾かれたら切断して false
     */
    public static boolean playerLogin(final net.minecraft.network.Connection connection, final ServerPlayer player) {
        if (!listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return true;
        }

        // login-event = paper のとき、ログインの段で PlayerLoginEvent を出して通した接続(playerLoginCheck)。ここではもう出さない
        if (LOGIN_STAGE.remove(connection) != null) {
            return true;
        }

        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname,
                inetAddress(connection.getRemoteAddress()), inetAddress(connection.channel.remoteAddress()));
        event.callEvent();

        if (event.getResult() != org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            // vanilla も同じ場面(handleConfigurationFinished で canPlayerLogin が断ったとき)は設定の段の
            // listener の disconnect で切る。理由のパケットを送ってから閉じる
            if (connection.getPacketListener()
                    instanceof net.minecraft.server.network.ServerCommonPacketListenerImpl common) {
                common.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
            } else {
                connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
            }

            // 呼び元が placeNewPlayer のあとに続く真珠と乗り物の読み込みを飛ばせるように控える(loginRefused)
            refusedConnection = connection;

            return false;
        }

        return true;
    }

// ShifuEvents.playerLogin @1.21.3..1.21.8
    /**
     * PlayerLoginEvent。世界に入れる直前({@code placeNewPlayer} の先頭)で、
     * 禁止・ホワイトリスト・満員の判定は vanilla が済ませている。
     * Paper はログインの段(成功のパケットと、同じ UUID の既存のプレイヤーを切る前)で出し、
     * そこは vanilla では ServerPlayer がまだ無いので、Paper は自分で作って参加まで持ち回る。
     *
     * <p>ここで出すのは login-event = vanilla(既定)のとき。login-event = paper({@link ShifuBootstrap#paperLoginEvent})
     * のときは、PlayerLoginEvent に登録があれば {@link #playerLoginCheck} が Paper と同じくログインの段で出すので、
     * ここでは出さない。ログインの段を通らずに placeNewPlayer へ来たもの(ログインの段のあとに登録されたときなど)だけ、
     * ここで出して、断られたら接続を切る。
     *
     * @return 続けてよいか。弾かれたら切断して false
     */
    public static boolean playerLogin(final net.minecraft.network.Connection connection, final ServerPlayer player) {
        if (!listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return true;
        }

        // login-event = paper のとき、ログインの段で PlayerLoginEvent を出して通した接続(playerLoginCheck)。ここではもう出さない
        if (LOGIN_STAGE.remove(connection) != null) {
            return true;
        }

        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname,
                inetAddress(connection.getRemoteAddress()), inetAddress(connection.channel.remoteAddress()));
        event.callEvent();

        if (event.getResult() != org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            // vanilla も同じ場面(handleConfigurationFinished で canPlayerLogin が断ったとき)は設定の段の
            // listener の disconnect で切る。理由のパケットを送ってから閉じる
            if (connection.getPacketListener()
                    instanceof net.minecraft.server.network.ServerCommonPacketListenerImpl common) {
                common.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
            } else {
                connection.disconnect(PaperAdventure.asVanilla(event.kickMessage()));
            }

            return false;
        }

        return true;
    }

// @1.21.3..
    // ------------------------------------------------------------ PlayerLoginEvent(ログインの段)
// @end

// ShifuEvents.LOGIN_STAGE @1.21.3..
    /**
     * ログインの段で PlayerLoginEvent を出して通した接続。値の player は参加まで持ち回る ServerPlayer
     * (同じ UUID のプレイヤーが入っていて持ち回らないとき、もう渡したときは null)。接続が消えれば落ちる。
     * 入れるのは login-event = paper のときの {@link #playerLoginCheck} だけで、vanilla(既定)のときは空のまま。
     */
    private static final java.util.Map<net.minecraft.network.Connection, LoginStage> LOGIN_STAGE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

// ShifuEvents.LoginStage @1.21.7..
    private static final class LoginStage {
        private ServerPlayer player;
        /** vanilla の判定が断ったのを、プラグインが通した。設定の段の終わりの判定も通す */
        private boolean overruled;
    }

// ShifuEvents.LoginStage @1.21.3..1.21.6
    private static final class LoginStage {
        private ServerPlayer player;
        /** PlayerLoginEvent に渡した ServerPlayer。持ち回らないときも入れる。retrieveCookie の応答を渡す相手 */
        private ServerPlayer eventPlayer;
    }

// ShifuEvents.loginEventPlayer @1.21.3..1.21.6
    /** ログインの段の PlayerLoginEvent に渡した ServerPlayer。出していなければ null。 */
    static ServerPlayer loginEventPlayer(final net.minecraft.network.Connection connection) {
        final LoginStage stage = LOGIN_STAGE.get(connection);
        return stage == null ? null : stage.eventPlayer;
    }

// ShifuEvents.playerLoginCheck @26.3..
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(verifyLoginAndFinishConnectionSetup)で、
     * vanilla の禁止・ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、
     * 圧縮と成功のパケットを送る前、同じ UUID の既存のプレイヤーを切る(disconnectAllPlayersWithProfile)前。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは設定の段の終わりの判定、
     * 持ち回りの入口、placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginCheck(
            final net.minecraft.server.MinecraftServer server, final net.minecraft.network.Connection connection,
            final com.mojang.authlib.GameProfile profile,
            final net.minecraft.network.chat.Component vanilla) {
        // login-event = vanilla(既定)では出さない。PlayerLoginEvent は placeNewPlayer の頭の playerLogin が出す
        if (!ShifuBootstrap.paperLoginEvent || !listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return vanilla;
        }

        final net.minecraft.server.players.PlayerList list = server.getPlayerList();
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // vanilla が設定の段の終わりに作るのと同じ形。設定はまだ無いので既定(Paper も同じ)
        final ServerPlayer player = new ServerPlayer(server, server.overworld(), profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname,
                inetAddress(connection.getRemoteAddress()), connection.channel.remoteAddress());
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final net.kyori.adventure.text.Component initial = vanilla == null ? null : PaperAdventure.asAdventure(vanilla);

        if (vanilla != null) {
            event.disallow(kind, initial);
        }

        event.callEvent();

        if (online != null) {
            // 進捗の入れ物の持ち主を、入っている人に戻す
            list.getPlayerAdvancements(online);
        }

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            final LoginStage stage = new LoginStage();
            stage.player = online == null ? player : null;
            stage.overruled = vanilla != null;
            LOGIN_STAGE.put(connection, stage);

            return null;
        }

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.kickMessage())) {
            return vanilla;
        }

        return PaperAdventure.asVanilla(event.kickMessage());
    }

// ShifuEvents.playerLoginCheck @1.21.7..26.2
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(verifyLoginAndFinishConnectionSetup)で、
     * vanilla の禁止・ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、
     * 圧縮と成功のパケットを送る前、同じ UUID の既存のプレイヤーを切る(disconnectAllPlayersWithProfile)前。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは設定の段の終わりの判定、
     * 持ち回りの入口、placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginCheck(
            final net.minecraft.server.MinecraftServer server, final net.minecraft.network.Connection connection,
            final com.mojang.authlib.GameProfile profile,
            final net.minecraft.network.chat.Component vanilla) {
        // login-event = vanilla(既定)では出さない。PlayerLoginEvent は placeNewPlayer の頭の playerLogin が出す
        if (!ShifuBootstrap.paperLoginEvent || !listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return vanilla;
        }

        final net.minecraft.server.players.PlayerList list = server.getPlayerList();
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // vanilla が設定の段の終わりに作るのと同じ形。設定はまだ無いので既定(Paper も同じ)
        final ServerPlayer player = new ServerPlayer(server, server.overworld(), profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname,
                inetAddress(connection.getRemoteAddress()), inetAddress(connection.channel.remoteAddress()));
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final net.kyori.adventure.text.Component initial = vanilla == null ? null : PaperAdventure.asAdventure(vanilla);

        if (vanilla != null) {
            event.disallow(kind, initial);
        }

        event.callEvent();

        if (online != null) {
            // 進捗の入れ物の持ち主を、入っている人に戻す
            list.getPlayerAdvancements(online);
        }

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            final LoginStage stage = new LoginStage();
            stage.player = online == null ? player : null;
            stage.overruled = vanilla != null;
            LOGIN_STAGE.put(connection, stage);

            return null;
        }

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.kickMessage())) {
            return vanilla;
        }

        return PaperAdventure.asVanilla(event.kickMessage());
    }

// ShifuEvents.playerLoginCheck @1.21.6
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(verifyLoginAndFinishConnectionSetup)で、
     * vanilla の禁止・ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、
     * 圧縮と成功のパケットを送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは設定の段の終わりの判定、
     * 持ち回りの入口、placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginCheck(
            final net.minecraft.server.MinecraftServer server, final net.minecraft.network.Connection connection,
            final com.mojang.authlib.GameProfile profile,
            net.minecraft.network.chat.Component vanilla) {
        // login-event = vanilla(既定)では出さない。PlayerLoginEvent は placeNewPlayer の頭の playerLogin が出す
        if (!ShifuBootstrap.paperLoginEvent || !listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return vanilla;
        }

        final net.minecraft.server.players.PlayerList list = server.getPlayerList();
        // Paper と同じく、出す前に同じ UUID で入っている人(proxy-login = paper なら同じ名前の人も)を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // vanilla が設定の段の終わりに作るのと同じ形。設定はまだ無いので既定(Paper も同じ)
        final ServerPlayer player = new ServerPlayer(server, server.overworld(), profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        PlayerEvents.loginConnection(player, connection);
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname,
                inetAddress(connection.getRemoteAddress()), inetAddress(connection.channel.remoteAddress()));
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final net.kyori.adventure.text.Component initial = vanilla == null ? null : PaperAdventure.asAdventure(vanilla);

        if (vanilla != null) {
            event.disallow(kind, initial);
        }

        event.callEvent();

        if (online != null) {
            // 進捗の入れ物の持ち主を、入っている人に戻す
            list.getPlayerAdvancements(online);
        }

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            final LoginStage stage = new LoginStage();
            stage.player = online == null ? player : null;
            stage.eventPlayer = player;
            LOGIN_STAGE.put(connection, stage);

            return null;
        }

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.kickMessage())) {
            return vanilla;
        }

        return PaperAdventure.asVanilla(event.kickMessage());
    }

// ShifuEvents.playerLoginCheck @1.21.3..1.21.5
    /**
     * PlayerLoginEvent(login-event = paper のとき)。ログインの段(verifyLoginAndFinishConnectionSetup)で、
     * vanilla の禁止・ホワイトリスト・満員の判定({@code canPlayerLogin})の直後に出す。Paper と同じく、
     * 圧縮と成功のパケットを送る前。同じ UUID で入っている人は、Paper と同じく出す前に切る({@link #loginKickDuplicate})。
     *
     * <p>login-event = vanilla(既定。{@link ShifuBootstrap#paperLoginEvent} が false)のときと、登録が無いときは、
     * vanilla の判定をそのまま返し、{@link #LOGIN_STAGE} に何も入れない。このときは設定の段の終わりの判定、
     * 持ち回りの入口、placeNewPlayer の頭の {@link #playerLogin} の口が素通りになり、PlayerLoginEvent は
     * playerLogin が出す。
     *
     * <p>結果の初期値は vanilla の判定。断る文の翻訳のキーで KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginCheck(
            final net.minecraft.server.MinecraftServer server, final net.minecraft.network.Connection connection,
            final com.mojang.authlib.GameProfile profile,
            net.minecraft.network.chat.Component vanilla) {
        // login-event = vanilla(既定)では出さない。PlayerLoginEvent は placeNewPlayer の頭の playerLogin が出す
        if (!ShifuBootstrap.paperLoginEvent || !listening(org.bukkit.event.player.PlayerLoginEvent.getHandlerList())) {
            return vanilla;
        }

        final net.minecraft.server.players.PlayerList list = server.getPlayerList();
        // Paper と同じく、出す前に同じ UUID で入っている人(proxy-login = paper なら同じ名前の人も)を保存して切る(Paper は canPlayerLogin の頭で切る)
        final int kicked = loginKickDuplicate(list, profile);

        // Paper は切った人をその場で一覧から抜くので、満員の判定にその人を数えない。vanilla の切断では一覧から抜けるのが
        // あとの tick になる。vanilla の判定が満員で、切った人を除けば空きがあるなら、満員で断らない
        if (kicked > 0 && vanilla != null
                && loginKind(vanilla) == org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL
                && list.getPlayerCount() - kicked < list.getMaxPlayers()) {
            vanilla = null;
        }
        // 同じ UUID で入っている人(vanilla が通したときだけ、このあと切る)
        final ServerPlayer online = loginOnline(list, profile);
        // vanilla の getPlayerForLogin で作る(MOD がそこへ差し込んだ処理も通る)。設定はまだ無いので既定(Paper も同じ)。
        // 持ち回りの入口(hasLoginPlayer)は、まだ何も控えていないので素通りになる
        final ServerPlayer player = list.getPlayerForLogin(profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        PlayerEvents.loginConnection(player, connection);
        final org.bukkit.event.player.PlayerLoginEvent event = new org.bukkit.event.player.PlayerLoginEvent(
                player.getBukkitEntity(), connection.hostname,
                inetAddress(connection.getRemoteAddress()), inetAddress(connection.channel.remoteAddress()));
        final org.bukkit.event.player.PlayerLoginEvent.Result kind = loginKind(vanilla);
        final net.kyori.adventure.text.Component initial = vanilla == null ? null : PaperAdventure.asAdventure(vanilla);

        if (vanilla != null) {
            event.disallow(kind, initial);
        }

        event.callEvent();

        if (online != null) {
            // 進捗の入れ物の持ち主を、入っている人に戻す
            list.getPlayerAdvancements(online);
        }

        if (event.getResult() == org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED) {
            final LoginStage stage = new LoginStage();
            stage.player = online == null ? player : null;
            stage.eventPlayer = player;
            LOGIN_STAGE.put(connection, stage);

            return null;
        }

        if (vanilla != null && event.getResult() == kind && java.util.Objects.equals(initial, event.kickMessage())) {
            return vanilla;
        }

        return PaperAdventure.asVanilla(event.kickMessage());
    }

// ShifuEvents.loginOnline @1.21.9..
    /** 同じ UUID で入っているプレイヤー(vanilla がログインで切る相手)。 */
    private static ServerPlayer loginOnline(final net.minecraft.server.players.PlayerList list,
                                            final com.mojang.authlib.GameProfile profile) {
        final ServerPlayer known = list.getPlayer(profile.id());

        if (known != null) {
            return known;
        }

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.id())) {
                return player;
            }
        }

        return null;
    }

// ShifuEvents.loginKickDuplicate @1.21.3
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.21.3): Paper-Server@5e54507af src/main/java/net/minecraft/server/players/PlayerList.java:672
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
     *
     * @return 切った人の数(PlayerKickEvent で取り消された人は数えない)
     */
    private static int loginKickDuplicate(final net.minecraft.server.players.PlayerList list,
                                          final com.mojang.authlib.GameProfile profile) {
        final java.util.List<ServerPlayer> same = new java.util.ArrayList<>();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())
                    || ProxyForwarding.sameNameLogin(player, profile)) {
                same.add(player);
            }
        }

        int kicked = 0;

        for (final ServerPlayer player : same) {
            list.shifuSave(player);
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));

            if (PlayerEvents.kickPending(player)) {
                kicked++;
            } else {
                PlayerEvents.spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// ShifuEvents.loginKickDuplicate @1.21.4
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.21.4): Paper@12d8fe0be paper-server/patches/sources/net/minecraft/server/players/PlayerList.java.patch:493
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
     *
     * @return 切った人の数(PlayerKickEvent で取り消された人は数えない)
     */
    private static int loginKickDuplicate(final net.minecraft.server.players.PlayerList list,
                                          final com.mojang.authlib.GameProfile profile) {
        final java.util.List<ServerPlayer> same = new java.util.ArrayList<>();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())
                    || ProxyForwarding.sameNameLogin(player, profile)) {
                same.add(player);
            }
        }

        int kicked = 0;

        for (final ServerPlayer player : same) {
            list.shifuSave(player);
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));

            if (PlayerEvents.kickPending(player)) {
                kicked++;
            } else {
                PlayerEvents.spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// ShifuEvents.loginKickDuplicate @1.21.5
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.21.5): Paper@39203a65e paper-server/patches/sources/net/minecraft/server/players/PlayerList.java.patch:490
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
     *
     * @return 切った人の数(PlayerKickEvent で取り消された人は数えない)
     */
    private static int loginKickDuplicate(final net.minecraft.server.players.PlayerList list,
                                          final com.mojang.authlib.GameProfile profile) {
        final java.util.List<ServerPlayer> same = new java.util.ArrayList<>();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())
                    || ProxyForwarding.sameNameLogin(player, profile)) {
                same.add(player);
            }
        }

        int kicked = 0;

        for (final ServerPlayer player : same) {
            list.shifuSave(player);
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));

            if (PlayerEvents.kickPending(player)) {
                kicked++;
            } else {
                PlayerEvents.spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// ShifuEvents.loginKickDuplicate @1.21.6
    /**
     * login-event = paper で PlayerLoginEvent を出す前に、同じ UUID で入っている人を切る。Paper はログインの段の
     * canPlayerLogin の頭で、保存してから切り、そのあと PlayerLoginEvent を出す。PlayerKickEvent で取り消されたら
     * 入ったままになり、このログインでは vanilla も proxy-login の kickSameName も切り直さない
     * (Paper と同じく PlayerKickEvent は 1 回。PlayerEvents.spareLogin)。
     * 読んだ位置(Paper 1.21.6): Paper@4d854e66b paper-server/patches/sources/net/minecraft/server/players/PlayerList.java.patch:493
     * proxy-login も paper で online-mode なら、Paper と同じく名前が同じで UUID の違う人も一緒に切って数える。
     *
     * @return 切った人の数(PlayerKickEvent で取り消された人は数えない)
     */
    private static int loginKickDuplicate(final net.minecraft.server.players.PlayerList list,
                                          final com.mojang.authlib.GameProfile profile) {
        final java.util.List<ServerPlayer> same = new java.util.ArrayList<>();

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())
                    || ProxyForwarding.sameNameLogin(player, profile)) {
                same.add(player);
            }
        }

        int kicked = 0;

        for (final ServerPlayer player : same) {
            list.shifuSave(player);
            PlayerEvents.kickCause(org.bukkit.event.player.PlayerKickEvent.Cause.DUPLICATE_LOGIN);
            player.connection.disconnect(net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.duplicate_login"));

            if (PlayerEvents.kickPending(player)) {
                kicked++;
            } else {
                PlayerEvents.spareLogin(player, list.getServer().getTickCount());
            }
        }

        return kicked;
    }

// ShifuEvents.loginOnline @1.21.3..1.21.8
    /** 同じ UUID で入っているプレイヤー(vanilla がログインで切る相手)。 */
    private static ServerPlayer loginOnline(final net.minecraft.server.players.PlayerList list,
                                            final com.mojang.authlib.GameProfile profile) {
        final ServerPlayer known = list.getPlayer(profile.getId());

        if (known != null) {
            return known;
        }

        for (final ServerPlayer player : list.getPlayers()) {
            if (player.getUUID().equals(profile.getId())) {
                return player;
            }
        }

        return null;
    }

// ShifuEvents.loginKind @1.21.3..
    /** vanilla の canPlayerLogin が返した断る文の種類。翻訳のキーで見分ける(vanilla の文でなければ KICK_OTHER)。 */
    private static org.bukkit.event.player.PlayerLoginEvent.Result loginKind(
            final net.minecraft.network.chat.Component reason) {
        // ProfileWhitelistVerifyEvent のプラグインが差し替えた文(vanilla の翻訳のキーではない)
        if (reason != null && reason == PlayerEvents.whitelistKickGiven) {
            return org.bukkit.event.player.PlayerLoginEvent.Result.KICK_WHITELIST;
        }

        final String key = reason != null && reason.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable ? translatable.getKey() : "";

        return switch (key) {
            case "multiplayer.disconnect.banned.reason", "multiplayer.disconnect.banned_ip.reason" ->
                    org.bukkit.event.player.PlayerLoginEvent.Result.KICK_BANNED;
            case "multiplayer.disconnect.not_whitelisted" -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_WHITELIST;
            case "multiplayer.disconnect.server_full" -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_FULL;
            default -> org.bukkit.event.player.PlayerLoginEvent.Result.KICK_OTHER;
        };
    }

// ShifuEvents.playerLoginRecheck @1.21.7..
    /**
     * 設定の段の終わりに vanilla がもう一度見る canPlayerLogin の結果。ログインの段でプラグインが vanilla の
     * 判定を覆して通した接続は通す。それ以外は vanilla の判定のまま(login-event = vanilla のときはいつもそのまま)。
     * (Paper は判定を出し直し、ログインの段でプラグインが結果を変えていればそれを使う。)
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginRecheck(
            final net.minecraft.network.Connection connection, final net.minecraft.network.chat.Component vanilla) {
        final LoginStage stage = LOGIN_STAGE.get(connection);

        return stage != null && stage.overruled ? null : vanilla;
    }

// ShifuEvents.playerLoginRecheck @1.21.3..1.21.6
    /**
     * 設定の段の終わりに vanilla がもう一度見る canPlayerLogin の結果。ログインの段で PlayerLoginEvent を出して
     * 通した接続は、Paper と同じく判定しない(このバージョンの Paper は設定の段の終わりに判定しない)。それ以外は
     * vanilla の判定のまま(login-event = vanilla のときはいつもそのまま)。
     *
     * @return vanilla の行が使う断る文。通すなら null
     */
    public static net.minecraft.network.chat.Component playerLoginRecheck(
            final net.minecraft.network.Connection connection, final net.minecraft.network.chat.Component vanilla) {
        final LoginStage stage = LOGIN_STAGE.get(connection);

        return stage != null ? null : vanilla;
    }

// ShifuEvents.hasLoginPlayer @1.21.6..
    /**
     * vanilla が作る代わりに、ログインの段で作った ServerPlayer を渡すか。
     * login-event = vanilla のときは {@link #LOGIN_STAGE} が空なので false。
     */
    public static boolean hasLoginPlayer(final net.minecraft.network.Connection connection) {
        final LoginStage stage = LOGIN_STAGE.get(connection);

        return stage != null && stage.player != null;
    }

// ShifuEvents.hasLoginPlayer @1.21.3..1.21.5
    /**
     * getPlayerForLogin が作る代わりに、ログインの段で作った ServerPlayer を渡すか(同じ GameProfile で通したもの)。
     * login-event = vanilla のときは {@link #LOGIN_STAGE} が空なので false。
     */
    public static boolean hasLoginPlayer(final com.mojang.authlib.GameProfile profile) {
        return loginStage(profile) != null;
    }

// ShifuEvents.takeLoginPlayer @1.21.6..
    /**
     * ログインの段で作って PlayerLoginEvent に渡した ServerPlayer を、参加するプレイヤーとして渡す
     * (Paper と同じく、プラグインがイベントで持った Player が参加するプレイヤーになる)。
     */
    public static ServerPlayer takeLoginPlayer(final net.minecraft.server.players.PlayerList list,
                                               final net.minecraft.network.Connection connection,
                                               final net.minecraft.server.level.ClientInformation information) {
        final LoginStage stage = LOGIN_STAGE.get(connection);
        final ServerPlayer player = stage.player;
        stage.player = null;
        // vanilla はここで受け取った設定で作る。ログインの段では既定の設定で作ったので入れ直す(Paper も同じ)
        player.updateOptions(information);
        // UUID ごとの進捗の入れ物の持ち主を、このプレイヤーに戻す(あいだに同じ UUID の ServerPlayer が作られていても)
        list.getPlayerAdvancements(player);

        return player;
    }

// ShifuEvents.takeLoginPlayer @1.21.3..1.21.5
    /**
     * ログインの段で作って PlayerLoginEvent に渡した ServerPlayer を、参加するプレイヤーとして渡す
     * (Paper と同じく、プラグインがイベントで持った Player が参加するプレイヤーになる)。
     */
    public static ServerPlayer takeLoginPlayer(final net.minecraft.server.players.PlayerList list,
                                               final com.mojang.authlib.GameProfile profile,
                                               final net.minecraft.server.level.ClientInformation information) {
        final LoginStage stage = loginStage(profile);
        final ServerPlayer player = stage.player;
        stage.player = null;
        // vanilla はここで受け取った設定で作る。ログインの段では既定の設定で作ったので入れ直す(Paper も同じ)
        player.updateOptions(information);
        // UUID ごとの進捗の入れ物の持ち主を、このプレイヤーに戻す
        list.getPlayerAdvancements(player);

        return player;
    }

// ShifuEvents.spawnLoginPlayer @1.21.9..
    /**
     * PrepareSpawnTask.Ready.spawn の残りを、ログインの段で作った ServerPlayer で行う。vanilla の行と同じ順で、
     * 保存のデータを読み、出る位置に置き、placeNewPlayer、真珠と乗り物を読む。vanilla は出る世界で作るので、
     * オーバーワールドで作った ServerPlayer を出る世界へ移す(Paper も setServerLevel)。
     * 呼ばれるのは login-event = paper で持ち回るものがあるときだけ。
     */
    public static ServerPlayer spawnLoginPlayer(final net.minecraft.server.MinecraftServer server,
                                                final net.minecraft.server.players.NameAndId nameAndId,
                                                final org.slf4j.Logger logger,
                                                final net.minecraft.server.level.ServerLevel spawnLevel,
                                                final net.minecraft.world.phys.Vec3 spawnPosition,
                                                final net.minecraft.world.phys.Vec2 spawnAngle,
                                                final net.minecraft.network.Connection connection,
                                                final net.minecraft.server.network.CommonListenerCookie cookie) {
        final ServerPlayer player = takeLoginPlayer(server.getPlayerList(), connection, cookie.clientInformation());
        player.setServerLevel(spawnLevel);

        try (net.minecraft.util.ProblemReporter.ScopedCollector reporter =
                     new net.minecraft.util.ProblemReporter.ScopedCollector(player.problemPath(), logger)) {
            final java.util.Optional<net.minecraft.world.level.storage.ValueInput> input = server.getPlayerList()
                    .loadPlayerData(nameAndId)
                    .map(tag -> net.minecraft.world.level.storage.TagValueInput.create(reporter, server.registryAccess(), tag));
            input.ifPresent(player::load);
            player.snapTo(spawnPosition, spawnAngle.x, spawnAngle.y);
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            input.ifPresent(tag -> {
                player.loadAndSpawnEnderPearls(tag);
                player.loadAndSpawnParentVehicle(tag);
            });

            return player;
        }
    }

// ShifuEvents.placeLoginPlayer @1.21.6..1.21.8
    /**
     * handleConfigurationFinished の残りを、ログインの段で作った ServerPlayer で行う(vanilla は ServerPlayer を
     * ここで作って placeNewPlayer に渡す)。placeNewPlayer はここから呼び、vanilla のメソッドに呼び出しを増やさない。
     * 呼ばれるのは login-event = paper で持ち回るものがあるときだけ。
     */
    public static void placeLoginPlayer(final net.minecraft.server.players.PlayerList list,
                                        final net.minecraft.network.Connection connection,
                                        final net.minecraft.server.level.ClientInformation information,
                                        final net.minecraft.server.network.CommonListenerCookie cookie) {
        list.placeNewPlayer(connection, takeLoginPlayer(list, connection, information), cookie);
    }

// ShifuEvents.loginStage @1.21.3..1.21.5
    private static LoginStage loginStage(final com.mojang.authlib.GameProfile profile) {
        synchronized (LOGIN_STAGE) {
            for (final LoginStage stage : LOGIN_STAGE.values()) {
                if (stage.player != null && stage.player.getGameProfile() == profile) {
                    return stage;
                }
            }
        }

        return null;
    }

// ShifuEvents.entityChangeBlock @1.21.3..
    /** EntityChangeBlockEvent。vanilla が置いたあと。Paper は置く前に発火するが、形は同じ。 */
    public static boolean entityChangeBlock(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos,
                                            final org.bukkit.craftbukkit.block.CraftBlockState before, final int flags, final Entity entity) {
        if (before == null) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState placed = org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        final org.bukkit.event.entity.EntityChangeBlockEvent event = new org.bukkit.event.entity.EntityChangeBlockEvent(
                entity.getBukkitEntity(), placed.getBlock(), placed.getBlockData());
        final boolean allowed = event.callEvent();
        finishBlockChange(level, pos, before, placed, allowed, flags);

        return allowed;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ TNT

// ShifuEvents.primeCause @1.21.5..
    private static org.bukkit.event.block.TNTPrimeEvent.PrimeCause primeCause;
// ShifuEvents.primeEntity @1.21.5..
    private static Entity primeEntity;
// ShifuEvents.primeBlock @1.21.5..
    private static BlockPos primeBlock;
// ShifuEvents.primeChanger @1.21.5..
    private static Entity primeChanger;

// ShifuEvents.tntProjectile @1.21.5..
    /**
     * 燃えている飛び道具が TNT に当たったとき、次の {@code TntBlock.prime} で EntityChangeBlockEvent を出す相手を置く
     * (登録が無ければ置かない)。null を渡すと、置いた相手と理由を外す(onProjectileHit の終わり)。
     */
    public static void tntProjectile(final Entity projectile) {
        if (projectile == null) {
            primeChanger = null;
            primeCause = null;
            primeEntity = null;
            primeBlock = null;
            return;
        }

        primeChanger = BlockEvents.listeningEntityChangeBlock() ? projectile : null;
    }

// ShifuEvents.tntPrimeCause @1.21.5..
    /**
     * 次の {@code TntBlock.prime} の理由を置く。Paper は prime の署名に発火の Supplier を
     * 足して呼び出し側から渡しているが、Shifu は呼ぶ直前に置く。登録が無ければ何もしない。
     */
    public static void tntPrimeCause(final org.bukkit.event.block.TNTPrimeEvent.PrimeCause cause,
                                     final Entity entity, final BlockPos block) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return;
        }

        primeCause = cause;
        primeEntity = entity;
        primeBlock = block;
    }

// ShifuEvents.tntPrime @1.21.5..
    /**
     * TNTPrimeEvent。{@code TntBlock.prime} の中で、ゲームルールの判定を通ったあと、
     * {@code PrimedTnt} を作る前。Paper と同じ位置。
     *
     * @return 点火してよいか
     */
    public static boolean tntPrime(final net.minecraft.world.level.Level level, final BlockPos pos, final LivingEntity source) {
        // 燃えている飛び道具なら、Paper と同じく TNTPrimeEvent の前に EntityChangeBlockEvent(流体の古いブロックへ)
        final Entity changer = primeChanger;
        primeChanger = null;

        if (changer != null
                && !BlockEvents.entityChangeBlock(changer, pos, level.getBlockState(pos).getFluidState().createLegacyBlock())) {
            primeCause = null;
            primeEntity = null;
            primeBlock = null;
            return false;
        }

        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        org.bukkit.event.block.TNTPrimeEvent.PrimeCause cause = primeCause;
        Entity entity = primeEntity;
        final BlockPos block = primeBlock;
        primeCause = null;
        primeEntity = null;
        primeBlock = null;

        if (cause == null) {
            // 理由を置いていない呼び出し。点火した生き物がいればそれを主とみなす
            cause = source instanceof net.minecraft.world.entity.player.Player
                    ? org.bukkit.event.block.TNTPrimeEvent.PrimeCause.PLAYER
                    : org.bukkit.event.block.TNTPrimeEvent.PrimeCause.REDSTONE;
            entity = source;
        }

        return CraftEventFactory.callTNTPrimeEvent(level, pos, cause, entity, block);
    }

// ShifuEvents.tntPrime @1.21.3..1.21.4
    /**
     * TNTPrimeEvent。差し込みは {@code TntBlock.explode} を呼ぶ側ごとに置いてある。
     *
     * <p>1.21.4 の {@code explode} は真偽値を返さないので、その中で発火して取り消すと、
     * 呼び手の {@code removeBlock} / {@code setBlock(AIR)} が後から走って
     * TNT が何も残さずに消える。呼び手の側なら、点かなかったときと同じところへ抜けられる。
     *
     *
     * @param block 点けたブロック(ディスペンサー・火)。無ければ null
     * @return 点火してよいか
     */
    public static boolean tntPrime(final net.minecraft.world.level.Level level, final BlockPos pos,
                                   final org.bukkit.event.block.TNTPrimeEvent.PrimeCause cause,
                                   final Entity entity, final BlockPos block) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callTNTPrimeEvent(level, pos, cause, entity, block);
    }

// ShifuEvents.tntPrime @1.19.4..1.21.1
    /**
     * TNTPrimeEvent。差し込みは {@code TntBlock.explode} を呼ぶ側ごとに置いてある。
     *
     * <p>{@code explode} は真偽値を返さないので、その中で発火して取り消すと、
     * 呼び手の {@code removeBlock} / {@code setBlock(AIR)} が後から走って
     * TNT が何も残さずに消えた。呼び手の側なら、点かなかったときと同じところへ抜けられる。
     *
     * <p>主のブロック({@code getPrimingBlock})は渡さない。Paper はレッドストーンの
     * {@code sourcePos} を渡すが、onPlace と neighborChanged は差し込みのアンカーが
     * 同じ 2 行なので、片方だけ別の値にできない。
     *
     *
     * @return 点火してよいか
     */
    public static boolean tntPrime(final net.minecraft.world.level.Level level, final BlockPos pos,
                                   final org.bukkit.event.block.TNTPrimeEvent.PrimeCause cause,
                                   final Entity entity) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callTNTPrimeEvent(level, pos, cause, entity, null);
    }

// ShifuEvents.tntPrime @..1.18.2
    /**
     * TNTPrimeEvent。差し込みは {@code TntBlock.explode} を呼ぶ側ごとに置いてある。
     *
     * <p>1.18.2 の {@code explode} は真偽値を返さないので、その中で発火して取り消すと、
     * 呼び手の {@code removeBlock} / {@code setBlock(AIR)} が後から走って
     * TNT が何も残さずに消えた。呼び手の側なら、点かなかったときと同じところへ抜けられる。
     *
     * <p>1.18.2 のイベントは {@code com.destroystokyo.paper.event.block.TNTPrimeEvent}。
     * 理由は EXPLOSION / FIRE / ITEM / PROJECTILE / REDSTONE の 5 つで、
     * 主のブロック({@code getPrimingBlock})は無い。{@code playerWillDestroy} と
     * ディスペンサーに当たる理由が無いので、Paper と同じくそこでは出さない。
     *
     *
     * @return 点火してよいか
     */
    public static boolean tntPrime(final net.minecraft.world.level.Level level, final BlockPos pos,
                                   final com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason reason,
                                   final Entity entity) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.block.TNTPrimeEvent(CraftBlock.at(level, pos), reason,
                entity == null ? null : entity.getBukkitEntity()).callEvent();
    }

// ShifuEvents.tntPrime @1.19..1.19.3
    /**
     * TNTPrimeEvent。差し込みは {@code TntBlock.explode} を呼ぶ側ごとに置いてある。
     *
     * <p>1.19.3 の {@code explode} は真偽値を返さないので、その中で発火して取り消すと、
     * 呼び手の {@code removeBlock} / {@code setBlock(AIR)} が後から走って
     * TNT が何も残さずに消えた。呼び手の側なら、点かなかったときと同じところへ抜けられる。
     *
     * <p>1.19.3 のイベントは {@code com.destroystokyo.paper.event.block.TNTPrimeEvent}。
     * 理由は EXPLOSION / FIRE / ITEM / PROJECTILE / REDSTONE の 5 つで、
     * 主のブロック({@code getPrimingBlock})は無い。{@code playerWillDestroy} と
     * ディスペンサーに当たる理由が無いので、Paper と同じくそこでは出さない。
     *
     *
     * @return 点火してよいか
     */
    public static boolean tntPrime(final net.minecraft.world.level.Level level, final BlockPos pos,
                                   final com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason reason,
                                   final Entity entity) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.block.TNTPrimeEvent(CraftBlock.at(level, pos), reason,
                entity == null ? null : entity.getBukkitEntity()).callEvent();
    }

// ShifuEvents.tntPrimeByExplosion @1.21.11..
    /**
     * 爆発で誘爆するとき。vanilla は prime を通らず {@code wasExploded} で直に作る。
     *
     * <p>{@code wasExploded} は vanilla がその位置を壊したあとに呼ばれるので、
     * そこで取り消すと TNT は消えたままになる。出す位置は
     * {@code ServerExplosion.interactWithBlocks} の、その位置を壊す手前。
     *
     * <p>いまその位置に入っているのは
     * {@code patches/events/generated/net-minecraft-world-level-ServerExplosion.rules} で、
     * Paper の行をそのまま写しているので登録を見ていない(プラグイン 0 個でも
     * 壊れる位置ごとに {@code getBlockState} とゲームルールを引く)。
     * そこから呼び替えるための形にしてある。爆発で壊れる位置ごとに通るので、
     * 登録を見てからゲームルールとブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final ServerLevel level, final BlockPos pos, final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.TNT_EXPLODES)
                || !(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, source == null ? BlockPos.containing(explosion.center()) : null)) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.21.5..1.21.10
    /**
     * 爆発で誘爆するとき。vanilla は prime を通らず {@code wasExploded} で直に作る。
     *
     * <p>{@code wasExploded} は vanilla がその位置を壊したあとに呼ばれるので、
     * そこで取り消すと TNT は消えたままになる。出す位置は
     * {@code ServerExplosion.interactWithBlocks} の、その位置を壊す手前。
     *
     * <p>いまその位置に入っているのは
     * {@code patches/events/generated/net-minecraft-world-level-ServerExplosion.rules} で、
     * Paper の行をそのまま写しているので登録を見ていない(プラグイン 0 個でも
     * 壊れる位置ごとに {@code getBlockState} とゲームルールを引く)。
     * そこから呼び替えるための形にしてある。爆発で壊れる位置ごとに通るので、
     * 登録を見てからゲームルールとブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final ServerLevel level, final BlockPos pos, final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_TNT_EXPLODES)
                || !(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, source == null ? BlockPos.containing(explosion.center()) : null)) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeLegacy @1.21.3..1.21.4
    /**
     * Paper の古い TNTPrimeEvent({@code com.destroystokyo.paper.event.block})。1.21.4 の Paper は
     * Bukkit の TNTPrimeEvent のあとで同じ場所にもう 1 つ出す(1.21.5 で外れた)。
     *
     * @return 点火してよいか
     */
    public static boolean tntPrimeLegacy(final net.minecraft.world.level.Level level, final BlockPos pos,
                                         final com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason reason,
                                         final Entity entity) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.block.TNTPrimeEvent(org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                reason, entity == null ? null : entity.getBukkitEntity()).callEvent();
    }

// ShifuEvents.tntPrimeLegacy @1.21.3..1.21.4
    /** 誘爆の古い TNTPrimeEvent。{@code wasExploded} の頭。主は爆発の直の源。 */
    public static boolean tntPrimeLegacy(final net.minecraft.world.level.Level level, final BlockPos pos,
                                         final net.minecraft.world.level.Explosion explosion) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        return tntPrimeLegacy(level, pos, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION,
                explosion.getDirectSourceEntity());
    }

// ShifuEvents.tntPrimeByProjectile @1.21.3..1.21.4
    /**
     * 燃えている投射物が TNT に当たった。Paper と同じく EntityChangeBlockEvent(TNT を流体の
     * ブロックに変える)、TNTPrimeEvent、古い TNTPrimeEvent の順に出し、どれかが取り消されたら点けない。
     *
     * @return 点火してよいか
     */
    public static boolean tntPrimeByProjectile(final net.minecraft.world.level.Level level, final BlockPos pos,
                                               final net.minecraft.world.level.block.state.BlockState state,
                                               final net.minecraft.world.entity.projectile.Projectile projectile) {
        if (listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                && !CraftEventFactory.callEntityChangeBlockEvent(projectile, pos, state.getFluidState().createLegacyBlock())) {
            return false;
        }

        return tntPrime(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.PROJECTILE, projectile, null)
                && tntPrimeLegacy(level, pos, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.PROJECTILE, projectile);
    }

// ShifuEvents.tntPrimeByExplosion @1.21.3
    /**
     * 爆発で誘爆するとき。vanilla は prime を通らず {@code wasExploded} で直に作る。
     *
     * <p>{@code wasExploded} は vanilla がその位置を壊したあとに呼ばれるので、
     * そこで取り消すと TNT は消えたままになる。出す位置は
     * {@code ServerExplosion.interactWithBlocks} の、その位置を壊す手前。
     *
     * <p>いまその位置に入っているのは
     * {@code patches/events/generated/net-minecraft-world-level-ServerExplosion.rules} で、
     * Paper の行をそのまま写しているので登録を見ていない(プラグイン 0 個でも
     * 壊れる位置ごとに {@code getBlockState} とゲームルールを引く)。
     * そこから呼び替えるための形にしてある。爆発で壊れる位置ごとに通るので、
     * 登録を見てからブロックを見る(1.21.4 には TNT のゲームルールが無い)。
     *
     * <p>読んだ位置: paper-server
     * patches/sources/net/minecraft/world/level/ServerExplosion.java.patch:167-178
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final ServerLevel level, final BlockPos pos, final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, source == null ? BlockPos.containing(explosion.center()) : null)) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.21.4
    /**
     * 爆発で誘爆するとき。vanilla は prime を通らず {@code wasExploded} で直に作る。
     *
     * <p>{@code wasExploded} は vanilla がその位置を壊したあとに呼ばれるので、
     * そこで取り消すと TNT は消えたままになる。出す位置は
     * {@code ServerExplosion.interactWithBlocks} の、その位置を壊す手前。
     *
     * <p>いまその位置に入っているのは
     * {@code patches/events/generated/net-minecraft-world-level-ServerExplosion.rules} で、
     * Paper の行をそのまま写しているので登録を見ていない(プラグイン 0 個でも
     * 壊れる位置ごとに {@code getBlockState} とゲームルールを引く)。
     * そこから呼び替えるための形にしてある。爆発で壊れる位置ごとに通るので、
     * 登録を見てからブロックを見る(1.21.4 には TNT のゲームルールが無い)。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final ServerLevel level, final BlockPos pos, final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, source == null ? BlockPos.containing(explosion.center()) : null)) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.20.4..1.21.1
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる。差し込みは
     * {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, source == null ? BlockPos.containing(explosion.center()) : null)) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.20..1.20.1
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる。差し込みは
     * {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     * <p>読んだ位置: Paper-Server
     * src/main/java/net/minecraft/world/level/Explosion.java:723-733
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, null)) { // 1.20.2 の Explosion は中心を外へ出さない(1.19.4 と同じ)
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.20.2
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる。差し込みは
     * {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, null)) { // 1.20.2 の Explosion は中心を外へ出さない(1.19.4 と同じ)
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.19.4
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる。差し込みは
     * {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        // Paper は爆発の中心を主のブロックとして渡すが、1.19.4 の Explosion は
        // 中心も半径も private で、ここから読む手立てが無い
        final Entity source = explosion.getDirectSourceEntity();

        if (CraftEventFactory.callTNTPrimeEvent(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.EXPLOSION,
                source, null)) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.19.3
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる(Paper 1.19.3 はそこで出している)。
     * 差し込みは {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.getDirectSourceEntity();

        if (new com.destroystokyo.paper.event.block.TNTPrimeEvent(CraftBlock.at(level, pos),
                com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION,
                source == null ? null : source.getBukkitEntity()).callEvent()) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.19..1.19.2
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる(Paper 1.19.3 はそこで出している)。
     * 差し込みは {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.source; // 1.19.1 に getDirectSourceEntity は無い

        if (new com.destroystokyo.paper.event.block.TNTPrimeEvent(CraftBlock.at(level, pos),
                com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION,
                source == null ? null : source.getBukkitEntity()).callEvent()) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @1.17..1.18.2
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる(Paper 1.18.2 はそこで出している)。
     * 差し込みは {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.source;

        if (new com.destroystokyo.paper.event.block.TNTPrimeEvent(CraftBlock.at(level, pos),
                com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION,
                source == null ? null : source.getBukkitEntity()).callEvent()) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }

// ShifuEvents.tntPrimeByExplosion @..1.16.5
    /**
     * 誘爆。vanilla は {@code setBlock(AIR)} を済ませてから {@code wasExploded} を呼ぶので、
     * そこで取り消すと TNT は消えたままになる(Paper 1.18.2 はそこで出している)。
     * 差し込みは {@code Explosion.finalizeExplosion} の、その位置を壊す手前に置いてある。
     *
     * <p>爆発で壊れる位置ごとに通るので、登録を見てからブロックを見る。
     *
     *
     * @return その位置を vanilla のとおり壊してよいか
     */
    public static boolean tntPrimeByExplosion(final net.minecraft.world.level.Level level, final BlockPos pos,
                                              final net.minecraft.world.level.Explosion explosion) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);

        if (!(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        final Entity source = explosion.source;

        if (new com.destroystokyo.paper.event.block.TNTPrimeEvent(CraftBlock.at(level, pos),
                com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION,
                source == null ? null : source.getBukkitEntity()).callEvent()) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                3 /* UPDATE_ALL */);

        return false;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ ゲームモード・飛行・ベッド・食事

// ShifuEvents.gameModePlayer @1.16.5..
    private static ServerPlayer gameModePlayer;
// ShifuEvents.gameModeCause @1.16.5..
    private static org.bukkit.event.player.PlayerGameModeChangeEvent.Cause gameModeCause;

// ShifuEvents.gameModeCause @1.16.5..
    /** 次のゲームモード変更の理由を置く。CraftPlayer(PLUGIN)と /gamemode(COMMAND)から。 */
    public static void gameModeCause(final ServerPlayer player, final org.bukkit.event.player.PlayerGameModeChangeEvent.Cause cause) {
        if (!listening(org.bukkit.event.player.PlayerGameModeChangeEvent.getHandlerList())) {
            return;
        }

        gameModePlayer = player;
        gameModeCause = cause;
    }

// ShifuEvents.gameModeChange @1.16.5
    /**
     * PlayerGameModeChangeEvent。{@code changeGameModeForPlayer} の先頭、「同じモードなら何もしない」の
     * 判定の手前。同じモードなら発火せずに true(Paper は判定のあとで出すので、同じモードでは出ない)。
     * 判定の手前に置くのは、置かれた理由をどの経路でも消すため。判定のあとに置くと、同じモードへの
     * /gamemode や CraftPlayer.setGameMode で理由と ServerPlayer がフィールドに残った。
     *
     * <p>未対応: cancelMessage(Paper の /gamemode はこれを送るが、vanilla のコマンドは読まない)。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/server/level/ServerPlayerGameMode.java(changeGameModeForPlayer)
     *
     * @return 変えてよいか
     */
    public static boolean gameModeChange(final ServerPlayer player, final net.minecraft.world.level.GameType mode) {
        if (!listening(org.bukkit.event.player.PlayerGameModeChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerGameModeChangeEvent.Cause cause = gameModePlayer == player && gameModeCause != null
                ? gameModeCause
                : org.bukkit.event.player.PlayerGameModeChangeEvent.Cause.UNKNOWN;
        gameModePlayer = null;
        gameModeCause = null;

        if (mode == player.gameMode.getGameModeForPlayer()) {
            return true;
        }

        return new org.bukkit.event.player.PlayerGameModeChangeEvent(
                player.getBukkitEntity(), org.bukkit.GameMode.getByValue(mode.getId()), cause, null).callEvent();
    }

// ShifuEvents.gameModeChange @1.17..1.21.1
    /**
     * PlayerGameModeChangeEvent。{@code changeGameModeForPlayer} の先頭、「同じモードなら何もしない」の
     * 判定の手前。同じモードなら発火せずに true(Paper は判定のあとで出すので、同じモードでは出ない)。
     * 判定の手前に置くのは、置かれた理由をどの経路でも消すため。判定のあとに置くと、同じモードへの
     * /gamemode や CraftPlayer.setGameMode で理由と ServerPlayer がフィールドに残った。
     *
     * <p>未対応: cancelMessage(Paper の /gamemode はこれを送るが、vanilla のコマンドは読まない)。
     *
     *
     * @return 変えてよいか
     */
    public static boolean gameModeChange(final ServerPlayer player, final net.minecraft.world.level.GameType mode) {
        if (!listening(org.bukkit.event.player.PlayerGameModeChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerGameModeChangeEvent.Cause cause = gameModePlayer == player && gameModeCause != null
                ? gameModeCause
                : org.bukkit.event.player.PlayerGameModeChangeEvent.Cause.UNKNOWN;
        gameModePlayer = null;
        gameModeCause = null;

        if (mode == player.gameMode.getGameModeForPlayer()) {
            return true;
        }

        return new org.bukkit.event.player.PlayerGameModeChangeEvent(
                player.getBukkitEntity(), org.bukkit.GameMode.getByValue(mode.getId()), cause, null).callEvent();
    }

// ShifuEvents.gameModeChange @1.21.3..
    /**
     * PlayerGameModeChangeEvent。{@code changeGameModeForPlayer} の先頭、「同じモードなら何もしない」の
     * 判定の手前。同じモードなら発火せずに true(Paper は判定のあとで出すので、同じモードでは出ない)。
     * 判定の手前に置くのは、置かれた理由をどの経路でも消すため。
     *
     * <p>未対応: cancelMessage(Paper の /gamemode はこれを送るが、vanilla のコマンドは読まない)。
     *
     * @return 変えてよいか
     */
    public static boolean gameModeChange(final ServerPlayer player, final net.minecraft.world.level.GameType mode) {
        if (!listening(org.bukkit.event.player.PlayerGameModeChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerGameModeChangeEvent.Cause cause = gameModePlayer == player && gameModeCause != null
                ? gameModeCause
                : org.bukkit.event.player.PlayerGameModeChangeEvent.Cause.UNKNOWN;
        gameModePlayer = null;
        gameModeCause = null;

        if (mode == player.gameMode.getGameModeForPlayer()) {
            return true;
        }

        return new org.bukkit.event.player.PlayerGameModeChangeEvent(
                player.getBukkitEntity(), org.bukkit.GameMode.getByValue(mode.getId()), cause, null).callEvent();
    }

// ShifuEvents.gameModeChange @..1.16.4
    /**
     * PlayerGameModeChangeEvent。{@code changeGameModeForPlayer} の先頭、「同じモードなら何もしない」の
     * 判定の手前。同じモードなら発火せずに true(Paper は判定のあとで出すので、同じモードでは出ない)。
     * 判定の手前に置くのは、置かれた理由をどの経路でも消すため。判定のあとに置くと、同じモードへの
     * /gamemode や CraftPlayer.setGameMode で理由と ServerPlayer がフィールドに残った。
     *
     * <p>未対応: cancelMessage(Paper の /gamemode はこれを送るが、vanilla のコマンドは読まない)。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/server/level/ServerPlayerGameMode.java(changeGameModeForPlayer)
     *
     * @return 変えてよいか
     */
    public static boolean gameModeChange(final ServerPlayer player, final net.minecraft.world.level.GameType mode) {
        if (!listening(org.bukkit.event.player.PlayerGameModeChangeEvent.getHandlerList())) {
            return true;
        }

        if (mode == player.gameMode.getGameModeForPlayer()) {
            return true;
        }

        return new org.bukkit.event.player.PlayerGameModeChangeEvent(
                player.getBukkitEntity(), org.bukkit.GameMode.getByValue(mode.getId())).callEvent();
    }

// ShifuEvents.toggleFlight @1.21.3..
    /**
     * PlayerToggleFlightEvent。飛行の切り替えの packet で、vanilla が書き換える直前。
     * 飛べない・変わらないなら発火しない(Paper と同じ)。取り消されたらクライアントに能力を送り直す。
     *
     * @return vanilla の代入へ進んでよいか
     */
    public static boolean toggleFlight(final ServerPlayer player, final boolean flying) {
        if (!listening(org.bukkit.event.player.PlayerToggleFlightEvent.getHandlerList())) {
            return true;
        }

        if (!player.getAbilities().mayfly || player.getAbilities().flying == flying) {
            return true;
        }

        if (new org.bukkit.event.player.PlayerToggleFlightEvent(player.getBukkitEntity(), flying).callEvent()) {
            return true;
        }

        player.onUpdateAbilities();

        return false;
    }

// ShifuEvents.bedEnter @26.3..
    /**
     * PlayerBedEnterEvent。vanilla が寝られると判定して、寝る直前。
     *
     * <p>Paper は寝られない理由(遠い・塞がれている・怪物)のときも発火して、プラグインが
     * {@code setUseBed(ALLOW)} で寝かせられる。Shifu は vanilla が通した場合だけ発火する。
     *
     * <p>寝てよい({@code Either.right})を渡すので、Paper が left を返すのは DENY のときの
     * {@code OTHER_PROBLEM} だけ。呼ぶ側はその値を自分で作って返す(受け取る Either を局所変数に
     * 置くと、公式の {@code startSleepInBed} にもある Either の候補が増える)。
     *
     *
     * @return 寝てよいか。false なら呼ぶ側は {@code OTHER_PROBLEM} を返す
     */
    public static boolean bedEnter(final ServerPlayer player, final BlockPos pos,
                                   final net.minecraft.world.attribute.BedRule rule) {
        if (!listening(org.bukkit.event.player.PlayerBedEnterEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callPlayerBedEnterEvent(player, pos, rule,
                com.mojang.datafixers.util.Either.right(net.minecraft.util.Unit.INSTANCE)).left().isEmpty();
    }



// ShifuEvents.bedEnter @..1.18.2
    /**
     * PlayerBedEnterEvent。vanilla が寝られると判定して、寝る直前。
     *
     * <p>Paper は寝られない理由(遠い・塞がれている・怪物)のときも発火して、プラグインが
     * {@code setUseBed(ALLOW)} で寝かせられる。Shifu は vanilla が通した場合だけ発火する。
     *
     * <p>寝てよい({@code Either.right})を渡すので、Paper が left を返すのは DENY のときの
     * {@code OTHER_PROBLEM} だけ。呼ぶ側はその値を自分で作って返す(受け取る Either を局所変数に
     * 置くと、公式の {@code startSleepInBed} にもある Either の候補が増える)。
     *
     * <p>読んだ位置: Paper-Server/src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:255
     *
     * @return 寝てよいか。false なら呼ぶ側は {@code OTHER_PROBLEM} を返す
     */
    public static boolean bedEnter(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.player.PlayerBedEnterEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callPlayerBedEnterEvent(player, pos,
                com.mojang.datafixers.util.Either.right(net.minecraft.util.Unit.INSTANCE)).left().isEmpty();
    }



// ShifuEvents.bedEnter @1.19..1.19.4
    /**
     * PlayerBedEnterEvent。vanilla が寝られると判定して、寝る直前。
     *
     * <p>Paper は寝られない理由(遠い・塞がれている・怪物)のときも発火して、プラグインが
     * {@code setUseBed(ALLOW)} で寝かせられる。Shifu は vanilla が通した場合だけ発火する。
     *
     * <p>寝てよい({@code Either.right})を渡すので、Paper が left を返すのは DENY のときの
     * {@code OTHER_PROBLEM} だけ。呼ぶ側はその値を自分で作って返す(受け取る Either を局所変数に
     * 置くと、公式の {@code startSleepInBed} にもある Either の候補が増える)。
     *
     * <p>読んだ位置: Paper-Server/src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:259
     *
     * @return 寝てよいか。false なら呼ぶ側は {@code OTHER_PROBLEM} を返す
     */
    public static boolean bedEnter(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.player.PlayerBedEnterEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callPlayerBedEnterEvent(player, pos,
                com.mojang.datafixers.util.Either.right(net.minecraft.util.Unit.INSTANCE)).left().isEmpty();
    }



// ShifuEvents.bedEnter @1.20..1.21.1
    /**
     * PlayerBedEnterEvent。vanilla が寝られると判定して、寝る直前。
     *
     * <p>Paper は寝られない理由(遠い・塞がれている・怪物)のときも発火して、プラグインが
     * {@code setUseBed(ALLOW)} で寝かせられる。Shifu は vanilla が通した場合だけ発火する。
     *
     * <p>寝てよい({@code Either.right})を渡すので、Paper が left を返すのは DENY のときの
     * {@code OTHER_PROBLEM} だけ。呼ぶ側はその値を自分で作って返す(受け取る Either を局所変数に
     * 置くと、公式の {@code startSleepInBed} にもある Either の候補が増える)。
     *
     * <p>読んだ位置: Paper-Server/src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:292
     *
     * @return 寝てよいか。false なら呼ぶ側は {@code OTHER_PROBLEM} を返す
     */
    public static boolean bedEnter(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.player.PlayerBedEnterEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callPlayerBedEnterEvent(player, pos,
                com.mojang.datafixers.util.Either.right(net.minecraft.util.Unit.INSTANCE)).left().isEmpty();
    }

// ShifuEvents.bedEnter @1.21.3
    /**
     * PlayerBedEnterEvent。vanilla が寝られると判定して、寝る直前。
     *
     * <p>Paper は寝られない理由(遠い・塞がれている・怪物)のときも発火して、プラグインが
     * {@code setUseBed(ALLOW)} で寝かせられる。Shifu は vanilla が通した場合だけ発火する。
     *
     * <p>寝てよい({@code Either.right})を渡すので、Paper が left を返すのは DENY のときの
     * {@code OTHER_PROBLEM} だけ。呼ぶ側はその値を自分で作って返す(受け取る Either を局所変数に
     * 置くと、公式の {@code startSleepInBed} にもある Either の候補が増える)。
     *
     * <p>読んだ位置: paper-server/src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:376
     *
     * @return 寝てよいか。false なら呼ぶ側は {@code OTHER_PROBLEM} を返す
     */
    public static boolean bedEnter(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.player.PlayerBedEnterEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callPlayerBedEnterEvent(player, pos,
                com.mojang.datafixers.util.Either.right(net.minecraft.util.Unit.INSTANCE)).left().isEmpty();
    }

// ShifuEvents.bedEnter @1.21.4..26.2
    /**
     * PlayerBedEnterEvent。vanilla が寝られると判定して、寝る直前。
     *
     * <p>Paper は寝られない理由(遠い・塞がれている・怪物)のときも発火して、プラグインが
     * {@code setUseBed(ALLOW)} で寝かせられる。Shifu は vanilla が通した場合だけ発火する。
     *
     * <p>寝てよい({@code Either.right})を渡すので、Paper が left を返すのは DENY のときの
     * {@code OTHER_PROBLEM} だけ。呼ぶ側はその値を自分で作って返す(受け取る Either を局所変数に
     * 置くと、公式の {@code startSleepInBed} にもある Either の候補が増える)。
     *
     *
     * @return 寝てよいか。false なら呼ぶ側は {@code OTHER_PROBLEM} を返す
     */
    public static boolean bedEnter(final ServerPlayer player, final BlockPos pos) {
        if (!listening(org.bukkit.event.player.PlayerBedEnterEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callPlayerBedEnterEvent(player, pos,
                com.mojang.datafixers.util.Either.right(net.minecraft.util.Unit.INSTANCE)).left().isEmpty();
    }

// ShifuEvents.itemConsume @1.21.3..
    /**
     * PlayerItemConsumeEvent。食べ終える直前。
     *
     * <p>未対応: {@code setItem} での差し替え(Paper は差し替えた物を消費するが、
     * それは vanilla の行の書き換えになる)。取り消しは効く。
     *
     * @return 消費してよいか
     */
    public static boolean itemConsume(final LivingEntity entity, final net.minecraft.world.InteractionHand hand) {
        if (!(entity instanceof ServerPlayer player)
                || !listening(org.bukkit.event.player.PlayerItemConsumeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerItemConsumeEvent event = new org.bukkit.event.player.PlayerItemConsumeEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(player.getUseItem()),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand));

        if (event.callEvent()) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();
        player.getBukkitEntity().updateScaledHealth();
        player.stopUsingItem();

        return false;
    }
// @..1.21.11

// @1.21.3..1.21.11
    // ------------------------------------------------------------ 構造物
// @end

// ShifuEvents.apiStructures @1.21.11
    /**
     * StructuresLocateEvent に渡す構造物の並び。
     *
     */
    public static List<org.bukkit.generator.structure.Structure> apiStructures(
            final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures) {
        final List<org.bukkit.generator.structure.Structure> api = new ArrayList<>(structures.size());

        for (final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure> holder : structures) {
            api.add(org.bukkit.craftbukkit.generator.structure.CraftStructure.minecraftHolderToBukkit(holder));
        }

        return api;
    }

// ShifuEvents.apiStructures @1.21.3
    /**
     * StructuresLocateEvent に渡す構造物の並び。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/level/chunk/ChunkGenerator.java.patch(StructuresLocateEvent)
     */
    public static List<org.bukkit.generator.structure.Structure> apiStructures(
            final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures) {
        final List<org.bukkit.generator.structure.Structure> api = new ArrayList<>(structures.size());

        for (final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure> holder : structures) {
            api.add(org.bukkit.craftbukkit.generator.structure.CraftStructure.minecraftToBukkit(holder.value()));
        }

        return api;
    }

// ShifuEvents.apiStructures @1.21.4..1.21.10
    /**
     * StructuresLocateEvent に渡す構造物の並び。
     *
     */
    public static List<org.bukkit.generator.structure.Structure> apiStructures(
            final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures) {
        final List<org.bukkit.generator.structure.Structure> api = new ArrayList<>(structures.size());

        for (final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure> holder : structures) {
            api.add(org.bukkit.craftbukkit.generator.structure.CraftStructure.minecraftToBukkit(holder.value()));
        }

        return api;
    }

// ShifuEvents.nmsStructures @1.21.11
    /** StructuresLocateEvent でプラグインが決めた並びを、探す側の HolderSet に戻す。 */
    public static net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> nmsStructures(
            final List<org.bukkit.generator.structure.Structure> structures) {
        final List<net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> holders = new ArrayList<>(structures.size());

        for (final org.bukkit.generator.structure.Structure structure : structures) {
            holders.add(org.bukkit.craftbukkit.generator.structure.CraftStructure.bukkitToMinecraftHolder(structure));
        }

        return net.minecraft.core.HolderSet.direct(holders);
    }

// ShifuEvents.nmsStructures @1.21.3..1.21.10
    /**
     * StructuresLocateEvent でプラグインが決めた並びを、探す側の HolderSet に戻す。
     * 1.21.10 の CraftStructure は Holder を返すメソッドを持たないので、Paper 1.21.10 と同じく登録表で包む。
     */
    public static net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> nmsStructures(
            final ServerLevel level, final List<org.bukkit.generator.structure.Structure> structures) {
        final List<net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> holders = new ArrayList<>(structures.size());

        for (final org.bukkit.generator.structure.Structure structure : structures) {
            holders.add(nmsStructure(level, structure));
        }

        return net.minecraft.core.HolderSet.direct(holders);
    }

// ShifuEvents.nmsStructure @1.21.3..1.21.10
    /** StructuresLocateEvent の結果の構造物を Holder にする。 */
    public static net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure> nmsStructure(
            final ServerLevel level, final org.bukkit.generator.structure.Structure structure) {
        return level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .wrapAsHolder(org.bukkit.craftbukkit.generator.structure.CraftStructure.bukkitToMinecraft(structure));
    }
// @..1.21.1

    // ------------------------------------------------------------ 爆発
// @end

// ShifuEvents.explode @1.21..1.21.1
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        // Paper が Explosion のコンストラクタで決めている既定の yield と同じ式
        float yield = explosion.getBlockInteraction() == net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY
                ? 1.0F / explosion.radius()
                : 1.0F;
        yield = Float.isFinite(yield) ? yield : 0.0F;

        final org.bukkit.Location location = CraftLocation.toBukkit(center, level.getWorld());
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, yield,
                    org.bukkit.craftbukkit.CraftExplosionResult.toBukkit(explosion.getBlockInteraction())); // 1.21 から爆発の結果も渡す
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            final org.bukkit.block.Block block = location.getBlock();
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    block, block.getState(), blockList, yield,
                    org.bukkit.craftbukkit.CraftExplosionResult.toBukkit(explosion.getBlockInteraction()));
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @1.20.6
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        // Paper が Explosion のコンストラクタで決めている既定の yield と同じ式
        float yield = explosion.getBlockInteraction() == net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY
                ? 1.0F / explosion.radius()
                : 1.0F;
        yield = Float.isFinite(yield) ? yield : 0.0F;

        final org.bukkit.Location location = CraftLocation.toBukkit(center, level.getWorld());
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, yield);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            final org.bukkit.block.Block block = location.getBlock();
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    block, block.getState(), blockList, yield);
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @1.20.4..1.20.5
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        // Paper が Explosion のコンストラクタで決めている既定の yield と同じ式
        float yield = explosion.getBlockInteraction() == net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY
                ? 1.0F / explosion.radius()
                : 1.0F;
        yield = Float.isFinite(yield) ? yield : 0.0F;

        final org.bukkit.Location location = CraftLocation.toBukkit(center, level.getWorld());
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, yield);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            final org.bukkit.block.Block block = location.getBlock();
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    block, blockList, yield, block.getState());
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @1.20..1.20.2
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks, final float yield) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        // 1.20.2 の Explosion は半径も壊し方も private なので、Paper と同じ式を呼ぶ側で出して渡す(1.19.4 と同じ)
        final float amount = Float.isFinite(yield) ? yield : 0.0F;

        final org.bukkit.Location location = CraftLocation.toBukkit(center, level.getWorld());
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            final org.bukkit.block.Block block = location.getBlock();
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    block, blockList, amount, block.getState());
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @1.19.4
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     *
     * @param yield 落ちる確率。1.19.4 の {@code Explosion} は半径も壊し方も private で
     *              読む手立てが無いので、Paper と同じ式を呼ぶ側で出して渡す
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks, final float yield) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        final float amount = Float.isFinite(yield) ? yield : 0.0F;
        final org.bukkit.Location location = CraftLocation.toBukkit(center, level.getWorld());
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    location.getBlock(), blockList, amount, explosion.getDamageSource().explodedBlockState);
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @1.19.3
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     *
     * @param yield 落ちる確率。1.19.4 の {@code Explosion} は半径も壊し方も private で
     *              読む手立てが無いので、Paper と同じ式を呼ぶ側で出して渡す
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks, final float yield) {
        final Entity source = explosion.getDirectSourceEntity();
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        final float amount = Float.isFinite(yield) ? yield : 0.0F;
        final org.bukkit.Location location = new org.bukkit.Location(level.getWorld(), center.x, center.y, center.z);
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    location.getBlock(), blockList, amount, explosion.getDamageSource().explodedBlockState);
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @1.19..1.19.2
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     *
     * @param yield 落ちる確率。1.19.4 の {@code Explosion} は半径も壊し方も private で
     *              読む手立てが無いので、Paper と同じ式を呼ぶ側で出して渡す
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks, final float yield) {
        final Entity source = explosion.source; // 1.19.1 に getDirectSourceEntity は無い
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        final float amount = Float.isFinite(yield) ? yield : 0.0F;
        final org.bukkit.Location location = new org.bukkit.Location(level.getWorld(), center.x, center.y, center.z);
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            // 1.19.1 の BlockExplodeEvent は壊した元のブロックの状態を取らない
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    location.getBlock(), blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @1.14.4..1.18.2
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     *
     * @param yield 落ちる確率。1.18.2 の {@code BlockInteraction} は NONE / BREAK / DESTROY で、
     *              DESTROY のときだけ {@code 1.0F / radius}。式は呼ぶ側で出して渡す
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks, final float yield) {
        final Entity source = explosion.source;
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isAir()) {
                blockList.add(block);
            }
        }

        final float amount = Float.isFinite(yield) ? yield : 0.0F;
        final org.bukkit.Location location = new org.bukkit.Location(level.getWorld(), center.x, center.y, center.z);
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            // 1.18.2 の BlockExplodeEvent は壊した元のブロックの状態を取らない
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    location.getBlock(), blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

// ShifuEvents.explode @..1.14.3
    /**
     * 爆発。{@code Explosion.finalizeExplosion} で、壊す位置の並びが
     * 並べ替えられた直後。Paper と同じ位置。
     *
     * <p>{@code source} があれば {@code EntityExplodeEvent}、無ければ
     * {@code BlockExplodeEvent}。プラグインが直した位置の並びを
     * {@code targetBlocks} に書き戻す。
     *
     * <p><b>未対応:</b> {@code setYield}。落ちる確率は vanilla の戦利品表
     * ({@code explosion_decay})が爆発の半径から読むので、渡す先が無い。
     * Paper は {@code BlockBehaviour.onExplosionHit} を書き換えて通している。
     *
     *
     * @param yield 落ちる確率。1.18.2 の {@code BlockInteraction} は NONE / BREAK / DESTROY で、
     *              DESTROY のときだけ {@code 1.0F / radius}。式は呼ぶ側で出して渡す
     * @return 壊してよいか。取り消されたら false
     */
    public static boolean explode(final net.minecraft.world.level.Explosion explosion,
                                  final net.minecraft.world.level.Level level, final Vec3 center,
                                  final List<BlockPos> targetBlocks, final float yield) {
        final Entity source = explosion.source;
        final HandlerList handlers = source != null
                ? org.bukkit.event.entity.EntityExplodeEvent.getHandlerList()
                : org.bukkit.event.block.BlockExplodeEvent.getHandlerList();

        if (!listening(handlers)) {
            return true;
        }

        final List<org.bukkit.block.Block> blockList = new ArrayList<>();

        for (int i = targetBlocks.size() - 1; i >= 0; i--) {
            final org.bukkit.block.Block block = CraftBlock.at(level, targetBlocks.get(i));

            if (!block.getType().isEmpty()) { // 1.14.3 の Bukkit に Material.isAir は無い
                blockList.add(block);
            }
        }

        final float amount = Float.isFinite(yield) ? yield : 0.0F;
        final org.bukkit.Location location = new org.bukkit.Location(level.getWorld(), center.x, center.y, center.z);
        final boolean allowed;
        final List<org.bukkit.block.Block> result;

        if (source != null) {
            final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(
                    source.getBukkitEntity(), location, blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        } else {
            // 1.18.2 の BlockExplodeEvent は壊した元のブロックの状態を取らない
            final org.bukkit.event.block.BlockExplodeEvent event = new org.bukkit.event.block.BlockExplodeEvent(
                    location.getBlock(), blockList, amount);
            allowed = event.callEvent();
            result = event.blockList();
        }

        targetBlocks.clear();

        for (final org.bukkit.block.Block block : result) {
            targetBlocks.add(((CraftBlock) block).getPosition());
        }

        return allowed;
    }

    // ------------------------------------------------------------ コンソール

// ShifuEvents.serverCommand @1.21.3..26.3
    /**
     * ServerCommandEvent。コンソールの入力を実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文をここで実行して false を返す。
     * 差し替えた入力を呼ぶ側の局所変数に入れると、公式に無い局所変数
     * (MixinExtras の {@code @Local} の候補が増える)か代入が増える。
     *
     * @return vanilla の行で実行するか。取り消されたとき、差し替えた文をここで実行したときは false
     */
    public static boolean serverCommand(final net.minecraft.server.MinecraftServer server,
                                        final net.minecraft.server.ConsoleInput input) {
        if (!listening(org.bukkit.event.server.ServerCommandEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.server.ServerCommandEvent event = new org.bukkit.event.server.ServerCommandEvent(server.console, input.msg);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getCommand().equals(input.msg)) {
            return true;
        }

        server.getCommands().performPrefixedCommand(input.source, event.getCommand());

        return false;
    }

// ShifuEvents.serverCommand @26.4.1..
    /**
     * ServerCommandEvent。コンソールの入力を実行する直前。
     *
     * <p>文が差し替えられたら、差し替えた文をここで実行して false を返す。
     * 差し替えた入力を呼ぶ側の局所変数に入れると、公式に無い局所変数
     * (MixinExtras の {@code @Local} の候補が増える)か代入が増える。
     *
     * @return vanilla の行で実行するか。取り消されたとき、差し替えた文をここで実行したときは false
     */
    public static boolean serverCommand(final net.minecraft.server.MinecraftServer server,
                                        final String input) {
        if (!listening(org.bukkit.event.server.ServerCommandEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.server.ServerCommandEvent event = new org.bukkit.event.server.ServerCommandEvent(server.console, input);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getCommand().equals(input)) {
            return true;
        }

        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), event.getCommand());

        return false;
    }

// ShifuEvents.serverTickEnd @1.21.3
    /**
     * ServerTickEndEvent。{@code tickServer} の集計の直前。
     * 終わりの時刻をここで取る。呼ぶ側で局所変数に置くと、公式の {@code tickServer} にも
     * long があるので MixinExtras の {@code @Local long} の候補が増える。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/MinecraftServer.java.patch:1001
     */
    public static void serverTickEnd(final int tickCount, final long tickStart, final long nextTickTimeNanos) {
        final long endTime = System.nanoTime();
        new com.destroystokyo.paper.event.server.ServerTickEndEvent(
                tickCount, (double) (endTime - tickStart) / 1000000D, nextTickTimeNanos - endTime).callEvent();
    }

// ShifuEvents.serverTickEnd @1.21.4..
    /**
     * ServerTickEndEvent。{@code tickServer} の集計の直前。
     * 終わりの時刻をここで取る。呼ぶ側で局所変数に置くと、公式の {@code tickServer} にも
     * long があるので MixinExtras の {@code @Local long} の候補が増える。
     *
     */
    public static void serverTickEnd(final int tickCount, final long tickStart, final long nextTickTimeNanos) {
        final long endTime = System.nanoTime();
        new com.destroystokyo.paper.event.server.ServerTickEndEvent(
                tickCount, (double) (endTime - tickStart) / 1000000D, nextTickTimeNanos - endTime).callEvent();
    }

// ShifuEvents.weatherCause @1.21.3..
    /** 次の WeatherData.setRaining / setThundering の理由。置かれていなければ UNKNOWN。 */
    private static org.bukkit.event.weather.WeatherChangeEvent.Cause weatherCause;
// ShifuEvents.thunderCause @1.21.3..
    private static org.bukkit.event.weather.ThunderChangeEvent.Cause thunderCause;

// ShifuEvents.weatherCauses @1.21.3..
    /** 雨と雷の理由を置く(呼ぶ側で、setRaining / setThundering の直前に)。 */
    public static void weatherCauses(final org.bukkit.event.weather.WeatherChangeEvent.Cause rain,
                                     final org.bukkit.event.weather.ThunderChangeEvent.Cause thunder) {
        weatherCause = rain;
        thunderCause = thunder;
    }

// ShifuEvents.weatherCause @1.21.3..
    /** 雨の理由だけを置く(hand の setRaining(雨, 理由) から)。 */
    public static void weatherCause(final org.bukkit.event.weather.WeatherChangeEvent.Cause rain) {
        weatherCause = rain;
    }

// ShifuEvents.thunderCause @1.21.3..
    /** 雷の理由だけを置く(hand の setThundering(雷, 理由) から)。 */
    public static void thunderCause(final org.bukkit.event.weather.ThunderChangeEvent.Cause thunder) {
        thunderCause = thunder;
    }

// ShifuEvents.weatherChange @26.1.1..
    /**
     * WeatherChangeEvent。雨の状態が変わる直前。イベントの世界は、その天気を持つ世界(WeatherData のフィールド level)。
     * createWorld で作った世界は自分の天気を持ち、hand の WeatherData.setLevel でその世界が入る(Paper と同じ)。
     * サーバーの天気は level が null で、vanilla と同じく全部の世界で共有するので、イベントの世界はオーバーワールド。
     *
     *
     * @return 変えてよいか
     */
    public static boolean weatherChange(final ServerLevel level, final boolean current, final boolean raining) {
        final org.bukkit.event.weather.WeatherChangeEvent.Cause cause = weatherCause == null
                ? org.bukkit.event.weather.WeatherChangeEvent.Cause.UNKNOWN : weatherCause;
        weatherCause = null;

        if (current == raining || !listening(org.bukkit.event.weather.WeatherChangeEvent.getHandlerList())) {
            return true;
        }

        final ServerLevel world = weatherLevel(level);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.WeatherChangeEvent(world.getWorld(), raining, cause).callEvent();
    }

// ShifuEvents.weatherChange @1.21.3..1.21.8
    /**
     * WeatherChangeEvent。雨の状態が変わる直前。vanilla は天気を全部の世界で共有するので、
     * イベントの世界はオーバーワールド(Paper 26.3 は世界ごとに分けている)。
     * per-world({@link ShifuBootstrap#perWorldData})のときは、ネザーとエンドも自分の世界データ(天気)を持つので、
     * 天気を変える世界データを使う世界({@code world})にする。Paper も世界データの名前の世界で出す。
     *
     *
     * @param world 天気を変える世界データを使う世界(hand の {@code PrimaryLevelData.shifuWorld})。vanilla のときは読まない
     * @return 変えてよいか
     */
    public static boolean weatherChange(final ServerLevel world, final boolean current, final boolean raining) {
        final org.bukkit.event.weather.WeatherChangeEvent.Cause cause = weatherCause == null
                ? org.bukkit.event.weather.WeatherChangeEvent.Cause.UNKNOWN : weatherCause;
        weatherCause = null;

        if (current == raining || !listening(org.bukkit.event.weather.WeatherChangeEvent.getHandlerList())) {
            return true;
        }

        if (ShifuBootstrap.perWorldData && world != null) {
            return new org.bukkit.event.weather.WeatherChangeEvent(world.getWorld(), raining, cause).callEvent();
        }

        final net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
        final ServerLevel overworld = server == null ? null : server.overworld();

        if (overworld == null) {
            return true;
        }

        return new org.bukkit.event.weather.WeatherChangeEvent(overworld.getWorld(), raining, cause).callEvent();
    }

// ShifuEvents.weatherChange @1.21.9..1.21.11
    /**
     * WeatherChangeEvent。雨の状態が変わる直前。vanilla は天気を全部の世界で共有するので、
     * イベントの世界はオーバーワールド(Paper 26.3 は世界ごとに分けている)。
     * per-world({@link ShifuBootstrap#perWorldData})のときは、ネザーとエンドも自分の世界データ(天気)を持つので、
     * 天気を変える世界データを使う世界({@code world})にする。Paper も世界データごとの世界で出す。
     *
     *
     * @param world 天気を変える世界データを使う世界(hand の {@code PrimaryLevelData.shifuWorld})。vanilla のときは読まない
     * @return 変えてよいか
     */
    public static boolean weatherChange(final ServerLevel world, final boolean current, final boolean raining) {
        final org.bukkit.event.weather.WeatherChangeEvent.Cause cause = weatherCause == null
                ? org.bukkit.event.weather.WeatherChangeEvent.Cause.UNKNOWN : weatherCause;
        weatherCause = null;

        if (current == raining || !listening(org.bukkit.event.weather.WeatherChangeEvent.getHandlerList())) {
            return true;
        }

        if (ShifuBootstrap.perWorldData && world != null) {
            return new org.bukkit.event.weather.WeatherChangeEvent(world.getWorld(), raining, cause).callEvent();
        }

        final net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
        final ServerLevel overworld = server == null ? null : server.overworld();

        if (overworld == null) {
            return true;
        }

        return new org.bukkit.event.weather.WeatherChangeEvent(overworld.getWorld(), raining, cause).callEvent();
    }

// ShifuEvents.thunderChange @26.1.1..
    /**
     * ThunderChangeEvent。雷の状態が変わる直前。世界は {@link #weatherChange} と同じ決め方。
     *
     * @return 変えてよいか
     */
    public static boolean thunderChange(final ServerLevel level, final boolean current, final boolean thundering) {
        final org.bukkit.event.weather.ThunderChangeEvent.Cause cause = thunderCause == null
                ? org.bukkit.event.weather.ThunderChangeEvent.Cause.UNKNOWN : thunderCause;
        thunderCause = null;

        if (current == thundering || !listening(org.bukkit.event.weather.ThunderChangeEvent.getHandlerList())) {
            return true;
        }

        final ServerLevel world = weatherLevel(level);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.ThunderChangeEvent(world.getWorld(), thundering, cause).callEvent();
    }

// ShifuEvents.thunderChange @1.21.3..1.21.11
    /**
     * ThunderChangeEvent。雷の状態が変わる直前。世界は {@link #weatherChange} と同じくオーバーワールドで、per-world のときは {@code world}。
     *
     *
     * @return 変えてよいか
     */
    public static boolean thunderChange(final ServerLevel world, final boolean current, final boolean thundering) {
        final org.bukkit.event.weather.ThunderChangeEvent.Cause cause = thunderCause == null
                ? org.bukkit.event.weather.ThunderChangeEvent.Cause.UNKNOWN : thunderCause;
        thunderCause = null;

        if (current == thundering || !listening(org.bukkit.event.weather.ThunderChangeEvent.getHandlerList())) {
            return true;
        }

        if (ShifuBootstrap.perWorldData && world != null) {
            return new org.bukkit.event.weather.ThunderChangeEvent(world.getWorld(), thundering, cause).callEvent();
        }

        final net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
        final ServerLevel overworld = server == null ? null : server.overworld();

        if (overworld == null) {
            return true;
        }

        return new org.bukkit.event.weather.ThunderChangeEvent(overworld.getWorld(), thundering, cause).callEvent();
    }

// ShifuEvents.weatherLevel @26.1.1..
    /** 天気のイベントの世界。天気を持つ世界が無ければ(サーバーの天気)オーバーワールド。起動の途中でオーバーワールドがまだ無ければ null。 */
    private static ServerLevel weatherLevel(final ServerLevel level) {
        if (level != null) {
            return level;
        }

        final net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
        return server == null ? null : server.overworld();
    }

// ShifuEvents.playerPostRespawn @1.21.9..
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドとリスポーンアンカーの判定は {@link #playerRespawn} と同じ。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player,
                                         final TeleportTransition respawn, final boolean keepAllPlayerData) {
        final ServerLevel from = before.level();
        final ServerLevel level = player.level();

        if (from != level && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!respawn.missingRespawnBlock()) {
            final ServerPlayer.RespawnConfig config = before.getRespawnConfig();
            final ServerLevel spawnLevel = config == null
                    ? null
                    : level.getServer().getLevel(config.respawnData().dimension());

            if (spawnLevel != null) {
                final net.minecraft.world.level.block.Block block =
                        spawnLevel.getBlockState(config.respawnData().pos()).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(
                player.getBukkitEntity(),
                CraftLocation.toBukkit(respawn.position(), level, respawn.yRot(), respawn.xRot()),
                bed,
                anchor,
                respawn.missingRespawnBlock(),
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH).callEvent();
    }

// ShifuEvents.playerPostRespawn @1.21.6..1.21.8
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドとリスポーンアンカーの判定は {@link #playerRespawn} と同じ。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player,
                                         final TeleportTransition respawn, final boolean keepAllPlayerData) {
        final ServerLevel from = before.level();
        final ServerLevel level = player.level();

        if (from != level && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!respawn.missingRespawnBlock()) {
            final ServerPlayer.RespawnConfig config = before.getRespawnConfig();
            final ServerLevel spawnLevel = config == null
                    ? null
                    : level.getServer().getLevel(config.dimension());

            if (spawnLevel != null) {
                final net.minecraft.world.level.block.Block block =
                        spawnLevel.getBlockState(config.pos()).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(
                player.getBukkitEntity(),
                CraftLocation.toBukkit(respawn.position(), level.getWorld(), respawn.yRot(), respawn.xRot()),
                bed,
                anchor,
                respawn.missingRespawnBlock(),
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH).callEvent();
    }

// ShifuEvents.playerPostRespawn @1.21.5
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドとリスポーンアンカーの判定は {@link #playerRespawn} と同じ。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player,
                                         final TeleportTransition respawn, final boolean keepAllPlayerData) {
        final ServerLevel from = before.serverLevel();
        final ServerLevel level = player.serverLevel();

        if (from != level && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!respawn.missingRespawnBlock()) {
            final ServerPlayer.RespawnConfig config = before.getRespawnConfig();
            final ServerLevel spawnLevel = config == null
                    ? null
                    : level.getServer().getLevel(config.dimension());

            if (spawnLevel != null) {
                final net.minecraft.world.level.block.Block block =
                        spawnLevel.getBlockState(config.pos()).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(
                player.getBukkitEntity(),
                CraftLocation.toBukkit(respawn.position(), level.getWorld(), respawn.yRot(), respawn.xRot()),
                bed,
                anchor,
                respawn.missingRespawnBlock(),
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH).callEvent();
    }

// ShifuEvents.playerPostRespawn @1.21.3..1.21.4
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドとリスポーンアンカーの判定は {@link #playerRespawn} と同じ。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player,
                                         final TeleportTransition respawn, final boolean keepAllPlayerData) {
        final ServerLevel from = before.serverLevel();
        final ServerLevel level = player.serverLevel();

        if (from != level && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        boolean bed = false;

        if (!respawn.missingRespawnBlock()) {
            final BlockPos spawnPos = before.getRespawnPosition();
            final ServerLevel spawnLevel = level.getServer().getLevel(before.getRespawnDimension());

            if (spawnPos != null && spawnLevel != null) {
                bed = spawnLevel.getBlockState(spawnPos).is(net.minecraft.tags.BlockTags.BEDS);
            }
        }

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(
                player.getBukkitEntity(),
                CraftLocation.toBukkit(respawn.position(), level.getWorld(), respawn.yRot(), respawn.xRot()),
                bed).callEvent();
    }

// ShifuEvents.reloadCause @1.21.3..
    /** 次の ServerResourcesReloadedEvent の理由。置かれていなければ PLUGIN。 */
    private static io.papermc.paper.event.server.ServerResourcesReloadedEvent.Cause reloadCause;

// ShifuEvents.resourcesReloadCause @1.21.3..
    /** 読み直しの理由を置く(vanilla の /reload の手前で)。 */
    public static void resourcesReloadCause(final io.papermc.paper.event.server.ServerResourcesReloadedEvent.Cause cause) {
        reloadCause = cause;
    }

// ShifuEvents.serverResourcesReloaded @1.21.3..
    /** ServerResourcesReloadedEvent。データパックの読み直しを全部終えた直後。 */
    public static void serverResourcesReloaded() {
        final io.papermc.paper.event.server.ServerResourcesReloadedEvent.Cause cause = reloadCause == null
                ? io.papermc.paper.event.server.ServerResourcesReloadedEvent.Cause.PLUGIN : reloadCause;
        reloadCause = null;

        if (!listening(io.papermc.paper.event.server.ServerResourcesReloadedEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.server.ServerResourcesReloadedEvent(cause).callEvent();
    }

// ShifuEvents.regionizedServerInit @1.21.8..
    /** RegionizedServerInitEvent。起動を終えて tick の繰り返しに入る直前。 */
    public static void regionizedServerInit() {
        if (!listening(io.papermc.paper.threadedregions.RegionizedServerInitEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.threadedregions.RegionizedServerInitEvent().callEvent();
    }
// @..1.21.1


    // ------------------------------------------------------------ 世界
// @end

// ShifuEvents.weatherChange @1.16.5..1.21.1
    /**
     * WeatherChangeEvent。雨の切り替え直前。
     *
     * <p>1.20.6 の vanilla に理由を運ぶ引数は無いので、理由は常に {@code UNKNOWN}。
     */
    public static boolean weatherChange(final String levelName, final boolean raining) {
        if (!listening(org.bukkit.event.weather.WeatherChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = org.bukkit.Bukkit.getWorld(levelName);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.WeatherChangeEvent(world, raining,
                org.bukkit.event.weather.WeatherChangeEvent.Cause.UNKNOWN).callEvent();
    }

// ShifuEvents.weatherChange @..1.15.2
    /**
     * WeatherChangeEvent。雨の切り替え直前。
     *
     * <p>1.15.2 のイベントは理由を持たない。
     */
    public static boolean weatherChange(final String levelName, final boolean raining) {
        if (!listening(org.bukkit.event.weather.WeatherChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = org.bukkit.Bukkit.getWorld(levelName);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.WeatherChangeEvent(world, raining).callEvent();
    }

// ShifuEvents.weatherChange @1.16.1..1.16.4
    /**
     * WeatherChangeEvent。雨の切り替え直前。
     *
     * <p>1.20.6 の vanilla に理由を運ぶ引数は無いので、理由は常に {@code UNKNOWN}。
     */
    public static boolean weatherChange(final String levelName, final boolean raining) {
        if (!listening(org.bukkit.event.weather.WeatherChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = org.bukkit.Bukkit.getWorld(levelName);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.WeatherChangeEvent(world, raining).callEvent();
    }

// ShifuEvents.thunderChange @1.16.5..1.21.1
    /** ThunderChangeEvent。雷雨の切り替え直前。理由は常に {@code UNKNOWN}。 */
    public static boolean thunderChange(final String levelName, final boolean thundering) {
        if (!listening(org.bukkit.event.weather.ThunderChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = org.bukkit.Bukkit.getWorld(levelName);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.ThunderChangeEvent(world, thundering,
                org.bukkit.event.weather.ThunderChangeEvent.Cause.UNKNOWN).callEvent();
    }

// ShifuEvents.thunderChange @..1.15.2
    /** ThunderChangeEvent。雷雨の切り替え直前。 */
    public static boolean thunderChange(final String levelName, final boolean thundering) {
        if (!listening(org.bukkit.event.weather.ThunderChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = org.bukkit.Bukkit.getWorld(levelName);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.ThunderChangeEvent(world, thundering).callEvent();
    }

// ShifuEvents.thunderChange @1.16.1..1.16.4
    /** ThunderChangeEvent。雷雨の切り替え直前。理由は常に {@code UNKNOWN}。 */
    public static boolean thunderChange(final String levelName, final boolean thundering) {
        if (!listening(org.bukkit.event.weather.ThunderChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.World world = org.bukkit.Bukkit.getWorld(levelName);

        if (world == null) {
            return true;
        }

        return new org.bukkit.event.weather.ThunderChangeEvent(world, thundering).callEvent();
    }

// ShifuEvents.entityAddToWorld @1.20.4..1.21.1
    /** EntityAddToWorldEvent。世界に入り切った直後。 */
    public static void entityAddToWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityAddToWorldEvent(
                entity.getBukkitEntity(), level.getWorld()).callEvent();
    }

// ShifuEvents.entityAddToWorld @..1.19.4
    /** EntityAddToWorldEvent。世界に入り切った直後。1.19.4 のコンストラクタは世界を取らない。 */
    public static void entityAddToWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityAddToWorldEvent(entity.getBukkitEntity()).callEvent();
    }

// ShifuEvents.entityAddToWorld @1.20..1.20.2
    /** EntityAddToWorldEvent。世界に入り切った直後。 */
    public static void entityAddToWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent.getHandlerList())) {
            return;
        }

        // 1.20.2 のコンストラクタは世界を取らない
        new com.destroystokyo.paper.event.entity.EntityAddToWorldEvent(entity.getBukkitEntity()).callEvent();
    }

// ShifuEvents.entityRemoveFromWorld @1.20.4..1.21.1
    /** EntityRemoveFromWorldEvent。世界から抜けた直後。 */
    public static void entityRemoveFromWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent(
                entity.getBukkitEntity(), level.getWorld()).callEvent();
    }

// ShifuEvents.entityRemoveFromWorld @..1.19.4
    /** EntityRemoveFromWorldEvent。世界から抜けた直後。1.19.4 のコンストラクタは世界を取らない。 */
    public static void entityRemoveFromWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent(entity.getBukkitEntity()).callEvent();
    }

// ShifuEvents.entityRemoveFromWorld @1.20..1.20.2
    /** EntityRemoveFromWorldEvent。世界から抜けた直後。 */
    public static void entityRemoveFromWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent.getHandlerList())) {
            return;
        }

        // 1.20.2 のコンストラクタは世界を取らない
        new com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent(entity.getBukkitEntity()).callEvent();
    }
// @..1.21.1


    // ------------------------------------------------------------ インベントリ
// @end


// ShifuEvents.inventoryClick @..1.21.1
    /**
     * インベントリのクリック。vanilla の {@code containerMenu.clicked(...)} の直前。
     *
     * <p>Paper と同じ手順で {@code ClickType} と {@code InventoryAction} を導き、
     * {@code InventoryClickEvent}(作業台・鍛冶台・製図台では
     * {@code CraftItemEvent} / {@code SmithItemEvent} / {@code CartographyItemEvent})を
     * 発火する。ドラッグ({@code QUICK_CRAFT})では発火しない。
     *
     * <p>観戦者のクリックは vanilla が {@code clicked} へ届く前に弾くので、
     * 発火しない。Paper は取り消し済みのイベントを発火している。
     *
     * @return 発火したイベント。登録が無ければ null で、vanilla のまま
     */
    public static org.bukkit.event.inventory.InventoryClickEvent inventoryClick(
            final ServerPlayer player,
            final net.minecraft.network.protocol.game.ServerboundContainerClickPacket packet,
            final int slotIndex) {
        if (!listening(org.bukkit.event.inventory.InventoryClickEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.event.inventory.InventoryClickEvent event =
                InventoryClicks.build(player, packet, slotIndex);

        if (event == null) {
            return null;
        }

        clickedMenu = player.containerMenu;
        event.callEvent();

        return event;
    }


// ShifuEvents.cancelledInventoryClick @1.17..1.21.1
    /**
     * 取り消されたクリックのあと。画面の中身を送り直して食い違いを消す。
     *
     * <p>vanilla の {@code handleContainerClick} は {@code clicked} の手前で
     * {@code suppressRemoteUpdates()} を立て、末尾の {@code resumeRemoteUpdates()} で戻す。
     * 差し込みは取り消しでその間から抜けるので、ここで戻さないと、
     * そのメニューの差分の同期が閉じるまで止まったままになっていた。
     */
    public static void cancelledInventoryClick(final ServerPlayer player,
                                               final org.bukkit.event.inventory.InventoryClickEvent event) {
        player.containerMenu.resumeRemoteUpdates();
        player.containerMenu.sendAllDataToRemote();
    }


// ShifuEvents.cancelledInventoryClick @..1.16.5
    /**
     * 取り消されたクリックのあと。vanilla の {@code handleContainerClick} の「手持ちが合わない」道と同じく、
     * ack を false で返して画面の中身を送り直す。呼ぶ側はこのあと抜ける。
     *
     * <p>Paper 1.16.5 は取り消しのとき手持ちを空にして比べ、ほぼいつもこの道へ進む。
     *
     * <p>読んだ位置: vanilla-src net/minecraft/server/network/ServerGamePacketListenerImpl.java
     * (handleContainerClick)、sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch.cb
     */
    public static void cancelledInventoryClick(final net.minecraft.server.network.ServerGamePacketListenerImpl connection,
                                               final net.minecraft.network.protocol.game.ServerboundContainerClickPacket packet,
                                               final org.bukkit.event.inventory.InventoryClickEvent event) {
        final ServerPlayer player = connection.player;
        connection.expectedAcks.put(player.containerMenu.containerId, packet.getUid());
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerAckPacket(
                packet.getContainerId(), packet.getUid(), false));
        player.containerMenu.setSynched(player, false);
        final net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> items = net.minecraft.core.NonNullList.create();

        for (int i = 0; i < player.containerMenu.slots.size(); i++) {
            final net.minecraft.world.item.ItemStack item = player.containerMenu.slots.get(i).getItem();
            items.add(item.isEmpty() ? net.minecraft.world.item.ItemStack.EMPTY : item);
        }

        player.refreshContainer(player.containerMenu, items);
    }



// ShifuEvents.worldLoad @1.18.2
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 1.18.2):
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:341(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:349-352(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.19
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 1.19):
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:323(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:333-336(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.19.1..1.19.2
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置:
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:324(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:332-335(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.19.3..1.19.4,1.20.1
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置:
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:312(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:320-323(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.20
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 1.20):
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:313(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:321-324(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.20.2
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 1.20.2):
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:300(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:308-311(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.20.4
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 1.20.4):
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:344(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:352-355(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.20.5..1.20.6
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置:
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:346(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:354-357(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @1.21..1.21.1
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置:
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:347(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:355-358(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<ServerLevel> levels = new java.util.ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }



// ShifuEvents.worldLoad @..1.18.1
    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        for (final ServerLevel level : server.getAllLevels()) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }


// ShifuEvents.paperListPingListening @..1.21.1
    /** PaperServerListPingEvent に登録があるか。Paper の実装をそのまま呼ぶ。 */
    public static boolean paperListPingListening() {
        return listening(com.destroystokyo.paper.event.server.PaperServerListPingEvent.getHandlerList());
    }

// ShifuEvents.serverListPingListening @..1.21.1
    /** ServerListPingEvent に登録があるか。 */
    public static boolean serverListPingListening() {
        return listening(org.bukkit.event.server.ServerListPingEvent.getHandlerList());
    }

// ShifuEvents.serverListPing @1.19.4..1.21.1
    /**
     * ServerListPingEvent。一覧に出す情報を送る直前。
     *
     * <p>CraftBukkit は無名の派生クラスでプレイヤーの並びまで差し替えられるように
     * している。ここでは <b>説明文・最大人数・今の人数</b>だけを反映する。
     * アイコンとプレイヤーの見本は vanilla のものをそのまま通す。
     *
     * @return 送る情報
     */
    public static net.minecraft.network.protocol.status.ServerStatus serverListPing(
            final net.minecraft.network.Connection connection,
            final net.minecraft.network.protocol.status.ServerStatus status) {
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final int max = status.players().map(net.minecraft.network.protocol.status.ServerStatus.Players::max)
                .orElse(0);
        final int online = status.players().map(net.minecraft.network.protocol.status.ServerStatus.Players::online)
                .orElse(0);
        final org.bukkit.event.server.ServerListPingEvent event = new org.bukkit.event.server.ServerListPingEvent(
                connection.hostname, address, PaperAdventure.asAdventure(status.description()), online, max);

        if (!event.callEvent()) {
            return status;
        }

        return new net.minecraft.network.protocol.status.ServerStatus(
                PaperAdventure.asVanilla(event.motd()),
                status.players().map(players -> new net.minecraft.network.protocol.status.ServerStatus.Players(
                        event.getMaxPlayers(), players.online(), players.sample())),
                status.version(), status.favicon(), status.enforcesSecureChat());
    }

// ShifuEvents.serverListPing @1.19.3
    /**
     * ServerListPingEvent。一覧に出す情報を送る直前。
     *
     * <p>CraftBukkit は無名の派生クラスでプレイヤーの並びまで差し替えられるように
     * している。ここでは <b>説明文・最大人数・今の人数</b>だけを反映する。
     * アイコンとプレイヤーの見本は vanilla のものをそのまま通す。
     *
     * @return 送る情報
     */
    public static net.minecraft.network.protocol.status.ServerStatus serverListPing(
            final net.minecraft.network.Connection connection,
            final net.minecraft.network.protocol.status.ServerStatus status) {
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final net.minecraft.network.protocol.status.ServerStatus.Players players = status.getPlayers();
        final int max = players == null ? 0 : players.getMaxPlayers();
        final int online = players == null ? 0 : players.getNumPlayers();
        final org.bukkit.event.server.ServerListPingEvent event = new org.bukkit.event.server.ServerListPingEvent(
                connection.hostname, address, PaperAdventure.asAdventure(status.getDescription()), online, max);

        if (!event.callEvent()) {
            return status;
        }

        // 1.19.3 の ServerStatus は書き換えられる持ち物。サーバーが持っているものを
        // 触らないように、送る分だけ写しを作る
        final net.minecraft.network.protocol.status.ServerStatus sent =
                new net.minecraft.network.protocol.status.ServerStatus();
        sent.setDescription(PaperAdventure.asVanilla(event.motd()));
        sent.setVersion(status.getVersion());
        sent.setFavicon(status.getFavicon());
        sent.setEnforcesSecureChat(status.enforcesSecureChat());

        if (players != null) {
            final net.minecraft.network.protocol.status.ServerStatus.Players changed =
                    new net.minecraft.network.protocol.status.ServerStatus.Players(
                            event.getMaxPlayers(), players.getNumPlayers());
            changed.setSample(players.getSample());
            sent.setPlayers(changed);
        }

        return sent;
    }

// ShifuEvents.serverListPing @1.19.2
    /**
     * ServerListPingEvent。一覧に出す情報を送る直前。
     *
     * <p>CraftBukkit は無名の派生クラスでプレイヤーの並びまで差し替えられるように
     * している。ここでは <b>説明文・最大人数・今の人数</b>だけを反映する。
     * アイコンとプレイヤーの見本は vanilla のものをそのまま通す。
     *
     * @return 送る情報
     */
    public static net.minecraft.network.protocol.status.ServerStatus serverListPing(
            final net.minecraft.network.Connection connection,
            final net.minecraft.network.protocol.status.ServerStatus status) {
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final net.minecraft.network.protocol.status.ServerStatus.Players players = status.getPlayers();
        final int max = players == null ? 0 : players.getMaxPlayers();
        final int online = players == null ? 0 : players.getNumPlayers();
        // 1.19.2 のコンストラクタは hostname(Connection が持つ)とチャットのプレビューの両方を取る
        final org.bukkit.event.server.ServerListPingEvent event = new org.bukkit.event.server.ServerListPingEvent(
                connection.hostname, address, PaperAdventure.asAdventure(status.getDescription()), status.previewsChat(), online, max);

        if (!event.callEvent()) {
            return status;
        }

        // 1.19.1 の ServerStatus は書き換えられる持ち物。サーバーが持っているものを
        // 触らないように、送る分だけ写しを作る
        final net.minecraft.network.protocol.status.ServerStatus sent =
                new net.minecraft.network.protocol.status.ServerStatus();
        sent.setDescription(PaperAdventure.asVanilla(event.motd()));
        sent.setVersion(status.getVersion());
        sent.setFavicon(status.getFavicon());
        sent.setEnforcesSecureChat(status.enforcesSecureChat());
        sent.setPreviewsChat(event.shouldSendChatPreviews()); // Paper 1.19.1 と同じ

        if (players != null) {
            final net.minecraft.network.protocol.status.ServerStatus.Players changed =
                    new net.minecraft.network.protocol.status.ServerStatus.Players(
                            event.getMaxPlayers(), players.getNumPlayers());
            changed.setSample(players.getSample());
            sent.setPlayers(changed);
        }

        return sent;
    }

// ShifuEvents.serverListPing @1.19.1
    /**
     * ServerListPingEvent。一覧に出す情報を送る直前。
     *
     * <p>CraftBukkit は無名の派生クラスでプレイヤーの並びまで差し替えられるように
     * している。ここでは <b>説明文・最大人数・今の人数</b>だけを反映する。
     * アイコンとプレイヤーの見本は vanilla のものをそのまま通す。
     *
     * @return 送る情報
     */
    public static net.minecraft.network.protocol.status.ServerStatus serverListPing(
            final net.minecraft.network.Connection connection,
            final net.minecraft.network.protocol.status.ServerStatus status) {
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final net.minecraft.network.protocol.status.ServerStatus.Players players = status.getPlayers();
        final int max = players == null ? 0 : players.getMaxPlayers();
        final int online = players == null ? 0 : players.getNumPlayers();
        final org.bukkit.event.server.ServerListPingEvent event = new org.bukkit.event.server.ServerListPingEvent(
                address, PaperAdventure.asAdventure(status.getDescription()), status.previewsChat(), online, max);

        if (!event.callEvent()) {
            return status;
        }

        // 1.19.1 の ServerStatus は書き換えられる持ち物。サーバーが持っているものを
        // 触らないように、送る分だけ写しを作る
        final net.minecraft.network.protocol.status.ServerStatus sent =
                new net.minecraft.network.protocol.status.ServerStatus();
        sent.setDescription(PaperAdventure.asVanilla(event.motd()));
        sent.setVersion(status.getVersion());
        sent.setFavicon(status.getFavicon());
        sent.setEnforcesSecureChat(status.enforcesSecureChat());
        sent.setPreviewsChat(event.shouldSendChatPreviews()); // Paper 1.19.1 と同じ

        if (players != null) {
            final net.minecraft.network.protocol.status.ServerStatus.Players changed =
                    new net.minecraft.network.protocol.status.ServerStatus.Players(
                            event.getMaxPlayers(), players.getNumPlayers());
            changed.setSample(players.getSample());
            sent.setPlayers(changed);
        }

        return sent;
    }

// ShifuEvents.serverListPing @1.19
    /**
     * ServerListPingEvent。一覧に出す情報を送る直前。
     *
     * <p>CraftBukkit は無名の派生クラスでプレイヤーの並びまで差し替えられるように
     * している。ここでは <b>説明文・最大人数・今の人数</b>だけを反映する。
     * アイコンとプレイヤーの見本は vanilla のものをそのまま通す。
     *
     * @return 送る情報
     */
    public static net.minecraft.network.protocol.status.ServerStatus serverListPing(
            final net.minecraft.network.Connection connection,
            final net.minecraft.network.protocol.status.ServerStatus status) {
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final net.minecraft.network.protocol.status.ServerStatus.Players players = status.getPlayers();
        final int max = players == null ? 0 : players.getMaxPlayers();
        final int online = players == null ? 0 : players.getNumPlayers();
        final org.bukkit.event.server.ServerListPingEvent event = new org.bukkit.event.server.ServerListPingEvent(
                address, PaperAdventure.asAdventure(status.getDescription()), status.previewsChat(), online, max);

        if (!event.callEvent()) {
            return status;
        }

        // 1.19 の ServerStatus は書き換えられる持ち物。サーバーが持っているものを
        // 触らないように、送る分だけ写しを作る
        final net.minecraft.network.protocol.status.ServerStatus sent =
                new net.minecraft.network.protocol.status.ServerStatus();
        sent.setDescription(PaperAdventure.asVanilla(event.motd()));
        sent.setVersion(status.getVersion());
        sent.setFavicon(status.getFavicon());
        sent.setPreviewsChat(event.shouldSendChatPreviews()); // Paper 1.19 と同じ

        if (players != null) {
            final net.minecraft.network.protocol.status.ServerStatus.Players changed =
                    new net.minecraft.network.protocol.status.ServerStatus.Players(
                            event.getMaxPlayers(), players.getNumPlayers());
            changed.setSample(players.getSample());
            sent.setPlayers(changed);
        }

        return sent;
    }

// ShifuEvents.serverListPing @1.16.5..1.18.2
    /**
     * ServerListPingEvent。一覧に出す情報を送る直前。
     *
     * <p>CraftBukkit は無名の派生クラスでプレイヤーの並びまで差し替えられるように
     * している。ここでは <b>説明文・最大人数・今の人数</b>だけを反映する。
     * アイコンとプレイヤーの見本は vanilla のものをそのまま通す。
     *
     * @return 送る情報
     */
    public static net.minecraft.network.protocol.status.ServerStatus serverListPing(
            final net.minecraft.network.Connection connection,
            final net.minecraft.network.protocol.status.ServerStatus status) {
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final net.minecraft.network.protocol.status.ServerStatus.Players players = status.getPlayers();
        final int max = players == null ? 0 : players.getMaxPlayers();
        final int online = players == null ? 0 : players.getNumPlayers();
        final org.bukkit.event.server.ServerListPingEvent event = new org.bukkit.event.server.ServerListPingEvent(
                address, PaperAdventure.asAdventure(status.getDescription()), online, max);

        if (!event.callEvent()) {
            return status;
        }

        // 1.18.2 の ServerStatus は書き換えられる持ち物。サーバーが持っているものを
        // 触らないように、送る分だけ写しを作る
        final net.minecraft.network.protocol.status.ServerStatus sent =
                new net.minecraft.network.protocol.status.ServerStatus();
        sent.setDescription(PaperAdventure.asVanilla(event.motd()));
        sent.setVersion(status.getVersion());
        sent.setFavicon(status.getFavicon());

        if (players != null) {
            final net.minecraft.network.protocol.status.ServerStatus.Players changed =
                    new net.minecraft.network.protocol.status.ServerStatus.Players(
                            event.getMaxPlayers(), players.getNumPlayers());
            changed.setSample(players.getSample());
            sent.setPlayers(changed);
        }

        return sent;
    }

// ShifuEvents.serverListPing @..1.16.4
    /**
     * ServerListPingEvent。一覧に出す情報を送る直前。
     *
     * <p>CraftBukkit は無名の派生クラスでプレイヤーの並びまで差し替えられるように
     * している。ここでは <b>説明文・最大人数・今の人数</b>だけを反映する。
     * アイコンとプレイヤーの見本は vanilla のものをそのまま通す。
     *
     * @return 送る情報
     */
    public static net.minecraft.network.protocol.status.ServerStatus serverListPing(
            final net.minecraft.network.Connection connection,
            final net.minecraft.network.protocol.status.ServerStatus status) {
        final java.net.InetAddress address =
                connection.getRemoteAddress() instanceof java.net.InetSocketAddress socket
                        && socket.getAddress() != null
                        ? socket.getAddress() : java.net.InetAddress.getLoopbackAddress();
        final net.minecraft.network.protocol.status.ServerStatus.Players players = status.getPlayers();
        final int max = players == null ? 0 : players.getMaxPlayers();
        final int online = players == null ? 0 : players.getNumPlayers();
        final org.bukkit.event.server.ServerListPingEvent event = new org.bukkit.event.server.ServerListPingEvent(
                address, org.bukkit.craftbukkit.util.CraftChatMessage.fromComponent(status.getDescription()), online, max);

        if (!event.callEvent()) {
            return status;
        }

        // 1.18.2 の ServerStatus は書き換えられる持ち物。サーバーが持っているものを
        // 触らないように、送る分だけ写しを作る
        final net.minecraft.network.protocol.status.ServerStatus sent =
                new net.minecraft.network.protocol.status.ServerStatus();
        sent.setDescription(org.bukkit.craftbukkit.util.CraftChatMessage.fromString(event.getMotd(), true)[0]);
        sent.setVersion(status.getVersion());
        sent.setFavicon(status.getFavicon());

        if (players != null) {
            final net.minecraft.network.protocol.status.ServerStatus.Players changed =
                    new net.minecraft.network.protocol.status.ServerStatus.Players(
                            event.getMaxPlayers(), players.getNumPlayers());
            changed.setSample(players.getSample());
            sent.setPlayers(changed);
        }

        return sent;
    }


// ShifuEvents.gameRuleChange @1.16.4..1.21.1
    /**
     * WorldGameRuleChangeEvent。{@code /gamerule} で値を変える直前。
     *
     * <p>新しい値は Brigadier の引数から文字にして渡す。Paper は
     * {@code setFromArgument} にキーを足して中で出しているが、vanilla の署名は
     * 変えられないので呼ぶ側で出す。
     *
     * @return 変えてよいか
     */
    public static boolean gameRuleChange(final net.minecraft.world.level.GameRules.Value<?> value,
                                         final com.mojang.brigadier.context.CommandContext<
                                                 net.minecraft.commands.CommandSourceStack> context) {
        if (!listening(io.papermc.paper.event.world.WorldGameRuleChangeEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.commands.CommandSourceStack source = context.getSource();
        // Value は自分のキーを知らないので、持ち主の表から引く。聞き手がいるときだけ通る
        // per-world の /gamerule は実行した世界の表の Value を変える(hand の Commands.shifuPerWorldGameRule)
        final net.minecraft.world.level.GameRules.Key<?> key =
                dev.shifu.event.ShifuBootstrap.perWorldData
                        ? source.getLevel().getGameRules().shifuKeyOf(value)
                        : source.getServer().getGameRules().shifuKeyOf(value);

        if (key == null) {
            return true;
        }

        final org.bukkit.GameRule<?> rule = org.bukkit.GameRule.getByName(key.getId());

        if (rule == null) {
            return true;
        }

        final String text;

        try {
            text = String.valueOf(context.getArgument("value", Object.class));
        } catch (final IllegalArgumentException unknown) {
            return true;
        }

        return new io.papermc.paper.event.world.WorldGameRuleChangeEvent(source.getLevel().getWorld(),
                source.getBukkitSender(), rule, text).callEvent();
    }
// @..1.15.2

// @..1.21.1


    // ------------------------------------------------------------ 壊したブロックの落とし物
// @end

// ShifuEvents.blockDrops @..1.21.1
    /** 壊したブロックから出た落とし物。控えている最中だけ入る。 */
    private static List<net.minecraft.world.entity.item.ItemEntity> blockDrops;

// ShifuEvents.blockDropArm @1.17.1..1.21.1
    /**
     * BlockDropItemEvent の控えを始める。{@code playerDestroy} の直前。
     *
     * <p>Paper は落とし物を世界に入れる前に押さえて、通ったものだけ入れる。
     * Shifu は <b>vanilla のとおり先に入れて</b>、あとで発火し、
     * プラグインが外したものだけ消す。入る順は vanilla のまま。
     *
     * <p>壊す前のブロックの様子(イベントに渡す)も登録があるときだけここで作って返す。
     * 差し込み側で作っていたときは、登録が無くても 1 回壊すたびに組み立てていた。
     *
     * @return 壊す前のブロックの様子。登録が無ければ null
     */
    public static org.bukkit.block.BlockState blockDropArm(final ServerLevel level, final BlockPos pos,
            final net.minecraft.world.level.block.state.BlockState state,
            final net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (!listening(org.bukkit.event.block.BlockDropItemEvent.getHandlerList())) {
            blockDrops = null;

            return null;
        }

        blockDrops = new ArrayList<>();

        return org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level.getWorld(), pos, state, blockEntity);
    }

// ShifuEvents.blockDropArm @1.17
    /**
     * BlockDropItemEvent の控えを始める。{@code playerDestroy} の直前。
     *
     * <p>Paper は落とし物を世界に入れる前に押さえて、通ったものだけ入れる。
     * Shifu は <b>vanilla のとおり先に入れて</b>、あとで発火し、
     * プラグインが外したものだけ消す。入る順は vanilla のまま。
     *
     * <p>壊す前のブロックの様子(イベントに渡す)も登録があるときだけここで作って返す。
     * 差し込み側で作っていたときは、登録が無くても 1 回壊すたびに組み立てていた。
     *
     * @return 壊す前のブロックの様子。登録が無ければ null
     */
    public static org.bukkit.block.BlockState blockDropArm(final ServerLevel level, final BlockPos pos,
            final net.minecraft.world.level.block.state.BlockState state,
            final net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (!listening(org.bukkit.event.block.BlockDropItemEvent.getHandlerList())) {
            blockDrops = null;

            return null;
        }

        blockDrops = new ArrayList<>();

        // 1.17 に CraftBlockStates は無い。壊す前なので世界のブロックから写す(1.16.5 と同じ)
        return org.bukkit.craftbukkit.block.CraftBlock.at(level, pos).getState();
    }

// ShifuEvents.blockDropArm @..1.16.5
    /**
     * BlockDropItemEvent の控えを始める。{@code playerDestroy} の直前。
     *
     * <p>Paper は落とし物を世界に入れる前に押さえて、通ったものだけ入れる。
     * Shifu は <b>vanilla のとおり先に入れて</b>、あとで発火し、
     * プラグインが外したものだけ消す。入る順は vanilla のまま。
     *
     * <p>壊す前のブロックの様子(イベントに渡す)も登録があるときだけここで作って返す。
     * 差し込み側で作っていたときは、登録が無くても 1 回壊すたびに組み立てていた。
     *
     * @return 壊す前のブロックの様子。登録が無ければ null
     */
    public static org.bukkit.block.BlockState blockDropArm(final ServerLevel level, final BlockPos pos,
            final net.minecraft.world.level.block.state.BlockState state,
            final net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (!listening(org.bukkit.event.block.BlockDropItemEvent.getHandlerList())) {
            blockDrops = null;

            return null;
        }

        blockDrops = new ArrayList<>();

        return CraftBlock.at(level, pos).getState();
    }

// ShifuEvents.blockDropFire @1.17..1.21.1
    /**
     * BlockDropItemEvent。落とし物が出そろった直後。
     *
     * <p>プラグインが並びから外した分は消す。
     */
    public static void blockDropFire(final ServerLevel level, final BlockPos pos,
                                     final org.bukkit.block.BlockState state, final ServerPlayer player) {
        final List<net.minecraft.world.entity.item.ItemEntity> dropped = blockDrops;
        blockDrops = null;

        if (dropped == null || dropped.isEmpty()) {
            return;
        }

        final List<org.bukkit.entity.Item> items = new ArrayList<>();

        for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
            items.add((org.bukkit.entity.Item) one.getBukkitEntity());
        }

        final org.bukkit.event.block.BlockDropItemEvent event = new org.bukkit.event.block.BlockDropItemEvent(
                CraftBlock.at(level, pos), state, player.getBukkitEntity(), items);

        if (!event.callEvent()) {
            for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
                one.discard();
            }

            return;
        }

        for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
            if (!items.contains(one.getBukkitEntity())) {
                one.discard();
            }
        }
    }

// ShifuEvents.blockDropFire @..1.16.5
    /**
     * BlockDropItemEvent。落とし物が出そろった直後。
     *
     * <p>プラグインが並びから外した分は消す。
     */
    public static void blockDropFire(final ServerLevel level, final BlockPos pos,
                                     final org.bukkit.block.BlockState state, final ServerPlayer player) {
        final List<net.minecraft.world.entity.item.ItemEntity> dropped = blockDrops;
        blockDrops = null;

        if (dropped == null || dropped.isEmpty()) {
            return;
        }

        final List<org.bukkit.entity.Item> items = new ArrayList<>();

        for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
            items.add((org.bukkit.entity.Item) one.getBukkitEntity());
        }

        final org.bukkit.event.block.BlockDropItemEvent event = new org.bukkit.event.block.BlockDropItemEvent(
                CraftBlock.at(level, pos), state, player.getBukkitEntity(), items);

        if (!event.callEvent()) {
            for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
                one.remove();
            }

            return;
        }

        for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
            if (!items.contains(one.getBukkitEntity())) {
                one.remove();
            }
        }
    }

// ShifuEvents.brokenByBlock @1.17.1..1.21.1
    /** ブロックがブロックを壊して出たもの。控えている最中だけ入る。 */
    private static List<net.minecraft.world.entity.Entity> brokenByBlock;

// ShifuEvents.armBreakBlock @1.17.1..1.21.1
    /**
     * BlockBreakBlockEvent の控えを始める。壊す呼び出しの直前。
     *
     * <p>Paper は dropResources を差し替えて落とし物を世界に入れる前に押さえる。
     * Shifu は <b>vanilla のとおり先に入れて</b>、あとで発火し、
     * プラグインが決めた並びで出し直す。聞き手がいなければ控えないので、
     * そのときの手間は静的呼び出し 1 つ。
     */
    public static void armBreakBlock() {
        brokenByBlock = listening(io.papermc.paper.event.block.BlockBreakBlockEvent.getHandlerList())
                ? new ArrayList<>() : null;
    }

// ShifuEvents.fireBreakBlock @1.20.4..1.21.1
    /**
     * BlockBreakBlockEvent。ピストンと液体が別のブロックを壊したとき。
     *
     * <p>取り消せない催しなので、見るのは落とし物と経験値だけ。
     */
    public static void fireBreakBlock(final net.minecraft.world.level.LevelAccessor world,
                                      final BlockPos pos, final BlockPos source) {
        final List<net.minecraft.world.entity.Entity> spawned = brokenByBlock;
        brokenByBlock = null;

        if (spawned == null || !(world instanceof ServerLevel level)) {
            return;
        }

        final List<org.bukkit.inventory.ItemStack> drops = new ArrayList<>();
        int exp = 0;

        for (final net.minecraft.world.entity.Entity one : spawned) {
            if (one instanceof net.minecraft.world.entity.item.ItemEntity item) {
                drops.add(CraftItemStack.asBukkitCopy(item.getItem()));
            } else if (one instanceof ExperienceOrb orb) {
                exp += orb.getValue();
            }
        }

        final io.papermc.paper.event.block.BlockBreakBlockEvent event =
                new io.papermc.paper.event.block.BlockBreakBlockEvent(
                        CraftBlock.at(level, pos), CraftBlock.at(level, source), drops);
        event.setExpToDrop(exp);
        event.callEvent();

        for (final net.minecraft.world.entity.Entity one : spawned) {
            one.discard();
        }

        for (final org.bukkit.inventory.ItemStack stack : event.getDrops()) {
            net.minecraft.world.level.block.Block.popResource(
                    level, pos, CraftItemStack.asNMSCopy(stack));
        }

        if (event.getExpToDrop() > 0 && level.getGameRules().getBoolean(
                net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)) {
            ExperienceOrb.award(level, net.minecraft.world.phys.Vec3.atCenterOf(pos), event.getExpToDrop());
        }
    }

// ShifuEvents.fireBreakBlock @1.17.1..1.19.4
    /**
     * BlockBreakBlockEvent。ピストンと液体が別のブロックを壊したとき。
     *
     * <p>取り消せない催しなので、見るのは落とし物だけ。1.19.4 の
     * {@code BlockBreakBlockEvent} に経験値のフィールドは無い(Paper があとで足したもの)ので、
     * オーブは vanilla が入れたまま触らない。
     *
     * <p>読んだ位置(Paper 1.19.4):
     * {@code paper-api src/main/java/io/papermc/paper/event/block/BlockBreakBlockEvent.java:23}
     */
    public static void fireBreakBlock(final net.minecraft.world.level.LevelAccessor world,
                                      final BlockPos pos, final BlockPos source) {
        final List<net.minecraft.world.entity.Entity> spawned = brokenByBlock;
        brokenByBlock = null;

        if (spawned == null || !(world instanceof ServerLevel level)) {
            return;
        }

        final List<org.bukkit.inventory.ItemStack> drops = new ArrayList<>();

        for (final net.minecraft.world.entity.Entity one : spawned) {
            if (one instanceof net.minecraft.world.entity.item.ItemEntity item) {
                drops.add(CraftItemStack.asBukkitCopy(item.getItem()));
            }
        }

        final io.papermc.paper.event.block.BlockBreakBlockEvent event =
                new io.papermc.paper.event.block.BlockBreakBlockEvent(
                        CraftBlock.at(level, pos), CraftBlock.at(level, source), drops);
        event.callEvent();

        for (final net.minecraft.world.entity.Entity one : spawned) {
            one.discard();
        }

        for (final org.bukkit.inventory.ItemStack stack : event.getDrops()) {
            net.minecraft.world.level.block.Block.popResource(
                    level, pos, CraftItemStack.asNMSCopy(stack));
        }
    }

// ShifuEvents.fireBreakBlock @1.20..1.20.2
    /**
     * BlockBreakBlockEvent。ピストンと液体が別のブロックを壊したとき。
     *
     * <p>取り消せない催しなので、見るのは落とし物だけ。1.20.2 の {@code BlockBreakBlockEvent} に
     * 経験値のフィールドは無い(Paper があとで足したもの)ので、オーブは vanilla が入れたまま触らない(1.19.4 と同じ)。
     */
    public static void fireBreakBlock(final net.minecraft.world.level.LevelAccessor world,
                                      final BlockPos pos, final BlockPos source) {
        final List<net.minecraft.world.entity.Entity> spawned = brokenByBlock;
        brokenByBlock = null;

        if (spawned == null || !(world instanceof ServerLevel level)) {
            return;
        }

        final List<org.bukkit.inventory.ItemStack> drops = new ArrayList<>();

        for (final net.minecraft.world.entity.Entity one : spawned) {
            if (one instanceof net.minecraft.world.entity.item.ItemEntity item) {
                drops.add(CraftItemStack.asBukkitCopy(item.getItem()));
            }
        }

        final io.papermc.paper.event.block.BlockBreakBlockEvent event =
                new io.papermc.paper.event.block.BlockBreakBlockEvent(
                        CraftBlock.at(level, pos), CraftBlock.at(level, source), drops);
        event.callEvent();

        for (final net.minecraft.world.entity.Entity one : spawned) {
            one.discard();
        }

        for (final org.bukkit.inventory.ItemStack stack : event.getDrops()) {
            net.minecraft.world.level.block.Block.popResource(
                    level, pos, CraftItemStack.asNMSCopy(stack));
        }
    }
// @..1.17

    // 1.17.1 の BlockBreakBlockEvent(ピストンと液体が壊したブロックの落とし物)は API に無い
// @..1.21.1


// @1.17.1..1.21.1
    // ------------------------------------------------------------ チャンクの entity
// @end

// ShifuEvents.unloadingChunk @1.17.1..1.21.1
    /** EntitiesUnloadEvent を出してよい場面か。チャンクを外すときだけ立つ。 */
    private static boolean unloadingChunk;

// ShifuEvents.armEntitiesUnload @1.17.1..1.21.1
    /**
     * チャンクを外す手続きの印。{@code processChunkUnload} の前後。
     *
     * <p>{@code storeChunkSections} は自動保存からも呼ばれる。Paper は引数を
     * 1 つ足して分けているが、Shifu は前後に印を置いて分ける。
     */
    public static void armEntitiesUnload(final boolean on) {
        unloadingChunk = on;
    }

// ShifuEvents.entitiesUnload @1.17.1..1.21.1
    /**
     * EntitiesUnloadEvent。チャンクの entity を書き出す直前。
     *
     */
    public static void entitiesUnload(final net.minecraft.world.level.entity.EntityPersistentStorage<?> storage,
                                      final long chunkPos,
                                      final List<? extends net.minecraft.world.level.entity.EntityAccess> entities) {
        if (!unloadingChunk
                || !listening(org.bukkit.event.world.EntitiesUnloadEvent.getHandlerList())
                || !(storage instanceof net.minecraft.world.level.chunk.storage.EntityStorage full)) {
            return;
        }

        final List<net.minecraft.world.entity.Entity> list = new ArrayList<>();

        for (final net.minecraft.world.level.entity.EntityAccess one : entities) {
            if (one instanceof net.minecraft.world.entity.Entity entity) {
                list.add(entity);
            }
        }

        CraftEventFactory.callEntitiesUnloadEvent(full.level,
                new net.minecraft.world.level.ChunkPos(chunkPos), list);
    }

// ShifuEvents.entitiesLoad @1.17.1..1.21.1
    /**
     * EntitiesLoadEvent。チャンクの entity を読み込み終えた直後。
     *
     */
    public static void entitiesLoad(final net.minecraft.world.level.entity.EntityPersistentStorage<?> storage,
                                    final net.minecraft.world.level.entity.EntitySectionStorage<?> sections,
                                    final net.minecraft.world.level.ChunkPos pos) {
        if (!listening(org.bukkit.event.world.EntitiesLoadEvent.getHandlerList())
                || !(storage instanceof net.minecraft.world.level.chunk.storage.EntityStorage full)) {
            return;
        }

        final List<net.minecraft.world.entity.Entity> list = new ArrayList<>();

        sections.getExistingSectionsInChunk(pos.toLong()).forEach(section ->
                section.getEntities().forEach(one -> {
                    if (one instanceof net.minecraft.world.entity.Entity entity) {
                        list.add(entity);
                    }
                }));

        CraftEventFactory.callEntitiesLoadEvent(full.level, pos, list);
    }
// @1.17
    // 1.17.1 の EntitiesLoadEvent / EntitiesUnloadEvent(entity を chunk と別に読み書きする仕組み)のイベントは 1.17 の API に無い
// @..1.16.5
    // 1.17.1 の EntitiesLoadEvent / EntitiesUnloadEvent(entity を chunk と別に読み書きする仕組み)は 1.16.5 に無い
// @end

// ShifuEvents.reloaded @1.16.4..1.21.1
    /**
     * ServerResourcesReloadedEvent。データパックの読み直しが終わったところ。
     *
     * <p>読み直しは別の担い手で走るので、終わってから main へ積み直して出す。
     *
     */
    public static java.util.concurrent.CompletableFuture<Void> reloaded(
            final java.util.concurrent.CompletableFuture<Void> future,
            final io.papermc.paper.event.server.ServerResourcesReloadedEvent.Cause cause,
            final net.minecraft.server.MinecraftServer server) {
        if (!listening(io.papermc.paper.event.server.ServerResourcesReloadedEvent.getHandlerList())) {
            return future;
        }

        future.thenRunAsync(
                () -> new io.papermc.paper.event.server.ServerResourcesReloadedEvent(cause).callEvent(),
                server);

        return future;
    }

// ShifuEvents.sendCombatKill @1.19.1..1.19.4
    /** 死亡の画面。Paper の PlayerDeathEvent と同じで、文言が長すぎるときは短い文言に差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == net.minecraft.network.chat.CommonComponents.EMPTY) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                    player.getCombatTracker(), net.minecraft.network.chat.CommonComponents.EMPTY));

            return;
        }

        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getCombatTracker(), message),
                net.minecraft.network.PacketSendListener.exceptionallySend(() -> {
                    final String cut = message.getString(256);
                    final Component tooLong = Component.translatable("death.attack.message_too_long",
                            Component.literal(cut).withStyle(net.minecraft.ChatFormatting.YELLOW));
                    final Component fallback = Component.translatable("death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, tooLong)));

                    return new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getCombatTracker(), fallback);
                }));
    }

// ShifuEvents.sendCombatKill @1.19
    /** 死亡の画面。Paper の PlayerDeathEvent と同じで、文言が長すぎるときは短い文言に差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == net.minecraft.network.chat.CommonComponents.EMPTY) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                    player.getCombatTracker(), net.minecraft.network.chat.CommonComponents.EMPTY));

            return;
        }

        // 1.19 に PacketSendListener は無い。vanilla の die と同じく netty の listener を渡す
        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getCombatTracker(), message),
                future -> {
                    if (future.isSuccess()) {
                        return;
                    }

                    final String cut = message.getString(256);
                    final Component tooLong = Component.translatable("death.attack.message_too_long",
                            Component.literal(cut).withStyle(net.minecraft.ChatFormatting.YELLOW));
                    final Component fallback = Component.translatable("death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, tooLong)));

                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                            player.getCombatTracker(), fallback));
                });
    }

// ShifuEvents.sendCombatKill @1.17..1.18.2
    /** 死亡の画面。Paper の PlayerDeathEvent と同じで、文言が長すぎるときは短い文言に差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == net.minecraft.network.chat.TextComponent.EMPTY) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                    player.getCombatTracker(), net.minecraft.network.chat.TextComponent.EMPTY));

            return;
        }

        // 1.18.2 に PacketSendListener は無い。vanilla の die と同じく netty の listener を渡す
        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(player.getCombatTracker(), message),
                future -> {
                    if (future.isSuccess()) {
                        return;
                    }

                    final String cut = message.getString(256);
                    final Component tooLong = new net.minecraft.network.chat.TranslatableComponent(
                            "death.attack.message_too_long",
                            new net.minecraft.network.chat.TextComponent(cut)
                                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
                    final Component fallback = new net.minecraft.network.chat.TranslatableComponent(
                            "death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, tooLong)));

                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket(
                            player.getCombatTracker(), fallback));
                });
    }

// ShifuEvents.sendCombatKill @1.16.1..1.16.5
    /** 死亡の画面。Paper の PlayerDeathEvent と同じで、文言が長すぎるときは短い文言に差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == net.minecraft.network.chat.TextComponent.EMPTY) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket(
                    player.getCombatTracker(), net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket.Event.ENTITY_DIED,
                    net.minecraft.network.chat.TextComponent.EMPTY));

            return;
        }

        // 1.18.2 に PacketSendListener は無い。vanilla の die と同じく netty の listener を渡す
        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket(player.getCombatTracker(),
                        net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket.Event.ENTITY_DIED, message),
                future -> {
                    if (future.isSuccess()) {
                        return;
                    }

                    final String cut = message.getString(256);
                    final Component tooLong = new net.minecraft.network.chat.TranslatableComponent(
                            "death.attack.message_too_long",
                            new net.minecraft.network.chat.TextComponent(cut)
                                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
                    final Component fallback = new net.minecraft.network.chat.TranslatableComponent(
                            "death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, tooLong)));

                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket(
                            player.getCombatTracker(),
                            net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket.Event.ENTITY_DIED, fallback));
                });
    }

// ShifuEvents.sendCombatKill @..1.15.2
    /** 死亡の画面。Paper の PlayerDeathEvent と同じで、文言が長すぎるときは短い文言に差し替える。 */
    private static void sendCombatKill(final ServerPlayer player, final boolean display, final Component message) {
        if (!display || message == null) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket(
                    player.getCombatTracker(), net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket.Event.ENTITY_DIED));

            return;
        }

        // vanilla の die と同じく netty の listener を渡す
        player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket(player.getCombatTracker(),
                        net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket.Event.ENTITY_DIED, message),
                future -> {
                    if (future.isSuccess()) {
                        return;
                    }

                    final String cut = message.getString(256);
                    final Component tooLong = new net.minecraft.network.chat.TranslatableComponent(
                            "death.attack.message_too_long",
                            new net.minecraft.network.chat.TextComponent(cut)
                                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
                    final Component fallback = new net.minecraft.network.chat.TranslatableComponent(
                            "death.attack.even_more_magic", player.getDisplayName())
                            .withStyle(style -> style.setHoverEvent(new net.minecraft.network.chat.HoverEvent(
                                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, tooLong)));

                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket(
                            player.getCombatTracker(),
                            net.minecraft.network.protocol.game.ClientboundPlayerCombatPacket.Event.ENTITY_DIED, fallback));
                });
    }

// ShifuEvents.chatHeaderOnFailure @1.19.1..1.19.2
    /**
     * 1.19.1 の Paper の {@code OutgoingPlayerChatMessage.Tracked} が全文の packet に付ける送り損ねの代わり
     * (見出しだけを送る)。ServerPlayer の 4 引数の sendChatMessage(patches/hand)が使う。
     */
    public static net.minecraft.network.PacketSendListener chatHeaderOnFailure(
            final net.minecraft.network.chat.PlayerChatMessage message) {
        return net.minecraft.network.PacketSendListener.exceptionallySend(
                () -> new net.minecraft.network.protocol.game.ClientboundPlayerChatHeaderPacket(message));
    }

// ShifuEvents.hand @1.19..1.19.1
    /**
     * 手の向きを Bukkit の装備の枠にする。1.19.1 の {@code CraftEquipmentSlot} に
     * {@code getHand} は無いので、CraftBukkit と同じ判定をここに置く(1.18.2 と同じ)。
     *
     */
    public static org.bukkit.inventory.EquipmentSlot hand(final net.minecraft.world.InteractionHand hand) {
        if (hand == null) {
            return null;
        }

        return hand == net.minecraft.world.InteractionHand.OFF_HAND
                ? org.bukkit.inventory.EquipmentSlot.OFF_HAND : org.bukkit.inventory.EquipmentSlot.HAND;
    }

// ShifuEvents.placeState @1.17.1..1.19.1,1.20..1.20.6
    /**
     * 控えた状態をそのフラグで置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 より前の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && state.getWorldHandle().setBlock(state.getPosition(), state.getHandle(), flags);
    }


// ShifuEvents.placeState @1.19.2
    /**
     * 控えた状態をそのフラグで置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 より前の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && state.getWorldHandle().setBlock(state.getPosition(), state.getHandle(), flags);
    }
// ShifuEvents.placeState @1.19.3..1.19.4
    /**
     * 控えた状態をそのフラグで置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 より前の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && state.getWorldHandle().setBlock(state.getPosition(), state.getHandle(), flags);
    }


// ShifuEvents.placeState @..1.16.5
    /**
     * 控えた状態をそのフラグで置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 より前の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && ((org.bukkit.craftbukkit.CraftWorld) state.getWorld()).getHandle()
                .setBlock(state.getPosition(), state.getHandle(), flags);
    }

// ShifuEvents.placeState @1.17
    /**
     * 控えた状態をそのフラグで置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 より前の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && ((org.bukkit.craftbukkit.CraftWorld) state.getWorld()).getHandle()
                .setBlock(state.getPosition(), state.getHandle(), flags);
    }
// @..1.20.6

    // ------------------------------------------------------------ リスポーン
// @end

// ShifuEvents.playerRespawned @1.20..1.20.6
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.serverLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.getInventory().replaceWith(old.getInventory());
        fresh.getInventory().selected = old.getInventory().selected;

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.playerRespawned @1.17..1.19.4
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.getLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.getInventory().replaceWith(old.getInventory());
        fresh.getInventory().selected = old.getInventory().selected;

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.playerRespawned @1.14.3..1.16.5
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.getLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.inventory.replaceWith(old.inventory);
        fresh.inventory.selected = old.inventory.selected;

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.playerRespawned @..1.14.2
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.getLevel().getGameRules().getBoolean("keepInventory")
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.inventory.replaceWith(old.inventory);
        fresh.inventory.selected = old.inventory.selected;

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.respawnLocation @..1.20.6
    /** {@link #playerRespawn} が決めた、PlayerPostRespawnEvent に渡す位置。決めていなければ null。 */
    private static Location respawnLocation;

// ShifuEvents.respawnBed @..1.20.6
    /** {@link #playerRespawn} が決めた、湧いた所が寝床かリスポーンアンカーか(Paper の isBedSpawn)。 */
    private static boolean respawnBed;

// ShifuEvents.playerRespawn @1.20..1.20.6
    /**
     * PlayerRespawnEvent。vanilla が新しい ServerPlayer をリスポーン先へ置いた直後。
     * 行き先が変えられたら、新しい ServerPlayer をその世界と位置へ動かして true を返す。
     *
     * <p>寝床・アンカーの判定は Paper と同じ(湧く所が見つかれば寝床、そのブロックがアンカーならアンカー)。
     * リスポーンアンカーの残量は vanilla が先に減らしている(Paper は行き先が変わらなかったときだけ減らす)。
     *
     *
     * @param respawnBlock vanilla が寝床かアンカーか強制のスポーン地点に湧く所を見つけたか
     * @param level 湧く世界(見つからなければオーバーワールド)
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     * @return 行き先を変えたか
     */
    public static boolean playerRespawn(final ServerPlayer player, final boolean respawnBlock, final BlockPos respawnPos,
                                        final ServerLevel level, final boolean keepAllPlayerData) {
        respawnLocation = null;
        respawnBed = respawnBlock;

        final boolean respawnListened = listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList());

        if (!respawnListened && !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return false;
        }

        Location location = CraftLocation.toBukkit(player.position(), player.serverLevel().getWorld(), player.getYRot(), player.getXRot());
        respawnLocation = location;

        if (!respawnListened) {
            return false;
        }

        final boolean anchor = respawnBlock && respawnPos != null
                && level.getBlockState(respawnPos).is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR);
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                respawnBlock && !anchor,
                anchor,
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH,
                // Paper と同じくエンドから戻るときだけ END_PORTAL
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        final ServerLevel target = ((CraftWorld) changed.getWorld()).getHandle();

        if (target != player.serverLevel()) {
            player.setServerLevel(target);
        }

        player.moveTo(changed.getX(), changed.getY(), changed.getZ(), changed.getYaw(), changed.getPitch());
        respawnLocation = changed;

        return true;
    }

// ShifuEvents.playerRespawn @1.19.4
    /**
     * PlayerRespawnEvent。vanilla が新しい ServerPlayer をリスポーン先へ置いた直後。
     * 行き先が変えられたら、新しい ServerPlayer をその世界と位置へ動かして true を返す。
     *
     * <p>寝床・アンカーの判定は Paper と同じ(湧く所が見つかれば寝床、そのブロックがアンカーならアンカー)。
     * リスポーンアンカーの残量は vanilla が先に減らしている(Paper は行き先が変わらなかったときだけ減らす)。
     *
     *
     * @param respawnBlock vanilla が寝床かアンカーか強制のスポーン地点に湧く所を見つけたか
     * @param level 湧く世界(見つからなければオーバーワールド)
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     * @return 行き先を変えたか
     */
    public static boolean playerRespawn(final ServerPlayer player, final boolean respawnBlock, final BlockPos respawnPos,
                                        final ServerLevel level, final boolean keepAllPlayerData) {
        respawnLocation = null;
        respawnBed = respawnBlock;

        final boolean respawnListened = listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList());

        if (!respawnListened && !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return false;
        }

        Location location = CraftLocation.toBukkit(player.position(), player.getLevel().getWorld(), player.getYRot(), player.getXRot());
        respawnLocation = location;

        if (!respawnListened) {
            return false;
        }

        final boolean anchor = respawnBlock && respawnPos != null
                && level.getBlockState(respawnPos).is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR);
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                respawnBlock && !anchor,
                anchor,
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH,
                // Paper と同じくエンドから戻るときだけ END_PORTAL
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        final ServerLevel target = ((CraftWorld) changed.getWorld()).getHandle();

        if (target != player.getLevel()) {
            player.setLevel(target);
        }

        player.moveTo(changed.getX(), changed.getY(), changed.getZ(), changed.getYaw(), changed.getPitch());
        respawnLocation = changed;

        return true;
    }

// ShifuEvents.playerRespawn @1.17..1.19.3
    /**
     * PlayerRespawnEvent。vanilla が新しい ServerPlayer をリスポーン先へ置いた直後。
     * 行き先が変えられたら、新しい ServerPlayer をその世界と位置へ動かして true を返す。
     *
     * <p>寝床・アンカーの判定は Paper と同じ(湧く所が見つかれば寝床、そのブロックがアンカーならアンカー)。
     * リスポーンアンカーの残量は vanilla が先に減らしている(Paper は行き先が変わらなかったときだけ減らす)。
     *
     *
     * @param respawnBlock vanilla が寝床かアンカーか強制のスポーン地点に湧く所を見つけたか
     * @param level 湧く世界(見つからなければオーバーワールド)
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     * @return 行き先を変えたか
     */
    public static boolean playerRespawn(final ServerPlayer player, final boolean respawnBlock, final BlockPos respawnPos,
                                        final ServerLevel level, final boolean keepAllPlayerData) {
        respawnLocation = null;
        respawnBed = respawnBlock;

        final boolean respawnListened = listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList());

        if (!respawnListened && !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return false;
        }

        Location location = new Location(player.getLevel().getWorld(), player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        respawnLocation = location;

        if (!respawnListened) {
            return false;
        }

        final boolean anchor = respawnBlock && respawnPos != null
                && level.getBlockState(respawnPos).is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR);
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                respawnBlock && !anchor,
                anchor,
                // Paper と同じくエンドから戻るときだけ END_PORTAL(API に RespawnReason は無い)
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        final ServerLevel target = ((CraftWorld) changed.getWorld()).getHandle();

        if (target != player.getLevel()) {
            player.setLevel(target);
        }

        player.moveTo(changed.getX(), changed.getY(), changed.getZ(), changed.getYaw(), changed.getPitch());
        respawnLocation = changed;

        return true;
    }

// ShifuEvents.playerRespawn @1.16.5
    /**
     * PlayerRespawnEvent。vanilla が新しい ServerPlayer をリスポーン先へ置いた直後。
     * 行き先が変えられたら、新しい ServerPlayer をその世界と位置へ動かして true を返す。
     *
     * <p>寝床・アンカーの判定は Paper と同じ(湧く所が見つかれば寝床、そのブロックがアンカーならアンカー)。
     * リスポーンアンカーの残量は vanilla が先に減らしている(Paper は行き先が変わらなかったときだけ減らす)。
     *
     *
     * @param respawnBlock vanilla が寝床かアンカーか強制のスポーン地点に湧く所を見つけたか
     * @param level 湧く世界(見つからなければオーバーワールド)
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     * @return 行き先を変えたか
     */
    public static boolean playerRespawn(final ServerPlayer player, final boolean respawnBlock, final BlockPos respawnPos,
                                        final ServerLevel level, final boolean keepAllPlayerData) {
        respawnLocation = null;
        respawnBed = respawnBlock;

        final boolean respawnListened = listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList());

        if (!respawnListened && !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return false;
        }

        Location location = new Location(player.getLevel().getWorld(), player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot);
        respawnLocation = location;

        if (!respawnListened) {
            return false;
        }

        final boolean anchor = respawnBlock && respawnPos != null
                && level.getBlockState(respawnPos).is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR);
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                respawnBlock && !anchor,
                anchor,
                // Paper と同じくエンドから戻るときだけ END_PORTAL(1.18.2 の API に RespawnReason は無い)
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        final ServerLevel target = ((CraftWorld) changed.getWorld()).getHandle();

        if (target != player.getLevel()) {
            player.setLevel(target);
        }

        player.moveTo(changed.getX(), changed.getY(), changed.getZ(), changed.getYaw(), changed.getPitch());
        respawnLocation = changed;

        return true;
    }

// ShifuEvents.playerRespawn @1.16.1..1.16.4
    /**
     * PlayerRespawnEvent。vanilla が新しい ServerPlayer をリスポーン先へ置いた直後。
     * 行き先が変えられたら、新しい ServerPlayer をその世界と位置へ動かして true を返す。
     *
     * <p>寝床・アンカーの判定は Paper と同じ(湧く所が見つかれば寝床、そのブロックがアンカーならアンカー)。
     * リスポーンアンカーの残量は vanilla が先に減らしている(Paper は行き先が変わらなかったときだけ減らす)。
     *
     *
     * @param respawnBlock vanilla が寝床かアンカーか強制のスポーン地点に湧く所を見つけたか
     * @param level 湧く世界(見つからなければオーバーワールド)
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     * @return 行き先を変えたか
     */
    public static boolean playerRespawn(final ServerPlayer player, final boolean respawnBlock, final BlockPos respawnPos,
                                        final ServerLevel level, final boolean keepAllPlayerData) {
        respawnLocation = null;
        respawnBed = respawnBlock;

        final boolean respawnListened = listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList());

        if (!respawnListened && !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return false;
        }

        Location location = new Location(player.getLevel().getWorld(), player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot);
        respawnLocation = location;

        if (!respawnListened) {
            return false;
        }

        final boolean anchor = respawnBlock && respawnPos != null
                && level.getBlockState(respawnPos).is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR);
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                respawnBlock && !anchor,
                anchor);
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        final ServerLevel target = ((CraftWorld) changed.getWorld()).getHandle();

        if (target != player.getLevel()) {
            player.setLevel(target);
        }

        player.moveTo(changed.getX(), changed.getY(), changed.getZ(), changed.getYaw(), changed.getPitch());
        respawnLocation = changed;

        return true;
    }

// ShifuEvents.playerRespawn @1.15..1.15.2
    /**
     * PlayerRespawnEvent。vanilla が新しい ServerPlayer をリスポーン先へ置いた直後。
     * 行き先が変えられたら、新しい ServerPlayer をその世界と位置へ動かして true を返す。
     *
     * <p>寝床の判定は Paper と同じ(湧く所が見つかれば寝床)。
     *
     *
     * @param respawnBlock vanilla が寝床か強制のスポーン地点に湧く所を見つけたか
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     * @return 行き先を変えたか
     */
    public static boolean playerRespawn(final ServerPlayer player, final boolean respawnBlock, final boolean keepAllPlayerData) {
        respawnLocation = null;
        respawnBed = respawnBlock;

        final boolean respawnListened = listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList());

        if (!respawnListened && !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return false;
        }

        Location location = new Location(player.getLevel().getWorld(), player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot);
        respawnLocation = location;

        if (!respawnListened) {
            return false;
        }

        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                respawnBlock);
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        final ServerLevel target = ((CraftWorld) changed.getWorld()).getHandle();

        if (target != player.getLevel()) {
            // 1.15.2 は世界を dimension と ServerPlayerGameMode にも持つ。vanilla の teleportTo と同じに替える
            player.dimension = target.dimension.getType();
            player.setLevel(target);
            player.gameMode.setLevel(target);
        }

        player.moveTo(changed.getX(), changed.getY(), changed.getZ(), changed.getYaw(), changed.getPitch());
        respawnLocation = changed;

        return true;
    }

// ShifuEvents.playerRespawn @..1.14.4
    /**
     * PlayerRespawnEvent。vanilla が新しい ServerPlayer をリスポーン先へ置いた直後。
     * 行き先が変えられたら、新しい ServerPlayer をその世界と位置へ動かして true を返す。
     *
     * <p>寝床の判定は Paper と同じ(湧く所が見つかれば寝床)。
     *
     *
     * @param respawnBlock vanilla が寝床か強制のスポーン地点に湧く所を見つけたか
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     * @return 行き先を変えたか
     */
    public static boolean playerRespawn(final ServerPlayer player, final boolean respawnBlock, final boolean keepAllPlayerData) {
        respawnLocation = null;
        respawnBed = respawnBlock;

        final boolean respawnListened = listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList());

        if (!respawnListened && !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return false;
        }

        Location location = new Location(player.getLevel().getWorld(), player.x, player.y, player.z, player.yRot, player.xRot);
        respawnLocation = location;

        if (!respawnListened) {
            return false;
        }

        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                respawnBlock);
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        final ServerLevel target = ((CraftWorld) changed.getWorld()).getHandle();

        if (target != player.getLevel()) {
            // 1.15.2 は世界を dimension と ServerPlayerGameMode にも持つ。vanilla の teleportTo と同じに替える
            player.dimension = target.dimension.getType();
            player.setLevel(target);
            player.gameMode.setLevel(target);
        }

        player.moveTo(changed.getX(), changed.getY(), changed.getZ(), changed.getYaw(), changed.getPitch());
        respawnLocation = changed;

        return true;
    }

// ShifuEvents.playerPostRespawn @1.20..1.20.6
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * 位置は PlayerRespawnEvent のあとの行き先(窒息を避ける持ち上げの前)、寝床の判定は {@link #playerRespawn} と同じ。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player, final boolean keepAllPlayerData) {
        final Location location = respawnLocation;
        respawnLocation = null;
        final ServerLevel from = before.serverLevel();

        if (from != player.serverLevel() && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (location == null || !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(player.getBukkitEntity(), location, respawnBed).callEvent();
    }

// ShifuEvents.playerPostRespawn @..1.19.4
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * 位置は PlayerRespawnEvent のあとの行き先(窒息を避ける持ち上げの前)、寝床の判定は {@link #playerRespawn} と同じ。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player, final boolean keepAllPlayerData) {
        final Location location = respawnLocation;
        respawnLocation = null;
        final ServerLevel from = before.getLevel();

        if (from != player.getLevel() && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (location == null || !listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(player.getBukkitEntity(), location, respawnBed).callEvent();
    }

// ShifuEvents.playerChangedWorld @..1.21.1
    /** 別の世界へ移ったあと。Paper は {@code teleport(transition)} の末尾で発火する。 */
    public static void playerChangedWorld(final ServerPlayer player, final ServerLevel oldLevel) {
        if (!listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), oldLevel.getWorld()).callEvent();
    }

// ShifuEvents.playerRespawn @1.21
    /**
     * リスポーン先。vanilla が寝床・リスポーンアンカー・既定から決めた直後。
     *
     * <p>Paper と同じ位置で発火する。変えられていなければ false を返し、
     * 呼ぶ側は vanilla が決めたものをそのまま使う。変えられたら true を返し、
     * 呼ぶ側は {@link #changedRespawn} で作り直した行き先を受け取る(戻り値で渡して
     * 局所変数に受けると、公式の {@code respawn} にもある DimensionTransition の
     * MixinExtras {@code @Local} の候補が 2 つになる)。
     *
     * <p>リスポーンアンカーの残量は vanilla が先に減らしている。
     * Paper は行き先が変わらなかったときだけ減らすが、その順序は vanilla と違う。
     *
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     *
     * <p>読んだ位置(Paper 1.21): Paper-Server の net/minecraft/server/level/ServerPlayer.java
     * (findRespawnPositionAndUseSpawnBlock)
     */
    public static boolean playerRespawn(final ServerPlayer player, final net.minecraft.world.level.portal.DimensionTransition vanilla,
                                        final boolean keepAllPlayerData) {
        if (!listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList())) {
            return false;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!vanilla.missingRespawnBlock()) {
            // 1.21 は RespawnConfig が無く、次元と位置を別に持つ
            final BlockPos respawnPos = player.getRespawnPosition();
            final ServerLevel level = respawnPos == null
                    ? null
                    : player.level().getServer().getLevel(player.getRespawnDimension());

            if (level != null) {
                final net.minecraft.world.level.block.Block block =
                        level.getBlockState(respawnPos).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        final Location location = CraftLocation.toBukkit(
                vanilla.pos(), vanilla.newLevel().getWorld(), vanilla.yRot(), vanilla.xRot());
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                bed,
                anchor,
                // 1.21 の API のコンストラクタは寝床が無くなったかを受けない
                // (読んだ位置: Paper-API HEAD:src/main/java/org/bukkit/event/player/PlayerRespawnEvent.java:39)
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH,
                // 1.21 の API はフラグの組を受ける。Paper と同じくエンドから戻るときだけ END_PORTAL
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        changedRespawn = new net.minecraft.world.level.portal.DimensionTransition(
                ((CraftWorld) changed.getWorld()).getHandle(),
                CraftLocation.toVec3D(changed),
                vanilla.speed(),
                changed.getYaw(),
                changed.getPitch(),
                vanilla.missingRespawnBlock(),
                vanilla.postDimensionTransition());

        return true;
    }

// ShifuEvents.playerRespawn @1.21.1
    /**
     * リスポーン先。vanilla が寝床・リスポーンアンカー・既定から決めた直後。
     *
     * <p>Paper と同じ位置で発火する。変えられていなければ false を返し、
     * 呼ぶ側は vanilla が決めたものをそのまま使う。変えられたら true を返し、
     * 呼ぶ側は {@link #changedRespawn} で作り直した行き先を受け取る(戻り値で渡して
     * 局所変数に受けると、公式の {@code respawn} にもある DimensionTransition の
     * MixinExtras {@code @Local} の候補が 2 つになる)。
     *
     * <p>リスポーンアンカーの残量は vanilla が先に減らしている。
     * Paper は行き先が変わらなかったときだけ減らすが、その順序は vanilla と違う。
     *
     * @param keepAllPlayerData エンドから戻るとき true。理由の区別に使う
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/server/level/ServerPlayer.java
     * (findRespawnPositionAndUseSpawnBlock)
     */
    public static boolean playerRespawn(final ServerPlayer player, final net.minecraft.world.level.portal.DimensionTransition vanilla,
                                        final boolean keepAllPlayerData) {
        if (!listening(org.bukkit.event.player.PlayerRespawnEvent.getHandlerList())) {
            return false;
        }

        boolean bed = false;
        boolean anchor = false;

        if (!vanilla.missingRespawnBlock()) {
            // 1.21.1 は RespawnConfig が無く、次元と位置を別に持つ
            final BlockPos respawnPos = player.getRespawnPosition();
            final ServerLevel level = respawnPos == null
                    ? null
                    : player.level().getServer().getLevel(player.getRespawnDimension());

            if (level != null) {
                final net.minecraft.world.level.block.Block block =
                        level.getBlockState(respawnPos).getBlock();
                bed = block instanceof net.minecraft.world.level.block.BedBlock;
                anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
            }
        }

        final Location location = CraftLocation.toBukkit(
                vanilla.pos(), vanilla.newLevel().getWorld(), vanilla.yRot(), vanilla.xRot());
        final org.bukkit.event.player.PlayerRespawnEvent event = new org.bukkit.event.player.PlayerRespawnEvent(
                player.getBukkitEntity(),
                location,
                bed,
                anchor,
                // 1.21.1 の API のコンストラクタは寝床が無くなったかを受けない
                // (読んだ位置: Paper-API HEAD:src/main/java/org/bukkit/event/player/PlayerRespawnEvent.java:39)
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH,
                // 1.21.1 の API はフラグの組を受ける。Paper と同じくエンドから戻るときだけ END_PORTAL
                keepAllPlayerData
                        ? com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder()
                                .add(org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag.END_PORTAL)
                        : com.google.common.collect.ImmutableSet.<org.bukkit.event.player.PlayerRespawnEvent.RespawnFlag>builder());
        event.callEvent();

        final Location changed = event.getRespawnLocation();

        if (changed.equals(location)) {
            return false;
        }

        changedRespawn = new net.minecraft.world.level.portal.DimensionTransition(
                ((CraftWorld) changed.getWorld()).getHandle(),
                CraftLocation.toVec3D(changed),
                vanilla.speed(),
                changed.getYaw(),
                changed.getPitch(),
                vanilla.missingRespawnBlock(),
                vanilla.postDimensionTransition());

        return true;
    }

// ShifuEvents.changedRespawn @1.21..1.21.1
    private static net.minecraft.world.level.portal.DimensionTransition changedRespawn;

// ShifuEvents.changedRespawn @1.21..1.21.1
    /** {@link #playerRespawn} が true を返したときの、作り直した行き先。 */
    public static net.minecraft.world.level.portal.DimensionTransition changedRespawn() {
        final net.minecraft.world.level.portal.DimensionTransition transition = changedRespawn;
        changedRespawn = null;

        return transition;
    }

// ShifuEvents.playerRespawned @1.21..1.21.1
    /**
     * リスポーンで新しい {@link ServerPlayer} が出来て、vanilla が古いものから
     * 状態を写した直後。
     *
     * <p>Bukkit の {@code Player} は同じものを使い続ける。CraftBukkit は
     * エンティティを作り直さないので、プラグインは持っている参照が
     * リスポーン後も生きている前提で書かれている。vanilla は作り直すので、
     * 古い側の {@code CraftPlayer} を新しい方へ付け替える。
     *
     * <p>死亡イベントが {@code keepInventory} や経験値の扱いを決めていたら、
     * vanilla が写さなかった分をここで写す(Paper の {@code reset()} と同じ結果)。
     */
    public static void playerRespawned(final ServerPlayer old, final ServerPlayer fresh, final boolean keepAllPlayerData) {
        final org.bukkit.craftbukkit.entity.CraftPlayer craft = old.getBukkitEntity();
        craft.setHandle(fresh);
        fresh.shifuAdoptBukkitEntity(craft);

        if (!old.shifuDeathEvent) {
            return;
        }

        old.shifuDeathEvent = false;

        // vanilla が transferInventoryXpAndScore で写した条件。写していなければ補う
        final boolean transferred = keepAllPlayerData
                || fresh.serverLevel().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY)
                || old.isSpectator();

        if (transferred) {
            return;
        }

        // keepInventory なら全部、そうでなければ getItemsToKeep の分だけが古い方の持ち物に残っている
        // (playerDeath が戻している)。どちらも写す。keepInventory のときだけ写していたので、
        // getItemsToKeep に足した物は古い ServerPlayer と一緒に消えていた。何も残っていなければ
        // 古い方も空なので、写しても新しい方は空のまま。
        fresh.getInventory().replaceWith(old.getInventory());
        fresh.getInventory().selected = old.getInventory().selected;

        if (old.keepLevel) {
            fresh.experienceLevel = old.experienceLevel;
            fresh.totalExperience = old.totalExperience;
            fresh.experienceProgress = old.experienceProgress;
        } else {
            fresh.experienceLevel = old.newLevel;
            fresh.totalExperience = old.newTotalExp;
            fresh.experienceProgress = 0.0F;
            fresh.giveExperiencePoints(old.newExp);
        }
    }

// ShifuEvents.playerPostRespawn @1.21
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドの判定は Paper と同じく、死んで戻ったときに湧いた所のブロックがベッドか。
     * 位置は湧いた位置を渡す。Paper 1.21 は null を渡していて(1.21.1 で直った)、プラグインが位置を読むと落ちる。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player,
                                         final net.minecraft.world.level.portal.DimensionTransition respawn, final boolean keepAllPlayerData) {
        final ServerLevel from = before.serverLevel();
        final ServerLevel level = player.serverLevel();

        if (from != level && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        // Paper 1.21 は湧いた位置(行き先)のブロックが BEDS で、湧く所を失っていなければベッドとする
        final boolean bed = !keepAllPlayerData && !respawn.missingRespawnBlock()
                && respawn.newLevel().getBlockState(BlockPos.containing(respawn.pos())).is(net.minecraft.tags.BlockTags.BEDS);

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(
                player.getBukkitEntity(),
                CraftLocation.toBukkit(respawn.pos(), respawn.newLevel().getWorld(), respawn.yRot(), respawn.xRot()),
                bed).callEvent();
    }

// ShifuEvents.playerPostRespawn @1.21.1
    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドの判定は Paper 1.21.1 と同じく、死んで戻ったときに湧いた所のブロックがベッドか。
     *
     */
    public static void playerPostRespawn(final ServerPlayer before, final ServerPlayer player,
                                         final net.minecraft.world.level.portal.DimensionTransition respawn, final boolean keepAllPlayerData) {
        final ServerLevel from = before.serverLevel();
        final ServerLevel level = player.serverLevel();

        if (from != level && listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), from.getWorld()).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent.getHandlerList())) {
            return;
        }

        // Paper 1.21.1 は湧いた位置(行き先)のブロックが BEDS で、湧く所を失っていなければベッドとする
        final boolean bed = !keepAllPlayerData && !respawn.missingRespawnBlock()
                && respawn.newLevel().getBlockState(BlockPos.containing(respawn.pos())).is(net.minecraft.tags.BlockTags.BEDS);

        new com.destroystokyo.paper.event.player.PlayerPostRespawnEvent(
                player.getBukkitEntity(),
                CraftLocation.toBukkit(respawn.pos(), respawn.newLevel().getWorld(), respawn.yRot(), respawn.xRot()),
                bed).callEvent();
    }

// ShifuEvents.placeState @1.21..1.21.1
    /**
     * 控えた状態をそのフラグで置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 より前の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && state.getWorldHandle().setBlock(state.getPosition(), state.getHandle(), flags);
    }

// ShifuEvents.blockFormOverTime @1.20.4..
    /**
     * BlockFormEvent(銅などが時間で変わる)。vanilla の置く行の前で呼ぶ。登録があれば次の状態をここで求め、
     * Paper と同じく置く前に出して、取り消されなければ置く(CraftEventFactory.handleBlockFormEvent)。
     * 次の状態を求めるのはここか vanilla の行のどちらか 1 度だけ。
     *
     * @return ここで済ませたか(true なら vanilla の行を走らせない)。登録が無ければ false
     */
    public static boolean blockFormOverTime(final net.minecraft.world.level.block.ChangeOverTimeBlock<?> block,
                                            final net.minecraft.world.level.block.state.BlockState state,
                                            final net.minecraft.server.level.ServerLevel level, final BlockPos pos,
                                            final net.minecraft.util.RandomSource random) {
        if (!listening(org.bukkit.event.block.BlockFormEvent.getHandlerList())) {
            return false;
        }

        block.getNextState(state, level, pos, random).ifPresent(next ->
                org.bukkit.craftbukkit.event.CraftEventFactory.handleBlockFormEvent(level, pos, next, 3));

        return true;
    }

// ShifuEvents.blockFormOverTime @1.17..1.20.2
    /**
     * BlockFormEvent(銅などが時間で変わる)。vanilla の置く行の前で呼ぶ。登録があれば次の状態をここで求め、
     * Paper と同じく置く前に出して、取り消されなければ置く(CraftEventFactory.handleBlockFormEvent)。
     * 次の状態を求めるのはここか vanilla の行のどちらか 1 度だけ。
     *
     * @return ここで済ませたか(true なら vanilla の行を走らせない)。登録が無ければ false
     */
    public static boolean blockFormOverTime(final net.minecraft.world.level.block.ChangeOverTimeBlock<?> block,
                                            final net.minecraft.world.level.block.state.BlockState state,
                                            final net.minecraft.server.level.ServerLevel level, final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockFormEvent.getHandlerList())) {
            return false;
        }

        block.getNext(state).ifPresent(next ->
                org.bukkit.craftbukkit.event.CraftEventFactory.handleBlockFormEvent(level, pos, next, 3));

        return true;
    }

// ShifuEvents.blockSource @1.21.4..
    /**
     * ブロックからの被害の DamageSource に元のブロックを持たせる(EntityDamageByBlockEvent にするため。Paper の .eventBlockDamager と同じ)。
     * 登録が無ければ渡されたものをそのまま返す。
     */
    public static net.minecraft.world.damagesource.DamageSource blockSource(final net.minecraft.world.damagesource.DamageSource source,
                                                                           final net.minecraft.world.level.LevelAccessor level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return source;
        }

        return source.eventBlockDamager(level, pos);
    }

// ShifuEvents.blockSource @1.20.4..1.21.3
    /**
     * ブロックからの被害の DamageSource に元のブロックを持たせる(EntityDamageByBlockEvent にするため。Paper の .directBlock と同じ)。
     * 登録が無ければ渡されたものをそのまま返す。
     */
    public static net.minecraft.world.damagesource.DamageSource blockSource(final net.minecraft.world.damagesource.DamageSource source,
                                                                           final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return source;
        }

        return source.directBlock(level, pos);
    }

// ShifuEvents.blockDamager @..1.20.2
    /**
     * CraftEventFactory.blockDamage を置く(EntityDamageByBlockEvent の元のブロック)。CraftBukkit と同じく hurt の前に置き、
     * 終わったら null, null で戻す。登録が無ければ置かない(戻すのはいつでも)。
     */
    public static void blockDamager(final net.minecraft.world.level.LevelAccessor level, final BlockPos pos) {
        if (pos == null) {
            CraftEventFactory.blockDamage = null;
            return;
        }

        if (listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            CraftEventFactory.blockDamage = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        }
    }

// ShifuEvents.entityDamager @..1.20.2
    /**
     * CraftEventFactory.entityDamage を置く(EntityDamageByEntityEvent の元の実体)。CraftBukkit と同じく hurt の前に置き、
     * 終わったら null で戻す。登録が無ければ置かない(戻すのはいつでも)。
     */
    public static void entityDamager(final Entity damager) {
        if (damager == null) {
            CraftEventFactory.entityDamage = null;
            return;
        }

        if (listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            CraftEventFactory.entityDamage = damager;
        }
    }

// ShifuEvents.beginDeathDrops @1.20.2..1.21.1
    /**
     * 生き物が死んで落とし物を出す直前。登録が無ければ null で vanilla のまま。
     */
    public static List<net.minecraft.world.entity.Entity.DefaultDrop> beginDeathDrops() {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return null;
        }

        capture = new DeathCapture(capture);

        return capture.drops;
    }

// ShifuEvents.beginDeathDrops @..1.20.1
    /**
     * 生き物が死んで落とし物を出す直前。登録が無ければ null で vanilla のまま。
     */
    public static List<net.minecraft.world.entity.item.ItemEntity> beginDeathDrops() {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return null;
        }

        capture = new DeathCapture(capture);

        return capture.drops;
    }

// ShifuEvents.entityDeath @1.20.6..1.21.1
    /**
     * EntityDeathEvent。vanilla が落とし物と経験値を出し終えた直後(控えから世界へ出す)。
     * 取り消されたら蘇生はせず、落とし物と経験値を vanilla のとおり出す。
     *
     * <p>ゾンビが村人をゾンビ村人に変えた死亡({@link #killedEntity} から呼ぶ)も蘇生しない。ここに来たときは
     * vanilla の {@code killedEntity} が変身を済ませている。Paper は取り消されると {@code killedEntity} を呼ばないので、
     * 村人は変身せずに生き返る。変身のあとでは、出し済みの EntityTransformEvent と湧きのイベント、感染の音、
     * 変身を決めた乱数を戻せない。
     *
     * <p>ただし登録があれば、ゾンビが村人を殺した死亡(村人がゾンビ村人に変わりうるもの)は {@link #infectionDeathEvent} が
     * die の頭で出し、取り消されたら村人を生き返らせる(Paper と同じく変身しない)。取り消されなかったその死亡が
     * このあとここに来たときは、イベントを出さない。落とし物と経験値はイベントのすぐあとに出し終えているので、ここで捕まえた分は捨てる。
     */
    public static void entityDeath(final LivingEntity victim,
                                   final net.minecraft.world.damagesource.DamageSource source,
                                   final List<net.minecraft.world.entity.Entity.DefaultDrop> drops) {
        if (drops == null) {
            return;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return;
        }

        final int experience = current.experience();
        if (infectionFired == victim) {
            infectionFired = null;

            return;
        }

        final org.bukkit.event.entity.EntityDeathEvent event = new org.bukkit.event.entity.EntityDeathEvent(
                (org.bukkit.entity.LivingEntity) victim.getBukkitEntity(),
                new org.bukkit.craftbukkit.damage.CraftDamageSource(source), new io.papermc.paper.util.TransformingRandomAccessList<>( drops, net.minecraft.world.entity.Entity.DefaultDrop::stack, org.bukkit.craftbukkit.event.CraftEventFactory.FROM_FUNCTION),
                experience);
        org.bukkit.craftbukkit.event.CraftEventFactory.populateFields(victim, event);
        event.callEvent();

        if (event.isCancelled() && infectionVictim == victim) {
            infectionEvent = event;

            return;
        }

        if (event.isCancelled()) {
            dropAllItems(drops, victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
            releaseExperience(victim, current, experience);

            return;
        }

        victim.expToDrop = event.getDroppedExp();
        dropAllItems(drops, victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
        releaseExperience(victim, current, event.getDroppedExp());
    }

// ShifuEvents.entityDeath @1.20.2..1.20.5
    /**
     * EntityDeathEvent。vanilla が落とし物と経験値を出し終えた直後(控えから世界へ出す)。
     * 取り消されたら蘇生はせず、落とし物と経験値を vanilla のとおり出す。
     *
     * <p>ゾンビが村人をゾンビ村人に変えた死亡({@link #killedEntity} から呼ぶ)も蘇生しない。ここに来たときは
     * vanilla の {@code killedEntity} が変身を済ませている。Paper は取り消されると {@code killedEntity} を呼ばないので、
     * 村人は変身せずに生き返る。変身のあとでは、出し済みの EntityTransformEvent と湧きのイベント、感染の音、
     * 変身を決めた乱数を戻せない。
     *
     * <p>ただし登録があれば、ゾンビが村人を殺した死亡(村人がゾンビ村人に変わりうるもの)は {@link #infectionDeathEvent} が
     * die の頭で出し、取り消されたら村人を生き返らせる(Paper と同じく変身しない)。取り消されなかったその死亡が
     * このあとここに来たときは、イベントを出さない。落とし物と経験値はイベントのすぐあとに出し終えているので、ここで捕まえた分は捨てる。
     */
    public static void entityDeath(final LivingEntity victim,
                                   final List<net.minecraft.world.entity.Entity.DefaultDrop> drops) {
        if (drops == null) {
            return;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return;
        }

        final int experience = current.experience();
        if (infectionFired == victim) {
            infectionFired = null;

            return;
        }

        final org.bukkit.event.entity.EntityDeathEvent event = new org.bukkit.event.entity.EntityDeathEvent(
                (org.bukkit.entity.LivingEntity) victim.getBukkitEntity(),
                new io.papermc.paper.util.TransformingRandomAccessList<>( drops, net.minecraft.world.entity.Entity.DefaultDrop::stack, org.bukkit.craftbukkit.event.CraftEventFactory.FROM_FUNCTION),
                experience);
        org.bukkit.craftbukkit.event.CraftEventFactory.populateFields(victim, event);
        event.callEvent();

        if (event.isCancelled() && infectionVictim == victim) {
            infectionEvent = event;

            return;
        }

        if (event.isCancelled()) {
            dropAllItems(drops, victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
            releaseExperience(victim, current, experience);

            return;
        }

        victim.expToDrop = event.getDroppedExp();
        dropAllItems(drops, victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
        releaseExperience(victim, current, event.getDroppedExp());
    }

// ShifuEvents.entityDeath @1.19..1.20.1
    /**
     * EntityDeathEvent。vanilla が落とし物と経験値を出し終えた直後(控えから世界へ出す)。
     * 取り消されたら蘇生はせず、落とし物と経験値を vanilla のとおり出す。
     *
     * <p>ゾンビが村人をゾンビ村人に変えた死亡({@link #killedEntity} から呼ぶ)も蘇生しない。ここに来たときは
     * vanilla の {@code killedEntity} が変身を済ませている。Paper は取り消されると {@code killedEntity} を呼ばないので、
     * 村人は変身せずに生き返る。変身のあとでは、出し済みの EntityTransformEvent と湧きのイベント、感染の音、
     * 変身を決めた乱数を戻せない。
     *
     * <p>ただし登録があれば、ゾンビが村人を殺した死亡(村人がゾンビ村人に変わりうるもの)は {@link #infectionDeathEvent} が
     * die の頭で出し、取り消されたら村人を生き返らせる(Paper と同じく変身しない)。取り消されなかったその死亡が
     * このあとここに来たときは、イベントを出さない。落とし物と経験値はイベントのすぐあとに出し終えているので、ここで捕まえた分は捨てる。
     */
    public static void entityDeath(final LivingEntity victim,
                                   final List<net.minecraft.world.entity.item.ItemEntity> drops) {
        if (drops == null) {
            return;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return;
        }

        final int experience = current.experience();
        final List<org.bukkit.inventory.ItemStack> mirrors = new ArrayList<>(drops.size());

        for (final net.minecraft.world.entity.item.ItemEntity one : drops) {
            mirrors.add(CraftItemStack.asCraftMirror(one.getItem()));
        }

        if (infectionFired == victim) {
            infectionFired = null;

            return;
        }

        final org.bukkit.event.entity.EntityDeathEvent event = new org.bukkit.event.entity.EntityDeathEvent(
                (org.bukkit.entity.LivingEntity) victim.getBukkitEntity(),
                new ArrayList<>(mirrors),
                experience);
        org.bukkit.craftbukkit.event.CraftEventFactory.populateFields(victim, event);
        event.callEvent();

        if (event.isCancelled() && infectionVictim == victim) {
            infectionEvent = event;

            return;
        }

        if (event.isCancelled()) {
            dropAllItems(drops, mirrors, mirrors, victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
            releaseExperience(victim, current, experience);

            return;
        }

        victim.expToDrop = event.getDroppedExp();
        dropAllItems(drops, mirrors, event.getDrops(), victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
        releaseExperience(victim, current, event.getDroppedExp());
    }

// ShifuEvents.entityDeath @..1.18.2
    /**
     * EntityDeathEvent。vanilla が落とし物と経験値を出し終えた直後(控えから世界へ出す)。
     * 取り消されたら蘇生はせず、落とし物と経験値を vanilla のとおり出す。
     */
    public static void entityDeath(final LivingEntity victim,
                                   final List<net.minecraft.world.entity.item.ItemEntity> drops) {
        if (drops == null) {
            return;
        }

        final DeathCapture current = endCapture(drops);

        if (current == null) {
            return;
        }

        final int experience = current.experience();
        final List<org.bukkit.inventory.ItemStack> mirrors = new ArrayList<>(drops.size());

        for (final net.minecraft.world.entity.item.ItemEntity one : drops) {
            mirrors.add(CraftItemStack.asCraftMirror(one.getItem()));
        }

        final org.bukkit.event.entity.EntityDeathEvent event = new org.bukkit.event.entity.EntityDeathEvent(
                (org.bukkit.entity.LivingEntity) victim.getBukkitEntity(),
                new ArrayList<>(mirrors),
                experience);
        org.bukkit.craftbukkit.event.CraftEventFactory.populateFields(victim, event);
        event.callEvent();

        if (event.isCancelled()) {
            dropAllItems(drops, mirrors, mirrors, victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
            releaseExperience(victim, current, experience);

            return;
        }

        victim.expToDrop = event.getDroppedExp();
        dropAllItems(drops, mirrors, event.getDrops(), victim.getBukkitEntity().getWorld(), victim.getBukkitEntity().getLocation());
        releaseExperience(victim, current, event.getDroppedExp());
    }

// ShifuEvents.infectionVictim @1.19..1.21.1
    /** {@link #infectionDeath} が控えた村人、捕まえている落とし物、死ぬ前の装備。{@link #infectionDeathEvent} が使う。 */
    private static LivingEntity infectionVictim;
// ShifuEvents.infectionDrops @1.20.2..1.21.1
    private static List<net.minecraft.world.entity.Entity.DefaultDrop> infectionDrops;
// ShifuEvents.infectionDrops @1.19..1.20.1
    private static List<net.minecraft.world.entity.item.ItemEntity> infectionDrops;
// ShifuEvents.infectionEquipment @1.19..1.21.1
    private static net.minecraft.world.item.ItemStack[] infectionEquipment;

// ShifuEvents.infectionEvent @1.19..1.21.1
    /** {@link #entityDeath} が {@link #infectionVictim} のイベントを返すフィールド。取り消されたときだけ入る。 */
    private static org.bukkit.event.entity.EntityDeathEvent infectionEvent;

// ShifuEvents.infectionFired @1.19..1.21.1
    /** {@link #infectionDeathEvent} が出し終えた村人。このあと vanilla の道で {@link #entityDeath} に来ても、もう出さない。 */
    private static LivingEntity infectionFired;

// ShifuEvents.infectionDeath @1.20..1.21.1
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 1 段目。vanilla の {@code die} の頭。
     * ゾンビの {@code killedEntity} は村人をゾンビ村人に変えることがある。Paper はイベントを {@code killedEntity} と
     * die の頭の処理(awardKillScore、stopSleeping、名前付きの死亡のログなど)より前に出し、取り消されたらどれもしない。
     * 同じ順にするため、変身を試す死亡(殺した側がゾンビ、死んだのが村人、難易度がノーマルかハード)だけ、
     * ここで装備を控えて落とし物を捕まえ始める。呼び手はこのあと {@code dropAllDeathLoot} を呼んで
     * {@link #infectionDeathEvent} を呼ぶ。
     *
     *
     * @return 捕まえ始めたか。登録が無ければ false
     */
    public static boolean infectionDeath(final LivingEntity victim, final net.minecraft.world.entity.Entity killer) {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return false;
        }

        if (!(killer instanceof net.minecraft.world.entity.monster.Zombie) || !(victim instanceof net.minecraft.world.entity.npc.Villager)
                || victim.level().getDifficulty() != net.minecraft.world.Difficulty.NORMAL
                && victim.level().getDifficulty() != net.minecraft.world.Difficulty.HARD) {
            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();
        infectionEquipment = new net.minecraft.world.item.ItemStack[slots.length];

        for (int i = 0; i < slots.length; i++) {
            infectionEquipment[i] = victim.getItemBySlot(slots[i]);
        }

        infectionVictim = victim;
        infectionDrops = beginDeathDrops();

        return true;
    }

// ShifuEvents.infectionDeath @1.19..1.19.4
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 1 段目。vanilla の {@code die} の頭。
     * ゾンビの {@code killedEntity} は村人をゾンビ村人に変えることがある。Paper はイベントを {@code killedEntity} と
     * die の頭の処理(awardKillScore、stopSleeping、名前付きの死亡のログなど)より前に出し、取り消されたらどれもしない。
     * 同じ順にするため、変身を試す死亡(殺した側がゾンビ、死んだのが村人、難易度がノーマルかハード)だけ、
     * ここで装備を控えて落とし物を捕まえ始める。呼び手はこのあと {@code dropAllDeathLoot} を呼んで
     * {@link #infectionDeathEvent} を呼ぶ。
     *
     *
     * @return 捕まえ始めたか。登録が無ければ false
     */
    public static boolean infectionDeath(final LivingEntity victim, final net.minecraft.world.entity.Entity killer) {
        if (!listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return false;
        }

        if (!(killer instanceof net.minecraft.world.entity.monster.Zombie) || !(victim instanceof net.minecraft.world.entity.npc.Villager)
                || victim.level.getDifficulty() != net.minecraft.world.Difficulty.NORMAL
                && victim.level.getDifficulty() != net.minecraft.world.Difficulty.HARD) {
            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();
        infectionEquipment = new net.minecraft.world.item.ItemStack[slots.length];

        for (int i = 0; i < slots.length; i++) {
            infectionEquipment[i] = victim.getItemBySlot(slots[i]);
        }

        infectionVictim = victim;
        infectionDrops = beginDeathDrops();

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.20.6
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.20.6): Paper-Server@17a604cf7 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005、取り消されなかったら装備を外す: Paper-Server@17a604cf7 src/main/java/net/minecraft/world/entity/LivingEntity.java:1771,1861
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21): Paper-Server@15d8c54da src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1014、取り消されなかったら装備を外す: Paper-Server@15d8c54da src/main/java/net/minecraft/world/entity/LivingEntity.java:1791,1872
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.21.1
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1016、取り消されなかったら装備を外す: Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:1791,1872
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim,
                                              final net.minecraft.world.damagesource.DamageSource source) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, source, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.20.2
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.20.2): Paper-Server@5fcded562 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:979、取り消されなかったら装備を外す: Paper-Server@5fcded562 src/main/java/net/minecraft/world/entity/LivingEntity.java:1743,1833
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.20.4
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.20.4): Paper-Server@2a3a710ac src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1005、取り消されなかったら装備を外す: Paper-Server@2a3a710ac src/main/java/net/minecraft/world/entity/LivingEntity.java:1751,1841
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.20.5
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.20.5): Paper-Server@0d7eef2d7 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1004、取り消されなかったら装備を外す: Paper-Server@0d7eef2d7 src/main/java/net/minecraft/world/entity/LivingEntity.java:1777,1867
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.Entity.DefaultDrop> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.19
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.19): Paper-Server@bb5013d4e src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:891、取り消されなかったら装備を外す: Paper-Server@bb5013d4e src/main/java/net/minecraft/world/entity/LivingEntity.java:1655,1742
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.19.1
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:891、取り消されなかったら装備を外す: Paper-Server@9e796c70a src/main/java/net/minecraft/world/entity/LivingEntity.java:1655,1742
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.19.2
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.19.2): Paper-Server@4d7b9a645 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:892、取り消されなかったら装備を外す: Paper-Server@4d7b9a645 src/main/java/net/minecraft/world/entity/LivingEntity.java:1673,1760
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.19.3
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.19.3): Paper-Server@42f369ca8 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:893、取り消されなかったら装備を外す: Paper-Server@42f369ca8 src/main/java/net/minecraft/world/entity/LivingEntity.java:1674,1761
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.19.4
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.19.4): Paper-Server@d24de6212 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:911、取り消されなかったら装備を外す: Paper-Server@d24de6212 src/main/java/net/minecraft/world/entity/LivingEntity.java:1663,1750
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.20
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.20): Paper-Server@83ffe88a0 src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:911、取り消されなかったら装備を外す: Paper-Server@83ffe88a0 src/main/java/net/minecraft/world/entity/LivingEntity.java:1715,1805
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDeathEvent @1.20.1
    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこのバージョンでは変身しても出す)。
     * 装備は外したままにする(Paper も取り消されなかったら外す)。
     *
     * <p>落とし物をすぐ出す所(Paper 1.20.1): Paper-Server@72ea7217f src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:942、取り消されなかったら装備を外す: Paper-Server@72ea7217f src/main/java/net/minecraft/world/entity/LivingEntity.java:1705,1795
     *
     * @return 取り消されたか。true なら呼び手は die を抜ける
     */
    public static boolean infectionDeathEvent(final LivingEntity victim) {
        if (infectionVictim != victim) {
            return false;
        }

        final List<net.minecraft.world.entity.item.ItemEntity> drops = infectionDrops;
        final net.minecraft.world.item.ItemStack[] equipment = infectionEquipment;
        infectionDrops = null;
        infectionEquipment = null;
        infectionEvent = null;
        entityDeath(victim, drops);
        infectionVictim = null;

        final org.bukkit.event.entity.EntityDeathEvent cancelled = infectionEvent;
        infectionEvent = null;

        if (cancelled == null) {
            infectionFired = victim;

            return false;
        }

        final net.minecraft.world.entity.EquipmentSlot[] slots = net.minecraft.world.entity.EquipmentSlot.values();

        for (int i = 0; i < slots.length; i++) {
            if (!equipment[i].isEmpty() && victim.getItemBySlot(slots[i]).isEmpty()) {
                victim.setItemSlot(slots[i], equipment[i], true);
            }
        }

        victim.setHealth((float) cancelled.getReviveHealth());

        return true;
    }

// ShifuEvents.infectionDropped @1.19..1.21.1
    /**
     * 取り消されなかった死亡で、vanilla の die が {@code dropAllDeathLoot} をもう一度呼ぶ直前(変身しなかったとき)。
     * {@link #infectionDeathEvent} が出し終えた村人なら true を返し、呼び手(entity.rules の rule)に飛ばさせる。
     * Paper は {@code dropAllDeathLoot} をイベントの前に 1 回だけ呼ぶ。2 回目の落とし物と経験値は捕まえて捨てていたが、
     * 装備を落とすかの乱数と戦利品の表の乱数(データパックで村人の表に中身を足したとき)をもう一度引き、
     * 2 回目に当たった装備を外していた。登録が無ければ {@link #infectionFired} は null で false。
     *
     */
    public static boolean infectionDropped(final LivingEntity victim) {
        return infectionFired == victim;
    }

// ShifuEvents.killedEntity @1.20.6..1.21.1
    /**
     * EntityDeathEvent(殺した側の {@code killedEntity} が false を返した死亡。ゾンビが村人をゾンビ村人に変えたとき)。
     * vanilla の {@code die} は {@code killedEntity} が true のときだけ {@code dropAllDeathLoot} を呼ぶので、
     * {@link #entityDeath} の差し込みを通らない。Paper は EntityDeathEvent を {@code killedEntity} より前に出すので出る。
     * 落とし物は vanilla が出さないので空で出す。
     * 取り消しによる蘇生はしない({@link #entityDeath} と同じ)。
     *
     *
     * @return {@code killedEntity} の値をそのまま
     */
    public static boolean killedEntity(final boolean killed,
                                       final LivingEntity victim,
                                       final net.minecraft.world.damagesource.DamageSource source) {
        if (killed || !listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return killed;
        }

        entityDeath(victim, source, beginDeathDrops());

        return killed;
    }

// ShifuEvents.killedEntity @1.19..1.20.5
    /**
     * EntityDeathEvent(殺した側の {@code killedEntity} が false を返した死亡。ゾンビが村人をゾンビ村人に変えたとき)。
     * vanilla の {@code die} は {@code killedEntity} が true のときだけ {@code dropAllDeathLoot} を呼ぶので、
     * {@link #entityDeath} の差し込みを通らない。Paper は EntityDeathEvent を {@code killedEntity} より前に出すので出る。
     * 落とし物は vanilla が出さないので空で出す。
     * 取り消しによる蘇生はしない({@link #entityDeath} と同じ)。
     *
     *
     * @return {@code killedEntity} の値をそのまま
     */
    public static boolean killedEntity(final boolean killed,
                                       final LivingEntity victim) {
        if (killed || !listening(org.bukkit.event.entity.EntityDeathEvent.getHandlerList())) {
            return killed;
        }

        entityDeath(victim, beginDeathDrops());

        return killed;
    }

// ShifuEvents.signInWorld @1.17..
    /** 看板が世界に入っているか。CraftSign は世界に無い写しに setText する(Paper は level が null なら送らない)。 */
    public static boolean signInWorld(final net.minecraft.world.level.Level level) {
        return level != null;
    }

// ShifuEvents.blockDrops @1.21.3..
    private static List<net.minecraft.world.entity.item.ItemEntity> blockDrops;

// ShifuEvents.blockDropArm @1.21.3..
    /**
     * BlockDropItemEvent の控えを始める。{@code playerDestroy} の直前。
     * Paper は落とし物を世界に入れる前に押さえて通ったものだけ入れる。Shifu は vanilla のとおり先に入れて、あとで発火し、外されたものだけ消す。
     *
     * @return 壊す前のブロックの様子。登録が無ければ null
     */
    public static org.bukkit.block.BlockState blockDropArm(final ServerLevel level, final BlockPos pos,
            final net.minecraft.world.level.block.state.BlockState state,
            final net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (!listening(org.bukkit.event.block.BlockDropItemEvent.getHandlerList())) {
            blockDrops = null;

            return null;
        }

        blockDrops = new java.util.ArrayList<>();

        return org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level.getWorld(), pos, state, blockEntity);
    }

// ShifuEvents.blockDropFire @1.21.3..
    /** BlockDropItemEvent。落とし物が出そろった直後。プラグインが並びから外した分は消す。 */
    public static void blockDropFire(final ServerLevel level, final BlockPos pos,
                                     final org.bukkit.block.BlockState state, final ServerPlayer player) {
        final List<net.minecraft.world.entity.item.ItemEntity> dropped = blockDrops;
        blockDrops = null;

        if (dropped == null || dropped.isEmpty()) {
            return;
        }

        final List<org.bukkit.entity.Item> items = new java.util.ArrayList<>();

        for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
            items.add((org.bukkit.entity.Item) one.getBukkitEntity());
        }

        final org.bukkit.event.block.BlockDropItemEvent event = new org.bukkit.event.block.BlockDropItemEvent(
                CraftBlock.at(level, pos), state, player.getBukkitEntity(), items);

        if (!event.callEvent()) {
            for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
                one.discard();
            }

            return;
        }

        for (final net.minecraft.world.entity.item.ItemEntity one : dropped) {
            if (!items.contains(one.getBukkitEntity())) {
                one.discard();
            }
        }
    }

// ShifuEvents.worldInit @..1.21.1
    /** WorldInitEvent。起動時の世界を作った直後(Paper は initWorld で出す)。 */
    public static void worldInit(final net.minecraft.server.level.ServerLevel level) {
        if (listening(org.bukkit.event.world.WorldInitEvent.getHandlerList())) {
            new org.bukkit.event.world.WorldInitEvent(level.getWorld()).callEvent();
        }
    }

// ShifuEvents.lavaSource @1.20.4..
    /** 溶岩の被害の元のブロック。Paper は {@code lastLavaContact} を渡す。触れた場所がまだ無ければ vanilla の式のまま。 */
    public static net.minecraft.world.damagesource.DamageSource lavaSource(final net.minecraft.world.damagesource.DamageSource source,
                                                                           final net.minecraft.world.entity.Entity entity) {
        return entity.shifuLastLavaContact == null ? source : blockSource(source, entity.level(), entity.shifuLastLavaContact);
    }

// ShifuEvents.worldInit @1.21.3..
    /** WorldInitEvent。起動時の世界を作った直後(Paper は initWorld で出す)。 */
    public static void worldInit(final net.minecraft.server.level.ServerLevel level) {
        if (listening(org.bukkit.event.world.WorldInitEvent.getHandlerList())) {
            new org.bukkit.event.world.WorldInitEvent(level.getWorld()).callEvent();
        }
    }

// ShifuEvents.worldLoad @1.21.3
    /** WorldLoadEvent。起動時の世界を読み終えた直後(Paper は loadLevel で世界ごとに出す)。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 1.21.3):
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:347(LEVEL_STEM の for の中で levels に入れる)
        //   work/CraftBukkit/nms-patches/net/minecraft/server/MinecraftServer.patch:355-358(getAllLevels() の順に WorldLoadEvent)
        final java.util.List<net.minecraft.server.level.ServerLevel> levels = new java.util.ArrayList<>();

        for (final net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<net.minecraft.server.level.ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final net.minecraft.server.level.ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final net.minecraft.server.level.ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }

// ShifuEvents.worldLoad @1.21.4..
    /** WorldLoadEvent。起動時の世界を読み終えた直後(Paper は loadLevel で世界ごとに出す)。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(ネザーとエンドの順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        final java.util.List<net.minecraft.server.level.ServerLevel> levels = new java.util.ArrayList<>();

        for (final net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }

        final java.util.List<net.minecraft.server.level.ServerLevel> order = new java.util.ArrayList<>();

        for (final org.bukkit.World world : org.bukkit.Bukkit.getWorlds()) {
            final net.minecraft.server.level.ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();

            if (levels.remove(level)) {
                order.add(level);
            }
        }

        order.addAll(levels);

        for (final net.minecraft.server.level.ServerLevel level : order) {
            new org.bukkit.event.world.WorldLoadEvent(level.getWorld()).callEvent();
        }
    }

// ShifuEvents.tntPrimeLegacy @1.21.5..
    /**
     * Paper の古い TNTPrimeEvent({@code com.destroystokyo.paper.event.block})。Paper は FireBlock で、Bukkit の TNTPrimeEvent とは別に出す。
     *
     *
     * @return 点火してよいか
     */
    public static boolean tntPrimeLegacy(final net.minecraft.world.level.Level level, final BlockPos pos,
                                         final com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason reason,
                                         final Entity entity) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        if (new com.destroystokyo.paper.event.block.TNTPrimeEvent(org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                reason, entity == null ? null : entity.getBukkitEntity()).callEvent()) {
            return true;
        }

        // 置いておいた新しい TNTPrimeEvent の理由を外す(prime を呼ばないので、残ると次の prime で使われる)
        primeCause = null;
        primeEntity = null;
        primeBlock = null;
        return false;
    }

// ShifuEvents.tntPrimeLegacy @1.19.4..1.21.1
    /**
     * Paper の古い TNTPrimeEvent({@code com.destroystokyo.paper.event.block})。Paper は FireBlock で、Bukkit の TNTPrimeEvent とは別に出す。
     *
     * <p>読んだ位置: Paper-Server の HEAD:src/main/java/net/minecraft/world/level/block/FireBlock.java(checkBurnOut)
     *
     * @return 点火してよいか
     */
    public static boolean tntPrimeLegacy(final net.minecraft.world.level.Level level, final BlockPos pos,
                                         final com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason reason,
                                         final Entity entity) {
        if (!listening(com.destroystokyo.paper.event.block.TNTPrimeEvent.getHandlerList())) {
            return true;
        }

        if (new com.destroystokyo.paper.event.block.TNTPrimeEvent(org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                reason, entity == null ? null : entity.getBukkitEntity()).callEvent()) {
            return true;
        }

        return false;
    }

// ShifuEvents.DataFixTypes @26.2..
    /** AsyncServerDataFixerRemoveBlockEntityEvent に渡す PDC の型の登録(Paper は RemoveBlockEntityTagFix のフィールドに持つ)。最初に使うときに作る。 */
    private static final class DataFixTypes {
        private static final org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry REGISTRY =
                new org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry();
    }

// ShifuEvents.dataFixerRemove @26.2..
    /**
     * AsyncServerDataFixerRemoveBlockEntityEvent。古いチャンクを読むとき、データ変換(RemoveBlockEntityTagFix)がブロックエンティティを
     * 消す直前。世界は変換の文脈(__context)から取る。Paper は自分で文脈に足した level_identifier を読むが、
     * vanilla の文脈には dimension しか無いので、無ければ dimension を使う(vanilla の世界では同じ値)。
     * 世界・位置が読めなければ出さない(Paper と同じ)。
     *
     *
     * @param dropped vanilla がこのブロックエンティティを消すか
     */
    public static void dataFixerRemove(final com.mojang.datafixers.Typed<?> chunk, final com.mojang.datafixers.Typed<?> blockEntity,
                                       final String id, final boolean dropped) {
        if (!dropped || !listening(io.papermc.paper.event.server.AsyncServerDataFixerRemoveBlockEntityEvent.getHandlerList())) {
            return;
        }

        final java.util.Optional<? extends com.mojang.serialization.Dynamic<?>> context = chunk.write().result()
                .map(data -> data.get(net.minecraft.util.datafix.fixes.ChunkHeightAndBiomeFix.DATAFIXER_CONTEXT_TAG).orElseEmptyMap());
        if (context.isEmpty()) {
            return;
        }

        java.util.Optional<String> level = context.get().get("level_identifier").asString().result();
        if (level.isEmpty()) {
            level = context.get().get("dimension").asString().result();
        }
        if (level.isEmpty()) {
            return;
        }

        final java.util.Optional<? extends com.mojang.serialization.Dynamic<?>> data = blockEntity.write().result();
        if (data.isEmpty()) {
            return;
        }

        final java.util.Optional<Number> x = data.get().get("x").asNumber().result();
        final java.util.Optional<Number> y = data.get().get("y").asNumber().result();
        final java.util.Optional<Number> z = data.get().get("z").asNumber().result();
        if (x.isEmpty() || y.isEmpty() || z.isEmpty()) {
            return;
        }

        final org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer container =
                new org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer(DataFixTypes.REGISTRY);
        if (data.get().get("PublicBukkitValues").orElseEmptyMap().convert(net.minecraft.nbt.NbtOps.INSTANCE).getValue()
                instanceof final net.minecraft.nbt.CompoundTag tag) {
            container.putAll(tag);
        }

        new io.papermc.paper.event.server.AsyncServerDataFixerRemoveBlockEntityEvent(
                net.kyori.adventure.key.Key.key(level.get()),
                net.kyori.adventure.key.Key.key(id),
                io.papermc.paper.math.Position.block(x.get().intValue(), y.get().intValue(), z.get().intValue()),
                container).callEvent();
    }

// ShifuEvents.interactBlockLeft @1.17..1.21.1
    /**
     * PlayerInteractEvent(ブロックへの左クリック。壊し始め)。vanilla の権限判定のあと、クリエイティブの即時破壊より前(Paper と同じ位置)。
     * 権限で触れない場所でも出す(呼ぶ側は結果を使わない。Paper と同じ)。
     *
     *
     * @return 続けてよいか
     */
    public static boolean interactBlockLeft(final ServerPlayer player, final BlockPos pos, final net.minecraft.core.Direction direction) {
        leftItemDenied = false;

        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerInteractEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.LEFT_CLICK_BLOCK, pos, direction,
                player.getInventory().getSelected(), net.minecraft.world.InteractionHand.MAIN_HAND);
        leftItemDenied = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;

        return !event.isCancelled();
    }

// ShifuEvents.interactBlockLeft @..1.16.5
    /**
     * PlayerInteractEvent(ブロックへの左クリック。壊し始め)。vanilla の権限判定のあと、クリエイティブの即時破壊より前(Paper と同じ位置)。
     * 権限で触れない場所でも出す(呼ぶ側は結果を使わない。Paper と同じ)。
     *
     *
     * @return 続けてよいか
     */
    public static boolean interactBlockLeft(final ServerPlayer player, final BlockPos pos, final net.minecraft.core.Direction direction) {
        leftItemDenied = false;

        if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.player.PlayerInteractEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent(
                player, org.bukkit.event.block.Action.LEFT_CLICK_BLOCK, pos, direction,
                player.inventory.getSelected(), net.minecraft.world.InteractionHand.MAIN_HAND);
        leftItemDenied = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;

        return !event.isCancelled();
    }

// ShifuEvents.leftItemDenied @..1.21.1
    /** {@link #interactBlockLeft} が出したイベントで、手の物の使用が DENY にされたか。出さなければ false。 */
    private static boolean leftItemDenied;

// ShifuEvents.leftItemDenied @1.20.2..1.21.1
    /**
     * 左クリックで壊し始めるとき、ブロックを叩いたあと(BlockDamageEvent の前)。{@link #interactBlockLeft} の
     * イベントで手の物の使用が DENY なら、Paper と同じくそこで抜ける。
     *
     * @return 抜けるか
     */
    public static boolean leftItemDenied() {
        final boolean denied = leftItemDenied;
        leftItemDenied = false;

        return denied;
    }

// ShifuEvents.leftItemDenied @1.20..1.20.1
    /**
     * 左クリックで壊し始めるとき、ブロックを叩いたあと(BlockDamageEvent の前)。{@link #interactBlockLeft} の
     * イベントで手の物の使用が DENY なら、Paper と同じくそこで抜ける(即時に壊れる強さだったときはブロックを送り直す)。
     *
     * @return 抜けるか
     */
    public static boolean leftItemDenied(final ServerPlayer player, final BlockPos pos, final float progress) {
        if (!leftItemDenied) {
            return false;
        }

        leftItemDenied = false;

        if (progress > 1.0F) {
            final net.minecraft.world.level.Level level = player.level();
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        }

        return true;
    }

// ShifuEvents.leftItemDenied @1.19..1.19.4
    /**
     * 左クリックで壊し始めるとき、ブロックを叩いたあと(BlockDamageEvent の前)。{@link #interactBlockLeft} の
     * イベントで手の物の使用が DENY なら、Paper と同じくそこで抜ける(即時に壊れる強さだったときはブロックを送り直す)。
     *
     * @return 抜けるか
     */
    public static boolean leftItemDenied(final ServerPlayer player, final BlockPos pos, final float progress) {
        if (!leftItemDenied) {
            return false;
        }

        leftItemDenied = false;

        if (progress > 1.0F) {
            final net.minecraft.world.level.Level level = player.level;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        }

        return true;
    }

// ShifuEvents.leftItemDenied @..1.18.2
    /**
     * 左クリックで壊し始めるとき、ブロックを叩いたあと(BlockDamageEvent の前)。{@link #interactBlockLeft} の
     * イベントで手の物の使用が DENY なら、Paper と同じくそこで抜ける(即時に壊れる強さだったときはブロックを送り直す)。
     *
     * @return 抜けるか
     */
    public static boolean leftItemDenied(final ServerPlayer player, final BlockPos pos, final float progress) {
        if (!leftItemDenied) {
            return false;
        }

        leftItemDenied = false;

        if (progress > 1.0F) {
            final net.minecraft.world.level.Level level = player.level;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
        }

        return true;
    }

// ShifuEvents.leftClickResync @1.20..1.20.1
    /**
     * 左クリックの PlayerInteractEvent が取り消されたとき。Paper と同じく、そのブロックと 6 方向の隣を送り直す。
     */
    public static void leftClickResync(final ServerPlayer player, final BlockPos pos) {
        final net.minecraft.world.level.Level level = player.level();

        for (final net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos.relative(dir), level.getBlockState(pos.relative(dir))));
        }

        player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
    }

// ShifuEvents.leftClickResync @1.19..1.19.4
    /**
     * 左クリックの PlayerInteractEvent が取り消されたとき。Paper と同じく、そのブロックと 6 方向の隣を送り直す。
     */
    public static void leftClickResync(final ServerPlayer player, final BlockPos pos) {
        final net.minecraft.world.level.Level level = player.level;

        for (final net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos.relative(dir), level.getBlockState(pos.relative(dir))));
        }

        player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
    }

// ShifuEvents.leftClickResync @..1.18.2
    /**
     * 左クリックの PlayerInteractEvent が取り消されたとき。Paper と同じく、そのブロックと 6 方向の隣を送り直す。
     */
    public static void leftClickResync(final ServerPlayer player, final BlockPos pos) {
        final net.minecraft.world.level.Level level = player.level;

        for (final net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos.relative(dir)));
        }

        player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(level, pos));
    }
}
