// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

// @1.16.5..
import io.papermc.paper.adventure.PaperAdventure;
import net.kyori.adventure.text.Component;
// @end
import net.minecraft.core.BlockPos;
// @1.18.2..1.21.1,1.21.5..
import net.minecraft.core.Holder;
// @end
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
// @1.17..
import net.minecraft.world.entity.AgeableMob;
// @..1.16.5
import net.minecraft.world.entity.AgableMob;
// @end
import net.minecraft.world.entity.Entity;
// @1.21.3..
import net.minecraft.world.entity.EntitySpawnReason;
// @26.2..
import net.minecraft.world.entity.EntityTypes;
// @..1.21.1
import net.minecraft.world.entity.MobSpawnType;
// @..26.1.2
import net.minecraft.world.entity.EntityType;
// @1.16.1..
import net.minecraft.world.entity.LightningBolt;
// @..1.15.2
import net.minecraft.world.entity.global.LightningBolt;
// @end
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
// @1.21.11..
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.turtle.Turtle;
// @..1.21.10
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Turtle;
// @end
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Shulker;
// @1.16.1..
import net.minecraft.world.entity.monster.Strider;
// @26.2..
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.cubemob.SulfurCube;
// @..1.21.11
import net.minecraft.world.entity.monster.Slime;
// @1.16.1..
import net.minecraft.world.entity.monster.piglin.Piglin;
// @1.21.11..
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
// @26.1.1..26.1.2
import net.minecraft.world.entity.monster.Slime;
// @1.16.1..1.21.10
import net.minecraft.world.entity.monster.ZombifiedPiglin;
// @..1.21.10
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
// @end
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
// @1.19.4..
import org.bukkit.craftbukkit.util.CraftLocation;
// @end
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
// @1.14.1..
import org.bukkit.event.entity.VillagerCareerChangeEvent;
// @end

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

// AnimalEvents.turtleGoHome @1.21.3..1.21.10
    /**
     * TurtleGoHomeEvent。TurtleGoHomeGoal.canUse() の判定が全て通ったあと。
     *
     * <p>vanilla の判定は {@code getRandom().nextInt()} を消費するので、発火を前に出すと
     * 乱数の消費が変わる。式の末尾に置いて、通ったときだけ出す(Paper と同じ位置)。
     *
     * @return 巣へ帰ってよいか
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/world/entity/animal/turtle/Turtle.java.patch
     */
    public static boolean turtleGoHome(final Turtle turtle) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleGoHomeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleGoHomeEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity()).callEvent();
    }

// AnimalEvents.turtleGoHome @1.21.11..
    /**
     * TurtleGoHomeEvent。TurtleGoHomeGoal.canUse() の判定が全て通ったあと。
     *
     * <p>vanilla の判定は {@code getRandom().nextInt()} を消費するので、発火を前に出すと
     * 乱数の消費が変わる。式の末尾に置いて、通ったときだけ出す(Paper と同じ位置)。
     *
     * @return 巣へ帰ってよいか
     *
     */
    public static boolean turtleGoHome(final Turtle turtle) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleGoHomeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleGoHomeEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity()).callEvent();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 座る

