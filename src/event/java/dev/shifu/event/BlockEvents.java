// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockSource;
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
                        bukkit(entity.level, pos), entity.getBukkitEntity(), 8);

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
    /**
     * 1 個だけの写し。1.18.2 の {@code ItemStack} に {@code copyWithCount} は無い。
     * Paper は {@code split(1)} で元を減らしているが、ここは vanilla の行が続くので減らさない。
     */
    private static ItemStack one(final ItemStack stack) {
        final ItemStack copy = stack.copy();
        copy.setCount(1);

        return copy;
    }

    public static boolean dispense(final BlockSource source, final ItemStack dispensed, final Vec3 velocity) {
        if (!listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return true;
        }

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(dispensed.isDamageableItem() ? dispensed : one(dispensed));

        return new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(source.getLevel(), source.getPos()), craftItem.clone(), CraftVector.toBukkit(velocity)).callEvent();
    }

    /** 位置を渡す版。 */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed, final BlockPos to) {
        return dispense(source, dispensed, new Vec3(to.getX(), to.getY(), to.getZ()));
    }

    /** 速度も位置も無い版。 */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed) {
        return dispense(source, dispensed, Vec3.ZERO);
    }



    /**
     * BlockShearEntityEvent。ディスペンサーのハサミが生き物を刈る直前。
     *
     * <p>効かないもの: 落とし物の差し替え(vanilla の {@code shear} が自分で落とす)。
     * 1.19.4 のイベントは落とし物を持たない。
     *
     * @return 刈ってよいか
     */
    public static boolean shearByBlock(final ServerLevel level, final BlockPos dispenser,
                                       final net.minecraft.world.entity.animal.Sheep entity, final ItemStack tool) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callBlockShearEntityEvent(entity, bukkit(level, dispenser),
                CraftItemStack.asCraftMirror(tool)).isCancelled();
    }

    /**
     * ディスペンサーのハサミの側で、刈る生き物の位置は分かるがディスペンサーの位置と
     * 使った道具が分からないので置く。1.20.6 の {@code tryShearLivingEntity} は
     * 位置しか受け取らない(Paper は引数を 2 つ増やしている)。
     */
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

        projectile.projectileSource = new org.bukkit.craftbukkit.projectiles.CraftBlockProjectileSource((net.minecraft.world.level.block.entity.DispenserBlockEntity) source.getEntity());
    }

    /** {@link #dispensingProjectile} が置いたディスペンサー。{@link #dispensedProjectile} が取り出す。 */
    private static BlockSource projectileDispenser;

    /**
     * 投射物が局所変数に無い所で、作って世界に足す文の直前にディスペンサーを置く
     * (小さい火の玉は {@code addFreshEntity} の引数の中で作る)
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

        return !CraftEventFactory.callEntityChangeBlockEvent(entity, pos, lit).isCancelled();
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

        return !CraftEventFactory.callEntityChangeBlockEvent(entity, pos, newState).isCancelled();
    }

    /**
     * 羊などが草(背の高い草)を食べる。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: Paper-Server@4409c673f2 src/main/java/net/minecraft/world/entity/ai/goal/EatBlockGoal.java(Paper 1.15.2)
     */
    public static void griefEatPlant(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true).isCancelled()) {
            level.destroyBlock(pos, false);
        }
    }

    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: Paper-Server@4409c673f2 src/main/java/net/minecraft/world/entity/ai/goal/EatBlockGoal.java(Paper 1.15.2)
     */
    public static void griefEatGrass(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), true).isCancelled()) {
            level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
        }
    }

    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     * <p>読んだ位置: Paper-Server@4409c673f2 src/main/java/net/minecraft/world/level/block/CropBlock.java(Paper 1.15.2)
     */
    public static void griefCrop(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || !(entity instanceof net.minecraft.world.entity.monster.Ravager)) {
            return;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true).isCancelled()) {
            level.destroyBlock(pos, true, entity);
        }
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

        final CraftBlockState snapshot = CraftBlockState.getBlockState(world, pos);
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
        if (level.getBlockState(to).getBlock() == net.minecraft.world.level.block.Blocks.FIRE) {
            return true;
        }

        if (listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList())
                && CraftEventFactory.callBlockIgniteEvent(level, to, from).isCancelled()) {
            return false;
        }

        if (!listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList())) {
            return true;
        }

        final CraftBlockState snapshot = CraftBlockState.getBlockState(level, to);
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

    // EntityConstructEvent は 26.x で入った Paper のイベントで、1.15.2 の API には無い。

    // ------------------------------------------------------------ コンポスター

    private static boolean compostNotConsumed;


    /** 入れた側で、取り消されたときはアイテムを減らさない。 */
    public static boolean compostConsumes() {
        final boolean cancelled = compostNotConsumed;
        compostNotConsumed = false;

        return !cancelled;
    }

    // ------------------------------------------------------------ ホッパー・ドロッパー




    /** Paper-API 1.15.2 に HopperInventorySearchEvent が無いので常に false。 */
    public static boolean listeningHopperSearch() {
        return false;
    }

    /**
     * HopperInventorySearchEvent。ホッパーが相手の容器を探した結果を差し替える。
     *
     * <p>Paper-API 1.15.2 に HopperInventorySearchEvent が無いので vanilla の値をそのまま返す。
     * 1.19.4 では第 5 引数に {@code ContainerType} を取っていた。
     */
    public static Container hopperSearch(final Level level, final BlockPos hopper, final BlockPos searched,
                                         final Container found) {
        return found;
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
            spongeAbsorbed.add(CraftBlockState.getBlockState(level, pos));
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

    // 1.17.1 の BlockReceiveGameEvent(振動)は 1.16.5 に無い


    // ------------------------------------------------------------ ポータル




    public static boolean listeningPortal() {
        return listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList())
                || listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList());
    }

    // ------------------------------------------------------------ 書見台・看板・鐘



    /**
     * SignChangeEvent。1.15.2 の行は ServerGamePacketListenerImpl.handleSignUpdate で 1 行ずつ
     * setMessage される。その手前で発火する。
     *
     * <p>1.15.2 の行は packet の文字列そのまま(書式は setMessage の中で vanilla が落とす)。
     *
     * <p>効かないもの: プラグインが書いた行の色(vanilla が書式を落とす)。
     *
     * <p>書き換えた行は {@link #changedSignLines} で渡す。戻り値で渡して呼ぶ側の局所変数に受けると、
     * 公式の {@code updateSignText} にもある List の局所変数が 2 つになり、
     * MixinExtras の {@code @Local List} が当たらない。
     *
     * @return vanilla の行をそのまま書いてよいか。false なら取り消し({@link #changedSignLines} が null)か、
     *         書き換えた行がある
     */
    public static boolean signChange(
            final net.minecraft.world.level.block.entity.SignBlockEntity sign,
            final net.minecraft.server.level.ServerPlayer player,
            final java.util.List<String> lines) {
        changedSignLines = null;

        if (!ShifuEvents.listening(org.bukkit.event.block.SignChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), player.getBukkitEntity(), lines.toArray(new String[0]));

        if (!event.callEvent()) {
            return false;
        }

        final java.util.List<String> result = new java.util.ArrayList<>(lines);
        boolean changed = false;

        for (int i = 0; i < result.size() && i < event.getLines().length; i++) {
            if (!java.util.Objects.equals(lines.get(i), event.getLine(i))) {
                changed = true;
                result.set(i, event.getLine(i));
            }
        }

        if (!changed) {
            return true;
        }

        changedSignLines = result;

        return false;
    }

    /** {@link #signChange} が false を返したときの、書き込む行。取り消しなら null。 */
    public static java.util.List<String> changedSignLines() {
        return changedSignLines;
    }

    private static java.util.List<String> changedSignLines;

    /**
     * 看板の面。1.18.2 の {@code org.bukkit.block.sign.Side} は {@code FRONT} しか無く、
     * SignChangeEvent も面を取らないので、受け取った面は使わない。
     */
    public static void signSide(final boolean front) {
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

    // 1.17.1 の FurnaceStartSmeltEvent は 1.15.2 の API に無い


    /**
     * FurnaceSmeltEvent。焼き上がりを結果の枠に入れる直前(呼び出し側で)。
     *
     * @return 入れる結果。取り消されたら null。差し替えた結果が枠の物と重ねられないときも null
     */
    public static ItemStack furnaceSmelt(final ServerLevel level, final BlockPos pos, final net.minecraft.core.NonNullList<ItemStack> items,
                                         final ItemStack ingredient, final ItemStack result,
                                         final net.minecraft.world.item.crafting.Recipe<?> recipe) {
        if (!listening(org.bukkit.event.inventory.FurnaceSmeltEvent.getHandlerList())) {
            return result;
        }

        final org.bukkit.event.inventory.FurnaceSmeltEvent event = new org.bukkit.event.inventory.FurnaceSmeltEvent(
                bukkit(level, pos), CraftItemStack.asCraftMirror(ingredient), CraftItemStack.asBukkitCopy(result));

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
     * <p>読んだ位置(Paper 1.15.2): Paper-Server の net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java(burn)
     *
     * @return 入れる結果。登録が無ければ渡した結果。取り消されたとき、差し替えた結果が枠の物と重ねられないときは null
     */
    public static ItemStack furnaceSmelt(final net.minecraft.core.NonNullList<ItemStack> items, final ItemStack ingredient, final ItemStack result,
                                         final net.minecraft.world.item.crafting.Recipe<?> recipe) {
        final net.minecraft.world.level.Level level = furnaceSmeltLevel;
        final BlockPos pos = furnaceSmeltPos;
        furnaceSmeltLevel = null;
        furnaceSmeltPos = null;

        if (!(level instanceof ServerLevel serverLevel) || !listening(org.bukkit.event.inventory.FurnaceSmeltEvent.getHandlerList())) {
            return result;
        }

        final ItemStack replaced = furnaceSmelt(serverLevel, pos, items, ingredient, result, recipe);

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
                        org.bukkit.craftbukkit.util.CraftMagicNumbers.getMaterial(taken.getItem()), count, xp)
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
                bukkit(level, pos), CraftItemStack.asCraftMirror(source), CraftItemStack.asBukkitCopy(result));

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
     * <p>1.19.4 に {@code BrushableBlockEntity} は無いので、呼ぶ側は今のところ無い。
     *
     * @param next 次の段の状態(壊れるなら中身のブロック)
     * @return 削ってよいか
     */
    public static boolean brush(final BlockEntity brushable, final LivingEntity user, final BlockState next) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityChangeBlockEvent(user, brushable.getBlockPos(), next).isCancelled();
    }



    // ------------------------------------------------------------ 錠

    /** Paper-API 1.15.2 に BlockLockCheckEvent が無いので常に false。 */
    public static boolean listeningLockCheck() {
        return false;
    }

    // ------------------------------------------------------------ ビーコン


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

        final CraftBlockState snapshot = CraftBlockState.getBlockState(level, pos);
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

        final CraftBlockState snapshot = CraftBlockState.getBlockState(level, pos);
        snapshot.setData(newState);

        return new org.bukkit.event.block.BlockGrowEvent(snapshot.getBlock(), snapshot).callEvent();
    }

    // 1.17.1 のアメジストの芽(amethystGrow)は 1.16.5 に無い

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

        return !CraftEventFactory.callEntityChangeBlockEvent(lightning, pos, newState).isCancelled();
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
     * <p>1.19.4 のイベントは使った手を取らない。
     *
     * @param allowed vanilla の判定
     * @return 実際に置けるか
     */
    public static boolean canBuild(final net.minecraft.world.item.BlockPlaceContext context,
                                   final net.minecraft.world.level.block.state.BlockState state,
                                   final boolean allowed) {
        final org.bukkit.entity.Player player =
                context.getPlayer() instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null;
        final org.bukkit.event.block.BlockCanBuildEvent event = new org.bukkit.event.block.BlockCanBuildEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(context.getLevel(), context.getClickedPos()), player,
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), allowed);
        event.callEvent();

        return event.isBuildable();
    }


    // CompostItemEvent と EntityCompostItemEvent は 1.15.2 の Paper API に無い(呼ぶ所は無かった)

    /**
     * BeaconEffectEvent。ビーコンの効果を 1 人にかける直前。
     *
     * <p>Paper はプラグインが差し替えた効果をかける。vanilla の
     * {@code addEffect} の引数は変えられないので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean beaconEffect(final net.minecraft.world.level.Level level,
                                       final net.minecraft.core.BlockPos pos,
                                       final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.effect.MobEffect effect,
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

    /** Paper-API 1.15.2 に BrewingStartEvent が無いので常に false。 */
    public static boolean brewingStartListening() {
        return false;
    }

    /**
     * BrewingStartEvent。醸造が始まる直後。
     *
     * <p>Paper-API 1.15.2 に BrewingStartEvent が無いので vanilla の時間をそのまま返す。
     *
     * @return 醸造にかける時間
     */
    public static int brewingStart(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                   final net.minecraft.world.item.ItemStack ingredient, final int brewTime) {
        return brewTime;
    }

    /** Paper-API 1.15.2 に CampfireStartEvent が無いので常に false。 */
    public static boolean campfireStartListening() {
        return false;
    }

    /**
     * CampfireStartEvent。焚き火に載せた直後。
     *
     * <p>Paper-API 1.15.2 に CampfireStartEvent が無いので vanilla の時間をそのまま返す。
     *
     * @return 焼くのにかける時間
     */
    public static int campfireStart(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final net.minecraft.world.item.ItemStack food,
                                    final net.minecraft.world.item.crafting.CampfireCookingRecipe recipe,
                                    final int cookTime) {
        return cookTime;
    }


    // 1.17.1 の GenericGameEvent(ゲームイベント)は 1.16.5 に無い


    /**
     * InventoryMoveItemEvent。ホッパーなどが 1 個ずつ移す直前。
     *
     * <p>渡す入れ物は {@code CraftInventory} をそのまま作る。Paper は
     * 二重チェストなどを見分けているが、その振り分けは 1.19.4 の木に無い。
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

        return new org.bukkit.event.inventory.InventoryMoveItemEvent(
                new org.bukkit.craftbukkit.inventory.CraftInventory(from),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                new org.bukkit.craftbukkit.inventory.CraftInventory(to),
                from instanceof net.minecraft.world.level.block.entity.Hopper).callEvent();
    }


    /**
     * BrewEvent。醸造が終わって中身を書き換える直前。
     *
     * <p>1.16.5 の BrewEvent は結果を持たない(結果を書き換える API は 1.17 から)。
     * Paper 1.16.5 も取り消しだけを見る。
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

        return new org.bukkit.event.inventory.BrewEvent(block,
                (org.bukkit.inventory.BrewerInventory) state.getInventory(), fuel).callEvent();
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
     * BlockDispenseArmorEvent。ディスペンサーが防具を着せる直前。
     *
     * <p>差し替えた品({@code setItem})は vanilla の行が持つので使っていない。
     */
    public static boolean dispenseArmor(final net.minecraft.core.BlockSource pointer,
                                        final net.minecraft.world.item.ItemStack armor,
                                        final net.minecraft.world.entity.LivingEntity target) {
        if (!ShifuEvents.listening(org.bukkit.event.block.BlockDispenseArmorEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.block.BlockDispenseArmorEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(pointer.getLevel(), pointer.getPos()),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(one(armor)).clone(),
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) target.getBukkitEntity()).callEvent();
    }


    // BlockBreakProgressUpdateEvent は 1.15.2 の Paper API に無い(規則も外した)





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
     * <p>1.15.2 には Features の定数が無く、Paper は ConfiguredFeature の設定(config)が BiomeDefaultFeatures の
     * 定数と同じものかで見分ける(AbstractTreeGrower.setTreeType)。
     *
     * <p>読んだ位置(Paper 1.15.2):
     *   sources/net/minecraft/world/level/block/grower/AbstractTreeGrower.java.patch.cb:76-112
     */
    public static void treeType(final net.minecraft.world.level.LevelAccessor accessor,
                                final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> feature) {
        if (!(accessor instanceof Level level) || !level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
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

    /** 木の feature から Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。 */
    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> key) {
        if (key == null) {
            return null;
        }

        final Object config = key.config;

        if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.NORMAL_TREE_CONFIG
                || config == net.minecraft.world.level.biome.BiomeDefaultFeatures.NORMAL_TREE_WITH_BEES_005_CONFIG) {
            return org.bukkit.TreeType.TREE;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.HUGE_RED_MUSHROOM_CONFIG) {
            return org.bukkit.TreeType.RED_MUSHROOM;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.HUGE_BROWN_MUSHROOM_CONFIG) {
            return org.bukkit.TreeType.BROWN_MUSHROOM;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.JUNGLE_TREE_CONFIG) {
            return org.bukkit.TreeType.COCOA_TREE;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.JUNGLE_TREE_NOVINE_CONFIG) {
            return org.bukkit.TreeType.SMALL_JUNGLE;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.PINE_TREE_CONFIG) {
            return org.bukkit.TreeType.TALL_REDWOOD;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.SPRUCE_TREE_CONFIG) {
            return org.bukkit.TreeType.REDWOOD;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.ACACIA_TREE_CONFIG) {
            return org.bukkit.TreeType.ACACIA;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.BIRCH_TREE_CONFIG
                || config == net.minecraft.world.level.biome.BiomeDefaultFeatures.BIRCH_TREE_WITH_BEES_005_CONFIG) {
            return org.bukkit.TreeType.BIRCH;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.SUPER_BIRCH_TREE_WITH_BEES_0002_CONFIG) {
            return org.bukkit.TreeType.TALL_BIRCH;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.SWAMP_TREE_CONFIG) {
            return org.bukkit.TreeType.SWAMP;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.FANCY_TREE_CONFIG
                || config == net.minecraft.world.level.biome.BiomeDefaultFeatures.FANCY_TREE_WITH_BEES_005_CONFIG) {
            return org.bukkit.TreeType.BIG_TREE;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.JUNGLE_BUSH_CONFIG) {
            return org.bukkit.TreeType.JUNGLE_BUSH;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.DARK_OAK_TREE_CONFIG) {
            return org.bukkit.TreeType.DARK_OAK;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.MEGA_SPRUCE_TREE_CONFIG
                || config == net.minecraft.world.level.biome.BiomeDefaultFeatures.MEGA_PINE_TREE_CONFIG) {
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.MEGA_JUNGLE_TREE_CONFIG) {
            return org.bukkit.TreeType.JUNGLE;
        }

        return null;
    }

    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
     * <p>読んだ位置(Paper 1.19.4):
     *   Paper-Server src/main/java/net/minecraft/world/level/block/SaplingBlock.java(StructureGrowEvent)
     *   Paper-Server src/main/java/net/minecraft/world/item/ItemStack.java(BlockFertilizeEvent)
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
                    new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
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
            one.update(true);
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
            after.add(CraftBlockState.getBlockState(level, state.getPosition()));
        }

        if (new org.bukkit.event.block.SpongeAbsorbEvent(bukkit(level, sponge), after).callEvent()) {
            return true;
        }

        for (int i = before.size() - 1; i >= 0; i--) {
            ShifuEvents.placeState(before.get(i), 3 /* 1.16.5 以前の Block に UPDATE_ALL は無い */);
        }

        return false;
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

    // 門(PlayerPortalEvent・EntityPortalEvent・EntityPortalExitEvent・PortalCreateEvent)は、1.15.2 の門の作りが
    // 1.16.2 より前の形(Entity.changeDimension の中で BlockPattern.PortalInfo を探す)なので、まだ出していない

    /**
     * 氷が溶ける。消えるか水になるかは vanilla と同じ判定で決める。
     *
     * @return 溶かしてよいか
     */
    public static boolean iceMelt(final Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockFadeEvent.getHandlerList())) {
            return true;
        }

        final boolean evaporates = level.dimension.isUltraWarm();

        return fade(level, pos, evaporates ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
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
     * <p>この版の HopperBlockEntity.setCooldown は private で、呼ぶ規則はドロッパーだけなので、ホッパーの待ち時間は置かない。
     *
     * @return 運んでよいか
     */
    public static boolean moveItem(final Container from, final Container to, final ItemStack itemStack, final boolean didSourceInitiate) {
        if (!listening(org.bukkit.event.inventory.InventoryMoveItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.inventory.InventoryMoveItemEvent event = new org.bukkit.event.inventory.InventoryMoveItemEvent(
                inventoryOf(from), CraftItemStack.asCraftMirror(one(itemStack)), inventoryOf(to), didSourceInitiate);

        return event.callEvent();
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
     * <p>読んだ位置: Paper-Server@4409c673f2 src/main/java/net/minecraft/world/level/block/DoorBlock.java(Paper 1.15.2)(neighborChanged)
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
                level.levelEvent(null, open ? (state.getMaterial() == net.minecraft.world.level.material.Material.METAL ? 1005 : 1006) : (state.getMaterial() == net.minecraft.world.level.material.Material.METAL ? 1011 : 1012), pos, 0);
            }

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, open).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 2);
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
        if (level.getBlockState(pos).getBlock() == net.minecraft.world.level.block.Blocks.TRAPPED_CHEST) {
            redstoneCount(level, pos, oldCount, newCount);
        }
    }

    /** 罠付きチェスト(1.16.5 以下の ChestBlockEntity)。世界に置かれた罠付きチェストのときだけ出す。 */
    public static void trappedChestEntity(final net.minecraft.world.level.block.entity.BlockEntity chest,
                                          final int oldCount, final int newCount) {
        if (chest.getLevel() != null && chest.getBlockState().getBlock() == net.minecraft.world.level.block.Blocks.TRAPPED_CHEST) {
            redstoneCount(chest.getLevel(), chest.getBlockPos(), oldCount, newCount);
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
     * BlockRedstoneEvent(トラップドア)。開け閉めを決める直前。CraftBukkit と同じく、開いていれば 15、
     * 閉じていれば 0 を古い強さ、ブロックの受ける強さを新しい強さにして、0 かどうかが変わるときか
     * 隣が信号源のときだけ発火する。
     *
     * @return 開けるか(プラグインの決めた強さが 0 より大きいか)。発火しなければ vanilla の値
     */
    public static boolean trapDoorRedstone(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                           final boolean open, final net.minecraft.world.level.block.Block neighborBlock,
                                           final boolean signal) {
        if (org.bukkit.event.block.BlockRedstoneEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return signal;
        }

        final org.bukkit.block.Block block = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        final int power = block.getBlockPower();
        final int oldPower = open ? 15 : 0;

        if (oldPower == 0 ^ power == 0 || neighborBlock.defaultBlockState().isSignalSource()) {
            final org.bukkit.event.block.BlockRedstoneEvent event = new org.bukkit.event.block.BlockRedstoneEvent(block, oldPower, power);
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            return event.getNewCurrent() > 0;
        }

        return signal;
    }

    /**
     * PlayerInteractEvent(PHYSICAL)か EntityInteractEvent。踏んだ・触れたもの 1 つについて出す。
     *
     * @return 続けてよいか
     */
    public static boolean physicalInteract(final Entity entity, final Level level, final BlockPos pos) {
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            if (!listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
                return true;
            }

            return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerInteractEvent((net.minecraft.world.entity.player.Player) entity,
                    org.bukkit.event.block.Action.PHYSICAL, pos, null, null, null).isCancelled();
        }

        if (!listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.EntityInteractEvent event = new org.bukkit.event.entity.EntityInteractEvent(entity.getBukkitEntity(), bukkit(level, pos));
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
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

    /**
     * 耕地を踏み荒らす。PHYSICAL / EntityInteractEvent を出し、取り消されなければ土への EntityChangeBlockEvent を出す。
     *
     * @return 土に戻してよいか
     */
    public static boolean farmTrample(final Entity entity, final Level level, final BlockPos pos) {
        return physicalInteract(entity, level, pos)
                && entityChangeBlock(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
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

    // ------------------------------------------------------------ 大釜(1 つのブロックの CauldronBlock)

    /** 分かれ目で出して通った大釜の位置。そのあとの setWaterLevel(cauldronSet)で二重に出さないため。 */
    private static net.minecraft.core.BlockPos cauldronDone;

    /**
     * CauldronLevelChangeEvent(使う・火が消える)。Paper の changeLevel と同じく、使い方ごとの分かれ目の直後で出す。
     *
     * @return 続けてよいか
     */
    public static boolean cauldronChange(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                         final net.minecraft.world.level.block.state.BlockState state, final int newLevel,
                                         final net.minecraft.world.entity.Entity entity,
                                         final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        cauldronDone = null;
        if (!listening(org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList())) {
            return true;
        }

        if (!cauldronEvent(level, pos, state, newLevel, entity, reason)) {
            return false;
        }

        cauldronDone = pos.immutable();
        return true;
    }

    /** setWaterLevel の頭。分かれ目で出したものでなければ UNKNOWN で出す。 */
    public static boolean cauldronSet(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.level.block.state.BlockState state, final int newLevel) {
        final net.minecraft.core.BlockPos done = cauldronDone;
        cauldronDone = null;
        if (pos.equals(done) || !listening(org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList())) {
            return true;
        }

        return cauldronEvent(level, pos, state, newLevel, null, org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason.UNKNOWN);
    }

    /** 雨で満ちる(UNKNOWN。vanilla のとおり 1 つ増やす)。 */
    public static boolean cauldronRain(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                       final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList())) {
            return true;
        }

        return cauldronEvent(level, pos, state, state.getValue(net.minecraft.world.level.block.CauldronBlock.LEVEL) + 1, null,
                org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason.UNKNOWN);
    }

    private static boolean cauldronEvent(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                         final net.minecraft.world.level.block.state.BlockState state, final int newLevel,
                                         final net.minecraft.world.entity.Entity entity,
                                         final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason) {
        final org.bukkit.event.block.CauldronLevelChangeEvent event = new org.bukkit.event.block.CauldronLevelChangeEvent(
                level.getWorld().getBlockAt(pos.getX(), pos.getY(), pos.getZ()),
                entity == null ? null : entity.getBukkitEntity(), reason,
                state.getValue(net.minecraft.world.level.block.CauldronBlock.LEVEL), net.minecraft.util.Mth.clamp(newLevel, 0, 3));
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    /**
     * BlockDispenseEvent(既定の挙動)。{@code spawnItem} で ItemEntity を作って速度を決めたあと、世界に足す直前。
     * Paper と同じ位置で、取り消し・アイテムの差し替え・速度の差し替えが効く。
     *
     * @return 世界に足してよいか
     */
    public static boolean dispenseItem(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.item.ItemEntity itemEntity) {
        final net.minecraft.core.BlockSource source = dispenseSource;
        final net.minecraft.world.item.ItemStack remaining = dispenseRemaining;
        dispenseSource = null;
        dispenseRemaining = null;

        if (source == null || !listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.craftbukkit.inventory.CraftItemStack craftItem = org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(itemEntity.getItem());
        final net.minecraft.world.phys.Vec3 motion = itemEntity.getDeltaMovement();
        final org.bukkit.event.block.BlockDispenseEvent event = new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(level, source.getPos()), craftItem.clone(), new org.bukkit.util.Vector(motion.x, motion.y, motion.z));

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

    /**
     * BlockPlaceEvent(スイレンの葉)。1.15.2 以下の vanilla は {@code WaterLilyBlockItem.use} の中で直に置く。置く前の控え。
     * 登録が無ければ null。
     */
    public static org.bukkit.block.BlockState lilyBefore(final Level level, final BlockPos pos) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel) || !ShifuEvents.blockPlaceListening()) {
            return null;
        }

        return org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
    }

    /**
     * スイレンの葉を置いたあと。取り消されたら控えに戻す(Paper と同じ)。
     *
     * <p>読んだ位置(Paper 1.15.2): Paper-Server の HEAD:src/main/java/net/minecraft/world/item/WaterLilyBlockItem.java(use)
     *
     * @return 続けてよいか
     */
    public static boolean lilyPlace(final Level level, final net.minecraft.world.entity.player.Player player,
                                    final net.minecraft.world.InteractionHand hand, final org.bukkit.block.BlockState before,
                                    final BlockPos clicked) {
        if (before == null
                || ShifuEvents.blockPlace((net.minecraft.server.level.ServerLevel) level, player, hand, before, clicked)) {
            return true;
        }

        before.update(true, false);
        return false;
    }

    // ------------------------------------------------------------ 門(1.16.1 以下の作り)

    /** 入口の発火で変えられた行き先。持ち主の changeDimension の中だけで読む。 */
    private static Entity oldPortalOwner;
    private static ServerLevel oldPortalWorld;
    private static double[] oldPortalExit;

    /** 入口の発火で変えられた世界(変えられていなければ渡されたもの)。 */
    public static net.minecraft.world.level.dimension.DimensionType portalWorld(final Entity entity, final net.minecraft.world.level.dimension.DimensionType destination) {
        return oldPortalOwner == entity && oldPortalWorld != null ? oldPortalWorld.getDimension().getType() : destination;
    }

    /** 入口の発火で変えられた位置(変えられていなければ渡されたもの)。 */
    public static double portalX(final Entity entity, final double x) {
        return oldPortalOwner == entity && oldPortalExit != null ? oldPortalExit[0] : x;
    }

    public static double portalY(final Entity entity, final double y) {
        return oldPortalOwner == entity && oldPortalExit != null ? oldPortalExit[1] : y;
    }

    public static double portalZ(final Entity entity, final double z) {
        return oldPortalOwner == entity && oldPortalExit != null ? oldPortalExit[2] : z;
    }

    /**
     * PlayerPortalEvent。{@code ServerPlayer.changeDimension} の入口。エンドからオーバーワールドへ戻る(クレジット)ときは出さない
     * (Paper と同じ)。出口は vanilla と同じ計算で出す(vanilla は計算する前に新しい世界の Respawn を送るので、入口で出す)。
     * 取り消されたら true を返し、呼ぶ側は null を返す。変えられた世界と位置は {@link #portalWorld}・{@link #portalX} などで差し替える。
     *
     * <p>効かないもの: 門を探す半径・作る半径・作るか(vanilla の門の探し方には渡せない)。
     *
     * <p>読んだ位置(Paper 1.15.2): Paper-Server の HEAD:src/main/java/net/minecraft/server/level/ServerPlayer.java(changeDimension)
     *
     * @return 取り消されたか
     */
    public static boolean playerPortal(final ServerPlayer player, final net.minecraft.world.level.dimension.DimensionType destination) {
        oldPortalOwner = null;
        oldPortalWorld = null;
        oldPortalExit = null;
        if (!listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.dimension.DimensionType from = player.dimension;
        if (from == net.minecraft.world.level.dimension.DimensionType.THE_END
                && destination == net.minecraft.world.level.dimension.DimensionType.OVERWORLD) {
            return false;
        }

        final ServerLevel to = player.getServer().getLevel(destination);
        final boolean toEnd = destination == net.minecraft.world.level.dimension.DimensionType.THE_END;
        final boolean end = toEnd || from == net.minecraft.world.level.dimension.DimensionType.THE_END;
        final org.bukkit.Location at = player.getBukkitEntity().getLocation();
        double x = at.getX();
        double y = at.getY();
        double z = at.getZ();
        float yaw = at.getYaw();
        float pitch = at.getPitch();
        if (from == net.minecraft.world.level.dimension.DimensionType.OVERWORLD && destination == net.minecraft.world.level.dimension.DimensionType.NETHER) {
            x /= 8.0;
            z /= 8.0;
        } else if (from == net.minecraft.world.level.dimension.DimensionType.NETHER && destination == net.minecraft.world.level.dimension.DimensionType.OVERWORLD) {
            x *= 8.0;
            z *= 8.0;
        } else if (from == net.minecraft.world.level.dimension.DimensionType.OVERWORLD && toEnd) {
            final BlockPos spawn = to.getDimensionSpecificSpawn();
            x = spawn.getX();
            y = spawn.getY();
            z = spawn.getZ();
            yaw = 90.0F;
            pitch = 0.0F;
        }

        final org.bukkit.Location enter = player.getBukkitEntity().getLocation();
        final org.bukkit.Location exit = new org.bukkit.Location(to.getWorld(), x, y, z, yaw, pitch);
        final org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause = end
                ? org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.END_PORTAL
                : org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.NETHER_PORTAL;
        final org.bukkit.event.player.PlayerPortalEvent event = new org.bukkit.event.player.PlayerPortalEvent(
                player.getBukkitEntity(), enter, exit.clone(), cause, 128, true, toEnd ? 0 : 16);
        event.callEvent();
        if (event.isCancelled() || event.getTo() == null || event.getTo().getWorld() == null) {
            return true;
        }

        ShifuEvents.teleportCause(player, cause);
        final org.bukkit.Location changed = event.getTo();
        oldPortalOwner = player;
        oldPortalWorld = ((org.bukkit.craftbukkit.CraftWorld) changed.getWorld()).getHandle();
        if (changed.getX() != x || changed.getY() != y || changed.getZ() != z) {
            oldPortalExit = new double[] {changed.getX(), changed.getY(), changed.getZ()};
        }

        return false;
    }

    /** 入口の発火で変えられた出口のブロックの位置(変えられていなければ渡されたもの)。 */
    public static BlockPos portalPos(final Entity entity, final BlockPos pos) {
        return oldPortalOwner == entity && oldPortalExit != null
                ? new BlockPos(oldPortalExit[0], oldPortalExit[1], oldPortalExit[2]) : pos;
    }

    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。出口の位置は vanilla と同じ計算で出す
     * (vanilla は先に乗り物から降ろすので、入口で出す)。取り消されたら true を返し、呼ぶ側は null を返す。
     * 変えられた世界と位置は {@link #portalWorld}・{@link #portalPos} で差し替える。
     *
     * <p>効かないもの: 門を探す半径。
     *
     * <p>読んだ位置(Paper 1.15.2): Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java(teleportTo)、
     * HEAD:src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java(callEntityPortalEvent)
     *
     * @return 取り消されたか
     */
    public static boolean entityPortal(final Entity entity, final net.minecraft.world.level.dimension.DimensionType destination) {
        oldPortalOwner = null;
        oldPortalWorld = null;
        oldPortalExit = null;
        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList()) || !(entity.level instanceof ServerLevel)) {
            return false;
        }

        final net.minecraft.world.level.dimension.DimensionType from = entity.dimension;
        final ServerLevel to = entity.getServer().getLevel(destination);
        final org.bukkit.Location at = entity.getBukkitEntity().getLocation();
        final BlockPos exitPos;
        boolean search = false;
        if (from == net.minecraft.world.level.dimension.DimensionType.THE_END && destination == net.minecraft.world.level.dimension.DimensionType.OVERWORLD) {
            exitPos = to.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, to.getSharedSpawnPos());
        } else if (destination == net.minecraft.world.level.dimension.DimensionType.THE_END) {
            exitPos = to.getDimensionSpecificSpawn();
        } else {
            double x = at.getX();
            double z = at.getZ();
            if (from == net.minecraft.world.level.dimension.DimensionType.OVERWORLD && destination == net.minecraft.world.level.dimension.DimensionType.NETHER) {
                x /= 8.0;
                z /= 8.0;
            } else if (from == net.minecraft.world.level.dimension.DimensionType.NETHER && destination == net.minecraft.world.level.dimension.DimensionType.OVERWORLD) {
                x *= 8.0;
                z *= 8.0;
            }

            x = net.minecraft.util.Mth.clamp(x, Math.min(-2.9999872E7, to.getWorldBorder().getMinX() + 16.0), Math.min(2.9999872E7, to.getWorldBorder().getMaxX() - 16.0));
            z = net.minecraft.util.Mth.clamp(z, Math.min(-2.9999872E7, to.getWorldBorder().getMinZ() + 16.0), Math.min(2.9999872E7, to.getWorldBorder().getMaxZ() - 16.0));
            exitPos = new BlockPos(x, at.getY(), z);
            search = true;
        }

        final org.bukkit.Location enter = entity.getBukkitEntity().getLocation();
        final org.bukkit.Location exit = new org.bukkit.Location(to.getWorld(), exitPos.getX(), exitPos.getY(), exitPos.getZ());
        final org.bukkit.event.entity.EntityPortalEvent event = new org.bukkit.event.entity.EntityPortalEvent(
                entity.getBukkitEntity(), enter, exit.clone(), search ? 128 : 0);
        event.callEvent();
        if (event.isCancelled() || event.getTo() == null || event.getTo().getWorld() == null || !entity.isAlive()) {
            return true;
        }

        final org.bukkit.Location changed = event.getTo();
        oldPortalOwner = entity;
        oldPortalWorld = ((org.bukkit.craftbukkit.CraftWorld) changed.getWorld()).getHandle();
        if (changed.getX() != exit.getX() || changed.getY() != exit.getY() || changed.getZ() != exit.getZ()) {
            oldPortalExit = new double[] {changed.getX(), changed.getY(), changed.getZ()};
        }

        return false;
    }

    /** 門を通った個体(エンドの足場の PortalCreateEvent に載せる)。 */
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
    public static java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> portalCapture(
            final net.minecraft.world.level.LevelAccessor level, final BlockPos from, final BlockPos to) {
        if (!listening(org.bukkit.event.world.PortalCreateEvent.getHandlerList())) {
            return null;
        }

        final java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> before = new java.util.LinkedHashMap<>();
        for (final BlockPos pos : BlockPos.betweenClosed(from, to)) {
            before.put(pos.immutable(), level.getBlockState(pos));
        }

        return before;
    }

    /**
     * PortalCreateEvent。vanilla が門(かエンドの足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
     * 取り消されたら全部、プラグインが並びから外したブロックはそれだけを前の状態に戻す(1.16.2 以上の枝と同じ)。
     * Paper は置く前に出し、取り消されたら置かない。
     *
     * <p>読んだ位置(Paper 1.15.2): Paper-Server の HEAD:src/main/java/net/minecraft/world/level/block/NetherPortalBlock.java(createPortal)、
     * HEAD:src/main/java/net/minecraft/server/level/ServerPlayer.java(changeDimension の足場)
     *
     * @return 取り消されなかったか(控えが無ければ true)
     */
    public static boolean portalCreated(final net.minecraft.world.level.LevelAccessor level,
                                        final java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> before,
                                        final org.bukkit.event.world.PortalCreateEvent.CreateReason reason, final Entity entity) {
        if (before == null || !(level instanceof ServerLevel)) {
            return true;
        }

        final java.util.List<org.bukkit.block.BlockState> changed = new java.util.ArrayList<>();
        for (final java.util.Map.Entry<BlockPos, net.minecraft.world.level.block.state.BlockState> one : before.entrySet()) {
            if (level.getBlockState(one.getKey()) != one.getValue()) {
                changed.add(org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, one.getKey()));
            }
        }

        if (changed.isEmpty()) {
            return true;
        }

        final org.bukkit.event.world.PortalCreateEvent event = new org.bukkit.event.world.PortalCreateEvent(
                changed, ((ServerLevel) level).getWorld(), entity == null ? null : entity.getBukkitEntity(), reason);
        event.callEvent();
        final java.util.Set<BlockPos> kept = new java.util.HashSet<>();
        if (!event.isCancelled()) {
            for (final org.bukkit.block.BlockState one : event.getBlocks()) {
                kept.add(new BlockPos(one.getX(), one.getY(), one.getZ()));
            }
        }

        for (final org.bukkit.block.BlockState one : changed) {
            final BlockPos pos = new BlockPos(one.getX(), one.getY(), one.getZ());
            if (!kept.contains(pos)) {
                level.setBlock(pos, before.get(pos), 2 /* UPDATE_CLIENTS */);
            }
        }

        return !event.isCancelled();
    }

    /** エンドの足場。門を通った個体({@link #portalEntity})を載せる。 */
    public static boolean portalCreatedByEntity(final net.minecraft.world.level.LevelAccessor level,
                                                final java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> before,
                                                final org.bukkit.event.world.PortalCreateEvent.CreateReason reason) {
        return portalCreated(level, before, reason, portalEntity);
    }
}
