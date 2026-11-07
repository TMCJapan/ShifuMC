// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import io.papermc.paper.adventure.PaperAdventure;
import net.kyori.adventure.text.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.entity.CraftVillager;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftLocation;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
import org.bukkit.event.entity.VillagerCareerChangeEvent;

/**
 * 動物・怪物・AI のイベント(entity-animal)。{@link ShifuEvents} と同じ作り。
 *
 * <p>すべて static。先頭で登録の有無を見て、無ければ何も作らずに「vanilla を続けてよい」を返す。
 * 返り値が boolean のものは「vanilla の処理を続けてよいか」。値の差し替えが要るものは
 * 差し替え後の値、または {@link #KEEP} / {@link #CANCEL} / {@link #ERASE} / {@link #REPLACE} の符号を返す。
 */
public final class AnimalEvents {

    private AnimalEvents() {
    }

    /** vanilla の行をそのまま走らせる。 */
    public static final int KEEP = 0;
    /** 取り消し。 */
    public static final int CANCEL = 1;
    /** 記憶を消す({@link #tempt})。 */
    public static final int ERASE = 2;
    /** 差し替える。差し替え後の値は別のメソッドで取り出す。 */
    public static final int REPLACE = 3;

    private static boolean listening(final org.bukkit.event.HandlerList handlers) {
        return ShifuEvents.listening(handlers);
    }

    // ------------------------------------------------------------ カメ


    // ------------------------------------------------------------ 座る


    // ------------------------------------------------------------ 飼われている動物



    // ------------------------------------------------------------ 村人




    // ------------------------------------------------------------ 繁殖・手懐け

    /** EntityBreedEvent に登録があるか。{@code VillagerMakeLove} が年齢の控えを取るかどうかに使う。 */
    public static boolean breedListening() {
        return listening(org.bukkit.event.entity.EntityBreedEvent.getHandlerList());
    }

    /**
     * EntityBreedEvent(村人)。{@code VillagerMakeLove.breed} で子を世界に置く直前。
     * Paper は親の年齢を書き換える前に発火するが、Shifu は書き換えたあとに発火して、
     * 取り消されたら呼ぶ側が控えに戻す。
     *
     * @return 子を置いてよいか
     */
    public static boolean villagerBreed(final Villager child, final Villager source, final Villager target) {
        if (!breedListening()) {
            return true;
        }

        return !CraftEventFactory.callEntityBreedEvent(child, source, target, null, null, 0).isCancelled();
    }

    /**
     * EntityBreedEvent(動物)。{@code Animal.spawnChildFromBreeding} と {@code Fox.FoxBreedGoal.breed}
     * で、統計・年齢・経験値の処理に入る直前。Paper と同じ位置。
     *
     * <p>効かないもの: {@code setExperience}(経験値は vanilla が自分で引く)。{@code getBredWith()} は null。
     * 登録があると、この動物の乱数を 1 回余分に引く(イベントに載せる経験値の値)。
     *
     * @return 続けてよいか。取り消しの後始末(resetLove)は呼ぶ側
     */
    public static boolean breed(final Animal animal, final Animal partner, final AgeableMob offspring) {
        if (!breedListening()) {
            return true;
        }

        ServerPlayer breeder = animal.getLoveCause();

        if (breeder == null) {
            breeder = partner.getLoveCause();
        }

        return !CraftEventFactory.callEntityBreedEvent(offspring, animal, partner, breeder, null,
                animal.getRandom().nextInt(7) + 1).isCancelled();
    }