// AnimalEvents.toggleSit @1.21.3..
    /**
     * EntityToggleSitEvent。{@code TamableAnimal.setInSittingPose}、{@code Fox.setSitting}、
     * {@code Panda.sit}、{@code Camel.sitDown / standUp / standUpInstantly} の先頭。Paper と同じ位置。
     *
     * @return 座り(立ち)状態を書き換えてよいか
     */
    public static boolean toggleSit(final Entity entity, final boolean sitting) {
        if (sitLoading || !listening(io.papermc.paper.event.entity.EntityToggleSitEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityToggleSitEvent(entity.getBukkitEntity(), sitting).callEvent();
    }

// AnimalEvents.sitLoading @1.21.3..
    /** 保存から座り状態を読み戻している間。{@link #toggleSit} は発火しない。 */
    private static boolean sitLoading;

// AnimalEvents.sitFromSave @1.21.3..
    /**
     * {@code TamableAnimal} / {@code Fox} の {@code readAdditionalSaveData} が座り状態を読み戻す行の前後で呼ぶ。
     * Paper はそこで発火の引数に false を渡すので、読み込みでは EntityToggleSitEvent が出ない。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/TamableAnimal.java.patch:8、animal/fox/Fox.java.patch:8
     */
    public static void sitFromSave(final boolean loading) {
        sitLoading = loading;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 飼われている動物

// AnimalEvents.tameableDeathMessage @1.21.3..
    /**
     * TameableDeathMessageEvent。{@code TamableAnimal.die} で飼い主に死亡メッセージを送る直前。
     * 文が差し替えられていればここで送り、vanilla の送信は飛ばす。
     *
     * @return vanilla の送信へ進んでよいか
     */
    public static boolean tameableDeathMessage(final TamableAnimal animal, final ServerPlayer owner) {
        if (!listening(io.papermc.paper.event.entity.TameableDeathMessageEvent.getHandlerList())) {
            return true;
        }

        final Component original = PaperAdventure.asAdventure(animal.getCombatTracker().getDeathMessage());
        final io.papermc.paper.event.entity.TameableDeathMessageEvent event = new io.papermc.paper.event.entity.TameableDeathMessageEvent(
                (org.bukkit.entity.Tameable) animal.getBukkitEntity(), original);

        if (!event.callEvent()) {
            return false;
        }

        if (event.deathMessage().equals(original)) {
            return true;
        }

        owner.sendSystemMessage(PaperAdventure.asVanilla(event.deathMessage()));

        return false;
    }

// AnimalEvents.teleport @1.21.5..
    /**
     * EntityTeleportEvent。{@code TamableAnimal.maybeTeleportTo} で飼い主のそばへ飛ぶ直前。
     *
     * @return null なら取り消し(vanilla は false を返す)。TRUE なら vanilla の snapTo へ。
     *         FALSE なら差し替え先へ飛ばし済み(vanilla の snapTo は飛ばす)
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

        entity.snapTo(to.getX(), to.getY(), to.getZ(), to.getYaw(), to.getPitch());

        return Boolean.FALSE;
    }

// AnimalEvents.teleport @1.21.3..1.21.4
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
// @..1.21.1


// @end

    // ------------------------------------------------------------ 村人

// AnimalEvents.careerChange @1.21.5..
    /**
     * VillagerCareerChangeEvent。{@code AssignProfessionFromJobSite}(EMPLOYED)と
     * {@code ResetProfession}(LOSING_JOB)で職業を書き換える直前。
     *
     * @return 書き込む職業。取り消されたら null
     */
    public static Holder<VillagerProfession> careerChange(final Villager villager, final Holder<VillagerProfession> profession,
                                                         final VillagerCareerChangeEvent.ChangeReason reason) {
        if (!listening(VillagerCareerChangeEvent.getHandlerList())) {
            return profession;
        }

        final VillagerCareerChangeEvent event = CraftEventFactory.callVillagerCareerChangeEvent(
                villager, CraftVillager.CraftProfession.minecraftHolderToBukkit(profession), reason);

        if (event.isCancelled()) {
            return null;
        }

        return CraftVillager.CraftProfession.bukkitToMinecraftHolder(event.getProfession());
    }

// AnimalEvents.careerChangeGoesOn @1.21.3..1.21.4
    /**
     * VillagerCareerChangeEvent(EMPLOYED)。{@code AssignProfessionFromJobSite} のラムダで職業を書き換える直前。
     * 取り消されたら false。別の職業にされたら、ここで書き込んで vanilla と同じく refreshBrain して false。
     *
     * @return vanilla の書き込みへ進んでよいか
     */
    public static boolean careerChangeGoesOn(final Villager villager, final VillagerProfession profession,
                                             final VillagerCareerChangeEvent.ChangeReason reason, final ServerLevel level) {
        final VillagerProfession chosen = careerChange(villager, profession, reason);

        if (chosen == profession) {
            return true;
        }

        if (chosen != null) {
            villager.setVillagerData(villager.getVillagerData().setProfession(chosen));
            villager.refreshBrain(level);
        }

        return false;
    }

// AnimalEvents.careerChange @1.21.3..1.21.4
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

// AnimalEvents.replenishTrade @1.21.3..
    /**
     * VillagerReplenishTradeEvent。{@code Villager.restock} と {@code catchUpDemand} で
     * 取引の使用回数を戻す直前(取引ごと)。
     *
     * @return 戻してよいか
     */
    public static boolean replenishTrade(final Villager villager, final MerchantOffer offer) {
        if (!listening(org.bukkit.event.entity.VillagerReplenishTradeEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.VillagerReplenishTradeEvent(
                (org.bukkit.entity.Villager) villager.getBukkitEntity(), offer.asBukkit()).callEvent();
    }

// AnimalEvents.transporterSort @26.3..
    /**
     * ItemTransportingEntitySortEvent。{@code TransportItemsBetweenContainers.matchesLeavingItemsRequirement} の頭。
     *
     * @return 1 なら入れる、2 なら入れない、0 なら vanilla の判定へ進む
     */
    public static int transporterSort(final PathfinderMob body, final net.minecraft.world.Container container) {
        if (!listening(io.papermc.paper.event.entity.ItemTransportingEntitySortEvent.getHandlerList())) {
            return 0;
        }

        final io.papermc.paper.event.entity.ItemTransportingEntitySortEvent event =
                CraftEventFactory.createItemTransportingEntitySortEvent(body, container);
        event.callEvent();

        return switch (event.getResult()) {
            case ALLOW -> 1;
            case DENY -> 2;
            case DEFAULT -> 0;
        };
    }

// AnimalEvents.transporterValidateTarget @1.21.9..
    /**
     * ItemTransportingEntityValidateTargetEvent。{@code TransportItemsBetweenContainers.isTargetValidToPick}
     * で vanilla の判定が通ったあと。
     *
     * @return その容器を目標にしてよいか
     */
    public static boolean transporterValidateTarget(final PathfinderMob body, final Level level, final BlockPos pos) {
        if (!listening(io.papermc.paper.event.entity.ItemTransportingEntityValidateTargetEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callTransporterValidateTarget(body, level, pos);
    }
// @..1.21.1



// @end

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

// AnimalEvents.breed @1.17..1.21.1,1.21.4..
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

// AnimalEvents.breed @1.21.3
    /**
     * EntityBreedEvent(動物)。{@code Animal.spawnChildFromBreeding} と {@code Fox.FoxBreedGoal.breed}
     * で、統計・年齢・経験値の処理に入る直前。Paper と同じ位置。
     *
     * <p>効かないもの: {@code setExperience}(経験値は vanilla が自分で引く)。{@code getBredWith()} は null。
     * 登録があると、この動物の乱数を 1 回余分に引く(イベントに載せる経験値の値)。
     *
     * @return 続けてよいか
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

// AnimalEvents.breed @..1.16.5
    /**
     * EntityBreedEvent(動物)。{@code Animal.spawnChildFromBreeding} と {@code Fox.FoxBreedGoal.breed}
     * で、統計・年齢・経験値の処理に入る直前。Paper と同じ位置。
     *
     * <p>効かないもの: {@code setExperience}(経験値は vanilla が自分で引く)。{@code getBredWith()} は null。
     * 登録があると、この動物の乱数を 1 回余分に引く(イベントに載せる経験値の値)。
     *
     * @return 続けてよいか。取り消しの後始末(resetLove)は呼ぶ側
     */
    public static boolean breed(final Animal animal, final Animal partner, final AgableMob offspring) {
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

// AnimalEvents.fertilizeEgg @1.20..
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

// AnimalEvents.fertilizeEgg @1.19.3..1.19.4
    /**
     * EntityFertilizeEggEvent。{@code Frog.spawnChildFromBreeding} と {@code Turtle.TurtleBreedGoal.breed}
     * の先頭。取り消されたら両親の love を戻す。
     *
     * <p>効かないもの: {@code setExperience}。{@code getBredWith()} は null
     * (1.19.4 の {@code Animal} に {@code breedItem} が無い)。
     * 登録があると、この動物の乱数を 1 回余分に引く。
     *
     *
     * @return 続けてよいか
     */
    public static boolean fertilizeEgg(final Animal breeding, final Animal partner) {
        if (!listening(io.papermc.paper.event.entity.EntityFertilizeEggEvent.getHandlerList())) {
            return true;
        }

        ServerPlayer breeder = breeding.getLoveCause();

        if (breeder == null) {
            breeder = partner.getLoveCause();
        }

        final io.papermc.paper.event.entity.EntityFertilizeEggEvent event =
                new io.papermc.paper.event.entity.EntityFertilizeEggEvent(
                        (org.bukkit.entity.LivingEntity) breeding.getBukkitEntity(),
                        (org.bukkit.entity.LivingEntity) partner.getBukkitEntity(),
                        breeder == null ? null : breeder.getBukkitEntity(),
                        null,
                        breeding.getRandom().nextInt(7) + 1);

        if (event.callEvent()) {
            return true;
        }

        breeding.resetLove();
        partner.resetLove();

        return false;
    }
// @..1.19.2

    // EntityFertilizeEggEvent は Paper API に無い(規則も外した)
// @end

// AnimalEvents.enterLove @1.16.1..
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

// AnimalEvents.shear @1.20.4..1.21.11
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

// AnimalEvents.shear @26.1.1..26.1.2
    /**
     * PlayerShearEntityEvent。{@code mobInteract} で {@code shear} を呼ぶ直前
     * (Sheep / MushroomCow / SnowGolem / CopperGolem / Bogged)。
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

// AnimalEvents.shear @26.2..
    /**
     * PlayerShearEntityEvent。{@code mobInteract} で {@code shear} を呼ぶ直前
     * (Sheep / MushroomCow / SnowGolem / CopperGolem / Bogged / SulfurCube)。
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

// AnimalEvents.shear @1.15.2..1.19.4
    /**
     * PlayerShearEntityEvent。{@code mobInteract} で {@code shear} を呼ぶ直前
     * (Sheep / MushroomCow / SnowGolem)。
     *
     *
     * @return 刈ってよいか
     */
    public static boolean shear(final Player player, final Entity sheared, final ItemStack shears, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerShearEntityEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.handlePlayerShearEntityEvent(player, sheared, shears, hand);
    }

// AnimalEvents.shear @1.20..1.20.2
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

        // 1.20.2 の handlePlayerShearEntityEvent は落とし物を取らず、刈ってよいかを返す
        return CraftEventFactory.handlePlayerShearEntityEvent(player, sheared, shears, hand);
    }

// AnimalEvents.shear @..1.14.4
    /**
     * PlayerShearEntityEvent。{@code mobInteract} で {@code shear} を呼ぶ直前
     * (Sheep / MushroomCow / SnowGolem)。
     *
     * <p>1.14.4 の PlayerShearEntityEvent は刈る人と刈られるものだけを取る(道具と手は 1.16 から)。
     * Paper 1.14.4 の Sheep.mobInteract と同じく、取り消されたら刈らない。
     *
     *
     * @return 刈ってよいか
     */
    public static boolean shear(final Player player, final Entity sheared, final ItemStack shears, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerShearEntityEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.player.PlayerShearEntityEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), sheared.getBukkitEntity()).callEvent();
    }

// AnimalEvents.shear @1.15..1.15.1
    /**
     * PlayerShearEntityEvent。{@code mobInteract} で {@code shear} を呼ぶ直前
     * (Sheep / MushroomCow / SnowGolem)。
     *
     *
     * @return 刈ってよいか
     */
    public static boolean shear(final Player player, final Entity sheared, final ItemStack shears, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerShearEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.15.1 の PlayerShearEntityEvent は刈る人と刈られるものだけを取る(道具と手は 1.16 から)
        return new org.bukkit.event.player.PlayerShearEntityEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), sheared.getBukkitEntity()).callEvent();
    }

// AnimalEvents.silentPickup @1.14.1..
    /** EntityPickupItemEvent に登録が無いか。{@code Fox.pickUpItem} が拾う物を読み直すかどうかに使う。 */
    public static boolean silentPickup() {
        return !listening(org.bukkit.event.entity.EntityPickupItemEvent.getHandlerList());
    }

// AnimalEvents.pickupItem @1.14.1..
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

// AnimalEvents.dropItem @1.21.3..
    /**
     * EntityDropItemEvent。{@code Fox.spitOutItem} / {@code Fox.dropItemStack} で落とし物を世界に置く直前。
     * Paper は {@code spawnAtLocation} の中で発火する。
     *
     * @return 置いてよいか
     */
    public static boolean dropItem(final Entity entity, final ItemEntity item) {
        if (!listening(org.bukkit.event.entity.EntityDropItemEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityDropItemEvent(entity.getBukkitEntity(), (org.bukkit.entity.Item) item.getBukkitEntity()).callEvent();
    }
// @..1.21.1

// @..1.14
    // キツネとパンダの EntityPickupItemEvent の発火は外した。1.14 の Paper は出さない
// @end

    // ------------------------------------------------------------ 個別の動物

// AnimalEvents.pigZap @26.2..
    /**
     * PigZapEvent。{@code Pig.thunderHit} で変換に入る直前。
     *
     * <p>Paper は変換したあと、世界に置く前に発火する。Shifu の {@code convertTo} は中で置いて
     * 豚を消すので、その前に発火する。イベントに載せる ZombifiedPiglin は仮に作ったもの
     * (世界には置かない)で、実際に変換される個体ではない。
     *
     * <p>効かないもの: {@code getPigZombie()} への変更。登録があると entity の id を 1 つ消費する。
     *
     * @return 変換してよいか
     */
    public static boolean pigZap(final Pig pig, final LightningBolt bolt, final ServerLevel level) {
        if (!listening(org.bukkit.event.entity.PigZapEvent.getHandlerList())) {
            return true;
        }

        final ZombifiedPiglin sample = EntityTypes.ZOMBIFIED_PIGLIN.create(level, EntitySpawnReason.CONVERSION);

        if (sample == null) {
            return true;
        }

        return !CraftEventFactory.callPigZapEvent(pig, bolt, sample).isCancelled();
    }

// AnimalEvents.pigZap @1.21.3..26.1.2
    /**
     * PigZapEvent。{@code Pig.thunderHit} で変換に入る直前。
     *
     * <p>Paper は変換したあと、世界に置く前に発火する。Shifu の {@code convertTo} は中で置いて
     * 豚を消すので、その前に発火する。イベントに載せる ZombifiedPiglin は仮に作ったもの
     * (世界には置かない)で、実際に変換される個体ではない。
     *
     * <p>効かないもの: {@code getPigZombie()} への変更。登録があると entity の id を 1 つ消費する。
     *
     * @return 変換してよいか
     */
    public static boolean pigZap(final Pig pig, final LightningBolt bolt, final ServerLevel level) {
        if (!listening(org.bukkit.event.entity.PigZapEvent.getHandlerList())) {
            return true;
        }

        final ZombifiedPiglin sample = EntityType.ZOMBIFIED_PIGLIN.create(level, EntitySpawnReason.CONVERSION);

        if (sample == null) {
            return true;
        }

        return !CraftEventFactory.callPigZapEvent(pig, bolt, sample).isCancelled();
    }

// AnimalEvents.turtleStartDigging @1.21.3..
    /**
     * TurtleStartDiggingEvent。{@code Turtle.TurtleLayEggGoal.tick} で掘り始める直前。
     *
     * @return 掘り始めてよいか。取り消されたら呼ぶ側が {@code setLayingEgg(false)} にする(Paper と同じ)
     */
    public static boolean turtleStartDigging(final Turtle turtle, final BlockPos pos) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity(), CraftLocation.toBukkit(pos, turtle.level())).callEvent();
    }

// AnimalEvents.creeperIgnite @1.21.3..
    /**
     * CreeperIgniteEvent。{@code Creeper.ignite} の先頭。すでに点火していれば発火しない(Paper と同じ)。
     *
     * @return 点火状態を true にしてよいか(取り消し、または {@code setIgnited(false)} なら false)
     */
    public static boolean creeperIgnite(final Creeper creeper) {
        if (!listening(com.destroystokyo.paper.event.entity.CreeperIgniteEvent.getHandlerList())) {
            return true;
        }

        if (creeper.isIgnited()) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.CreeperIgniteEvent event = new com.destroystokyo.paper.event.entity.CreeperIgniteEvent(
                (org.bukkit.entity.Creeper) creeper.getBukkitEntity(), true);

        return event.callEvent() && event.isIgnited();
    }

// AnimalEvents.elderGuardianAppearance @1.21.5..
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
                player.removeEffect(MobEffects.MINING_FATIGUE);
                it.remove();
            }
        }
    }

