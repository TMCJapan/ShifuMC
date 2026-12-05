// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import io.papermc.paper.adventure.PaperAdventure;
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
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftLocation;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

/**
 * Bukkit のイベントを vanilla の処理から発火する。
 *
 * <p><b>条件:</b> そのイベントに登録が無ければ発火しない。発火しないとき、
 * 実行される命令列は vanilla と同一になる。プラグインを入れていないサーバーが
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
 * ここでは vanilla の行をそのままにして、前後に差し込む形で同じ位置に発火する。
 * それぞれの制約は {@code docs/backlog/events-partial.txt}。
 *
 * <p>参照した API の位置(Paper 26.2):
 * <ul>
 *   <li>{@code paper-api org/bukkit/event/HandlerList.java:203} getRegisteredListeners</li>
 *   <li>{@code paper-api org/bukkit/event/Event.java:44} callEvent</li>
 *   <li>{@code paper-api org/bukkit/event/block/BlockBreakEvent.java:38} 構築子</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerJoinEvent.java:24,41} 構築子と joinMessage</li>
 *   <li>{@code paper-api org/bukkit/event/player/PlayerQuitEvent.java:37,53} 構築子と quitMessage</li>
 *   <li>{@code paper-server org/bukkit/craftbukkit/block/CraftBlock.java:78} at</li>
 *   <li>{@code paper-server io/papermc/paper/adventure/PaperAdventure.java:174,200} 相互変換</li>
 *   <li>{@code paper-server net/minecraft/server/players/PlayerList.java:721} broadcastSystemMessage</li>
 *   <li>{@code paper-server net/minecraft/server/level/ServerLevel.java:1303} getServer</li>
 * </ul>
 */
public final class ShifuEvents {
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
     * 仕事が増える。ここで先に見て、無ければ vanilla の命令列のまま通す。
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

    /**
     * {@code addDuringTeleport} の addEntity の前。次元を移る個体は新しく湧いたものではないので、
     * 間の addEntity ではスポーンのイベントを出さない。Paper は理由 null で addEntity を呼んで飛ばしている
     * (SPIGOT-6415)。出していたときは、取り消されると doEntityAddEventCalling が discard し、
     * 移る前の個体はもう消えているので、ポータルを抜けた MOB・アイテム・トロッコ・エンダーパールが
     * どこにも残らなかった。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/server/level/ServerLevel.java:1641-1652,1704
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

    /**
     * 1 回の設置で 2 つ目以降に置かれる場所の控え。ベッド・扉・背の高い草。
     *
     * <p>{@code BlockMultiPlaceEvent} は {@code BlockPlaceEvent} の派生なので、
     * 登録の判定は同じ {@link #blockPlaceListening()} で足りる。
     */
    private static final List<org.bukkit.block.BlockState> multiPlaced = new ArrayList<>();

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

    /**
     * 取り消されたとき、2 つ目以降に置いた分を控えへ戻す。
     *
     * <p>旗は {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE}。{@code UPDATE_ALL} で
     * 戻すと形の更新が隣へ届き、まだ残っている下半分が {@code updateShape} で
     * 空気になって {@code destroyBlock(pos, true)} でドロップまで出る。
     * 手持ちは {@code FAIL} のまま減らないので、取り消すたびにブロックが増えていた。
     *
     * <p>読んだ位置: Paper-Server src/main/java/org/bukkit/craftbukkit/block/CraftBlock.java:214
     * ({@code setTypeAndData} の {@code applyPhysics=false})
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


    // ------------------------------------------------------------ エンティティ

    /**
     * 体力の回復。
     *
     * <p><b>登録が無ければ null を返す。</b> 呼ぶ側は null のとき vanilla の
     * 行をそのまま通す。Paper はここで vanilla の {@code setHealth} を
     * 書き換えるが、Shifu は vanilla の行を残したまま前後で分岐する。
     *
     * <p>理由は常に {@code CUSTOM}。vanilla の {@code heal} には理由を運ぶ
     * 引数が無く、Paper は呼び出し側の署名を増やして渡している。
     */
    public static EntityRegainHealthEvent entityRegainHealth(final LivingEntity entity, final float amount) {
        if (!listening(EntityRegainHealthEvent.getHandlerList())) {
            return null;
        }

        final EntityRegainHealthEvent event = new EntityRegainHealthEvent(
                entity.getBukkitEntity(), amount, EntityRegainHealthEvent.RegainReason.CUSTOM);
        event.callEvent();

        return event;
    }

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

