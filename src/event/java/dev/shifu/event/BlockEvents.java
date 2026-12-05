// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.craftbukkit.block.CraftBlockStates;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftVector;

/**
 * ブロック(ディスペンサー・ブロックエンティティ・流体・レッドストーン)のイベント。
 *
 * <p>作りは {@link ShifuEvents} と同じ。登録が無ければ何も作らず、
 * 「vanilla の処理を続けてよいか」を返す。差し込む位置は Paper と同じにしてある。
 * 状態の控えと戻しは {@link ShifuEvents#blockChangeBefore} と同じ考え方で、
 * 置いたあとに発火して、取り消されたら控えに戻す。
 *
 * <p>Paper が呼び出し側からメソッドの署名を変えて渡している値(ディスペンサーの
 * {@code BlockSource}、かまどの位置など)は、呼ぶ直前に置いて中で取り出す
 * ({@link ShifuEvents#tntPrimeCause} と同じ方式)。
 */
public final class BlockEvents {
    private BlockEvents() {
    }

    private static boolean listening(final org.bukkit.event.HandlerList handlers) {
        return ShifuEvents.listening(handlers);
    }

    private static org.bukkit.block.Block bukkit(final LevelAccessor level, final BlockPos pos) {
        return CraftBlock.at(level, pos);
    }

    // ------------------------------------------------------------ ディスペンサー

    /**
     * BlockFailedDispenseEvent。空のディスペンサー(ドロッパー)が音を出す直前。
     *
     * @return 音と GameEvent を出してよいか
     */
    public static boolean failedDispense(final ServerLevel level, final BlockPos pos) {
        if (!listening(io.papermc.paper.event.block.BlockFailedDispenseEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.handleBlockFailedDispenseEvent(level, pos);
    }

    /**
     * BlockPreDispenseEvent。ディスペンサー(ドロッパー)が挙動を呼ぶ直前。
     *
     * @return 呼んでよいか
     */
    public static boolean preDispense(final ServerLevel level, final BlockPos pos, final ItemStack itemStack, final int slot) {
        if (!listening(io.papermc.paper.event.block.BlockPreDispenseEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.handleBlockPreDispenseEvent(level, pos, itemStack, slot);
    }

    private static BlockSource dispenseSource;
    private static ItemStack dispenseRemaining;

    /**
     * 既定の挙動({@code DefaultDispenseItemBehavior.execute})が {@code spawnItem} を呼ぶ直前。
     * vanilla の static な {@code spawnItem} には呼び出し元が渡らないので、ここで置く。
     */
    public static void dispensing(final BlockSource source, final ItemStack dispensed) {
        if (!listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return;
        }

        dispenseSource = source;
        dispenseRemaining = dispensed;
    }

    /**
     * BlockDispenseEvent(既定の挙動)。{@code spawnItem} で ItemEntity を作って速度を決めたあと、
     * 世界に足す直前。Paper と同じ位置で、取り消し・アイテムの差し替え・速度の差し替えが効く。
     *
     * <p>効かないもの: 種類の違うアイテムに差し替えたときに、その種類の挙動へ渡し直すこと
     * (Paper の chain)。差し替えたアイテムをそのまま落とす。
     *
     * @return 世界に足してよいか
     */
    public static boolean dispenseItem(final Level level, final ItemEntity itemEntity) {
        final BlockSource source = dispenseSource;
        final ItemStack remaining = dispenseRemaining;
        dispenseSource = null;
        dispenseRemaining = null;

        if (source == null || !listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return true;
        }

        final CraftItemStack craftItem = (org.bukkit.craftbukkit.inventory.CraftItemStack) CraftItemStack.asBukkitMirror(itemEntity.getItem());
        final org.bukkit.event.block.BlockDispenseEvent event = new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(level, source.pos()), craftItem.clone(), CraftVector.toBukkit(itemEntity.getDeltaMovement()));

        if (!event.callEvent()) {
            // Paper と同じく、取り出した 1 個を戻す
            remaining.grow(1);

            return false;
        }

        itemEntity.setItem(CraftItemStack.asNMSCopy(event.getItem()));
        itemEntity.setDeltaMovement(CraftVector.toVec3(event.getVelocity()));

        return true;
    }

    /**
     * BlockDispenseEvent(専用の挙動)。ボート・トロッコ・投射物・防具立て・バケツ・TNT・
     * スポーンエッグ・シュルカーボックス・ハサミ・ブラシなど、Paper が挙動ごとに発火しているもの。
     * 取り出す前に発火し、取り消されたら挙動を抜ける(ディスペンサーの音は vanilla のまま鳴る。Paper も同じ)。
     *
     * <p>効かないもの: {@code setItem} での差し替え、{@code setVelocity} での位置の差し替え。
     * どちらも vanilla の行が式の中で使う値なので書き換えられない。
     *
     * @param velocity Paper がイベントに入れている値(投射物は向き、ボート等は置く位置、それ以外は 0)
     * @return 続けてよいか
     */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed, final Vec3 velocity) {
        if (!listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return true;
        }

        final CraftItemStack craftItem = (org.bukkit.craftbukkit.inventory.CraftItemStack) CraftItemStack.asBukkitMirror(dispensed.isDamageableItem() ? dispensed : dispensed.copyWithCount(1));

        return new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(source.level(), source.pos()), craftItem.clone(), CraftVector.toBukkit(velocity)).callEvent();
    }

    /** 位置を渡す版。 */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed, final BlockPos to) {
        return dispense(source, dispensed, Vec3.atLowerCornerOf(to));
    }