// AnimalEvents.elderGuardianAppearance @1.21.3..1.21.4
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

// AnimalEvents.shulkerDuplicate @1.21.3..
    /**
     * ShulkerDuplicateEvent。{@code Shulker.hitByShulkerBullet} で子を世界に置く直前。Paper と同じ位置。
     *
     * @return 置いてよいか
     */
    public static boolean shulkerDuplicate(final Shulker child, final Shulker parent) {
        if (!listening(io.papermc.paper.event.entity.ShulkerDuplicateEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.ShulkerDuplicateEvent(
                (org.bukkit.entity.Shulker) child.getBukkitEntity(), (org.bukkit.entity.Shulker) parent.getBukkitEntity()).callEvent();
    }






// AnimalEvents.striderTemperature @1.17.1..1.21.1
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

// AnimalEvents.striderTemperature @1.21.3..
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






// AnimalEvents.striderTemperature @1.16.1..1.17
    /**
     * StriderTemperatureChangeEvent。{@code Strider.tick} で震えの状態が変わるときだけ発火する
     * (変わらないときは呼ぶ側が短絡させる)。
     *
     * <p>StriderTemperatureChangeEvent は取り消せない(CraftEventFactory の版も void)。
     *
     * @return 書き換えてよいか。常に true
     */
    public static boolean striderTemperature(final Strider strider, final boolean shivering) {
        if (listening(org.bukkit.event.entity.StriderTemperatureChangeEvent.getHandlerList())) {
            CraftEventFactory.callStriderTemperatureChangeEvent(strider, shivering);
        }

        return true;
    }







// AnimalEvents.silentPigZombieAnger @..1.15.2
    /** PigZombieAngerEvent に登録が無いか。 */
    public static boolean silentPigZombieAnger() {
        return !listening(org.bukkit.event.entity.PigZombieAngerEvent.getHandlerList());
    }


// AnimalEvents.silentPigZombieAnger @1.16.1..1.21.1
    /** PigZombieAngerEvent に登録が無いか。 */
    public static boolean silentPigZombieAnger() {
        return !listening(org.bukkit.event.entity.PigZombieAngerEvent.getHandlerList());
    }

// AnimalEvents.silentPigZombieAnger @1.21.3..
    /** PigZombieAngerEvent に登録が無いか。 */
    public static boolean silentPigZombieAnger() {
        return !listening(org.bukkit.event.entity.PigZombieAngerEvent.getHandlerList());
    }

// AnimalEvents.pigZombieAnger @1.21.11..
    /**
     * PigZombieAngerEvent。{@code ZombifiedPiglin.startPersistentAngerTimer}。怒りの長さは
     * 呼ぶ側が vanilla と同じ式で 1 回だけ引いて渡す。
     *
     * @return 怒りの長さ。取り消されたら -1(呼ぶ側が怒りの相手を消す)
     */
    public static int pigZombieAnger(final ZombifiedPiglin piglin, final int anger) {
        final Entity target = net.minecraft.world.entity.EntityReference.getLivingEntity(piglin.getPersistentAngerTarget(), piglin.level());
        final org.bukkit.event.entity.PigZombieAngerEvent event = new org.bukkit.event.entity.PigZombieAngerEvent(
                (org.bukkit.entity.PigZombie) piglin.getBukkitEntity(), target == null ? null : target.getBukkitEntity(), anger);

        return event.callEvent() ? event.getNewAnger() : -1;
    }

// AnimalEvents.pigZombieAnger @1.21.5..1.21.10
    /**
     * PigZombieAngerEvent。{@code ZombifiedPiglin.startPersistentAngerTimer}。怒りの長さは
     * 呼ぶ側が vanilla と同じ式で 1 回だけ引いて渡す。
     *
     * @return 怒りの長さ。取り消されたら -1(呼ぶ側が怒りの相手を消す)
     */
    public static int pigZombieAnger(final ZombifiedPiglin piglin, final int anger) {
        final Entity target = piglin.level().getEntity(piglin.getPersistentAngerTarget());
        final org.bukkit.event.entity.PigZombieAngerEvent event = new org.bukkit.event.entity.PigZombieAngerEvent(
                (org.bukkit.entity.PigZombie) piglin.getBukkitEntity(), target == null ? null : target.getBukkitEntity(), anger);

        return event.callEvent() ? event.getNewAnger() : -1;
    }

// AnimalEvents.pigZombieAnger @1.21.3..1.21.4
    /**
     * PigZombieAngerEvent。{@code ZombifiedPiglin.startPersistentAngerTimer}。怒りの長さは
     * 呼ぶ側が vanilla と同じ式で 1 回だけ引いて渡す。
     *
     * @return 怒りの長さ。取り消されたら -1(呼ぶ側が怒りの相手を消す)
     */
    public static int pigZombieAnger(final ZombifiedPiglin piglin, final int anger) {
        // 1.21.4 の怒りの相手は UUID。Paper と同じく ServerLevel から引く
        final Entity target = ((ServerLevel) piglin.level()).getEntity(piglin.getPersistentAngerTarget());
        final org.bukkit.event.entity.PigZombieAngerEvent event = new org.bukkit.event.entity.PigZombieAngerEvent(
                (org.bukkit.entity.PigZombie) piglin.getBukkitEntity(), target == null ? null : target.getBukkitEntity(), anger);

        return event.callEvent() ? event.getNewAnger() : -1;
    }


// AnimalEvents.silentBarter @1.16.5..1.21.1
    /** PiglinBarterEvent に登録が無いか。 */
    public static boolean silentBarter() {
        return !listening(org.bukkit.event.entity.PiglinBarterEvent.getHandlerList());
    }

// AnimalEvents.piglinBarter @1.16.5..1.21.1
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
// @..1.16.4

// @..1.21.1

    // ------------------------------------------------------------ スライム
// @end


// AnimalEvents.splitting @..1.21.1
    private static Slime splitting;
// AnimalEvents.splitCubes @..1.21.1
    private static List<LivingEntity> splitCubes;

// AnimalEvents.splitBegin @..1.21.1
    /** 分裂の前。分裂で出来る個体を {@link #splitCube} で集め始める。 */
    public static void splitBegin(final Slime cube) {
        if (!listening(org.bukkit.event.entity.EntityTransformEvent.getHandlerList())) {
            return;
        }

        splitting = cube;
        splitCubes = new ArrayList<>();
    }

// AnimalEvents.splitCube @..1.21.1
    /** {@code setUpSplitCube} の末尾。convertTo が世界に置く前に呼ばれる。 */
    public static void splitCube(final Slime cube, final Slime piece) {
        if (splitting == cube) {
            splitCubes.add(piece);
        }
    }

// AnimalEvents.splitEnd @1.17..1.21.1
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

// AnimalEvents.splitEnd @..1.16.5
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
                piece.remove();
            }
        }
    }

// AnimalEvents.slimeTargetListening @..1.21.1
    /** SlimeTargetLivingEntityEvent に登録があるか。Goal の判定を 2 度評価しないための短絡に使う。 */
    public static boolean slimeTargetListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeTargetLivingEntityEvent.getHandlerList());
    }


// AnimalEvents.slimeSwimListening @..1.21.1
    /** SlimeSwimEvent に登録があるか。 */
    public static boolean slimeSwimListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeSwimEvent.getHandlerList());
    }


// AnimalEvents.slimeWanderListening @..1.21.1
    /** SlimeWanderEvent に登録があるか。 */
    public static boolean slimeWanderListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeWanderEvent.getHandlerList());
    }