    /**
     * ServerTickEndEvent。{@code tickServer} の集計の直前。
     * 終わりの時刻をここで取る。呼ぶ側で局所変数に置くと、公式の {@code tickServer} にも
     * long があるので MixinExtras の {@code @Local long} の候補が増える。
     *
     * <p>読んだ位置: Paper-Server src/main/java/net/minecraft/server/MinecraftServer.java:1609(paper Patched)
     */
    public static void serverTickEnd(final int tickCount, final long tickStart, final long nextTickTimeNanos) {
        final long endTime = System.nanoTime();
        new com.destroystokyo.paper.event.server.ServerTickEndEvent(
                tickCount, (double) (endTime - tickStart) / 1000000D, nextTickTimeNanos - endTime).callEvent();
    }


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

    /** 控えた {@code ExperienceOrb.award} の 1 回分。 */
    private record Award(net.minecraft.world.phys.Vec3 pos, int value) {
    }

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

    private static DeathCapture capture;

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

    /** 控えを閉じて返す。渡された落とし物の控えと食い違っていたら、それが見つかるまで戻す。 */
    private static DeathCapture endCapture(final List<net.minecraft.world.entity.Entity.DefaultDrop> drops) {
        DeathCapture current = capture;

        while (current != null && current.drops != drops) {
            current = current.previous;
        }

        capture = current == null ? null : current.previous;

        return current;
    }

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


