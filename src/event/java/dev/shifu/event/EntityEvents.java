// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

import org.bukkit.craftbukkit.CraftEquipmentSlot;
import org.bukkit.craftbukkit.damage.CraftDamageSource;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.ArrowBodyCountChangeEvent;
import org.bukkit.event.entity.BatToggleSleepEvent;
import org.bukkit.event.entity.EntityAirChangeEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerExpCooldownChangeEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.player.PlayerUnleashEntityEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;

/**
 * エンティティまわり(entity-core: Entity、LivingEntity、Mob、飛び道具、乗り物など)のイベント発火。
 *
 * <p>作りは {@link ShifuEvents} と同じ。登録が無ければ何も作らず「vanilla を続けてよい」を返す。
 * 返り値の向きは「vanilla の処理を続けてよいか」。差し込む位置は
 * {@code patches/events/entity-core.rules}。
 *
 * <p>Paper が呼び出し側の署名を変えて運んでいる理由(Cause / Reason / 手)は、
 * 呼ぶ直前に置く方式(stash)で受ける。置いていない経路は UNKNOWN など既定の値になる。
 */
public final class EntityEvents {
    private EntityEvents() {
    }

    private static boolean listening(final HandlerList handlers) {
        return ShifuEvents.listening(handlers);
    }

    // ------------------------------------------------------------ 自然湧き