    /**
     * EntityFertilizeEggEvent。{@code Frog.spawnChildFromBreeding} と {@code Turtle.TurtleBreedGoal.breed}
     * の先頭。取り消されたら両親の love を戻す(CraftEventFactory がやる)。
     *
     * <p>効かないもの: {@code setExperience}。登録があると、この動物の乱数を 1 回余分に引く。
     *
     * @return 続けてよいか
     */
    public static boolean fertilizeEgg(final Animal breeding, final Animal partner) {
        if (!listening(io.papermc.paper.event.entity.EntityFertilizeEggEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityFertilizeEggEvent(breeding, partner).isCancelled();
    }

    /**
     * EntityEnterLoveModeEvent。{@code Animal.setInLove} の先頭。
     *
     * @return love の tick 数。取り消されたら -1
     */
    public static int enterLove(final Animal animal, final Player player) {
        if (!listening(org.bukkit.event.entity.EntityEnterLoveModeEvent.getHandlerList())) {
            return 600;
        }

        final org.bukkit.event.entity.EntityEnterLoveModeEvent event = CraftEventFactory.callEntityEnterLoveModeEvent(player, animal, 600);

        return event.isCancelled() ? -1 : event.getTicksInLove();
    }

    /**
     * EntityTameEvent。手懐けの乱数が当たった直後(Cat / Wolf / Parrot / Ocelot / AbstractNautilus /
     * RunAroundLikeCrazyGoal)。取り消されたら呼ぶ側が「外れたとき」と同じ処理をする。
     *
     * @return 手懐けてよいか
     */
    public static boolean tame(final Mob mob, final Player player) {
        if (!listening(org.bukkit.event.entity.EntityTameEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityTameEvent(mob, player).isCancelled();
    }

    // ------------------------------------------------------------ 誘い

    private static Player temptTarget;

    /**
     * EntityTargetLivingEntityEvent(TEMPT)。{@code TemptingSensor.doTick} で誘う相手を記憶する直前。
     *
     * @return {@link #KEEP}(vanilla のまま)/ {@link #CANCEL}(記憶を触らない)/
     *         {@link #ERASE}(相手がプレイヤー以外に差し替えられた。記憶を消す)/
     *         {@link #REPLACE}(別のプレイヤー。{@link #temptTarget()} で取り出す)
     */
    public static int tempt(final PathfinderMob body, final Player player) {
        if (!listening(org.bukkit.event.entity.EntityTargetLivingEntityEvent.getHandlerList())) {
            return KEEP;
        }

        final org.bukkit.event.entity.EntityTargetLivingEntityEvent event = CraftEventFactory.callEntityTargetLivingEvent(
                body, player, EntityTargetEvent.TargetReason.TEMPT);

        if (event.isCancelled()) {
            return CANCEL;
        }

        if (!(event.getTarget() instanceof org.bukkit.craftbukkit.entity.CraftHumanEntity human)) {
            return ERASE;
        }

        if (human.getHandle() == player) {
            return KEEP;
        }

        temptTarget = human.getHandle();

        return REPLACE;
    }

    /** {@link #tempt} が {@link #REPLACE} を返したときの相手。 */
    public static Player temptTarget() {
        final Player target = temptTarget;
        temptTarget = null;

        return target;
    }

    // ------------------------------------------------------------ 刈る・拾う・落とす

    /**
     * PlayerShearEntityEvent。{@code mobInteract} で {@code shear} を呼ぶ直前
     * (Sheep / MushroomCow / SnowGolem / Bogged)。
     *
     * <p>効かないもの: {@code getDrops()} の中身と差し替え。落とし物は vanilla の {@code shear} が
     * ルートテーブルから自分で引くので、空のリストを載せる。
     *
     * @return 刈ってよいか
     */
    public static boolean shear(final Player player, final Entity sheared, final ItemStack shears, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerShearEntityEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.handlePlayerShearEntityEvent(player, sheared, shears, hand, new ArrayList<>()).isCancelled();
    }

    /** EntityPickupItemEvent に登録が無いか。{@code Fox.pickUpItem} が拾う物を読み直すかどうかに使う。 */
    public static boolean silentPickup() {
        return !listening(org.bukkit.event.entity.EntityPickupItemEvent.getHandlerList());
    }

    /**
     * EntityPickupItemEvent。{@code Fox.pickUpItem} / {@code Panda.pickUpItem} で拾えると判定した直後。
     *
     * <p>効かないもの: 拾えないときに発火して {@code setCancelled(false)} で拾わせること
     * (Paper はそうしているが、vanilla の判定は通せない)。
     *
     * @return 拾ってよいか
     */
    public static boolean pickupItem(final Mob mob, final ItemEntity item, final int remaining) {
        if (silentPickup()) {
            return true;
        }

        return !CraftEventFactory.callEntityPickupItemEvent(mob, item, remaining, false).isCancelled();
    }


    // ------------------------------------------------------------ 個別の動物






    /**
     * StriderTemperatureChangeEvent。{@code Strider.tick} で震えの状態が変わるときだけ発火する
     * (変わらないときは呼ぶ側が短絡させる)。
     *
     * @return 書き換えてよいか
     */
    public static boolean striderTemperature(final Strider strider, final boolean shivering) {
        if (!listening(org.bukkit.event.entity.StriderTemperatureChangeEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callStriderTemperatureChangeEvent(strider, shivering);
    }


    /** PigZombieAngerEvent に登録が無いか。 */
    public static boolean silentPigZombieAnger() {
        return !listening(org.bukkit.event.entity.PigZombieAngerEvent.getHandlerList());
    }


    /** PiglinBarterEvent に登録が無いか。 */
    public static boolean silentBarter() {
        return !listening(org.bukkit.event.entity.PiglinBarterEvent.getHandlerList());
    }

    /**
     * PiglinBarterEvent。{@code PiglinAi.stopHoldingOffHandItem} で見返りを投げる直前。
     * 見返りは呼ぶ側が vanilla と同じ式で 1 回だけ引いて渡す。
     *
     * @return 投げる物。取り消されたら null
     */
    public static List<ItemStack> piglinBarter(final Piglin piglin, final List<ItemStack> outcome, final ItemStack input) {
        final org.bukkit.event.entity.PiglinBarterEvent event = CraftEventFactory.callPiglinBarterEvent(piglin, outcome, input);

        if (event.isCancelled()) {
            return null;
        }

        final List<ItemStack> result = new ArrayList<>(event.getOutcome().size());

        for (final org.bukkit.inventory.ItemStack item : event.getOutcome()) {
            result.add(CraftItemStack.asNMSCopy(item));
        }

        return result;
    }

    // ------------------------------------------------------------ スライム


    private static Slime splitting;
    private static List<LivingEntity> splitCubes;

    /** 分裂の前。分裂で出来る個体を {@link #splitCube} で集め始める。 */
    public static void splitBegin(final Slime cube) {
        if (!listening(org.bukkit.event.entity.EntityTransformEvent.getHandlerList())) {
            return;
        }

        splitting = cube;
        splitCubes = new ArrayList<>();
    }

    /** {@code setUpSplitCube} の末尾。convertTo が世界に置く前に呼ばれる。 */
    public static void splitCube(final Slime cube, final Slime piece) {
        if (splitting == cube) {
            splitCubes.add(piece);
        }
    }

    /**
     * EntityTransformEvent(SPLIT)。分裂の直後。Paper は世界に置く前に発火するが、Shifu の
     * {@code convertTo} は中で置くので、置いたあとに発火して、取り消されたら全部消す。
     * 同じ tick の中なので、クライアントには出現と消滅が一緒に届く。
     */
    public static void splitEnd(final Slime cube) {
        if (splitting != cube) {
            return;
        }

        final List<LivingEntity> pieces = splitCubes;
        splitting = null;
        splitCubes = null;

        if (pieces.isEmpty()) {
            return;
        }

        if (CraftEventFactory.callEntityTransformEvent(cube, pieces, org.bukkit.event.entity.EntityTransformEvent.TransformReason.SPLIT).isCancelled()) {
            for (final LivingEntity piece : pieces) {
                piece.discard();
            }
        }
    }

    /** SlimeTargetLivingEntityEvent に登録があるか。Goal の判定を 2 度評価しないための短絡に使う。 */
    public static boolean slimeTargetListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeTargetLivingEntityEvent.getHandlerList());
    }


    /** SlimeSwimEvent に登録があるか。 */
    public static boolean slimeSwimListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeSwimEvent.getHandlerList());
    }


    /** SlimeWanderEvent に登録があるか。 */
    public static boolean slimeWanderListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeWanderEvent.getHandlerList());
    }