// AnimalEvents.slimeSplit @..1.21.1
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

// AnimalEvents.replenishTrade @1.18.1..1.21.1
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

// AnimalEvents.replenishTrade @1.18
    /**
     * VillagerReplenishTradeEvent。1.18 は評判で取引の値引きを足す直前(取引ごと)に、値引きの量を
     * 持たせて出す(Paper 1.18 の Villager.updateSpecialPrices と同じ量の計算)。
     *
     *
     * @return vanilla の行で値引きを足してよいか。取り消されたか、量が替えられて発火層が足したときは false
     */
    public static boolean replenishTrade(final net.minecraft.world.entity.npc.Villager villager,
                                         final net.minecraft.world.item.trading.MerchantOffer offer,
                                         final int reputation) {
        if (!listening(org.bukkit.event.entity.VillagerReplenishTradeEvent.getHandlerList())) {
            return true;
        }

        final int bonus = -net.minecraft.util.Mth.floor((float) reputation * offer.getPriceMultiplier());
        final org.bukkit.event.entity.VillagerReplenishTradeEvent event = new org.bukkit.event.entity.VillagerReplenishTradeEvent(
                (org.bukkit.entity.Villager) villager.getBukkitEntity(), offer.asBukkit(), bonus);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getBonus() == bonus) {
            return true;
        }

        offer.addToSpecialPriceDiff(event.getBonus());
        return false;
    }

// AnimalEvents.toggleSit @1.19.2..1.21.1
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

// AnimalEvents.sitLoading @1.19.2..1.21.1
    /** 保存から座り状態を読み戻している間。{@link #toggleSit} は発火しない。 */
    private static boolean sitLoading;

// AnimalEvents.sitFromSave @1.19.2..1.19.4
    /**
     * {@code TamableAnimal} / {@code Fox} の {@code readAdditionalSaveData} が座り状態を読み戻す行の前後で呼ぶ。
     * Paper はそこで発火の引数に false を渡すので、読み込みでは EntityToggleSitEvent が出ない。
     *
     * <p>読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/entity/TamableAnimal.java:70、animal/Fox.java:430
     */
    public static void sitFromSave(final boolean loading) {
        sitLoading = loading;
    }

// AnimalEvents.sitFromSave @1.20..1.21.1
    /**
     * {@code TamableAnimal} / {@code Fox} の {@code readAdditionalSaveData} が座り状態を読み戻す行の前後で呼ぶ。
     * Paper はそこで発火の引数に false を渡すので、読み込みでは EntityToggleSitEvent が出ない。
     *
     * <p>読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/entity/TamableAnimal.java:71、animal/Fox.java:435
     */
    public static void sitFromSave(final boolean loading) {
        sitLoading = loading;
    }

// AnimalEvents.replenishTradeListening @..1.17.1
    /** VillagerReplenishTradeEvent に登録があるか。 */
    public static boolean replenishTradeListening() {
        return listening(org.bukkit.event.entity.VillagerReplenishTradeEvent.getHandlerList());
    }

// AnimalEvents.replenishTrade @..1.17.1
    /**
     * VillagerReplenishTradeEvent。評判で取引の値段を変えるところ(取引ごと)。
     *
     * <p>1.17.1 の CraftBukkit はこの名前のイベントを {@code updateSpecialPrices} の評判の分で出し、
     * bonus に vanilla が足す値段の差を載せる(1.18 からは使用回数を戻すところで出す)。
     * 取り消されなければイベントの bonus を足す。登録が無ければ呼ばれず、呼ぶ側が vanilla の行を通す。
     *
     */
    public static void replenishTrade(final net.minecraft.world.entity.npc.Villager villager,
                                      final net.minecraft.world.item.trading.MerchantOffer offer, final int bonus) {
        final org.bukkit.event.entity.VillagerReplenishTradeEvent event = new org.bukkit.event.entity.VillagerReplenishTradeEvent(
                (org.bukkit.entity.Villager) villager.getBukkitEntity(), offer.asBukkit(), bonus);

        if (event.callEvent()) {
            offer.addToSpecialPriceDiff(event.getBonus());
        }
    }
// @..1.19.1

    // EntityToggleSitEvent は Paper API に無い(規則も外した)
// @end

// AnimalEvents.pigZap @1.16.1..1.21.1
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

