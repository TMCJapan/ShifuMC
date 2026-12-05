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
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.event.CraftEventFactory;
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
    private static net.minecraft.core.HolderLookup.Provider registryProviderForBuilders;

    /**
     * Paper の登録表の変更 API が値の写しに使う Provider を作って預ける(26.3 の RegistryDataLoader.createContext)。
     * Paper と同じく、文脈の登録表と読み込み中の登録表を並べる。
     */
    public static void registryProviderForBuilders(final List<net.minecraft.core.HolderLookup.RegistryLookup<?>> contextRegistries,
                                                   final List<net.minecraft.resources.RegistryLoadTask<?>> newRegistriesAndLoaders) {
        registryProviderForBuilders = net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.concat(
                contextRegistries.stream(), newRegistriesAndLoaders.stream().map(task -> task.registry)));
    }

    /** 預けた Provider を受け取る(createContext が返す無名クラスの欄の初期化)。 */
    public static net.minecraft.core.HolderLookup.Provider takeRegistryProviderForBuilders() {
        final net.minecraft.core.HolderLookup.Provider provider = registryProviderForBuilders;
        registryProviderForBuilders = null;

        return provider;
    }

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

    /** ブロックの設置を聞いている登録があるか。置く前の様子を控えるかの判断に使う。 */
    public static boolean blockPlaceListening() {
        return listening(org.bukkit.event.block.BlockPlaceEvent.getHandlerList());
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
     *
     * <p>参照した位置(Paper 26.2):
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
     * <p>読んだ位置: paper-server
     * src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java(callBlockMultiPlaceEvent)
     */
    private static final List<org.bukkit.block.BlockState> multiPlaced = new ArrayList<>();

    /** 2 つ目以降に置く場所の控えを取る。登録が無ければ何もしない。 */
    public static void capturePlace(final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!(level instanceof ServerLevel) || !blockPlaceListening()) {
            return;
        }

        multiPlaced.add(CraftBlock.at(level, pos).getState());
    }

    /**
     * 取り消されたとき、2 つ目以降に置いた分を控えへ戻す。1 つ目は呼ぶ側
     * ({@code block-place.rules})が戻す。
     *
     * <p>旗は {@code block-place.rules} が 1 つ目を戻すのと同じ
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

    // ------------------------------------------------------------ エンティティ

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
     * <p>理由は常に {@code CUSTOM}。vanilla の {@code heal} には理由を運ぶ
     * 引数が無く、Paper は呼び出し側の署名を増やして渡している。
     *
     * <p>参照した位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:441}
     */
    public static EntityRegainHealthEvent entityRegainHealth(final LivingEntity entity, final float amount) {
        if (!listening(EntityRegainHealthEvent.getHandlerList())) {
            return null;
        }

        EntityRegainHealthEvent event = new EntityRegainHealthEvent(
                entity.getBukkitEntity(), amount,
                EntityRegainHealthEvent.RegainReason.CUSTOM);
        event.callEvent();

        return event;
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

    /** 控えた {@code ExperienceOrb.award} の 1 回分。 */
    private record Award(net.minecraft.world.phys.Vec3 pos, net.minecraft.world.phys.Vec3 direction, int value) {
    }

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

    private static DeathCapture capture;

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

    /** 控えを閉じて返す。渡された落とし物の控えと食い違っていたら、それが見つかるまで戻す。 */
    private static DeathCapture endCapture(final List<Entity.DefaultDrop> drops) {
        DeathCapture current = capture;

        while (current != null && current.drops != drops) {
            current = current.previous;
        }

        capture = current == null ? null : current.previous;

        return current;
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
                ExperienceOrb.awardWithDirection((ServerLevel) victim.level(), award.pos(), award.direction(), award.value());
            }
        } else if (wanted > 0) {
            ExperienceOrb.award((ServerLevel) victim.level(), victim.position(), wanted);
        }
    }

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
     * 読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:813
     *
     * <p>ただし登録があれば、ゾンビが村人を殺した死亡(村人がゾンビ村人に変わりうるもの)は {@link #infectionDeathEvent} が
     * die の頭で出し、取り消されたら村人を生き返らせる(Paper と同じく変身しない)。取り消されなかったその死亡が
     * このあとここに来たときは、イベントを出さない。変身していなければイベントの落とし物と経験値をここで出し、ここで捕まえた分は捨てる。変身していれば(村人が世界から外れている)出さない。
     * 読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:808,811,813
     *
     * <p>落ちる経験値({@code setDroppedExp})は、vanilla が
     * {@code dropAllDeathLoot} の中で出したオーブを控えて、イベントの値と
     * 突き合わせてから出す。
     *
     * <p>参照した位置(Paper 26.2):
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

    /** {@link #infectionDeath} が控えた村人、捕まえている落とし物、死ぬ前の装備。{@link #infectionDeathEvent} が使う。 */
    private static LivingEntity infectionVictim;
    private static List<Entity.DefaultDrop> infectionDrops;
    private static net.minecraft.world.item.ItemStack[] infectionEquipment;

    /** {@link #entityDeath} が {@link #infectionVictim} のイベントを返す欄。取り消されなかったときは、あとで出す落とし物の控えにもなる。 */
    private static org.bukkit.event.entity.EntityDeathEvent infectionEvent;
    private static DeathCapture infectionCapture;

    /** 取り消されなかったときに戻した装備の場所。変身しなかったら {@link #entityDeath} が外す(Paper の postDeathEventTasks)。 */
    private static java.util.List<net.minecraft.world.entity.EquipmentSlot> infectionCleared;

    /**
     * 死ぬ前の村人の Mob.lootTable。vanilla の dropFromLootTable が空にするが、Paper はこの版では、死亡のイベントが
     * 取り消されたら空にしない。{@link #infectionDeathEvent} が取り消されたときに戻す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/Mob.java.patch:122,123、paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:812,827
     */
    private static java.util.Optional<net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable>> infectionLootTable;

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
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:808,811,813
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

    /**
     * EntityDeathEvent(ゾンビが村人を殺した死亡)の 2 段目。{@link #infectionDeath} のあと、呼び手が
     * {@code dropAllDeathLoot} で落とし物を作った直後。{@link #entityDeath} を通してイベントを出す。
     * 取り消されたら、落とし物と経験値は出さず、{@code dropAllDeathLoot} が外した装備を戻して reviveHealth で生き返らせる
     * (Paper は取り消されたら装備を外さない)。
     * 取り消されなければ、装備を戻し、落とし物と経験値は控えておく。vanilla の {@code dropAllDeathLoot} が来たとき
     * (変身しなかったとき)に {@link #entityDeath} が出す(Paper はこの版では変身したら出さず、装備も外さない)。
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

    /**
     * 取り消されなかった死亡で、vanilla の die が {@code dropAllDeathLoot} をもう一度呼ぶ直前(変身しなかったとき)。
     * {@link #infectionDeathEvent} が出し終えた村人なら true を返し、呼び手(entity.rules の規則)に飛ばさせる。
     * Paper は {@code dropAllDeathLoot} をイベントの前に 1 回だけ呼ぶ。2 回目の落とし物と経験値は捕まえて捨てていたが、
     * 装備を落とすかの乱数と戦利品の表の乱数(データパックで村人の表に中身を足したとき)をもう一度引き、
     * 2 回目に当たった装備を外していた。登録が無ければ {@link #infectionFired} は null で false。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:807,822,823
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
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:808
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

    /** {@link #entityDamageBefore} が発火して、まだ {@code actuallyHurt} に渡していないイベントと、その相手。 */
    private static org.bukkit.event.entity.EntityDamageEvent pendingDamage;
    private static LivingEntity pendingDamaged;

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
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:506-560、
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

    /**
     * {@code applyItemBlocking} のうち、防いだ量を求める部分だけ。盾の耐久と攻撃者への反動
     * ({@code hurtBlockingItem}、{@code blockUsingItem})は通さない。Paper の dryRun と同じ。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:620-640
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
    private static ServerExplosion cancelledExplosion;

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
     * <p>参照した位置(Paper 26.2):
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

        // Paper が ServerExplosion の構築子で決めている既定の yield と同じ式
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

    /** その爆発が取り消されていたか。1 度読んだら消える。 */
    public static boolean explosionCancelled(final ServerExplosion explosion) {
        if (cancelledExplosion != explosion) {
            return false;
        }

        cancelledExplosion = null;

        return true;
    }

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
        // 読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/players/PlayerList.java.patch(remove)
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

    // ------------------------------------------------------------ 移動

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
     * <p>参照した位置(Paper 26.2):
     * {@code paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:889}
     */
    public static boolean playerMove(final ServerGamePacketListenerImpl connection,
                                     final double startX, final double startY, final double startZ,
                                     final double targetX, final double targetY, final double targetZ,
                                     final float targetYRot, final float targetXRot) {
        final boolean moveListening = listening(PlayerMoveEvent.getHandlerList());

        // PlayerJumpEvent(生成した規則)と PlayerFailMoveEvent も、接続が控えている直前の位置を from に使う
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
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/item/consume_effects/TeleportRandomlyConsumeEffect.java.patch:11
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
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:1875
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
     * 読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch:994
     * 理由は {@link #chorusAttempt} が置いたもの。置かれていなければ UNKNOWN(Paper の 4 引数の randomTeleport と同じ)。
     * 取り消されたら {@link #chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:1875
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

    /** 行き先を変えられた {@code teleport(transition)} の、入れ子の呼び出しの相手。 */
    private static ServerPlayer suppressTransition;

    /** 行き先を変えられた {@code teleport(transition)} の、作り直した行き先。{@link #teleportRedirected} が取り出す。 */
    private static TeleportTransition redirectTransition;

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
     * (位置がずれたときの戻し、イベントの取り消し)で使う。
     */
    public static void silentTeleport(final ServerGamePacketListenerImpl connection) {
        if (!listening(PlayerTeleportEvent.getHandlerList())) {
            return;
        }

        silentTeleport = connection.player;
    }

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

    // ------------------------------------------------------------ エンダーパール

    /** {@link #pearlLanding} が通したプレイヤーと、変えられた行き先(変わらなければ null)。 */
    private static ServerPlayer pearlPlayer;
    private static Location pearlTo;

    /**
     * PlayerTeleportEvent(ENDER_PEARL)。パールが着地したとき、エンダーマイト・転移・落下の 5 ダメージの前(Paper と同じ位置)。
     * 取り消されたら false を返し、呼ぶ側はどれも飛ばす。通ったら、続く vanilla の {@code teleport} では出さない。
     * 行き先が変えられたら、{@link #pearlRedirect} でその場所へ動かし直す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownEnderpearl.java.patch(onHit)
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

    /** パールの着地の終わり。出さずに済ませた印と、転移の規則が置いた理由を外す。 */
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
     * <p>参照した位置(Paper 26.2):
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

    /**
     * {@link #playerTeleport} が渡されたものと違う値を返したときに呼ぶ。取り消しなら null、
     * 行き先を変えられたなら作り直した行き先で {@code teleport} を呼び直した結果を返す。
     */
    public static ServerPlayer teleportRedirected(final ServerPlayer player) {
        final TeleportTransition changed = redirectTransition;
        redirectTransition = null;

        return changed == null ? null : player.teleport(changed);
    }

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

    /** 別の世界へ移ったあと。Paper は {@code teleport(transition)} の末尾で発火する。 */
    public static void playerChangedWorld(final ServerPlayer player, final ServerLevel oldLevel) {
        if (!listening(org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerChangedWorldEvent(player.getBukkitEntity(), oldLevel.getWorld()).callEvent();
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
     * <p>参照した位置(Paper 26.2):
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

    /**
     * 手放し。{@code LivingEntity.drop} で {@link ItemEntity} を作ったあと、
     * 世界に入れる直前。プレイヤー以外と、死んで落とす分では発火しない。
     *
     * <p>取り消されたら Paper と同じ手順で手元に戻す。
     *
     * @return 世界に入れてよいか
     *
     * <p>参照した位置(Paper 26.2):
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

    // ------------------------------------------------------------ 死亡とリスポーン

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
     * <p>参照した位置(Paper 26.2):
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
     * <p>参照した位置(Paper 26.2):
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

    private static TeleportTransition changedRespawn;

    /** {@link #playerRespawn} が true を返したときの、作り直した行き先。 */
    public static TeleportTransition changedRespawn() {
        final TeleportTransition transition = changedRespawn;
        changedRespawn = null;

        return transition;
    }

    /**
     * PlayerRespawnEvent(END_PORTAL)。クレジットを見たプレイヤーがエンドの出口の門を通るとき、vanilla がリスポーン先を
     * 決めた直後。Paper は決める側のメソッドに理由を渡して中で出す。1.21.1 以下の枝の endExitRespawn と同じ。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/world/level/block/EndPortalBlock.java.patch(getPortalDestination)
     *
     * @return 行き先。変えられていなければ渡されたもの
     */
    public static TeleportTransition endExitRespawn(final TeleportTransition transition, final ServerPlayer player) {
        return playerRespawn(player, transition, true) ? changedRespawn() : transition;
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
        if (!allowed) {
            before.place(flags);

            return;
        }

        if (placed.getHandle() != level.getBlockState(pos)) {
            placed.place(flags);
        }
    }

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

    /** 大釜の水位の変化を聞いている登録があるか。新しい状態を組む前の判断に使う。 */
    public static boolean cauldronListening() {
        return listening(org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList());
    }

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
     * <p>読んだ位置: paper-server
     * src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:1289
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

    // ------------------------------------------------------------ クリック

    /**
     * ブロックへの右クリック。{@code useItemOn} の先頭、状態を読んだ直後で、
     * まだ何も起きていない。Paper と同じ位置・同じ引数で発火する。
     *
     * @return 発火したイベント。登録が無ければ null
     *
     * <p>参照した位置(Paper 26.2):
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

    /** 右クリックのうち、手に持った物の使用が拒まれていなければ true。拒まれていれば手元を送り直して false。 */
    public static boolean interactItemAllowed(final org.bukkit.event.player.PlayerInteractEvent event, final ServerPlayer player) {
        if (event == null || event.useItemInHand() != org.bukkit.event.Event.Result.DENY) {
            return true;
        }

        player.containerMenu.sendAllDataToRemote();

        return false;
    }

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

    // ------------------------------------------------------------ ログイン

    private static final java.util.concurrent.atomic.AtomicInteger PRE_LOGIN_THREADS = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * AsyncPlayerPreLoginEvent と PlayerPreLoginEvent。名前が決まって、vanilla が
     * {@code startClientVerification} で先へ進む直前。
     *
     * <p>登録が無ければ true を返して vanilla がそのまま進む。登録があれば
     * Paper と同じく別スレッドで発火し、通ったらプロフィール(差し替えられていることがある)で
     * vanilla の続きへ進み、弾かれたら切断する。どちらも false を返すので、
     * 呼ぶ側の vanilla の行は飛ばす。
     *
     * <p>参照した位置(Paper 26.3):
     * Paper@e415f5e030 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:248(callPlayerPreLoginEvents)
     */
    public static boolean preLogin(final net.minecraft.server.network.ServerLoginPacketListenerImpl listener,
                                   final com.mojang.authlib.GameProfile profile) {
        if (!listening(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPreLoginEvent.getHandlerList())) {
            return true;
        }

        // オンライン認証の道(vanilla の認証のスレッド)。Paper と同じく、認証のあいだに切れた接続には出さない
        // 読んだ位置(Paper 26.3): Paper@e415f5e03 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:201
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

    private static java.net.InetAddress inetAddress(final java.net.SocketAddress address) {
        return address instanceof java.net.InetSocketAddress inet ? inet.getAddress() : java.net.InetAddress.getLoopbackAddress();
    }

    /** placeNewPlayer の頭で PlayerLoginEvent が断った接続。{@link #loginRefused} が 1 回だけ読む。 */
    private static net.minecraft.network.Connection refusedConnection;

    /**
     * placeNewPlayer の頭で PlayerLoginEvent が断ったか。読んだら控えを消す。
     * 1.21.9 から vanilla は PrepareSpawnTask.Ready.spawn で placeNewPlayer のあとに
     * loadAndSpawnEnderPearls と loadAndSpawnParentVehicle を続けるので、断った接続ではそこを飛ばす。
     * 読んだ位置: paper-server/src/minecraft/java@33a045ac78 net/minecraft/server/network/config/PrepareSpawnTask.java
     */
    public static boolean loginRefused(final net.minecraft.network.Connection connection) {
        if (refusedConnection != connection) {
            return false;
        }

        refusedConnection = null;

        return true;
    }

    /**
     * PlayerLoginEvent。世界に入れる直前({@code placeNewPlayer} の先頭)で、
     * 禁止・ホワイトリスト・満員の判定は vanilla が済ませている。
     * Paper はログインの段(成功のパケットと、同じ UUID の既存のプレイヤーを切る前)で出し、
     * そこは vanilla では ServerPlayer がまだ無いので、Paper は自分で作って参加まで持ち回る。
     * 読んだ位置(Paper 26.3): Paper@e415f5e030 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:151、
     *   Paper@e415f5e030 paper-server/src/main/java/io/papermc/paper/connection/HorriblePlayerLoginEventHack.java:83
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
                // realAddress は Paper と同じく接続そのものの住所(port を含む。HorriblePlayerLoginEventHack)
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

    // ------------------------------------------------------------ PlayerLoginEvent(ログインの段)

    /**
     * ログインの段で PlayerLoginEvent を出して通した接続。値の player は参加まで持ち回る ServerPlayer
     * (同じ UUID のプレイヤーが入っていて持ち回らないとき、もう渡したときは null)。接続が消えれば落ちる。
     * 入れるのは login-event = paper のときの {@link #playerLoginCheck} だけで、vanilla(既定)のときは空のまま。
     */
    private static final java.util.Map<net.minecraft.network.Connection, LoginStage> LOGIN_STAGE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static final class LoginStage {
        private ServerPlayer player;
        /** vanilla の判定が断ったのを、プラグインが通した。設定の段の終わりの判定も通す */
        private boolean overruled;
    }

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
     * <p>結果の初期値は vanilla の判定。断る文の翻訳の鍵で KICK_BANNED / KICK_WHITELIST / KICK_FULL を選び、
     * 文は vanilla の文を入れる(Paper は満員とホワイトリストに spigot.yml の文を入れる)。プラグインが結果も文も
     * 変えなければ vanilla の文をそのまま返す。断れば返した文で vanilla の行が login の disconnect で切り、
     * 許せば vanilla が断る相手も先へ進む。
     *
     * <p>イベントに渡す ServerPlayer は Paper と同じくここで作り、通ったら参加まで持ち回る
     * ({@link #takeLoginPlayer})。同じ UUID のプレイヤーが入っているときは持ち回らない。作ると UUID ごとの
     * 進捗の入れ物(PlayerList.getPlayerAdvancements)の持ち主がこの ServerPlayer に移り、統計の入れ物も共有する。
     * 入っている人の持ち主は発火のあとで戻し、参加するプレイヤーは vanilla が入っている人を切ったあとに作る。
     * 読んだ位置(Paper 26.3): Paper@e415f5e030 paper-server/patches/sources/net/minecraft/server/network/ServerLoginPacketListenerImpl.java.patch:151、
     *   Paper@e415f5e030 paper-server/src/main/java/io/papermc/paper/connection/HorriblePlayerLoginEventHack.java:83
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

    /** vanilla の canPlayerLogin が返した断る文の種類。翻訳の鍵で見分ける(vanilla の文でなければ KICK_OTHER)。 */
    private static org.bukkit.event.player.PlayerLoginEvent.Result loginKind(
            final net.minecraft.network.chat.Component reason) {
        // ProfileWhitelistVerifyEvent のプラグインが差し替えた文(vanilla の翻訳の鍵ではない)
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

    /**
     * vanilla が作る代わりに、ログインの段で作った ServerPlayer を渡すか。
     * login-event = vanilla のときは {@link #LOGIN_STAGE} が空なので false。
     */
    public static boolean hasLoginPlayer(final net.minecraft.network.Connection connection) {
        final LoginStage stage = LOGIN_STAGE.get(connection);

        return stage != null && stage.player != null;
    }

    /**
     * ログインの段で作って PlayerLoginEvent に渡した ServerPlayer を、参加するプレイヤーとして渡す
     * (Paper と同じく、プラグインがイベントで持った Player が参加するプレイヤーになる)。
     * 読んだ位置(Paper 26.3): Paper@e415f5e030 paper-server/patches/sources/net/minecraft/server/network/config/PrepareSpawnTask.java.patch:111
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

    /**
     * PrepareSpawnTask.Ready.spawn の残りを、ログインの段で作った ServerPlayer で行う。vanilla の行と同じ順で、
     * 保存のデータを読み、出る位置に置き、placeNewPlayer、真珠と乗り物を読む。vanilla は出る世界で作るので、
     * 主世界で作った ServerPlayer を出る世界へ移す(Paper も setServerLevel)。
     * 呼ばれるのは login-event = paper で持ち回るものがあるときだけ。
     * 読んだ位置: paper-server/src/minecraft/java@33a045ac78 net/minecraft/server/network/config/PrepareSpawnTask.java(Ready.spawn)、
     *   Paper 26.3: Paper@e415f5e030 paper-server/patches/sources/net/minecraft/server/network/config/PrepareSpawnTask.java.patch:111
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

    // ------------------------------------------------------------ TNT

    private static org.bukkit.event.block.TNTPrimeEvent.PrimeCause primeCause;
    private static Entity primeEntity;
    private static BlockPos primeBlock;
    private static Entity primeChanger;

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
     * PlayerBedEnterEvent。vanilla が寝られると判定して、寝る直前。
     *
     * <p>Paper は寝られない理由(遠い・塞がれている・怪物)のときも発火して、プラグインが
     * {@code setUseBed(ALLOW)} で寝かせられる。Shifu は vanilla が通した場合だけ発火する。
     *
     * <p>寝てよい({@code Either.right})を渡すので、Paper が left を返すのは DENY のときの
     * {@code OTHER_PROBLEM} だけ。呼ぶ側はその値を自分で作って返す(受け取る Either を局所変数に
     * 置くと、公式の {@code startSleepInBed} にもある Either の候補が増える)。
     *
     * <p>読んだ位置: paper-server/src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:379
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

    // ------------------------------------------------------------ コンソール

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
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/MinecraftServer.java.patch:1028
     */
    public static void serverTickEnd(final int tickCount, final long tickStart, final long nextTickTimeNanos) {
        final long endTime = System.nanoTime();
        new com.destroystokyo.paper.event.server.ServerTickEndEvent(
                tickCount, (double) (endTime - tickStart) / 1000000D, nextTickTimeNanos - endTime).callEvent();
    }

    /** 次の WeatherData.setRaining / setThundering の理由。置かれていなければ UNKNOWN。 */
    private static org.bukkit.event.weather.WeatherChangeEvent.Cause weatherCause;
    private static org.bukkit.event.weather.ThunderChangeEvent.Cause thunderCause;

    /** 雨と雷の理由を置く(呼ぶ側で、setRaining / setThundering の直前に)。 */
    public static void weatherCauses(final org.bukkit.event.weather.WeatherChangeEvent.Cause rain,
                                     final org.bukkit.event.weather.ThunderChangeEvent.Cause thunder) {
        weatherCause = rain;
        thunderCause = thunder;
    }

    /** 雨の理由だけを置く(hand の setRaining(雨, 理由) から)。 */
    public static void weatherCause(final org.bukkit.event.weather.WeatherChangeEvent.Cause rain) {
        weatherCause = rain;
    }

    /** 雷の理由だけを置く(hand の setThundering(雷, 理由) から)。 */
    public static void thunderCause(final org.bukkit.event.weather.ThunderChangeEvent.Cause thunder) {
        thunderCause = thunder;
    }

    /**
     * WeatherChangeEvent。雨の状態が変わる直前。イベントの世界は、その天気を持つ世界(WeatherData の欄 level)。
     * createWorld で作った世界は自分の天気を持ち、hand の WeatherData.setLevel でその世界が入る(Paper と同じ)。
     * サーバーの天気は level が null で、vanilla と同じく全部の世界で共有するので、イベントの世界は主世界。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/world/level/saveddata/WeatherData.java.patch:17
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

    /** 天気のイベントの世界。天気を持つ世界が無ければ(サーバーの天気)主世界。起動の途中で主世界がまだ無ければ null。 */
    private static ServerLevel weatherLevel(final ServerLevel level) {
        if (level != null) {
            return level;
        }

        final net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
        return server == null ? null : server.overworld();
    }

    /**
     * PlayerChangedWorldEvent(世界が変わったときだけ)と PlayerPostRespawnEvent。リスポーンを終えた直後。
     * ベッドとリスポーンアンカーの判定は {@link #playerRespawn} と同じ。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/players/PlayerList.java.patch(respawn)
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

    /** 次の ServerResourcesReloadedEvent の理由。置かれていなければ PLUGIN。 */
    private static io.papermc.paper.event.server.ServerResourcesReloadedEvent.Cause reloadCause;

    /** 読み直しの理由を置く(vanilla の /reload の手前で)。 */
    public static void resourcesReloadCause(final io.papermc.paper.event.server.ServerResourcesReloadedEvent.Cause cause) {
        reloadCause = cause;
    }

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

    /** RegionizedServerInitEvent。起動を終えて tick の繰り返しに入る直前。 */
    public static void regionizedServerInit() {
        if (!listening(io.papermc.paper.threadedregions.RegionizedServerInitEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.threadedregions.RegionizedServerInitEvent().callEvent();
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

    /** 看板が世界に入っているか。CraftSign は世界に無い写しに setText する(Paper は level が null なら送らない)。 */
    public static boolean signInWorld(final net.minecraft.world.level.Level level) {
        return level != null;
    }

    private static List<net.minecraft.world.entity.item.ItemEntity> blockDrops;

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

    /** 溶岩の被害の元のブロック。Paper は {@code lastLavaContact} を渡す。触れた場所がまだ無ければ vanilla の式のまま。 */
    public static net.minecraft.world.damagesource.DamageSource lavaSource(final net.minecraft.world.damagesource.DamageSource source,
                                                                           final net.minecraft.world.entity.Entity entity) {
        return entity.shifuLastLavaContact == null ? source : blockSource(source, entity.level(), entity.shifuLastLavaContact);
    }

    /** WorldInitEvent。起動時の世界を作った直後(Paper は initWorld で出す)。 */
    public static void worldInit(final net.minecraft.server.level.ServerLevel level) {
        if (listening(org.bukkit.event.world.WorldInitEvent.getHandlerList())) {
            new org.bukkit.event.world.WorldInitEvent(level.getWorld()).callEvent();
        }
    }

    /** WorldLoadEvent。起動時の世界を読み終えた直後(Paper は loadLevel で世界ごとに出す)。 */
    public static void worldLoad(final net.minecraft.server.MinecraftServer server) {
        if (!listening(org.bukkit.event.world.WorldLoadEvent.getHandlerList())) {
            return;
        }

        // Paper は起動時の世界を LEVEL_STEM の順に作って levels に入れ、getAllLevels() の順に WorldLoadEvent を出す。
        // vanilla の getAllLevels() は作られた順(地獄と果ての順が起動ごとに変わる)なので、Bukkit.getWorlds() の順
        // (ShifuBootstrap.orderStartupWorlds で LEVEL_STEM の順にしてある)に並べて出す。出すのは getAllLevels() にある
        // 世界だけで、Bukkit.getWorlds() に無い世界はそのあとに getAllLevels() の順で出す。
        // 読んだ位置(Paper 26.3):
        //   paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:407(createLevel の中で addLevel)
        //   paper-server/src/main/java/io/papermc/paper/world/PaperWorldLoader.java:136(getAllLevels() の順に prepareLevel)
        //   paper-server/patches/sources/net/minecraft/server/MinecraftServer.java.patch:548(prepareLevel の中で WorldLoadEvent)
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

    /**
     * Paper の古い TNTPrimeEvent({@code com.destroystokyo.paper.event.block})。Paper は FireBlock で、Bukkit の TNTPrimeEvent とは別に出す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/world/level/block/FireBlock.java.patch(checkBurnOut)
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

    /** AsyncServerDataFixerRemoveBlockEntityEvent に渡す PDC の型の登録(Paper は RemoveBlockEntityTagFix の欄に持つ)。最初に使うときに作る。 */
    private static final class DataFixTypes {
        private static final org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry REGISTRY =
                new org.bukkit.craftbukkit.persistence.CraftPersistentDataTypeRegistry();
    }

    /**
     * AsyncServerDataFixerRemoveBlockEntityEvent。古いチャンクを読むとき、データ変換(RemoveBlockEntityTagFix)がブロックエンティティを
     * 消す直前。世界は変換の文脈(__context)から取る。Paper は自分で文脈に足した level_identifier を読むが、
     * vanilla の文脈には dimension しか無いので、無ければ dimension を使う(vanilla の世界では同じ値)。
     * 世界・位置が読めなければ出さない(Paper と同じ)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/util/datafix/fixes/RemoveBlockEntityTagFix.java.patch、
     * paper-server/patches/sources/net/minecraft/server/level/ChunkMap.java.patch(getChunkDataFixContextTag)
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
}