    /** {@link #entityDamageBefore} が発火して、まだ {@code actuallyHurt} に渡していないイベントと、その相手。 */
    private static org.bukkit.event.entity.EntityDamageEvent pendingDamage;
    private static LivingEntity pendingDamaged;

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
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/world/entity/LivingEntity.java(hurt)、
     * CraftEventFactory.callNonLivingEntityDamageEvent(名前に反して中身は生死を問わない)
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
     * <p>参照した位置(Paper 26.2):
     * {@code paper-server src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1315}
     */
    public static FoodLevelChangeEvent foodLevelChange(
            final net.minecraft.world.entity.player.Player player, final int level) {
        if (!listening(FoodLevelChangeEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callFoodLevelChangeEvent(player, level);
    }

    /** 取り消された爆発。{@code ServerLevel.explode} が続きの告知を飛ばすために見る。 */



    // ------------------------------------------------------------ プレイヤー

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

    /**
     * 退出。
     *
     * <p>参加と同じで、取り消せないがメッセージは差し替えられる。
     */
    public static boolean playerQuit(final ServerPlayer player, final Component message) {
        // PlayerKickEvent で抜けたなら QuitReason.KICKED、退出の文を変えられていればそれを使う(Paper と同じ)。
        // 読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/server/players/PlayerList.java(remove)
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

    // ------------------------------------------------------------ 移動


    // ------------------------------------------------------------ 移動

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

        // PlayerJumpEvent(生成した規則)と PlayerFailMoveEvent も、接続が控えている直前の位置を from に使う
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

    /**
     * PlayerList.respawn の restoreFrom の代わり。CraftBukkit の respawn は新しい ServerPlayer を作らず
     * 同じオブジェクトを使い回すので、vanilla の {@code restoreFrom(自分)} は
     * {@code recipeBook.copyOverData(自分)} で states を clear してから読んで NPE になる
     * (CraftBukkit はその 1 行をコメントアウトしている。Shifu は vanilla の行を触らない)。
     * 同じオブジェクトなら欄の写しは全部 no-op なので、効果のある 5 つだけを行う。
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

    // ------------------------------------------------------------ テレポート

    /** 次に {@code connection.teleport} を通る相手のうち、発火しないもの。 */
    private static ServerPlayer silentTeleport;

    // ------------------------------------------------------------ randomTeleport とコーラスフルーツ

    /** {@link #chorusAttempt} が置いた、試している相手と理由。{@link #chorusStop} が取り消しの印を立てる。 */
    private static java.lang.ref.WeakReference<Entity> chorusEntity;

    private static TeleportCause chorusReason;

    private static boolean chorusBroken;

    /**
     * コーラスフルーツが randomTeleport を呼ぶ直前。試す相手と理由を置く。
     * Paper は randomTeleport に理由を渡し、プレイヤーなら PlayerTeleportEvent の理由にする。登録が無ければ何もしない。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/item/ChorusFruitItem.java:43
     */
    public static void chorusAttempt(final Entity user, final TeleportCause reason) {
        if (!listening(PlayerTeleportEvent.getHandlerList())
                && !listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return;
        }

        chorusEntity = new java.lang.ref.WeakReference<>(user);
        chorusReason = reason;
    }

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

    /** randomTeleport のイベントが取り消された。{@link #chorusAttempt} が置いた相手なら、繰り返しを抜ける印を立てる。 */
    static void chorusStop(final Entity entity) {
        if (chorusEntity == null || chorusEntity.get() != entity) {
            return;
        }

        chorusBroken = true;
    }

    /**
     * randomTeleport の中で、vanilla がプレイヤーを動かす connection.teleport では発火しない印を置く。
     * Paper は行き先を確かめるあいだ setPos で動かすだけで、PlayerTeleportEvent は確かめが通ったあと 1 回だけ出す
     * ({@link #randomTeleportPlayer})。登録が無ければ何もしない。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:4293
     */
    public static void randomTeleportSilent(final net.minecraft.world.entity.LivingEntity entity) {
        if (!(entity instanceof ServerPlayer) || !listening(PlayerTeleportEvent.getHandlerList())) {
            return;
        }

        silentTeleport = (ServerPlayer) entity;
    }

    /**
     * PlayerTeleportEvent(randomTeleport のプレイヤー。コーラスフルーツなど)。行き先を確かめたあと。
     * Paper は元の位置にいる状態で connection.teleport(..., 理由) から出し、取り消されたら移さない。
     * 通ればイベントの行き先へ internalTeleport で移す(Paper の connection.teleport も同じ)。
     * 取り消されたとき、back が true なら元の位置(getFrom)へ internalTeleport して、元の位置の packet を送る
     * (Paper の connection.teleport も同じ)。26.3 で使う。26.2 以下は呼び手の vanilla が元の位置へ teleportTo するので false。
     * 理由は {@link #chorusAttempt} が置いたもの。置かれていなければ UNKNOWN(Paper の 4 引数の randomTeleport と同じ)。
     * 取り消されたら {@link #chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:4293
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

    /** 行き先を変えられた {@code teleportTo(ServerLevel, ...)} の、入れ子の呼び出しの相手。 */
    private static ServerPlayer suppressTransition;

    /**
     * 呼び出し側が先に置いた理由。vanilla の署名には理由を運ぶ引数が無い。
     *
     * <p>相手は弱い参照で持つ。コーラスフルーツは理由を置いたあと {@code randomTeleport} が
     * 失敗するとテレポートが起きないので、次に誰かがテレポートするまで、退出した
     * ServerPlayer もこの欄に残った。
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

    /** 置かれた理由を読んで消す。その相手のものでなければ UNKNOWN。 */
    private static TeleportCause takeCause(final ServerPlayer player) {
        final TeleportCause placed = causeEntity != null && causeEntity.get() == player ? cause : null;
        causeEntity = null;
        cause = null;

        return placed != null ? placed : TeleportCause.UNKNOWN;
    }

    // ------------------------------------------------------------ エンダーパール

    /** {@link #pearlLanding} が通したプレイヤーと、変えられた行き先(変わらなければ null)。 */
    private static ServerPlayer pearlPlayer;
    private static Location pearlTo;

    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側は 3 つとも飛ばす。通ったら、続く vanilla の転移では出さない。
     * 行き先が変えられたら、{@link #pearlMove} が vanilla の転移の代わりにその場所へ 1 回で動かす。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/projectile/ThrownEnderpearl.java(onHit)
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

    /**
     * パールの転移の文の前。{@link #pearlLanding} が通したプレイヤーなら、続く vanilla の転移では出さない印を付ける。
     * 行き先が変えられていなければ true を返し、呼ぶ側は vanilla の転移へ進む。変えられていたら、その場所へ出さずに動かして
     * false を返し、呼ぶ側は vanilla の転移の文を飛ばす(Paper と同じく 1 回で動かす)。
     * 動かすのは vanilla と同じく changeDimension(行き先だけ差し替える)。
     * パールと同じ世界にいれば、別の世界を指されても {@link #pearlLanding} が今の世界に戻してある(Paper 1.21.1 と同じ)。
     * 別の世界から投げたパールなら、Paper と同じく指された世界へ移す。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/projectile/ThrownEnderpearl.java(onHit)、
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

    /**
     * パールの着地の終わり。出さずに済ませた印と、転移の規則が置いた理由を外す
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

    /**
     * PlayerTeleportEvent(同じ世界の中)。vanilla の {@code connection.teleport(x, y, z, yaw, pitch, flags)} の先頭。
     *
     * <p>Paper はこのメソッドに理由の引数を足した版で発火し、動かすのは internalTeleport に任せている。
     * その版は shim として入っているので、登録があればそちらへ渡して、呼ぶ側は vanilla の本体を飛ばす。
     * 渡した先の internalTeleport(hand)が発火しない印を付けて vanilla の版を呼び直すので、
     * 2 回目はここを素通りして vanilla の本体が動かす。
     * 動かす前と後が同じ場所なら発火しない(SPIGOT-5171。Paper の版の中で見ている)。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/server/network/ServerGamePacketListenerImpl.java:1657-1694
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
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/server/level/ServerPlayer.java:2409-2416、
     * src/main/java/org/bukkit/craftbukkit/entity/CraftPlayer.java:1396-1490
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






    /** {@link #playerChangeDimension} が作り直した行き先(取り消しは null)。 */
    private static net.minecraft.world.level.portal.DimensionTransition redirectDimension;

    /**
     * PlayerTeleportEvent(別の世界へ)と PlayerTeleportEndGatewayEvent(end gateway。同じ世界の中)。
     * {@code ServerPlayer.changeDimension} の入口。門・エンダーパールで次元を移るときはここを通る。
     *
     * <p>Paper 1.21.1 と同じく動かす前に出す。同じ世界の中で end gateway でなければ何もしない
     * (中の {@code connection.teleport} で出る)。{@code teleportTo(ServerLevel, ...)} から来たときは
     * {@link #playerTeleportWorld} が出し終えているので出さない。取り消されたら null を返し、
     * 呼ぶ側は何もせずに抜ける(Paper と同じ)。行き先を変えられたら作り直した行き先を返し、
     * 呼ぶ側は {@link #playerChangeDimensionRedirected} で自分を呼び直す(呼び直しでは出さない)。
     * どちらでも、この先の {@code connection.teleport} では出さない。
     *
     * <p>理由は置かれていればそれ(エンダーパール)、無ければ通っている門から決める
     * (Paper は門ごとに DimensionTransition に理由を持たせている)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/server/level/ServerPlayer.java(changeDimension)、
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
                    // エンドから出る門は Paper もリスポーン先の決め方を通すので、理由が UNKNOWN のまま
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

    /**
     * PlayerRespawnEvent(END_PORTAL)。クレジットを見たプレイヤーがエンドの出口の門を通るとき、
     * vanilla がリスポーン先を決めた直後(Paper 1.21.1 と同じ。PlayerList.respawn は通らない)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/level/block/EndPortalBlock.java(getPortalDestination)
     *
     * @return 行き先。変えられていなければ渡されたもの
     */
    public static net.minecraft.world.level.portal.DimensionTransition endExitRespawn(final net.minecraft.world.level.portal.DimensionTransition transition, final ServerPlayer player) {
        return playerRespawn(player, transition, true) ? changedRespawn() : transition;
    }

    /** {@link #playerChangeDimension} が渡されたものと違う値を返したときに呼ぶ。取り消しなら null、変わったなら呼び直した結果。 */
    public static Entity playerChangeDimensionRedirected(final ServerPlayer player) {
        final net.minecraft.world.level.portal.DimensionTransition changed = redirectDimension;
        redirectDimension = null;

        return changed == null ? null : player.changeDimension(changed);
    }

    // ------------------------------------------------------------ チャット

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
     * <p>参照した位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:1709}
     */
    public static boolean playerChat(final net.minecraft.server.MinecraftServer server, final ServerPlayer player,
                                     final net.minecraft.network.chat.PlayerChatMessage message) {
        new io.papermc.paper.adventure.ChatProcessor(server, player, message, false).process();

        return false;
    }

    // ------------------------------------------------------------ インベントリ

    /** 直前に発火したときに開いていた画面。イベントの中で閉じられたかを見る。 */
    private static net.minecraft.world.inventory.AbstractContainerMenu clickedMenu;


    /** イベントの中で別の画面が開かれていなければ true(SPIGOT-1224)。 */
    public static boolean containerKept(final ServerPlayer player,
                                        final org.bukkit.event.inventory.InventoryClickEvent event) {
        return event == null || player.containerMenu == clickedMenu;
    }

    /** クリックの処理が済んだあと。作業台と鍛冶台は中身を送り直す(Paper と同じ)。 */
    public static void afterInventoryClick(final ServerPlayer player,
                                           final org.bukkit.event.inventory.InventoryClickEvent event) {
        if (event instanceof org.bukkit.event.inventory.CraftItemEvent
                || event instanceof org.bukkit.event.inventory.SmithItemEvent) {
            player.containerMenu.sendAllDataToRemote();
        }
    }


    // ------------------------------------------------------------ 死亡とリスポーン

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

    // ------------------------------------------------------------ ブロックの変化

    /**
     * ブロックを置き換える直前の控え。登録が無ければ null。
     *
     * <p>Paper は {@code handleBlockGrowEvent} などで「発火して、通ったら置く」に
     * 作り変える。Shifu は vanilla の {@code setBlock} をそのまま走らせ、
     * 置いたあとに発火して、取り消されたときだけこの控えに戻す。
     * 世界生成の途中({@code WorldGenRegion})では Paper と同じく発火しない。
     *
     * <p>規則は {@code tools/make_block_events.py} が Paper のパッチから出す。
     */
    public static org.bukkit.craftbukkit.block.CraftBlockState blockChangeBefore(
            final net.minecraft.world.level.LevelAccessor level, final BlockPos pos, final HandlerList handlers) {
        if (!(level instanceof net.minecraft.world.level.Level) || !listening(handlers)) {
            return null;
        }

        return org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
    }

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

    // ------------------------------------------------------------ クリック



    /** 右クリックのうち、手に持った物の使用だけが拒まれたか。拒まれていれば手元を送り直す。 */
    /**
     * PlayerInteractEvent(ブロックへの右クリック)。{@code useItemOn} の先頭、
     * ブロックの状態を読んだ直後。登録が無ければ null を返し、呼ぶ側は vanilla のまま進む。
     *
     * <p>Paper は {@code firedInteract} などの欄に控えて packet 側の二重発火を避けるが、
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

    public static boolean interactItemAllowed(final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player) {
        if (event == null || event.useItemInHand() != org.bukkit.event.Event.Result.DENY) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();

        return false;
    }


    // ------------------------------------------------------------ ログイン

    private static final java.util.concurrent.atomic.AtomicInteger PRE_LOGIN_THREADS = new java.util.concurrent.atomic.AtomicInteger();



    private static java.net.InetAddress inetAddress(final java.net.SocketAddress address) {
        return address instanceof java.net.InetSocketAddress inet ? inet.getAddress() : java.net.InetAddress.getLoopbackAddress();
    }



    // ------------------------------------------------------------ TNT

    /**
     * TNTPrimeEvent。差し込みは {@code TntBlock.explode} を呼ぶ側ごとに置いてある。
     *
     * <p>1.20.6 の {@code explode} は真偽値を返さないので、その中で発火して取り消すと、
     * 呼び手の {@code removeBlock} / {@code setBlock(AIR)} が後から走って
     * TNT が何も残さずに消えた。呼び手の側なら、点かなかったときと同じところへ抜けられる。
     *
     * <p>主のブロック({@code getPrimingBlock})は渡さない。Paper はレッドストーンの
     * {@code sourcePos} を渡すが、onPlace と neighborChanged は差し込みのアンカーが
     * 同じ 2 行なので、片方だけ別の値にできない。
     *
     * <p>読んだ位置: Paper-Server
     * src/main/java/net/minecraft/world/level/block/TntBlock.java:52,68,83,128,163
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
                source, source == null ? BlockPos.containing(explosion.center()) : null)) {
            return true;
        }

        // クライアントは爆発の packet でこの位置を空気にしているので、送り直す
        level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), state,
                net.minecraft.world.level.block.Block.UPDATE_ALL);

        return false;
    }


    // ------------------------------------------------------------ ゲームモード・飛行・ベッド・食事

    private static ServerPlayer gameModePlayer;
    private static org.bukkit.event.player.PlayerGameModeChangeEvent.Cause gameModeCause;

    /** 次のゲームモード変更の理由を置く。CraftPlayer(PLUGIN)と /gamemode(COMMAND)から。 */
    public static void gameModeCause(final ServerPlayer player, final org.bukkit.event.player.PlayerGameModeChangeEvent.Cause cause) {
        if (!listening(org.bukkit.event.player.PlayerGameModeChangeEvent.getHandlerList())) {
            return;
        }

        gameModePlayer = player;
        gameModeCause = cause;
    }

    /**
     * PlayerGameModeChangeEvent。{@code changeGameModeForPlayer} の先頭、「同じモードなら何もしない」の
     * 判定の手前。同じモードなら発火せずに true(Paper は判定のあとで出すので、同じモードでは出ない)。
     * 判定の手前に置くのは、置かれた理由をどの経路でも消すため。判定のあとに置くと、同じモードへの
     * /gamemode や CraftPlayer.setGameMode で理由と ServerPlayer が欄に残った。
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


    // ------------------------------------------------------------ 爆発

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

        // Paper が Explosion の構築子で決めている既定の yield と同じ式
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

    // ------------------------------------------------------------ コンソール


    // ------------------------------------------------------------ 世界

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

    /** EntityAddToWorldEvent。世界に入り切った直後。 */
    public static void entityAddToWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityAddToWorldEvent(
                entity.getBukkitEntity(), level.getWorld()).callEvent();
    }

    /** EntityRemoveFromWorldEvent。世界から抜けた直後。 */
    public static void entityRemoveFromWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent(
                entity.getBukkitEntity(), level.getWorld()).callEvent();
    }


    // ------------------------------------------------------------ インベントリ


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



    /** WorldLoadEvent。世界を読み終えた直後。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(地獄と果ての順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 1.21.1):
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


    /** PaperServerListPingEvent に登録があるか。Paper の実装をそのまま呼ぶ。 */
    public static boolean paperListPingListening() {
        return listening(com.destroystokyo.paper.event.server.PaperServerListPingEvent.getHandlerList());
    }

    /** ServerListPingEvent に登録があるか。 */
    public static boolean serverListPingListening() {
        return listening(org.bukkit.event.server.ServerListPingEvent.getHandlerList());
    }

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


    /**
     * WorldGameRuleChangeEvent。{@code /gamerule} で値を変える直前。
     *
     * <p>新しい値は Brigadier の引数から文字にして渡す。Paper は
     * {@code setFromArgument} に鍵を足して中で出しているが、vanilla の署名は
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
        // Value は自分の鍵を知らないので、持ち主の表から引く。聞き手がいるときだけ通る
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


    // ------------------------------------------------------------ 壊したブロックの落とし物

    /** 壊したブロックから出た落とし物。控えている最中だけ入る。 */
    private static List<net.minecraft.world.entity.item.ItemEntity> blockDrops;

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

    /** ブロックがブロックを壊して出たもの。控えている最中だけ入る。 */
    private static List<net.minecraft.world.entity.Entity> brokenByBlock;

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


    // ------------------------------------------------------------ チャンクの entity

    /** EntitiesUnloadEvent を出してよい場面か。チャンクを外すときだけ立つ。 */
    private static boolean unloadingChunk;

    /**
     * チャンクを外す手続きの印。{@code processChunkUnload} の前後。
     *
     * <p>{@code storeChunkSections} は自動保存からも呼ばれる。Paper は引数を
     * 1 つ足して分けているが、Shifu は前後に印を置いて分ける。
     */
    public static void armEntitiesUnload(final boolean on) {
        unloadingChunk = on;
    }

    /**
     * EntitiesUnloadEvent。チャンクの entity を書き出す直前。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/entity/PersistentEntitySectionManager.java:251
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

    /**
     * EntitiesLoadEvent。チャンクの entity を読み込み終えた直後。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/entity/PersistentEntitySectionManager.java:318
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

    /**
     * ServerResourcesReloadedEvent。データパックの読み直しが終わったところ。
     *
     * <p>読み直しは別の担い手で走るので、終わってから main へ積み直して出す。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/server/MinecraftServer.java:2281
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

    /** 別の世界へ移ったあと。Paper は {@code teleport(transition)} の末尾で発火する。 */
    public static void playerChangedWorld(final ServerPlayer player, final ServerLevel oldLevel) {
        if (!listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), oldLevel.getWorld()).callEvent();
    }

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
                // 1.21.1 の API の構築子は寝床が無くなったかを受けない
                // (読んだ位置: Paper-API HEAD:src/main/java/org/bukkit/event/player/PlayerRespawnEvent.java:39)
                keepAllPlayerData
                        ? org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.END_PORTAL
                        : org.bukkit.event.player.PlayerRespawnEvent.RespawnReason.DEATH,
                // 1.21.1 の API は旗の組を受ける。Paper と同じくエンドから戻るときだけ END_PORTAL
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