    /** 速度も位置も無い版。 */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed) {
        return dispense(source, dispensed, Vec3.ZERO);
    }

    /**
     * BlockDispenseArmorEvent。装備をディスペンサーで着せる直前(ラマの箱、アルマジロのブラシも)。
     *
     * <p>効かないもの: {@code setItem} での差し替え。
     *
     * @return 着せてよいか
     */
    public static boolean dispenseArmor(final BlockSource source, final ItemStack dispensed, final LivingEntity target) {
        if (!listening(org.bukkit.event.block.BlockDispenseArmorEvent.getHandlerList())) {
            return true;
        }

        final CraftItemStack craftItem = (org.bukkit.craftbukkit.inventory.CraftItemStack) CraftItemStack.asBukkitMirror(dispensed.isDamageableItem() ? dispensed : dispensed.copyWithCount(1));

        return new org.bukkit.event.block.BlockDispenseArmorEvent(
                bukkit(source.level(), source.pos()), craftItem.clone(),
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) target.getBukkitEntity()).callEvent();
    }

    /**
     * BlockShearEntityEvent。ディスペンサーのハサミが生き物を刈る直前。
     *
     * <p>効かないもの: {@code setDrops} での落とし物の差し替え(vanilla の {@code shear} が自分で落とす)。
     * イベントの drops は空(vanilla の {@code Shearable} は落とし物を先に作れない)。
     *
     * @return 刈ってよいか
     */
    public static boolean shearByBlock(final ServerLevel level, final BlockPos dispenser, final Entity entity, final ItemStack tool) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callBlockShearEntityEvent(entity, bukkit(level, dispenser),
                CraftItemStack.asBukkitMirror(tool), List.of()).isCancelled();
    }

    /** ディスペンサーのハサミの側で、刈る生き物の位置は分かるがディスペンサーの位置が分からないので置く。 */
    private static BlockPos shearingDispenser;

    public static void shearing(final BlockSource source) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return;
        }

        shearingDispenser = source.pos();
    }

    public static BlockPos shearingDispenser(final BlockPos fallback) {
        final BlockPos at = shearingDispenser;
        shearingDispenser = null;

        return at == null ? fallback : at;
    }

    /**
     * {@code Entity.projectileSource}({@code Projectile.getShooter} が読む)。ディスペンサーが撃った投射物の撃ち手を
     * そのディスペンサーにする。Paper はディスペンサーの挙動の中で {@code CraftBlockProjectileSource} を入れている。
     * イベントではなく欄なので、プラグインが 1 つでもあれば登録が無くても入れる(getShooter はイベントの外でも読める)。
     * プラグインが無ければ読む者がいないので作らない。
     */
    public static void projectileSource(final net.minecraft.world.entity.Entity projectile, final BlockSource source) {
        if (org.bukkit.Bukkit.getPluginManager().getPlugins().length == 0) {
            return;
        }

        projectile.projectileSource = new org.bukkit.craftbukkit.projectiles.CraftBlockProjectileSource(source.blockEntity());
    }

    /** {@link #dispensingProjectile} が置いたディスペンサー。{@link #dispensedProjectile} が取り出す。 */
    private static BlockSource projectileDispenser;

    /**
     * 投射物が局所変数に無い所で、作って世界に足す文の直前にディスペンサーを置く
     * ({@code ProjectileDispenseBehavior} は {@code Projectile.spawnProjectileUsingShoot} の中で撃って足す)
     */
    public static void dispensingProjectile(final BlockSource source) {
        projectileDispenser = source;
    }

    /** {@link #dispensingProjectile} で置いたディスペンサーを取り出して、投射物の撃ち手にする。置かれていなければ何もしない。 */
    public static void dispensedProjectile(final net.minecraft.world.entity.Entity projectile) {
        final BlockSource source = projectileDispenser;

        if (source == null) {
            return;
        }

        projectileDispenser = null;
        projectileSource(projectile, source);
    }

    // ------------------------------------------------------------ 中に入った・踏んだ・触れた

    /**
     * EntityInsideBlockEvent。{@code entityInside} の先頭。
     *
     * @return 続けてよいか
     */
    public static boolean insideBlock(final Entity entity, final Level level, final BlockPos pos) {
        if (!listening(io.papermc.paper.event.entity.EntityInsideBlockEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityInsideBlockEvent(entity.getBukkitEntity(), bukkit(level, pos)).callEvent();
    }

    /**
     * 感圧板・レッドストーン鉱石・大きなドリップリーフを踏んだ。プレイヤーなら
     * PlayerInteractEvent(PHYSICAL)、それ以外は EntityInteractEvent。
     *
     * @return 続けてよいか
     */
    public static boolean physicalInteract(final Entity entity, final Level level, final BlockPos pos) {
        if (entity instanceof net.minecraft.world.entity.player.Player player) {
            if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
                return true;
            }

            return !CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.PHYSICAL, pos, null, null, null).isCancelled();
        }

        if (!listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityInteractEvent(entity.getBukkitEntity(), bukkit(level, pos)).callEvent();
    }

    private static boolean listeningPhysical() {
        return listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())
                || listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList());
    }

    /**
     * 感圧板の信号。Paper は上に乗っている全部について発火し、取り消されなかったものだけ数える。
     * vanilla の {@code getEntityCount} は数しか返さないので、同じ絞り方で自分で引く
     * (登録があるときだけ。絞り方は {@code BasePressurePlateBlock.getEntityCount} と同じ)。
     *
     * @return 取り消されなかったものの数
     */
    public static int pressurePlateCount(final Level level, final BlockPos pos, final net.minecraft.world.phys.AABB box,
                                         final Class<? extends Entity> entityClass) {
        int count = 0;

        for (final Entity entity : level.getEntitiesOfClass(entityClass, box,
                net.minecraft.world.entity.EntitySelector.NO_SPECTATORS.and(e -> !e.isIgnoringBlockTriggers()))) {
            if (physicalInteract(entity, level, pos)) {
                count++;
            }
        }

        return count;
    }

    /** 感圧板の側で、登録があるときだけ生き物の一覧を取るための判定。 */
    public static boolean listeningPressurePlate() {
        return listeningPhysical();
    }

    private static Entity oreToucher;

    /** レッドストーン鉱石を光らせる直前に、触れたものを置く(EntityChangeBlockEvent の主)。 */
    public static void oreToucher(final Entity entity) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return;
        }

        oreToucher = entity;
    }

    /**
     * EntityChangeBlockEvent(レッドストーン鉱石が光る)。置く前。
     *
     * @return 光らせてよいか
     */
    public static boolean oreLight(final Level level, final BlockPos pos, final BlockState lit) {
        final Entity entity = oreToucher;
        oreToucher = null;

        if (entity == null || !listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callEntityChangeBlockEvent(entity, pos, lit);
    }

    /**
     * EntityChangeBlockEvent。置く前に発火する形(Paper と同じ)。
     *
     * @return 置いてよいか
     */
    public static boolean entityChangeBlock(final Entity entity, final BlockPos pos, final BlockState newState) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callEntityChangeBlockEvent(entity, pos, newState);
    }

    /**
     * 羊などが草(背の高い草)を食べる。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: paper-server@e415f5e030 patches/sources/net/minecraft/world/entity/ai/goal/EatBlockGoal.java.patch(Paper 26.3)
     */
    public static void griefEatPlant(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, level.getBlockState(pos).getFluidState().createLegacyBlock(), true)) {
            level.destroyBlock(pos, false);
        }
    }

    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: paper-server@e415f5e030 patches/sources/net/minecraft/world/entity/ai/goal/EatBlockGoal.java.patch(Paper 26.3)
     */
    public static void griefEatGrass(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), true)) {
            level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, pos, net.minecraft.world.level.block.Block.getId(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: paper-server@e415f5e030 patches/sources/net/minecraft/world/level/block/CropBlock.java.patch(Paper 26.3)
     */
    public static void griefCrop(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING) || !(entity instanceof net.minecraft.world.entity.monster.Ravager)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true)) {
            level.destroyBlock(pos, true, entity);
        }
    }

    /**
     * 燃えている mob が粉雪を溶かす。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: paper-server@e415f5e030 patches/sources/net/minecraft/world/level/block/PowderSnowBlock.java.patch(Paper 26.3)
     */
    public static void griefSnow(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || !(level instanceof net.minecraft.server.level.ServerLevel) || ((net.minecraft.server.level.ServerLevel) level).getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING) || entity instanceof net.minecraft.world.entity.player.Player || !entity.isOnFire() || !entity.mayInteract((net.minecraft.server.level.ServerLevel) level, pos)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true)) {
            level.destroyBlock(pos, false);
        }
    }

    public static boolean listeningEntityChangeBlock() {
        return listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList());
    }

    /**
     * ケーキを食べる。EntityChangeBlockEvent。取り消されたら体力の表示を送り直して PASS。
     *
     * @return 食べてよいか
     */
    public static boolean cakeEat(final LevelAccessor level, final BlockPos pos, final BlockState state,
                                  final net.minecraft.world.entity.player.Player player) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return true;
        }

        final int bites = state.getValue(net.minecraft.world.level.block.CakeBlock.BITES);
        final BlockState newState = bites < net.minecraft.world.level.block.CakeBlock.MAX_BITES
                ? state.setValue(net.minecraft.world.level.block.CakeBlock.BITES, bites + 1)
                : level.getFluidState(pos).createLegacyBlock();

        if (CraftEventFactory.callEntityChangeBlockEvent(player, pos, newState)) {
            return true;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.getBukkitEntity().sendHealthUpdate();
        }

        return false;
    }

    /**
     * EntityCombustByBlockEvent。火のブロックが燃やす直前。
     *
     * @return 燃やしてよいか。取り消されたら Paper と同じく残り火の時間を 1 戻す
     */
    public static boolean combustByBlock(final Entity entity, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityCombustByBlockEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.EntityCombustByBlockEvent event = new org.bukkit.event.entity.EntityCombustByBlockEvent(
                bukkit(entity.level(), pos), entity.getBukkitEntity(), 8.0F);

        if (event.callEvent()) {
            // 効かないもの: 燃える長さ(vanilla の 8 秒のまま)
            return true;
        }

        entity.setRemainingFireTicks(entity.getRemainingFireTicks() - 1);

        return false;
    }

    // ------------------------------------------------------------ ブロックの消滅・生成・変化

    /**
     * BlockFadeEvent。消える(溶ける・燃え尽きる・足場が落ちる)直前。
     *
     * @return 消してよいか
     */
    public static boolean fade(final net.minecraft.world.level.LevelReader level, final BlockPos pos, final BlockState newState) {
        if (!(level instanceof Level accessor) || !listening(org.bukkit.event.block.BlockFadeEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callBlockFadeEvent(accessor, pos, newState).isCancelled();
    }

    public static boolean listeningFade() {
        return listening(org.bukkit.event.block.BlockFadeEvent.getHandlerList());
    }

    /**
     * 氷が溶ける。消えるか水になるかは vanilla と同じ判定で決める。
     *
     * @return 溶かしてよいか
     */
    public static boolean iceMelt(final Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockFadeEvent.getHandlerList())) {
            return true;
        }

        final boolean evaporates = level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.WATER_EVAPORATES, pos);

        return fade(level, pos, evaporates ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
    }

    /**
     * BlockFormEvent(返り値で状態を決める形: コンクリートパウダーが固まる)。
     *
     * <p>効かないもの: {@code getNewState()} の書き換え(vanilla が返す式を変えられない)。
     *
     * @return 固めてよいか
     */
    public static boolean listeningForm() {
        return listening(org.bukkit.event.block.BlockFormEvent.getHandlerList());
    }

    public static boolean formReturn(final LevelAccessor level, final BlockPos pos, final BlockState newState) {
        if (!(level instanceof Level world) || !listening(org.bukkit.event.block.BlockFormEvent.getHandlerList())) {
            return true;
        }

        final CraftBlockState snapshot = CraftBlockStates.getBlockState(world, pos);
        snapshot.setBlock(newState);

        return new org.bukkit.event.block.BlockFormEvent(snapshot.getBlock(), snapshot).callEvent();
    }

    /**
     * BlockPhysicsEvent(草花が支えを失って消える)。
     *
     * @return 消してよいか
     */
    public static boolean vegetationPhysics(final BlockState state, final net.minecraft.world.level.LevelReader level, final BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel) || !listening(org.bukkit.event.block.BlockPhysicsEvent.getHandlerList())) {
            return true;
        }

        if (state.canSurvive(level, pos)) {
            return true;
        }

        return !CraftEventFactory.callBlockPhysicsEvent(serverLevel, pos).isCancelled();
    }

    /**
     * 火が広がる。BlockIgniteEvent(SPREAD)と BlockSpreadEvent。置く前。
     *
     * <p>効かないもの: BlockSpreadEvent の {@code getNewState()} の書き換え。
     *
     * @return 置いてよいか
     */
    public static boolean fireSpread(final ServerLevel level, final BlockPos from, final BlockPos to, final BlockState fire) {
        if (level.getBlockState(to).is(net.minecraft.world.level.block.Blocks.FIRE)) {
            return true;
        }

        if (listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList())
                && CraftEventFactory.callBlockIgniteEvent(level, to, from).isCancelled()) {
            return false;
        }

        // BlockSpreadEvent は block-change.rules の blockSpread が置いたあとで出す(ここでも出すと 2 回になる)
        return true;
    }

    /** 火が広がるときだけ、vanilla は同じ判定を先に済ませているので二重に判定しない。 */
    public static boolean listeningFireSpread() {
        return listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList());
    }

    private static BlockPos fireSource;

    /** 火の tick で、燃やす側の位置を置く(BlockBurnEvent の igniting block)。 */
    public static void fireSource(final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockBurnEvent.getHandlerList())) {
            return;
        }

        fireSource = pos;
    }

    /**
     * BlockBurnEvent。隣のブロックを燃やす(消す)直前。
     *
     * @return 燃やしてよいか
     */
    public static boolean burn(final Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockBurnEvent.getHandlerList())) {
            return true;
        }

        final BlockPos source = fireSource;

        return new org.bukkit.event.block.BlockBurnEvent(bukkit(level, pos), source == null ? null : bukkit(level, source)).callEvent();
    }

    /**
     * EntityConstructEvent(カボチャでゴーレムを組む)。vanilla が型のブロックを消す前。
     * Paper はゴーレムの位置を決めたあと、ブロックを消す前に出し、取り消されたら何も消さずに抜ける。
     * vanilla は位置をブロックを消したあとで決めるので、vanilla と同じ式の位置を先に入れてから出す
     * (ゴーレムはまだ世界にいない。vanilla があとで同じ値を入れ直す)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/level/block/CarvedPumpkinBlock.java.patch:20,35
     *
     * @return 取り消されたか。true なら呼び手は何も消さずに抜ける。登録が無ければ false
     */
    public static boolean construct(final Entity golem, final Level level,
                                    final net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch match,
                                    final BlockPos spawnPos) {
        if (!listening(io.papermc.paper.event.entity.EntityConstructEvent.getHandlerList())) {
            return false;
        }

        golem.snapTo(spawnPos.getX() + 0.5, spawnPos.getY() + 0.05, spawnPos.getZ() + 0.5, 0.0F, 0.0F);

        return !new io.papermc.paper.event.entity.EntityConstructEvent(golem.getBukkitEntity(), CraftBlock.getMatchingBlocks(level, match)).callEvent();
    }

    /**
     * EntityConstructEvent(ウィザー)。vanilla が型のブロックを消す前。
     * Paper は位置と向きを決めて makeInvulnerable を呼んだあと、ブロックを消す前に出し、取り消されたら何も消さずに抜ける。
     * vanilla はそれらをブロックを消したあとで行うので、vanilla と同じ行を先に行ってから出す
     * (ウィザーはまだ世界にいない。vanilla があとで同じ値を入れ直す)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/level/block/WitherSkullBlock.java.patch:26,34
     *
     * @return 取り消されたか。true なら呼び手は何も消さずに抜ける。登録が無ければ false
     */
    public static boolean witherConstruct(final net.minecraft.world.entity.boss.wither.WitherBoss witherBoss, final Level level,
                                          final net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch match) {
        if (!listening(io.papermc.paper.event.entity.EntityConstructEvent.getHandlerList())) {
            return false;
        }

        final BlockPos spawnPos = match.getBlock(1, 2, 0).getPos();
        witherBoss.snapTo(
            spawnPos.getX() + 0.5,
            spawnPos.getY() + 0.55,
            spawnPos.getZ() + 0.5,
            match.getForwards().getAxis() == Direction.Axis.X ? 0.0F : 90.0F,
            0.0F
        );
        witherBoss.yBodyRot = match.getForwards().getAxis() == Direction.Axis.X ? 0.0F : 90.0F;
        witherBoss.makeInvulnerable();

        return !new io.papermc.paper.event.entity.EntityConstructEvent(witherBoss.getBukkitEntity(), CraftBlock.getMatchingBlocks(level, match)).callEvent();
    }

    /**
     * 銅のゴーレムが世界に足されなかったか(EntityConstructEvent か CreatureSpawnEvent で取り消された)。
     * 呼び手は true なら抜けて、銅のブロックの箱への置き換えと spawn を飛ばす。
     * Paper は spawnGolemInWorld のあと {@code !copperGolem.valid} で抜ける。登録が無ければ false で vanilla のまま。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/level/block/CarvedPumpkinBlock.java.patch:7
     */
    public static boolean golemNotAdded(final Entity golem) {
        if (!listening(io.papermc.paper.event.entity.EntityConstructEvent.getHandlerList())) {
            return false;
        }

        return !golem.valid;
    }

    // ------------------------------------------------------------ コンポスター

    private static ItemStack compostStack = ItemStack.EMPTY;
    private static boolean compostCancelled;

    private static boolean listeningCompost(final Entity sourceEntity) {
        return sourceEntity == null
                ? listening(io.papermc.paper.event.block.CompostItemEvent.getHandlerList())
                : listening(io.papermc.paper.event.entity.EntityCompostItemEvent.getHandlerList());
    }

    /** 入れる物を控える({@code addLayer} を呼ぶ直前)。前の取り消しの印も消す。 */
    public static void compostStack(final ItemStack itemStack) {
        compostCancelled = false;
        compostStack = itemStack;
    }

    /**
     * CompostItemEvent / EntityCompostItemEvent(26.3)。{@code addLayer} が増える段の数を決めたあと。
     * 取り消されたら 0 段にして印を残す(呼び出し元が物を減らさずに抜ける)。段の数の差し替えも効く。
     *
     * @return 増やす段の数(登録が無ければ vanilla の数のまま)
     */
    public static int compostLayers(final Entity sourceEntity, final LevelAccessor level, final BlockPos pos, final int layers) {
        final ItemStack item = compostStack;
        compostStack = ItemStack.EMPTY;

        if (!listeningCompost(sourceEntity)) {
            return layers;
        }

        final io.papermc.paper.event.block.CompostItemEvent event = sourceEntity == null
                ? new io.papermc.paper.event.block.CompostItemEvent(bukkit(level, pos), CraftItemStack.asBukkitMirror(item), layers)
                : new io.papermc.paper.event.entity.EntityCompostItemEvent(sourceEntity.getBukkitEntity(), bukkit(level, pos), CraftItemStack.asBukkitMirror(item), layers);

        if (!event.callEvent()) {
            compostCancelled = true;

            return 0;
        }

        return event.getLevelsToRaise();
    }

    /** EntityChangeBlockEvent(段が上がる直前、入れた実体があるときだけ)。取り消されたら印を残す。 */
    public static boolean compostChange(final Entity sourceEntity, final BlockPos pos, final BlockState newState) {
        if (sourceEntity == null || !listeningEntityChangeBlock()) {
            return true;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(sourceEntity, pos, newState)) {
            compostCancelled = true;

            return false;
        }

        return true;
    }

    /** 入れた側で、取り消されたかを読む(読むと消える)。 */
    public static boolean compostCancelled() {
        final boolean cancelled = compostCancelled;
        compostCancelled = false;

        return cancelled;
    }

    // ------------------------------------------------------------ ホッパー・ドロッパー

    /** PrepareHopperTransferEvent でプラグインが止めた枠(1 ビットが 1 枠)。直前の {@link #hopperPrepare} が置き、ループの中で読む。 */
    private static long hopperDisallowed;

    /**
     * PrepareHopperTransferEvent。ホッパーが出す・取る前に 1 回。止めた枠は {@link #hopperSlotBlocked} でループが飛ばす。
     * 元の入れ物が空なら出さない(Paper と同じ)。Paper は止めた枠を局所変数に持つが、Shifu は欄に持つ
     * (公式に無い局所変数を足さないため)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/world/level/block/entity/HopperBlockEntity.java.patch
     * (callPrepareTransferEvent)
     */
    public static void hopperPrepare(final Container source, final Container destination, final boolean sourceInitiated) {
        hopperDisallowed = 0L;
        if (!listening(io.papermc.paper.event.inventory.PrepareHopperTransferEvent.getHandlerList()) || source.isEmpty()) {
            return;
        }

        final io.papermc.paper.event.inventory.PaperPrepareHopperTransferEvent event =
                new io.papermc.paper.event.inventory.PaperPrepareHopperTransferEvent(inventoryOf(source), inventoryOf(destination), sourceInitiated);
        event.callEvent();
        hopperDisallowed = event.getDisallowedSlots();
    }

    /** 直前の {@link #hopperPrepare} で止められた枠か(Paper の isSlotDisallowed と同じ式。64 以上の枠は 64 で割った余りの位置を見る)。 */
    public static boolean hopperSlotBlocked(final int slot) {
        return hopperDisallowed != 0L && (hopperDisallowed & (1L << slot)) != 0;
    }

    private static org.bukkit.inventory.Inventory inventoryOf(final Container container) {
        if (container instanceof net.minecraft.world.CompoundContainer compound) {
            return new org.bukkit.craftbukkit.inventory.CraftInventoryDoubleChest(compound);
        }

        if (container.getOwner() != null) {
            return container.getOwner().getInventory();
        }

        return new org.bukkit.craftbukkit.inventory.CraftInventory(container);
    }

    /**
     * InventoryMoveItemEvent。ホッパーとドロッパーが容器へ 1 個入れる直前、ホッパーが容器から
     * 1 個取る直前。
     *
     * <p>効かないもの: {@code setItem} での差し替え(vanilla の行が取り出して渡す)。
     * Spigot の hopperAmount(まとめて運ぶ数)は入れていない。
     *
     * @return 運んでよいか。取り消されたら Paper と同じくホッパーに待ち時間 8 tick を置く
     */
    public static boolean moveItem(final Container from, final Container to, final ItemStack itemStack, final boolean didSourceInitiate,
                                   final net.minecraft.world.level.block.entity.HopperBlockEntity cooldownTarget) {
        if (!listening(org.bukkit.event.inventory.InventoryMoveItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.inventory.InventoryMoveItemEvent event = new org.bukkit.event.inventory.InventoryMoveItemEvent(
                inventoryOf(from), CraftItemStack.asBukkitMirror(itemStack.copyWithCount(1)), inventoryOf(to), didSourceInitiate);

        if (event.callEvent()) {
            return true;
        }

        if (cooldownTarget != null) {
            cooldownTarget.setCooldown(8);
        }

        return false;
    }

    /**
     * InventoryPickupItemEvent。ホッパーが落ちているアイテムを拾う直前。
     *
     * @return 拾ってよいか
     */
    public static boolean pickupItem(final Container container, final ItemEntity entity) {
        if (!listening(org.bukkit.event.inventory.InventoryPickupItemEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.inventory.InventoryPickupItemEvent(
                inventoryOf(container), (org.bukkit.entity.Item) entity.getBukkitEntity()).callEvent();
    }

    public static boolean listeningHopperSearch() {
        return listening(org.bukkit.event.inventory.HopperInventorySearchEvent.getHandlerList());
    }

    /**
     * HopperInventorySearchEvent。ホッパーが相手の容器を探した結果を差し替える。
     * 登録があるときだけ呼ばれ、vanilla の返り値の代わりになる。
     */
    public static Container hopperSearch(final Level level, final BlockPos hopper, final BlockPos searched, final Container found,
                                         final org.bukkit.event.inventory.HopperInventorySearchEvent.ContainerType type) {
        final org.bukkit.event.inventory.HopperInventorySearchEvent event = new org.bukkit.event.inventory.HopperInventorySearchEvent(
                found == null ? null : new org.bukkit.craftbukkit.inventory.CraftInventory(found), type, bukkit(level, hopper), bukkit(level, searched));
        event.callEvent();

        return event.getInventory() == null ? null : ((org.bukkit.craftbukkit.inventory.CraftInventory) event.getInventory()).getInventory();
    }

    // ------------------------------------------------------------ レッドストーン

    /**
     * BlockRedstoneEvent(0 か 15 の二値)。
     *
     * @return 変えてよいか(プラグインが値を元に戻していないか)
     */
    public static boolean binaryRedstone(final LevelAccessor level, final BlockPos pos, final boolean willBePowered) {
        if (!listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callBinaryRedstoneChange(level, pos, willBePowered);
    }

    /**
     * BlockRedstoneEvent(強さ)。レッドストーンダストの評価と的ブロック。
     *
     * @return プラグインが決めた強さ。登録が無ければそのまま
     */
    public static int redstoneChange(final LevelAccessor level, final BlockPos pos, final int oldCurrent, final int newCurrent) {
        if (oldCurrent == newCurrent || !listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return newCurrent;
        }

        return CraftEventFactory.callRedstoneChange(level, pos, oldCurrent, newCurrent).getNewCurrent();
    }

    /**
     * レッドストーンダスト。Paper は「置かれている状態が今の状態のとき」だけ発火する。
     */
    public static int redstoneWire(final Level level, final BlockPos pos, final BlockState state, final int targetStrength) {
        final int previous = state.getValue(net.minecraft.world.level.block.RedstoneWireBlock.POWER);

        if (previous == targetStrength || level.getBlockState(pos) != state) {
            return targetStrength;
        }

        return redstoneChange(level, pos, previous, targetStrength);
    }

    /** {@link #targetHit} が false を返したときの強さ。取り消しなら -1。 */
    private static int targetStrength;

    /**
     * TargetHitEvent。的に投射物が当たった。
     *
     * <p>プラグインが決めた強さは {@link #targetHitStrength} で渡す。戻り値で渡して呼ぶ側の
     * 局所変数に受けると、公式の {@code updateRedstoneOutput} にもある int の局所変数が増え、
     * MixinExtras の {@code @Local int} の候補が増える。
     *
     * @return vanilla の強さのまま進めてよいか。false なら {@link #targetHitStrength} を見る
     */
    public static boolean targetHit(final LevelAccessor level, final net.minecraft.world.phys.BlockHitResult hitResult, final Entity entity, final int strength) {
        if (!(entity instanceof net.minecraft.world.entity.projectile.Projectile)
                || !listening(io.papermc.paper.event.block.TargetHitEvent.getHandlerList())) {
            return true;
        }

        final io.papermc.paper.event.block.TargetHitEvent event = new io.papermc.paper.event.block.TargetHitEvent(
                (org.bukkit.entity.Projectile) entity.getBukkitEntity(), CraftBlock.at(level, hitResult.getBlockPos()),
                CraftBlock.notchToBlockFace(hitResult.getDirection()), strength);

        if (!event.callEvent()) {
            targetStrength = -1;

            return false;
        }

        if (event.getSignalStrength() == strength) {
            return true;
        }

        targetStrength = event.getSignalStrength();

        return false;
    }

    /** {@link #targetHit} が false を返したときの強さ。取り消しなら -1。 */
    public static int targetHitStrength() {
        return targetStrength;
    }

    /**
     * BlockRedstoneEvent(的の出力)。{@code TargetBlock.setOutputPower} の書き込みの前。
     * 強さが変えられたら、ここで変えた強さを書いて tick を予約し、false を返す
     * (強さを呼ぶ側の局所変数に受けると、公式にもある int の {@code @Local} の候補が増える)。
     *
     * @return vanilla の行で書いてよいか
     */
    public static boolean targetPower(final LevelAccessor level, final BlockPos pos, final BlockState state,
                                      final int strength, final int duration) {
        if (!listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return true;
        }

        final int power = redstoneChange(level, pos,
                state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER), strength);

        if (power == strength) {
            return true;
        }

        level.setBlock(pos, state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER, power),
                net.minecraft.world.level.block.Block.UPDATE_ALL);
        level.scheduleTick(pos, state.getBlock(), duration);

        return false;
    }

    // ------------------------------------------------------------ トリップワイヤーフック

    /**
     * BlockRedstoneEvent(トリップワイヤーフック)。電源が変わるときだけ発火する。
     *
     * @return そのフックの状態を書いてよいか
     */
    public static boolean tripwireHook(final Level level, final BlockPos pos, final boolean wasPowered, final boolean powered) {
        if (wasPowered == powered) {
            return true;
        }

        return binaryRedstone(level, pos, powered);
    }

    // ------------------------------------------------------------ スポンジ

    private static List<CraftBlockState> spongeAbsorbed;

    /** 吸い始める前に、控えの入れ物を用意する。登録が無ければ何もしない。 */
    public static void spongeBegin() {
        spongeAbsorbed = listening(org.bukkit.event.block.SpongeAbsorbEvent.getHandlerList()) ? new ArrayList<>() : null;
    }

    /** 吸う(空気にする)ブロックの控え。探索のラムダの中で、置く前に呼ぶ。 */
    public static void spongeBefore(final Level level, final BlockPos pos) {
        if (spongeAbsorbed != null) {
            spongeAbsorbed.add(CraftBlockStates.getBlockState(level, pos));
        }
    }

    /**
     * SpongeAbsorbEvent。vanilla が水を消したあと、スポンジを濡らす前。取り消されたら控えに戻す。
     *
     * <p>効かないもの: 昆布などの落とし物は取り消しても出る(vanilla が先に落とす)。
     * イベントの blocks の書き換え。
     *
     * @return スポンジを濡らしてよいか
     */
    public static boolean spongeAbsorb(final Level level, final BlockPos sponge) {
        final List<CraftBlockState> before = spongeAbsorbed;
        spongeAbsorbed = null;

        if (before == null || before.isEmpty()) {
            return true;
        }

        final List<org.bukkit.block.BlockState> after = new ArrayList<>();

        for (final CraftBlockState state : before) {
            after.add(CraftBlockStates.getBlockState(level, state.getPosition()));
        }

        if (new org.bukkit.event.block.SpongeAbsorbEvent(bukkit(level, sponge), after).callEvent()) {
            return true;
        }

        for (int i = before.size() - 1; i >= 0; i--) {
            before.get(i).place(Block.UPDATE_ALL);
        }

        return false;
    }

    // ------------------------------------------------------------ 流体

    /**
     * BlockFromToEvent。流体が隣へ広がる直前。
     *
     * @return 広がってよいか
     */
    public static boolean fromTo(final ServerLevel level, final BlockPos from, final Direction direction) {
        if (!listening(org.bukkit.event.block.BlockFromToEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.block.BlockFromToEvent(bukkit(level, from), CraftBlock.notchToBlockFace(direction)).callEvent();
    }

    /**
     * FluidLevelChangeEvent。流体の段が変わる直前。
     *
     * @return 置く状態。取り消されたら null
     */
    public static BlockState fluidLevelChange(final ServerLevel level, final BlockPos pos, final BlockState newState) {
        if (!listening(org.bukkit.event.block.FluidLevelChangeEvent.getHandlerList())) {
            return newState;
        }

        final org.bukkit.event.block.FluidLevelChangeEvent event = CraftEventFactory.callFluidLevelChangeEvent(level, pos, newState);

        if (event.isCancelled()) {
            return null;
        }

        return ((org.bukkit.craftbukkit.block.data.CraftBlockData) event.getNewData()).getState();
    }

    // ------------------------------------------------------------ 振動

    public static boolean listeningReceiveGameEvent() {
        return listening(org.bukkit.event.block.BlockReceiveGameEvent.getHandlerList());
    }

    /**
     * BlockReceiveGameEvent。スカルクセンサーなどが振動を受ける直前。登録があるときだけ呼ばれる。
     *
     * <p>効かないもの: vanilla が受けないと判定したものを、取り消しを外して受けさせること。
     *
     * @return 受けてよいか
     */
    public static boolean receiveGameEvent(final ServerLevel level, final net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event,
                                           final net.minecraft.world.level.gameevent.GameEvent.Context context, final Vec3 destination, final boolean vanillaReceives) {
        final Entity entity = context.sourceEntity();
        final org.bukkit.event.block.BlockReceiveGameEvent bukkitEvent = new org.bukkit.event.block.BlockReceiveGameEvent(
                org.bukkit.craftbukkit.CraftGameEvent.minecraftHolderToBukkit(event), bukkit(level, BlockPos.containing(destination)),
                entity == null ? null : entity.getBukkitEntity());
        bukkitEvent.setCancelled(!vanillaReceives);
        bukkitEvent.callEvent();

        return !bukkitEvent.isCancelled();
    }

    // ------------------------------------------------------------ ポータル

    /**
     * EntityPortalEnterEvent。ネザーポータルの中に入った。
     *
     * @return 続けてよいか
     */
    public static boolean portalEnter(final Entity entity, final Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityPortalEnterEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityPortalEnterEvent(entity.getBukkitEntity(),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level), org.bukkit.PortalType.NETHER).callEvent();
    }

    /**
     * EntityPortalReadyEvent。行き先の世界が決まった直後。
     *
     * @return 行き先の世界。取り消されたら null(vanilla は null なら移動しない)
     */
    public static ServerLevel portalReady(final Entity entity, final ServerLevel newLevel) {
        if (!listening(io.papermc.paper.event.entity.EntityPortalReadyEvent.getHandlerList())) {
            return newLevel;
        }

        final io.papermc.paper.event.entity.EntityPortalReadyEvent event = new io.papermc.paper.event.entity.EntityPortalReadyEvent(
                entity.getBukkitEntity(), newLevel == null ? null : newLevel.getWorld(), org.bukkit.PortalType.NETHER);

        if (!event.callEvent()) {
            return null;
        }

        return event.getTargetWorld() == null ? null : ((org.bukkit.craftbukkit.CraftWorld) event.getTargetWorld()).getHandle();
    }

    /**
     * EntityPortalEvent / PlayerPortalEvent。ネザーの出口を探す直前(Paper の handlePortalEvents)。
     *
     * <p>効かないもの: 探す半径・作る半径の差し替え(vanilla の {@code getExitPortal} は自分の値を使う)。
     * 行き先の世界と位置の差し替えは効く。
     *
     * @return 行き先。取り消されたら null
     */
    public static org.bukkit.craftbukkit.event.PortalEventResult portalDestination(final Entity entity, final ServerLevel newLevel, final BlockPos approximateExitPos) {
        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.handlePortalEvents(entity, org.bukkit.craftbukkit.util.CraftLocation.toBukkit(approximateExitPos, newLevel),
                org.bukkit.PortalType.NETHER, 128, 16);
    }

    public static boolean listeningPortal() {
        return listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList())
                || listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList());
    }

    // ------------------------------------------------------------ 書見台・看板・鐘

    /**
     * PlayerInsertLecternBookEvent。本を置く直前。
     *
     * <p>効かないもの: {@code setBook} での差し替え(vanilla の行が渡す本を変えられない)。
     *
     * @return 置いてよいか
     */
    public static boolean insertLecternBook(final LivingEntity sourceEntity, final Level level, final BlockPos pos, final ItemStack book) {
        if (!(sourceEntity instanceof ServerPlayer player)
                || !listening(io.papermc.paper.event.player.PlayerInsertLecternBookEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerInsertLecternBookEvent(player.getBukkitEntity(), bukkit(level, pos),
                CraftItemStack.asBukkitMirror(book.copyWithCount(1))).callEvent();
    }

    /**
     * BlockRedstoneEvent(書見台のページ送りの信号)。
     *
     * @return 変えてよいか
     */
    public static boolean lecternPowered(final Level level, final BlockPos pos, final BlockState state, final boolean isPowered) {
        if (state.getValue(net.minecraft.world.level.block.LecternBlock.POWERED) == isPowered) {
            return true;
        }

        return binaryRedstone(level, pos, isPowered);
    }

    /**
     * UncheckedSignChangeEvent に渡す行(濾す前の文)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch(Add API for client-side signs)
     */
    public static List<net.kyori.adventure.text.Component> rawSignLines(final List<net.minecraft.server.network.FilteredText> lines) {
        final List<net.kyori.adventure.text.Component> components = new ArrayList<>(lines.size());

        for (final net.minecraft.server.network.FilteredText line : lines) {
            components.add(net.kyori.adventure.text.Component.text(line.raw()));
        }

        return components;
    }

    private static net.minecraft.world.level.block.entity.SignText signOriginal;

    /** 書く前の文を控える(26.3)。登録が無ければ何もしない。 */
    public static void signBefore(final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                  final net.minecraft.world.level.block.entity.SignTextSlot slot) {
        signOriginal = listening(org.bukkit.event.block.SignChangeEvent.getHandlerList()) ? sign.getText(slot) : null;
    }

    /**
     * SignChangeEvent(26.3)。vanilla が文を書いたあと。取り消されたら書く前の文に戻し、
     * 行が差し替えられたらその行を置き直す。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/level/block/entity/SignBlockEntity.java.patch(26.3 の updateMessages)
     */
    public static void signAfter(final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                 final net.minecraft.world.entity.player.Player player,
                                 final net.minecraft.world.level.block.entity.SignTextSlot slot,
                                 final List<net.minecraft.server.network.FilteredText> lines) {
        final net.minecraft.world.level.block.entity.SignText original = signOriginal;
        signOriginal = null;

        if (original == null || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        final net.minecraft.world.level.block.entity.SignText written = sign.getText(slot);
        final List<net.minecraft.network.chat.Component> messages = written.getMessages(player.isTextFilteringEnabled());
        final List<net.kyori.adventure.text.Component> componentLines = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            componentLines.add(io.papermc.paper.adventure.PaperAdventure.asAdventure(messages.get(i)));
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), serverPlayer.getBukkitEntity(), new ArrayList<>(componentLines),
                org.bukkit.craftbukkit.block.sign.CraftSignSide.fromVanilla(slot));

        if (!event.callEvent()) {
            sign.setText(original, slot);
            return;
        }

        final net.minecraft.network.chat.Component[] components = org.bukkit.craftbukkit.block.CraftSign.sanitizeLines(event.lines());
        net.minecraft.world.level.block.entity.SignText.Mutable result = null;

        for (int i = 0; i < components.length; i++) {
            if (!java.util.Objects.equals(componentLines.get(i), event.line(i))) {
                result = (result == null ? written.asMutable() : result).setLine(i, components[i]);
            }
        }

        if (result != null) {
            sign.setText(result.asImmutable(), slot);
        }
    }

    /**
     * PlayerSignCommandPreprocessEvent。看板のコマンドを実行する直前。
     *
     * <p>効かないもの: {@code setMessage} での差し替え、実行するプレイヤーの差し替え。
     *
     * @return 実行してよいか
     */
    public static boolean signCommand(final net.minecraft.world.level.block.entity.SignBlockEntity sign, final ServerLevel level,
                                      final net.minecraft.world.entity.player.Player player, final String command,
                                      final net.minecraft.world.level.block.entity.SignTextSlot slot) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !listening(io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        final String commandLine = command.startsWith("/") ? command : "/" + command;

        return new io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent(serverPlayer.getBukkitEntity(), commandLine,
                new org.bukkit.craftbukkit.util.LazyPlayerSet(level.getServer()),
                (org.bukkit.block.Sign) bukkit(sign.getLevel(), sign.getBlockPos()).getState(),
                org.bukkit.craftbukkit.block.sign.CraftSignSide.fromVanilla(slot)).callEvent();
    }

    private static BlockPos bellPos;
    private static java.util.Set<LivingEntity> bellHidden;

    /**
     * BellResonateEvent。光らせる襲撃者の一覧をプラグインが変えられる。vanilla の stream は
     * 変えられないので、外されたものは {@link #revealRaider} で止め、足されたものはここで光らせる。
     *
     * @param inRange vanilla と同じ条件で絞った襲撃者
     */
    public static void bellResonate(final Level level, final BlockPos pos, final List<LivingEntity> nearby,
                                    final java.util.function.Predicate<LivingEntity> inRange) {
        bellPos = pos;
        bellHidden = null;

        if (!listening(org.bukkit.event.block.BellResonateEvent.getHandlerList())) {
            return;
        }

        final List<LivingEntity> vanilla = nearby.stream().filter(inRange).toList();
        final List<org.bukkit.entity.LivingEntity> raiders = new ArrayList<>();

        for (final LivingEntity entity : vanilla) {
            raiders.add((org.bukkit.entity.LivingEntity) entity.getBukkitEntity());
        }

        final java.util.Set<LivingEntity> chosen = new java.util.HashSet<>(
                CraftEventFactory.handleBellResonateEvent(level, pos, raiders).toList());
        final java.util.Set<LivingEntity> hidden = new java.util.HashSet<>(vanilla);
        hidden.removeAll(chosen);
        bellHidden = hidden;

        for (final LivingEntity entity : chosen) {
            if (!vanilla.contains(entity) && revealRaider(entity)) {
                entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 60));
            }
        }
    }

    /**
     * BellRevealRaiderEvent。1 体ずつ光らせる直前。
     *
     * @return 光らせてよいか
     */
    public static boolean revealRaider(final LivingEntity raider) {
        if (bellHidden != null && bellHidden.contains(raider)) {
            return false;
        }

        if (bellPos == null || !listening(io.papermc.paper.event.block.BellRevealRaiderEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.block.BellRevealRaiderEvent(bukkit(raider.level(), bellPos),
                (org.bukkit.entity.Raider) raider.getBukkitEntity()).callEvent();
    }

    // ------------------------------------------------------------ ミツバチ

    /**
     * EntityEnterBlockEvent。ハチが巣に入る直前。
     *
     * @return 入ってよいか
     */
    public static boolean enterHive(final BlockEntity hive, final net.minecraft.world.entity.animal.bee.Bee bee) {
        if (hive.getLevel() == null || !listening(org.bukkit.event.entity.EntityEnterBlockEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityEnterBlockEvent(bee.getBukkitEntity(), bukkit(hive.getLevel(), hive.getBlockPos())).callEvent();
    }

    // ------------------------------------------------------------ 醸造台

    private static boolean brewingConsumes = true;

    /**
     * BrewingStandFuelEvent(26.3)。vanilla が燃料の使える回数を入れたあと。
     * 取り消されたら 0 を返し、{@link #brewingFuelCancelled} が真になる(呼ぶ側は抜ける)。
     *
     * @return 使える回数(登録が無ければ vanilla の値のまま)
     */
    public static int brewingFuelPower(final Level level, final BlockPos pos, final ItemStack fuel, final int uses) {
        brewingFuelCancelled = false;
        brewingConsumes = true;

        if (!listening(org.bukkit.event.inventory.BrewingStandFuelEvent.getHandlerList())) {
            return uses;
        }

        final org.bukkit.event.inventory.BrewingStandFuelEvent event = new org.bukkit.event.inventory.BrewingStandFuelEvent(
                bukkit(level, pos), CraftItemStack.asBukkitMirror(fuel), uses);

        if (!event.callEvent()) {
            brewingFuelCancelled = true;

            return 0;
        }

        brewingConsumes = event.isConsuming();
        listenedFuel = true;

        return event.getFuelPower();
    }

    private static boolean brewingFuelCancelled;
    private static boolean listenedFuel;

    /** 直前の BrewingStandFuelEvent が取り消されたか(読むと消える)。 */
    public static boolean brewingFuelCancelled() {
        final boolean cancelled = brewingFuelCancelled;
        brewingFuelCancelled = false;

        return cancelled;
    }

    /** 燃料を減らしてよいか。発火したときは Paper と同じく、回数が 0 より大きく isConsuming のときだけ。 */
    public static boolean brewingConsumes(final int fuel) {
        final boolean listened = listenedFuel;
        listenedFuel = false;

        return !listened || (fuel > 0 && brewingConsumes);
    }

    /**
     * BrewingStartEvent。醸造を始めた直後(vanilla が醸造の時間を入れたあと)。
     *
     * <p>効かないもの: {@code setRecipeBrewTime}(Paper だけの欄)。
     *
     * @return 醸造にかかる時間
     */
    public static int brewingStart(final Level level, final BlockPos pos, final ItemStack ingredient, final int vanilla) {
        if (!listening(org.bukkit.event.block.BrewingStartEvent.getHandlerList())) {
            return vanilla;
        }

        final org.bukkit.event.block.BrewingStartEvent event = new org.bukkit.event.block.BrewingStartEvent(
                bukkit(level, pos), CraftItemStack.asBukkitMirror(ingredient), vanilla);
        event.callEvent();

        return event.getBrewingTime();
    }

    /**
     * BrewEvent の前の控え(26.3)。登録があれば、結果を入れる前の 3 つの瓶を控える。
     *
     * @return 入れる前の 3 つ。登録が無いとき、醸造台の持ち主が無いときは空の一覧
     */
    public static List<ItemStack> brewBefore(final Level level, final BlockPos pos, final net.minecraft.core.NonNullList<ItemStack> items) {
        if (!listening(org.bukkit.event.inventory.BrewEvent.getHandlerList())
                || !(level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity entity)
                || entity.getOwner() == null) {
            return List.of();
        }

        return List.of(items.get(0), items.get(1), items.get(2));
    }

    /**
     * BrewEvent(26.3)。vanilla が結果を入れたあと。取り消されたら入れる前の物に戻す。
     * プラグインが差し替えた結果はここで置き直す。
     *
     * @return 続けてよいか(取り消されたら false。呼ぶ側は材料を減らさずに抜ける)
     */
    public static boolean brewAfter(final Level level, final BlockPos pos, final net.minecraft.core.NonNullList<ItemStack> items,
                                    final List<ItemStack> before) {
        if (before.isEmpty()
                || !(level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity entity)) {
            return true;
        }

        final List<org.bukkit.inventory.ItemStack> results = new ArrayList<>(3);

        for (int dest = 0; dest < 3; dest++) {
            results.add(dest, CraftItemStack.asBukkitMirror(items.get(dest)));
        }

        final org.bukkit.event.inventory.BrewEvent event = new org.bukkit.event.inventory.BrewEvent(
                bukkit(level, pos), (org.bukkit.inventory.BrewerInventory) entity.getOwner().getInventory(), results, entity.fuel);

        if (!event.callEvent()) {
            for (int dest = 0; dest < 3; dest++) {
                items.set(dest, before.get(dest));
            }

            return false;
        }

        for (int dest = 0; dest < 3; dest++) {
            final ItemStack result = dest < results.size() ? CraftItemStack.asNMSCopy(results.get(dest)) : ItemStack.EMPTY;

            if (!ItemStack.matches(items.get(dest), result)) {
                items.set(dest, result);
            }
        }

        return true;
    }

    // ------------------------------------------------------------ かまど

    private static boolean furnaceConsumesFuel = true;

    /**
     * FurnaceBurnEvent。燃料に火を付ける直前。
     *
     * <p>{@code setBurning(false)} は燃焼時間 0 として扱う(Paper は時間を入れたまま火を付けない)。
     *
     * @return 燃焼時間。取り消されたら -1(tick を抜ける。Paper と同じ)
     */
    public static int furnaceBurn(final ServerLevel level, final BlockPos pos, final ItemStack fuel, final int burnTime) {
        if (!listening(org.bukkit.event.inventory.FurnaceBurnEvent.getHandlerList())) {
            return burnTime;
        }

        furnaceConsumesFuel = true;

        final org.bukkit.event.inventory.FurnaceBurnEvent event = new org.bukkit.event.inventory.FurnaceBurnEvent(
                bukkit(level, pos), CraftItemStack.asBukkitMirror(fuel), burnTime);

        if (!event.callEvent()) {
            return -1;
        }

        furnaceConsumesFuel = event.willConsumeFuel();

        return event.isBurning() ? event.getBurnTime() : 0;
    }

    /**
     * 燃料を減らしてよいか。登録が無ければ見ない({@link #furnaceBurn} は登録があるときだけ欄を書くので、
     * 前にイベントが false にした値が残っていることがある)。
     */
    public static boolean furnaceConsumesFuel() {
        return !listening(org.bukkit.event.inventory.FurnaceBurnEvent.getHandlerList()) || furnaceConsumesFuel;
    }

    public static boolean listeningFurnaceStart() {
        return listening(org.bukkit.event.inventory.FurnaceStartSmeltEvent.getHandlerList());
    }

    /**
     * FurnaceStartSmeltEvent。焼き始め(cookingTimer が 0)のとき。登録があるときだけ呼ばれる。
     *
     * @return 焼くのにかかる時間
     */
    public static int furnaceStartSmelt(final ServerLevel level, final BlockPos pos, final ItemStack ingredient,
                                        final net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe) {
        final org.bukkit.event.inventory.FurnaceStartSmeltEvent event = new org.bukkit.event.inventory.FurnaceStartSmeltEvent(
                bukkit(level, pos), CraftItemStack.asBukkitMirror(ingredient),
                (org.bukkit.inventory.CookingRecipe<?>) recipe.toBukkitRecipe(), recipe.value().cookingTime());
        event.callEvent();

        return event.getTotalCookTime();
    }

    /** {@link #furnaceSmelt} が決めた結果。登録が無ければ null(vanilla の結果のまま)。 */
    private static ItemStack smeltResult;

    /**
     * FurnaceSmeltEvent。焼き上がりを結果の枠に入れる直前(呼び出し側で)。
     *
     * <p>入れる結果は {@link #smeltResult} で渡す。戻り値で渡して呼ぶ側の局所変数に受けると、
     * 公式の {@code serverTick} にもある ItemStack の局所変数が増え、MixinExtras の
     * {@code @Local ItemStack} の候補が増える。
     *
     * @return 入れてよいか。取り消されたとき、差し替えた結果が枠の物と重ねられないときは false
     */
    public static boolean furnaceSmelt(final ServerLevel level, final BlockPos pos, final net.minecraft.core.NonNullList<ItemStack> items,
                                       final ItemStack ingredient, final ItemStack result,
                                       final net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe) {
        smeltResult = null;

        if (!listening(org.bukkit.event.inventory.FurnaceSmeltEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.inventory.FurnaceSmeltEvent event = new org.bukkit.event.inventory.FurnaceSmeltEvent(
                bukkit(level, pos), CraftItemStack.asBukkitMirror(ingredient), CraftItemStack.asBukkitCopy(result),
                (org.bukkit.inventory.CookingRecipe<?>) recipe.toBukkitRecipe());

        if (!event.callEvent()) {
            return false;
        }

        final ItemStack replaced = CraftItemStack.asNMSCopy(event.getResult());
        final ItemStack slot = items.get(2);

        if (!replaced.isEmpty() && !slot.isEmpty() && !CraftItemStack.asBukkitMirror(slot).isSimilar(event.getResult())) {
            return false;
        }

        smeltResult = replaced;

        return true;
    }

    /** {@link #furnaceSmelt} が true を返したときの、入れる結果。vanilla の結果のままなら null。 */
    public static ItemStack smeltResult() {
        return smeltResult;
    }

    private static BlockPos furnaceAt;

    /** 経験値を出す前に、かまどの位置を置く(static な createExperience には渡らない)。 */
    public static void furnaceExpAt(final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            return;
        }

        furnaceAt = pos;
    }

    /**
     * BlockExpEvent。かまどの経験値を出す直前。
     *
     *
     * @return 出す経験値
     */
    public static int furnaceExp(final ServerLevel level, final int xp) {
        final BlockPos pos = furnaceAt;

        if (pos == null || !listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            return xp;
        }

        final org.bukkit.entity.Player shifuTaker = furnaceTaker == null ? null : furnaceTaker.getBukkitEntity();
        final net.minecraft.world.item.ItemStack taken = furnaceTaken;
        final int count = furnaceCount;
        furnaceTaker = null;
        furnaceTaken = null;
        furnaceCount = 0;
        final org.bukkit.event.block.BlockExpEvent event = shifuTaker != null && taken != null
                ? new org.bukkit.event.inventory.FurnaceExtractEvent(shifuTaker, bukkit(level, pos), org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(taken), count, xp)
                : new org.bukkit.event.block.BlockExpEvent(bukkit(level, pos), xp);
        event.callEvent();

        return event.getExpToDrop();
    }

    // ------------------------------------------------------------ 焚き火

    public static boolean listeningCook() {
        return listening(org.bukkit.event.block.BlockCookEvent.getHandlerList());
    }

    /**
     * BlockCookEvent。焚き火の焼き上がりを落とす直前。登録があるときだけ呼ばれる。
     *
     * <p>落とす物は {@link #cookedResult} で渡す。戻り値で渡して呼ぶ側の局所変数に受けると、
     * 公式の {@code cookTick} にもある ItemStack の局所変数が増え、MixinExtras の
     * {@code @Local ItemStack} の候補が増える。
     *
     * @return 落としてよいか。取り消されたら false(tick を抜ける。Paper と同じ)
     */
    public static boolean cook(final Level level, final BlockPos pos, final ItemStack source, final ItemStack result,
                               final org.bukkit.inventory.CookingRecipe<?> recipe) {
        final org.bukkit.event.block.BlockCookEvent event = new org.bukkit.event.block.BlockCookEvent(
                bukkit(level, pos), CraftItemStack.asBukkitMirror(source), CraftItemStack.asBukkitCopy(result), recipe);

        if (!event.callEvent()) {
            return false;
        }

        cookedResult = CraftItemStack.asNMSCopy(event.getResult());

        return true;
    }

    private static ItemStack cookedResult;

    /** {@link #cook} が true を返したときの、落とす物。 */
    public static ItemStack cookedResult() {
        final ItemStack result = cookedResult;
        cookedResult = null;

        return result;
    }

    /**
     * CampfireStartEvent。焚き火に置いた直後(vanilla が時間を入れたあと)。
     *
     * @return 焼くのにかかる時間
     */
    public static int campfireStart(final BlockEntity campfire, final ItemStack placeItem,
                                    final net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.CampfireCookingRecipe> recipe, final int vanilla) {
        if (!listening(org.bukkit.event.block.CampfireStartEvent.getHandlerList())) {
            return vanilla;
        }

        final org.bukkit.event.block.CampfireStartEvent event = new org.bukkit.event.block.CampfireStartEvent(
                bukkit(campfire.getLevel(), campfire.getBlockPos()), CraftItemStack.asBukkitMirror(placeItem),
                (org.bukkit.inventory.CampfireRecipe) recipe.toBukkitRecipe());
        event.callEvent();

        return event.getTotalCookTime();
    }

    // ------------------------------------------------------------ 怪しい砂・トライアルスポナー・宝物庫

    /**
     * EntityChangeBlockEvent(ブラシで怪しい砂を削る)。削る前。
     *
     * @param next 次の段の状態(壊れるなら中身のブロック)
     * @return 削ってよいか
     */
    public static boolean brush(final BlockEntity brushable, final LivingEntity user, final BlockState next) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callEntityChangeBlockEvent(user, brushable.getBlockPos(), next);
    }

    /**
     * BlockDropItemEvent(怪しい砂の中身が出る)。世界に足す直前。
     *
     * @return 足してよいか(取り消されたか、一覧から外されたら足さない)
     */
    public static boolean brushDrop(final BlockEntity brushable, final Level level, final LivingEntity user, final ItemEntity entity) {
        if (!(user instanceof ServerPlayer player) || !listening(org.bukkit.event.block.BlockDropItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.Block block = bukkit(level, brushable.getBlockPos());
        final List<org.bukkit.entity.Item> items = new ArrayList<>();
        items.add((org.bukkit.entity.Item) entity.getBukkitEntity());
        final org.bukkit.event.block.BlockDropItemEvent event = new org.bukkit.event.block.BlockDropItemEvent(
                block, block.getState(), player.getBukkitEntity(), items);

        return event.callEvent() && items.contains(entity.getBukkitEntity());
    }

    /**
     * TrialSpawnerSpawnEvent。世界に足す直前。
     *
     * @return 足してよいか
     */
    public static boolean trialSpawn(final Entity entity, final BlockPos spawnerPos) {
        if (!listening(org.bukkit.event.entity.TrialSpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callTrialSpawnerSpawnEvent(entity, spawnerPos).isCancelled();
    }

    /**
     * BlockDispenseLootEvent。トライアルスポナーと宝物庫が報酬を出す直前。
     *
     * @return 出す物。取り消されたら null
     */
    public static List<ItemStack> dispenseLoot(final ServerLevel level, final BlockPos pos, final net.minecraft.world.entity.player.Player player,
                                               final List<ItemStack> loot, final net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> lootTable) {
        if (!listening(org.bukkit.event.block.BlockDispenseLootEvent.getHandlerList())) {
            return loot;
        }

        final org.bukkit.event.block.BlockDispenseLootEvent event = CraftEventFactory.callBlockDispenseLootEvent(
                level, pos, player, loot, level.getServer().reloadableRegistries().getLootTable(lootTable));

        if (event.isCancelled()) {
            return null;
        }

        return event.getDispensedLoot().stream().map(CraftItemStack::asNMSCopy).toList();
    }

    /**
     * VaultChangeStateEvent。状態を書く直前。
     *
     * <p>効かないもの: 鍵を入れたプレイヤーの紐付け(vanilla の setVaultState には渡らない)。
     * ACTIVE になるときだけ、繋がっているプレイヤーの 1 人を入れる(Paper と同じ)。
     *
     * @return 書いてよいか
     */
    public static boolean vaultState(final ServerLevel level, final BlockPos pos,
                                     final net.minecraft.world.level.block.entity.vault.VaultState from,
                                     final net.minecraft.world.level.block.entity.vault.VaultState to,
                                     final net.minecraft.world.level.block.entity.vault.VaultSharedData sharedData) {
        if (!listening(io.papermc.paper.event.block.VaultChangeStateEvent.getHandlerList())) {
            return true;
        }

        org.bukkit.entity.Player associated = null;

        if (to == net.minecraft.world.level.block.entity.vault.VaultState.ACTIVE) {
            final java.util.Set<java.util.UUID> connected = sharedData.getConnectedPlayers();

            if (!connected.isEmpty()) {
                associated = level.getCraftServer().getPlayer(connected.iterator().next());
            }
        }

        return new io.papermc.paper.event.block.VaultChangeStateEvent(bukkit(level, pos), associated,
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromVanilla(from, org.bukkit.block.data.type.Vault.State.class),
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromVanilla(to, org.bukkit.block.data.type.Vault.State.class)).callEvent();
    }

    /**
     * VaultDisplayItemEvent。飾るアイテムを決めた直後。
     *
     * @return 飾る物。取り消されたら null
     */
    public static ItemStack vaultDisplay(final ServerLevel level, final BlockPos pos, final ItemStack displayItem) {
        if (!listening(org.bukkit.event.block.VaultDisplayItemEvent.getHandlerList())) {
            return displayItem;
        }

        final org.bukkit.event.block.VaultDisplayItemEvent event = CraftEventFactory.callVaultDisplayItemEvent(level, pos, displayItem);

        if (event.isCancelled()) {
            return null;
        }

        return CraftItemStack.asNMSCopy(event.getDisplayItem());
    }

    // ------------------------------------------------------------ 錠

    public static boolean listeningLockCheck() {
        return listening(io.papermc.paper.event.block.BlockLockCheckEvent.getHandlerList());
    }

    // ------------------------------------------------------------ ビーコン

    /** BeaconActivatedEvent / BeaconDeactivatedEvent。段数が 0 と正の間を跨いだとき。 */
    public static void beaconLevels(final Level level, final BlockPos pos, final int previousLevels, final int levels) {
        if (previousLevels <= 0 && levels > 0) {
            if (listening(io.papermc.paper.event.block.BeaconActivatedEvent.getHandlerList())) {
                new io.papermc.paper.event.block.BeaconActivatedEvent(bukkit(level, pos)).callEvent();
            }
        } else if (previousLevels > 0 && levels <= 0) {
            beaconDeactivated(level, pos);
        }
    }

    public static void beaconDeactivated(final Level level, final BlockPos pos) {
        if (level == null || !listening(io.papermc.paper.event.block.BeaconDeactivatedEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.block.BeaconDeactivatedEvent(bukkit(level, pos)).callEvent();
    }

    /**
     * BeaconEffectEvent。1 人ずつ効果を掛ける直前。
     *
     * <p>{@code setEffect} で差し替えられたときは、発火層が差し替えた効果を掛けて false を返す
     * (vanilla の行は飛ばす)。差し替えが無ければ vanilla の行がそのまま掛ける。
     *
     * @return vanilla の行で掛けてよいか
     */
    public static boolean beaconEffect(final Level level, final BlockPos pos, final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, final int duration, final int amplifier, final boolean primary) {
        if (!listening(com.destroystokyo.paper.event.block.BeaconEffectEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.potion.PotionEffect vanilla = org.bukkit.craftbukkit.potion.CraftPotionUtil.toBukkit(
                new net.minecraft.world.effect.MobEffectInstance(effect, duration, amplifier, true, true));
        final com.destroystokyo.paper.event.block.BeaconEffectEvent event = new com.destroystokyo.paper.event.block.BeaconEffectEvent(
                bukkit(level, pos), vanilla, (org.bukkit.entity.Player) player.getBukkitEntity(), primary);

        if (!event.callEvent()) {
            return false;
        }

        if (vanilla.equals(event.getEffect())) {
            return true;
        }

        player.addEffect(org.bukkit.craftbukkit.potion.CraftPotionUtil.fromBukkit(event.getEffect()));

        return false;
    }

    // ------------------------------------------------------------ ハチの巣を刈る

    /**
     * PlayerShearBlockEvent。ハチの巣をハサミで刈る直前。
     *
     * <p>効かないもの: {@code getDrops} の書き換え(落とすのは vanilla のルートテーブル)。
     * イベントの drops は空(落とす物は vanilla が決めるまで分からない)。
     *
     * @return 刈ってよいか
     */
    public static boolean shearBlock(final net.minecraft.world.entity.player.Player player, final Level level, final BlockPos pos,
                                     final ItemStack itemStack, final net.minecraft.world.InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer) || !listening(io.papermc.paper.event.block.PlayerShearBlockEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.block.PlayerShearBlockEvent(serverPlayer.getBukkitEntity(), bukkit(level, pos),
                CraftItemStack.asBukkitMirror(itemStack), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand), new ArrayList<>()).callEvent();
    }

    // ------------------------------------------------------------ 生長と広がり(置く前に発火する形)

    /** 登録が無ければ true。重い式を引数に渡す前に短絡させるためのもの。 */
    public static boolean silentSpread() {
        return !listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList());
    }

    /** 登録が無ければ true。上と同じ。 */
    public static boolean silentGrow() {
        return !listening(org.bukkit.event.block.BlockGrowEvent.getHandlerList());
    }

    /**
     * BlockSpreadEvent。置く前。置く先の状態が分かっているので控えは要らない。
     *
     * <p>Paper は {@code handleBlockSpreadEvent} が発火と設置の両方を行うが、Shifu は
     * 発火だけを行い、設置は vanilla の行に任せる。
     *
     * @return 置いてよいか
     */
    public static boolean spreadTo(final LevelAccessor level, final BlockPos source, final BlockPos pos, final BlockState newState) {
        if (!(level instanceof Level) || !listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList())) {
            return true;
        }

        final CraftBlockState snapshot = CraftBlockStates.getBlockState(level, pos);
        snapshot.setBlock(newState);

        return new org.bukkit.event.block.BlockSpreadEvent(snapshot.getBlock(), bukkit(level, source), snapshot).callEvent();
    }

    /** キノコが広がる元。{@link #mushroomSource} が控え、{@link #mushroomSpread} が読む。 */
    private static BlockPos mushroomSource;

    /**
     * キノコが広がる元を控える。{@code MushroomBlock.randomTick} は pos を書き換えながら置き場所を
     * 探すので、探す前に呼ぶ。呼ぶ側の局所変数に取ると、公式の {@code randomTick} にもある BlockPos の
     * 局所変数が増え、MixinExtras の {@code @Local BlockPos} の候補が増える。登録が無ければ控えない。
     */
    public static void mushroomSource(final BlockPos pos) {
        mushroomSource = listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList()) ? pos : null;
    }

    /**
     * BlockSpreadEvent(キノコ)。元は {@link #mushroomSource} が控えたもの。
     *
     * @return 置いてよいか
     */
    public static boolean mushroomSpread(final LevelAccessor level, final BlockPos pos, final BlockState newState) {
        final BlockPos source = mushroomSource;
        mushroomSource = null;

        return source == null || spreadTo(level, source, pos, newState);
    }

    /**
     * BlockGrowEvent。置く前。
     *
     * @return 置いてよいか
     */
    public static boolean growAt(final LevelAccessor level, final BlockPos pos, final BlockState newState) {
        if (!(level instanceof Level) || !listening(org.bukkit.event.block.BlockGrowEvent.getHandlerList())) {
            return true;
        }

        final CraftBlockState snapshot = CraftBlockStates.getBlockState(level, pos);
        snapshot.setBlock(newState);

        return new org.bukkit.event.block.BlockGrowEvent(snapshot.getBlock(), snapshot).callEvent();
    }

    /**
     * アメジストの芽。最初の 1 段だけ広がり(BlockSpreadEvent)で、その先は生長(BlockGrowEvent)。
     * Paper と同じ分け方。
     *
     * @return 置いてよいか
     */
    public static boolean amethystGrow(final LevelAccessor level, final BlockPos source, final BlockPos pos,
                                       final BlockState newState, final Block nextStage) {
        return nextStage == net.minecraft.world.level.block.Blocks.SMALL_AMETHYST_BUD
                ? spreadTo(level, source, pos, newState)
                : growAt(level, pos, newState);
    }

    private static BlockPos spreadSource;

    /**
     * 次の広がりの元の位置を置く。Paper がメソッドの署名に足して渡している値
     * ({@code SculkVeinBlock.originPos}、{@code SpeleothemBlock.source})の代わり。
     * 登録が無ければ何も置かない。
     */
    public static void spreadSource(final BlockPos source) {
        if (silentSpread()) {
            return;
        }

        spreadSource = source;
    }

    /**
     * 置いた元の位置を取り出して、BlockSpreadEvent を出す。元が置かれていなければ
     * 置き先そのものを元とみなす。
     *
     * @return 置いてよいか
     */
    public static boolean spreadFromSource(final LevelAccessor level, final BlockPos pos, final BlockState newState) {
        final BlockPos source = spreadSource;
        spreadSource = null;

        return spreadTo(level, source == null ? pos : source, pos, newState);
    }

    // ------------------------------------------------------------ 大釜の水位

    private static Entity cauldronEntity;
    private static org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason cauldronReason;
    /** 手前で出し終えた。次の {@code lowerFillLevel} では出さない。 */
    private static boolean cauldronFired;

    /**
     * CauldronLevelChangeEvent(水位が 1 段下がる)を、vanilla が手持ちを書き換える手前で出す。
     * 瓶に汲む・シュルカーボックス / 旗 / 防具を洗うの 4 箇所。
     *
     * <p>vanilla はこの 4 箇所で瓶や防具を書き換えてから {@code lowerFillLevel} を呼ぶので、
     * 下げたあとに出して戻す形では、取り消しても手元の物が戻らなかった(水入り瓶が増える、
     * 染料が落ちる)。Paper も書き換えの手前で出している。
     * 通ったら、続く {@code lowerFillLevel} の中では出さない({@link #cauldronBefore})。
     *
     * <p>新しい状態は vanilla の {@code lowerFillLevel} と同じ式で求める。
     *
     * <p>読んだ位置: paper-server
     * patches/sources/net/minecraft/core/cauldron/CauldronInteractions.java.patch(SHULKER_WASH / BANNER_WASH / ARMOR_WASH / BOTTLE_FILL)、
     * patches/sources/net/minecraft/world/level/block/LayeredCauldronBlock.java.patch(lowerFillLevel)
     *
     * @return vanilla の続きへ進んでよいか
     */
    public static boolean cauldronLowerBefore(final Level level, final BlockPos pos, final BlockState state,
                                              final Entity entity,
                                              final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        final int newLevel = state.getValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL) - 1;
        final BlockState newState = newLevel == 0
                ? net.minecraft.world.level.block.Blocks.CAULDRON.defaultBlockState()
                : state.setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, newLevel);

        if (!ShifuEvents.cauldronLevelChangeBefore(level, pos, newState, entity, reason)) {
            return false;
        }

        cauldronFired = true;

        return true;
    }

    /**
     * 次の {@code LayeredCauldronBlock.lowerFillLevel} の理由と主を置く。Paper は
     * メソッドの署名に足して渡しているが、Shifu は呼ぶ直前に置く。
     */
    public static void cauldronCause(final Entity entity, final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        if (!listening(org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList())) {
            return;
        }

        cauldronEntity = entity;
        cauldronReason = reason;
    }

    /**
     * CauldronLevelChangeEvent(水位が 1 段下がる)。vanilla が置いたあと。
     * 理由が置かれていなければ UNKNOWN。
     *
     * <p>瓶に汲む・洗うの 4 箇所は {@link #cauldronLowerBefore} で手前に出し終えているので、
     * ここに来るのはそれ以外(燃えている生き物が入って火が消えるなど)。
     */
    public static void cauldronLowered(final Level level, final BlockPos pos, final CraftBlockState before) {
        final Entity entity = cauldronEntity;
        final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason = cauldronReason;
        cauldronEntity = null;
        cauldronReason = null;

        ShifuEvents.cauldronLevelChange(level, pos, before, entity,
                reason == null ? org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason.UNKNOWN : reason);
    }

    /** 大釜の水位のイベントの控えを取る。{@link ShifuEvents#blockChangeBefore} の言い換え。 */
    public static CraftBlockState cauldronBefore(final Level level, final BlockPos pos) {
        if (cauldronFired) {
            cauldronFired = false;

            return null;
        }

        return ShifuEvents.blockChangeBefore(level, pos, org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList());
    }

    // ------------------------------------------------------------ 雷が銅を戻す

    private static Entity lightningStriker;

    /** 次の {@code clearCopperOnLightningStrike} の落雷を置く(vanilla の static メソッドには渡らない)。 */
    public static void lightningStriker(final Entity lightning) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return;
        }

        lightningStriker = lightning;
    }

    /**
     * EntityChangeBlockEvent(落雷が酸化した銅を戻す)。置く前。
     *
     * @return 戻してよいか
     */
    public static boolean lightningClearsCopper(final Level level, final BlockPos pos, final BlockState newState) {
        final Entity lightning = lightningStriker;
        lightningStriker = null;

        if (lightning == null || !listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callEntityChangeBlockEvent(lightning, pos, newState);
    }

    /**
     * ChunkLoadEvent と ChunkPopulateEvent。チャンクが FULL になって読み込み済みになった直後(main の上)。
     * 新しく作ったチャンク(Paper の needsDecoration)なら、世界の BlockPopulator を Paper と同じ乱数で回してから
     * ChunkPopulateEvent を出す。BlockPopulator は登録が無くても回す(プラグインが世界に足したものだけ)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/chunk/LevelChunk.java.patch(loadCallback)
     */
    public static void chunkLoaded(final ServerLevel level, final net.minecraft.world.level.chunk.LevelChunk chunk,
                                   final boolean isNew) {
        final org.bukkit.craftbukkit.CraftServer server = level.getCraftServer();

        if (server == null) {
            return;
        }

        final boolean populate = isNew && !level.getWorld().getPopulators().isEmpty();

        if (!populate && !listening(org.bukkit.event.world.ChunkLoadEvent.getHandlerList())
                && !(isNew && listening(org.bukkit.event.world.ChunkPopulateEvent.getHandlerList()))) {
            return;
        }

        final org.bukkit.Chunk bukkitChunk = new org.bukkit.craftbukkit.CraftChunk(chunk);
        new org.bukkit.event.world.ChunkLoadEvent(bukkitChunk, isNew).callEvent();

        if (!isNew) {
            return;
        }

        final java.util.Random random = new java.util.Random();
        random.setSeed(level.getSeed());
        final long xRand = random.nextLong() / 2L * 2L + 1L;
        final long zRand = random.nextLong() / 2L * 2L + 1L;
        random.setSeed((long) chunk.getPos().x() * xRand + (long) chunk.getPos().z() * zRand ^ level.getSeed());
        final org.bukkit.World world = level.getWorld();

        if (populate) {
            level.populating = true;

            try {
                for (final org.bukkit.generator.BlockPopulator populator : world.getPopulators()) {
                    populator.populate(world, random, bukkitChunk);
                }
            } finally {
                level.populating = false;
            }
        }

        new org.bukkit.event.world.ChunkPopulateEvent(bukkitChunk).callEvent();
    }

    /**
     * ChunkUnloadEvent。チャンクを読み捨てる直前(まだ読み込み済みのうち)。
     *
     * @return 保存してよいか(isSaveChunk)。LevelChunk でないか、登録が無ければ true
     */
    public static boolean chunkUnloading(final net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (!(chunk instanceof net.minecraft.world.level.chunk.LevelChunk levelChunk)
                || !listening(org.bukkit.event.world.ChunkUnloadEvent.getHandlerList())) {
            return true;
        }

        final boolean unsaved = levelChunk.isUnsaved();
        final org.bukkit.event.world.ChunkUnloadEvent event = new org.bukkit.event.world.ChunkUnloadEvent(
                new org.bukkit.craftbukkit.CraftChunk(levelChunk), unsaved);
        event.callEvent();

        // 止められるのは保存だけで、変わっていないチャンクの保存を足すことはできない(Paper と同じ)。
        // 変わっていなければ vanilla の save に任せる(何も書かない)
        return !unsaved || event.isSaveChunk();
    }

    /** PortalCreateEvent に載せる、門を通った個体(呼ぶ側で置いて、呼び終えたら null に戻す)。 */
    private static Entity portalEntity;

    /** 門を通った個体を置く。 */
    public static void portalEntity(final Entity entity) {
        portalEntity = entity;
    }

    /**
     * 門を作る範囲(from から to の箱)の前の状態を控える(PortalCreateEvent に登録があるときだけ)。
     *
     * @return 位置ごとの前の状態。登録が無ければ null
     */
    public static java.util.Map<BlockPos, BlockState> portalCapture(final LevelAccessor level, final BlockPos from,
                                                                   final BlockPos to) {
        if (!listening(org.bukkit.event.world.PortalCreateEvent.getHandlerList())) {
            return null;
        }

        final java.util.Map<BlockPos, BlockState> before = new java.util.LinkedHashMap<>();

        for (final BlockPos pos : BlockPos.betweenClosed(from, to)) {
            before.put(pos.immutable(), level.getBlockState(pos));
        }

        return before;
    }

    /**
     * PortalForcer.createPortal が足場・枠・門を置く範囲の前の状態を控える。置く位置は vanilla と同じ式で決める
     * (見つからなかったときは origin から作り直す。作り直す高さが取れないときは vanilla も何も置かない)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/portal/PortalForcer.java.patch
     */
    public static java.util.Map<BlockPos, BlockState> portalForcerCapture(final ServerLevel level, final BlockPos closest,
                                                                         final double closestDistance, final BlockPos origin,
                                                                         final Direction direction, final int maxPlaceableY) {
        if (!listening(org.bukkit.event.world.PortalCreateEvent.getHandlerList())) {
            return null;
        }

        BlockPos base = closest;

        if (closestDistance == -1.0) {
            final int minStartY = Math.max(level.getMinY() - -1, 70);
            final int maxStartY = maxPlaceableY - 9;

            if (maxStartY < minStartY) {
                return null;
            }

            base = level.getWorldBorder().clampToBounds(new BlockPos(origin.getX() - direction.getStepX(),
                    net.minecraft.util.Mth.clamp(origin.getY(), minStartY, maxStartY), origin.getZ() - direction.getStepZ()));
        }

        if (base == null) {
            return null;
        }

        final Direction clockWise = direction.getClockWise();

        return portalCapture(level,
                base.relative(direction, -1).relative(clockWise, -1).below(),
                base.relative(direction, 2).relative(clockWise, 1).above(3));
    }

    /** end の足場(origin のまわり 5x5、高さ -1〜2)の前の状態を控える。Paper と同じく門を通った個体があるときだけ。 */
    public static java.util.Map<BlockPos, BlockState> endPlatformCapture(final LevelAccessor level, final BlockPos origin) {
        if (portalEntity == null) {
            return null;
        }

        return portalCapture(level, origin.offset(-2, -1, -2), origin.offset(2, 2, 2));
    }

    /**
     * PortalCreateEvent。vanilla が門(か end の足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
     * 取り消されたら全部、プラグインが並びから外したブロックはそれだけを前の状態に戻す。
     *
     * @return 取り消されなかったか(控えが無ければ true)
     */
    public static boolean portalCreated(final LevelAccessor level, final java.util.Map<BlockPos, BlockState> before,
                                        final org.bukkit.event.world.PortalCreateEvent.CreateReason reason) {
        if (before == null) {
            return true;
        }

        final List<CraftBlockState> changed = new ArrayList<>();

        for (final java.util.Map.Entry<BlockPos, BlockState> one : before.entrySet()) {
            if (level.getBlockState(one.getKey()) != one.getValue()) {
                changed.add(CraftBlockStates.getBlockState(level, one.getKey()));
            }
        }

        final ServerLevel serverLevel = level instanceof ServerLevel server ? server
                : level instanceof net.minecraft.world.level.ServerLevelAccessor accessor ? accessor.getLevel() : null;

        if (changed.isEmpty() || serverLevel == null) {
            return true;
        }

        final Entity entity = portalEntity;
        @SuppressWarnings({"unchecked", "rawtypes"})
        final List<org.bukkit.block.BlockState> blocks = (List) changed;
        final org.bukkit.event.world.PortalCreateEvent event = new org.bukkit.event.world.PortalCreateEvent(
                blocks, serverLevel.getWorld(), entity == null ? null : entity.getBukkitEntity(), reason);
        event.callEvent();

        final java.util.Set<BlockPos> kept = new java.util.HashSet<>();

        if (!event.isCancelled()) {
            for (final org.bukkit.block.BlockState one : event.getBlocks()) {
                kept.add(new BlockPos(one.getX(), one.getY(), one.getZ()));
            }
        }

        for (final CraftBlockState one : changed) {
            if (!kept.contains(one.getPosition())) {
                level.setBlock(one.getPosition(), before.get(one.getPosition()), Block.UPDATE_CLIENTS);
            }
        }

        return !event.isCancelled();
    }

    /** SculkBloomEvent に載せる世界。触媒が addCursors を呼ぶ前後で置く(置かれていなければ出さない)。 */
    private static ServerLevel sculkLevel;

    /** スカルクの触媒の世界を置く。 */
    public static void sculkLevel(final ServerLevel level) {
        sculkLevel = level;
    }

    /**
     * SculkBloomEvent。スカルクの広がりの起点を足す直前。
     *
     * @return 足す強さ(プラグインが変えたもの)。取り消されたら -1。出さないときは渡された強さ
     */
    public static int sculkBloom(final boolean worldGeneration, final BlockPos pos, final int charge) {
        if (worldGeneration || sculkLevel == null
                || !listening(org.bukkit.event.block.SculkBloomEvent.getHandlerList())) {
            return charge;
        }

        final org.bukkit.event.block.SculkBloomEvent event =
                new org.bukkit.event.block.SculkBloomEvent(CraftBlock.at(sculkLevel, pos), charge);

        return event.callEvent() ? event.getCharge() : -1;
    }

    /** StructuresLocateEvent の結果。{@link #run} で findNearestMapStructure の返り値にする。 */
    public record StructureSearch(
            com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> result,
            net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
            BlockPos pos, int radius, boolean createReference, boolean cancelled) {

        /** 取り消しなら null、答えがあればそれ、条件が変わったなら変えた条件で探し直した結果。 */
        public com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> run(
                final net.minecraft.world.level.chunk.ChunkGenerator generator, final ServerLevel level) {
            if (this.cancelled) {
                return null;
            }

            if (this.result != null) {
                return this.result;
            }

            structureSearchAgain = true;

            try {
                return generator.findNearestMapStructure(level, this.structures, this.pos, this.radius, this.createReference);
            } finally {
                structureSearchAgain = false;
            }
        }
    }

    /** 変えた条件で findNearestMapStructure を呼び直している最中か。 */
    private static boolean structureSearchAgain;

    /**
     * StructuresLocateEvent。構造物を探し始める直前。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/chunk/ChunkGenerator.java.patch
     *
     * @return 返り値を決めたなら結果。そのまま探してよいなら null
     */
    public static StructureSearch structuresLocate(final ServerLevel level,
                                                   final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> wanted,
                                                   final BlockPos pos, final int radius, final boolean createReference) {
        if (structureSearchAgain
                || !listening(io.papermc.paper.event.world.StructuresLocateEvent.getHandlerList())) {
            return null;
        }

        final List<org.bukkit.generator.structure.Structure> apiStructures = wanted.stream()
                .map(org.bukkit.craftbukkit.generator.structure.CraftStructure::minecraftHolderToBukkit).toList();

        if (apiStructures.isEmpty()) {
            return null;
        }

        final org.bukkit.Location origin = org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level);
        final io.papermc.paper.event.world.StructuresLocateEvent event = new io.papermc.paper.event.world.StructuresLocateEvent(
                level.getWorld(), origin, apiStructures, radius, createReference);

        if (!event.callEvent()) {
            return new StructureSearch(null, null, null, 0, false, true);
        }

        if (event.getResult() != null) {
            return new StructureSearch(com.mojang.datafixers.util.Pair.of(
                    io.papermc.paper.util.MCUtil.toBlockPos(event.getResult().pos()),
                    org.bukkit.craftbukkit.generator.structure.CraftStructure.bukkitToMinecraftHolder(event.getResult().structure())),
                    null, null, 0, false, false);
        }

        final BlockPos newPos = org.bukkit.craftbukkit.util.CraftLocation.toBlockPos(event.getOrigin());

        if (newPos.equals(pos) && event.getRadius() == radius && event.shouldFindUnexplored() == createReference
                && event.getStructures().equals(apiStructures)) {
            return null;
        }

        return new StructureSearch(null,
                net.minecraft.core.HolderSet.direct(org.bukkit.craftbukkit.generator.structure.CraftStructure::bukkitToMinecraftHolder,
                        event.getStructures()),
                newPos, event.getRadius(), event.shouldFindUnexplored(), false);
    }

    /**
     * BlockPistonExtendEvent / BlockPistonRetractEvent。ピストンが動かすブロックを決めた直後。並びは動かす物、
     * 続けて壊す物(Paper と同じく、読むたびに CraftBlock を作る並び)。取り消されたら、壊す・動かすはずだった
     * 位置をクライアントへ送り直す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/block/piston/PistonBaseBlock.java.patch
     *
     * @return 動かしてよいか
     */
    public static boolean pistonMove(final Level level, final BlockPos pistonPos, final List<BlockPos> moved,
                                     final List<BlockPos> broken, final Direction pushDirection, final boolean extending) {
        if (!(extending
                ? listening(org.bukkit.event.block.BlockPistonExtendEvent.getHandlerList())
                : listening(org.bukkit.event.block.BlockPistonRetractEvent.getHandlerList()))) {
            return true;
        }

        final org.bukkit.block.Block bukkitBlock = CraftBlock.at(level, pistonPos);
        final List<org.bukkit.block.Block> blocks = new java.util.AbstractList<>() {
            @Override
            public int size() {
                return moved.size() + broken.size();
            }

            @Override
            public org.bukkit.block.Block get(final int index) {
                if (index >= this.size() || index < 0) {
                    throw new ArrayIndexOutOfBoundsException(index);
                }

                final BlockPos pos = index < moved.size() ? moved.get(index) : broken.get(index - moved.size());
                return CraftBlock.at(level, pos);
            }
        };
        final org.bukkit.block.BlockFace face = CraftBlock.notchToBlockFace(pushDirection);
        final org.bukkit.event.block.BlockPistonEvent event = extending
                ? new org.bukkit.event.block.BlockPistonExtendEvent(bukkitBlock, blocks, face)
                : new org.bukkit.event.block.BlockPistonRetractEvent(bukkitBlock, blocks, face);

        if (event.callEvent()) {
            return true;
        }

        for (final BlockPos pos : broken) {
            level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), level.getBlockState(pos),
                    Block.UPDATE_ALL);
        }

        for (final BlockPos pos : moved) {
            level.sendBlockUpdated(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), level.getBlockState(pos),
                    Block.UPDATE_ALL);
        }

        return false;
    }

    /** BlockBreakBlockEvent に載せる流体の流れてきた元(WaterFluid の beforeDestroyingBlock の手前で置く)。 */
    private static BlockPos breakBlockSource;

    /** 流体の流れてきた元を置く。 */
    public static void breakBlockSource(final BlockPos source) {
        breakBlockSource = source;
    }

    /**
     * BlockBreakBlockEvent。ピストンや流体がブロックを壊して落とす直前。登録があれば、vanilla と同じ落とし物で発火し、
     * プラグインが変えた物を落として、経験値は vanilla と同じく spawnAfterBreak に任せる(Paper の setExpToDrop は効かない)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/block/Block.java.patch(dropResources(…, source))
     *
     * @return vanilla の dropResources を回してよいか(発火したら false。落とすのは済ませてある)
     */
    public static boolean breakBlock(final BlockState state, final LevelAccessor level, final BlockPos pos,
                                     final BlockEntity blockEntity, final BlockPos source) {
        final BlockPos from = source != null ? source : breakBlockSource;

        if (from == null || !(level instanceof ServerLevel serverLevel)
                || !listening(io.papermc.paper.event.block.BlockBreakBlockEvent.getHandlerList())) {
            return true;
        }

        final List<org.bukkit.inventory.ItemStack> items = new ArrayList<>();

        for (final ItemStack drop : Block.getDrops(state, serverLevel, pos, blockEntity)) {
            items.add(CraftItemStack.asBukkitCopy(drop));
        }

        final io.papermc.paper.event.block.BlockBreakBlockEvent event = new io.papermc.paper.event.block.BlockBreakBlockEvent(
                CraftBlock.at(level, pos), CraftBlock.at(level, from), items);
        event.callEvent();

        for (final org.bukkit.inventory.ItemStack drop : event.getDrops()) {
            Block.popResource(serverLevel, pos, CraftItemStack.asNMSCopy(drop));
        }

        state.spawnAfterBreak(serverLevel, pos, ItemStack.EMPTY, true);

        return false;
    }

    /**
     * 木が育つあいだに控えた位置か。{@code Level.getBlockState} の先頭。有無と中身を別々に聞く形にして、
     * vanilla のメソッドに局所変数を増やさない。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/Level.java.patch(getBlockState)
     */
    public static boolean hasCapturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.containsKey(pos);
    }

    /** 控えた状態。{@link #hasCapturedTreeBlock} が true のときだけ呼ぶ。 */
    public static BlockState capturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.get(pos).getHandle();
    }

    /**
     * 木が育つあいだのブロックを控える。{@code Level.setBlock} の先頭。控えるのは captureTreeGeneration を
     * 立てているあいだだけで、立てるのは聞き手がいるときだけ。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/Level.java.patch(setBlock)
     */
    public static boolean captureTreeBlock(final Level level, final BlockPos pos, final BlockState state, final int flags) {
        CraftBlockState captured = level.capturedBlockStates.get(pos);

        if (captured == null) {
            captured = org.bukkit.craftbukkit.block.CapturedBlockState.getTreeBlockState(level, pos, flags);
            level.capturedBlockStates.put(pos.immutable(), captured);
        }

        captured.setBlock(state);
        captured.setFlags(flags);

        return true;
    }

    /**
     * 育てようとしている木の種類を控える(TreeGrower.growTree の中、生成物が決まった直後)。控えている最中で
     * なければ何もしない。Paper は知らない生成物で例外を投げるが、MOD が足した木で落ちるので、Shifu は種類を
     * 空のままにする(StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/block/grower/TreeGrower.java.patch(setTreeType)
     */
    public static void treeType(final Level level,
                                final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.Feature> feature) {
        if (!level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
    }

    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.Feature> feature) {
        if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.OAK)
                || feature.is(net.minecraft.data.worldgen.features.TreeFeatures.OAK_BEES_005)) {
            return org.bukkit.TreeType.TREE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.HUGE_RED_MUSHROOM)) {
            return org.bukkit.TreeType.RED_MUSHROOM;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.HUGE_BROWN_MUSHROOM)) {
            return org.bukkit.TreeType.BROWN_MUSHROOM;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE)) {
            return org.bukkit.TreeType.COCOA_TREE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE_NO_VINE)) {
            return org.bukkit.TreeType.SMALL_JUNGLE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.PINE)) {
            return org.bukkit.TreeType.TALL_REDWOOD;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.SPRUCE)) {
            return org.bukkit.TreeType.REDWOOD;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.ACACIA)) {
            return org.bukkit.TreeType.ACACIA;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.BIRCH)
                || feature.is(net.minecraft.data.worldgen.features.TreeFeatures.BIRCH_BEES_005)) {
            return org.bukkit.TreeType.BIRCH;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.SUPER_BIRCH_BEES_0002)) {
            return org.bukkit.TreeType.TALL_BIRCH;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.SWAMP_OAK)) {
            return org.bukkit.TreeType.SWAMP;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK)
                || feature.is(net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK_BEES_005)) {
            return org.bukkit.TreeType.BIG_TREE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_BUSH)) {
            return org.bukkit.TreeType.JUNGLE_BUSH;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.DARK_OAK)) {
            return org.bukkit.TreeType.DARK_OAK;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.MEGA_SPRUCE)) {
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.MEGA_PINE)) {
            return org.bukkit.TreeType.MEGA_PINE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.MEGA_JUNGLE_TREE)) {
            return org.bukkit.TreeType.JUNGLE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.AZALEA_TREE)) {
            return org.bukkit.TreeType.AZALEA;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.MANGROVE)) {
            return org.bukkit.TreeType.MANGROVE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.TALL_MANGROVE)) {
            return org.bukkit.TreeType.TALL_MANGROVE;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.CHERRY)
                || feature.is(net.minecraft.data.worldgen.features.TreeFeatures.CHERRY_BEES_005)) {
            return org.bukkit.TreeType.CHERRY;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.PALE_OAK)
                || feature.is(net.minecraft.data.worldgen.features.TreeFeatures.PALE_OAK_BONEMEAL)) {
            return org.bukkit.TreeType.PALE_OAK;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.PALE_OAK_CREAKING)) {
            return org.bukkit.TreeType.PALE_OAK_CREAKING;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.RED_POPLAR)) {
            return org.bukkit.TreeType.RED_POPLAR;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.ORANGE_POPLAR)) {
            return org.bukkit.TreeType.ORANGE_POPLAR;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.YELLOW_POPLAR)) {
            return org.bukkit.TreeType.YELLOW_POPLAR;
        }

        return null;
    }

    /**
     * 木の育ちの控えを始める。育てる呼び出しの直前。既に外側が控えているときは false(骨粉から苗木を育てるときに
     * 二重に発火しないため)。
     */
    public static boolean armTreeGrow(final Level level, final boolean bonemeal) {
        if (level.captureTreeGeneration) {
            return false;
        }

        if (!listening(org.bukkit.event.world.StructureGrowEvent.getHandlerList())
                && !(bonemeal && listening(org.bukkit.event.block.BlockFertilizeEvent.getHandlerList()))) {
            return false;
        }

        level.captureTreeGeneration = true;

        return true;
    }

    /** StructureGrowEvent。苗木が自分で育ったとき。 */
    public static void treeGrow(final Level level, final BlockPos pos) {
        fireGrow(level, pos, null, false, false);
    }

    /** StructureGrowEvent と BlockFertilizeEvent。骨粉をまいたとき。 */
    public static void fertilize(final Level level, final BlockPos pos, final Entity user) {
        fireGrow(level, pos, user instanceof ServerPlayer player ? player : null, true, true);
    }

    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/block/SaplingBlock.java.patch、
     *   world/item/ItemStack.java.patch(useOn)
     */
    private static void fireGrow(final Level level, final BlockPos pos, final ServerPlayer player,
                                 final boolean bonemeal, final boolean fertilize) {
        level.captureTreeGeneration = false;

        final org.bukkit.TreeType type = net.minecraft.world.level.block.SaplingBlock.treeType;
        net.minecraft.world.level.block.SaplingBlock.treeType = null;

        if (level.capturedBlockStates.isEmpty()) {
            return;
        }

        final List<CraftBlockState> captured = new ArrayList<>(level.capturedBlockStates.values());
        level.capturedBlockStates.clear();
        @SuppressWarnings({"unchecked", "rawtypes"})
        final List<org.bukkit.block.BlockState> blocks = (List) captured;
        final org.bukkit.entity.Player who = player == null ? null : player.getBukkitEntity();
        org.bukkit.event.world.StructureGrowEvent grow = null;

        if (type != null) {
            grow = new org.bukkit.event.world.StructureGrowEvent(
                    org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level), type, bonemeal, who, blocks);
            grow.callEvent();
        }

        if (fertilize) {
            final org.bukkit.event.block.BlockFertilizeEvent event =
                    new org.bukkit.event.block.BlockFertilizeEvent(CraftBlock.at(level, pos), who, blocks);
            event.setCancelled(grow != null && grow.isCancelled());

            if (!event.callEvent()) {
                return;
            }
        } else if (grow != null && grow.isCancelled()) {
            return;
        }

        for (final org.bukkit.block.BlockState one : blocks) {
            if (one instanceof CraftBlockState craft) {
                craft.place(craft.getFlags());

                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.checkCapturedTreeStateForObserverNotify(pos, craft);
                }
            }
        }
    }

    /** BlockPhysicsEvent の元の位置。CollectingNeighborUpdater がまとめて更新する 1 回ぶんだけ持つ。 */
    private static net.minecraft.core.BlockPos physicsSource;

    /** まとめた更新(MultiNeighborUpdate)の元の位置を控える。次の {@link #neighborPhysics} が受け取る。 */
    public static void physicsSource(final net.minecraft.core.BlockPos sourcePos) {
        physicsSource = sourcePos;
    }

    /**
     * BlockPhysicsEvent(隣の変化)。元の位置は Paper と同じく、まとめた更新ならその元、ほかは変化を受けるブロック自身。
     *
     * @return neighborChanged を呼ぶか
     */
    public static boolean neighborPhysics(final net.minecraft.world.level.Level level,
                                          final net.minecraft.world.level.block.state.BlockState state,
                                          final net.minecraft.core.BlockPos pos) {
        final net.minecraft.core.BlockPos source = physicsSource;
        physicsSource = null;
        return neighborPhysics(level, state, pos, source != null ? source : pos);
    }

    /**
     * BlockPhysicsEvent(隣の変化)。CraftBukkit は neighborChanged を呼ぶ直前に出し、取り消されたら呼ばない。
     *
     * @return neighborChanged を呼ぶか
     */
    public static boolean neighborPhysics(final net.minecraft.world.level.Level level,
                                          final net.minecraft.world.level.block.state.BlockState state,
                                          final net.minecraft.core.BlockPos pos, final net.minecraft.core.BlockPos sourcePos) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel)
            || org.bukkit.event.block.BlockPhysicsEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return true;
        }

        final org.bukkit.event.block.BlockPhysicsEvent event = new org.bukkit.event.block.BlockPhysicsEvent(
            org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
            state.asBlockData(),
            org.bukkit.craftbukkit.block.CraftBlock.at(level, sourcePos));
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    /**
     * BlockPhysicsEvent(置いたブロックの形の更新)。CraftBukkit は setBlock で、元のブロックの間接の更新のあと、
     * 新しいブロックの updateNeighbourShapes の前に出し、取り消されたら新しいブロックの 2 つの更新を呼ばない。
     *
     * @return 形の更新を呼ぶか
     */
    public static boolean shapePhysics(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                       final net.minecraft.world.level.block.state.BlockState state) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel)
            || org.bukkit.event.block.BlockPhysicsEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return true;
        }

        final org.bukkit.event.block.BlockPhysicsEvent event = new org.bukkit.event.block.BlockPhysicsEvent(
            org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
            state.asBlockData());
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    /**
     * BlockRedstoneEvent(強さの変化)。CraftEventFactory.callRedstoneChange と同じく、古い強さと新しい強さで出す。
     * 比較器・リピーター・オブザーバー・パワードレール・ランプ・トーチ・ダスト。
     *
     * @return プラグインが決めた強さ。登録が無ければ newCurrent
     */
    public static int redstonePower(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final int oldCurrent, final int newCurrent) {
        if (org.bukkit.event.block.BlockRedstoneEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return newCurrent;
        }

        final org.bukkit.event.block.BlockRedstoneEvent event = new org.bukkit.event.block.BlockRedstoneEvent(
            org.bukkit.craftbukkit.block.CraftBlock.at(level, pos), oldCurrent, newCurrent);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return event.getNewCurrent();
    }

    /**
     * BlockRedstoneEvent(レバー)。CraftBukkit は古い強さと新しい強さを 0 か 15 で渡し、
     * プラグインが決めた強さが 0 より大きいかで引くかを決める。
     *
     * @return 引くか
     */
    public static boolean leverRedstone(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                        final boolean powered) {
        return redstonePower(level, pos, powered ? 15 : 0, powered ? 0 : 15) > 0 != powered;
    }

    private static Entity weavingSource;

    /** 蜘蛛の巣の効果で死んだ実体を置く(null で外す)。登録が無ければ置かない。 */
    public static void weavingSource(final Entity entity) {
        weavingSource = entity != null && listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList()) ? entity : null;
    }

    /**
     * EntityChangeBlockEvent(蜘蛛の巣の効果で巣を張る)。{@link #weavingSource} が置いた実体が主。
     *
     * @return その場所に張ってよいか
     */
    public static boolean weavingCobweb(final BlockPos pos) {
        if (weavingSource == null) {
            return true;
        }

        return entityChangeBlock(weavingSource, pos, net.minecraft.world.level.block.Blocks.COBWEB.defaultBlockState());
    }

    private static Entity tiltSource;

    /** ビッグドリップリーフを傾ける元(乗った実体・当たった飛び道具)を置く。登録が無ければ置かない。 */
    public static void tiltSource(final Entity entity) {
        tiltSource = listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList()) ? entity : null;
    }

    /**
     * EntityChangeBlockEvent(ビッグドリップリーフが傾く)。{@link #tiltSource} が置いた元を取り出して外し、元があれば出す。
     *
     * @return 傾けてよいか
     */
    public static boolean tiltChange(final BlockPos pos, final BlockState tilted) {
        final Entity source = tiltSource;
        tiltSource = null;

        if (source == null) {
            return true;
        }

        return entityChangeBlock(source, pos, tilted);
    }

    /**
     * アイテムの部品 BlockTransformer でブロックを変える(斧で皮を剥ぐ・錆を落とす・蝋を剥がすなど)。EntityChangeBlockEvent。
     * 取り消されたら、積めるアイテムで無限の素材でなければ手の欄を送り直す。使った相手がいなければ出さない。
     *
     * @return 変えてよいか
     */
    public static boolean transformBlock(final net.minecraft.world.item.context.UseOnContext context, final BlockPos pos,
                                         final BlockState newState) {
        final net.minecraft.world.entity.player.Player player = context.getPlayer();

        if (player == null || entityChangeBlock(player, pos, newState)) {
            return true;
        }

        if (context.getItemInHand().isStackable() && !player.hasInfiniteMaterials() && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.containerMenu.forceHeldSlot(context.getHand());
        }

        return false;
    }

    /**
     * 斧で銅のゴーレムの像から戻す。EntityChangeBlockEvent(流体の古いブロックへ)。像から作るゴーレムが無ければ出さない。
     *
     * @return 戻してよいか
     */
    public static boolean statueReanimate(final Entity player, final Level level, final BlockPos pos, final Entity golem) {
        return golem == null || entityChangeBlock(player, pos, level.getFluidState(pos).createLegacyBlock());
    }

    /**
     * BlockIgniteEvent(LIGHTNING)。落雷が火を置く直前。
     *
     * @return 置いてよいか
     */
    public static boolean lightningIgnite(final Level level, final BlockPos pos, final Entity lightning) {
        if (!listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callBlockIgniteEvent(level, pos, lightning).isCancelled();
    }

    // ------------------------------------------------------------ カボチャを刈る

    /** 戦利品の表で落とすはずだった実体。登録があるあいだ {@link #pumpkinCatch} が控え、{@link #pumpkinShearCaught} が落とす。 */
    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> pumpkinCaught;

    /** 戦利品の表で落とす実体。登録があれば控えて false(まだ落とさない)。 */
    public static boolean pumpkinCatch(final net.minecraft.world.entity.item.ItemEntity entity) {
        if (!ShifuEvents.listening(io.papermc.paper.event.block.PlayerShearBlockEvent.getHandlerList())) {
            return true;
        }

        if (pumpkinCaught == null) {
            pumpkinCaught = new java.util.ArrayList<>();
        }
        pumpkinCaught.add(entity);
        return false;
    }

    /**
     * PlayerShearBlockEvent(カボチャをハサミで刈る。戦利品の表で落とす物を集めたあと)。落とす物は控えた実体の物。
     * 通ったら Paper と同じくイベントの落とす物を 1 つずつ落とす(控えた実体を順に使う)。
     *
     * @return 刈ってよいか
     */
    public static boolean pumpkinShearCaught(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                             final net.minecraft.world.entity.player.Player player,
                                             final net.minecraft.world.InteractionHand hand,
                                             final net.minecraft.world.item.ItemStack tool,
                                             final net.minecraft.core.Direction direction) {
        final java.util.List<net.minecraft.world.entity.item.ItemEntity> made =
                pumpkinCaught != null ? pumpkinCaught : new java.util.ArrayList<>();
        pumpkinCaught = null;
        if (!(player instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(io.papermc.paper.event.block.PlayerShearBlockEvent.getHandlerList())) {
            for (final net.minecraft.world.entity.item.ItemEntity entity : made) {
                level.addFreshEntity(entity);
            }
            return true;
        }

        final java.util.List<org.bukkit.inventory.ItemStack> drops = new java.util.ArrayList<>();
        for (final net.minecraft.world.entity.item.ItemEntity entity : made) {
            drops.add(org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitMirror(entity.getItem()));
        }
        final io.papermc.paper.event.block.PlayerShearBlockEvent event = new io.papermc.paper.event.block.PlayerShearBlockEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitMirror(tool), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand), drops);
        if (!event.callEvent()) {
            return false;
        }

        pumpkinSpawn(level, pos, made, event.getDrops(), direction);
        return true;
    }

    /** 落とす物を 1 つずつ落とす。作ってある実体を順に使い、足りなければ Paper と同じ位置と速さで作る。 */
    private static void pumpkinSpawn(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                     final java.util.List<net.minecraft.world.entity.item.ItemEntity> made,
                                     final java.util.List<org.bukkit.inventory.ItemStack> drops,
                                     final net.minecraft.core.Direction direction) {
        for (int i = 0; i < drops.size(); i++) {
            final net.minecraft.world.item.ItemStack stack = org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(drops.get(i));
            final net.minecraft.world.entity.item.ItemEntity entity;
            if (i < made.size()) {
                entity = made.get(i);
                entity.setItem(stack);
            } else {
                entity = new net.minecraft.world.entity.item.ItemEntity(level,
                        pos.getX() + 0.5 + direction.getStepX() * 0.65, pos.getY() + 0.1, pos.getZ() + 0.5 + direction.getStepZ() * 0.65,
                        stack);
                entity.setDeltaMovement(0.05 * direction.getStepX() + level.getRandom().nextDouble() * 0.02, 0.05,
                        0.05 * direction.getStepZ() + level.getRandom().nextDouble() * 0.02);
            }
            level.addFreshEntity(entity);
        }
    }

    private static net.minecraft.server.level.ServerPlayer furnaceTaker;
    private static net.minecraft.world.item.ItemStack furnaceTaken;
    private static int furnaceCount;

    /** FurnaceExtractEvent。{@code FurnaceResultSlot.checkTakeAchievements} で取り出した人と数を控える。経験値を出す {@link #furnaceExp} が読む。 */
    public static void furnaceTakeBy(final net.minecraft.world.entity.player.Player player, final net.minecraft.world.item.ItemStack stack, final int count) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer && listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            furnaceTaker = serverPlayer;
            furnaceTaken = stack.copy();
            furnaceCount = count;
        }
    }

    /**
     * 仕掛け線と矢のボタン。Paper は上にいる全部について PlayerInteractEvent(PHYSICAL)か EntityInteractEvent を出し、
     * 全部取り消されたら作動させない。
     *
     * @param rising 作動し始めるときか(Paper の条件)
     * @return 続けてよいか
     */
    public static boolean physicalInteractAny(final Level level, final BlockPos pos,
                                              final java.util.List<? extends Entity> entities, final boolean rising) {
        if (!rising || !listeningPhysical()) {
            return true;
        }

        for (final Entity entity : entities) {
            if (entity != null && physicalInteract(entity, level, pos)) {
                return true;
            }
        }

        return false;
    }

    /** マルチフェイスの広がりの元(Paper は SpreadPos に持たせる)。世界の生成では出さないので覚えない。 */
    private static BlockPos multifaceSource;

    public static void multifaceSource(final Object level, final BlockPos pos) {
        if (level instanceof net.minecraft.world.level.Level) {
            multifaceSource = pos.immutable();
        }
    }

    public static BlockPos multifaceSource() {
        return multifaceSource;
    }

    private static boolean crafterMoveCancelled;

    /**
     * InventoryMoveItemEvent。クラフターが作った物を前の入れ物へ移す直前。
     *
     * <p>読んだ位置(Paper 26.3): CrafterBlock(dispenseItem の InventoryMoveItemEvent)
     *
     * @return 移す物(プラグインが変えていれば変えた物)
     */
    public static net.minecraft.world.item.ItemStack crafterMove(final net.minecraft.world.Container from, final net.minecraft.world.Container into,
                                                                 final net.minecraft.world.item.ItemStack stack) {
        final org.bukkit.event.inventory.InventoryMoveItemEvent event = new org.bukkit.event.inventory.InventoryMoveItemEvent(inventoryOf(from),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitMirror(stack), inventoryOf(into), true);
        crafterMoveCancelled = !event.callEvent();

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getItem());
    }

    /** 取り消されたか(読むと消える)。 */
    public static boolean crafterMoveCancelled() {
        final boolean cancelled = crafterMoveCancelled;
        crafterMoveCancelled = false;

        return cancelled;
    }

    /** {@link #sculkActivate} が強さを変えて activate を呼び直している間。 */
    private static boolean sculkActivating;

    /**
     * BlockRedstoneEvent(スカルクセンサーが振動で起動して出力が上がる)。Paper は activate の引数の強さを書き換えて続け、
     * 0 にされたら起動しない。vanilla の引数は final なので、強さを変えられたらその強さで activate を呼び直す(呼び直しでは出さない)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/world/level/block/SculkSensorBlock.java.patch(activate)
     *
     * @return vanilla の続きを飛ばすか(0 にされた、または変えた強さで呼び直した)
     */
    public static boolean sculkActivate(final net.minecraft.world.level.block.SculkSensorBlock block, final Entity source,
                                        final net.minecraft.world.level.Level level, final BlockPos pos, final BlockState state,
                                        final int power, final int frequency) {
        if (sculkActivating || !listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return false;
        }

        final int changed = CraftEventFactory.callRedstoneChange(level, pos,
                state.getValue(net.minecraft.world.level.block.SculkSensorBlock.POWER), power).getNewCurrent();
        if (changed == power) {
            return false;
        }

        if (changed > 0) {
            sculkActivating = true;
            try {
                block.activate(source, level, pos, state, changed, frequency);
            } finally {
                sculkActivating = false;
            }
        }

        return true;
    }
}