    /**
     * SlimeSplitEvent。{@code Slime.remove} で分裂する直前。
     *
     * @return 分裂する数。取り消されたら 0(分裂しない)
     */
    public static int slimeSplit(final net.minecraft.world.entity.monster.Slime slime, final int count) {
        if (!listening(org.bukkit.event.entity.SlimeSplitEvent.getHandlerList())) {
            return count;
        }

        final org.bukkit.event.entity.SlimeSplitEvent event = new org.bukkit.event.entity.SlimeSplitEvent(
                (org.bukkit.entity.Slime) slime.getBukkitEntity(), count);

        return event.callEvent() && event.getCount() > 0 ? event.getCount() : 0;
    }

    /**
     * VillagerReplenishTradeEvent。取引の使用回数を戻す直前(取引ごと)。
     *
     * @return 戻してよいか
     */
    public static boolean replenishTrade(final net.minecraft.world.entity.npc.Villager villager,
                                         final net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!listening(org.bukkit.event.entity.VillagerReplenishTradeEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.VillagerReplenishTradeEvent(
                (org.bukkit.entity.Villager) villager.getBukkitEntity(), offer.asBukkit()).callEvent();
    }

    /**
     * EntityToggleSitEvent。座り(立ち)を書き換える先頭。Paper と同じ位置。
     *
     * @return 書き換えてよいか
     */
    public static boolean toggleSit(final net.minecraft.world.entity.Entity entity, final boolean sitting) {
        if (sitLoading || !listening(io.papermc.paper.event.entity.EntityToggleSitEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityToggleSitEvent(entity.getBukkitEntity(), sitting).callEvent();
    }

    /** 保存から座り状態を読み戻している間。{@link #toggleSit} は発火しない。 */
    private static boolean sitLoading;

    /**
     * {@code TamableAnimal} / {@code Fox} の {@code readAdditionalSaveData} が座り状態を読み戻す行の前後で呼ぶ。
     * Paper はそこで発火の引数に false を渡すので、読み込みでは EntityToggleSitEvent が出ない。
     *
     * <p>読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/entity/TamableAnimal.java:71、animal/Fox.java:435
     */
    public static void sitFromSave(final boolean loading) {
        sitLoading = loading;
    }

    /**
     * PigZapEvent。{@code Pig.thunderHit} で変換に入る直前。
     *
     * <p>イベントに載せる ZombifiedPiglin は vanilla が作ったものをそのまま渡す。
     *
     * @return 変換してよいか
     */
    public static boolean pigZap(final net.minecraft.world.entity.animal.Pig pig,
                                 final net.minecraft.world.entity.LightningBolt bolt,
                                 final net.minecraft.world.entity.monster.ZombifiedPiglin piglin) {
        if (!listening(org.bukkit.event.entity.PigZapEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callPigZapEvent(pig, bolt, piglin).isCancelled();
    }


    /**
     * CreeperIgniteEvent。{@code Creeper.ignite} の先頭。すでに点火していれば発火しない。
     *
     * @return 点火状態を true にしてよいか
     */
    public static boolean creeperIgnite(final net.minecraft.world.entity.monster.Creeper creeper) {
        if (!listening(com.destroystokyo.paper.event.entity.CreeperIgniteEvent.getHandlerList())
                || creeper.isIgnited()) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.CreeperIgniteEvent event =
                new com.destroystokyo.paper.event.entity.CreeperIgniteEvent(
                        (org.bukkit.entity.Creeper) creeper.getBukkitEntity(), true);

        return event.callEvent() && event.isIgnited();
    }

    /**
     * EntityEnterBlockEvent。ハチが巣に入る直前。
     *
     * @return 入ってよいか
     */
    public static boolean enterHive(final net.minecraft.world.level.block.entity.BlockEntity hive,
                                    final net.minecraft.world.entity.Entity bee) {
        if (hive.getLevel() == null
                || !listening(org.bukkit.event.entity.EntityEnterBlockEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityEnterBlockEvent(
                bee.getBukkitEntity(),
                org.bukkit.craftbukkit.block.CraftBlock.at(hive.getLevel(), hive.getBlockPos())).callEvent();
    }


    /** EntityDyeEvent。首輪の色を変える直前。 */
    public static boolean dye(final net.minecraft.world.entity.Entity entity,
                              final net.minecraft.world.item.DyeColor color,
                              final net.minecraft.world.entity.player.Player player) {
        if (!listening(io.papermc.paper.event.entity.EntityDyeEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityDyeEvent(entity.getBukkitEntity(),
                org.bukkit.DyeColor.getByWoolData((byte) color.getId()),
                player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null).callEvent();
    }

    /** SheepRegrowWoolEvent。草を食べて羊毛が戻る直前。 */
    public static boolean sheepRegrowWool(final net.minecraft.world.entity.animal.Sheep sheep) {
        if (!listening(org.bukkit.event.entity.SheepRegrowWoolEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.SheepRegrowWoolEvent(
                (org.bukkit.entity.Sheep) sheep.getBukkitEntity()).callEvent();
    }

    /** EndermanEscapeEvent。エンダーマンが逃げる(テレポートする)直前。 */
    public static boolean endermanEscape(final net.minecraft.world.entity.monster.EnderMan enderman,
                                         final com.destroystokyo.paper.event.entity.EndermanEscapeEvent.Reason reason) {
        if (!listening(com.destroystokyo.paper.event.entity.EndermanEscapeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EndermanEscapeEvent(
                (org.bukkit.craftbukkit.entity.CraftEnderman) enderman.getBukkitEntity(), reason).callEvent();
    }

    /** {@code isLookingAtMe} の中で EndermanAttackPlayerEvent を出している最中か。 */
    private static boolean endermanAttacking;

    /**
     * EndermanAttackPlayerEvent の入口。{@code isLookingAtMe} の頭で、登録があるときだけ呼ぶ。
     * 出している最中(vanilla の本体の答えを取りに、同じメソッドをもう 1 度呼んだところ)なら false。
     */
    public static boolean endermanAttackEnter() {
        if (endermanAttacking) {
            return false;
        }

        endermanAttacking = true;

        return true;
    }

    /**
     * EndermanAttackPlayerEvent。vanilla の本体の答え({@code stared})を取り消しの初期値にして出し、
     * プラグインの答えを返す。Paper と同じ形。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/world/entity/monster/EnderMan.java:235(isLookingAtMe)
     */
    public static boolean endermanAttack(final net.minecraft.world.entity.monster.EnderMan enderman,
                                         final net.minecraft.world.entity.player.Player player, final boolean stared) {
        endermanAttacking = false;

        final com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent event =
                new com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent(
                        (org.bukkit.entity.Enderman) enderman.getBukkitEntity(),
                        (org.bukkit.entity.Player) player.getBukkitEntity());
        event.setCancelled(!stared);

        return event.callEvent();
    }

    /**
     * PufferFishStateChangeEvent。膨らむ・しぼむ直前。
     *
     * <p>Paper は取り消されたときに数え上げ({@code inflateCounter} /
     * {@code deflateTimer})も止める。vanilla の行を変えずには入らないので、
     * <b>止めているのは状態の変化だけ。</b>
     */
    public static boolean pufferState(final net.minecraft.world.entity.animal.Pufferfish fish, final int state) {
        if (!listening(io.papermc.paper.event.entity.PufferFishStateChangeEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.PufferFishStateChangeEvent(
                (org.bukkit.entity.PufferFish) fish.getBukkitEntity(), state).callEvent();
    }

    /**
     * SlimeChangeDirectionEvent。向きを決め直した直後。
     *
     * @return 使う向き。取り消されたら null
     */
    public static Float slimeChangeDirection(final net.minecraft.world.entity.monster.Slime slime,
                                             final float yaw) {
        if (!listening(com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent.getHandlerList())) {
            return yaw;
        }

        final com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent event =
                new com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent(
                        (org.bukkit.entity.Slime) slime.getBukkitEntity(), yaw);

        return event.callEvent() ? event.getNewYaw() : null;
    }

    /** ShulkerDuplicateEvent。弾を受けて増えるとき、世界に置く直前。 */
    public static boolean shulkerDuplicate(final net.minecraft.world.entity.monster.Shulker child,
                                           final net.minecraft.world.entity.monster.Shulker parent) {
        if (!listening(io.papermc.paper.event.entity.ShulkerDuplicateEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.ShulkerDuplicateEvent(
                (org.bukkit.entity.Shulker) child.getBukkitEntity(),
                (org.bukkit.entity.Shulker) parent.getBukkitEntity()).callEvent();
    }


    /** TurtleGoHomeEvent。canUse() の式の末尾から。 */
    public static boolean turtleGoHome(final net.minecraft.world.entity.animal.Turtle turtle) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleGoHomeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleGoHomeEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity()).callEvent();
    }

    /** WitchThrowPotionEvent に登録があるか。投げる薬を作る前に見る。 */
    public static boolean witchThrowListening() {
        return listening(com.destroystokyo.paper.event.entity.WitchThrowPotionEvent.getHandlerList());
    }

    /**
     * WitchThrowPotionEvent。投げる薬が決まった直後。
     *
     * @return 投げる薬。取り消されたら null
     */
    public static net.minecraft.world.item.ItemStack witchThrowPotion(
            final net.minecraft.world.entity.monster.Witch witch,
            final net.minecraft.world.entity.LivingEntity target,
            final net.minecraft.world.item.ItemStack potion) {
        final com.destroystokyo.paper.event.entity.WitchThrowPotionEvent event =
                new com.destroystokyo.paper.event.entity.WitchThrowPotionEvent(
                        (org.bukkit.entity.Witch) witch.getBukkitEntity(),
                        (org.bukkit.entity.LivingEntity) target.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(potion));

        if (!event.callEvent()) {
            return null;
        }

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getPotion());
    }

    /** PigZombieAngerEvent に登録があるか。怒りの長さを引く前に見る。 */
    public static boolean pigZombieAngerListening() {
        return listening(org.bukkit.event.entity.PigZombieAngerEvent.getHandlerList());
    }

    /**
     * PigZombieAngerEvent。怒りの長さが決まった直後。
     *
     * @return 怒りの長さ。取り消されたら null
     */
    public static Integer pigZombieAnger(final net.minecraft.world.entity.monster.ZombifiedPiglin piglin,
                                         final int anger) {
        final net.minecraft.world.entity.Entity target =
                ((net.minecraft.server.level.ServerLevel) piglin.level()).getEntity(piglin.getPersistentAngerTarget());
        final org.bukkit.event.entity.PigZombieAngerEvent event = new org.bukkit.event.entity.PigZombieAngerEvent(
                (org.bukkit.entity.PigZombie) piglin.getBukkitEntity(),
                target == null ? null : target.getBukkitEntity(), anger);

        return event.callEvent() ? event.getNewAnger() : null;
    }

    /** SkeletonHorseTrapEvent。罠の馬が雷を呼ぶ直前。 */
    public static boolean skeletonHorseTrap(final net.minecraft.world.entity.animal.horse.SkeletonHorse horse) {
        if (!listening(com.destroystokyo.paper.event.entity.SkeletonHorseTrapEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.SkeletonHorseTrapEvent(
                (org.bukkit.entity.SkeletonHorse) horse.getBukkitEntity()).callEvent();
    }


    /** TurtleStartDiggingEvent。穴を掘り始めた直後。取り消されたら掘るのをやめる。 */
    public static boolean turtleStartDigging(final net.minecraft.world.entity.animal.Turtle turtle,
                                             final net.minecraft.core.BlockPos pos) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity(),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, turtle.level())).callEvent();
    }

    /**
     * TurtleLayEggEvent と EntityChangeBlockEvent。卵を産む直前。数は Paper と同じく亀の乱数で先に引く(どちらかの登録が
     * あるときだけ)。TurtleLayEggEvent が通ったら、その数の卵への EntityChangeBlockEvent を出す。
     *
     * <p>読んだ位置(Paper 1.21.1): Turtle.java の TurtleLayEggEvent と callEntityChangeBlockEvent(this.turtle, …)
     *
     * @return 置く数。取り消されたら 0。どちらの登録も無ければ -1(vanilla の数のまま)
     */
    public static int turtleLayEgg(final net.minecraft.world.entity.animal.Turtle turtle,
                                   final net.minecraft.core.BlockPos pos) {
        final boolean lay = listening(com.destroystokyo.paper.event.entity.TurtleLayEggEvent.getHandlerList());

        if (!lay && !BlockEvents.listeningEntityChangeBlock()) {
            return -1;
        }

        int count = turtle.getRandom().nextInt(4) + 1;

        if (lay) {
            final com.destroystokyo.paper.event.entity.TurtleLayEggEvent event =
                    new com.destroystokyo.paper.event.entity.TurtleLayEggEvent(
                            (org.bukkit.entity.Turtle) turtle.getBukkitEntity(),
                            org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, turtle.level()),
                            count);

            if (!event.callEvent() || event.getEggCount() < 1) {
                return 0;
            }

            count = Math.min(event.getEggCount(), 4);
        }

        return BlockEvents.entityChangeBlock(turtle, pos, net.minecraft.world.level.block.Blocks.TURTLE_EGG.defaultBlockState()
                .setValue(net.minecraft.world.level.block.TurtleEggBlock.EGGS, count)) ? count : 0;
    }

    /**
     * VillagerAcquireTradeEvent。取引を 1 つ覚える直前。
     *
     * <p>Paper はプラグインが差し替えた取引を使う。vanilla の add の引数は
     * 変えられないので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean villagerAcquireTrade(final net.minecraft.world.entity.npc.AbstractVillager villager,
                                               final net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!listening(org.bukkit.event.entity.VillagerAcquireTradeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.VillagerAcquireTradeEvent event =
                new org.bukkit.event.entity.VillagerAcquireTradeEvent(
                        (org.bukkit.entity.AbstractVillager) villager.getBukkitEntity(), offer.asBukkit());

        // 世界生成の途中では出さない(Paper と同じ)
        if (!villager.valid) {
            return true;
        }

        return event.callEvent();
    }


    /** EntitySpellCastEvent。呪文を唱える直前。 */
    public static boolean spellCast(final net.minecraft.world.entity.monster.SpellcasterIllager caster,
                                    final net.minecraft.world.entity.monster.SpellcasterIllager.IllagerSpell spell) {
        if (!listening(org.bukkit.event.entity.EntitySpellCastEvent.getHandlerList())) {
            return true;
        }

        return org.bukkit.craftbukkit.event.CraftEventFactory.handleEntitySpellCastEvent(caster, spell);
    }

    /** WardenAngerChangeEvent に登録があるか。今の怒りを引く前に見る。 */
    public static boolean wardenAngerListening() {
        return listening(io.papermc.paper.event.entity.WardenAngerChangeEvent.getHandlerList());
    }

    /**
     * WardenAngerChangeEvent。怒りが増える直前。
     *
     * @return 新しい怒りの合計。取り消されたら null
     */
    public static Integer wardenAngerChange(final net.minecraft.world.entity.monster.warden.Warden warden,
                                            final net.minecraft.world.entity.Entity target,
                                            final int oldAnger, final int newAnger) {
        final io.papermc.paper.event.entity.WardenAngerChangeEvent event =
                new io.papermc.paper.event.entity.WardenAngerChangeEvent(
                        (org.bukkit.entity.Warden) warden.getBukkitEntity(),
                        target == null ? null : target.getBukkitEntity(), oldAnger, newAnger);

        return event.callEvent() ? event.getNewAnger() : null;
    }

    /** TameableDeathMessageEvent に登録があるか。 */
    public static boolean tameableDeathListening() {
        return listening(io.papermc.paper.event.entity.TameableDeathMessageEvent.getHandlerList());
    }

    /**
     * TameableDeathMessageEvent。飼い主に死んだことを伝える直前。
     *
     * @return 伝える文。取り消されたら null
     */
    public static net.minecraft.network.chat.Component tameableDeathMessage(
            final net.minecraft.world.entity.TamableAnimal animal,
            final net.minecraft.network.chat.Component message) {
        final io.papermc.paper.event.entity.TameableDeathMessageEvent event =
                new io.papermc.paper.event.entity.TameableDeathMessageEvent(
                        (org.bukkit.entity.Tameable) animal.getBukkitEntity(),
                        io.papermc.paper.adventure.PaperAdventure.asAdventure(message));

        return event.callEvent()
                ? io.papermc.paper.adventure.PaperAdventure.asVanilla(event.deathMessage()) : null;
    }

    /** VillagerCareerChangeEvent。職に就く・失う直前。 */
    public static boolean villagerCareerChange(final net.minecraft.world.entity.npc.Villager villager,
                                               final net.minecraft.world.entity.npc.VillagerProfession profession,
                                               final org.bukkit.event.entity.VillagerCareerChangeEvent.ChangeReason reason) {
        if (!listening(org.bukkit.event.entity.VillagerCareerChangeEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callVillagerCareerChangeEvent(villager,
                org.bukkit.craftbukkit.entity.CraftVillager.CraftProfession.minecraftToBukkit(profession),
                reason).isCancelled();
    }

    /**
     * RaidTriggerEvent に登録があるか。{@code Raids.createOrExtendRaid} が、この呼び出しで
     * 襲撃を登録したかどうかを控えるのに使う。
     */
    public static boolean raidTriggerListening() {
        return listening(org.bukkit.event.raid.RaidTriggerEvent.getHandlerList());
    }

    /**
     * この呼び出しで vanilla が襲撃を登録したか。{@link #raidNew} が控え、{@link #takeRaidNew} が読む。
     * 呼ぶ側の局所変数に置くと、公式の {@code createOrExtendRaid} にもある boolean の局所変数が増え、
     * MixinExtras の {@code @Local boolean} の候補が 2 つになる。
     */
    private static boolean raidNew;

    public static void raidNew(final boolean created) {
        raidNew = created;
    }

    /** 控えた「この呼び出しで登録した」を返して消す。登録が無ければ控えていないので false。 */
    public static boolean takeRaidNew() {
        final boolean created = raidNew;
        raidNew = false;

        return created;
    }

    /**
     * RaidTriggerEvent。{@code Raids.createOrExtendRaid} で不吉な予感を吸わせる直前。
     *
     * <p>Paper は襲撃の登録をイベントのあとに回している。Shifu は vanilla が先に登録するので、
     * 取り消されたら呼ぶ側が登録を外す。
     *
     * @return 続けてよいか
     */
    public static boolean raidTrigger(final ServerLevel level, final Raid raid, final ServerPlayer player) {
        if (!raidTriggerListening()) {
            return true;
        }

        if (CraftEventFactory.callRaidTriggerEvent(raid, player)) {
            raidNew = false;

            return true;
        }

        return false;
    }

    // ------------------------------------------------------------ スライムの AI

    /**
     * SlimeTargetLivingEntityEvent。{@code SlimeAttackGoal.canUse / canContinueToUse} で、
     * vanilla が true を返す条件が揃っているときだけ発火する。
     *
     * @return 狙ってよいか
     */
    public static boolean slimeTarget(final Slime cube, final LivingEntity target) {
        return new com.destroystokyo.paper.event.entity.SlimeTargetLivingEntityEvent(
                (org.bukkit.entity.Slime) cube.getBukkitEntity(), (org.bukkit.entity.LivingEntity) target.getBukkitEntity()).callEvent();
    }

    /** SlimeSwimEvent。{@code SlimeFloatGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeSwim(final Slime cube) {
        return new com.destroystokyo.paper.event.entity.SlimeSwimEvent((org.bukkit.entity.Slime) cube.getBukkitEntity()).callEvent();
    }

    /** SlimeWanderEvent。{@code SlimeKeepOnJumpingGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeWander(final Slime cube) {
        return new com.destroystokyo.paper.event.entity.SlimeWanderEvent((org.bukkit.entity.Slime) cube.getBukkitEntity()).callEvent();
    }

    /**
     * VillagerCareerChangeEvent。{@code AssignProfessionFromJobSite}(EMPLOYED)と
     * {@code ResetProfession}(LOSING_JOB)で職業を書き換える直前。
     *
     * @return 書き込む職業。取り消されたら null
     */
    public static VillagerProfession careerChange(final Villager villager, final VillagerProfession profession,
                                                 final VillagerCareerChangeEvent.ChangeReason reason) {
        if (!listening(VillagerCareerChangeEvent.getHandlerList())) {
            return profession;
        }

        final VillagerCareerChangeEvent event = CraftEventFactory.callVillagerCareerChangeEvent(
                villager, CraftVillager.CraftProfession.minecraftToBukkit(profession), reason);

        if (event.isCancelled()) {
            return null;
        }

        return CraftVillager.CraftProfession.bukkitToMinecraft(event.getProfession());
    }

    /**
     * ElderGuardianAppearanceEvent。{@code ElderGuardian.customServerAiStep} で採掘速度低下を
     * かけたあと、ジャンプスケアの packet を送る前。プレイヤーごとに発火する。
     *
     * <p>Paper は効果をかける前に発火して、取り消されたプレイヤーには効果もかけない。Shifu は
     * vanilla がかけたあとに発火し、取り消されたプレイヤーからは効果を外して packet も送らない。
     * そのプレイヤーが元から採掘速度低下(残り 1200 tick 未満)を持っていた場合、それも消える。
     */
    public static void elderGuardianAppearance(final ElderGuardian guardian, final List<ServerPlayer> affected) {
        if (!listening(io.papermc.paper.event.entity.ElderGuardianAppearanceEvent.getHandlerList())) {
            return;
        }

        for (final Iterator<ServerPlayer> it = affected.iterator(); it.hasNext();) {
            final ServerPlayer player = it.next();
            final io.papermc.paper.event.entity.ElderGuardianAppearanceEvent event = new io.papermc.paper.event.entity.ElderGuardianAppearanceEvent(
                    (org.bukkit.entity.ElderGuardian) guardian.getBukkitEntity(), player.getBukkitEntity());

            if (!event.callEvent()) {
                player.removeEffect(MobEffects.DIG_SLOWDOWN);
                it.remove();
            }
        }
    }

    /**
     * EntityTeleportEvent。{@code TamableAnimal.maybeTeleportTo} で飼い主のそばへ飛ぶ直前。
     *
     * @return null なら取り消し(vanilla は false を返す)。TRUE なら vanilla の moveTo へ。
     *         FALSE なら差し替え先へ飛ばし済み(vanilla の moveTo は飛ばす)
     */
    public static Boolean teleport(final Entity entity, final double x, final double y, final double z) {
        if (!listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return Boolean.TRUE;
        }

        final org.bukkit.event.entity.EntityTeleportEvent event = CraftEventFactory.callEntityTeleportEvent(entity, x, y, z);

        if (event.isCancelled() || event.getTo() == null) {
            return null;
        }

        final org.bukkit.Location to = event.getTo();

        if (to.getX() == x && to.getY() == y && to.getZ() == z
                && to.getYaw() == entity.getYRot() && to.getPitch() == entity.getXRot()) {
            return Boolean.TRUE;
        }

        entity.moveTo(to.getX(), to.getY(), to.getZ(), to.getYaw(), to.getPitch());

        return Boolean.FALSE;
    }
}