    private static net.minecraft.world.level.portal.DimensionTransition changedRespawn;

    /** {@link #playerRespawn} が true を返したときの、作り直した行き先。 */
    public static net.minecraft.world.level.portal.DimensionTransition changedRespawn() {
        final net.minecraft.world.level.portal.DimensionTransition transition = changedRespawn;
        changedRespawn = null;

        return transition;
    }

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

    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドの判定は Paper 1.21.1 と同じく、死んで戻ったときに湧いた所のブロックがベッドか。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/server/players/PlayerList.java(respawn)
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

    /**
     * 控えた状態をその旗で置き直す。1.21.5 からの {@code CraftBlockState.place(int)} と同じ中身
     * (1.21.4 より前の CraftBlockState には無い)。
     */
    static boolean placeState(final org.bukkit.craftbukkit.block.CraftBlockState state, final int flags) {
        return state.isPlaced() && state.getWorldHandle().setBlock(state.getPosition(), state.getHandle(), flags);
    }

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

    /**
     * EntityDeathEvent。vanilla が落とし物と経験値を出し終えた直後(控えから世界へ出す)。
     * 取り消されたら蘇生はせず、落とし物と経験値を vanilla のとおり出す。
     *
     * <p>ゾンビが村人をゾンビ村人に変えた死亡({@link #killedEntity} から呼ぶ)も蘇生しない。ここに来たときは
     * vanilla の {@code killedEntity} が変身を済ませている。Paper は取り消されると {@code killedEntity} を呼ばないので、
     * 村人は変身せずに生き返る。変身のあとでは、出し済みの EntityTransformEvent と湧きのイベント、感染の音、
     * 変身を決めた乱数を戻せない。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:1810
     *
     * <p>ただし登録があれば、ゾンビが村人を殺した死亡(村人がゾンビ村人に変わりうるもの)は {@link #infectionDeathEvent} が
     * die の頭で出し、取り消されたら村人を生き返らせる(Paper と同じく変身しない)。取り消されなかったその死亡が
     * このあとここに来たときは、イベントを出さない。落とし物と経験値はイベントのすぐあとに出し終えているので、ここで捕まえた分は捨てる。
     * 読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:1781,1809,1810,1878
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

    /** {@link #infectionDeath} が控えた村人、捕まえている落とし物、死ぬ前の装備。{@link #infectionDeathEvent} が使う。 */
    private static LivingEntity infectionVictim;
    private static List<net.minecraft.world.entity.Entity.DefaultDrop> infectionDrops;
    private static net.minecraft.world.item.ItemStack[] infectionEquipment;