// AnimalEvents.pigZap @..1.15.2
    /**
     * PigZapEvent。{@code Pig.thunderHit} で変換に入る直前。
     *
     * <p>イベントに載せる ZombifiedPiglin は vanilla が作ったものをそのまま渡す。
     *
     * @return 変換してよいか
     */
    public static boolean pigZap(final net.minecraft.world.entity.animal.Pig pig,
                                 final net.minecraft.world.entity.global.LightningBolt bolt,
                                 final net.minecraft.world.entity.monster.PigZombie piglin) {
        if (!listening(org.bukkit.event.entity.PigZapEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callPigZapEvent(pig, bolt, piglin).isCancelled();
    }


// AnimalEvents.creeperIgnite @..1.21.1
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

// AnimalEvents.enterHive @1.15.2..1.21.1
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


// AnimalEvents.dye @1.18.2..1.21.1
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
// @..1.17.1

// @..1.14.4,1.15.2..1.17.1

// @..1.17.1
    // EntityDyeEvent は Paper API に無い(規則も外した)
// @end

// AnimalEvents.sheepRegrowWool @..1.17.1,1.18.2..1.21.1
    /** SheepRegrowWoolEvent。草を食べて羊毛が戻る直前。 */
    public static boolean sheepRegrowWool(final net.minecraft.world.entity.animal.Sheep sheep) {
        if (!listening(org.bukkit.event.entity.SheepRegrowWoolEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.SheepRegrowWoolEvent(
                (org.bukkit.entity.Sheep) sheep.getBukkitEntity()).callEvent();
    }


// AnimalEvents.sheepRegrowWool @1.18..1.18.1
    /** SheepRegrowWoolEvent。草を食べて羊毛が戻る直前。 */
    public static boolean sheepRegrowWool(final net.minecraft.world.entity.animal.Sheep sheep) {
        if (!listening(org.bukkit.event.entity.SheepRegrowWoolEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.SheepRegrowWoolEvent(
                (org.bukkit.entity.Sheep) sheep.getBukkitEntity()).callEvent();
    }

// AnimalEvents.endermanEscape @..1.21.1
    /** EndermanEscapeEvent。エンダーマンが逃げる(テレポートする)直前。 */
    public static boolean endermanEscape(final net.minecraft.world.entity.monster.EnderMan enderman,
                                         final com.destroystokyo.paper.event.entity.EndermanEscapeEvent.Reason reason) {
        if (!listening(com.destroystokyo.paper.event.entity.EndermanEscapeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EndermanEscapeEvent(
                (org.bukkit.craftbukkit.entity.CraftEnderman) enderman.getBukkitEntity(), reason).callEvent();
    }

// AnimalEvents.endermanAttacking @..1.21.1
    /** {@code isLookingAtMe} の中で EndermanAttackPlayerEvent を出している最中か。 */
    private static boolean endermanAttacking;

// AnimalEvents.endermanAttackEnter @..1.21.1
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

// AnimalEvents.endermanAttack @..1.21.1
    /**
     * EndermanAttackPlayerEvent。vanilla の本体の答え({@code stared})を取り消しの初期値にして出し、
     * プラグインの答えを返す。Paper と同じ形。
     *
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

// AnimalEvents.pufferState @1.16.5..1.21.1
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

// AnimalEvents.slimeChangeDirection @..1.21.1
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

// AnimalEvents.shulkerDuplicate @1.20.4..1.21.1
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
// @..1.20.2

// @1.17..1.20.2
    // ShulkerDuplicateEvent は Paper API に無い(規則も外した)
// @..1.16.5
    // ShulkerDuplicateEvent は Paper API に無い(呼ぶ所は無かった)
// @end

// AnimalEvents.turtleGoHome @..1.19.4
    /** TurtleGoHomeEvent。canUse() の式の末尾から。 */
    public static boolean turtleGoHome(final net.minecraft.world.entity.animal.Turtle turtle) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleGoHomeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleGoHomeEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity()).callEvent();
    }


// AnimalEvents.turtleGoHome @1.20..1.21.1
    /** TurtleGoHomeEvent。canUse() の式の末尾から。 */
    public static boolean turtleGoHome(final net.minecraft.world.entity.animal.Turtle turtle) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleGoHomeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleGoHomeEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity()).callEvent();
    }

// AnimalEvents.witchThrowListening @..1.21.1
    /** WitchThrowPotionEvent に登録があるか。投げる薬を作る前に見る。 */
    public static boolean witchThrowListening() {
        return listening(com.destroystokyo.paper.event.entity.WitchThrowPotionEvent.getHandlerList());
    }

// AnimalEvents.witchThrowPotion @..1.21.1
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

// AnimalEvents.pigZombieAngerListening @..1.21.1
    /** PigZombieAngerEvent に登録があるか。怒りの長さを引く前に見る。 */
    public static boolean pigZombieAngerListening() {
        return listening(org.bukkit.event.entity.PigZombieAngerEvent.getHandlerList());
    }

// AnimalEvents.pigZombieAnger @1.20..1.21.1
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

// AnimalEvents.pigZombieAnger @1.16.1..1.19.4
    /**
     * PigZombieAngerEvent。怒りの長さが決まった直後。
     *
     * @return 怒りの長さ。取り消されたら null
     */
    public static Integer pigZombieAnger(final net.minecraft.world.entity.monster.ZombifiedPiglin piglin,
                                         final int anger) {
        final net.minecraft.world.entity.Entity target =
                ((net.minecraft.server.level.ServerLevel) piglin.level).getEntity(piglin.getPersistentAngerTarget());
        final org.bukkit.event.entity.PigZombieAngerEvent event = new org.bukkit.event.entity.PigZombieAngerEvent(
                (org.bukkit.entity.PigZombie) piglin.getBukkitEntity(),
                target == null ? null : target.getBukkitEntity(), anger);

        return event.callEvent() ? event.getNewAnger() : null;
    }

// AnimalEvents.pigZombieAnger @..1.15.2
    /**
     * PigZombieAngerEvent。怒りの長さが決まった直後。
     *
     * @return 怒りの長さ。取り消されたら null
     */
    public static Integer pigZombieAnger(final net.minecraft.world.entity.monster.PigZombie piglin,
                                         final net.minecraft.world.entity.Entity target, final int anger) {
        final org.bukkit.event.entity.PigZombieAngerEvent event = new org.bukkit.event.entity.PigZombieAngerEvent(
                (org.bukkit.entity.PigZombie) piglin.getBukkitEntity(),
                target == null ? null : target.getBukkitEntity(), anger);

        return event.callEvent() ? event.getNewAnger() : null;
    }

// AnimalEvents.skeletonHorseTrap @..1.21.1
    /** SkeletonHorseTrapEvent。罠の馬が雷を呼ぶ直前。 */
    public static boolean skeletonHorseTrap(final net.minecraft.world.entity.animal.horse.SkeletonHorse horse) {
        if (!listening(com.destroystokyo.paper.event.entity.SkeletonHorseTrapEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.SkeletonHorseTrapEvent(
                (org.bukkit.entity.SkeletonHorse) horse.getBukkitEntity()).callEvent();
    }


// AnimalEvents.turtleStartDigging @1.20..1.21.1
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

// AnimalEvents.turtleStartDigging @1.19.4
    /** TurtleStartDiggingEvent。穴を掘り始めた直後。取り消されたら掘るのをやめる。 */
    public static boolean turtleStartDigging(final net.minecraft.world.entity.animal.Turtle turtle,
                                             final net.minecraft.core.BlockPos pos) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity(),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, turtle.level.getWorld())).callEvent();
    }

// AnimalEvents.turtleStartDigging @..1.19.3
    /** TurtleStartDiggingEvent。穴を掘り始めた直後。取り消されたら掘るのをやめる。 */
    public static boolean turtleStartDigging(final net.minecraft.world.entity.animal.Turtle turtle,
                                             final net.minecraft.core.BlockPos pos) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleStartDiggingEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity(),
                new org.bukkit.Location(turtle.level.getWorld(), pos.getX(), pos.getY(), pos.getZ())).callEvent();
    }

// AnimalEvents.turtleLayEgg @1.20..1.21.1
    /**
     * TurtleLayEggEvent と EntityChangeBlockEvent。卵を産む直前。数は Paper と同じく亀の乱数で先に引く(どちらかの登録が
     * あるときだけ)。TurtleLayEggEvent が通ったら、その数の卵への EntityChangeBlockEvent を出す。
     *
     * <p>読んだ位置: Turtle.java の TurtleLayEggEvent と callEntityChangeBlockEvent(this.turtle, …)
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

// AnimalEvents.turtleLayEgg @1.19.4
    /**
     * TurtleLayEggEvent と EntityChangeBlockEvent。卵を産む直前。数は Paper と同じく亀の乱数で先に引く(どちらかの登録が
     * あるときだけ)。TurtleLayEggEvent が通ったら、その数の卵への EntityChangeBlockEvent を出す。
     *
     * <p>読んだ位置(Paper 1.19.4): Turtle.java の TurtleLayEggEvent と callEntityChangeBlockEvent(this.turtle, …)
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
                            org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, turtle.level.getWorld()),
                            count);

            if (!event.callEvent() || event.getEggCount() < 1) {
                return 0;
            }

            count = Math.min(event.getEggCount(), 4);
        }

        return BlockEvents.entityChangeBlock(turtle, pos, net.minecraft.world.level.block.Blocks.TURTLE_EGG.defaultBlockState()
                .setValue(net.minecraft.world.level.block.TurtleEggBlock.EGGS, count)) ? count : 0;
    }

// AnimalEvents.turtleLayEgg @..1.19.3
    /**
     * TurtleLayEggEvent。卵を置く直前。
     *
     * <p>個数は vanilla が置く行の中で乱数から決めるので、
     * <b>{@code getEggCount} は使っていない。</b>渡すのも取り消しだけ。
     */
    public static boolean turtleLayEgg(final net.minecraft.world.entity.animal.Turtle turtle,
                                       final net.minecraft.core.BlockPos pos) {
        if (!listening(com.destroystokyo.paper.event.entity.TurtleLayEggEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.TurtleLayEggEvent(
                (org.bukkit.entity.Turtle) turtle.getBukkitEntity(),
                new org.bukkit.Location(turtle.level.getWorld(), pos.getX(), pos.getY(), pos.getZ()), 1).callEvent();
    }

// AnimalEvents.villagerAcquireTrade @..1.21.1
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


// AnimalEvents.spellCast @1.16.2..1.21.1
    /** EntitySpellCastEvent。呪文を唱える直前。 */
    public static boolean spellCast(final net.minecraft.world.entity.monster.SpellcasterIllager caster,
                                    final net.minecraft.world.entity.monster.SpellcasterIllager.IllagerSpell spell) {
        if (!listening(org.bukkit.event.entity.EntitySpellCastEvent.getHandlerList())) {
            return true;
        }

        return org.bukkit.craftbukkit.event.CraftEventFactory.handleEntitySpellCastEvent(caster, spell);
    }

// AnimalEvents.wardenAngerListening @1.19..1.21.1
    /** WardenAngerChangeEvent に登録があるか。今の怒りを引く前に見る。 */
    public static boolean wardenAngerListening() {
        return listening(io.papermc.paper.event.entity.WardenAngerChangeEvent.getHandlerList());
    }

// AnimalEvents.wardenAngerChange @1.19..1.21.1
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

// AnimalEvents.tameableDeathListening @1.18.2..1.21.1
    /** TameableDeathMessageEvent に登録があるか。 */
    public static boolean tameableDeathListening() {
        return listening(io.papermc.paper.event.entity.TameableDeathMessageEvent.getHandlerList());
    }


// AnimalEvents.tameableDeathListening @..1.16.1
    /**
     * TameableDeathMessageEvent に登録があるか。
     *
     * <p>Paper-API に TameableDeathMessageEvent が無いので常に false(呼ぶ側は vanilla の行を通す)。
     */
    public static boolean tameableDeathListening() {
        return false;
    }

// AnimalEvents.tameableDeathListening @1.16.2..1.17.1
    /**
     * TameableDeathMessageEvent に登録があるか。
     *
     * <p>Paper-API に TameableDeathMessageEvent が無いので常に false(呼ぶ側は vanilla の行を通す)。
     */
    public static boolean tameableDeathListening() {
        return false;
    }

// AnimalEvents.tameableDeathMessage @1.18.2..1.21.1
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

// AnimalEvents.tameableDeathMessage @..1.17.1
    /**
     * TameableDeathMessageEvent。飼い主に死んだことを伝える直前。
     *
     * <p>Paper-API 1.17.1 に無い。{@link #tameableDeathListening()} が false なので呼ばれない。
     *
     * @return 伝える文
     */
    public static net.minecraft.network.chat.Component tameableDeathMessage(
            final net.minecraft.world.entity.TamableAnimal animal,
            final net.minecraft.network.chat.Component message) {
        return message;
    }

// AnimalEvents.villagerCareerChange @1.20.2..1.21.1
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

// AnimalEvents.villagerCareerChange @1.14.1..1.20.1
    /** VillagerCareerChangeEvent。職に就く・失う直前。 */
    public static boolean villagerCareerChange(final net.minecraft.world.entity.npc.Villager villager,
                                               final net.minecraft.world.entity.npc.VillagerProfession profession,
                                               final org.bukkit.event.entity.VillagerCareerChangeEvent.ChangeReason reason) {
        if (!listening(org.bukkit.event.entity.VillagerCareerChangeEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callVillagerCareerChangeEvent(villager,
                org.bukkit.craftbukkit.entity.CraftVillager.nmsToBukkitProfession(profession),
                reason).isCancelled();
    }
// @..1.14

    // VillagerCareerChangeEvent の発火は外した。1.14 の Paper-API に無い
// @..1.20.6

    // ------------------------------------------------------------ スライムの AI
// @end

// AnimalEvents.slimeTarget @..1.20.6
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

// AnimalEvents.slimeSwim @..1.20.6
    /** SlimeSwimEvent。{@code SlimeFloatGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeSwim(final Slime cube) {
        return new com.destroystokyo.paper.event.entity.SlimeSwimEvent((org.bukkit.entity.Slime) cube.getBukkitEntity()).callEvent();
    }

// AnimalEvents.slimeWander @..1.20.6
    /** SlimeWanderEvent。{@code SlimeKeepOnJumpingGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeWander(final Slime cube) {
        return new com.destroystokyo.paper.event.entity.SlimeWanderEvent((org.bukkit.entity.Slime) cube.getBukkitEntity()).callEvent();
    }

// AnimalEvents.raidTriggerListening @1.14.4..
    /**
     * RaidTriggerEvent に登録があるか。{@code Raids.createOrExtendRaid} が、この呼び出しで
     * 襲撃を登録したかどうかを控えるのに使う。
     */
    public static boolean raidTriggerListening() {
        return listening(org.bukkit.event.raid.RaidTriggerEvent.getHandlerList());
    }

// AnimalEvents.raidNew @1.14.4..
    /**
     * この呼び出しで vanilla が襲撃を登録したか。{@link #raidNew} が控え、{@link #takeRaidNew} が読む。
     * 呼ぶ側の局所変数に置くと、公式の {@code createOrExtendRaid} にもある boolean の局所変数が増え、
     * MixinExtras の {@code @Local boolean} の候補が 2 つになる。
     */
    private static boolean raidNew;

// AnimalEvents.raidNew @1.14.4..
    public static void raidNew(final boolean created) {
        raidNew = created;
    }

// AnimalEvents.takeRaidNew @1.14.4..
    /** 控えた「この呼び出しで登録した」を返して消す。登録が無ければ控えていないので false。 */
    public static boolean takeRaidNew() {
        final boolean created = raidNew;
        raidNew = false;

        return created;
    }

// AnimalEvents.raidTrigger @1.21.5..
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

        if (CraftEventFactory.callRaidTriggerEvent(level, raid, player)) {
            raidNew = false;

            return true;
        }

        return false;
    }

// AnimalEvents.raidTrigger @1.14.4..1.21.4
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

// AnimalEvents.silentBarter @1.21.3..
    /** PiglinBarterEvent に登録が無いか。 */
    public static boolean silentBarter() {
        return !listening(org.bukkit.event.entity.PiglinBarterEvent.getHandlerList());
    }

// AnimalEvents.piglinBarter @1.21.3..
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
// @..1.14.3,1.21..

// @1.21.3..
    // ------------------------------------------------------------ スライム
// @end

// AnimalEvents.slimeSplit @26.2..
    /**
     * SlimeSplitEvent。{@code AbstractCubeMob.remove} で分裂する直前。
     *
     * @return 分裂する数。取り消されたら 0(分裂しない)
     */
    public static int slimeSplit(final AbstractCubeMob cube, final int count) {
        if (!listening(org.bukkit.event.entity.SlimeSplitEvent.getHandlerList())) {
            return count;
        }

        final org.bukkit.event.entity.SlimeSplitEvent event = new org.bukkit.event.entity.SlimeSplitEvent(
                (org.bukkit.entity.AbstractCubeMob) cube.getBukkitEntity(), count);

        return event.callEvent() && event.getCount() > 0 ? event.getCount() : 0;
    }

// AnimalEvents.slimeSplit @1.21.3..26.1.2
    /**
     * SlimeSplitEvent。{@code Slime.remove} で分裂する直前。
     *
     * @return 分裂する数。取り消されたら 0(分裂しない)
     */
    public static int slimeSplit(final Slime cube, final int count) {
        if (!listening(org.bukkit.event.entity.SlimeSplitEvent.getHandlerList())) {
            return count;
        }

        final org.bukkit.event.entity.SlimeSplitEvent event = new org.bukkit.event.entity.SlimeSplitEvent(
                (org.bukkit.entity.Slime) cube.getBukkitEntity(), count);

        return event.callEvent() && event.getCount() > 0 ? event.getCount() : 0;
    }

// AnimalEvents.splitting @26.2..
    private static AbstractCubeMob splitting;

// AnimalEvents.splitting @1.21.3..26.1.2
    private static Slime splitting;
// AnimalEvents.splitCubes @1.21.3..
    private static List<LivingEntity> splitCubes;

// AnimalEvents.splitBegin @26.2..
    /** 分裂の前。分裂で出来る個体を {@link #splitCube} で集め始める。 */
    public static void splitBegin(final AbstractCubeMob cube) {
        if (!listening(org.bukkit.event.entity.EntityTransformEvent.getHandlerList())) {
            return;
        }

        splitting = cube;
        splitCubes = new ArrayList<>();
    }

// AnimalEvents.splitBegin @1.21.3..26.1.2
    /** 分裂の前。分裂で出来る個体を {@link #splitCube} で集め始める。 */
    public static void splitBegin(final Slime cube) {
        if (!listening(org.bukkit.event.entity.EntityTransformEvent.getHandlerList())) {
            return;
        }

        splitting = cube;
        splitCubes = new ArrayList<>();
    }

// AnimalEvents.splitCube @26.2..
    /** {@code setUpSplitCube} の末尾。convertTo が世界に置く前に呼ばれる。 */
    public static void splitCube(final AbstractCubeMob cube, final AbstractCubeMob piece) {
        if (splitting == cube) {
            splitCubes.add(piece);
        }
    }

// AnimalEvents.splitCube @1.21.3..26.1.2
    /** {@code setUpSplitCube} の末尾。convertTo が世界に置く前に呼ばれる。 */
    public static void splitCube(final Slime cube, final Slime piece) {
        if (splitting == cube) {
            splitCubes.add(piece);
        }
    }

// AnimalEvents.splitEnd @26.2..
    /**
     * EntityTransformEvent(SPLIT)。分裂の直後。Paper は世界に置く前に発火するが、Shifu の
     * {@code convertTo} は中で置くので、置いたあとに発火して、取り消されたら全部消す。
     * 同じ tick の中なので、クライアントには出現と消滅が一緒に届く。
     */
    public static void splitEnd(final AbstractCubeMob cube) {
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

// AnimalEvents.splitEnd @1.21.3..26.1.2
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

// AnimalEvents.slimeTargetListening @1.21.3..
    /** SlimeTargetLivingEntityEvent に登録があるか。Goal の判定を 2 度評価しないための短絡に使う。 */
    public static boolean slimeTargetListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeTargetLivingEntityEvent.getHandlerList());
    }

// AnimalEvents.slimeTarget @26.2..
    /**
     * SlimeTargetLivingEntityEvent。{@code CubeMobAttackGoal.canUse / canContinueToUse} で、
     * vanilla が true を返す条件が揃っているときだけ発火する。
     *
     * @return 狙ってよいか
     */
    public static boolean slimeTarget(final AbstractCubeMob cube, final LivingEntity target) {
        return new com.destroystokyo.paper.event.entity.SlimeTargetLivingEntityEvent(
                (org.bukkit.entity.AbstractCubeMob) cube.getBukkitEntity(), (org.bukkit.entity.LivingEntity) target.getBukkitEntity()).callEvent();
    }
// @1.21..1.21.1
    // ------------------------------------------------------------ スライムの AI
// @end

// AnimalEvents.slimeTarget @1.21..26.1.2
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

// AnimalEvents.slimeSwimListening @1.21.3..
    /** SlimeSwimEvent に登録があるか。 */
    public static boolean slimeSwimListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeSwimEvent.getHandlerList());
    }

// AnimalEvents.slimeSwim @26.2..
    /** SlimeSwimEvent。{@code CubeMobFloatGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeSwim(final AbstractCubeMob cube) {
        return new com.destroystokyo.paper.event.entity.SlimeSwimEvent((org.bukkit.entity.AbstractCubeMob) cube.getBukkitEntity()).callEvent();
    }

// AnimalEvents.slimeSwim @1.21..26.1.2
    /** SlimeSwimEvent。{@code SlimeFloatGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeSwim(final Slime cube) {
        return new com.destroystokyo.paper.event.entity.SlimeSwimEvent((org.bukkit.entity.Slime) cube.getBukkitEntity()).callEvent();
    }

// AnimalEvents.slimeWanderListening @1.21.3..
    /** SlimeWanderEvent に登録があるか。 */
    public static boolean slimeWanderListening() {
        return listening(com.destroystokyo.paper.event.entity.SlimeWanderEvent.getHandlerList());
    }

// AnimalEvents.slimeWander @26.2..
    /** SlimeWanderEvent。{@code CubeMobKeepOnJumpingGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeWander(final AbstractCubeMob cube) {
        return new com.destroystokyo.paper.event.entity.SlimeWanderEvent((org.bukkit.entity.AbstractCubeMob) cube.getBukkitEntity()).callEvent();
    }

// AnimalEvents.slimeWander @1.21..26.1.2
    /** SlimeWanderEvent。{@code SlimeKeepOnJumpingGoal.canUse} で vanilla が true を返す条件が揃っているとき。 */
    public static boolean slimeWander(final Slime cube) {
        return new com.destroystokyo.paper.event.entity.SlimeWanderEvent((org.bukkit.entity.Slime) cube.getBukkitEntity()).callEvent();
    }
// @26.2..

    // ------------------------------------------------------------ 硫黄キューブ
// @end

// AnimalEvents.sulfurPrime @26.2..
    /**
     * ExplosionPrimeEvent。{@code SulfurCube.tickFuse} で導火線が尽きたとき、リードを外す前。
     * 呼ぶ側が Paper と同じ条件(ServerLevel かつ TNT_EXPLODES)を見てから呼ぶ。
     *
     * <p>効かないもの: {@code setRadius} / {@code setFire}(爆発の値は vanilla が自分の欄から読む)。
     *
     * @return 爆発してよいか。取り消されたら呼ぶ側が導火線を止める
     */
    public static boolean sulfurPrime(final SulfurCube cube, final float power, final boolean fire) {
        return !CraftEventFactory.callExplosionPrimeEvent(cube, power, fire).isCancelled();
    }

// AnimalEvents.unleashOnExplode @26.2..
    /**
     * EntityUnleashEvent(LEASHED_GONE)。{@code SulfurCube.tickFuse} で爆発の直前にリードを外すとき。
     *
     * @return vanilla の {@code dropLeash} へ進んでよいか。落とさない指定なら外すだけにして false
     */
    public static boolean unleashOnExplode(final SulfurCube cube) {
        if (!listening(EntityUnleashEvent.getHandlerList()) || !cube.isLeashed()) {
            return true;
        }

        final EntityUnleashEvent event = new EntityUnleashEvent(cube.getBukkitEntity(), EntityUnleashEvent.UnleashReason.LEASHED_GONE, true);
        event.callEvent();

        if (event.isDropLeash()) {
            return true;
        }

        cube.removeLeash();

        return false;
    }

// AnimalEvents.sulfurIgnite @26.2..
    /**
     * EntityIgniteEvent。{@code SulfurCube.primeTime} で導火線の長さが決まった直後。
     *
     * @return 導火線の長さ。取り消されたら {@code PrimedTnt.NO_FUSE}
     */
    public static int sulfurIgnite(final SulfurCube cube, final int fuseTime) {
        return CraftEventFactory.callEntityIgniteEvent(cube, fuseTime);
    }

// AnimalEvents.sulfurSwallow @26.3..
    /**
     * SulfurCubeSwallowItemEvent。{@code SulfurCube.mobInteract} で持ち物を飲み込ませる直前。
     *
     * <p>効かないもの: {@code setNewItem}(飲み込む物の差し替え)。
     *
     * @return 飲み込ませてよいか
     */
    public static boolean sulfurSwallow(final SulfurCube cube, final Player player, final ItemStack held, final InteractionHand hand) {
        if (!listening(io.papermc.paper.event.entity.SulfurCubeSwallowItemEvent.getHandlerList())) {
            return true;
        }

        final io.papermc.paper.event.entity.SulfurCubeSwallowItemEvent event = new io.papermc.paper.event.entity.SulfurCubeSwallowItemEvent(
                (org.bukkit.entity.SulfurCube) cube.getBukkitEntity(), (org.bukkit.entity.Player) player.getBukkitEntity(),
                CraftItemStack.asBukkitMirror(cube.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY)),
                CraftItemStack.asBukkitMirror(held));

        if (event.callEvent()) {
            return true;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.containerMenu.sendAllDataToRemote();
        }

        return false;
    }