    /**
     * PlayerNaturallySpawnCreaturesEvent。1 tick に 1 度、湧きを始める前に
     * プレイヤーごとに出す。イベントは各 ServerPlayer に控えて、chunk を選ぶときに読む。
     *
     * <p>半径の既定は Paper と同じ min(spigot の mob-spawn-range, 視距離, 8) チャンク。
     * 8 チャンクは vanilla の判定(16384 = 128 の 2 乗)と同じなので、
     * プラグインが縮めない限り vanilla と同じ範囲になる。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/server/level/ServerChunkCache.java.patch
     */
    public static void naturallySpawnCreatures(final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.PlayerNaturallySpawnCreaturesEvent.getHandlerList())) {
            return;
        }

        for (final ServerPlayer player : level.players()) {
            int chunkRange = Math.min(level.spigotConfig.mobSpawnRange, player.getBukkitEntity().getViewDistance());
            chunkRange = Math.min(chunkRange, 8);
            player.shifuNaturallySpawnedEvent =
                    new com.destroystokyo.paper.event.entity.PlayerNaturallySpawnCreaturesEvent(
                            player.getBukkitEntity(), (byte) chunkRange);
            player.shifuNaturallySpawnedEvent.callEvent();
        }
    }

    /** 発火に登録があるか。ChunkMap が vanilla の判定と切り替えるのに使う。 */
    public static boolean naturallySpawnCreaturesListening() {
        return listening(com.destroystokyo.paper.event.entity.PlayerNaturallySpawnCreaturesEvent.getHandlerList());
    }

    /**
     * そのプレイヤーの周りで湧かせてよい範囲(ブロックの 2 乗)。
     * 取り消されていれば 0。控えたイベントが無ければ vanilla と同じ 16384。
     */
    public static double spawnRangeSquared(final ServerPlayer player) {
        final com.destroystokyo.paper.event.entity.PlayerNaturallySpawnCreaturesEvent event =
                player.shifuNaturallySpawnedEvent;

        if (event == null) {
            return 16384.0;
        }

        if (event.isCancelled()) {
            return 0.0;
        }

        final int blocks = event.getSpawnRadius() << 4;

        return (double) blocks * blocks;
    }

    // ------------------------------------------------------------ 燃焼

    /**
     * 着火の秒数がイベントで変えられていたら自分で点火して false、同じなら vanilla の
     * {@code igniteForSeconds} へ進んでよいので true。
     *
     * <p>{@code Entity.igniteForSeconds} そのものは囲まない。Paper は中で総称の
     * EntityCombustEvent を出すが、そうすると個別の発火(溶岩・矢・火の玉・雷・ゾンビの炎)と
     * 同じ着火で 2 回出る。個別の発火はそれぞれの呼び出し側で囲む形にしてある。
     *
     * <p>未対応: 個別の発火が無い経路(火のブロック、焚き火など)の EntityCombustEvent。
     */
    /** イベントの秒数が vanilla と違えば自分で点火して false。同じなら旗を立てて vanilla に任せる。 */
    private static boolean ignite(final Entity entity, final float duration, final float vanilla) {
        if (duration != vanilla) {
            entity.igniteForTicks(Mth.floor(duration * 20.0F));

            return false;
        }

        return true;
    }

    /**
     * EntityCombustByBlockEvent(溶岩)。{@code Entity.lavaIgnite} の {@code igniteForSeconds(15.0F)} を囲む。
     * Paper と同じく、生き物で、まだ燃えていないときだけ出す。それ以外は EntityCombustEvent も出さない。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch(lavaIgnite)
     */
    public static void lavaContact(final Entity entity, final net.minecraft.world.level.material.FluidState fluidState,
                                   final net.minecraft.core.BlockPos pos) {
        if ((!listening(EntityCombustEvent.getHandlerList()) && !listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()))
                || !fluidState.is(net.minecraft.tags.FluidTags.LAVA)) {
            return;
        }

        entity.shifuLastLavaContact = pos.immutable();
    }

    public static boolean lavaIgnite(final Entity entity) {
        if (!listening(EntityCombustEvent.getHandlerList())) {
            return true;
        }

        if (!(entity instanceof LivingEntity) || entity.getRemainingFireTicks() > 0) {
            return true;
        }

        final net.minecraft.core.BlockPos lava = entity.shifuLastLavaContact;
        final org.bukkit.block.Block block = lava == null
                ? null
                : org.bukkit.craftbukkit.block.CraftBlock.at(entity.level(), lava);
        final EntityCombustByBlockEvent event = new EntityCombustByBlockEvent(block, entity.getBukkitEntity(), 15.0F);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), 15.0F);
    }

    /**
     * EntityCombustByEntityEvent(矢、小さな火の玉、ゾンビの攻撃)。{@code X.igniteForSeconds(秒)} を囲む。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/projectile/arrow/AbstractArrow.java.patch、
     * .../hurtingprojectile/SmallFireball.java.patch、.../monster/zombie/Zombie.java.patch
     */
    public static boolean combustByEntity(final Entity combuster, final Entity entity, final float seconds) {
        if (!listening(EntityCombustEvent.getHandlerList())) {
            return true;
        }

        final EntityCombustByEntityEvent event = new EntityCombustByEntityEvent(
                combuster.getBukkitEntity(), entity.getBukkitEntity(), seconds);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), seconds);
    }

    /**
     * EntityCombustByEntityEvent(雷)。{@code Entity.thunderHit} の {@code igniteForSeconds(8.0F)} を囲む。
     * 取り消されたら、直前に足した残り火の 1 tick を戻す(Paper と同じ)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch(thunderHit)
     */
    public static boolean lightningCombust(final Entity entity, final LightningBolt bolt) {
        if (!listening(EntityCombustEvent.getHandlerList())) {
            return true;
        }

        final EntityCombustByEntityEvent event = new EntityCombustByEntityEvent(
                bolt.getBukkitEntity(), entity.getBukkitEntity(), 8.0F);

        if (!event.callEvent()) {
            entity.setRemainingFireTicks(entity.getRemainingFireTicks() - 1);

            return false;
        }

        return ignite(entity, event.getDuration(), 8.0F);
    }

    /**
     * HangingBreakByEntityEvent(雷が額縁や絵に当たった)。{@code thunderHit} の {@code hurtServer} を囲む。
     *
     * @return 傷つけてよいか
     */
    public static boolean lightningHanging(final Entity entity, final LightningBolt bolt) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Hanging hanging)
                || !listening(HangingBreakEvent.getHandlerList())) {
            return true;
        }

        return new HangingBreakByEntityEvent(hanging, bolt.getBukkitEntity(),
                new CraftDamageSource(entity.damageSources().lightningBolt())).callEvent();
    }

    // ------------------------------------------------------------ 押し

    private static Entity pusher;
    private static Entity pushee;

    /**
     * 次の {@code push(xa, ya, za)} の主を置く。Paper は push に主の引数を足して呼び出し側
     * (剣の薙ぎ払い、矢のノックバック、ドラゴンの体当たりなど)から渡している。
     */
    public static void pushedBy(final Entity pushingEntity, final Entity pushed) {
        if (!listening(io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent.getHandlerList())) {
            return;
        }

        pusher = pushingEntity;
        pushee = pushed;
    }

    /**
     * EntityPushedByEntityAttackEvent。{@code Entity.push(xa, ya, za)} の代入を囲む。
     * 主が置かれていなければ出さない(Paper も主が null なら出さない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch(push)
     *
     * @return vanilla の代入へ進んでよいか。値が変えられていたら自分で足して false
     */
    public static boolean pushed(final Entity entity, final double xa, final double ya, final double za) {
        final Entity by = pusher;
        final Entity target = pushee;
        pusher = null;
        pushee = null;

        if (by == null || target != entity) {
            return true;
        }

        final io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent event =
                new io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent(
                        entity.getBukkitEntity(), io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.PUSH,
                        by.getBukkitEntity(), new org.bukkit.util.Vector(xa, ya, za));

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.util.Vector delta = event.getKnockback();

        if (delta.getX() == xa && delta.getY() == ya && delta.getZ() == za) {
            return true;
        }

        entity.setDeltaMovement(entity.getDeltaMovement().add(delta.getX(), delta.getY(), delta.getZ()));
        entity.needsSync = true;

        return false;
    }

    // ------------------------------------------------------------ 落とし物

    /**
     * EntityDropItemEvent。{@code Entity.spawnAtLocation} の {@code addFreshEntity} の直前。
     *
     * <p>未対応: 死亡ドロップの控え中は Paper は出さない(EntityDeathEvent に載せるだけ)が、
     * Shifu は控えの状態を発火層の外から見られないので出す。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch(spawnAtLocation)
     */
    public static boolean dropItem(final Entity dropper, final ItemEntity item) {
        if (!listening(EntityDropItemEvent.getHandlerList())) {
            return true;
        }

        return new EntityDropItemEvent(dropper.getBukkitEntity(), (org.bukkit.entity.Item) item.getBukkitEntity()).callEvent();
    }

    // ------------------------------------------------------------ リード

    /**
     * PlayerUnleashEntityEvent(プレイヤーが手で外す)。{@code Entity.interact} の
     * {@code removeLeash / dropLeash} を囲む。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch(interact)、
     * src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java(handlePlayerUnleashEntityEvent)
     *
     * @param dropLeash vanilla がリードを落とすか(既定)
     * @return 0 = 取り消し(PASS を返す)、1 = vanilla の行へ、2 = 済み(イベントが選んだ方で外した)
     */
    public static int playerUnleash(final Entity entity, final Leashable leashable, final Player player,
                                    final InteractionHand hand, final boolean dropLeash) {
        if (!leashable.isLeashed() || !listening(EntityUnleashEvent.getHandlerList())) {
            return 1;
        }

        final PlayerUnleashEntityEvent event = new PlayerUnleashEntityEvent(entity.getBukkitEntity(),
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftEquipmentSlot.getHand(hand), dropLeash);

        if (!event.callEvent()) {
            resendLeash(entity, leashable, player);

            return 0;
        }

        if (event.isDropLeash() == dropLeash) {
            return 1;
        }

        unleash(leashable, event.isDropLeash());

        return 2;
    }

    private static void resendLeash(final Entity entity, final Leashable leashable, final Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityLinkPacket(entity, leashable.getLeashHolder()));
        }
    }

    private static void unleash(final Leashable leashable, final boolean drop) {
        if (drop) {
            leashable.dropLeash();
        } else {
            leashable.removeLeash();
        }
    }

    /**
     * EntityUnleashEvent(距離・騎乗・ボートの破壊で外れる)。vanilla の {@code dropLeash()} を囲む。
     * リードを落とさない指定なら、ここで {@code removeLeash()} する。
     *
     * <p>Paper は呼び出し側に {@code boolean dropLeash = true;} を置いて {@code if} で分けていた。
     * その局所変数と分岐は登録が無くても走るので、発火層に入れた。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Leashable.java.patch、
     * Mob.java.patch(startRiding)、vehicle/boat/AbstractBoat.java.patch(remove)
     *
     * @param cancellable 取り消しを見るか。ボートの破壊では Paper も見ない
     * @return vanilla の {@code dropLeash()} へ進んでよいか
     */
    public static boolean dropLeash(final Leashable leashable, final EntityUnleashEvent.UnleashReason reason,
                                    final boolean cancellable) {
        if (!listening(EntityUnleashEvent.getHandlerList()) || !(leashable instanceof Entity entity)) {
            return true;
        }

        final EntityUnleashEvent event = new EntityUnleashEvent(entity.getBukkitEntity(), reason, true);

        if (!event.callEvent() && cancellable) {
            return false;
        }

        if (event.isDropLeash()) {
            return true;
        }

        leashable.removeLeash();

        return false;
    }

    private static InteractionHand shearHand;
    private static boolean unleashHandled;

    /** ハサミで全部外すとき、{@code dropAllLeashConnections} に渡す手を置く。 */
    public static void shearHand(final InteractionHand hand) {
        if (listening(EntityUnleashEvent.getHandlerList())) {
            shearHand = hand;
        }
    }

    /**
     * PlayerUnleashEntityEvent(ハサミで、自分に付いたリード)。{@code dropAllLeashConnections} の
     * 自分の分を囲む。プレイヤーか手が無ければ Paper も出さない。
     *
     * @return 0 = 取り消し(自分の分を飛ばす)、1 = vanilla、2 = 済み(外した)
     */
    public static int unleashSelf(final Entity self, final Player player) {
        final InteractionHand hand = shearHand;

        if (player == null || hand == null || !listening(EntityUnleashEvent.getHandlerList())
                || !(self instanceof Leashable leashable) || !leashable.isLeashed()) {
            return 1;
        }

        final PlayerUnleashEntityEvent event = new PlayerUnleashEntityEvent(self.getBukkitEntity(),
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftEquipmentSlot.getHand(hand), true);

        if (!event.callEvent()) {
            resendLeash(self, leashable, player);

            return 0;
        }

        if (event.isDropLeash()) {
            return 1;
        }

        leashable.removeLeash();
        unleashHandled = true;

        return 2;
    }

    /**
     * PlayerUnleashEntityEvent(ハサミで、自分に繋がれた個体)。取り消された個体を除いた並びを返す。
     * リードを落とさない指定の個体はここで外す。
     */
    public static List<Leashable> unleashEach(final List<Leashable> leashables, final Player player) {
        final InteractionHand hand = shearHand;
        shearHand = null;

        if (player == null || hand == null || !listening(EntityUnleashEvent.getHandlerList())) {
            return leashables;
        }

        final List<Leashable> kept = new ArrayList<>(leashables.size());

        for (Leashable leashable : leashables) {
            if (!(leashable instanceof Entity entity)) {
                kept.add(leashable);
                continue;
            }

            final PlayerUnleashEntityEvent event = new PlayerUnleashEntityEvent(entity.getBukkitEntity(),
                    (org.bukkit.entity.Player) player.getBukkitEntity(), CraftEquipmentSlot.getHand(hand), true);

            if (!event.callEvent()) {
                resendLeash(entity, leashable, player);
                continue;
            }

            if (event.isDropLeash()) {
                kept.add(leashable);
            } else {
                leashable.removeLeash();
                unleashHandled = true;
            }
        }

        return kept;
    }

    /** 直前の {@link #unleashSelf} / {@link #unleashEach} で、落とさずに外した個体があったか。 */
    public static boolean takeUnleashHandled() {
        final boolean handled = unleashHandled;
        unleashHandled = false;

        return handled;
    }

    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Leashable.tickLeash} の
     * ゲームルールの if/else を囲む。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Leashable.java.patch(tickLeash)
     */
    public static boolean unleashGone(final ServerLevel level, final Entity entity, final Leashable leashable) {
        if (!listening(EntityUnleashEvent.getHandlerList())) {
            return true;
        }

        final boolean drop = level.getGameRules().get(GameRules.ENTITY_DROPS);
        final EntityUnleashEvent event = new EntityUnleashEvent(entity.getBukkitEntity(),
                entity.isAlive() ? EntityUnleashEvent.UnleashReason.HOLDER_GONE : EntityUnleashEvent.UnleashReason.LEASHED_GONE,
                drop);
        event.callEvent();

        if (event.isDropLeash() == drop) {
            return true;
        }

        unleash(leashable, event.isDropLeash());

        return false;
    }

    /**
     * EntityUnleashEvent(次元を移った)。{@code removeAfterChangingDimensions} の {@code removeLeash} を囲む。
     * 既定はリードを落とさない。落とす指定なら自分で落として false。
     */
    public static boolean unleashDimension(final Entity entity, final Leashable leashable) {
        if (!leashable.isLeashed() || !listening(EntityUnleashEvent.getHandlerList())) {
            return true;
        }

        final EntityUnleashEvent event = new EntityUnleashEvent(entity.getBukkitEntity(),
                EntityUnleashEvent.UnleashReason.UNKNOWN, false);
        event.callEvent();

        if (!event.isDropLeash()) {
            return true;
        }

        leashable.dropLeash();

        return false;
    }

    /**
     * PlayerLeashEntityEvent(フェンスに繋ぐ・フェンスから自分へ)。{@code LeashFenceKnotEntity.interact} の
     * {@code setLeashedTo} を囲む。
     */
    public static boolean playerLeash(final Leashable leashed, final Entity holder, final Player player, final InteractionHand hand) {
        if (!listening(PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.handlePlayerLeashEntityEvent(leashed, holder, player, hand);
    }

    // ------------------------------------------------------------ 空気・削除

    private static boolean settingAir;

    /**
     * EntityAirChangeEvent。{@code setAirSupply} の代入を囲む。
     *
     * <p>効かないもの: 取り消したときのクライアントへの送り直し(Paper の {@code resendPossiblyDesyncedDataValues})。
     *
     * @return vanilla の代入へ進んでよいか。量が変えられていたら自分で入れて false
     */
    public static boolean airChange(final Entity entity, final int supply) {
        if (settingAir || !entity.valid || !listening(EntityAirChangeEvent.getHandlerList())) {
            return true;
        }

        final EntityAirChangeEvent event = new EntityAirChangeEvent(entity.getBukkitEntity(), supply);
        event.callEvent();

        if (event.isCancelled() && entity.getAirSupply() != supply) {
            return false;
        }

        if (event.getAmount() == supply) {
            return true;
        }

        settingAir = true;
        entity.setAirSupply(event.getAmount());
        settingAir = false;

        return false;
    }

    private static EntityRemoveEvent.Cause removeCause;

    /** 次の {@code setRemoved} の理由を置く。アダプタ層(hand の {@code discard(cause)} など)から。 */
    public static void removeCause(final EntityRemoveEvent.Cause cause) {
        removeCause = cause;
    }

    /**
     * EntityRemoveEvent。{@code Entity.setRemoved} の先頭(Paper と同じ)。
     *
     * <p>理由は置かれていればそれ、無ければ vanilla の {@code RemovalReason} から決める:
     * KILLED → DEATH、UNLOADED_TO_CHUNK → UNLOAD、UNLOADED_WITH_PLAYER → PLAYER_QUIT、
     * DISCARDED → DESPAWN。Paper は discard の呼び出し側ごとに細かい理由(PICKUP、MERGE、HIT …)を
     * 渡しているが、vanilla の呼び出し側は理由を持たないので DESPAWN とみなす。
     * CHANGED_DIMENSION は Paper も出さない。世界に入る前の個体も出さない。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch(setRemoved)、
     * CraftEventFactory.callEntityRemoveEvent
     */
    public static void removed(final Entity entity, final Entity.RemovalReason reason) {
        final EntityRemoveEvent.Cause stashed = removeCause;
        removeCause = null;

        if (entity instanceof ServerPlayer || !entity.valid || !listening(EntityRemoveEvent.getHandlerList())) {
            return;
        }

        final EntityRemoveEvent.Cause cause = stashed != null ? stashed : switch (reason) {
            case KILLED -> EntityRemoveEvent.Cause.DEATH;
            case DISCARDED -> EntityRemoveEvent.Cause.DESPAWN;
            case UNLOADED_TO_CHUNK -> EntityRemoveEvent.Cause.UNLOAD;
            case UNLOADED_WITH_PLAYER -> EntityRemoveEvent.Cause.PLAYER_QUIT;
            case CHANGED_DIMENSION -> null;
        };

        if (cause == null) {
            return;
        }

        new EntityRemoveEvent(entity.getBukkitEntity(), cause).callEvent();
    }

    // ------------------------------------------------------------ ヤギの突進の相手

    /** {@code PrepareRamNearestTarget.start} が相手を選んでいる間(登録があるときだけ真)。 */
    private static boolean ramStarting;
    private static LivingEntity ramChanged;

    /**
     * {@code PrepareRamNearestTarget.start} の、相手を選ぶ文の前後で呼ぶ。
     *
     * <p>Paper はその文の Optional に {@code .map} のラムダを足して EntityTargetLivingEntityEvent を出す。
     * vanilla のクラスにラムダを足すと後ろのラムダの番号が繰り下がり、名前で狙う mixin が外れる。
     * Shifu は選んだ相手を受け取る {@code chooseRamPosition} の先頭で出し、そこへ来たのが
     * {@code start} からかどうかをこの旗で見分ける({@code tick} も相手が動いたときに同じメソッドを呼ぶが、
     * Paper はそこでは出さない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/ai/behavior/PrepareRamNearestTarget.java.patch
     */
    public static void ramStart(final boolean starting) {
        ramStarting = starting && listening(EntityTargetEvent.getHandlerList());
    }

    /**
     * EntityTargetLivingEntityEvent(ヤギが突進の相手を決めた)。{@code chooseRamPosition} の先頭。
     * {@link #ramStart} の間だけ出す。
     *
     * @return 渡された相手のまま vanilla を続けてよいか。false なら {@link #changedRamTarget} を見る
     *         (null なら取り消し。Paper と同じく、相手も位置も選ばなかったことにする)
     */
    public static boolean ramTarget(final Mob body, final LivingEntity target) {
        if (!ramStarting) {
            return true;
        }

        ramStarting = false;

        final EntityTargetLivingEntityEvent event = CraftEventFactory.callEntityTargetLivingEvent(body, target,
                target instanceof ServerPlayer
                        ? EntityTargetEvent.TargetReason.CLOSEST_PLAYER
                        : EntityTargetEvent.TargetReason.CLOSEST_ENTITY);

        if (event.isCancelled() || event.getTarget() == null) {
            ramChanged = null;

            return false;
        }

        final LivingEntity chosen = ((CraftLivingEntity) event.getTarget()).getHandle();

        if (chosen == target) {
            return true;
        }

        ramChanged = chosen;

        return false;
    }

    /** {@link #ramTarget} が false を返したときの相手。取り消しなら null。 */
    public static LivingEntity changedRamTarget() {
        return ramChanged;
    }

    // ------------------------------------------------------------ 経験値オーブ

    private static boolean targetCancelled;

    /** 追う相手を vanilla が決める前の相手。登録が無いときは控えない({@link #orbWatching} が false)。 */
    private static Player orbPrevious;
    private static boolean orbWatching;

    /**
     * 追う相手を vanilla が決める前に呼ぶ。登録があれば今の相手を控える。
     *
     * <p>控えは呼ぶ側の局所変数に置かない。公式の {@code followNearbyPlayer} にも Player の
     * 局所変数があり、足すと MixinExtras の {@code @Local Player} の候補が 2 つになる。
     */
    public static void orbTargetBefore(final Player current) {
        orbWatching = listening(EntityTargetEvent.getHandlerList());
        orbPrevious = orbWatching ? current : null;
    }

    /** vanilla が決めた相手が、控えた相手と違うか。登録が無ければ false。 */
    public static boolean orbTargetChanged(final Player now) {
        final boolean changed = orbWatching && now != orbPrevious;
        orbWatching = false;

        return changed;
    }

    /**
     * EntityTargetLivingEntityEvent(オーブが追うプレイヤーが変わった)。
     * {@code ExperienceOrb.followNearbyPlayer} で、vanilla が決めたあとに出す。
     *
     * @return 追う相手。取り消されたら前の相手({@link #takeTargetGoesOn} が false になる)
     */
    public static Player orbTarget(final ExperienceOrb orb, final Player now) {
        final Player previous = orbPrevious;
        orbPrevious = null;
        targetCancelled = false;

        final EntityTargetLivingEntityEvent event = CraftEventFactory.callEntityTargetLivingEvent(orb, now,
                now != null ? EntityTargetEvent.TargetReason.CLOSEST_PLAYER : EntityTargetEvent.TargetReason.FORGOT_TARGET);

        if (event.isCancelled()) {
            targetCancelled = true;

            return previous;
        }

        final LivingEntity target = event.getTarget() == null ? null : ((CraftLivingEntity) event.getTarget()).getHandle();

        return target instanceof Player player ? player : null;
    }

    /** 直前の {@link #orbTarget} が取り消されていなければ true(vanilla の寄せる処理を続ける)。読んだら消す。 */
    public static boolean takeTargetGoesOn() {
        final boolean cancelled = targetCancelled;
        targetCancelled = false;

        return !cancelled;
    }

    /**
     * PlayerPickupExperienceEvent。{@code ExperienceOrb.playerTouch} の拾う塊を囲む。
     * Paper と同じく、拾える tick({@code takeXpDelay == 0})だけ出す。
     */
    public static boolean pickupExperience(final ServerPlayer player, final ExperienceOrb orb) {
        if (player.takeXpDelay != 0
                || !listening(com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent(
                player.getBukkitEntity(), (org.bukkit.entity.ExperienceOrb) orb.getBukkitEntity()).callEvent();
    }

    /**
     * PlayerExpCooldownChangeEvent を聞いている登録があるか。{@link #xpCooldown} の代入を囲む。
     * 囲まないと、登録が無くても {@code takeXpDelay} の読み書きが 1 往復増え、
     * その欄を {@code @At(FIELD)} で狙う mixin が 2 回当たる。
     */
    public static boolean xpCooldownListening() {
        return listening(PlayerExpCooldownChangeEvent.getHandlerList());
    }

    /** PlayerExpCooldownChangeEvent。vanilla が入れた直後に、イベントの値で入れ直す。 */
    public static int xpCooldown(final Player player, final int newCooldown, final PlayerExpCooldownChangeEvent.ChangeReason reason) {
        if (!listening(PlayerExpCooldownChangeEvent.getHandlerList())) {
            return newCooldown;
        }

        return CraftEventFactory.callPlayerXpCooldownEvent(player, newCooldown, reason).getNewCooldown();
    }

    /** PlayerExpChangeEvent。Paper と同じく、残りが正のときだけ出す。 */
    public static int expChange(final Player player, final ExperienceOrb orb, final int amount) {
        if (amount <= 0 || !listening(org.bukkit.event.player.PlayerExpChangeEvent.getHandlerList())) {
            return amount;
        }

        return CraftEventFactory.callPlayerExpChangeEvent(player, orb, amount).getAmount();
    }

    // ------------------------------------------------------------ ポーション効果

    private static EntityPotionEffectEvent.Cause effectCause;
    private static boolean effectCauseKeep;

    /** 次の効果の変化の理由を置く(hand の {@code removeEffect(effect, cause)} など)。 */
    public static void effectCause(final EntityPotionEffectEvent.Cause cause) {
        if (!listening(EntityPotionEffectEvent.getHandlerList())) {
            return;
        }

        effectCause = cause;
        effectCauseKeep = false;
    }

    /**
     * 理由を置いて null を返す。アダプタ層の {@code CraftLivingEntity.addPotionEffect} が
     * {@code addEffect(effect, EntityEvents.causedBy(Cause.PLUGIN))} の形で、vanilla の
     * {@code addEffect(effect, source)} の source に渡す。Paper の {@code addEffect(effect, Cause.PLUGIN)} は
     * vanilla に無いので、アダプタ層は source を null にした vanilla の版を呼んでいて、理由が UNKNOWN になっていた。
     */
    public static Entity causedBy(final EntityPotionEffectEvent.Cause cause) {
        effectCause(cause);

        return null;
    }

    /**
     * 理由を置いて、{@code effectCauseDone} まで消えないようにする。
     * 1 つの文が効果を何度も付けるところ(ポーションの効果の並び、周りのプレイヤー全員)で使う。
     */
    public static void effectCauseUntilDone(final EntityPotionEffectEvent.Cause cause) {
        if (!listening(EntityPotionEffectEvent.getHandlerList())) {
            return;
        }

        effectCause = cause;
        effectCauseKeep = true;
    }

    /** {@code effectCauseUntilDone} で置いた理由を外す。 */
    public static void effectCauseDone() {
        if (effectCause != null) {
            effectCause = null;
            effectCauseKeep = false;
        }
    }

    private static EntityPotionEffectEvent.Cause takeEffectCause() {
        final EntityPotionEffectEvent.Cause cause = effectCause;

        if (cause != null && !effectCauseKeep) {
            effectCause = null;
        }

        return cause == null ? EntityPotionEffectEvent.Cause.UNKNOWN : cause;
    }

    /**
     * EntityPotionEffectEvent(CLEARED)。{@code removeAllEffects} で消す前に 1 つずつ出す。
     *
     * @return 取り消されて残す効果。登録が無ければ null(呼ぶ側は何もしない)
     */
    public static List<MobEffectInstance> clearEffects(final LivingEntity entity, final Collection<MobEffectInstance> effects) {
        if (!listening(EntityPotionEffectEvent.getHandlerList())) {
            return null;
        }

        final EntityPotionEffectEvent.Cause cause = takeEffectCause();

        final List<MobEffectInstance> kept = new ArrayList<>();

        for (MobEffectInstance effect : effects) {
            if (CraftEventFactory.callEntityPotionEffectChangeEvent(entity, effect, null, cause,
                    EntityPotionEffectEvent.Action.CLEARED).isCancelled()) {
                kept.add(effect);
            }
        }

        return kept;
    }

    /**
     * {@link #clearEffects} のあと、消えた効果が 1 つも無いか(全部取り消された)。
     * Paper はこのとき {@code removeAllEffects} が false を返す({@code !toRemove.isEmpty()})。
     * 呼ぶ側は {@code clearEffects} が null(登録が無い)なら呼ばない。
     */
    public static boolean noneRemoved(final Map<?, ?> removed) {
        return removed.isEmpty();
    }

    /**
     * EntityPotionEffectEvent(ADDED / CHANGED)。{@code addEffect(newEffect, source)} で入れる直前。
     *
     * <p>効かないもの: {@code setOverride}(上書きするかは vanilla の {@code update} が決める)。
     */
    public static boolean addEffect(final LivingEntity entity, final MobEffectInstance old,
                                    final MobEffectInstance added, final Entity source) {
        if (!listening(EntityPotionEffectEvent.getHandlerList())) {
            return true;
        }

        final EntityPotionEffectEvent.Cause cause = takeEffectCause();

        final boolean override = old != null && new MobEffectInstance(old).update(added);

        return !CraftEventFactory.callEntityPotionEffectChangeEvent(entity, old, added, source, cause, null, override).isCancelled();
    }

    /**
     * EntityEffectTickEvent。{@code MobEffectInstance.tickServer} で効果を効かせる if 文を囲む。
     * 効かせる tick でなければ vanilla の if も何もしないので、発火しない(Paper と同じ)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/effect/MobEffectInstance.java.patch(EntityEffectTickEvent)
     *
     * @return vanilla の if へ進んでよいか。取り消されたら false(applyEffectTick を飛ばす)
     */
    public static boolean effectTick(final MobEffectInstance instance, final LivingEntity target, final int tickCount) {
        if (!listening(io.papermc.paper.event.entity.EntityEffectTickEvent.getHandlerList())
                || !instance.getEffect().value().shouldApplyEffectTickThisTick(tickCount, instance.getAmplifier())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityEffectTickEvent(target.getBukkitEntity(),
                org.bukkit.craftbukkit.potion.CraftPotionEffectType.minecraftHolderToBukkit(instance.getEffect()),
                instance.getAmplifier()).callEvent();
    }

    /**
     * EntityPotionEffectEvent(REMOVED)。{@code removeEffectNoUpdate} で消す直前。
     *
     * <p>消す効果は登録があるときだけここで引く。差し込み側で {@code this.activeEffects.get(effect)} を
     * 引数にしていたときは、登録が無くても Map の引きが 1 回増えていた。
     */
    public static boolean removeEffect(final LivingEntity entity, final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        if (!listening(EntityPotionEffectEvent.getHandlerList())) {
            return true;
        }

        final EntityPotionEffectEvent.Cause cause = takeEffectCause();
        final MobEffectInstance instance = entity.getEffect(effect);

        if (instance == null) {
            return true;
        }

        return !CraftEventFactory.callEntityPotionEffectChangeEvent(entity, instance, null, cause).isCancelled();
    }

    private static boolean settingArrows;

    /**
     * ArrowBodyCountChangeEvent。{@code setArrowCount} の代入を囲む。
     *
     * <p>効かないもの: {@code isReset}(Paper の overload。常に false)。
     */
    public static boolean arrowCount(final LivingEntity entity, final int count) {
        if (settingArrows || !listening(ArrowBodyCountChangeEvent.getHandlerList())) {
            return true;
        }

        final ArrowBodyCountChangeEvent event = CraftEventFactory.callArrowBodyCountChangeEvent(entity, entity.getArrowCount(), count, false);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getNewAmount() == count) {
            return true;
        }

        settingArrows = true;
        entity.setArrowCount(event.getNewAmount());
        settingArrows = false;

        return false;
    }

    // ------------------------------------------------------------ Mob

    private static EntityTargetEvent.TargetReason targetReason;
    private static boolean targetReasonKeep;
    private static boolean settingTarget;

    /** 次の {@code setTarget} の理由を置く(hand の {@code setTarget(target, reason)})。 */
    public static void targetReason(final EntityTargetEvent.TargetReason reason) {
        if (!listening(EntityTargetEvent.getHandlerList())) {
            return;
        }

        targetReason = reason;
        targetReasonKeep = false;
    }

    /**
     * 理由を置いて、{@code targetReasonDone} まで消えないようにする。
     * 1 つの文が {@code setTarget} を何度も呼ぶところ(ループ、stream の forEach)で使う。
     */
    public static void targetReasonUntilDone(final EntityTargetEvent.TargetReason reason) {
        if (!listening(EntityTargetEvent.getHandlerList())) {
            return;
        }

        targetReason = reason;
        targetReasonKeep = true;
    }

    /** {@code targetReasonUntilDone} で置いた理由を外す。 */
    public static void targetReasonDone() {
        targetReason = null;
        targetReasonKeep = false;
    }

    /**
     * EntityTargetLivingEntityEvent。{@code Mob.setTarget} の代入を囲む。
     * 同じ相手なら出さない(Paper と同じ)。理由が置かれていなければ、外すときは
     * {@code getForgotTargetReason}、それ以外は UNKNOWN。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Mob.java.patch(setTarget)
     *
     * @return vanilla の代入へ進んでよいか。相手が差し替えられていたら自分で入れて false
     */
    public static boolean mobTarget(final Mob mob, final LivingEntity target) {
        final EntityTargetEvent.TargetReason stashed = targetReason;

        if (!targetReasonKeep) {
            targetReason = null;
        }

        targetSame = false;

        if (settingTarget || !listening(EntityTargetEvent.getHandlerList())) {
            return true;
        }

        final LivingEntity current = mob.getTargetUnchecked();

        if (Objects.equals(current, target)) {
            targetSame = true;
            return true;
        }

        EntityTargetEvent.TargetReason reason = stashed;

        if (target == null && (reason == null || reason == EntityTargetEvent.TargetReason.FORGOT_TARGET
                || reason == EntityTargetEvent.TargetReason.UNKNOWN)) {
            reason = CraftEventFactory.getForgotTargetReason(mob, current, false);
        } else if (reason == null) {
            reason = EntityTargetEvent.TargetReason.UNKNOWN;
        }

        final EntityTargetLivingEntityEvent event = CraftEventFactory.callEntityTargetLivingEvent(mob, target, reason);

        if (event.isCancelled()) {
            return false;
        }

        final LivingEntity chosen = event.getTarget() == null ? null : ((CraftLivingEntity) event.getTarget()).getHandle();

        if (chosen == target) {
            return true;
        }

        settingTarget = true;
        mob.setTarget(chosen);
        settingTarget = false;

        return false;
    }

    public static boolean pickupListening() {
        return listening(EntityPickupItemEvent.getHandlerList());
    }

    /**
     * EntityPickupItemEvent。{@code Mob.pickUpItem} で装備する前。Paper は装備できないときも
     * 取り消し済みで出し、プラグインが解除すると無理に持たせる。
     *
     * <p>効かないもの: 取り消しの解除(vanilla が持てないと判定した物は持たない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Mob.java.patch(equipItemIfPossible)
     */
    public static boolean mobPickupItem(final Mob mob, final ItemEntity item, final boolean canPickup) {
        return !CraftEventFactory.callEntityPickupItemEvent(mob, item, 0, !canPickup).isCancelled();
    }

    private static EntityTransformEvent.TransformReason transformReason;

    /** 次の convertTo で EntityTransformEvent を出さずに置く湧きの理由。{@link #transform} が受け取って消す。 */
    private static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason silentConversion;

    /**
     * 次の {@code convertTo} では EntityTransformEvent を出さず、湧きの理由だけ置く(豚の落雷・スライムの分裂)。
     * Paper はこの 2 つで convertTo に理由を渡さず、呼び出し側で PigZapEvent・EntityTransformEvent(SPLIT)を出す。
     */
    public static void silentConversion(final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        silentConversion = reason;
    }

    /**
     * ConversionTracker が行う変身の理由(26.3)。Paper は Skeleton の tracker に FROZEN、
     * Zombie の tracker に DROWNED を持たせる。tracker を持つのはこの 2 つだけ。
     */
    public static void conversionTrackerReason(final Mob mob) {
        if (mob instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton) {
            transformReason(EntityTransformEvent.TransformReason.FROZEN);
        } else if (mob instanceof net.minecraft.world.entity.monster.zombie.Zombie) {
            transformReason(EntityTransformEvent.TransformReason.DROWNED);
        }
    }

    /** 次の {@code convertTo} の理由を置く。変換で湧く実体の湧きの理由にも使うので、登録が無くても置く。 */
    public static void transformReason(final EntityTransformEvent.TransformReason reason) {
        transformReason = reason;
    }

    /**
     * EntityTransformEvent。{@code Mob.convertTo} で {@code finalizeConversion} のあと、世界に入れる前。
     * 理由が置かれていなければ UNKNOWN(Paper は vanilla の呼び出し側ごとに DROWNED などを渡す)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Mob.java.patch(convertTo)
     */
    public static boolean transform(final Mob original, final Mob converted) {
        final EntityTransformEvent.TransformReason stashed = transformReason;
        transformReason = null;

        if (stashed != null && converted.spawnReason == null) {
            converted.spawnReason = spawnReasonOf(stashed);
        }

        final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason silent = silentConversion;
        silentConversion = null;
        if (silent != null) {
            if (converted.spawnReason == null) {
                converted.spawnReason = silent;
            }
            return true;
        }

        if (!listening(EntityTransformEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityTransformEvent(original, converted,
                stashed == null ? EntityTransformEvent.TransformReason.UNKNOWN : stashed).isCancelled();
    }

    /**
     * 変換で湧く実体の湧きの理由。Paper は convertTo に変換の理由と同じ名前の湧きの理由を渡す(DROWNED・CURED など)。
     * 同じ名前が無ければ null(DEFAULT のまま)。
     */
    private static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason spawnReasonOf(final EntityTransformEvent.TransformReason reason) {
        try {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.valueOf(reason.name());
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }

    /** BatToggleSleepEvent。{@code Bat} の {@code setResting} を囲む。 */
    public static boolean batToggleSleep(final Bat bat, final boolean awake) {
        if (!listening(BatToggleSleepEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.handleBatToggleSleepEvent(bat, awake);
    }

    /**
     * エンダーパールの落下の 5 ダメージの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code enderPearl()} をそのまま渡すので、イベントの damager が
     * 空になる。Paper は {@code eventEntityDamager} でパール自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返す。
     *
     * <p>読んだ位置(Paper 26.3):
     *   Paper@e415f5e03 paper-server/patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownEnderpearl.java.patch:44
     */
    public static net.minecraft.world.damagesource.DamageSource pearlDamage(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity pearl) {
        if (!listening(org.bukkit.event.entity.EntityDamageByEntityEvent.getHandlerList())) {
            return source;
        }

        return source.eventEntityDamager(pearl);
    }

    // ------------------------------------------------------------ 生き物でないものの被害・爆発

    /**
     * EntityDamageEvent(生き物でないもの)。Paper の {@code handleNonLivingEntityDamageEvent} と同じ向きで、
     * true なら取り消し。登録が無ければ false(取り消さない)。
     */
    public static boolean damageCancelled(final Entity entity, final DamageSource source, final double damage,
                                          final boolean cancelOnZeroDamage, final boolean cancelled) {
        if (!listening(EntityDamageEvent.getHandlerList())) {
            return false;
        }

        return CraftEventFactory.handleNonLivingEntityDamageEvent(entity, source, damage, cancelOnZeroDamage, cancelled);
    }

    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callExplosionPrimeEvent(entity, radius, fire);
    }

    /**
     * ExplosionPrimeEvent(エンドクリスタルが壊れたとき)。爆発の被害で壊れたときは Paper も出さない。
     * 被害の種類を見る {@code source.is(IS_EXPLOSION)} を呼ぶ側に置くと登録が無くても走るので、ここで見る。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/boss/enderdragon/EndCrystal.java.patch
     */
    public static ExplosionPrimeEvent crystalPrime(final Entity crystal, final DamageSource source) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())
                || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            return null;
        }

        return CraftEventFactory.callExplosionPrimeEvent(crystal, 6.0F, false);
    }

    /**
     * EndermanAttackPlayerEvent。{@code Enderman.isBeingStaredBy} の先頭で、登録があるときだけ呼ばれる。
     * vanilla の判定(変装の頭を被っていない、かつ目が合っている)をここで同じように組み、取り消しの初期値にする。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/monster/Enderman.java.patch(EndermanAttackPlayerEvent)
     *
     * @return 見つめられているとして扱うか
     */
    public static boolean endermanAttack(final net.minecraft.world.entity.monster.Enderman enderman, final Player player) {
        final boolean shouldAttack = LivingEntity.PLAYER_NOT_WEARING_DISGUISE_ITEM.test(player)
                && enderman.isLookingAtMe(player, 0.025, true, false, enderman.getEyeY());
        final com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent event =
                new com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent(
                        (org.bukkit.entity.Enderman) enderman.getBukkitEntity(), (org.bukkit.entity.Player) player.getBukkitEntity());
        event.setCancelled(!shouldAttack);

        return event.callEvent();
    }

    /**
     * EntityRegainHealthEvent(理由つき)。{@code setHealth(getHealth() + amount)} を囲む。
     *
     * @return vanilla の setHealth へ進んでよいか。量が変えられていたら自分で入れて false
     */
    public static boolean regain(final LivingEntity entity, final float amount, final EntityRegainHealthEvent.RegainReason reason) {
        if (!listening(EntityRegainHealthEvent.getHandlerList())) {
            return true;
        }

        final EntityRegainHealthEvent event = new EntityRegainHealthEvent(entity.getBukkitEntity(), amount, reason);

        if (!event.callEvent()) {
            return false;
        }

        if (event.getAmount() == amount) {
            return true;
        }

        entity.setHealth((float) (entity.getHealth() + event.getAmount()));

        return false;
    }

    /**
     * EntityDeathEvent(落とし物の無い死。{@code kill} から)。Paper の {@code callEntityDeathEvent(level, victim, source)}
     * と同じものを組むが、Paper が続けて鳴らす死亡音は鳴らさない(vanilla の kill は鳴らさない)。
     */
    private static boolean deathAllowed(final ServerLevel level, final LivingEntity victim, final DamageSource source) {
        if (!listening(EntityDeathEvent.getHandlerList())) {
            return true;
        }

        final EntityDeathEvent event = new EntityDeathEvent((org.bukkit.entity.LivingEntity) victim.getBukkitEntity(),
                new CraftDamageSource(source), new ArrayList<>(0), victim.getExpReward(level, source.getEntity()));
        CraftEventFactory.populateFields(victim, event);

        return event.callEvent();
    }

    /** EntityDeathEvent。{@code EnderDragon.kill} の {@code remove} の前。 */
    public static boolean dragonKill(final ServerLevel level, final LivingEntity dragon) {
        return deathAllowed(level, dragon, dragon.damageSources().genericKill());
    }

    // ------------------------------------------------------------ 防具立て

    private static DamageSource armorStandSource;
    private static List<Entity.DefaultDrop> armorStandOuter;
    private static ArmorStand armorStandDeathFired;

    /** 次の {@code ArmorStand.kill} が使う被害の元を置く(BYPASSES_INVULNERABILITY の経路)。 */
    public static void armorStandDeathSource(final DamageSource source) {
        if (listening(EntityDeathEvent.getHandlerList())) {
            armorStandSource = source;
        }
    }

    /** {@code brokenByPlayer} で、本体のアイテムを落とす前から控え始める(本体も EntityDeathEvent の落とし物に載せる)。 */
    public static void armorStandBeginOuter() {
        armorStandOuter = ShifuEvents.beginDeathDrops();
    }

    /** {@code brokenByAnything} の先頭。外側で控え始めていればそれを引き継ぎ、無ければここから控える。 */
    public static List<Entity.DefaultDrop> armorStandBegin() {
        final List<Entity.DefaultDrop> outer = armorStandOuter;
        armorStandOuter = null;

        return outer != null ? outer : ShifuEvents.beginDeathDrops();
    }

    /**
     * EntityDeathEvent(防具立てが壊れた)。{@code brokenByAnything} の末尾。控えた落とし物
     * (装備と、プレイヤーが壊したときは本体)を載せて {@link ShifuEvents#entityDeath} で出す。
     *
     * <p>未対応: 取り消し(LivingEntity の死亡と同じ。落とし物は出て、装備は空になり、kill も進む)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/decoration/ArmorStand.java.patch
     */
    public static void armorStandDeath(final ServerLevel level, final ArmorStand stand, final DamageSource source,
                                       final List<Entity.DefaultDrop> drops) {
        if (drops == null) {
            return;
        }

        armorStandDeathFired = stand;
        ShifuEvents.entityDeath(level, stand, source, drops);
    }

    /**
     * EntityDeathEvent(壊れずに消える {@code ArmorStand.kill})。直前に {@code brokenByAnything} が
     * 出していれば出さない(Paper の {@code callEvent=false})。
     */
    public static boolean armorStandKill(final ServerLevel level, final ArmorStand stand) {
        final DamageSource source = armorStandSource;
        armorStandSource = null;

        if (armorStandDeathFired == stand) {
            armorStandDeathFired = null;

            return true;
        }

        return deathAllowed(level, stand, source != null ? source : stand.damageSources().genericKill());
    }

    // ------------------------------------------------------------ 額縁・絵・アイテム

    /**
     * HangingBreakEvent。{@code BlockAttachedEntity} の {@code discard / kill} と {@code dropItem} を囲む。
     * 出したあとに消えていたら(プラグインが消した)、vanilla の分は飛ばす(Paper と同じ)。
     */
    public static boolean hangingBreak(final Entity entity, final HangingBreakEvent.RemoveCause cause) {
        // 26.3 の Paper は HangingBreakEvent(掛け物だけ)に続けて EntityBreakEvent も出し、前の取り消しを引き継ぐ。
        // 読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/decoration/BlockAttachedEntity.java.patch
        final boolean hangingListened = listening(HangingBreakEvent.getHandlerList())
                && entity.getBukkitEntity() instanceof org.bukkit.entity.Hanging;
        final boolean breakListened = listening(io.papermc.paper.event.entity.EntityBreakEvent.getHandlerList());

        if (!hangingListened && !breakListened) {
            return true;
        }

        boolean cancelled = false;

        if (hangingListened) {
            cancelled = !new HangingBreakEvent((org.bukkit.entity.Hanging) entity.getBukkitEntity(), cause).callEvent();
        }

        if (breakListened) {
            final io.papermc.paper.event.entity.EntityBreakEvent event = new io.papermc.paper.event.entity.EntityBreakEvent(
                    entity.getBukkitEntity(), io.papermc.paper.event.entity.EntityBreakEvent.RemoveCause.valueOf(cause.name()));
            event.setCancelled(cancelled);
            cancelled = !event.callEvent();
        }

        return !entity.isRemoved() && !cancelled;
    }

    /** {@code BlockAttachedEntity.tick} 用。ブロックに埋まっていれば OBSTRUCTION、そうでなければ PHYSICS。 */
    public static boolean hangingBreakTick(final Entity entity) {
        if (!listening(HangingBreakEvent.getHandlerList())
                && !listening(io.papermc.paper.event.entity.EntityBreakEvent.getHandlerList())) {
            return true;
        }

        return hangingBreak(entity, entity.level().getBlockState(entity.blockPosition()).isAir()
                ? HangingBreakEvent.RemoveCause.PHYSICS
                : HangingBreakEvent.RemoveCause.OBSTRUCTION);
    }

    /**
     * PlayerItemFrameChangeEvent(PLACE)。{@code ItemFrame.interact} の {@code setItem(itemStack)} を囲む。
     *
     * @return 0 = 取り消し(FAIL)、1 = vanilla、2 = 済み(差し替えた物を入れた)
     */
    public static int frameChange(final ItemFrame frame, final Player player, final ItemStack itemStack) {
        if (!listening(io.papermc.paper.event.player.PlayerItemFrameChangeEvent.getHandlerList())) {
            return 1;
        }

        final io.papermc.paper.event.player.PlayerItemFrameChangeEvent event =
                new io.papermc.paper.event.player.PlayerItemFrameChangeEvent(
                        (org.bukkit.entity.Player) player.getBukkitEntity(), (org.bukkit.entity.ItemFrame) frame.getBukkitEntity(),
                        CraftItemStack.asBukkitCopy(itemStack),
                        io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction.PLACE);

        if (!event.callEvent()) {
            return 0;
        }

        final ItemStack chosen = CraftItemStack.asNMSCopy(event.getItemStack());

        if (ItemStack.matches(chosen, itemStack)) {
            return 1;
        }

        frame.setItem(chosen);

        return 2;
    }

    /** ItemDespawnEvent。{@code ItemEntity.tick} で消える tick に、消す前。 */
    public static boolean itemDespawn(final ItemEntity item) {
        if (!listening(ItemDespawnEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callItemDespawnEvent(item).isCancelled();
    }

    // ------------------------------------------------------------ プレイヤーの攻撃

    /**
     * PrePlayerAttackEntityEvent。{@code Player.attack} / {@code stabAttack} で、vanilla が
     * 攻撃できると判定したあと。
     *
     * <p>未対応: 攻撃できない相手のとき Paper は {@code willAttack=false} で出す。
     * ({@code cannotAttack} には副作用があるので 2 回呼べない。)
     */
    public static boolean preAttack(final Player player, final Entity target) {
        if (!listening(io.papermc.paper.event.player.PrePlayerAttackEntityEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PrePlayerAttackEntityEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), target.getBukkitEntity(), true).callEvent();
    }

    private static Entity attackTarget;
    private static DamageSource attackSource;
    private static float attackDamage;

    /** 次の {@code deflectProjectile} に渡す、攻撃の元と魔法の追加ダメージを置く。 */
    public static void attacking(final Entity target, final DamageSource source, final float damage) {
        if (!listening(EntityDamageEvent.getHandlerList())) {
            return;
        }

        attackTarget = target;
        attackSource = source;
        attackDamage = damage;
    }

    public static boolean deflectListening() {
        return listening(EntityDamageEvent.getHandlerList());
    }

    /**
     * EntityDamageEvent(飛び道具を弾く)。{@code Player.deflectProjectile} で弾く前(Paper と同じ)。
     *
     * @return 弾いてよいか
     */
    public static boolean deflectAllowed(final Player player, final Entity projectile) {
        final Entity target = attackTarget;
        final DamageSource source = attackSource;
        final float damage = attackDamage;
        attackTarget = null;
        attackSource = null;

        if (target != projectile || source == null) {
            return true;
        }

        return !CraftEventFactory.handleNonLivingEntityDamageEvent(projectile, source, damage, false);
    }

    private static EntityExhaustionEvent.ExhaustionReason exhaustionReason;

    /** 次の {@code causeFoodExhaustion} の理由を置く。登録が無ければ何もしない。 */
    public static void exhaustionReason(final EntityExhaustionEvent.ExhaustionReason reason) {
        if (!listening(EntityExhaustionEvent.getHandlerList())) {
            return;
        }

        exhaustionReason = reason;
    }

    /**
     * EntityExhaustionEvent。{@code causeFoodExhaustion} の {@code addExhaustion} を囲む。
     *
     * <p>効かないもの: 理由(Paper は呼び出し側ごとに渡す。常に UNKNOWN)。
     *
     * @return vanilla へ進んでよいか。量が変えられていたら自分で足して false
     */
    public static boolean exhaustion(final Player player, final float amount) {
        final EntityExhaustionEvent.ExhaustionReason stashed = exhaustionReason;
        exhaustionReason = null;

        if (!listening(EntityExhaustionEvent.getHandlerList())) {
            return true;
        }

        final EntityExhaustionEvent event = CraftEventFactory.callPlayerExhaustionEvent(player,
                stashed == null ? EntityExhaustionEvent.ExhaustionReason.UNKNOWN : stashed, amount);

        if (event.isCancelled()) {
            return false;
        }

        if (event.getExhaustion() == amount) {
            return true;
        }

        player.getFoodData().addExhaustion(event.getExhaustion());

        return false;
    }

    /** PlayerAttackEntityCooldownResetEvent。{@code Player.attack} の {@code onAttack()} を囲む。 */
    public static boolean attackCooldownReset(final Player player, final Entity target) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), target.getBukkitEntity(),
                player.getAttackStrengthScale(0.0F)).callEvent();
    }

    // ------------------------------------------------------------ 花火・釣り・矢

    /** FireworkExplodeEvent。{@code explode(level)} を囲む。取り消されたら Paper と同じく消す。 */
    public static boolean fireworkExplode(final FireworkRocketEntity firework) {
        if (!listening(org.bukkit.event.entity.FireworkExplodeEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callFireworkExplodeEvent(firework);
    }

    private static InteractionHand fishingHand;

    /** 釣りのイベントに載せる手を置く(hand の {@code retrieve(rod, hand)} など)。 */
    public static void fishingHand(final InteractionHand hand) {
        fishingHand = hand;
    }

    private static org.bukkit.inventory.EquipmentSlot fishingSlot() {
        return fishingHand == null ? null : CraftEquipmentSlot.getHand(fishingHand);
    }

    /** PlayerFishEvent(LURED)。{@code catchingFish} で食いつくまでの時間を決めた直後。 */
    public static boolean fishLured(final FishingHook hook) {
        final Player owner = hook.getPlayerOwner();

        if (owner == null || !listening(PlayerFishEvent.getHandlerList())) {
            return true;
        }

        return new PlayerFishEvent((org.bukkit.entity.Player) owner.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(), PlayerFishEvent.State.LURED).callEvent();
    }

    /**
     * PlayerFishEvent(CAUGHT_FISH)。{@code retrieve} で釣った物を作った直後。
     * 経験値は Paper と同じくここで乱数を引く(vanilla がオーブを作る式と同じ回数)。
     *
     * @return 発火したイベント。登録が無ければ null(vanilla の経験値オーブへ)
     */
    public static PlayerFishEvent fishCaught(final FishingHook hook, final Player owner, final ItemEntity caught) {
        if (!listening(PlayerFishEvent.getHandlerList())) {
            return null;
        }

        final PlayerFishEvent event = new PlayerFishEvent((org.bukkit.entity.Player) owner.getBukkitEntity(),
                caught.getBukkitEntity(), (org.bukkit.entity.FishHook) hook.getBukkitEntity(), fishingSlot(),
                PlayerFishEvent.State.CAUGHT_FISH);
        event.setExpToDrop(hook.getRandom().nextInt(6) + 1);
        event.callEvent();

        return event;
    }

    /** PlayerFishEvent(IN_GROUND / REEL_IN)。 */
    public static boolean fishState(final FishingHook hook, final Player owner, final PlayerFishEvent.State state) {
        if (!listening(PlayerFishEvent.getHandlerList())) {
            return true;
        }

        return new PlayerFishEvent((org.bukkit.entity.Player) owner.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(), fishingSlot(), state).callEvent();
    }

    public static boolean arrowPickupListening() {
        return listening(PlayerPickupArrowEvent.getHandlerList());
    }

    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     */
    public static boolean pickupArrow(final AbstractArrow arrow, final Player player, final ItemStack pickupItem) {
        if (arrow.pickup != AbstractArrow.Pickup.ALLOWED || pickupItem.isEmpty()
                || player.getInventory().canHold(pickupItem) <= 0) {
            return true;
        }

        final ItemEntity item = new ItemEntity(arrow.level(), arrow.getX(), arrow.getY(), arrow.getZ(), pickupItem);

        return new PlayerPickupArrowEvent((org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.entity.Item) item.getBukkitEntity(), (org.bukkit.entity.AbstractArrow) arrow.getBukkitEntity()).callEvent();
    }

    // ------------------------------------------------------------ ポーションの飛沫

    private static HitResult splashHit;

    /** 割れた位置を置く({@code onHit} から。水の飛沫のイベントに載せる)。 */
    public static void splashHit(final HitResult hitResult) {
        if (listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            splashHit = hitResult;
        }
    }

    /**
     * WaterBottleSplashEvent。{@code AbstractThrownPotion.affectEntitiesAround} の頭で受ける。登録があれば
     * vanilla と同じ範囲・同じ判定(ポーションの札)で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     * Paper 26.3 と同じく、どのポーションでも発火する(相手が 0 でも)。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/AbstractThrownPotion.java.patch
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final AbstractThrownPotion potion, final ServerLevel level,
                                      final net.minecraft.world.item.alchemy.PotionContents contents) {
        final HitResult hit = splashHit;
        splashHit = null;

        if (!listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();
        final Set<org.bukkit.entity.LivingEntity> rehydrate = new HashSet<>();
        final Set<org.bukkit.entity.LivingEntity> extinguish = new HashSet<>();

        final boolean hurts = contents.is(net.minecraft.tags.PotionTags.HURTS_WATER_SENSITIVE_ENTITIES);
        final boolean extinguishes = contents.is(net.minecraft.tags.PotionTags.EXTINGUISHES_ENTITIES);
        final boolean rehydrates = contents.is(net.minecraft.tags.PotionTags.REHYDRATES_AXOLOTLS);

        if (hurts || extinguishes || rehydrates) {
            for (LivingEntity entity : potion.level().getEntitiesOfClass(LivingEntity.class, aabb,
                    e -> AbstractThrownPotion.WATER_SENSITIVE_OR_ON_FIRE.test(e) || e instanceof Axolotl)) {
                final org.bukkit.entity.LivingEntity bukkit = (org.bukkit.entity.LivingEntity) entity.getBukkitEntity();

                if (rehydrates && entity instanceof Axolotl) {
                    rehydrate.add(bukkit);
                }

                if (potion.distanceToSqr(entity) < 16.0) {
                    if (hurts && entity.isSensitiveToWater()) {
                        affected.put(bukkit, 1.0);
                    }

                    if (extinguishes && entity.isOnFire() && entity.isAlive()) {
                        extinguish.add(bukkit);
                    }
                }
            }
        }

        final io.papermc.paper.event.entity.WaterBottleSplashEvent event =
                CraftEventFactory.callWaterBottleSplashEvent(potion, hit, affected, rehydrate, extinguish);

        if (event.isCancelled()) {
            return false;
        }

        for (org.bukkit.entity.LivingEntity toDamage : event.getToDamage()) {
            ((CraftLivingEntity) toDamage).getHandle().hurtServer(level, potion.damageSources().indirectMagic(potion, potion.getOwner()), 1.0F);
        }

        for (org.bukkit.entity.LivingEntity toExtinguish : event.getToExtinguish()) {
            ((CraftLivingEntity) toExtinguish).getHandle().extinguishFire();
        }

        for (org.bukkit.entity.LivingEntity toRehydrate : event.getToRehydrate()) {
            if (((CraftLivingEntity) toRehydrate).getHandle() instanceof Axolotl axolotl) {
                axolotl.rehydrate();
            }
        }

        return false;
    }

    public static boolean potionSplashListening() {
        return listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList());
    }

    /**
     * PotionSplashEvent。{@code ThrownSplashPotion.onHitAsPotion} の効果を与える塊を囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code onHitAsPotion} を呼ばない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownSplashPotion.java.patch
     *
     * @return vanilla の塊へ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final ThrownSplashPotion potion, final ServerLevel level,
                                       final Iterable<MobEffectInstance> mobEffects, final float durationScale,
                                       final AABB potionAabb, final List<LivingEntity> entities, final float margin,
                                       final HitResult hitResult, final Entity effectSource) {
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        for (LivingEntity entity : entities) {
            if (entity.isAffectedByPotions()) {
                final double dist = potionAabb.distanceToSqr(entity.getBoundingBox().inflate(margin));

                if (dist < 16.0) {
                    affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), 1.0 - Math.sqrt(dist) / 4.0);
                }
            }
        }

        final org.bukkit.event.entity.PotionSplashEvent event = CraftEventFactory.callPotionSplashEvent(potion, hitResult, affected);

        if (event.isCancelled() || entities.isEmpty()) {
            return false;
        }

        for (org.bukkit.entity.LivingEntity victim : event.getAffectedEntities()) {
            if (!(victim instanceof CraftLivingEntity craft)) {
                continue;
            }

            final LivingEntity entity = craft.getHandle();
            final double scale = event.getIntensity(victim);

            for (MobEffectInstance effectInstance : mobEffects) {
                final Holder<MobEffect> effect = effectInstance.getEffect();

                if (effect.value().isInstantaneous()) {
                    effect.value().applyInstantaneousEffect(level, potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
                } else {
                    final int duration = effectInstance.mapDuration(d -> (int) (scale * d * durationScale + 0.5));
                    final MobEffectInstance newEffect = new MobEffectInstance(
                            effect, duration, effectInstance.getAmplifier(), effectInstance.isAmbient(), effectInstance.isVisible());

                    if (!newEffect.endsWithin(20)) {
                        entity.addEffect(newEffect, effectSource);
                    }
                }
            }
        }

        return false;
    }

    // ------------------------------------------------------------ 乗り物

    private static org.bukkit.entity.Entity attackerOf(final DamageSource source) {
        final Entity direct = source.getDirectEntity();

        return direct == null ? null : direct.getBukkitEntity();
    }

    /**
     * VehicleDamageEvent。{@code VehicleEntity.hurtServer} で傷を付ける前。
     *
     * <p>効かないもの: ダメージの差し替え(vanilla の引数は final)。
     */
    public static boolean vehicleDamage(final VehicleEntity vehicle, final DamageSource source, final float damage) {
        if (!listening(VehicleDamageEvent.getHandlerList())) {
            return true;
        }

        return new VehicleDamageEvent((org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(),
                new CraftDamageSource(source), attackerOf(source), damage).callEvent();
    }

    /** VehicleDestroyEvent。{@code discard} / {@code destroy} を囲む。取り消されたら傷を 40 にして true を返す(Paper)。 */
    public static boolean vehicleDestroy(final VehicleEntity vehicle, final DamageSource source) {
        if (!listening(VehicleDestroyEvent.getHandlerList())) {
            return true;
        }

        return new VehicleDestroyEvent((org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(),
                new CraftDamageSource(source), attackerOf(source)).callEvent();
    }

    public static boolean vehicleCollideListening() {
        return listening(VehicleEntityCollisionEvent.getHandlerList());
    }

    /** VehicleEntityCollisionEvent。{@code AbstractMinecart.canCollideWith} で、vanilla がぶつかると判定したあと。 */
    public static boolean vehicleCollide(final Entity vehicle, final Entity other) {
        return new VehicleEntityCollisionEvent((org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(), other.getBukkitEntity()).callEvent();
    }

    /**
     * EntityIgniteEvent。{@code MinecartTNT.primeFuse} で導火線を入れる前。
     *
     * @return 入れる長さ。取り消されたら {@code PrimedTnt.NO_FUSE}。登録が無ければ渡された値のまま
     */
    public static int igniteFuse(final Entity entity, final int fuseTime) {
        return CraftEventFactory.callEntityIgniteEvent(entity, fuseTime);
    }

    /**
     * AreaEffectCloudApplyEvent。雲が効果をかける相手を決める直前({@code AreaEffectCloud.tick})。
     *
     * <p>vanilla と同じ判定(まだかけていない・効く・半径の内)で相手を集めて発火し、プラグインが
     * 外した相手(取り消しなら全部)を vanilla の並びから抜く。相手が 0 でも出す(Paper と同じ)。
     * プラグインが足した相手にはかけない。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/AreaEffectCloud.java.patch
     */
    public static void areaEffectCloudApply(final net.minecraft.world.entity.AreaEffectCloud cloud,
                                            final List<LivingEntity> entities, final List<MobEffectInstance> effects,
                                            final float radius, final Map<Entity, Integer> victims) {
        if (entities.isEmpty() || !listening(org.bukkit.event.entity.AreaEffectCloudApplyEvent.getHandlerList())) {
            return;
        }

        final List<LivingEntity> affected = new ArrayList<>();
        final List<org.bukkit.entity.LivingEntity> bukkit = new ArrayList<>();

        for (final LivingEntity entity : entities) {
            if (victims.containsKey(entity) || !entity.isAffectedByPotions()
                    || effects.stream().noneMatch(entity::canBeAffected)) {
                continue;
            }

            final double xd = entity.getX() - cloud.getX();
            final double zd = entity.getZ() - cloud.getZ();

            if (xd * xd + zd * zd <= radius * radius) {
                affected.add(entity);
                bukkit.add(entity.getBukkitEntity());
            }
        }

        final org.bukkit.event.entity.AreaEffectCloudApplyEvent event =
                CraftEventFactory.callAreaEffectCloudApplyEvent(cloud, bukkit);

        if (event.isCancelled()) {
            entities.removeAll(affected);
            return;
        }

        final Set<Entity> kept = new HashSet<>();

        for (final org.bukkit.entity.LivingEntity one : event.getAffectedEntities()) {
            if (one instanceof CraftLivingEntity craft) {
                kept.add(craft.getHandle());
            }
        }

        for (final LivingEntity one : affected) {
            if (!kept.contains(one)) {
                entities.remove(one);
            }
        }
    }

    /**
     * EnderDragonFireballHitEvent。ドラゴンの火の玉が雲を置く直前。
     *
     * @return 雲を置いてよいか
     */
    public static boolean dragonFireballHit(
            final net.minecraft.world.entity.projectile.hurtingprojectile.DragonFireball fireball,
            final List<LivingEntity> hit, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        if (!listening(com.destroystokyo.paper.event.entity.EnderDragonFireballHitEvent.getHandlerList())) {
            return true;
        }

        final List<org.bukkit.entity.LivingEntity> targets = new ArrayList<>();

        for (final LivingEntity one : hit) {
            targets.add(one.getBukkitEntity());
        }

        return new com.destroystokyo.paper.event.entity.EnderDragonFireballHitEvent(
                (org.bukkit.entity.DragonFireball) fireball.getBukkitEntity(), targets,
                (org.bukkit.entity.AreaEffectCloud) cloud.getBukkitEntity()).callEvent();
    }

    /**
     * EntityAttemptSpinAttackEvent。激流の突進で相手に当たる直前。プレイヤーから見えない相手
     * (hideEntity)は Paper と同じく、出さずに飛ばす。
     *
     * @return 当ててよいか
     */
    public static boolean attemptSpinAttack(final LivingEntity entity, final LivingEntity target) {
        if (entity instanceof ServerPlayer player && !player.getBukkitEntity().canSee(target.getBukkitEntity())) {
            return false;
        }

        if (!listening(io.papermc.paper.event.entity.EntityAttemptSpinAttackEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityAttemptSpinAttackEvent(
                entity.getBukkitEntity(), target.getBukkitEntity()).callEvent();
    }

    /** {@link #equipmentChanged} が渡す前後の物。Paper の EquipmentChangeImpl と同じく読むたびに写しを返す。 */
    private record EquipmentChange(org.bukkit.inventory.ItemStack oldItem, org.bukkit.inventory.ItemStack newItem)
            implements io.papermc.paper.event.entity.EntityEquipmentChangedEvent.EquipmentChange {
        @Override
        public org.bukkit.inventory.ItemStack oldItem() {
            return this.oldItem.clone();
        }

        @Override
        public org.bukkit.inventory.ItemStack newItem() {
            return this.newItem.clone();
        }
    }

    /**
     * EntityEquipmentChangedEvent。{@code collectEquipmentChanges} が変化を集め終えた直後。
     * 前の物は vanilla がまだ書き換えていない {@code lastEquipmentItems} から読む。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch
     */
    public static void equipmentChanged(final LivingEntity entity, final Map<EquipmentSlot, ItemStack> last,
                                        final Map<EquipmentSlot, ItemStack> changed) {
        if (changed == null
                || !listening(io.papermc.paper.event.entity.EntityEquipmentChangedEvent.getHandlerList())) {
            return;
        }

        final Map<org.bukkit.inventory.EquipmentSlot, io.papermc.paper.event.entity.EntityEquipmentChangedEvent.EquipmentChange>
                changes = new java.util.EnumMap<>(org.bukkit.inventory.EquipmentSlot.class);

        for (final Map.Entry<EquipmentSlot, ItemStack> one : changed.entrySet()) {
            final ItemStack before = last.get(one.getKey());
            changes.put(CraftEquipmentSlot.getSlot(one.getKey()), new EquipmentChange(
                    CraftItemStack.asBukkitCopy(before == null ? ItemStack.EMPTY : before),
                    CraftItemStack.asBukkitCopy(one.getValue())));
        }

        new io.papermc.paper.event.entity.EntityEquipmentChangedEvent(entity.getBukkitEntity(), changes).callEvent();
    }

    /**
     * EntityResurrectEvent。トーテムを見つけて、まだ減らす前。
     *
     * @return 守ってよいか。取り消されたら false(トーテムは減らない)
     */
    public static boolean resurrect(final LivingEntity entity, final InteractionHand hand) {
        if (!listening(org.bukkit.event.entity.EntityResurrectEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityResurrectEvent(entity.getBukkitEntity(),
                CraftEquipmentSlot.getHand(hand)).callEvent();
    }

    /** {@link #dragonSetPhaseAgain} で setPhase を呼び直している最中か。 */
    private static boolean dragonPhaseAgain;

    /**
     * EnderDragonChangePhaseEvent。前の段階を終えて、次の段階に移る直前。
     *
     * @return 移る先。取り消されたら null。登録が無いとき、呼び直しの最中は {@code to} のまま
     */
    public static net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> dragonChangePhase(
            final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> from,
            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> to) {
        if (dragonPhaseAgain || !listening(org.bukkit.event.entity.EnderDragonChangePhaseEvent.getHandlerList())) {
            return to;
        }

        final org.bukkit.event.entity.EnderDragonChangePhaseEvent event =
                new org.bukkit.event.entity.EnderDragonChangePhaseEvent(
                        (org.bukkit.craftbukkit.entity.CraftEnderDragon) dragon.getBukkitEntity(),
                        from == null ? null : org.bukkit.craftbukkit.entity.CraftEnderDragon.getBukkitPhase(from),
                        org.bukkit.craftbukkit.entity.CraftEnderDragon.getBukkitPhase(to));

        dragonPhase = event.callEvent()
                ? org.bukkit.craftbukkit.entity.CraftEnderDragon.getMinecraftPhase(event.getNewPhase()) : null;

        return dragonPhase;
    }

    /** {@link #dragonChangePhase} が決めた段階(取り消しは null)。 */
    private static net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> dragonPhase;

    /** 決めた段階で setPhase を呼び直す(取り消しなら何もしない)。 */
    public static void dragonPhaseRedirected(
            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager manager) {
        final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> phase = dragonPhase;
        dragonPhase = null;

        if (phase != null) {
            dragonSetPhaseAgain(manager, phase);
        }
    }

    /** プラグインが変えた段階で setPhase を呼び直す。中では発火しない。 */
    public static void dragonSetPhaseAgain(
            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager manager,
            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> phase) {
        dragonPhaseAgain = true;

        try {
            manager.setPhase(phase);
        } finally {
            dragonPhaseAgain = false;
        }
    }

    /**
     * WitchReadyPotionEvent。飲むポーションを手に持たせた直後。
     *
     * @return 持ち替える物(取り消しなら空)。登録が無ければ null
     */
    public static ItemStack witchReadyPotion(final net.minecraft.world.entity.monster.Witch witch,
                                             final ItemStack potion) {
        if (!listening(com.destroystokyo.paper.event.entity.WitchReadyPotionEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.handleWitchReadyPotionEvent(witch, potion);
    }

    /**
     * PhantomPreSpawnEvent。群れの 1 体を作る直前。
     *
     * @return 0 は作る、1 はこの 1 体を飛ばす、2 は群れの残りもやめる(shouldAbortSpawn)
     */
    public static int phantomPreSpawn(final ServerLevel level, final net.minecraft.core.BlockPos pos,
                                      final ServerPlayer player) {
        phantomAbort = false;

        if (!listening(com.destroystokyo.paper.event.entity.PhantomPreSpawnEvent.getHandlerList())) {
            return 0;
        }

        final com.destroystokyo.paper.event.entity.PhantomPreSpawnEvent event =
                new com.destroystokyo.paper.event.entity.PhantomPreSpawnEvent(
                        org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level), player.getBukkitEntity(),
                        org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL);

        if (event.callEvent()) {
            return 0;
        }

        phantomAbort = event.shouldAbortSpawn();

        return 1;
    }

    /** 直前の {@link #phantomPreSpawn} が群れの残りもやめさせたか。 */
    private static boolean phantomAbort;

    /** 群れの残りもやめるか(shouldAbortSpawn)。 */
    public static boolean phantomAbort() {
        return phantomAbort;
    }

    /** 卵が割れたときのイベント(PlayerEggThrowEvent か ThrownEggHatchEvent)に登録があるか。 */
    public static boolean eggHatchListening() {
        return listening(org.bukkit.event.player.PlayerEggThrowEvent.getHandlerList())
                || listening(com.destroystokyo.paper.event.entity.ThrownEggHatchEvent.getHandlerList());
    }

    /**
     * 卵が割れたとき、Paper と同じ手順で孵す({@link #eggHatchListening} のときだけ。vanilla の本体は飛ばす)。
     *
     * <p>孵るかを引き、数は孵らないときも引く。投げたのがプレイヤーなら PlayerEggThrowEvent、
     * 続けて ThrownEggHatchEvent を出し、受け取った種類と数で生む。生むときの理由は EGG。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownEgg.java.patch
     */
    public static void eggHit(final net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg egg) {
        final net.minecraft.util.RandomSource random = egg.getRandom();
        boolean hatching = random.nextInt(8) == 0;
        int count = 1;

        if (random.nextInt(32) == 0) {
            count = 4;
        }

        if (!hatching) {
            count = 0;
        }

        org.bukkit.entity.EntityType hatchingType = org.bukkit.entity.EntityType.CHICKEN;

        if (egg.getOwner() instanceof ServerPlayer shooter) {
            final org.bukkit.event.player.PlayerEggThrowEvent event = new org.bukkit.event.player.PlayerEggThrowEvent(
                    shooter.getBukkitEntity(), (org.bukkit.entity.Egg) egg.getBukkitEntity(), hatching, (byte) count,
                    hatchingType);
            event.callEvent();
            hatching = event.isHatching();
            count = hatching ? event.getNumHatches() : 0;
            hatchingType = event.getHatchingType();
        }

        final com.destroystokyo.paper.event.entity.ThrownEggHatchEvent event =
                new com.destroystokyo.paper.event.entity.ThrownEggHatchEvent(
                        (org.bukkit.entity.Egg) egg.getBukkitEntity(), hatching, (byte) count, hatchingType);
        event.callEvent();
        hatching = event.isHatching();
        count = hatching ? event.getNumHatches() : 0;
        hatchingType = event.getHatchingType();

        final net.minecraft.world.entity.EntityType<?> type =
                org.bukkit.craftbukkit.entity.CraftEntityType.bukkitToMinecraft(hatchingType);
        final net.minecraft.world.entity.EntityDimensions zero =
                net.minecraft.world.entity.EntityDimensions.fixed(0.0F, 0.0F);

        for (int i = 0; i < count; i++) {
            final Entity chick = type.create(egg.level(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

            if (chick == null) {
                continue;
            }

            if (chick.getBukkitEntity() instanceof org.bukkit.entity.Ageable ageable) {
                ageable.setBaby();
            }

            chick.snapTo(egg.getX(), egg.getY(), egg.getZ(), egg.getYRot(), 0.0F);

            if (chick instanceof net.minecraft.world.entity.animal.chicken.Chicken chicken) {
                java.util.Optional.ofNullable(egg.getItem().get(net.minecraft.core.component.DataComponents.CHICKEN_VARIANT))
                        .ifPresent(chicken::setVariant);
            }

            if (!chick.fudgePositionAfterSizeChange(zero)) {
                break;
            }

            chick.spawnReason = org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.EGG;
            egg.level().addFreshEntity(chick);
        }
    }

    /**
     * LingeringPotionSplashEvent。残留ポーションの雲を置く直前。
     *
     * @return 雲を置いてよいか
     */
    public static boolean lingeringSplash(
            final net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion potion,
            final HitResult hit, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.LingeringPotionSplashEvent event =
                CraftEventFactory.callLingeringPotionSplashEvent(potion, hit, cloud);

        return !event.isCancelled() && !cloud.isRemoved();
    }

    /**
     * VehicleEnterEvent と EntityMountEvent。乗れると決まった直後。Paper と同じく世界の生成中
     * (valid でない)は出さない。
     *
     * @return 乗ってよいか
     */
    public static boolean mount(final Entity entity, final Entity vehicle) {
        if (!entity.valid) {
            return true;
        }

        if (entity instanceof LivingEntity entered
                && listening(org.bukkit.event.vehicle.VehicleEnterEvent.getHandlerList())
                && vehicle.getBukkitEntity() instanceof org.bukkit.entity.Vehicle bukkitVehicle
                && !new org.bukkit.event.vehicle.VehicleEnterEvent(bukkitVehicle, entered.getBukkitEntity()).callEvent()) {
            return false;
        }

        if (!listening(org.bukkit.event.entity.EntityMountEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityMountEvent(entity.getBukkitEntity(), vehicle.getBukkitEntity())
                .callEvent();
    }

    /**
     * VehicleExitEvent と EntityDismountEvent。乗り物から外す直前。Paper と同じく世界の生成中は出さず、
     * プラグインが別の乗り物に乗せ替えたら(乗り物が変わったら)取り消しと同じに扱う。
     *
     * @return 降りてよいか
     */
    public static boolean dismount(final Entity passenger, final Entity vehicle) {
        if (!passenger.valid) {
            return true;
        }

        if (passenger instanceof LivingEntity exited
                && listening(org.bukkit.event.vehicle.VehicleExitEvent.getHandlerList())
                && vehicle.getBukkitEntity() instanceof org.bukkit.entity.Vehicle bukkitVehicle) {
            final org.bukkit.event.vehicle.VehicleExitEvent event =
                    new org.bukkit.event.vehicle.VehicleExitEvent(bukkitVehicle, exited.getBukkitEntity(), true);
            event.callEvent();

            if (event.isCancelled() || passenger.getVehicle() != vehicle) {
                return false;
            }
        }

        if (!listening(org.bukkit.event.entity.EntityDismountEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityDismountEvent(passenger.getBukkitEntity(), vehicle.getBukkitEntity(),
                true).callEvent();
    }

    /** VehicleBlockCollisionEvent。乗り物が横に壁へ当たったとき。当たったブロックの決め方は Paper と同じ。 */
    public static void vehicleBlockCollision(final Entity entity, final net.minecraft.world.phys.Vec3 wanted,
                                            final net.minecraft.world.phys.Vec3 moved) {
        if (!listening(org.bukkit.event.vehicle.VehicleBlockCollisionEvent.getHandlerList())
                || !(entity.getBukkitEntity() instanceof org.bukkit.entity.Vehicle vehicle)) {
            return;
        }

        org.bukkit.block.Block block = entity.level().getWorld().getBlockAt(
                Mth.floor(entity.getX()), Mth.floor(entity.getY()), Mth.floor(entity.getZ()));

        if (wanted.x > moved.x) {
            block = block.getRelative(org.bukkit.block.BlockFace.EAST);
        } else if (wanted.x < moved.x) {
            block = block.getRelative(org.bukkit.block.BlockFace.WEST);
        } else if (wanted.z > moved.z) {
            block = block.getRelative(org.bukkit.block.BlockFace.SOUTH);
        } else if (wanted.z < moved.z) {
            block = block.getRelative(org.bukkit.block.BlockFace.NORTH);
        }

        if (block.getType().isAir()) {
            return;
        }

        new org.bukkit.event.vehicle.VehicleBlockCollisionEvent(vehicle, block,
                org.bukkit.craftbukkit.util.CraftVector.toBukkit(wanted)).callEvent();
    }

    /** {@link #entityTeleport} が作り直した行き先で teleport を呼び直している個体。呼び直しでは出さない。 */
    private static Entity entityTeleportAgain;

    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外のテレポートの直前。Paper と同じく、門から出るときだけ EntityPortalExitEvent も出し、
     * その取り消しはテレポートを止めずに位置と速度を元へ戻す(Paper の古い癖)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch
     *   (teleport(TeleportTransition))
     *
     * @return 行き先。取り消されたら null。変わらなければ渡されたもの
     */
    public static net.minecraft.world.level.portal.TeleportTransition entityTeleport(
            final Entity entity, final net.minecraft.world.level.portal.TeleportTransition transition) {
        if (entityTeleportAgain == entity) {
            entityTeleportAgain = null;
            return transition;
        }

        final boolean teleportListened = listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList());
        final boolean exitListened = entity.portalProcess != null
                && listening(org.bukkit.event.entity.EntityPortalExitEvent.getHandlerList());

        if (!teleportListened && !exitListened) {
            return transition;
        }

        final net.minecraft.world.entity.PositionMoveRotation absolute =
                net.minecraft.world.entity.PositionMoveRotation.calculateAbsolute(
                        net.minecraft.world.entity.PositionMoveRotation.of(entity),
                        net.minecraft.world.entity.PositionMoveRotation.of(transition), transition.relatives());
        net.minecraft.world.phys.Vec3 velocity = absolute.deltaMovement();
        org.bukkit.Location to = org.bukkit.craftbukkit.util.CraftLocation.toBukkit(absolute.position(),
                transition.newLevel(), absolute.yRot(), absolute.xRot());
        boolean changed = false;

        if (teleportListened) {
            final org.bukkit.event.entity.EntityTeleportEvent event;

            if (entity.portalProcess != null
                    && entity.portalProcess.isSamePortal((net.minecraft.world.level.block.EndGatewayBlock) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                    && entity.level().getBlockEntity(entity.portalProcess.getEntryPosition())
                            instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
                event = new com.destroystokyo.paper.event.entity.EntityTeleportEndGatewayEvent(entity.getBukkitEntity(),
                        entity.getBukkitEntity().getLocation(), to,
                        new org.bukkit.craftbukkit.block.CraftEndGateway(to.getWorld(), gateway, true));
                event.callEvent();
            } else {
                event = CraftEventFactory.callEntityTeleportEvent(entity, to);
            }

            if (event.isCancelled() || event.getTo() == null) {
                entityTeleportResult = null;
                return null;
            }

            if (!to.equals(event.getTo())) {
                to = event.getTo();
                velocity = net.minecraft.world.phys.Vec3.ZERO;
                changed = true;
            }
        }

        if (entity.portalProcess != null && listening(org.bukkit.event.entity.EntityPortalExitEvent.getHandlerList())) {
            final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();
            final org.bukkit.util.Vector before = bukkit.getVelocity();
            final org.bukkit.util.Vector after = org.bukkit.craftbukkit.util.CraftVector.toBukkit(velocity);
            final org.bukkit.event.entity.EntityPortalExitEvent event = new org.bukkit.event.entity.EntityPortalExitEvent(
                    bukkit, bukkit.getLocation(), to.clone(), before, after);
            event.callEvent();

            if (event.isCancelled() || !to.equals(event.getTo()) || !after.equals(event.getAfter())) {
                if (event.isCancelled() || event.getTo() == null) {
                    final org.bukkit.World world = to.getWorld();
                    to = event.getFrom().clone();
                    to.setWorld(world);
                    velocity = org.bukkit.craftbukkit.util.CraftVector.toVec3(event.getBefore());
                } else {
                    to = event.getTo().clone();
                    velocity = org.bukkit.craftbukkit.util.CraftVector.toVec3(event.getAfter());
                }

                changed = true;
            }
        }

        if (entity.isRemoved()) {
            entityTeleportResult = null;
            return null;
        }

        if (!changed) {
            return transition;
        }

        entityTeleportAgain = entity;
        entityTeleportResult = new net.minecraft.world.level.portal.TeleportTransition(
                ((org.bukkit.craftbukkit.CraftWorld) to.getWorld()).getHandle(),
                org.bukkit.craftbukkit.util.CraftLocation.toVec3(to), velocity, to.getYaw(), to.getPitch(),
                transition.missingRespawnBlock(), transition.asPassenger(), java.util.Set.of(),
                transition.postTeleportTransition());

        return entityTeleportResult;
    }

    /** {@link #entityTeleport} が渡されたものと違う値を返したときに呼ぶ。取り消しなら null、変わったなら呼び直した結果。 */
    public static Entity entityTeleportRedirected(final Entity entity) {
        final net.minecraft.world.level.portal.TeleportTransition changed = entityTeleportResult;
        entityTeleportResult = null;

        return changed == null ? null : entity.teleport(changed);
    }

    /** {@link #entityTeleport} が決めた行き先(取り消しは null)。 */
    private static net.minecraft.world.level.portal.TeleportTransition entityTeleportResult;

    /** EntityAddToWorldEvent。エンティティが世界の追跡に入った直後(valid を立てたあと)。 */
    public static void addToWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityAddToWorldEvent(entity.getBukkitEntity(), level.getWorld())
                .callEvent();
    }

    /** EntityRemoveFromWorldEvent。エンティティが世界の追跡から出た直後。 */
    public static void removeFromWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent(entity.getBukkitEntity(), level.getWorld())
                .callEvent();
    }

    /**
     * EntitiesLoadEvent。チャンクのエンティティを読み込んで並べた直後。Paper と同じく、そのチャンクに
     * 今いるエンティティ(読み込んだもののうち消えていないもの)を渡す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/entity/PersistentEntitySectionManager.java.patch
     */
    public static void entitiesLoaded(final net.minecraft.world.level.entity.EntityPersistentStorage<?> storage,
                                      final net.minecraft.world.level.entity.ChunkEntities<?> loaded) {
        if (!(storage instanceof net.minecraft.world.level.chunk.storage.EntityStorage entityStorage)
                || !listening(org.bukkit.event.world.EntitiesLoadEvent.getHandlerList())) {
            return;
        }

        final List<Entity> entities = new ArrayList<>();

        loaded.getEntities().forEach(one -> {
            if (one instanceof Entity entity && !entity.isRemoved()) {
                entities.add(entity);
            }
        });

        CraftEventFactory.callEntitiesLoadEvent(entityStorage.level, loaded.getPos(), entities);
    }

    /** チャンクの読み捨てで、エンティティを書き出している最中か(自動保存では EntitiesUnloadEvent を出さない)。 */
    private static boolean entitiesUnloading;

    /** 読み捨ての書き出しの前後で印を立てる。 */
    public static void entitiesUnloading(final boolean unloading) {
        entitiesUnloading = unloading;
    }

    /** EntitiesUnloadEvent。読み捨てで、チャンクのエンティティを書き出す直前。 */
    public static void entitiesUnload(final net.minecraft.world.level.entity.EntityPersistentStorage<?> storage,
                                      final long chunkPos, final List<?> saved) {
        if (!entitiesUnloading
                || !(storage instanceof net.minecraft.world.level.chunk.storage.EntityStorage entityStorage)
                || !listening(org.bukkit.event.world.EntitiesUnloadEvent.getHandlerList())) {
            return;
        }

        final List<Entity> entities = new ArrayList<>();

        for (final Object one : saved) {
            entities.add((Entity) one);
        }

        CraftEventFactory.callEntitiesUnloadEvent(entityStorage.level,
                net.minecraft.world.level.ChunkPos.unpack(chunkPos), entities);
    }

    /**
     * RaidFinishEvent。襲撃が勝ちか負けで終わったとき。勝った人は村の英雄のうち、観戦でないプレイヤー。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/raid/Raid.java.patch
     */
    public static void raidFinish(final ServerLevel level, final net.minecraft.world.entity.raid.Raid raid,
                                  final java.util.Set<java.util.UUID> heroes) {
        if (!listening(org.bukkit.event.raid.RaidFinishEvent.getHandlerList())) {
            return;
        }

        final List<org.bukkit.entity.Player> winners = new ArrayList<>();

        for (final java.util.UUID id : heroes) {
            if (level.getEntity(id) instanceof ServerPlayer player && !player.isSpectator()) {
                winners.add(player.getBukkitEntity());
            }
        }

        CraftEventFactory.callRaidFinishEvent(level, raid, winners);
    }

    /** RaidSpawnWaveEvent。襲撃の波を湧かせ終えた直後。 */
    public static void raidSpawnWave(final ServerLevel level, final net.minecraft.world.entity.raid.Raid raid,
                                     final net.minecraft.world.entity.raid.Raider leader,
                                     final Set<net.minecraft.world.entity.raid.Raider> raiders) {
        if (leader == null || raiders == null
                || !listening(org.bukkit.event.raid.RaidSpawnWaveEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callRaidSpawnWaveEvent(level, raid, leader, raiders);
    }

    /** EntityZapEvent に載せる雷(thunderHit が convertTo を呼ぶ前に置く)。 */
    private static LightningBolt zapBy;

    /** 変換の仕上げの中で取り消された、変換後の個体(Mob.convertTo が見て null を返す)。 */
    private static Entity conversionCancelled;

    /** 村人を打った雷を置く。 */
    public static void zapBy(final LightningBolt lightning) {
        zapBy = lightning;
    }

    /**
     * EntityZapEvent。雷に打たれた村人が魔女に変わるとき(魔女を作った直後、仕上げる前)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/npc/villager/Villager.java.patch(thunderHit)
     *
     * @return 変わってよいか。取り消されたら false で、変換も止める印を付ける
     */
    public static boolean zap(final Entity villager, final Entity witch) {
        final LightningBolt lightning = zapBy;
        zapBy = null;

        if (lightning == null || !listening(com.destroystokyo.paper.event.entity.EntityZapEvent.getHandlerList())) {
            return true;
        }

        if (!CraftEventFactory.callEntityZapEvent(villager, lightning, witch).isCancelled()) {
            return true;
        }

        conversionCancelled = witch;

        return false;
    }

    /** 変換の仕上げの中で取り消されたか(読んだら消す)。 */
    public static boolean conversionCancelled(final Entity converted) {
        if (conversionCancelled != converted) {
            return false;
        }

        conversionCancelled = null;

        return true;
    }

    /** {@link #wardenAngerAgain} で increaseAngerAt を呼び直している最中か。 */
    private static boolean wardenAngerAgain;

    /**
     * WardenAngerChangeEvent。ウォーデンの怒りを足す直前。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/monster/warden/Warden.java.patch
     *
     * @return 足す量(プラグインが変えた怒りから引いたもの)。取り消されたら {@code Integer.MIN_VALUE}
     */
    public static int wardenAnger(final net.minecraft.world.entity.monster.warden.Warden warden, final Entity entity,
                                  final int activeAnger, final int amount) {
        if (wardenAngerAgain || entity == null
                || !listening(io.papermc.paper.event.entity.WardenAngerChangeEvent.getHandlerList())) {
            return amount;
        }

        final io.papermc.paper.event.entity.WardenAngerChangeEvent event = new io.papermc.paper.event.entity.WardenAngerChangeEvent(
                (org.bukkit.entity.Warden) warden.getBukkitEntity(), entity.getBukkitEntity(), activeAnger,
                Math.min(150, activeAnger + amount));

        wardenAmount = event.callEvent() ? event.getNewAnger() - activeAnger : Integer.MIN_VALUE;

        return wardenAmount;
    }

    /** {@link #wardenAnger} が渡された量と違う値を返したときに呼ぶ。取り消しなら何もしない。 */
    public static void wardenAngerRedirected(final net.minecraft.world.entity.monster.warden.Warden warden,
                                             final Entity entity, final boolean playSound) {
        if (wardenAmount != Integer.MIN_VALUE) {
            wardenAngerAgain(warden, entity, wardenAmount, playSound);
        }
    }

    /** {@link #wardenAnger} が決めた量(取り消しは Integer.MIN_VALUE)。 */
    private static int wardenAmount;

    /** プラグインが変えた量で increaseAngerAt を呼び直す(中では出さない)。 */
    public static void wardenAngerAgain(final net.minecraft.world.entity.monster.warden.Warden warden, final Entity entity,
                                        final int amount, final boolean playSound) {
        wardenAngerAgain = true;

        try {
            warden.increaseAngerAt(entity, amount, playSound);
        } finally {
            wardenAngerAgain = false;
        }
    }

    /** EntityPathfindEvent に載せる追う相手(createPath(Entity, int) の頭で置く)。 */
    private static Entity pathfindTarget;

    /** 呼び直した createPath では出さない。 */
    private static boolean pathfindAgain;

    /** 追う相手を置く。 */
    public static void pathfindTarget(final Entity target) {
        pathfindTarget = target;
    }

    /**
     * EntityPathfindEvent。道を引く直前。行き先ごとに出し、取り消された行き先を外す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/ai/navigation/PathNavigation.java.patch
     *
     * @return 行き先の集まり。外れたものがあれば残りの写し(空なら道を引かない)、無ければ渡されたもの
     */
    public static Set<net.minecraft.core.BlockPos> pathfind(final Mob mob, final Set<net.minecraft.core.BlockPos> targets) {
        final Entity target = pathfindTarget;
        pathfindTarget = null;

        if (pathfindAgain) {
            pathfindAgain = false;
            return targets;
        }

        if (!listening(com.destroystokyo.paper.event.entity.EntityPathfindEvent.getHandlerList())) {
            return targets;
        }

        Set<net.minecraft.core.BlockPos> kept = targets;

        for (final net.minecraft.core.BlockPos pos : targets) {
            if (!new com.destroystokyo.paper.event.entity.EntityPathfindEvent(mob.getBukkitEntity(),
                    org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, mob.level()),
                    target == null ? null : target.getBukkitEntity()).callEvent()) {
                if (kept == targets) {
                    kept = new HashSet<>(targets);
                }

                kept.remove(pos);
            }
        }

        if (kept != targets) {
            pathfindChanged = kept;
            pathfindAgain = !kept.isEmpty();
        }

        return kept;
    }

    /** {@link #pathfind} が行き先を外したあと、残りがあるか。 */
    public static boolean pathfindLeft() {
        return pathfindChanged != null && !pathfindChanged.isEmpty();
    }

    /** {@link #pathfind} が残した行き先(読んだら消す)。 */
    public static Set<net.minecraft.core.BlockPos> pathfindTargets() {
        final Set<net.minecraft.core.BlockPos> left = pathfindChanged;
        pathfindChanged = null;
        return left;
    }

    /** {@link #pathfind} が外したあとの行き先。 */
    private static Set<net.minecraft.core.BlockPos> pathfindChanged;

    /**
     * EntityPotentSulfurLaunchEvent。硫黄の間欠泉がエンティティを打ち上げる直前(知らせるだけ)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/level/block/entity/PotentSulfurBlockEntity.java.patch
     */
    public static void potentSulfurLaunch(final Entity entity, final net.minecraft.world.level.Level level,
                                          final net.minecraft.core.BlockPos pos, final net.minecraft.core.BlockPos source) {
        if (!listening(io.papermc.paper.event.entity.EntityPotentSulfurLaunchEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.entity.EntityPotentSulfurLaunchEvent(entity.getBukkitEntity(),
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(source, level.getWorld()),
                org.bukkit.craftbukkit.util.CraftVector.toBukkit(new net.minecraft.world.phys.Vec3(0.0, 0.2F, 0.0))).callEvent();
    }

    /** {@link #projectileHit} で preHitTargetOrDeflectSelf へ渡している最中の投射物(中から呼び直された命中では渡さない)。 */
    private static Entity projectileHitting;

    /** 命中を preHitTargetOrDeflectSelf へ渡すか(ProjectileHitEvent に登録があり、呼び直しの中でない)。 */
    public static boolean projectileHitListening(final net.minecraft.world.entity.projectile.Projectile projectile) {
        return projectileHitting != projectile && listening(org.bukkit.event.entity.ProjectileHitEvent.getHandlerList());
    }

    /**
     * ProjectileHitEvent。投射物が何かに当たる直前。Paper の preHitTargetOrDeflectSelf(shim が写した本体)を呼ぶ。
     * 本体は発火して hitCancelled を置き、エンティティへの命中が取り消されなければ hitTargetOrDeflectSelf を呼び直す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/projectile/Projectile.java.patch
     */
    public static net.minecraft.world.entity.projectile.ProjectileDeflection projectileHit(
            final net.minecraft.world.entity.projectile.Projectile projectile, final HitResult hitResult) {
        projectileHitting = projectile;

        try {
            return projectile.preHitTargetOrDeflectSelf(hitResult);
        } finally {
            projectileHitting = null;
        }
    }

    /** ブロックへの命中が取り消されたか(取り消されたら onHitBlock でブロックの onProjectileHit を呼ばない)。 */
    public static boolean projectileHitCancelled(final net.minecraft.world.entity.projectile.Projectile projectile) {
        return listening(org.bukkit.event.entity.ProjectileHitEvent.getHandlerList()) && projectile.shifuHitCancelled();
    }

    // ------------------------------------------------------------ ノックバック

    /** {@link #knockback} の答え: vanilla の書き換えへ進む / 書き換えない / {@link #knockbackReplacement} を足して書く。 */
    public static final int KNOCK_VANILLA = 0;
    public static final int KNOCK_KEEP = 1;
    public static final int KNOCK_REPLACE = 2;

    private static LivingEntity knockTarget;
    private static Entity knockAttacker;
    private static io.papermc.paper.event.entity.EntityKnockbackEvent.Cause knockCause;
    private static LivingEntity takenTarget;
    private static Entity takenAttacker;
    private static io.papermc.paper.event.entity.EntityKnockbackEvent.Cause takenCause;
    private static net.minecraft.world.phys.Vec3 knockReplacement;

    /**
     * knockback を呼ぶ直前に、押す相手・攻撃者・理由を控える(Paper が knockback に足した引数の代わり)。
     * 控えは次の {@link #knockbackTake} が 1 度だけ受け取る。
     */
    public static void knockbackBy(final LivingEntity target, final Entity attacker,
                                   final io.papermc.paper.event.entity.EntityKnockbackEvent.Cause cause) {
        knockTarget = target;
        knockAttacker = attacker;
        knockCause = cause;
    }

    /** knockback の頭。控えた相手が自分なら受け取り、違えば理由は UNKNOWN。控えはここで消す。 */
    public static void knockbackTake(final LivingEntity entity) {
        final boolean mine = knockTarget == entity;
        takenTarget = entity;
        takenAttacker = mine ? knockAttacker : null;
        takenCause = mine && knockCause != null ? knockCause : io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.UNKNOWN;
        knockTarget = null;
        knockAttacker = null;
        knockCause = null;
    }

    /**
     * EntityKnockbackEvent / EntityKnockbackByEntityEvent(と Bukkit の古い EntityKnockbackEvent)。knockback が速度を書き換える直前。
     * 攻撃者がいれば ByEntity の方になる(Paper の callEntityKnockbackEvent と同じ)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch(knockback)、
     * org/bukkit/craftbukkit/event/CraftEventFactory.java(callEntityKnockbackEvent)
     *
     * @return KNOCK_VANILLA・KNOCK_KEEP(取り消し)・KNOCK_REPLACE(変えられた)
     */
    public static int knockback(final LivingEntity entity, final double power, final double x, final double y, final double z) {
        final Entity attacker = takenTarget == entity ? takenAttacker : null;
        final io.papermc.paper.event.entity.EntityKnockbackEvent.Cause cause = takenTarget == entity && takenCause != null
                ? takenCause : io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.UNKNOWN;
        takenTarget = null;
        takenAttacker = null;
        takenCause = null;

        if (!listening(io.papermc.paper.event.entity.EntityKnockbackEvent.getHandlerList())
                && !listening(org.bukkit.event.entity.EntityKnockbackEvent.getHandlerList())) {
            return KNOCK_VANILLA;
        }

        final io.papermc.paper.event.entity.EntityKnockbackEvent event = CraftEventFactory.callEntityKnockbackEvent(
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) entity.getBukkitEntity(), attacker, attacker, cause, power, new net.minecraft.world.phys.Vec3(x, y, z));

        if (event.isCancelled()) {
            return KNOCK_KEEP;
        }

        final org.bukkit.util.Vector result = event.getKnockback();
        if (result.getX() == x && result.getY() == y && result.getZ() == z) {
            return KNOCK_VANILLA;
        }

        knockReplacement = new net.minecraft.world.phys.Vec3(result.getX(), result.getY(), result.getZ());
        return KNOCK_REPLACE;
    }

    /** {@link #knockback} が KNOCK_REPLACE を返したときの、今の速度に足す量。 */
    public static net.minecraft.world.phys.Vec3 knockbackReplacement() {
        final net.minecraft.world.phys.Vec3 value = knockReplacement;
        knockReplacement = null;
        return value;
    }

    /**
     * 力が 0 以下のノックバック。vanilla は何もしないが、Paper は力が 0 以下でも速度を計算して EntityKnockbackEvent を出し、
     * 取り消されなければその速度にする。登録があるときだけ Paper と同じことをする。knockback の、力を見る if の前で呼ぶ。
     *
     * <p>読んだ位置: paper-server@e415f5e030 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch(Paper 26.3)(knockback)
     */
    public static void knockbackNonPositive(final LivingEntity entity, final double strength, double x, double z) {
        if (strength > 0.0 || (!listening(io.papermc.paper.event.entity.EntityKnockbackEvent.getHandlerList())
                    && !listening(org.bukkit.event.entity.EntityKnockbackEvent.getHandlerList()))) {
            return;
        }

        final net.minecraft.world.phys.Vec3 current = entity.getDeltaMovement();
        while (x * x + z * z < 1.0E-5F) {
            x = (entity.getRandom().nextDouble() - entity.getRandom().nextDouble()) * 0.01;
            z = (entity.getRandom().nextDouble() - entity.getRandom().nextDouble()) * 0.01;
        }

        final net.minecraft.world.phys.Vec3 push = new net.minecraft.world.phys.Vec3(x, 0.0, z).normalize().scale(strength);
        final double fx = current.x / 2.0 - push.x;
        final double fy = entity.onGround() ? Math.min(0.4, current.y / 2.0 + strength) : current.y;
        final double fz = current.z / 2.0 - push.z;
        final int result = knockback(entity, strength, fx - current.x, fy - current.y, fz - current.z);
        if (result == KNOCK_KEEP) {
            return;
        }

        entity.needsSync = true;
        entity.setDeltaMovement(result == KNOCK_REPLACE ? current.add(knockbackReplacement()) : new net.minecraft.world.phys.Vec3(fx, fy, fz));
    }

    /**
     * ExplosionPrimeEvent(TNT 付きトロッコ)。登録が無ければ乱数を引かずに null を返す(vanilla が explode の引数で引く)。
     * 登録があれば Paper と同じく、半径を vanilla と同じ式で 1 度だけ引いて決め、火は isIncendiary で出す。
     * 呼ぶ側は vanilla の行を通らずにイベントの半径と火で爆発させるので、乱数を引くのは 1 度だけ。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/vehicle/minecart/MinecartTNT.java.patch:39(イベントを作る)、:58(イベントの半径と火で爆発させる)
     */
    public static ExplosionPrimeEvent minecartPrime(final net.minecraft.world.entity.vehicle.minecart.MinecartTNT cart, final double speed) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(cart.getBukkitEntity(),
                (float)(cart.explosionPowerBase + cart.explosionSpeedFactor * cart.getRandom().nextDouble() * 1.5 * speed), cart.isIncendiary);
        event.callEvent();
        return event;
    }

    /**
     * {@link #explosionPrime} の結果から、vanilla の爆発をそのまま呼ぶか(登録が無くイベントを出さなかったか)。
     * 規則の条件を発火の呼び出しだけで組むためのもの。
     */
    public static boolean primeVanilla(final ExplosionPrimeEvent event) {
        return event == null;
    }

    /** {@link #tntPrime} が出したイベントと、それを出した TNT。{@link #takeTntPrime} が受け取って空にする。 */
    private static ExplosionPrimeEvent tntPrimeEvent;
    private static net.minecraft.world.entity.Entity tntPrimeEntity;

    /**
     * ExplosionPrimeEvent(TNT)。{@code PrimedTnt.tick} の、導火線が尽きて TNT を消す行の前で呼ぶ。
     * Paper は TNT を消す前に explode を呼び、Explosive の値(TNTPrimed の setYield / setIsIncendiary が書く欄)で出す。
     * Shifu は vanilla の順(消してから explode)を変えないので、イベントだけ消す前に出して控え、
     * {@code PrimedTnt.explode} が {@link #takeTntPrime} で受け取る。vanilla が爆発させない(サーバー側でない、または tntExplodes が false)ときは出さない。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/item/PrimedTnt.java.patch:61(tick で explode の後ろへ動かした discard)、:81(explode の callExplosionPrimeEvent)
     */
    public static void tntPrime(final net.minecraft.world.entity.Entity tnt) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return;
        }

        if (!(tnt.level() instanceof net.minecraft.server.level.ServerLevel shifuLevel && shifuLevel.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.TNT_EXPLODES))) {
            return;
        }

        final ExplosionPrimeEvent event = new ExplosionPrimeEvent((org.bukkit.entity.Explosive) tnt.getBukkitEntity());
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        tntPrimeEvent = event;
        tntPrimeEntity = tnt;
    }

    /** {@link #tntPrime} がこの TNT で控えたイベント。控えが無ければ null(vanilla の explode がそのまま走る)。 */
    public static ExplosionPrimeEvent takeTntPrime(final net.minecraft.world.entity.Entity tnt) {
        if (tntPrimeEntity != tnt) {
            return null;
        }

        final ExplosionPrimeEvent event = tntPrimeEvent;
        tntPrimeEvent = null;
        tntPrimeEntity = null;
        return event;
    }

    public static boolean listeningTarget() {
        return org.bukkit.event.entity.EntityTargetEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    /**
     * EntityTargetLivingEntityEvent(TEMPT)。TemptGoal が近くのプレイヤーを見つけたとき。
     *
     * @param tempt 出すか(1.16.5 以下は餌を持っているときだけ)
     * @return 受け直す相手。取り消されたら null。相手がプレイヤーでなければ元のプレイヤー
     */
    public static net.minecraft.world.entity.player.Player temptTarget(final net.minecraft.world.entity.Mob mob,
                                                                      final net.minecraft.world.entity.player.Player player,
                                                                      final boolean tempt) {
        if (player == null || !tempt) {
            return player;
        }

        final org.bukkit.event.entity.EntityTargetLivingEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory
            .callEntityTargetLivingEvent(mob, player, org.bukkit.event.entity.EntityTargetEvent.TargetReason.TEMPT);
        if (event.isCancelled() || event.getTarget() == null) {
            return null;
        }

        final net.minecraft.world.entity.Entity target = ((org.bukkit.craftbukkit.entity.CraftEntity) event.getTarget()).getHandle();
        return target instanceof net.minecraft.world.entity.player.Player ? (net.minecraft.world.entity.player.Player) target : player;
    }

    /** {@link #mobTarget} が、登録があって前と同じ相手を入れ直すのを見たか。次の {@link #targetNotSet} が受け取って消す。 */
    private static boolean targetSame;

    /**
     * エンダーマンの setTarget で、super.setTarget のあと。入った相手が引数と違えば true(本体を走らせない)。
     * EntityTargetEvent が取り消されたときと、相手が替えられたとき(替えた相手での本体は {@link #mobTarget} の中の
     * setTarget で済んでいる)。登録が無ければ引数のまま入るので false。
     * 登録があって前と同じ相手を入れ直したときも true(Paper の Mob.setTarget は同じ相手なら false を返し、
     * エンダーマンは本体を走らせない)。
     */
    public static boolean targetNotSet(final net.minecraft.world.entity.Mob mob, final net.minecraft.world.entity.LivingEntity target) {
        if (targetSame) {
            targetSame = false;
            return true;
        }

        return mob.getTargetUnchecked() != target;
    }

    /**
     * EntityPickupItemEvent(村人・アレイが持ち物に入れる)。{@code onItemPickup} の前。
     * CraftBukkit と同じく、持ち物の写しに入れてみた残りの数を載せる(写しは 1 枠ずつ複製する)。
     *
     * @return 拾ってよいか
     */
    public static boolean carrierPickup(final net.minecraft.world.entity.Mob mob, final net.minecraft.world.SimpleContainer inventory,
                                        final net.minecraft.world.entity.item.ItemEntity item, final net.minecraft.world.item.ItemStack stack) {
        final net.minecraft.world.SimpleContainer copy = new net.minecraft.world.SimpleContainer(inventory.getContainerSize());

        for (int i = 0; i < inventory.getContainerSize(); i++) {
            copy.setItem(i, inventory.getItem(i).copy());
        }

        final net.minecraft.world.item.ItemStack remaining = copy.addItem(stack);
        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityPickupItemEvent(mob, item, remaining.getCount(), false).isCancelled();
    }

    /**
     * EntityDamageEvent(落ちているアイテムが傷つく)。{@code ItemEntity} の markHurt の前。
     *
     * @return 取り消されたか
     */
    public static boolean itemEntityDamage(final Entity item, final net.minecraft.world.damagesource.DamageSource source,
                                           final float damage) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return false;
        }

        return CraftEventFactory.handleNonLivingEntityDamageEvent(item, source, damage);
    }

    /**
     * EntityTeleportEvent と PlayerTeleportEvent(randomTeleport。エンダーマン、コーラスフルーツを食べた生き物とプレイヤーなど)。
     * checkPositionAndTeleport で行き先を確かめたあと、移す直前。元の位置は Paper と同じく oldPosition。
     * プレイヤーは {@link ShifuEvents#randomTeleportPlayer} が PlayerTeleportEvent を出す(Paper は connection.teleport(..., 理由) から出す)。
     * 取り消されたら {@link ShifuEvents#chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e03 patches/sources/net/minecraft/world/entity/LivingEntity.java.patch:1875
     *
     * @return 0 は vanilla のまま移す、1 は取り消された(移さずに失敗)、2 はイベントの行き先へ移した
     */
    public static int randomTeleport(final net.minecraft.world.entity.LivingEntity entity, final double x, final double y,
                                     final double z) {
        if (!listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerTeleportEvent.getHandlerList())) {
            return 0;
        }

        if (entity instanceof net.minecraft.server.level.ServerPlayer) {
            return ShifuEvents.randomTeleportPlayer((net.minecraft.server.level.ServerPlayer) entity,
                    entity.getX(), entity.getY(), entity.getZ(), x, y, z, true);
        }

        if (!listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return 0;
        }

        final org.bukkit.event.entity.EntityTeleportEvent event = new org.bukkit.event.entity.EntityTeleportEvent(
                entity.getBukkitEntity(), org.bukkit.craftbukkit.util.CraftLocation.toBukkit(entity.oldPosition(), entity.level()),
                new org.bukkit.Location(entity.level().getWorld(), x, y, z));

        if (!event.callEvent() || event.getTo() == null) {
            ShifuEvents.chorusStop(entity);
            return 1;
        }

        final org.bukkit.Location to = event.getTo();

        if (to.getX() == x && to.getY() == y && to.getZ() == z) {
            return 0;
        }

        entity.teleportTo(to.getX(), to.getY(), to.getZ());
        return 2;
    }

    // ------------------------------------------------------------ 湧きの理由

    /**
     * 世界に足す実体に湧きの理由を置く(CreatureSpawnEvent の理由。Paper は addFreshEntity の引数で渡す)。
     * 乗っている実体にも同じ理由を置く(Paper の addFreshEntityWithPassengers と同じ)。
     */
    public static void spawnReason(final net.minecraft.world.entity.Entity entity,
                                   final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        entity.spawnReason = reason;
        for (final net.minecraft.world.entity.Entity passenger : entity.getIndirectPassengers()) {
            passenger.spawnReason = reason;
        }
    }

    /**
     * 世界に足す実体 1 つだけに湧きの理由を置く(乗っている実体には置かない)。Paper が addFreshEntity(実体, 理由) で渡す所。
     * チキンジョッキーはゾンビが鶏に乗ってから鶏を足すので、{@link #spawnReason} では乗っているゾンビにも MOUNT が付いていた。
     */
    public static void spawnReasonSelf(final net.minecraft.world.entity.Entity entity,
                                       final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        entity.spawnReason = reason;
    }

    /**
     * 参加したプレイヤーの乗り物に湧きの理由 MOUNT を置いて、そのまま返す。Paper は addWithUUID(実体, MOUNT) で渡す。
     * vanilla の addWithUUID の引数をこれで包む(patches/expr/shoulder-mount.rules)。
     */
    public static net.minecraft.world.entity.Entity mountReason(final net.minecraft.world.entity.Entity vehicle) {
        vehicle.spawnReason = org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.MOUNT;
        return vehicle;
    }

    // ------------------------------------------------------------ 肩のオウム

    /** 肩から降ろした実体が CreatureSpawnEvent の取り消しで世界に入らなかったか。{@link #shoulderTag} が受け取って消す。 */
    private static boolean shoulderKept;

    /** 肩から降ろした実体を世界に足した直後。取り消されて消えていれば印を立てる(登録が無ければ立てない)。 */
    public static void shoulderSpawned(final net.minecraft.world.entity.Entity entity) {
        if (spawnCancelled(entity)) {
            shoulderKept = true;
        }
    }

    /**
     * 肩に入れ直す中身。vanilla の {@code new CompoundTag()} を包む。直前に降ろした実体が取り消されていれば
     * 今の肩の中身を返す(同じ値を入れ直すので肩は空にならない。Paper は respawnEntityOnShoulder の成否を見て空にする)。
     * 印が無ければ vanilla の値をそのまま返す。
     */
    public static net.minecraft.nbt.CompoundTag shoulderTag(final net.minecraft.nbt.CompoundTag empty,
                                                            final net.minecraft.nbt.CompoundTag current) {
        if (!shoulderKept) {
            return empty;
        }

        shoulderKept = false;
        return current;
    }

    /**
     * 自然湧きの理由。Paper と同じく、子のヤマネコだけ OCELOT_BABY。型は vanilla のクラスで見る
     * (Paper の NaturalSpawner も同じ。getBukkitEntity は Bukkit の実体を作るので呼ばない)。
     */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason naturalReason(final net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.animal.feline.Ocelot
                && ((net.minecraft.world.entity.animal.feline.Ocelot) entity).isBaby()
                ? org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.OCELOT_BABY
                : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL;
    }

    // ------------------------------------------------------------ 組んだ生き物と巣を出るハチの湧きの取り消し

    /**
     * 登録があって、型のブロックを消すのを追加のあとへ回した照合。{@link #golemCancelled}・{@link #witherBuilt} が受け取って外す。
     * 照合ごとに控えるので、CreatureSpawnEvent の中でプラグインが別のゴーレムやウィザーを組ませても、外側の控えは残る。
     */
    private static final java.util.Set<net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch> patternDeferred =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /**
     * カボチャで組んだゴーレムとウィザーの型のブロックを消すのを、追加のあとへ回すか。vanilla は消してから足すが、Paper は
     * 足してから消す(CreatureSpawnEvent のときに型のブロックが残っていて、取り消されたら何も消さない)。登録があれば照合を
     * 控えて true を返し、vanilla の消す所(ウィザーは進捗の for 文も)を飛ばさせる。ウィザーは 2 か所で呼び、どちらも同じ値を返す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e030 patches/sources/net/minecraft/world/level/block/CarvedPumpkinBlock.java.patch
     * <p>読んだ位置(Paper 26.3): paper-server@e415f5e030 patches/sources/net/minecraft/world/level/block/WitherSkullBlock.java.patch
     */
    public static boolean patternDefer(final net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch match) {
        if (!ShifuEvents.entityAddListening()) {
            return false;
        }

        patternDeferred.add(match);
        return true;
    }

    /**
     * カボチャで組んだゴーレムを足したあと。{@link #patternDefer} でこの照合を回していなければ何もしない(false。vanilla のまま)。
     * 回していて、湧きが CreatureSpawnEvent で取り消されていれば、何も消さずに true(呼び手は進捗と updatePatternBlocks を
     * 飛ばして抜ける。Paper は追加に失敗したら、ブロックを消す前に抜ける)。通っていれば vanilla と同じく型のブロックを消して false。
     */
    public static boolean golemCancelled(final net.minecraft.world.level.Level level,
                                         final net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch match,
                                         final net.minecraft.world.entity.Entity golem) {
        if (!patternDeferred.remove(match)) {
            return false;
        }

        if (spawnCancelled(golem)) {
            return true;
        }

        net.minecraft.world.level.block.CarvedPumpkinBlock.clearPatternBlocks(level, match);
        return false;
    }

    /**
     * ウィザーを足したあと。{@link #patternDefer} でこの照合を回していなければ何もしない(false。vanilla のまま)。
     * 回していて、湧きが CreatureSpawnEvent で取り消されていれば、何も消さずに true(呼び手は updatePatternBlocks を
     * 飛ばして抜ける)。通っていれば vanilla と同じく型のブロックを消し、進捗を付けて false。
     */
    public static boolean witherBuilt(final net.minecraft.world.level.Level level,
                                      final net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch match,
                                      final net.minecraft.world.entity.Entity wither) {
        if (!patternDeferred.remove(match)) {
            return false;
        }

        if (spawnCancelled(wither)) {
            return true;
        }

        net.minecraft.world.level.block.CarvedPumpkinBlock.clearPatternBlocks(level, match);

        for (final net.minecraft.server.level.ServerPlayer player
                : level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, wither.getBoundingBox().inflate(50.0))) {
            net.minecraft.advancements.triggers.CriteriaTriggers.SUMMONED_ENTITY.trigger(player, wither);
        }

        return false;
    }

    /** 巣に蜂蜜を足す前の状態。{@link #hiveReleased} が受け取って消す。 */
    private static net.minecraft.world.level.block.state.BlockState hiveBefore;

    /** 巣を出るハチが蜂蜜を渡す前に、巣の今の状態を控える(登録があるときだけ)。 */
    public static void hiveHoney(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos) {
        if (ShifuEvents.entityAddListening()) {
            hiveBefore = level.getBlockState(pos);
        }
    }

    /**
     * 巣を出るハチを足したあと。湧きが CreatureSpawnEvent で取り消されていれば、vanilla が追加の前に足した蜂蜜を
     * 控えた状態に戻し(今の状態と違うときだけ)、呼び手に返す list から外す。Paper は追加を前に出し、失敗したら
     * 蜂蜜も list も触らずに false を返す。ハチは巣に残る(追加の値 false で、vanilla の呼び手が巣から外さない)。
     * 鳴らした音と出した game event は戻せない。値はそのまま返す。
     */
    public static boolean hiveReleased(final boolean added, final net.minecraft.world.level.Level level,
                                       final net.minecraft.core.BlockPos pos, final net.minecraft.world.entity.Entity entity,
                                       final java.util.List<net.minecraft.world.entity.Entity> entities) {
        if (added || !spawnCancelled(entity)) {
            hiveBefore = null;
            return added;
        }

        final net.minecraft.world.level.block.state.BlockState before = hiveBefore;
        hiveBefore = null;

        if (before != null && level.getBlockState(pos) != before) {
            level.setBlock(pos, before, 3);
        }

        if (entities != null) {
            entities.remove(entity);
        }

        return added;
    }

    // ------------------------------------------------------------ EntityType.spawn の湧きの理由

    /** 次の EntityType.spawn に渡す湧きの理由。{@link #takeSpawnReason} が受け取って消す。 */
    private static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason nextSpawnReason;

    /** 次の EntityType.spawn の湧きの理由を控える(Paper は spawn の引数で渡す)。 */
    public static void nextSpawnReason(final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        nextSpawnReason = reason;
    }

    /** 控えた湧きの理由を受け取って消す。無ければ null。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason takeSpawnReason() {
        final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason = nextSpawnReason;
        nextSpawnReason = null;
        return reason;
    }

    /** 物から湧かせるときの理由(Paper の EntityType.spawn と同じ)。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason eggReason(final net.minecraft.world.entity.EntitySpawnReason reason) {
        return reason == net.minecraft.world.entity.EntitySpawnReason.DISPENSER
                ? org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DISPENSE_EGG
                : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SPAWNER_EGG;
    }

    /** 控えた理由があれば置く。 */
    public static void spawnReasonIf(final net.minecraft.world.entity.Entity entity,
                                     final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        if (reason != null) {
            spawnReason(entity, reason);
        }
    }

    /**
     * PreCreatureSpawnEvent(EntityType.spawn で作る前)。理由は控えたもの(無ければ DEFAULT。Paper と同じ)。
     *
     * @return 作ってよいか
     */
    public static boolean preCreatureSpawn(final net.minecraft.server.level.ServerLevel level, final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.EntityType<?> type,
                                           final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level),
                org.bukkit.craftbukkit.entity.CraftEntityType.minecraftToBukkit(type),
                reason != null ? reason : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT).callEvent();
    }

    /** 世界に足したあと消えていれば true(CreatureSpawnEvent の取り消し。登録が無ければ false で vanilla のまま)。 */
    public static boolean spawnCancelled(final net.minecraft.world.entity.Entity entity) {
        return ShifuEvents.entityAddListening() && entity.isRemoved();
    }

    /** ゴーレムを組んだときの理由(Paper の CarvedPumpkinBlock.spawnGolemInWorld と同じ)。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason golemReason(final net.minecraft.world.entity.Entity golem) {
        if (golem.getBukkitEntity() instanceof org.bukkit.entity.Snowman) {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.BUILD_SNOWMAN;
        }
        if (golem.getBukkitEntity() instanceof org.bukkit.entity.CopperGolem) {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.BUILD_COPPERGOLEM;
        }
        return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.BUILD_IRONGOLEM;
    }

    // ------------------------------------------------------------ SpawnUtil の湧きの理由

    /** SpawnUtil.trySpawnMob の湧きの理由。Paper は呼び出し側が渡す(村人のゴーレムは VILLAGE_DEFENSE、ウォーデンは NATURAL、ほかは DEFAULT)。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason utilReason(final net.minecraft.world.entity.EntityType<?> type) {
        if (type == net.minecraft.world.entity.EntityTypes.IRON_GOLEM) {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.VILLAGE_DEFENSE;
        }
        if (type == net.minecraft.world.entity.EntityTypes.WARDEN) {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL;
        }
        return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT;
    }

    // ------------------------------------------------------------ 落雷

    /**
     * LightningStrikeEvent。落雷を世界に入れる直前。
     *
     * @return 入れてよいか
     */
    public static boolean lightningStrike(final net.minecraft.world.entity.Entity bolt,
                                          final org.bukkit.event.weather.LightningStrikeEvent.Cause cause) {
        if (!listening(org.bukkit.event.weather.LightningStrikeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.LightningStrike strike = (org.bukkit.entity.LightningStrike) bolt.getBukkitEntity();

        return new org.bukkit.event.weather.LightningStrikeEvent(strike.getWorld(), strike, cause).callEvent();
    }

    // ------------------------------------------------------------ トロッコの移動

    private static double cartX;
    private static double cartY;
    private static double cartZ;
    private static float cartYaw;
    private static float cartPitch;

    /** VehicleMoveEvent の from。{@code AbstractMinecart.tick} の頭で控える。 */
    public static void cartTickBegin(final net.minecraft.world.entity.Entity cart) {
        cartX = cart.getX();
        cartY = cart.getY();
        cartZ = cart.getZ();
        cartYaw = cart.getYRot();
        cartPitch = cart.getXRot();
    }

    /**
     * VehicleUpdateEvent と VehicleMoveEvent。{@code behavior.tick()} の直後(Paper と同じ位置)。
     *
     * <p>読んだ位置(Paper 1.21.4): paper-server/patches/sources/net/minecraft/world/entity/vehicle/AbstractMinecart.java.patch
     */
    public static void cartTickEnd(final net.minecraft.world.entity.Entity cart) {
        final boolean update = listening(org.bukkit.event.vehicle.VehicleUpdateEvent.getHandlerList());
        final boolean move = listening(org.bukkit.event.vehicle.VehicleMoveEvent.getHandlerList());

        if (!update && !move) {
            return;
        }

        final org.bukkit.World world = cart.level().getWorld();
        final org.bukkit.Location from = new org.bukkit.Location(world, cartX, cartY, cartZ, cartYaw, cartPitch);
        final org.bukkit.Location to = new org.bukkit.Location(world, cart.getX(), cart.getY(), cart.getZ(), cart.getYRot(), cart.getXRot());
        final org.bukkit.entity.Vehicle vehicle = (org.bukkit.entity.Vehicle) cart.getBukkitEntity();

        if (update) {
            new org.bukkit.event.vehicle.VehicleUpdateEvent(vehicle).callEvent();
        }

        if (move && !from.equals(to)) {
            new org.bukkit.event.vehicle.VehicleMoveEvent(vehicle, from, to).callEvent();
        }
    }

    /** {@code entityInside} で火に入った場所。Paper は効果と一緒に覚える(InsideBlockEffectApplier の RecordedEffect)。 */
    private static net.minecraft.core.BlockPos firePos;

    public static void firePos(final net.minecraft.core.BlockPos pos) {
        firePos = pos.immutable();
    }

    public static net.minecraft.core.BlockPos firePos() {
        return firePos;
    }

    /**
     * EntityCombustByBlockEvent(火のブロック)。{@code igniteForSeconds(8.0F)} を囲む。
     * 取り消されたら Paper と同じく残り火の時間を 1 戻す。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/level/block/BaseFireBlock.java.patch
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean fireCombust(final Entity entity, final net.minecraft.core.BlockPos pos) {
        if (!listening(EntityCombustEvent.getHandlerList())) {
            return true;
        }

        final EntityCombustByBlockEvent event = new EntityCombustByBlockEvent(
                pos == null ? null : org.bukkit.craftbukkit.block.CraftBlock.at(entity.level(), pos), entity.getBukkitEntity(), 8.0F);

        if (!event.callEvent()) {
            entity.setRemainingFireTicks(entity.getRemainingFireTicks() - 1);

            return false;
        }

        return ignite(entity, event.getDuration(), 8.0F);
    }

    // ------------------------------------------------------------ ドラゴンの壁壊し

    /** {@link #dragonWallsPaper} が済ませたときの、checkWalls の戻り値(壁に当たったか)。 */
    private static boolean dragonHit;

    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のその版の checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     * <p>読んだ位置: paper-server@e415f5e030 patches/sources/net/minecraft/world/entity/boss/enderdragon/EnderDragon.java.patch(Paper 26.3)(checkWalls)
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) dragon.level();
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean hitWall = false;
        int x0 = net.minecraft.util.Mth.floor(box.minX);
        int y0 = net.minecraft.util.Mth.floor(box.minY);
        int z0 = net.minecraft.util.Mth.floor(box.minZ);
        int x1 = net.minecraft.util.Mth.floor(box.maxX);
        int y1 = net.minecraft.util.Mth.floor(box.maxY);
        int z1 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(x, y, z);
                    net.minecraft.world.level.block.state.BlockState state = level.getBlockState(blockPos);
                    if (!state.isAir() && !state.is(net.minecraft.tags.BlockTags.DRAGON_TRANSPARENT)) {
                        if (level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING) && !state.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            hitWall = true;
                        }
                    }
                }
            }
        }

        dragonHit = hitWall;

        if (blocks.isEmpty()) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = dragon.getBukkitEntity();
        final org.bukkit.event.entity.EntityExplodeEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callEntityExplodeEvent(dragon, blocks, 0F,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.ServerExplosion explosion = new net.minecraft.world.level.ServerExplosion((net.minecraft.server.level.ServerLevel) level, dragon, null, null, new net.minecraft.world.phys.Vec3(Double.NaN, Double.NaN, Double.NaN), Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos randomPos = new net.minecraft.core.BlockPos(
            x0 + dragon.getRandom().nextInt(x1 - x0 + 1), y0 + dragon.getRandom().nextInt(y1 - y0 + 1), z0 + dragon.getRandom().nextInt(z1 - z0 + 1)
        );
        level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DRAGON_BLOCK_BREAK, randomPos, 0);

        return true;
    }

    /** {@link #dragonWallsPaper} が済ませたときの、checkWalls の戻り値(壁に当たったか)。 */
    public static boolean dragonHit() {
        return dragonHit;
    }

    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     * <p>読んだ位置: paper-server@e415f5e030 patches/sources/net/minecraft/world/entity/boss/enderdragon/EnderDragon.java.patch(Paper 26.3)(checkWalls)
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.ServerExplosion explosion, final org.bukkit.block.Block b) {
        final net.minecraft.world.level.Level level = dragon.level();
        org.bukkit.Material blockType = b.getType();
        if (blockType.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) b);
        net.minecraft.core.BlockPos pos = craftBlock.getPosition();
        net.minecraft.world.level.block.state.BlockState state = craftBlock.getBlockState();
        net.minecraft.world.level.block.Block block = state.getBlock();
        if (block.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
            net.minecraft.world.level.storage.loot.LootParams.Builder builder = new net.minecraft.world.level.storage.loot.LootParams.Builder((net.minecraft.server.level.ServerLevel) level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(pos))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield())
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, blockEntity);
            state.getDrops(builder).forEach((item) -> {
                net.minecraft.world.level.block.Block.popResource(level, pos, item);
            });
            state.spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, pos, net.minecraft.world.item.ItemStack.EMPTY, false);
        }
        org.bukkit.block.Block tntBlock = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        if (!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getIndirectSourceEntity().getBukkitEntity()).callEvent()) {
            return false;
        }
        block.wasExploded((net.minecraft.server.level.ServerLevel) level, pos, explosion);

        return true;
    }

    /**
     * EntityJumpEvent。{@code LivingEntity.aiStep} で跳ぶ直前。取り消されたら跳ぶ状態を外す(Paper と同じ。繰り返さないように)。
     *
     * @return 跳んでよいか
     */
    public static boolean entityJump(final LivingEntity entity) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityJumpEvent.getHandlerList())) {
            return true;
        }

        if (new com.destroystokyo.paper.event.entity.EntityJumpEvent((org.bukkit.entity.LivingEntity) entity.getBukkitEntity()).callEvent()) {
            return true;
        }

        entity.setJumping(false);

        return false;
    }

    /** 朝の贈り物を渡している猫。この間に addFreshEntity へ来た品で EntityDropItemEvent を出す。登録が無ければ null。 */
    private static Entity giftCat;

    /** 猫が朝の贈り物を渡す直前。 */
    public static void giftBegin(final Entity cat) {
        giftCat = listening(org.bukkit.event.entity.EntityDropItemEvent.getHandlerList()) ? cat : null;
    }

    /** 猫が朝の贈り物を渡し終えた直後。 */
    public static void giftEnd() {
        giftCat = null;
    }

    /**
     * EntityDropItemEvent(猫の朝の贈り物)。贈り物を渡している間に addFreshEntity の入口へ来た品で出す。
     * Paper は品の ItemEntity を作ってから出し、取り消されたら足さない。vanilla は品を作るのと足すのが 1 つの文なので、入口で出す。
     *
     * <p>読んだ位置(Paper 26.3): paper-server/patches/sources/net/minecraft/world/entity/animal/feline/Cat.java.patch(giveMorningGift)
     *
     * @return 取り消されたか(呼ぶ側は足さずに false を返す)
     */
    public static boolean giftCancelled(final Entity entity) {
        if (giftCat == null || !(entity instanceof net.minecraft.world.entity.item.ItemEntity)) {
            return false;
        }

        return !new org.bukkit.event.entity.EntityDropItemEvent(giftCat.getBukkitEntity(),
                (org.bukkit.entity.Item) entity.getBukkitEntity()).callEvent();
    }
}