    /** {@link #entityDeath} が {@link #infectionVictim} のイベントを返す欄。取り消されたときだけ入る。 */
    private static org.bukkit.event.entity.EntityDeathEvent infectionEvent;

    /** {@link #infectionDeathEvent} が出し終えた村人。このあと vanilla の道で {@link #entityDeath} に来ても、もう出さない。 */
    private static LivingEntity infectionFired;

    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 1 段目。vanilla の {@code die} の頭。
     * ゾンビの {@code killedEntity} は村人をゾンビ村人に変えることがある。Paper はイベントを {@code killedEntity} と
     * die の頭の処理(awardKillScore、stopSleeping、名前付きの死亡のログなど)より前に出し、取り消されたらどれもしない。
     * 同じ順にするため、変身を試す死亡(殺した側がゾンビ、死んだのが村人、難易度がノーマルかハード)だけ、
     * ここで装備を控えて落とし物を捕まえ始める。呼び手はこのあと {@code dropAllDeathLoot} を呼んで
     * {@link #infectionDeathEvent} を呼ぶ。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:1781,1809,1810,1878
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

    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、落とし物と経験値を {@link #entityDeath} がすぐに出す(Paper はこの版では変身しても出す)。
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

    /**
     * 取り消されなかった死亡で、vanilla の die が {@code dropAllDeathLoot} をもう一度呼ぶ直前(変身しなかったとき)。
     * {@link #infectionDeathEvent} が出し終えた村人なら true を返し、呼び手(entity.rules の規則)に飛ばさせる。
     * Paper は {@code dropAllDeathLoot} をイベントの前に 1 回だけ呼ぶ。2 回目の落とし物と経験値は捕まえて捨てていたが、
     * 装備を落とすかの乱数と戦利品の表の乱数(データパックで村人の表に中身を足したとき)をもう一度引き、
     * 2 回目に当たった装備を外していた。登録が無ければ {@link #infectionFired} は null で false。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:1781
     */
    public static boolean infectionDropped(final LivingEntity victim) {
        return infectionFired == victim;
    }

    /**
     * EntityDeathEvent(殺した側の {@code killedEntity} が false を返した死亡。ゾンビが村人をゾンビ村人に変えたとき)。
     * vanilla の {@code die} は {@code killedEntity} が true のときだけ {@code dropAllDeathLoot} を呼ぶので、
     * {@link #entityDeath} の差し込みを通らない。Paper は EntityDeathEvent を {@code killedEntity} より前に出すので出る。
     * 落とし物は vanilla が出さないので空で出す。
     * 取り消しによる蘇生はしない({@link #entityDeath} と同じ)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:1781,1878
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

    /** 看板が世界に入っているか。CraftSign は世界に無い写しに setText する(Paper は level が null なら送らない)。 */
    public static boolean signInWorld(final net.minecraft.world.level.Level level) {
        return level != null;
    }

    /** WorldInitEvent。起動時の世界を作った直後(Paper は initWorld で出す)。 */
    public static void worldInit(final net.minecraft.server.level.ServerLevel level) {
        if (listening(org.bukkit.event.world.WorldInitEvent.getHandlerList())) {
            new org.bukkit.event.world.WorldInitEvent(level.getWorld()).callEvent();
        }
    }

    /** 溶岩の被害の元のブロック。Paper は {@code lastLavaContact} を渡す。触れた場所がまだ無ければ vanilla の式のまま。 */
    public static net.minecraft.world.damagesource.DamageSource lavaSource(final net.minecraft.world.damagesource.DamageSource source,
                                                                           final net.minecraft.world.entity.Entity entity) {
        return entity.shifuLastLavaContact == null ? source : blockSource(source, entity.level(), entity.shifuLastLavaContact);
    }

    /**
     * Paper の古い TNTPrimeEvent({@code com.destroystokyo.paper.event.block})。Paper は FireBlock で、Bukkit の TNTPrimeEvent とは別に出す。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/level/block/FireBlock.java(checkBurnOut)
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

    /**
     * PlayerInteractEvent(ブロックへの左クリック。壊し始め)。vanilla の権限判定のあと、クリエイティブの即時破壊より前(Paper と同じ位置)。
     * 権限で触れない場所でも出す(呼ぶ側は結果を使わない。Paper と同じ)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/server/level/ServerPlayerGameMode.java(handleBlockBreakAction)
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

    /** {@link #interactBlockLeft} が出したイベントで、手の物の使用が DENY にされたか。出さなければ false。 */
    private static boolean leftItemDenied;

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
}