// AnimalEvents.sulfurSwallow @26.2
    /**
     * SulfurCubeSwallowItemEvent。{@code SulfurCube.mobInteract} で持ち物を飲み込ませる直前。
     *
     * <p>効かないもの: {@code setNewItem}(飲み込む物の差し替え)。
     *
     * @return 飲み込ませてよいか
     */
    public static boolean sulfurSwallow(final SulfurCube cube, final Player player, final ItemStack held, final InteractionHand hand) {
        if (!listening(io.papermc.paper.event.entity.SulfurCubeSwallowItemEvent.getHandlerList())) {
            return true;
        }

        final io.papermc.paper.event.entity.SulfurCubeSwallowItemEvent event = new io.papermc.paper.event.entity.SulfurCubeSwallowItemEvent(
                (org.bukkit.entity.SulfurCube) cube.getBukkitEntity(), (org.bukkit.entity.Player) player.getBukkitEntity(),
                CraftItemStack.asCraftMirror(cube.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY)),
                CraftItemStack.asCraftMirror(held));

        if (event.callEvent()) {
            return true;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.containerMenu.sendAllDataToRemote();
        }

        return false;
    }

// AnimalEvents.knockbackReplacement @26.2..
    private static Vec3 knockbackReplacement;

// AnimalEvents.sulfurKnockback @26.2..
    /**
     * EntityKnockbackEvent。{@code SulfurCube.knockback} で速度を書き換える直前。
     * 押した者と理由は Paper の {@code LivingEntity.hurtServer} と同じ取り方
     * (直接の攻撃者。いなければ DAMAGE、いれば ENTITY_ATTACK)。
     *
     * @return {@link #KEEP} / {@link #CANCEL} / {@link #REPLACE}({@link #knockbackReplacement()} で取り出す)
     */
    public static int sulfurKnockback(final SulfurCube cube, final DamageSource source, final double power,
                                      final double kx, final double ky, final double kz) {
        if (!listening(io.papermc.paper.event.entity.EntityKnockbackEvent.getHandlerList())) {
            return KEEP;
        }

        final Entity attacker = source.getDirectEntity();
        final Vec3 knockback = new Vec3(kx, ky, kz);
        final io.papermc.paper.event.entity.EntityKnockbackEvent event = CraftEventFactory.callEntityKnockbackEvent(
                (CraftLivingEntity) cube.getBukkitEntity(), attacker, attacker,
                attacker == null ? io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.DAMAGE
                        : io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.ENTITY_ATTACK,
                power, knockback);

        if (event.isCancelled()) {
            return CANCEL;
        }

        final org.bukkit.util.Vector result = event.getKnockback();

        if (result.getX() == kx && result.getY() == ky && result.getZ() == kz) {
            return KEEP;
        }

        knockbackReplacement = new Vec3(result.getX(), result.getY(), result.getZ());

        return REPLACE;
    }

