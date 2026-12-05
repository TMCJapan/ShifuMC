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

    /**
     * LootGenerateEvent。器に戦利品を詰める直前。
     *
     * <p>登録が無ければ null を返して、呼ぶ側は vanilla の並びをそのまま使う。
     * {@code CraftEventFactory.callLootGenerateEvent} は器のブロックエンティティの
     * 写しと ItemStack の写しを作るので、登録を見ずに呼ぶと、チェストを開くたびに
     * プラグイン 0 個でもその分の仕事が増えていた。
     *
     * @return 発火したイベント。登録が無ければ null
     */
    public static org.bukkit.event.world.LootGenerateEvent lootGenerate(
            final Container inventory,
            final net.minecraft.world.level.storage.loot.LootTable table,
            final net.minecraft.world.level.storage.loot.LootContext context,
            final List<ItemStack> loot, final boolean plugin) {
        if (!listening(org.bukkit.event.world.LootGenerateEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callLootGenerateEvent(inventory, table, context, loot, plugin);
    }

    /**
     * EntityCombustByBlockEvent。火のブロックが燃やす直前。
     *
     * @return 燃やしてよいか。取り消されたら Paper と同じく残り火の時間を 1 戻す
     */
    public static boolean combustByBlock(final net.minecraft.world.entity.Entity entity, final BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityCombustByBlockEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.EntityCombustByBlockEvent event =
                new org.bukkit.event.entity.EntityCombustByBlockEvent(
                        bukkit(entity.level(), pos), entity.getBukkitEntity(), 8);

        if (event.callEvent()) {
            // 効かないもの: 燃える長さ(vanilla の 8 秒のまま)
            return true;
        }

        entity.setRemainingFireTicks(entity.getRemainingFireTicks() - 1);

        return false;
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

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(dispensed.isDamageableItem() ? dispensed : dispensed.copyWithCount(1));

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
                CraftItemStack.asCraftMirror(tool), List.of()).isCancelled();
    }

    /**
     * ディスペンサーのハサミの側で、刈る生き物の位置は分かるがディスペンサーの位置と
     * 使った道具が分からないので置く。1.20.6 の {@code tryShearLivingEntity} は
     * 位置しか受け取らない(Paper は引数を 2 つ増やしている)。
     */
    private static BlockPos shearingDispenser;
    private static ItemStack shearingTool;

    public static void shearing(final BlockSource source, final ItemStack tool) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return;
        }

        shearingDispenser = source.pos();
        shearingTool = tool;
    }

    public static BlockPos shearingDispenser(final BlockPos fallback) {
        return shearingDispenser == null ? fallback : shearingDispenser;
    }

    public static ItemStack shearingTool(final ItemStack fallback) {
        return shearingTool == null ? fallback : shearingTool;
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

    // ------------------------------------------------------------ 中に入った・踏んだ・触れた



    private static boolean listeningPhysical() {
        return listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())
                || listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList());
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
     * <p>読んだ位置: Paper-Server@0d7eef2d71 src/main/java/net/minecraft/world/entity/ai/goal/EatBlockGoal.java(Paper 1.20.5)
     */
    public static void griefEatPlant(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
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
     * <p>読んだ位置: Paper-Server@0d7eef2d71 src/main/java/net/minecraft/world/entity/ai/goal/EatBlockGoal.java(Paper 1.20.5)
     */
    public static void griefEatGrass(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), true)) {
            level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
        }
    }

    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: Paper-Server@0d7eef2d71 src/main/java/net/minecraft/world/level/block/CropBlock.java(Paper 1.20.5)
     */
    public static void griefCrop(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || !(entity instanceof net.minecraft.world.entity.monster.Ravager)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true)) {
            level.destroyBlock(pos, true, entity);
        }
    }

    /**
     * 燃えている mob が粉雪を溶かす。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     * 取り消されたままなら、Paper と同じく火を消す前に戻らせる。
     *
     * @return vanilla を続けるか
     *
     * <p>読んだ位置: Paper-Server@0d7eef2d71 src/main/java/net/minecraft/world/level/block/PowderSnowBlock.java(Paper 1.20.5)
     */
    public static boolean griefSnow(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || entity instanceof net.minecraft.world.entity.player.Player || !entity.isOnFire() || !entity.mayInteract(level, pos)) {
            return true;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true)) {
            level.destroyBlock(pos, false);
            return true;
        }

        return false;
    }

    /**
     * シャベルで道を作るとき(EntityChangeBlockEvent)。音の前で出す。Paper は音をイベントのあとへ回すので、
     * 取り消されたら鳴らない。クライアント側では出さない(Paper も !level.isClientSide の中)。
     *
     * <p>読んだ位置: Paper-Server@0d7eef2d71 src/main/java/net/minecraft/world/item/ShovelItem.java(Paper 1.20.5)(useOn)
     *
     * @return 進んでよいか
     */
    public static boolean shovelChange(final net.minecraft.world.level.Level level, final Entity player,
                                       final BlockPos pos, final BlockState newState) {
        return level.isClientSide() || entityChangeBlock(player, pos, newState);
    }

    /**
     * シャベルで焚き火を消すとき(EntityChangeBlockEvent)。火消しの音と dowse の前で出す。変わったあとの状態は
     * vanilla と同じく LIT を false にしたもの。
     *
     * @return 進んでよいか
     */
    public static boolean shovelDowse(final net.minecraft.world.level.Level level, final Entity player,
                                      final BlockPos pos, final BlockState state) {
        return level.isClientSide()
                || entityChangeBlock(player, pos, state.setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false));
    }

    public static boolean listeningEntityChangeBlock() {
        return listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList());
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
        snapshot.setData(newState);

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

        if (!listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList())) {
            return true;
        }

        final CraftBlockState snapshot = CraftBlockStates.getBlockState(level, to);
        snapshot.setData(fire);

        return new org.bukkit.event.block.BlockSpreadEvent(snapshot.getBlock(), bukkit(level, from), snapshot).callEvent();
    }

    /** 火が広がるときだけ、vanilla は同じ判定を先に済ませているので二重に判定しない。 */
    public static boolean listeningFireSpread() {
        return listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList())
                || listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList());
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

    // EntityConstructEvent は 26.x で入った Paper のイベントで、1.20.5 の API には無い。

    // ------------------------------------------------------------ コンポスター

    private static boolean compostNotConsumed;


    /** 入れた側で、取り消されたときはアイテムを減らさない。 */
    public static boolean compostConsumes() {
        final boolean cancelled = compostNotConsumed;
        compostNotConsumed = false;

        return !cancelled;
    }

    // ------------------------------------------------------------ ホッパー・ドロッパー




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





    // ------------------------------------------------------------ トリップワイヤーフック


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


    // ------------------------------------------------------------ 流体

    /**
     * BlockFromToEvent。流体が隣へ広がる直前。
     *
     * @return 広がってよいか
     */
    // 1.20.6 の FlowingFluid.spread は Level を受ける。中で使うのは CraftBlock.at だけなので
    // LevelAccessor で足りる
    public static boolean fromTo(final net.minecraft.world.level.LevelAccessor level, final BlockPos from, final Direction direction) {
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
    // 1.20.6 の FlowingFluid.spreadTo は Level を受ける
    public static BlockState fluidLevelChange(final net.minecraft.world.level.Level level, final BlockPos pos, final BlockState newState) {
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


    // ------------------------------------------------------------ ポータル




    public static boolean listeningPortal() {
        return listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList())
                || listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList());
    }

    // ------------------------------------------------------------ 書見台・看板・鐘



    private static boolean signFront = true;

    /** SignChangeEvent を聞いている登録があるか。{@link #signChange} の代入を囲む。 */
    public static boolean signListening() {
        return ShifuEvents.listening(org.bukkit.event.block.SignChangeEvent.getHandlerList());
    }

    /**
     * SignChangeEvent。文を組み立てたあと、返す直前。
     *
     * <p>元の文は看板から読む。{@code setMessages} を呼ぶのは {@code updateText} だけで、
     * そこは {@code getText(面)} を渡して、返った文を {@code setText} するまで看板を書き換えない。
     * 呼ぶ側で元の文を局所変数に取っておくと、公式の {@code setMessages} にもある
     * SignText の局所変数が 2 つになり、MixinExtras の {@code @Local SignText} が当たらない。
     *
     * @return 返す文。取り消されたら元の文
     */
    public static net.minecraft.world.level.block.entity.SignText signChange(
            final net.minecraft.world.level.block.entity.SignBlockEntity sign,
            final net.minecraft.world.entity.player.Player player,
            final net.minecraft.world.level.block.entity.SignText text,
            final java.util.List<net.minecraft.server.network.FilteredText> lines) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(org.bukkit.event.block.SignChangeEvent.getHandlerList())) {
            return text;
        }

        final java.util.List<net.kyori.adventure.text.Component> componentLines = new java.util.ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            componentLines.add(io.papermc.paper.adventure.PaperAdventure.asAdventure(
                    text.getMessage(i, player.isTextFilteringEnabled())));
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), serverPlayer.getBukkitEntity(),
                new java.util.ArrayList<>(componentLines),
                signFront ? org.bukkit.block.sign.Side.FRONT : org.bukkit.block.sign.Side.BACK);

        if (!event.callEvent()) {
            return sign.getText(signFront);
        }

        net.minecraft.world.level.block.entity.SignText result = text;
        final net.minecraft.network.chat.Component[] components =
                org.bukkit.craftbukkit.block.CraftSign.sanitizeLines(event.lines());

        for (int i = 0; i < components.length; i++) {
            if (!java.util.Objects.equals(componentLines.get(i), event.line(i))) {
                result = result.setMessage(i, components[i]);
            }
        }

        return result;
    }

    /** 看板の面。setMessages には渡らないので、書き換える側で置く。 */
    public static void signSide(final boolean front) {
        signFront = front;
    }



    private static BlockPos bellPos;
    private static java.util.Set<LivingEntity> bellHidden;



    // ------------------------------------------------------------ ミツバチ


    // ------------------------------------------------------------ 醸造台

    private static int brewingFuelPower = -1;
    private static boolean brewingConsumes = true;

    /**
     * BrewingStandFuelEvent。燃料を使う直前。
     *
     * @return 使ってよいか(取り消されたら tick 全体を抜ける。Paper と同じ)
     */
    public static boolean brewingFuel(final Level level, final BlockPos pos, final ItemStack fuel) {
        brewingFuelPower = -1;
        brewingConsumes = true;

        if (!listening(org.bukkit.event.inventory.BrewingStandFuelEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.inventory.BrewingStandFuelEvent event = new org.bukkit.event.inventory.BrewingStandFuelEvent(
                bukkit(level, pos), CraftItemStack.asCraftMirror(fuel), 20);

        if (!event.callEvent()) {
            return false;
        }

        brewingFuelPower = event.getFuelPower();
        brewingConsumes = event.getFuelPower() > 0 && event.isConsuming();

        return true;
    }

    /** vanilla が 20 を入れたあと、イベントの値に差し替える。 */
    public static int brewingFuelPower(final int vanilla) {
        return brewingFuelPower < 0 ? vanilla : brewingFuelPower;
    }

    /** 燃料を 1 減らしてよいか。 */
    public static boolean brewingConsumes() {
        return brewingConsumes;
    }



    /** vanilla が結果を入れたあと、プラグインが差し替えた結果で置き直す。 */
    public static void brewApply(final net.minecraft.core.NonNullList<ItemStack> items, final List<ItemStack> results) {
        if (results.isEmpty()) {
            return;
        }

        for (int dest = 0; dest < 3; dest++) {
            if (!ItemStack.matches(items.get(dest), results.get(dest))) {
                items.set(dest, results.get(dest));
            }
        }
    }

    // ------------------------------------------------------------ かまど

    private static boolean furnaceConsumesFuel = true;

    /**
     * FurnaceBurnEvent。燃料に火を付ける直前。
     *
     * <p>{@code setBurning(false)} は燃焼時間 0 として扱う(Paper は時間を入れたまま火を付けない)。
     * 燃焼時間({@code litTime})の書き換えもここでする。差し込み側で受け直していたときは、
     * 登録が無くても同じ値を書き戻し、そのあと値を比べていた。
     *
     * @return 続けてよいか。取り消されたら litTime を -1 にして false(tick を抜ける。Paper と同じ)
     */
    // 1.20.6 の serverTick は Level を受ける
    public static boolean furnaceBurn(final net.minecraft.world.level.Level level, final BlockPos pos, final ItemStack fuel,
                                      final net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace) {
        if (!listening(org.bukkit.event.inventory.FurnaceBurnEvent.getHandlerList())) {
            return true;
        }

        furnaceConsumesFuel = true;

        final org.bukkit.event.inventory.FurnaceBurnEvent event = new org.bukkit.event.inventory.FurnaceBurnEvent(
                bukkit(level, pos), CraftItemStack.asCraftMirror(fuel), furnace.litTime);

        if (!event.callEvent()) {
            furnace.litTime = -1;

            return false;
        }

        furnaceConsumesFuel = event.willConsumeFuel();
        furnace.litTime = event.isBurning() ? event.getBurnTime() : 0;

        return true;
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
     * FurnaceSmeltEvent。焼き上がりを結果の枠に入れる直前(呼び出し側で)。
     *
     * @return 入れる結果。取り消されたら null。差し替えた結果が枠の物と重ねられないときも null
     */
    public static ItemStack furnaceSmelt(final ServerLevel level, final BlockPos pos, final net.minecraft.core.NonNullList<ItemStack> items,
                                         final ItemStack ingredient, final ItemStack result,
                                         final net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe) {
        if (!listening(org.bukkit.event.inventory.FurnaceSmeltEvent.getHandlerList())) {
            return result;
        }

        final org.bukkit.event.inventory.FurnaceSmeltEvent event = new org.bukkit.event.inventory.FurnaceSmeltEvent(
                bukkit(level, pos), CraftItemStack.asCraftMirror(ingredient), CraftItemStack.asBukkitCopy(result),
                (org.bukkit.inventory.CookingRecipe<?>) recipe.toBukkitRecipe());

        if (!event.callEvent()) {
            return null;
        }

        final ItemStack replaced = CraftItemStack.asNMSCopy(event.getResult());
        final ItemStack slot = items.get(2);

        if (!replaced.isEmpty() && !slot.isEmpty() && !CraftItemStack.asCraftMirror(slot).isSimilar(event.getResult())) {
            return null;
        }

        return replaced;
    }

    private static net.minecraft.world.level.Level furnaceSmeltLevel;
    private static BlockPos furnaceSmeltPos;

    /**
     * 焼き上がりを入れる前に、かまどの位置を置く(static な burn には渡らない)。
     * 1.20.6 の serverTick は Level を受ける。
     */
    public static void furnaceSmeltAt(final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.inventory.FurnaceSmeltEvent.getHandlerList())) {
            return;
        }

        furnaceSmeltLevel = level;
        furnaceSmeltPos = pos;
    }

    /**
     * FurnaceSmeltEvent。static な burn の中で、{@link #furnaceSmeltAt} が控えた位置で出す。
     * 重ねる先が同じ物なら、差し替えた結果の数から 1 を引いた分を先に足す(vanilla の行が 1 つ足す。Paper は結果の数だけ足す)。
     *
     * <p>読んだ位置(Paper 1.20.5): Paper-Server の net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java(burn)
     *
     * @return 入れる結果。登録が無ければ渡した結果。取り消されたとき、差し替えた結果が枠の物と重ねられないときは null
     */
    @SuppressWarnings("unchecked")
    public static ItemStack furnaceSmelt(final net.minecraft.core.NonNullList<ItemStack> items, final ItemStack ingredient, final ItemStack result,
                                         final net.minecraft.world.item.crafting.RecipeHolder<?> recipe) {
        final net.minecraft.world.level.Level level = furnaceSmeltLevel;
        final BlockPos pos = furnaceSmeltPos;
        furnaceSmeltLevel = null;
        furnaceSmeltPos = null;

        if (!(level instanceof ServerLevel serverLevel) || !listening(org.bukkit.event.inventory.FurnaceSmeltEvent.getHandlerList())) {
            return result;
        }

        final ItemStack replaced = furnaceSmelt(serverLevel, pos, items, ingredient, result, (net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe>) recipe);

        if (replaced != null && replaced.getCount() > 1 && !items.get(2).isEmpty()) {
            items.get(2).grow(replaced.getCount() - 1);
        }

        return replaced;
    }


    private static BlockPos furnaceAt;

    /** 経験値を出す前に、かまどの位置を置く(static な createExperience には渡らない)。 */
    public static void furnaceExpAt(final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            return;
        }

        furnaceAt = pos;
    }

    /** 結果の枠から取り出した人。FurnaceExtractEvent に載せる。 */
    private static ServerPlayer furnaceTaker;

    /** 取り出した数と品。 */
    private static net.minecraft.world.item.ItemStack furnaceTaken;

    private static int furnaceCount;

    /**
     * かまどの結果を取り出した人を控える。{@code checkTakeAchievements} の頭。
     *
     * <p>控えるのも「登録があるとき」だけ。読んだあとは消す。
     */
    public static void furnaceTakeBy(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.item.ItemStack stack, final int count) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            return;
        }

        furnaceTaker = serverPlayer;
        furnaceTaken = stack;
        furnaceCount = count;
    }

    /**
     * BlockExpEvent。かまどの経験値を出す直前。取り出した人が分かっていれば
     * {@code FurnaceExtractEvent}(BlockExpEvent の派生)。
     *
     * @return 出す経験値
     */
    public static int furnaceExp(final ServerLevel level, final int xp) {
        final BlockPos pos = furnaceAt;
        final ServerPlayer taker = furnaceTaker;
        final net.minecraft.world.item.ItemStack taken = furnaceTaken;
        final int count = furnaceCount;
        furnaceTaker = null;
        furnaceTaken = null;
        furnaceCount = 0;

        if (pos == null || !listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            return xp;
        }

        final org.bukkit.event.block.BlockExpEvent event = taker != null && taken != null
                ? new org.bukkit.event.inventory.FurnaceExtractEvent(taker.getBukkitEntity(), bukkit(level, pos),
                        org.bukkit.craftbukkit.inventory.CraftItemType.minecraftToBukkit(taken.getItem()), count, xp)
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
                bukkit(level, pos), CraftItemStack.asCraftMirror(source), CraftItemStack.asBukkitCopy(result), recipe);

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


    // ------------------------------------------------------------ ハチの巣を刈る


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
        snapshot.setData(newState);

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
        snapshot.setData(newState);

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


    /** 大釜の水位のイベントの控えを取る。{@link ShifuEvents#blockChangeBefore} の言い換え。 */
    public static CraftBlockState cauldronBefore(final Level level, final BlockPos pos) {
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
     * TargetHitEvent。的に投射物が当たった。
     *
     * @return プラグインが決めた強さ。取り消されたら -1
     */
    public static int targetHit(final LevelAccessor level,
                                final net.minecraft.world.phys.BlockHitResult hitResult,
                                final net.minecraft.world.entity.Entity entity, final int strength) {
        if (!(entity instanceof net.minecraft.world.entity.projectile.Projectile)
                || !ShifuEvents.listening(io.papermc.paper.event.block.TargetHitEvent.getHandlerList())) {
            return strength;
        }

        final io.papermc.paper.event.block.TargetHitEvent event = new io.papermc.paper.event.block.TargetHitEvent(
                (org.bukkit.entity.Projectile) entity.getBukkitEntity(),
                org.bukkit.craftbukkit.block.CraftBlock.at(level, hitResult.getBlockPos()),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(hitResult.getDirection()), strength);

        return event.callEvent() ? event.getSignalStrength() : -1;
    }


    /**
     * MoistureChangeEvent。畑の湿り気を書き換える直前。
     *
     * @return 書き換えてよいか
     */
    public static boolean moistureChange(final net.minecraft.world.level.Level level,
                                         final net.minecraft.core.BlockPos pos,
                                         final net.minecraft.world.level.block.state.BlockState state,
                                         final int moisture) {
        if (!ShifuEvents.listening(org.bukkit.event.block.MoistureChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.BlockState snapshot =
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos).getState();
        snapshot.setBlockData(org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(
                state.setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, Integer.valueOf(moisture))));

        return new org.bukkit.event.block.MoistureChangeEvent(snapshot.getBlock(), snapshot).callEvent();
    }

    /** BlockCanBuildEvent に登録があるか。vanilla の判定を組み直す前に見る。 */
    public static boolean canBuildListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BlockCanBuildEvent.getHandlerList());
    }

    /**
     * BlockCanBuildEvent。置けるかどうかの判定を返したあと、プラグインに委ねる。
     *
     * @param allowed vanilla の判定
     * @return 実際に置けるか
     */
    public static boolean canBuild(final net.minecraft.world.item.context.BlockPlaceContext context,
                                   final net.minecraft.world.level.block.state.BlockState state,
                                   final boolean allowed) {
        final org.bukkit.entity.Player player =
                context.getPlayer() instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null;
        final org.bukkit.event.block.BlockCanBuildEvent event = new org.bukkit.event.block.BlockCanBuildEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(context.getLevel(), context.getClickedPos()), player,
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), allowed,
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(context.getHand()));
        event.callEvent();

        return event.isBuildable();
    }


    /** BellRingEvent。鐘が鳴る直前。 */
    public static boolean bellRing(final net.minecraft.world.level.Level level,
                                   final net.minecraft.core.BlockPos pos,
                                   final net.minecraft.core.Direction direction,
                                   final net.minecraft.world.entity.Entity entity) {
        if (!ShifuEvents.listening(io.papermc.paper.event.block.BellRingEvent.getHandlerList())) {
            return true;
        }

        return org.bukkit.craftbukkit.event.CraftEventFactory.handleBellRingEvent(level, pos, direction, entity);
    }

    /** BellResonateEvent か BellRevealRaiderEvent に登録があるか。 */
    public static boolean bellResonateListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BellResonateEvent.getHandlerList())
                || ShifuEvents.listening(io.papermc.paper.event.block.BellRevealRaiderEvent.getHandlerList());
    }

    /**
     * BellResonateEvent と BellRevealRaiderEvent。鐘の共鳴で襲撃者が光る直前。
     *
     * <p>登録があるときだけ vanilla の絞り込みを組み直して呼ぶ。
     * 光らせる中身({@code addEffect})は vanilla の {@code glow} と同じ。
     */
    public static void bellResonate(final net.minecraft.world.level.Level level,
                                    final net.minecraft.core.BlockPos pos,
                                    final java.util.List<net.minecraft.world.entity.LivingEntity> heard) {
        final java.util.List<org.bukkit.entity.LivingEntity> raiders = new java.util.ArrayList<>();

        for (final net.minecraft.world.entity.LivingEntity entity : heard) {
            if (entity.isAlive() && !entity.isRemoved() && pos.closerToCenterThan(entity.position(), 48.0)
                    && entity.getType().is(net.minecraft.tags.EntityTypeTags.RAIDERS)) {
                raiders.add((org.bukkit.entity.LivingEntity) entity.getBukkitEntity());
            }
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.handleBellResonateEvent(level, pos, raiders)
                .forEach(entity -> {
                    if (ShifuEvents.listening(io.papermc.paper.event.block.BellRevealRaiderEvent.getHandlerList())
                            && !new io.papermc.paper.event.block.BellRevealRaiderEvent(
                                    org.bukkit.craftbukkit.block.CraftBlock.at(entity.level(), pos),
                                    (org.bukkit.entity.Raider) entity.getBukkitEntity()).callEvent()) {
                        return;
                    }

                    entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.GLOWING, 60));
                });
    }

    /**
     * CompostItemEvent と EntityCompostItemEvent。コンポスターの中身が 1 段上がる直前。
     *
     * <p>Paper は上がらないときも出す。vanilla はその判定を乱数ごと 1 つの式で
     * 済ませていて、外から作り直すと乱数を 2 度引く。<b>出しているのは上がるときだけ。</b>
     *
     * @return 上げてよいか
     */
    public static boolean compostItem(final net.minecraft.world.entity.Entity user,
                                      final net.minecraft.world.level.LevelAccessor level,
                                      final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.item.ItemStack stack) {
        final boolean plain = ShifuEvents.listening(io.papermc.paper.event.block.CompostItemEvent.getHandlerList());
        final boolean byEntity = user != null
                && ShifuEvents.listening(io.papermc.paper.event.entity.EntityCompostItemEvent.getHandlerList());

        if (!plain && !byEntity) {
            return true;
        }

        final org.bukkit.block.Block block = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        final org.bukkit.inventory.ItemStack item =
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack);
        final io.papermc.paper.event.block.CompostItemEvent event = user == null
                ? new io.papermc.paper.event.block.CompostItemEvent(block, item, true)
                : new io.papermc.paper.event.entity.EntityCompostItemEvent(user.getBukkitEntity(), block, item, true);

        return event.callEvent() && event.willRaiseLevel();
    }




    /**
     * BeaconEffectEvent。ビーコンの効果を 1 人にかける直前。
     *
     * <p>Paper はプラグインが差し替えた効果をかける。vanilla の
     * {@code addEffect} の引数は変えられないので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean beaconEffect(final net.minecraft.world.level.Level level,
                                       final net.minecraft.core.BlockPos pos,
                                       final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect,
                                       final int duration, final int amplifier, final boolean primary) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(com.destroystokyo.paper.event.block.BeaconEffectEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.block.BeaconEffectEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.potion.CraftPotionUtil.toBukkit(
                        new net.minecraft.world.effect.MobEffectInstance(effect, duration, amplifier, true, true)),
                serverPlayer.getBukkitEntity(), primary).callEvent();
    }

    /**
     * InventoryPickupItemEvent。ホッパーが落ちている物を吸う直前。
     *
     * <p>渡す入れ物は {@code CraftInventory} をそのまま作る。Paper は
     * 二重チェストなどを見分けているが、その振り分けは 1.20.6 の木に無い。
     */
    public static boolean inventoryPickup(final net.minecraft.world.Container container,
                                          final net.minecraft.world.entity.item.ItemEntity item) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryPickupItemEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.inventory.InventoryPickupItemEvent(
                new org.bukkit.craftbukkit.inventory.CraftInventory(container),
                (org.bukkit.entity.Item) item.getBukkitEntity()).callEvent();
    }

    /** BrewingStartEvent に登録があるか。 */
    public static boolean brewingStartListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BrewingStartEvent.getHandlerList());
    }

    /**
     * BrewingStartEvent。醸造が始まる直後。
     *
     * @return 醸造にかける時間
     */
    public static int brewingStart(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                   final net.minecraft.world.item.ItemStack ingredient, final int brewTime) {
        final org.bukkit.event.block.BrewingStartEvent event = new org.bukkit.event.block.BrewingStartEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(ingredient), brewTime);
        event.callEvent();

        return event.getTotalBrewTime();
    }

    /** CampfireStartEvent に登録があるか。 */
    public static boolean campfireStartListening() {
        return ShifuEvents.listening(org.bukkit.event.block.CampfireStartEvent.getHandlerList());
    }

    /**
     * CampfireStartEvent。焚き火に載せた直後。
     *
     * @return 焼くのにかける時間
     */
    public static int campfireStart(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final net.minecraft.world.item.ItemStack food,
                                    final net.minecraft.world.item.crafting.RecipeHolder<
                                            net.minecraft.world.item.crafting.CampfireCookingRecipe> recipe,
                                    final int cookTime) {
        if (recipe == null) {
            return cookTime;
        }

        final org.bukkit.event.block.CampfireStartEvent event = new org.bukkit.event.block.CampfireStartEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(food),
                (org.bukkit.inventory.CampfireRecipe) recipe.toBukkitRecipe());
        event.callEvent();

        return event.getTotalCookTime();
    }


    /**
     * GenericGameEvent。ゲームイベントを配る直前。
     *
     * <p>Paper はプラグインが直した通知の半径を使う。vanilla は半径を
     * 局所変数に入れたあとの分岐で使い回すので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean genericGameEvent(final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.core.Holder<
                                                   net.minecraft.world.level.gameevent.GameEvent> event,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.Entity source,
                                           final int radius) {
        if (!ShifuEvents.listening(org.bukkit.event.world.GenericGameEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.world.GenericGameEvent(
                org.bukkit.craftbukkit.CraftGameEvent.minecraftToBukkit(event.value()),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld()),
                source == null ? null : source.getBukkitEntity(), radius,
                !org.bukkit.Bukkit.isPrimaryThread()).callEvent();
    }


    /**
     * InventoryMoveItemEvent。ホッパーなどが 1 個ずつ移す直前。
     *
     * <p>渡す入れ物は {@code CraftInventory} をそのまま作る。Paper は
     * 二重チェストなどを見分けているが、その振り分けは 1.20.6 の木に無い。
     * 差し替えたアイテム({@code setItem})も vanilla の行が持つので使っていない。
     *
     * @return 移してよいか
     */
    public static boolean inventoryMoveItem(final net.minecraft.world.Container from,
                                            final net.minecraft.world.Container to,
                                            final net.minecraft.world.item.ItemStack stack) {
        if (from == null
                || !ShifuEvents.listening(org.bukkit.event.inventory.InventoryMoveItemEvent.getHandlerList())) {
            return true;
        }

        // Paper と同じく派生の方を作る。InventoryMoveItemEvent を聞いている
        // プラグインにも届き、PaperInventoryMoveItemEvent だけを聞いているものにも届く
        return new io.papermc.paper.event.inventory.PaperInventoryMoveItemEvent(
                new org.bukkit.craftbukkit.inventory.CraftInventory(from),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                new org.bukkit.craftbukkit.inventory.CraftInventory(to),
                from instanceof net.minecraft.world.level.block.entity.Hopper).callEvent();
    }


    /**
     * BrewEvent。醸造が終わって中身を書き換える直前。
     *
     * <p>Paper はプラグインが直した結果を入れる。vanilla は
     * {@code doBrew} の中で作るので、<b>渡しているのは取り消しだけ。</b>
     *
     * @return 醸造してよいか
     */
    public static boolean brew(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                               final net.minecraft.world.level.block.entity.BrewingStandBlockEntity stand,
                               final net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> slots,
                               final int fuel) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.BrewEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.Block block = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);

        if (!(block.getState() instanceof org.bukkit.block.BrewingStand state)) {
            return true;
        }

        final net.minecraft.world.item.ItemStack ingredient = slots.get(3);
        final net.minecraft.world.item.alchemy.PotionBrewing brewing = level.potionBrewing();
        final java.util.List<org.bukkit.inventory.ItemStack> results = new java.util.ArrayList<>();

        for (int i = 0; i < 3; i++) {
            results.add(i, org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(
                    brewing.mix(ingredient, slots.get(i))));
        }

        return new org.bukkit.event.inventory.BrewEvent(block,
                (org.bukkit.inventory.BrewerInventory) state.getInventory(), results, fuel).callEvent();
    }


    /** DragonEggFormEvent。ドラゴンを倒して卵を置く直前。 */
    public static boolean dragonEggForm(final net.minecraft.server.level.ServerLevel level,
                                        final net.minecraft.core.BlockPos pos,
                                        final net.minecraft.world.level.dimension.end.EndDragonFight fight) {
        if (!ShifuEvents.listening(io.papermc.paper.event.block.DragonEggFormEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState state =
                org.bukkit.craftbukkit.block.CraftBlockStates.getBlockState(level, pos);
        state.setData(net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState());

        return new io.papermc.paper.event.block.DragonEggFormEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos), state,
                new org.bukkit.craftbukkit.boss.CraftDragonBattle(fight)).callEvent();
    }


    /**
     * BlockPistonExtendEvent と BlockPistonRetractEvent。動かす位置が決まった直後。
     * vanilla の {@code moveBlocks} の {@code retract} は伸びるときに true で、Paper もそれで選ぶ。
     * {@code face} は Paper の {@code retract ? dir : dir.getOpposite()}。
     * 取り消されたら、壊す・動かすはずだった位置をクライアントへ送り直す(Paper と同じ)。
     *
     * <p>何も動かさないときの RetractEvent は {@link #pistonRetractEmpty}。
     *
     * @return 動かしてよいか
     */
    public static boolean pistonMove(final net.minecraft.world.level.Level level,
                                     final net.minecraft.core.BlockPos pos,
                                     final net.minecraft.core.Direction facing, final boolean extending,
                                     final java.util.List<net.minecraft.core.BlockPos> push,
                                     final java.util.List<net.minecraft.core.BlockPos> destroy) {
        final org.bukkit.event.HandlerList handlers = extending
                ? org.bukkit.event.block.BlockPistonExtendEvent.getHandlerList()
                : org.bukkit.event.block.BlockPistonRetractEvent.getHandlerList();

        if (!ShifuEvents.listening(handlers)) {
            return true;
        }

        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();

        for (final net.minecraft.core.BlockPos one : push) {
            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, one));
        }

        for (final net.minecraft.core.BlockPos one : destroy) {
            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, one));
        }

        final org.bukkit.block.Block piston = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        final org.bukkit.block.BlockFace face = org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(facing);
        final boolean go = extending
                ? new org.bukkit.event.block.BlockPistonExtendEvent(piston, blocks, face).callEvent()
                : new org.bukkit.event.block.BlockPistonRetractEvent(piston, blocks, face).callEvent();

        if (go) {
            return true;
        }

        final net.minecraft.world.level.block.state.BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();

        for (final net.minecraft.core.BlockPos one : destroy) {
            level.sendBlockUpdated(one, air, level.getBlockState(one), 3);
        }

        for (final net.minecraft.core.BlockPos one : push) {
            level.sendBlockUpdated(one, air, level.getBlockState(one), 3);
            final net.minecraft.core.BlockPos ahead = one.relative(facing);
            level.sendBlockUpdated(ahead, air, level.getBlockState(ahead), 3);
        }

        return false;
    }

    /**
     * BlockPistonRetractEvent。動かす物が無いまま引くとき(粘着でないピストンが頭を引く)。
     *
     * @return 引いてよいか
     */
    public static boolean pistonRetractEmpty(final net.minecraft.world.level.Level level,
                                             final net.minecraft.core.BlockPos pos,
                                             final net.minecraft.core.Direction facing) {
        if (!ShifuEvents.listening(org.bukkit.event.block.BlockPistonRetractEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.block.BlockPistonRetractEvent(org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                java.util.Collections.<org.bukkit.block.Block>emptyList(),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(facing)).callEvent();
    }


    /**
     * WorldBorderBoundsChangeEvent。世界の境界の大きさを変える直前。
     *
     * @return 変えてよいか
     */
    public static boolean borderBounds(final net.minecraft.server.level.ServerLevel level,
                                       final double from, final double to, final long time) {
        if (level == null
                || !ShifuEvents.listening(
                        io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.getHandlerList())) {
            return true;
        }

        final io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type type = time > 0
                ? io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.STARTED_MOVE
                : io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent.Type.INSTANT_MOVE;

        return new io.papermc.paper.event.world.border.WorldBorderBoundsChangeEvent(level.getWorld(),
                level.getWorld().getWorldBorder(), type, from, to, time).callEvent();
    }

    /** WorldBorderCenterChangeEvent。世界の境界の中心を変える直前。 */
    public static boolean borderCenter(final net.minecraft.server.level.ServerLevel level,
                                       final double oldX, final double oldZ,
                                       final double newX, final double newZ) {
        if (level == null
                || !ShifuEvents.listening(
                        io.papermc.paper.event.world.border.WorldBorderCenterChangeEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.world.border.WorldBorderCenterChangeEvent(level.getWorld(),
                level.getWorld().getWorldBorder(),
                new org.bukkit.Location(level.getWorld(), oldX, 0.0, oldZ),
                new org.bukkit.Location(level.getWorld(), newX, 0.0, newZ)).callEvent();
    }


    /**
     * SculkBloomEvent。スカルクの広がりを 1 つ足す直前。
     *
     * <p>世界生成の途中では出さない(Paper と同じ)。
     */
    public static boolean sculkBloom(final net.minecraft.world.level.LevelAccessor level,
                                     final net.minecraft.core.BlockPos pos, final int charge) {
        if (level == null
                || !ShifuEvents.listening(org.bukkit.event.block.SculkBloomEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.block.SculkBloomEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos), charge).callEvent();
    }

    /**
     * スカルクカタリストが広げる間、BlockSpreadEvent の広がった元をカタリストにする
     * ({@code CraftEventFactory.sourceBlockOverride}、SPIGOT-7068)。
     *
     * <p>読むのは {@link ShifuEvents#blockSpread} だけで、そこへは BlockSpreadEvent の登録が
     * あるときしか来ない。CraftBukkit はカタリストの tick ごとに登録の有無に関係なく入れて外していた。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/world/level/block/entity/SculkCatalystBlockEntity.java:48
     */
    public static void sculkSourceArm(final BlockPos catalyst) {
        if (ShifuEvents.listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList())) {
            CraftEventFactory.sourceBlockOverride = catalyst;
        }
    }

    /** {@link #sculkSourceArm} で入れたものを外す。 */
    public static void sculkSourceDone() {
        if (CraftEventFactory.sourceBlockOverride != null) {
            CraftEventFactory.sourceBlockOverride = null;
        }
    }


    /**
     * BlockDispenseArmorEvent。ディスペンサーが防具を着せる直前。
     *
     * <p>差し替えた品({@code setItem})は vanilla の行が持つので使っていない。
     */
    public static boolean dispenseArmor(final net.minecraft.core.dispenser.BlockSource pointer,
                                        final net.minecraft.world.item.ItemStack armor,
                                        final net.minecraft.world.entity.LivingEntity target) {
        if (!ShifuEvents.listening(org.bukkit.event.block.BlockDispenseArmorEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.block.BlockDispenseArmorEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(pointer.level(), pointer.pos()),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(armor.copyWithCount(1)).clone(),
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) target.getBukkitEntity()).callEvent();
    }


    /** BlockBreakProgressUpdateEvent。壊れ具合を送る直前。 */
    public static boolean breakProgress(final ServerLevel level, final net.minecraft.core.BlockPos pos,
                                        final int progress, final net.minecraft.world.entity.Entity breaker) {
        if (breaker == null
                || !ShifuEvents.listening(
                        io.papermc.paper.event.block.BlockBreakProgressUpdateEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.block.BlockBreakProgressUpdateEvent(bukkit(level, pos),
                progress < 0 ? 0.0F : progress / 9.0F, breaker.getBukkitEntity()).callEvent();
    }

    /** StructuresLocateEvent の結果。取り消し、プラグインの答え、差し替えた探す条件。 */
    public record StructureSearch(
            com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> result,
            net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
            BlockPos pos, int radius, boolean unexplored, boolean cancelled) {
    }

    /**
     * StructuresLocateEvent。構造物を探し始める直前(findNearestMapStructure の頭)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * API に写せない構造物は飛ばし、1 つも写せなければ出さない。
     *
     * <p>読んだ位置(Paper 1.20.5): Paper-Server の net/minecraft/world/level/chunk/ChunkGenerator.java(findNearestMapStructure)
     *
     * @return 登録が無い、または写せる構造物が無ければ null
     */
    public static StructureSearch structuresLocate(final ServerLevel level,
                                                   final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
                                                   final BlockPos center, final int radius, final boolean findUnexplored) {
        if (!ShifuEvents.listening(io.papermc.paper.event.world.StructuresLocateEvent.getHandlerList())) {
            return null;
        }

        final java.util.List<org.bukkit.generator.structure.Structure> api = new java.util.ArrayList<>();

        for (final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure> one : structures) {
            final org.bukkit.generator.structure.Structure bukkit = org.bukkit.craftbukkit.generator.structure.CraftStructure.minecraftToBukkit(one.value());

            if (bukkit != null) {
                api.add(bukkit);
            }
        }

        if (api.isEmpty()) {
            return null;
        }

        final net.minecraft.core.Registry<net.minecraft.world.level.levelgen.structure.Structure> registry =
                level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        final io.papermc.paper.event.world.StructuresLocateEvent event = new io.papermc.paper.event.world.StructuresLocateEvent(
                level.getWorld(), io.papermc.paper.util.MCUtil.toLocation(level, center), api, radius, findUnexplored);

        if (!event.callEvent()) {
            return new StructureSearch(null, structures, center, radius, findUnexplored, true);
        }

        if (event.getResult() != null) {
            return new StructureSearch(com.mojang.datafixers.util.Pair.of(io.papermc.paper.util.MCUtil.toBlockPos(event.getResult().pos()),
                    registry.wrapAsHolder(org.bukkit.craftbukkit.generator.structure.CraftStructure.bukkitToMinecraft(event.getResult().structure()))),
                    structures, center, radius, findUnexplored, false);
        }

        return new StructureSearch(null,
                net.minecraft.core.HolderSet.direct(one -> registry.wrapAsHolder(org.bukkit.craftbukkit.generator.structure.CraftStructure.bukkitToMinecraft(one)), event.getStructures()),
                io.papermc.paper.util.MCUtil.toBlockPosition(event.getOrigin()), event.getRadius(), event.shouldFindUnexplored(), false);
    }


    /** WorldBorderBoundsChangeFinishEvent。境界の移動が終わった直後。 */
    public static void borderFinish(final net.minecraft.server.level.ServerLevel level,
                                    final double from, final double to, final double duration) {
        if (level == null
                || !ShifuEvents.listening(
                        io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.world.border.WorldBorderBoundsChangeFinishEvent(level.getWorld(),
                level.getWorld().getWorldBorder(), from, to, duration).callEvent();
    }


    /**
     * AsyncStructureSpawnEvent。構造物の置き場所が決まった直後、
     * チャンクへ書き込む手前。
     *
     * <p>世界生成の担い手の上で走るので、Paper と同じく main ではない。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/chunk/ChunkGenerator.java:643
     */
    public static boolean structureSpawn(final net.minecraft.world.level.StructureManager accessor,
                                         final net.minecraft.world.level.levelgen.structure.Structure structure,
                                         final net.minecraft.world.level.levelgen.structure.StructureStart start,
                                         final net.minecraft.world.level.ChunkPos pos) {
        if (!listening(org.bukkit.event.world.AsyncStructureSpawnEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.world.level.levelgen.structure.BoundingBox box = start.getBoundingBox();

        return new org.bukkit.event.world.AsyncStructureSpawnEvent(
                accessor.level.getMinecraftWorld().getWorld(),
                org.bukkit.craftbukkit.generator.structure.CraftStructure.minecraftToBukkit(structure),
                new org.bukkit.util.BoundingBox(box.minX(), box.minY(), box.minZ(),
                        box.maxX(), box.maxY(), box.maxZ()),
                pos.x, pos.z).callEvent();
    }


    /** 構造物を書き込むあいだだけ差し替える世界。担い手ごとに 1 つ。 */
    private static final ThreadLocal<org.bukkit.craftbukkit.util.TransformerGeneratorAccess> structureAccess =
            new ThreadLocal<>();

    /**
     * AsyncStructureGenerateEvent。構造物の部品を書き込む直前。
     *
     * <p>この催しはプラグインが「置かれるブロックと湧く entity を差し替える」ための
     * ものなので、書き込み先の世界を包むほかない。包むのは聞き手がいるときだけで、
     * いないときは渡された世界をそのまま返す。増えるのは static 呼び出し 1 つ。
     *
     * <p>包みは 1 チャンク分の部品で使い回す。作るのは最初の部品のときだけで、
     * そこで催しが 1 度出る。
     *
     * <p>Paper との違い: Paper は StructureTemplate.placeInWorld の中で包みを外し、
     * ブロックの差し替えをその場で 1 度だけ行う。Shifu は包んだまま渡すので、
     * 差し替えは {@code TransformerGeneratorAccess.setBlock} が行う。プラグインが
     * ブロックの差し替えを登録したときだけ、Paper より広い範囲(placeInWorld の
     * 後始末の書き込みも)が差し替えの対象になる。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/levelgen/structure/StructureStart.java:113
     */
    public static net.minecraft.world.level.WorldGenLevel structureAccess(
            final net.minecraft.world.level.WorldGenLevel world,
            final net.minecraft.world.level.StructureManager accessor,
            final net.minecraft.world.level.levelgen.structure.StructureStart start,
            final net.minecraft.world.level.levelgen.structure.BoundingBox box,
            final net.minecraft.world.level.ChunkPos pos) {
        if (!listening(org.bukkit.event.world.AsyncStructureGenerateEvent.getHandlerList())) {
            return world;
        }

        org.bukkit.craftbukkit.util.TransformerGeneratorAccess access = structureAccess.get();

        if (access == null) {
            access = new org.bukkit.craftbukkit.util.TransformerGeneratorAccess();
            access.setHandle(world);
            access.setStructureTransformer(new org.bukkit.craftbukkit.util.CraftStructureTransformer(
                    start.generationEventCause, world, accessor, start.getStructure(), box, pos));
            structureAccess.set(access);
        }

        return access;
    }

    /** 1 チャンク分の部品を書き終えたところ。包みを片付ける。 */
    public static void structureAccessDone() {
        final org.bukkit.craftbukkit.util.TransformerGeneratorAccess access = structureAccess.get();

        if (access == null) {
            return;
        }

        structureAccess.remove();
        access.getStructureTransformer().discard();
    }


    // ------------------------------------------------------------ 木の育ち

    /**
     * 控えているあいだの {@code Level.getBlockState} が控えを読むか。
     *
     * <p>控えた位置は世界にまだ古いブロック(苗木)が残っているので、
     * {@code TreeFeature.getMaxFreeTreeHeight} が「上が塞がっている」と見て生成をやめる。
     * StructureGrowEvent に登録があると苗木が 1 本も育たず、骨粉だけが減っていた。
     * Paper も {@code getBlockState} で控えを読み戻している。
     *
     * <p>局所変数を増やさないように、有無と中身を別々に聞く形にしてある。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/Level.java:1150
     */
    public static boolean hasCapturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.containsKey(pos);
    }

    /** 控えた状態。{@link #hasCapturedTreeBlock} が true のときだけ呼ぶ。 */
    public static BlockState capturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.get(pos).getHandle();
    }

    /**
     * 木が育つあいだのブロックを控える。{@code Level.setBlock} の先頭。
     *
     * <p>StructureGrowEvent と BlockFertilizeEvent は「どの位置が変わったか」を
     * プラグインに渡し、外された分は置かない。位置は生成の中で決まるので、
     * 置く手前で押さえるほかない。押さえるのは
     * {@code captureTreeGeneration} を立てているあいだだけで、立てるのは
     * 聞き手がいるときだけなので、いないときは真偽値 1 つの比較で終わる。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/Level.java:898
     */
    public static boolean captureTreeBlock(final Level level, final BlockPos pos,
                                           final BlockState state, final int flags) {
        CraftBlockState captured = level.capturedBlockStates.get(pos);

        if (captured == null) {
            captured = org.bukkit.craftbukkit.block.CapturedBlockState.getTreeBlockState(level, pos, flags);
            level.capturedBlockStates.put(pos.immutable(), captured);
        }

        captured.setData(state);
        captured.setFlag(flags);

        return true;
    }

    /**
     * 育てようとしている木の種類を控える。{@code TreeGrower.growTree} の中、
     * 生成物が決まった直後。StructureGrowEvent が種類を要る。
     *
     * <p>控えている最中でなければ何もしない。Paper は知らない生成物で例外を
     * 投げるが、MOD が足した木で落ちるので、Shifu は種類を空のままにする
     * (StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/block/grower/TreeGrower.java:175
     */
    public static void treeType(final Level level,
                                final net.minecraft.core.Holder<
                                        net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> holder) {
        if (!level.captureTreeGeneration) {
            return;
        }

        final net.minecraft.resources.ResourceKey<
                net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> key =
                        holder.unwrapKey().orElse(null);

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(key);
    }

    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.resources.ResourceKey<
                    net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> key) {
        if (key == null) {
            return null;
        }

        if (key == net.minecraft.data.worldgen.features.TreeFeatures.OAK
                || key == net.minecraft.data.worldgen.features.TreeFeatures.OAK_BEES_005) {
            return org.bukkit.TreeType.TREE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.HUGE_RED_MUSHROOM) {
            return org.bukkit.TreeType.RED_MUSHROOM;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.HUGE_BROWN_MUSHROOM) {
            return org.bukkit.TreeType.BROWN_MUSHROOM;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE) {
            return org.bukkit.TreeType.COCOA_TREE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE_NO_VINE) {
            return org.bukkit.TreeType.SMALL_JUNGLE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.PINE) {
            return org.bukkit.TreeType.TALL_REDWOOD;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.SPRUCE) {
            return org.bukkit.TreeType.REDWOOD;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.ACACIA) {
            return org.bukkit.TreeType.ACACIA;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.BIRCH
                || key == net.minecraft.data.worldgen.features.TreeFeatures.BIRCH_BEES_005) {
            return org.bukkit.TreeType.BIRCH;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.SUPER_BIRCH_BEES_0002) {
            return org.bukkit.TreeType.TALL_BIRCH;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.SWAMP_OAK) {
            return org.bukkit.TreeType.SWAMP;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK
                || key == net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK_BEES_005) {
            return org.bukkit.TreeType.BIG_TREE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_BUSH) {
            return org.bukkit.TreeType.JUNGLE_BUSH;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.DARK_OAK) {
            return org.bukkit.TreeType.DARK_OAK;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_SPRUCE) {
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_PINE) {
            // 1.20.5 の API に MEGA_PINE は無い(1.20.6 から)。Paper 1.20.5 もこの木を MEGA_REDWOOD にする
            // (読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/world/level/block/grower/TreeGrower.java:207-208)
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_JUNGLE_TREE) {
            return org.bukkit.TreeType.JUNGLE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.AZALEA_TREE) {
            return org.bukkit.TreeType.AZALEA;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.MANGROVE) {
            return org.bukkit.TreeType.MANGROVE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.TALL_MANGROVE) {
            return org.bukkit.TreeType.TALL_MANGROVE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.CHERRY
                || key == net.minecraft.data.worldgen.features.TreeFeatures.CHERRY_BEES_005) {
            return org.bukkit.TreeType.CHERRY;
        }

        return null;
    }

    /**
     * 木の育ちの控えを始める。育てる呼び出しの直前。
     *
     * <p>既に外側が控えているときは false を返す。骨粉から苗木を育てるときに
     * 二重に発火しないため。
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
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/level/block/SaplingBlock.java:68
     *   Paper-Server src/main/java/net/minecraft/world/item/ItemStack.java:421
     */
    private static void fireGrow(final Level level, final BlockPos pos, final ServerPlayer player,
                                 final boolean bonemeal, final boolean fertilize) {
        level.captureTreeGeneration = false;

        final org.bukkit.TreeType type = net.minecraft.world.level.block.SaplingBlock.treeType;
        net.minecraft.world.level.block.SaplingBlock.treeType = null;

        if (level.capturedBlockStates.isEmpty()) {
            return;
        }

        final List<org.bukkit.block.BlockState> blocks =
                new ArrayList<>(level.capturedBlockStates.values());
        level.capturedBlockStates.clear();

        final org.bukkit.entity.Player who = player == null
                ? null : (org.bukkit.entity.Player) player.getBukkitEntity();
        org.bukkit.event.world.StructureGrowEvent grow = null;

        if (type != null) {
            grow = new org.bukkit.event.world.StructureGrowEvent(
                    org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld()),
                    type, bonemeal, who, blocks);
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
            org.bukkit.craftbukkit.block.CapturedBlockState.setBlockState(one);

            if (one instanceof CraftBlockState craft) {
                level.checkCapturedTreeStateForObserverNotify(pos, craft);
            }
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
            ShifuEvents.placeState(before.get(i), Block.UPDATE_ALL);
        }

        return false;
    }

    // ------------------------------------------------------------ 鍵の確認(BlockLockCheckEvent)

    /** {@link #lockCheck} が決めた結果。次の {@code canUnlock} が読む。決めていなければ null。 */
    private static Boolean lockDecision;

    /**
     * BlockLockCheckEvent。鍵つきの入れ物と信号灯を開く直前({@code canUnlock} を呼ぶ行の前)。
     * Paper と同じく、プレイヤーが開くとき、ブロックエンティティが世界に置かれているときだけ出す。
     * 結果は置いておき、続く {@code canUnlock} が vanilla の判定の代わりに返す。
     * 開けないときの文と音は、イベントのもの(変えられていればそれ)を送る。
     *
     * <p>読んだ位置(Paper 1.20.6): Paper-Server の net/minecraft/world/level/block/entity/BaseContainerBlockEntity.java(canUnlock)
     */
    public static void lockCheck(final BlockEntity blockEntity, final net.minecraft.world.entity.player.Player player,
                                 final net.minecraft.world.LockCode lock, final net.minecraft.network.chat.Component name) {
        lockDecision = null;

        if (!(player instanceof ServerPlayer serverPlayer)
                || !listening(io.papermc.paper.event.block.BlockLockCheckEvent.getHandlerList())
                || blockEntity.getLevel() == null
                || blockEntity.getLevel().getBlockEntity(blockEntity.getBlockPos()) != blockEntity) {
            return;
        }

        final net.kyori.adventure.text.Component lockedMessage = net.kyori.adventure.text.Component.translatable(
                "container.isLocked", io.papermc.paper.adventure.PaperAdventure.asAdventure(name));
        final net.kyori.adventure.sound.Sound lockedSound = net.kyori.adventure.sound.Sound.sound(
                org.bukkit.Sound.BLOCK_CHEST_LOCKED, net.kyori.adventure.sound.Sound.Source.BLOCK, 1.0F, 1.0F);
        // Paper 1.20.6 の構築子はブロックの状態(LockableTileState)も受ける(1.21.1 で外れた)
        final org.bukkit.block.Block block = CraftBlock.at(blockEntity.getLevel(), blockEntity.getBlockPos());
        final io.papermc.paper.event.block.BlockLockCheckEvent event = new io.papermc.paper.event.block.BlockLockCheckEvent(
                block, (io.papermc.paper.block.LockableTileState) block.getState(), serverPlayer.getBukkitEntity(),
                lockedMessage, lockedSound);
        event.callEvent();

        if (event.getResult() == org.bukkit.event.Event.Result.ALLOW) {
            lockDecision = true;
            return;
        }

        if (event.getResult() == org.bukkit.event.Event.Result.DENY
                || (!player.isSpectator() && !lock.unlocksWith(event.isUsingCustomKeyItemStack()
                        ? CraftItemStack.asNMSCopy(event.getKeyItem()) : player.getMainHandItem()))) {
            if (event.getLockedMessage() != null) {
                event.getPlayer().sendActionBar(event.getLockedMessage());
            }

            if (event.getLockedSound() != null) {
                event.getPlayer().playSound(event.getLockedSound());
            }

            lockDecision = false;
            return;
        }

        lockDecision = true;
    }

    /** {@link #lockCheck} が結果を決めたか。 */
    public static boolean lockDecided() {
        return lockDecision != null;
    }

    /** {@link #lockCheck} が決めた結果を返して消す。 */
    public static boolean takeLockDecision() {
        final boolean decided = lockDecision;
        lockDecision = null;

        return decided;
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
        random.setSeed((long) chunk.getPos().x * xRand + (long) chunk.getPos().z * zRand ^ level.getSeed());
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

    // ------------------------------------------------------------ 門(1.20.6 は changeDimension(ServerLevel) が門の入口)

    /** 門の行き先の段取り。入口の発火層が置き、呼び直した changeDimension と findDimensionEntryPoint の頭が読む。 */
    private static final class PortalPlan {
        Entity owner;
        boolean cancelled;
        ServerLevel world;
        /** 決めた行き先(ServerPlayer の上書きも済んだもの)。プレイヤーの findDimensionEntryPoint がそのまま返す */
        net.minecraft.world.level.portal.PortalInfo decided;
        /** 門を探す位置(ネザーの門)。Entity の findDimensionEntryPoint がここで探す */
        BlockPos search;
        int searchRadius;
        boolean canCreate;
        /** そのまま置く位置(エンドの門) */
        Vec3 direct;
    }

    private static PortalPlan portalPlan;

    /** 門の出口を Paper と同じに決めた値(行き先・理由・探す半径・探すか)。vanilla が出口を返さない組み合わせなら null。 */
    private record PortalTarget(org.bukkit.Location exit, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause, int searchRadius, boolean search) {}

    private static PortalTarget portalTarget(final Entity entity, final ServerLevel from, final ServerLevel destination,
                                             final float yaw, final float pitch) {
        final boolean fromEndToOverworld = from.dimension() == net.minecraft.world.level.Level.END
                && destination.dimension() == net.minecraft.world.level.Level.OVERWORLD;
        final boolean toEnd = destination.dimension() == net.minecraft.world.level.Level.END;

        if (!fromEndToOverworld && !toEnd) {
            final boolean toNether = destination.dimension() == net.minecraft.world.level.Level.NETHER;

            if (from.dimension() != net.minecraft.world.level.Level.NETHER && !toNether) {
                return null;
            }

            final double scale = net.minecraft.world.level.dimension.DimensionType.getTeleportationScale(from.dimensionType(), destination.dimensionType());
            final BlockPos pos = destination.getWorldBorder().clampToBounds(entity.getX() * scale, entity.getY(), entity.getZ() * scale);

            // 探す半径は Paper の既定(128 を行き先の座標の縮尺で割る)。vanilla のネザー 16・それ以外 128 と同じ
            return new PortalTarget(new org.bukkit.Location(destination.getWorld(), pos.getX(), pos.getY(), pos.getZ(), yaw, pitch),
                    org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.NETHER_PORTAL, toNether ? 16 : 128, true);
        }

        final BlockPos pos = toEnd ? ServerLevel.END_SPAWN_POINT : destination.getSharedSpawnPos();
        final int y = toEnd ? pos.getY()
                : destination.getChunkAt(pos).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) + 1;

        return new PortalTarget(new org.bukkit.Location(destination.getWorld(), pos.getX() + 0.5, y, pos.getZ() + 0.5, yaw, pitch),
                org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.END_PORTAL, 0, false);
    }

    /** 門のイベントで変えられた行き先を段取りに置く。探す門なら、その世界の境界の中へ寄せた位置で探す。 */
    private static void planTarget(final PortalPlan plan, final PortalTarget target, final org.bukkit.Location to, final int searchRadius,
                                   final boolean canCreate) {
        plan.world = ((org.bukkit.craftbukkit.CraftWorld) to.getWorld()).getHandle();

        if (target.search()) {
            plan.search = plan.world.getWorldBorder().clampToBounds(to.getX(), to.getY(), to.getZ());
            plan.searchRadius = searchRadius;
            plan.canCreate = canCreate;
        } else {
            plan.direct = new Vec3(to.getX(), to.getY(), to.getZ());
        }
    }

    /**
     * PlayerPortalEvent と PlayerTeleportEvent。{@code ServerPlayer.changeDimension} の入口。
     * エンドからオーバーワールドへ戻る(クレジット)ときは出さない(Paper と同じ)。
     *
     * <p>効かないもの: PlayerPortalEvent の門を作る半径(vanilla の 16 で作る)。
     *
     * <p>読んだ位置(Paper 1.20.6): Paper-Server の net/minecraft/server/level/ServerPlayer.java(changeDimension、callPortalEvent)
     *
     * @return 済ませたか(呼ぶ側は {@link #portalRedirected} を返す)
     */
    public static boolean playerPortal(final ServerPlayer player, final ServerLevel destination) {
        if (portalPlan != null && portalPlan.owner == player) {
            return false;
        }

        final boolean portalListened = listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList());
        final boolean teleportListened = listening(org.bukkit.event.player.PlayerTeleportEvent.getHandlerList());

        if (!portalListened && !teleportListened) {
            return false;
        }

        final ServerLevel from = player.serverLevel();

        if (from.dimension() == net.minecraft.world.level.Level.END && destination.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            return false;
        }

        final PortalTarget target = portalTarget(player, from, destination, player.getYRot(), player.getXRot());

        if (target == null) {
            return false;
        }

        final org.bukkit.Location enter = player.getBukkitEntity().getLocation();
        final PortalPlan plan = new PortalPlan();
        plan.owner = player;
        plan.world = destination;

        if (portalListened) {
            final org.bukkit.event.player.PlayerPortalEvent event = new org.bukkit.event.player.PlayerPortalEvent(
                    player.getBukkitEntity(), enter, target.exit().clone(), target.cause(), target.searchRadius(), true, 16);
            event.callEvent();

            if (event.isCancelled() || event.getTo() == null || event.getTo().getWorld() == null) {
                plan.cancelled = true;
                portalPlan = plan;

                return true;
            }

            if (!event.getTo().equals(target.exit()) || event.getSearchRadius() != target.searchRadius() || !event.getCanCreatePortal()) {
                planTarget(plan, target, event.getTo(), event.getSearchRadius(), event.getCanCreatePortal());
            }
        }

        // 行き先を先に決める(門を作るのもここ。Paper も PlayerTeleportEvent の前に作る)
        portalPlan = plan.search != null || plan.direct != null ? plan : null;
        net.minecraft.world.level.portal.PortalInfo info;

        try {
            info = player.shifuFindDimensionEntryPoint(plan.world);
        } finally {
            portalPlan = null;
        }

        if (info != null && teleportListened) {
            final org.bukkit.Location exit = org.bukkit.craftbukkit.util.CraftLocation.toBukkit(info.pos, plan.world.getWorld(), info.yRot, info.xRot);
            final org.bukkit.event.player.PlayerTeleportEvent event = new org.bukkit.event.player.PlayerTeleportEvent(
                    player.getBukkitEntity(), enter, exit.clone(), target.cause());
            event.callEvent();

            if (event.isCancelled() || event.getTo() == null) {
                info = null;
            } else if (!event.getTo().equals(exit)) {
                plan.world = ((org.bukkit.craftbukkit.CraftWorld) event.getTo().getWorld()).getHandle();
                info = new net.minecraft.world.level.portal.PortalInfo(org.bukkit.craftbukkit.util.CraftLocation.toVec3D(event.getTo()), info.speed,
                        event.getTo().getYaw(), event.getTo().getPitch());
            }
        }

        plan.search = null;
        plan.direct = null;
        plan.cancelled = info == null;
        plan.decided = info;
        portalPlan = plan;

        return true;
    }

    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。行き先や探す半径が変えられたら、
     * 段取りを置いて行き先の世界を返し、呼ぶ側は destination に入れ直す。findDimensionEntryPoint がその世界で探す。
     * changeDimension は呼び直さない(Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     * <p>読んだ位置(Paper 1.20.6): Paper-Server の net/minecraft/world/entity/Entity.java(findDimensionEntryPoint、callPortalEvent)
     *
     * @return 行き先の世界。取り消されたら null。変えられなければ渡されたもの
     */
    public static ServerLevel entityPortal(final Entity entity, final ServerLevel destination) {
        if (portalPlan != null && portalPlan.owner == entity) {
            // 前の段取りが使われずに残っている(出口を探す前に changeDimension を抜けた)
            portalPlan = null;
        }

        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList()) || !(entity.level() instanceof ServerLevel from)) {
            return destination;
        }

        // Paper の Entity.callPortalEvent は出口の向きを付けない
        final PortalTarget target = portalTarget(entity, from, destination, 0.0F, 0.0F);

        if (target == null) {
            return destination;
        }

        final org.bukkit.event.entity.EntityPortalEvent event = new org.bukkit.event.entity.EntityPortalEvent(
                entity.getBukkitEntity(), entity.getBukkitEntity().getLocation(), target.exit().clone(), target.searchRadius(),
                target.search() ? org.bukkit.PortalType.NETHER : org.bukkit.PortalType.ENDER);
        event.callEvent();

        if (event.isCancelled() || event.getTo() == null || event.getTo().getWorld() == null || !entity.isAlive()) {
            return null;
        }

        if (event.getTo().equals(target.exit()) && event.getSearchRadius() == target.searchRadius()) {
            return destination;
        }

        final PortalPlan plan = new PortalPlan();
        plan.owner = entity;
        planTarget(plan, target, event.getTo(), event.getSearchRadius(), false);
        portalPlan = plan;

        return plan.world;
    }

    /** {@link #playerPortal} が true を返したときに呼ぶ。取り消しなら null、そうでなければ呼び直した結果。 */
    public static Entity portalRedirected(final Entity entity) {
        final PortalPlan plan = portalPlan;

        if (plan == null || plan.owner != entity || plan.cancelled) {
            portalPlan = null;

            return null;
        }

        try {
            return entity.changeDimension(plan.world);
        } finally {
            if (portalPlan == plan) {
                portalPlan = null;
            }
        }
    }

    /** プレイヤーの行き先が先に決まっているか(ServerPlayer.findDimensionEntryPoint の頭)。 */
    public static boolean portalDecided(final Entity entity) {
        return portalPlan != null && portalPlan.owner == entity && portalPlan.decided != null;
    }

    public static net.minecraft.world.level.portal.PortalInfo takePortalDecided(final Entity entity) {
        final net.minecraft.world.level.portal.PortalInfo info = portalPlan.decided;
        portalPlan.decided = null;

        return info;
    }

    /** 門のイベントで変えられた行き先があるか(Entity.findDimensionEntryPoint の頭)。 */
    public static boolean portalPlanned(final Entity entity) {
        return portalPlan != null && portalPlan.owner == entity && !portalPlan.cancelled
                && (portalPlan.search != null || portalPlan.direct != null);
    }

    /** 変えられた行き先で出口を決める(門を探すか、その位置へ置く)。決めたら段取りから外す。 */
    public static net.minecraft.world.level.portal.PortalInfo plannedPortal(final Entity entity) {
        final PortalPlan plan = portalPlan;

        if (plan.direct != null) {
            final net.minecraft.world.level.portal.PortalInfo info = new net.minecraft.world.level.portal.PortalInfo(plan.direct,
                    entity.getDeltaMovement(), entity.getYRot(), entity.getXRot());
            plan.direct = null;

            return info;
        }

        final BlockPos pos = plan.search;
        plan.search = null;

        return searchPortal(entity, plan.world, pos, plan.searchRadius, plan.canCreate);
    }

    /**
     * 別の世界で門を探す(なければプレイヤーなら作る)。vanilla の findDimensionEntryPoint のネザーの門の分と同じ形で、
     * 探す半径だけを変える。
     */
    private static net.minecraft.world.level.portal.PortalInfo searchPortal(final Entity entity, final ServerLevel world, final BlockPos pos,
                                                                         final int searchRadius, final boolean canCreate) {
        final net.minecraft.world.level.border.WorldBorder border = world.getWorldBorder();
        final boolean toNether = world.dimension() == net.minecraft.world.level.Level.NETHER;
        // 半径が vanilla の既定(ネザー 16・それ以外 128)なら vanilla の探し方をそのまま使う
        java.util.Optional<net.minecraft.BlockUtil.FoundRectangle> found = searchRadius == (toNether ? 16 : 128)
                ? world.getPortalForcer().findPortalAround(pos, toNether, border)
                : findPortal(world, pos, border, searchRadius);
        final BlockPos entrance = entity.shifuPortalEntrancePos();
        final BlockState entranceState = entrance == null ? null : entity.level().getBlockState(entrance);

        if (found.isEmpty() && canCreate && entity instanceof ServerPlayer) {
            final Direction.Axis axis = entranceState == null ? Direction.Axis.X
                    : entranceState.getOptionalValue(net.minecraft.world.level.block.NetherPortalBlock.AXIS).orElse(Direction.Axis.X);
            portalEntity(entity);

            try {
                found = world.getPortalForcer().createPortal(pos, axis);
            } finally {
                portalEntity(null);
            }
        }

        return found.map(rect -> {
            final Direction.Axis axis;
            final Vec3 relative;

            if (entranceState != null && entranceState.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS)) {
                axis = entranceState.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS);
                final net.minecraft.BlockUtil.FoundRectangle around = net.minecraft.BlockUtil.getLargestRectangleAround(
                        entrance, axis, 21, Direction.Axis.Y, 21, p -> entity.level().getBlockState(p) == entranceState);
                relative = entity.shifuRelativePortalPosition(axis, around);
            } else {
                axis = Direction.Axis.X;
                relative = new Vec3(0.5, 0.0, 0.0);
            }

            return net.minecraft.world.level.portal.PortalShape.createPortalInfo(world, rect, axis, relative, entity,
                    entity.getDeltaMovement(), entity.getYRot(), entity.getXRot());
        }).orElse(null);
    }

    /**
     * vanilla の {@code PortalForcer.findPortalAround} と同じ探し方で、半径だけを変える
     * (Paper はこの形の重ね定義を足している。1.20.6 の vanilla の版は半径を行き先で決める)。
     */
    private static java.util.Optional<net.minecraft.BlockUtil.FoundRectangle> findPortal(final ServerLevel level, final BlockPos pos,
                                                                                   final net.minecraft.world.level.border.WorldBorder border,
                                                                                   final int radius) {
        final net.minecraft.world.entity.ai.village.poi.PoiManager poiManager = level.getPoiManager();
        poiManager.ensureLoadedAndValid(level, pos, radius);
        final java.util.Optional<net.minecraft.world.entity.ai.village.poi.PoiRecord> optional = poiManager.getInSquare(
                        poiType -> poiType.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.NETHER_PORTAL), pos, radius,
                        net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY)
                .filter(poi -> border.isWithinBounds(poi.getPos()))
                .sorted(java.util.Comparator.<net.minecraft.world.entity.ai.village.poi.PoiRecord>comparingDouble(poi -> poi.getPos().distSqr(pos))
                        .thenComparingInt(poi -> poi.getPos().getY()))
                .filter(poi -> level.getBlockState(poi.getPos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS))
                .findFirst();

        return optional.map(poi -> {
            final BlockPos portal = poi.getPos();
            level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(portal), 3, portal);
            final BlockState state = level.getBlockState(portal);

            return net.minecraft.BlockUtil.getLargestRectangleAround(portal,
                    state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS),
                    21, Direction.Axis.Y, 21, p -> level.getBlockState(p) == state);
        });
    }

    /** {@link #portalExit} が決めた、門から出る位置。 */
    private static net.minecraft.world.level.portal.PortalInfo portalExit;

    /** {@link #portalExit} が決めた、門から出る世界(変えられていなければ null)。 */
    private static ServerLevel portalExitWorld;

    /**
     * EntityPortalExitEvent。プレイヤー以外が門から出る位置を決めた直後(Paper と同じく向きの上下は今の値)。
     * 位置・向き・速さ・世界が変えられたら true を返し、呼ぶ側は {@link #portalExitWorld} で destination を入れ直して
     * {@link #takePortalExit} を受ける。changeDimension は呼び直さない(Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     * <p>読んだ位置(Paper 1.20.6): Paper-Server の net/minecraft/world/entity/Entity.java(teleportTo。EntityPortalExitEvent)
     */
    public static boolean portalExit(final Entity entity, final ServerLevel destination,
                                     final net.minecraft.world.level.portal.PortalInfo info) {
        if (!listening(org.bukkit.event.entity.EntityPortalExitEvent.getHandlerList())) {
            return false;
        }

        final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();
        final org.bukkit.Location to = new org.bukkit.Location(destination.getWorld(), info.pos.x, info.pos.y, info.pos.z, info.yRot, entity.getXRot());
        final org.bukkit.util.Vector after = org.bukkit.craftbukkit.util.CraftVector.toBukkit(info.speed);
        final org.bukkit.event.entity.EntityPortalExitEvent event = new org.bukkit.event.entity.EntityPortalExitEvent(
                bukkit, bukkit.getLocation(), to.clone(), bukkit.getVelocity(), after);
        event.callEvent();

        if (entity.isRemoved()) {
            return true;
        }

        if (event.isCancelled() || event.getTo() == null || (to.equals(event.getTo()) && after.equals(event.getAfter()))) {
            return false;
        }

        final org.bukkit.Location changed = event.getTo();
        final Vec3 speed = org.bukkit.craftbukkit.util.CraftVector.toNMS(event.getAfter());

        if (changed.getWorld() != null && ((org.bukkit.craftbukkit.CraftWorld) changed.getWorld()).getHandle() != destination) {
            portalExitWorld = ((org.bukkit.craftbukkit.CraftWorld) changed.getWorld()).getHandle();
        }

        portalExit = new net.minecraft.world.level.portal.PortalInfo(new Vec3(changed.getX(), changed.getY(), changed.getZ()), speed,
                changed.getYaw(), changed.getPitch());

        return true;
    }

    public static net.minecraft.world.level.portal.PortalInfo takePortalExit() {
        final net.minecraft.world.level.portal.PortalInfo info = portalExit;
        portalExit = null;

        return info;
    }

    /** {@link #portalExit} が別の世界へ変えたらその世界、変えていなければ渡されたもの。 */
    public static ServerLevel portalExitWorld(final ServerLevel destination) {
        final ServerLevel world = portalExitWorld;
        portalExitWorld = null;

        return world != null ? world : destination;
    }

    // ------------------------------------------------------------ PortalCreateEvent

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

    /**
     * PortalForcer.createPortal が足場・枠・門を置く範囲の前の状態を控える。置く位置は 1.20.6 の vanilla と同じ式で決める
     * (見つからなかったときは pos の真上から作る。作り直す高さが取れないときは vanilla も何も置かない)。
     *
     * <p>読んだ位置(Paper 1.20.6): Paper-Server の net/minecraft/world/level/portal/PortalForcer.java(createPortal)
     */
    public static java.util.Map<BlockPos, BlockState> portalForcerCapture(final ServerLevel level, final BlockPos closest,
                                                                         final double closestDistance, final BlockPos origin,
                                                                         final Direction direction, final int maxPlaceableY) {
        if (!listening(org.bukkit.event.world.PortalCreateEvent.getHandlerList())) {
            return null;
        }

        BlockPos base = closest;

        if (closestDistance == -1.0) {
            final int minStartY = Math.max(level.getMinBuildHeight() - -1, 70);
            final int maxStartY = maxPlaceableY - 9;

            if (maxStartY < minStartY) {
                return null;
            }

            base = new BlockPos(origin.getX(), net.minecraft.util.Mth.clamp(origin.getY(), minStartY, maxStartY), origin.getZ());
        }

        if (base == null) {
            return null;
        }

        final Direction clockWise = direction.getClockWise();

        return portalCapture(level,
                base.relative(direction, -1).relative(clockWise, -1).below(),
                base.relative(direction, 2).relative(clockWise, 1).above(3));
    }

    /** 範囲の前の状態を控える。門を通った個体があるときだけ(エンドの足場。Paper は個体を載せて出す)。 */
    public static java.util.Map<BlockPos, BlockState> portalEntityCapture(final LevelAccessor level, final BlockPos from, final BlockPos to) {
        if (portalEntity == null) {
            return null;
        }

        return portalCapture(level, from, to);
    }

    /**
     * EntityEnterBlockEvent。ハチが巣に入る直前。
     *
     * @return 入ってよいか
     */
    public static boolean enterHive(final BlockEntity hive, final net.minecraft.world.entity.Entity entity) {
        if (hive.getLevel() == null || !listening(org.bukkit.event.entity.EntityEnterBlockEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityEnterBlockEvent(entity.getBukkitEntity(), bukkit(hive.getLevel(), hive.getBlockPos())).callEvent();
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

        final boolean evaporates = level.dimensionType().ultraWarm();

        return fade(level, pos, evaporates ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
    }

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
                inventoryOf(from), CraftItemStack.asCraftMirror(itemStack.copyWithCount(1)), inventoryOf(to), didSourceInitiate);

        if (event.callEvent()) {
            return true;
        }

        if (cooldownTarget != null) {
            cooldownTarget.setCooldown(8);
        }

        return false;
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
                org.bukkit.craftbukkit.CraftGameEvent.minecraftToBukkit(event.value()), bukkit(level, BlockPos.containing(destination)),
                entity == null ? null : entity.getBukkitEntity());
        bukkitEvent.setCancelled(!vanillaReceives);
        bukkitEvent.callEvent();

        return !bukkitEvent.isCancelled();
    }

    /**
     * BlockRedstoneEvent(トラップドア)。開け閉めを決める直前。1.21.8 の Paper と同じく、
     * 開いていれば 15、閉じていれば 0 を古い強さ、ブロックの受ける強さを新しい強さにして、
     * 0 かどうかが変わるときか隣が信号源のときだけ発火する。
     *
     * @return 開けるか(プラグインの決めた強さが 0 より大きいか)。発火しなければ vanilla の値
     */
    public static boolean trapDoorRedstone(final Level level, final BlockPos pos, final boolean open,
                                           final net.minecraft.world.level.block.Block neighborBlock, final boolean signal) {
        if (!listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return signal;
        }

        final org.bukkit.block.Block block = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        final int power = block.getBlockPower();
        final int oldPower = open ? 15 : 0;

        if (oldPower == 0 ^ power == 0 || neighborBlock.defaultBlockState().isSignalSource()) {
            final org.bukkit.event.block.BlockRedstoneEvent event = new org.bukkit.event.block.BlockRedstoneEvent(block, oldPower, power);
            event.callEvent();

            return event.getNewCurrent() > 0;
        }

        return signal;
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
            org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state),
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
            org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state));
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

    /**
     * BlockRedstoneEvent(パワードレール)。CraftBukkit と同じく、電源が入っていれば 15、無ければ 0 を古い強さ、
     * その逆を新しい強さにして出し、プラグインが古い強さに戻したら書かない。
     *
     * @return 書いてよいか
     */
    public static boolean poweredRailRedstone(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                              final boolean powered) {
        final int oldPower = powered ? 15 : 0;
        return redstonePower(level, pos, oldPower, 15 - oldPower) != oldPower;
    }

    /**
     * BlockRedstoneEvent(レッドストーンダスト)。CraftBukkit と同じく、強さが変わるときだけ出す。
     *
     * @return 書く強さ(プラグインが決めた強さ。変わらないときと登録が無いときは newCurrent)
     */
    public static int redstoneWireTo(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                     final int oldCurrent, final int newCurrent) {
        return oldCurrent == newCurrent ? newCurrent : redstonePower(level, pos, oldCurrent, newCurrent);
    }

    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
     * <p>読んだ位置: Paper-Server@0d7eef2d71 src/main/java/net/minecraft/world/level/block/DoorBlock.java(Paper 1.20.5)(neighborChanged)
     *
     * @return vanilla を続けてよいか(登録が無いときだけ true)
     */
    public static boolean doorPower(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return true;
        }

        final net.minecraft.core.BlockPos other = pos.relative(
            state.getValue(net.minecraft.world.level.block.DoorBlock.HALF)
                == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER
                ? net.minecraft.core.Direction.UP : net.minecraft.core.Direction.DOWN);
        final org.bukkit.block.Block block = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        final int power = Math.max(block.getBlockPower(), org.bukkit.craftbukkit.block.CraftBlock.at(level, other).getBlockPower());
        final int oldPower = state.getValue(net.minecraft.world.level.block.DoorBlock.POWERED) ? 15 : 0;

        if (oldPower == 0 ^ power == 0) {
            final org.bukkit.event.block.BlockRedstoneEvent event = new org.bukkit.event.block.BlockRedstoneEvent(block, oldPower, power);
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            final boolean open = event.getNewCurrent() > 0;
            if (open != state.getValue(net.minecraft.world.level.block.DoorBlock.OPEN)) {
                level.playSound(null, pos, open ? ((net.minecraft.world.level.block.DoorBlock) state.getBlock()).type().doorOpen() : ((net.minecraft.world.level.block.DoorBlock) state.getBlock()).type().doorClose(), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
                level.gameEvent(null, open ? net.minecraft.world.level.gameevent.GameEvent.BLOCK_OPEN : net.minecraft.world.level.gameevent.GameEvent.BLOCK_CLOSE, pos);
            }

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, Boolean.valueOf(open)).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, Boolean.valueOf(open)), 2);
        }

        return false;
    }

    /**
     * BlockRedstoneEvent(罠付きチェスト)。開ける人の数を 0〜15 に丸めた強さが変わるときに出す。結果は使わない
     * (CraftBukkit と同じ)。
     */
    public static void redstoneCount(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                     final int oldCount, final int newCount) {
        final int oldPower = Math.max(0, Math.min(15, oldCount));
        final int newPower = Math.max(0, Math.min(15, newCount));

        if (oldPower != newPower) {
            redstonePower(level, pos, oldPower, newPower);
        }
    }

    /** 罠付きチェスト(ContainerOpenersCounter)。そこが罠付きチェストのときだけ {@link #redstoneCount} を出す。 */
    public static void trappedChest(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final int oldCount, final int newCount) {
        if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.TRAPPED_CHEST)) {
            redstoneCount(level, pos, oldCount, newCount);
        }
    }

    /**
     * BlockRedstoneEvent(書見台)。Paper と同じく、強さが変わるときだけ出し、ちょうど新しい強さでなければ書かない。
     *
     * @return 書いてよいか
     */
    public static boolean lecternRedstone(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                          final boolean wasPowered, final boolean powered) {
        if (wasPowered == powered) {
            return true;
        }

        final int target = powered ? 15 : 0;
        return redstonePower(level, pos, wasPowered ? 15 : 0, target) == target;
    }

    /**
     * 感圧板。乗っているもの 1 つずつ {@link #physicalInteract} を出し、取り消されなかった数を返す。
     * skipIgnoring は vanilla と同じく isIgnoringBlockTriggers のものを数えない(出さない)とき true。
     */
    public static int pressurePlateCount(final Level level, final BlockPos pos, final java.util.List<? extends Entity> entities,
                                         final boolean skipIgnoring) {
        int count = 0;

        for (final Entity entity : entities) {
            if (skipIgnoring && entity.isIgnoringBlockTriggers()) {
                continue;
            }

            if (physicalInteract(entity, level, pos)) {
                count++;
            }
        }

        return count;
    }

    /** 重さの感圧板の信号。vanilla と同じ式で、数えるのは {@link #pressurePlateCount} が数えたものだけ。 */
    public static int weightedPlateSignal(final Level level, final BlockPos pos, final java.util.List<? extends Entity> entities,
                                          final int maxWeight, final boolean skipIgnoring) {
        final int count = Math.min(pressurePlateCount(level, pos, entities, skipIgnoring), maxWeight);

        if (count > 0) {
            final float f = (float) Math.min(maxWeight, count) / (float) maxWeight;
            return net.minecraft.util.Mth.ceil(f * 15.0F);
        }

        return 0;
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

    /**
     * BlockDispenseEvent(既定の挙動)。{@code spawnItem} で ItemEntity を作って速度を決めたあと、世界に足す直前。
     * Paper と同じ位置で、取り消し・アイテムの差し替え・速度の差し替えが効く。
     *
     * @return 世界に足してよいか
     */
    public static boolean dispenseItem(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.item.ItemEntity itemEntity) {
        final net.minecraft.core.dispenser.BlockSource source = dispenseSource;
        final net.minecraft.world.item.ItemStack remaining = dispenseRemaining;
        dispenseSource = null;
        dispenseRemaining = null;

        if (source == null || !listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.craftbukkit.inventory.CraftItemStack craftItem = org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(itemEntity.getItem());
        final net.minecraft.world.phys.Vec3 motion = itemEntity.getDeltaMovement();
        final org.bukkit.event.block.BlockDispenseEvent event = new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(level, source.pos()), craftItem.clone(), new org.bukkit.util.Vector(motion.x, motion.y, motion.z));

        if (!event.callEvent()) {
            // Paper と同じく、取り出した 1 個を戻す
            remaining.grow(1);

            return false;
        }

        itemEntity.setItem(org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getItem()));
        final org.bukkit.util.Vector velocity = event.getVelocity();
        itemEntity.setDeltaMovement(new net.minecraft.world.phys.Vec3(velocity.getX(), velocity.getY(), velocity.getZ()));

        return true;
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

    /**
     * BlockDropItemEvent(ブラシで怪しい砂・砂利から掘り出す)。Paper は {@code dropContent} の {@code addFreshEntity} を
     * {@code handleBlockDropItemEvent} に置き換え、取り消されなければその中で世界に足す。
     *
     * <p>読んだ位置(Paper 1.20.5): Paper-Server の HEAD:src/main/java/net/minecraft/world/level/block/entity/BrushableBlockEntity.java(dropContent)
     *
     * @return 発火の側で足したか。false なら vanilla の addFreshEntity に進む
     */
    public static boolean brushDrop(final net.minecraft.world.level.block.entity.BlockEntity blockEntity, final Entity user,
                                    final net.minecraft.world.entity.item.ItemEntity item) {
        if (!(user instanceof ServerPlayer player) || !listening(org.bukkit.event.block.BlockDropItemEvent.getHandlerList())) {
            return false;
        }

        final org.bukkit.block.Block block = org.bukkit.craftbukkit.block.CraftBlock.at(blockEntity.getLevel(), blockEntity.getBlockPos());
        org.bukkit.craftbukkit.event.CraftEventFactory.handleBlockDropItemEvent(block, block.getState(), player, java.util.List.of(item));
        return true;
    }
}