// AnimalEvents.knockbackReplacement @26.2..
    /** {@link #sulfurKnockback} が {@link #REPLACE} を返したときの、速度に足す量。 */
    public static Vec3 knockbackReplacement() {
        final Vec3 result = knockbackReplacement;
        knockbackReplacement = null;

        return result;
    }

// AnimalEvents.endermanEscape @26.3..
    /**
     * EndermanEscapeEvent。エンダーマンが逃げる(テレポートする)直前。
     *
     * @return 逃げてよいか
     */
    public static boolean endermanEscape(final net.minecraft.world.entity.monster.Enderman enderman,
                                         final com.destroystokyo.paper.event.entity.EndermanEscapeEvent.Reason reason) {
        if (!listening(com.destroystokyo.paper.event.entity.EndermanEscapeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EndermanEscapeEvent(
                (org.bukkit.craftbukkit.entity.CraftEnderman) enderman.getBukkitEntity(), reason).callEvent();
    }

// AnimalEvents.endermanEscape @1.21.3..26.2
    /**
     * EndermanEscapeEvent。エンダーマンが逃げる(テレポートする)直前。
     *
     * @return 逃げてよいか
     */
    public static boolean endermanEscape(final net.minecraft.world.entity.monster.EnderMan enderman,
                                         final com.destroystokyo.paper.event.entity.EndermanEscapeEvent.Reason reason) {
        if (!listening(com.destroystokyo.paper.event.entity.EndermanEscapeEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EndermanEscapeEvent(
                (org.bukkit.craftbukkit.entity.CraftEnderman) enderman.getBukkitEntity(), reason).callEvent();
    }

// AnimalEvents.pufferState @1.21.11..
    /**
     * PufferFishStateChangeEvent。膨らむ・しぼむ直前。
     *
     * @return 変わってよいか
     */
    public static boolean pufferState(final net.minecraft.world.entity.animal.fish.Pufferfish fish, final int state) {
        if (!listening(io.papermc.paper.event.entity.PufferFishStateChangeEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.PufferFishStateChangeEvent(
                (org.bukkit.entity.PufferFish) fish.getBukkitEntity(), state).callEvent();
    }

// AnimalEvents.pufferState @1.21.3..1.21.10
    /**
     * PufferFishStateChangeEvent。膨らむ・しぼむ直前。
     *
     * @return 変わってよいか
     */
    public static boolean pufferState(final net.minecraft.world.entity.animal.Pufferfish fish, final int state) {
        if (!listening(io.papermc.paper.event.entity.PufferFishStateChangeEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.PufferFishStateChangeEvent(
                (org.bukkit.entity.PufferFish) fish.getBukkitEntity(), state).callEvent();
    }

// AnimalEvents.slimeChangeDirection @26.2..
    /**
     * SlimeChangeDirectionEvent。スライム・マグマキューブが向きを決め直した直後。
     *
     * @return 向き(プラグインが変えたものを含む)。取り消されたら null
     */
    public static Float slimeChangeDirection(final net.minecraft.world.entity.monster.cubemob.AbstractCubeMob cubeMob,
                                             final float yaw) {
        if (!listening(com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent.getHandlerList())) {
            return yaw;
        }

        final com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent event =
                new com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent(
                        (org.bukkit.entity.AbstractCubeMob) cubeMob.getBukkitEntity(), yaw);

        return event.callEvent() ? event.getNewYaw() : null;
    }

// AnimalEvents.slimeChangeDirection @1.21.3..26.1.2
    /**
     * SlimeChangeDirectionEvent。スライム・マグマキューブが向きを決め直した直後。
     *
     * @return 向き(プラグインが変えたものを含む)。取り消されたら null
     */
    public static Float slimeChangeDirection(final net.minecraft.world.entity.monster.Slime cubeMob,
                                             final float yaw) {
        if (!listening(com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent.getHandlerList())) {
            return yaw;
        }

        final com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent event =
                new com.destroystokyo.paper.event.entity.SlimeChangeDirectionEvent(
                        (org.bukkit.entity.Slime) cubeMob.getBukkitEntity(), yaw);

        return event.callEvent() ? event.getNewYaw() : null;
    }

// AnimalEvents.turtleLayEgg @1.21.11..
    /**
     * TurtleLayEggEvent と EntityChangeBlockEvent。卵を産む直前。数は Paper と同じく亀の乱数で先に引く(どちらかの登録が
     * あるときだけ)。TurtleLayEggEvent が通ったら、その数の卵への EntityChangeBlockEvent を出す。
     *
     * <p>読んだ位置: Turtle.java の TurtleLayEggEvent と callEntityChangeBlockEvent(this.turtle, …)
     *
     * @return 置く数。取り消されたら 0。どちらの登録も無ければ -1(vanilla の数のまま)
     */
    public static int turtleLayEgg(final net.minecraft.world.entity.animal.turtle.Turtle turtle,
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

// AnimalEvents.turtleLayEgg @1.21.3..1.21.10
    /**
     * TurtleLayEggEvent と EntityChangeBlockEvent。卵を産む直前。数は Paper と同じく亀の乱数で先に引く(どちらかの登録が
     * あるときだけ)。TurtleLayEggEvent が通ったら、その数の卵への EntityChangeBlockEvent を出す。
     *
     * <p>読んだ位置: Turtle.java の TurtleLayEggEvent と callEntityChangeBlockEvent(this.turtle, …)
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

// AnimalEvents.villagerAcquireTrade @26.3..
    /**
     * VillagerAcquireTradeEvent。村人・行商人が新しい取引を覚える直前。村人は戦利品の文脈の THIS_ENTITY。
     * 世界の生成の途中(valid でない)は出さない。プラグインが取引を変えたら変えたものを足す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/npc/villager/AbstractVillager.java.patch
     *   (tryAcquireTrade)
     *
     * @return vanilla が渡された取引を足してよいか(取り消し・変えた取引を足し済みなら false)
     */
    public static boolean villagerAcquireTrade(final net.minecraft.world.level.storage.loot.LootContext lootContext,
                                               final net.minecraft.world.item.trading.MerchantOffers offers,
                                               final net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!(lootContext.getOptional(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY)
                instanceof net.minecraft.world.entity.npc.villager.AbstractVillager villager)
                || !villager.valid
                || !listening(org.bukkit.event.entity.VillagerAcquireTradeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.VillagerAcquireTradeEvent event = new org.bukkit.event.entity.VillagerAcquireTradeEvent(
                (org.bukkit.entity.AbstractVillager) villager.getBukkitEntity(), offer.asBukkit());

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.craftbukkit.inventory.CraftMerchantRecipe recipe =
                org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(event.getRecipe());

        if (recipe.getIngredients().isEmpty()) {
            return false;
        }

        final net.minecraft.world.item.trading.MerchantOffer result = recipe.toMinecraft();

        if (result == offer) {
            return true;
        }

        offers.add(result);

        return false;
    }

// AnimalEvents.villagerAcquireTrade @26.1.1..26.2
    /**
     * VillagerAcquireTradeEvent。村人・行商人が新しい取引を覚える直前。村人は戦利品の文脈の THIS_ENTITY。
     * 世界の生成の途中(valid でない)は出さない。プラグインが取引を変えたら変えたものを足す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/npc/villager/AbstractVillager.java.patch
     *   (tryAcquireTrade)
     *
     * @return vanilla が渡された取引を足してよいか(取り消し・変えた取引を足し済みなら false)
     */
    public static boolean villagerAcquireTrade(final net.minecraft.world.level.storage.loot.LootContext lootContext,
                                               final net.minecraft.world.item.trading.MerchantOffers offers,
                                               final net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!(lootContext.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY)
                instanceof net.minecraft.world.entity.npc.villager.AbstractVillager villager)
                || !villager.valid
                || !listening(org.bukkit.event.entity.VillagerAcquireTradeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.VillagerAcquireTradeEvent event = new org.bukkit.event.entity.VillagerAcquireTradeEvent(
                (org.bukkit.entity.AbstractVillager) villager.getBukkitEntity(), offer.asBukkit());

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.craftbukkit.inventory.CraftMerchantRecipe recipe =
                org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(event.getRecipe());

        if (recipe.getIngredients().isEmpty()) {
            return false;
        }

        final net.minecraft.world.item.trading.MerchantOffer result = recipe.toMinecraft();

        if (result == offer) {
            return true;
        }

        offers.add(result);

        return false;
    }

// AnimalEvents.villagerAcquireTrade @1.21.11
    /**
     * VillagerAcquireTradeEvent。村人・行商人が新しい取引を覚える直前。
     * 世界の生成の途中(valid でない)は出さない。プラグインが取引を変えたら変えたものを足す。
     *
     * <p>読んだ位置(Paper 1.21.11): paper-server patches/sources/net/minecraft/world/entity/npc/villager/AbstractVillager.java.patch
     *   (addOffersFromItemListings)
     *
     * @return vanilla が渡された取引を足してよいか(取り消し・変えた取引を足し済みなら false)
     */
    public static boolean villagerAcquireTrade(final net.minecraft.world.entity.npc.villager.AbstractVillager villager,
                                               final net.minecraft.world.item.trading.MerchantOffers offers,
                                               final net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!villager.valid
                || !listening(org.bukkit.event.entity.VillagerAcquireTradeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.VillagerAcquireTradeEvent event = new org.bukkit.event.entity.VillagerAcquireTradeEvent(
                (org.bukkit.entity.AbstractVillager) villager.getBukkitEntity(), offer.asBukkit());

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.craftbukkit.inventory.CraftMerchantRecipe recipe =
                org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(event.getRecipe());

        if (recipe.getIngredients().isEmpty()) {
            return false;
        }

        final net.minecraft.world.item.trading.MerchantOffer result = recipe.toMinecraft();

        if (result == offer) {
            return true;
        }

        offers.add(result);

        return false;
    }

// AnimalEvents.villagerAcquireTrade @1.21.3..1.21.10
    /**
     * VillagerAcquireTradeEvent。村人・行商人が新しい取引を覚える直前。
     * 世界の生成の途中(valid でない)は出さない。プラグインが取引を変えたら変えたものを足す。
     *
     * <p>読んだ位置(Paper 1.21.11): paper-server patches/sources/net/minecraft/world/entity/npc/villager/AbstractVillager.java.patch
     *   (addOffersFromItemListings)
     *
     * @return vanilla が渡された取引を足してよいか(取り消し・変えた取引を足し済みなら false)
     */
    public static boolean villagerAcquireTrade(final net.minecraft.world.entity.npc.AbstractVillager villager,
                                               final net.minecraft.world.item.trading.MerchantOffers offers,
                                               final net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!villager.valid
                || !listening(org.bukkit.event.entity.VillagerAcquireTradeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.VillagerAcquireTradeEvent event = new org.bukkit.event.entity.VillagerAcquireTradeEvent(
                (org.bukkit.entity.AbstractVillager) villager.getBukkitEntity(), offer.asBukkit());

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.craftbukkit.inventory.CraftMerchantRecipe recipe =
                org.bukkit.craftbukkit.inventory.CraftMerchantRecipe.fromBukkit(event.getRecipe());

        if (recipe.getIngredients().isEmpty()) {
            return false;
        }

        final net.minecraft.world.item.trading.MerchantOffer result = recipe.toMinecraft();

        if (result == offer) {
            return true;
        }

        offers.add(result);

        return false;
    }

// AnimalEvents.careerChange @1.20.2..1.21.1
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

// AnimalEvents.careerChange @1.19.3..1.20.1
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
                villager, CraftVillager.nmsToBukkitProfession(profession), reason);

        if (event.isCancelled()) {
            return null;
        }

        return CraftVillager.bukkitToNmsProfession(event.getProfession());
    }

// AnimalEvents.elderGuardianAppearance @1.19..1.21.1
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

// AnimalEvents.teleport @1.21..1.21.1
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
// @..1.14.3
    // RaidTriggerEvent は Paper に無い(Raid の API は 1.14.4 から)
// @end

// AnimalEvents.loseCareer @1.14.1..1.19.2
    /**
     * VillagerCareerChangeEvent(村人が職業を失う。ResetProfession)。取り消されたら何もしない。プラグインが NONE 以外にしたら
     * その職業にして refreshBrain する。
     *
     * @return 済ませたか(true なら vanilla の続きを飛ばす。NONE のままなら false で vanilla が NONE にする)
     */
    public static boolean loseCareer(final net.minecraft.world.entity.npc.Villager villager, final net.minecraft.server.level.ServerLevel level,
                                     final org.bukkit.event.entity.VillagerCareerChangeEvent.ChangeReason reason) {
        if (!listening(org.bukkit.event.entity.VillagerCareerChangeEvent.getHandlerList())) {
            return false;
        }

        final org.bukkit.event.entity.VillagerCareerChangeEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callVillagerCareerChangeEvent(
                villager, org.bukkit.craftbukkit.entity.CraftVillager.nmsToBukkitProfession(net.minecraft.world.entity.npc.VillagerProfession.NONE),
                reason);

        if (event.isCancelled()) {
            return true;
        }

        final net.minecraft.world.entity.npc.VillagerProfession chosen =
                org.bukkit.craftbukkit.entity.CraftVillager.bukkitToNmsProfession(event.getProfession());

        if (chosen == net.minecraft.world.entity.npc.VillagerProfession.NONE) {
            return false;
        }

        villager.setVillagerData(villager.getVillagerData().setProfession(chosen));
        villager.refreshBrain(level);

        return true;
    }
}
