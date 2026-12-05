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
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;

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

    /** PlayerExpChangeEvent。Paper と同じく、残りが正のときだけ出す。 */
    public static int expChange(final Player player, final int amount) {
        if (amount <= 0 || !listening(org.bukkit.event.player.PlayerExpChangeEvent.getHandlerList())) {
            return amount;
        }

        return CraftEventFactory.callPlayerExpChangeEvent(player, amount).getAmount();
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
     * 読んだ位置: patches/server/Optimize-Spigot-s-mob-spawning.patch と
     *            Paper-Server src/main/java/net/minecraft/server/level/ServerChunkCache.java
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
    /**
     * EntityCombustByEntityEvent(矢、小さな火の玉)。{@code igniteForSeconds(5)} を囲む。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean combustByEntity(final Entity combuster, final Entity entity, final int seconds) {
        if (!listening(EntityCombustEvent.getHandlerList())) {
            return true;
        }

        // 1.20.6 の構築子は秒数を int で取る(26.2 は float)
        final org.bukkit.event.entity.EntityCombustByEntityEvent event =
                new org.bukkit.event.entity.EntityCombustByEntityEvent(
                        combuster.getBukkitEntity(), entity.getBukkitEntity(), seconds);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), seconds);
    }

    private static boolean ignite(final Entity entity, final float duration, final float vanilla) {
        if (duration != vanilla) {
            entity.igniteForTicks(Mth.floor(duration * 20.0F));

            return false;
        }

        return true;
    }

    /**
     * 最後に触れた溶岩の位置を控える。{@link #lavaIgnite} が EntityCombustByBlockEvent に載せる。
     * Paper は同じものを {@code lastLavaContact} という欄に持つ。
     */
    public static void lavaContact(final Entity entity, final net.minecraft.world.level.material.FluidState fluidState,
                                   final net.minecraft.core.BlockPos pos) {
        if ((!listening(EntityCombustEvent.getHandlerList()) && !listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()))
                || !fluidState.is(net.minecraft.tags.FluidTags.LAVA)) {
            return;
        }

        entity.shifuLastLavaContact = pos.immutable();
    }

    /**
     * EntityCombustByBlockEvent(溶岩)。{@code Entity.lavaHurt} の {@code igniteForSeconds(15)} を囲む。
     * Paper と同じく、生き物で、まだ燃えていないときだけ出す。それ以外は EntityCombustEvent も出さない。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/world/entity/Entity.java(lavaHurt)
     *
     * @return vanilla の行へ進んでよいか
     */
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
        final EntityCombustByBlockEvent event = new EntityCombustByBlockEvent(block, entity.getBukkitEntity(), 15);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), 15);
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
     * EntityPushedByEntityAttackEvent。{@code Entity.push(x, y, z)} の本体を囲む。
     * 主が置かれていなければ出さない(Paper も主が null なら出さない)。
     * 置かれていれば、この push の相手かどうかに関わらず消す。額縁や絵は push を上書きしていて
     * ここを通らないので、消さないと次にどれかが押されるまで主と相手が欄に残る。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/world/entity/Entity.java:2214-2229
     *
     * @return vanilla の本体へ進んでよいか。値が変えられていたら自分で足して false
     */
    public static boolean pushed(final Entity entity, final double x, final double y, final double z) {
        if (pusher == null) {
            return true;
        }

        final Entity by = pusher;
        final Entity target = pushee;
        pusher = null;
        pushee = null;

        if (target != entity) {
            return true;
        }

        final io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent event =
                new io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent(
                        entity.getBukkitEntity(), io.papermc.paper.event.entity.EntityKnockbackEvent.Cause.PUSH,
                        by.getBukkitEntity(), new org.bukkit.util.Vector(x, y, z));

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.util.Vector delta = event.getKnockback();

        if (delta.getX() == x && delta.getY() == y && delta.getZ() == z) {
            return true;
        }

        entity.setDeltaMovement(entity.getDeltaMovement().add(delta.getX(), delta.getY(), delta.getZ()));
        entity.hasImpulse = true;

        return false;
    }


    // ------------------------------------------------------------ 落とし物


    // ------------------------------------------------------------ リード




    private static boolean unleashHandled;




    /** 直前の {@link #unleashSelf} / {@link #unleashEach} で、落とさずに外した個体があったか。 */
    public static boolean takeUnleashHandled() {
        final boolean handled = unleashHandled;
        unleashHandled = false;

        return handled;
    }

    /**
     * PlayerUnleashEntityEvent(持ち主が手で外す)。1.20.6 は Mob.interact が外す。
     *
     * <p>縄を落とすか(vanilla の {@code !player.hasInfiniteMaterials()})もここで求める。
     * 差し込み側で引数に書いていたときは、登録が無くても 1 回余分に呼んでいた。
     *
     * @return 発火したイベント。登録が無ければ null(呼ぶ側は vanilla の行で外す)
     */
    public static org.bukkit.event.player.PlayerUnleashEntityEvent unleashByPlayer(
            final Entity entity, final net.minecraft.world.entity.player.Player player, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callPlayerUnleashEntityEvent(entity, player, hand, !player.hasInfiniteMaterials());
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
     * CHANGED_DIMENSION は Paper も出さない。世界に入る前の個体とプレイヤーも出さない。
     *
     * <p>読んだ位置: Paper-Server HEAD src/main/java/net/minecraft/world/entity/Entity.java(setRemoved)、
     * src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java(callEntityRemoveEvent)
     */
    public static void removed(final Entity entity, final Entity.RemovalReason reason) {
        final EntityRemoveEvent.Cause stashed = removeCause;

        if (stashed != null) {
            removeCause = null;
        }

        if (!listening(EntityRemoveEvent.getHandlerList()) || entity instanceof ServerPlayer || !entity.valid) {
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

        return !CraftEventFactory.callEntityPotionEffectChangeEvent(entity, old, added, cause, null, override).isCancelled();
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
     * 標的を忘れた理由。1.21.11 の {@code CraftEventFactory} には無いので同じ判定をここに置く
     * (26.2 では {@code getForgotTargetReason})。
     */
    private static EntityTargetEvent.TargetReason forgotTargetReason(final Mob mob, final LivingEntity previous) {
        if (previous != null && !previous.isAlive()) {
            return EntityTargetEvent.TargetReason.TARGET_DIED;
        }

        if (previous != null && !mob.canAttack(previous)) {
            return EntityTargetEvent.TargetReason.TARGET_INVALID;
        }

        return EntityTargetEvent.TargetReason.FORGOT_TARGET;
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

        final LivingEntity current = mob.getTarget();

        if (Objects.equals(current, target)) {
            targetSame = true;
            return true;
        }

        EntityTargetEvent.TargetReason reason = stashed;

        if (target == null && (reason == null || reason == EntityTargetEvent.TargetReason.FORGOT_TARGET
                || reason == EntityTargetEvent.TargetReason.UNKNOWN)) {
            reason = forgotTargetReason(mob, current);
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

    // ------------------------------------------------------------ 生き物でないものの被害・爆発

    /**
     * EntityDamageEvent(生き物でないもの)。続けてよいかを返す。登録が無ければ true。
     * Paper の {@code handleNonLivingEntityDamageEvent} は取り消しで true を返すので、裏返して返す。
     */
    public static boolean nonLivingDamage(final Entity entity, final DamageSource source, final double damage,
                                          final boolean cancelOnZeroDamage, final boolean cancelled) {
        if (!listening(EntityDamageEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.handleNonLivingEntityDamageEvent(entity, source, damage, cancelOnZeroDamage, cancelled);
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
     * エンドクリスタルが壊れたときの ExplosionPrimeEvent。爆発で壊れたときは vanilla も爆発しないので出さない。
     * 爆発かどうかの判定もここでする。差し込み側の三項演算子で見ていたときは、
     * 登録が無くても {@code source.is} が 1 回増えていた。
     */
    public static ExplosionPrimeEvent crystalPrime(final Entity crystal, final DamageSource source) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())
                || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            return null;
        }

        return explosionPrime(crystal, 6.0F, false);
    }




    // ------------------------------------------------------------ 防具立て






    // ------------------------------------------------------------ 額縁・絵・アイテム




    /** ItemDespawnEvent。{@code ItemEntity.tick} で消える tick に、消す前。 */
    public static boolean itemDespawn(final ItemEntity item) {
        if (!listening(ItemDespawnEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callItemDespawnEvent(item).isCancelled();
    }

    // ------------------------------------------------------------ プレイヤーの攻撃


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


    // ------------------------------------------------------------ 花火・釣り・矢


    private static InteractionHand fishingHand;

    /** 釣りのイベントに載せる手を置く(hand の {@code retrieve(rod, hand)} など)。 */
    public static void fishingHand(final InteractionHand hand) {
        fishingHand = hand;
    }

    private static org.bukkit.inventory.EquipmentSlot fishingSlot() {
        return fishingHand == null ? null : CraftEquipmentSlot.getHand(fishingHand);
    }

    /** PlayerFishEvent(LURED)。かかるまでの間合いを決めた直後。 */
    public static boolean fishLured(final FishingHook hook) {
        final net.minecraft.world.entity.player.Player owner = hook.getPlayerOwner();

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
    public static PlayerFishEvent fishCaught(final FishingHook hook,
                                             final net.minecraft.world.entity.player.Player owner,
                                             final net.minecraft.world.entity.item.ItemEntity caught) {
        if (!listening(PlayerFishEvent.getHandlerList())) {
            return null;
        }

        final PlayerFishEvent event = new PlayerFishEvent((org.bukkit.entity.Player) owner.getBukkitEntity(),
                caught.getBukkitEntity(), (org.bukkit.entity.FishHook) hook.getBukkitEntity(),
                PlayerFishEvent.State.CAUGHT_FISH);
        event.setExpToDrop(hook.random.nextInt(6) + 1);
        event.callEvent();

        return event;
    }




    public static boolean arrowPickupListening() {
        return listening(PlayerPickupArrowEvent.getHandlerList());
    }


    // ------------------------------------------------------------ ポーションの飛沫



    public static boolean potionSplashListening() {
        return listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList());
    }


    // ------------------------------------------------------------ 乗り物




    public static boolean vehicleCollideListening() {
        return listening(VehicleEntityCollisionEvent.getHandlerList());
    }

    /**
     * VehicleEntityCollisionEvent。続けてよいかを返す。登録が無ければ true。
     *
     * <p>vanilla のメソッドの中で組み立てると局所変数が増え、公式の変数の slot が動く。
     * トロッコの {@code tick} は Paper の差し込みだけで 5 つ増えていて、
     * 公式とずれた変数が 11 個あった。ここへ寄せると 0 になる。
     */
    public static boolean vehicleCollision(final Entity vehicle, final Entity other) {
        if (!vehicleCollideListening()) {
            return true;
        }

        return new VehicleEntityCollisionEvent(
                (org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(), other.getBukkitEntity()).callEvent();
    }

    /** VehicleUpdateEvent か VehicleMoveEvent を聞いている登録があるか。 */
    private static boolean vehicleMoveListening() {
        return listening(org.bukkit.event.vehicle.VehicleUpdateEvent.getHandlerList())
                || listening(org.bukkit.event.vehicle.VehicleMoveEvent.getHandlerList());
    }

    /**
     * 動く前の位置を控える。{@code AbstractMinecart.tick} の頭から呼ぶ。
     * 登録が無ければ控えない({@code Location} も作らない)。
     */
    public static void vehicleMoveBefore(final net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        cart.shifuLastLocation = vehicleMoveListening()
                ? org.bukkit.craftbukkit.util.CraftLocation.toBukkit(
                        cart.position(), cart.level().getWorld(), cart.getYRot(), cart.getXRot())
                : null;
    }

    /**
     * VehicleUpdateEvent と VehicleMoveEvent。控えた位置が無ければ何もしない。
     *
     * <p>Paper は tick のたびに Location を 2 つ作って必ず発火するが、
     * 登録が無ければ観測できる違いは無いので、控える側で止めている。
     */
    public static void vehicleMoveAfter(final net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        final org.bukkit.Location from = cart.shifuLastLocation;

        if (from == null) {
            return;
        }

        cart.shifuLastLocation = null;

        final org.bukkit.Location to = org.bukkit.craftbukkit.util.CraftLocation.toBukkit(
                cart.position(), cart.level().getWorld(), cart.getYRot(), cart.getXRot());
        final org.bukkit.entity.Vehicle vehicle = (org.bukkit.entity.Vehicle) cart.getBukkitEntity();

        new org.bukkit.event.vehicle.VehicleUpdateEvent(vehicle).callEvent();

        if (!from.equals(to)) {
            new org.bukkit.event.vehicle.VehicleMoveEvent(vehicle, from, to).callEvent();
        }
    }


    // io.papermc.paper.event.entity.EntityIgniteEvent は 26.x で入った Paper のイベントで、
    // 1.21.11 の API には無い。

    /**
     * HorseJumpEvent。乗り手の跳躍を実行する直前。
     *
     * @return 跳んでよいか
     */
    public static boolean horseJump(final net.minecraft.world.entity.animal.horse.AbstractHorse horse,
                                    final float power) {
        if (!listening(org.bukkit.event.entity.HorseJumpEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.HorseJumpEvent(
                (org.bukkit.entity.AbstractHorse) horse.getBukkitEntity(), power).callEvent();
    }


    /** FireworkExplodeEvent。{@code explode()} を囲む。取り消されたら爆発しない。 */
    public static boolean fireworkExplode(final net.minecraft.world.entity.projectile.FireworkRocketEntity firework) {
        if (!listening(org.bukkit.event.entity.FireworkExplodeEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callFireworkExplodeEvent(firework).isCancelled();
    }

    /**
     * EntityResurrectEvent。トーテムを見つけて、まだ減らす前。
     *
     * <p>Paper はトーテムが無いときも(取り消し済みの形で)出して、プラグインが
     * 取り消しを外せば蘇生する。vanilla は「トーテムが無ければ何もしない」ので、
     * <b>その向きは通していない。</b>出すのはトーテムがあるときだけ。
     *
     * @return 蘇生してよいか。取り消されたら false(トーテムは減らない)
     */
    public static boolean resurrect(final LivingEntity entity, final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.entity.EntityResurrectEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityResurrectEvent(
                (org.bukkit.entity.LivingEntity) entity.getBukkitEntity(),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand)).callEvent();
    }


    /** EntityZapEvent。雷に打たれた村人が魔女に変わる直前。 */
    public static boolean entityZap(final Entity entity, final Entity lightning, final Entity changed) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityZapEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityZapEvent(
                entity, lightning, changed).isCancelled();
    }

    /**
     * PlayerEggThrowEvent と ThrownEggHatchEvent。卵が割れて雛が出ると決まった直後。
     *
     * <p>vanilla は 8 分の 1 の判定を通ったときだけこの中に来る。Paper は
     * 通らなかったときも出して、プラグインが孵化させられる。<b>その向きは通していない。</b>
     * 出す種類({@code getHatchingType})も vanilla の分岐がニワトリ固定なので使っていない。
     *
     * @return 出す数。取り消されたら 0
     */
    public static int eggHatch(final net.minecraft.world.entity.projectile.ThrownEgg egg, final int hatches) {
        final Entity shooter = egg.getOwner();
        final boolean player = shooter instanceof net.minecraft.server.level.ServerPlayer;

        if (!listening(com.destroystokyo.paper.event.entity.ThrownEggHatchEvent.getHandlerList())
                && !(player && listening(org.bukkit.event.player.PlayerEggThrowEvent.getHandlerList()))) {
            return hatches;
        }

        final org.bukkit.entity.Egg bukkitEgg = (org.bukkit.entity.Egg) egg.getBukkitEntity();
        boolean hatching = true;
        byte count = (byte) hatches;

        if (player) {
            final org.bukkit.event.player.PlayerEggThrowEvent event = new org.bukkit.event.player.PlayerEggThrowEvent(
                    (org.bukkit.entity.Player) shooter.getBukkitEntity(), bukkitEgg, hatching, count,
                    org.bukkit.entity.EntityType.CHICKEN);
            event.callEvent();
            hatching = event.isHatching();
            count = hatching ? event.getNumHatches() : 0;
        }

        final com.destroystokyo.paper.event.entity.ThrownEggHatchEvent hatch =
                new com.destroystokyo.paper.event.entity.ThrownEggHatchEvent(bukkitEgg, hatching, count,
                        org.bukkit.entity.EntityType.CHICKEN);
        hatch.callEvent();

        return hatch.isHatching() ? hatch.getNumHatches() : 0;
    }


    /**
     * VehicleDamageEvent。乗り物が傷つく直前。
     *
     * <p>Paper はプラグインが直した傷の量を使う。vanilla の
     * {@code setDamage} の引数は変えられないので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean vehicleDamage(final net.minecraft.world.entity.vehicle.VehicleEntity vehicle,
                                        final net.minecraft.world.damagesource.DamageSource source,
                                        final float amount) {
        if (!listening(org.bukkit.event.vehicle.VehicleDamageEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.vehicle.VehicleDamageEvent(
                (org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(),
                source.getEntity() == null ? null : source.getEntity().getBukkitEntity(),
                (double) amount).callEvent();
    }

    /** VehicleDestroyEvent。乗り物が壊れる直前。 */
    public static boolean vehicleDestroy(final net.minecraft.world.entity.vehicle.VehicleEntity vehicle,
                                         final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(org.bukkit.event.vehicle.VehicleDestroyEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.vehicle.VehicleDestroyEvent(
                (org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(),
                source.getEntity() == null ? null : source.getEntity().getBukkitEntity()).callEvent();
    }

    /**
     * VehicleEnterEvent と EntityMountEvent。乗る直前。
     *
     * <p>世界生成の途中では出さない(Paper と同じ)。
     */
    public static boolean mount(final Entity passenger, final Entity vehicle) {
        if (!passenger.valid) {
            return true;
        }

        if (vehicle.getBukkitEntity() instanceof org.bukkit.entity.Vehicle bukkitVehicle
                && listening(org.bukkit.event.vehicle.VehicleEnterEvent.getHandlerList())
                && !new org.bukkit.event.vehicle.VehicleEnterEvent(
                        bukkitVehicle, passenger.getBukkitEntity()).callEvent()) {
            return false;
        }

        if (!listening(org.bukkit.event.entity.EntityMountEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityMountEvent(
                passenger.getBukkitEntity(), vehicle.getBukkitEntity()).callEvent();
    }


    /** EntityToggleSwimEvent。泳ぐ・やめるの切り替え直前。 */
    public static boolean toggleSwim(final LivingEntity entity, final boolean swimming) {
        if (!listening(org.bukkit.event.entity.EntityToggleSwimEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callToggleSwimEvent(entity, swimming).isCancelled();
    }


    /** EnderDragonChangePhaseEvent。次の段階に移る直前。 */
    public static boolean dragonChangePhase(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> from,
                                            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> to) {
        if (!listening(org.bukkit.event.entity.EnderDragonChangePhaseEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EnderDragonChangePhaseEvent(
                (org.bukkit.craftbukkit.entity.CraftEnderDragon) dragon.getBukkitEntity(),
                from == null ? null : org.bukkit.craftbukkit.entity.CraftEnderDragon.getBukkitPhase(from),
                org.bukkit.craftbukkit.entity.CraftEnderDragon.getBukkitPhase(to)).callEvent();
    }

    /** EnderDragonFireballHitEvent。ドラゴンの火の玉が雲を置く直前。 */
    public static boolean dragonFireballHit(final net.minecraft.world.entity.projectile.DragonFireball fireball,
                                            final java.util.List<LivingEntity> hit,
                                            final net.minecraft.world.entity.AreaEffectCloud cloud) {
        if (!listening(com.destroystokyo.paper.event.entity.EnderDragonFireballHitEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<org.bukkit.entity.LivingEntity> targets = new java.util.ArrayList<>();

        for (final LivingEntity one : hit) {
            targets.add(one.getBukkitLivingEntity());
        }

        return new com.destroystokyo.paper.event.entity.EnderDragonFireballHitEvent(
                (org.bukkit.entity.DragonFireball) fireball.getBukkitEntity(), targets,
                (org.bukkit.entity.AreaEffectCloud) cloud.getBukkitEntity()).callEvent();
    }


    /** SpawnerSpawnEvent。スポナーが出したものを世界に置く直前。 */
    public static boolean spawnerSpawn(final Entity entity, final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.entity.SpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callSpawnerSpawnEvent(entity, pos).isCancelled();
    }


    /** HangingPlaceEvent。額縁や絵を掛ける直前。 */
    public static boolean hangingPlace(final net.minecraft.world.entity.decoration.HangingEntity hanging,
                                       final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.core.BlockPos clicked,
                                       final net.minecraft.core.Direction face,
                                       final net.minecraft.world.InteractionHand hand,
                                       final net.minecraft.world.item.ItemStack stack) {
        if (!listening(org.bukkit.event.hanging.HangingPlaceEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.hanging.HangingPlaceEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(),
                player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.CraftBlock.at(hanging.level(), clicked),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(face),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }

    /**
     * HangingBreakEvent。{@code BlockAttachedEntity} の {@code discard / kill} と {@code dropItem} を囲む。
     * 出したあとに消えていたら(プラグインが消した)、vanilla の分は飛ばす(Paper と同じ)。
     */
    public static boolean hangingBreak(final Entity entity, final org.bukkit.event.hanging.HangingBreakEvent.RemoveCause cause) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Hanging hanging)
                || !listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.hanging.HangingBreakEvent event = new org.bukkit.event.hanging.HangingBreakEvent(hanging, cause);
        event.callEvent();

        return !entity.isRemoved() && !event.isCancelled();
    }

    /** {@code BlockAttachedEntity.tick} 用。ブロックに埋まっていれば OBSTRUCTION、そうでなければ PHYSICS。 */
    public static boolean hangingBreakTick(final Entity entity) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        return hangingBreak(entity, entity.level().getBlockState(entity.blockPosition()).isAir()
                ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.PHYSICS
                : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.OBSTRUCTION);
    }



    /** RaidFinishEvent。襲撃が終わったとき。 */
    public static void raidFinish(final net.minecraft.world.entity.raid.Raid raid,
                                  final java.util.Collection<java.util.UUID> heroes) {
        if (!listening(org.bukkit.event.raid.RaidFinishEvent.getHandlerList())) {
            return;
        }

        final java.util.List<org.bukkit.entity.Player> winners = new java.util.ArrayList<>();

        for (final java.util.UUID id : heroes) {
            final org.bukkit.entity.Player player = org.bukkit.Bukkit.getPlayer(id);

            if (player != null) {
                winners.add(player);
            }
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callRaidFinishEvent(raid, winners);
    }

    /** RaidSpawnWaveEvent。1 波が出たあと。 */
    public static void raidSpawnWave(final net.minecraft.world.entity.raid.Raid raid,
                                     final net.minecraft.world.entity.raid.Raider leader,
                                     final java.util.List<net.minecraft.world.entity.raid.Raider> raiders) {
        if (!listening(org.bukkit.event.raid.RaidSpawnWaveEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callRaidSpawnWaveEvent(raid, leader, raiders);
    }

    /**
     * EntityTeleportEvent。{@code /teleport} で プレイヤー以外を飛ばす直前。
     *
     * <p>プレイヤーは {@code PlayerTeleportEvent} の側(teleportCause)で出している。
     *
     * @return 飛ばしてよいか
     */
    public static boolean entityTeleportCommand(final Entity target, final ServerLevel level,
                                                final double x, final double y, final double z) {
        if (target instanceof net.minecraft.server.level.ServerPlayer
                || !listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityTeleportEvent(target.getBukkitEntity(),
                target.getBukkitEntity().getLocation(),
                new org.bukkit.Location(level.getWorld(), x, y, z)).callEvent();
    }

    /** EnderDragonFlameEvent。ドラゴンが炎の雲を置く直前。 */
    public static boolean dragonFlame(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                      final net.minecraft.world.entity.AreaEffectCloud flame) {
        if (!listening(com.destroystokyo.paper.event.entity.EnderDragonFlameEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EnderDragonFlameEvent(
                (org.bukkit.entity.EnderDragon) dragon.getBukkitEntity(),
                (org.bukkit.entity.AreaEffectCloud) flame.getBukkitEntity()).callEvent();
    }


    /** VehicleBlockCollisionEvent。乗り物がブロックにぶつかった直後。 */
    public static void vehicleBlockCollision(final Entity entity,
                                            final net.minecraft.world.phys.Vec3 wanted,
                                            final net.minecraft.world.phys.Vec3 moved) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Vehicle vehicle)
                || !listening(org.bukkit.event.vehicle.VehicleBlockCollisionEvent.getHandlerList())) {
            return;
        }

        org.bukkit.block.Block block = entity.level().getWorld().getBlockAt(
                net.minecraft.util.Mth.floor(entity.getX()),
                net.minecraft.util.Mth.floor(entity.getY()),
                net.minecraft.util.Mth.floor(entity.getZ()));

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


    /**
     * PhantomPreSpawnEvent。ファントムを 1 匹作る直前。
     *
     * <p>{@code shouldAbortSpawn} は「その群れを打ち切る」印。vanilla の
     * ループを外から止められないので、<b>1 匹ずつ飛ばすだけにしている。</b>
     */
    public static boolean phantomPreSpawn(final ServerLevel level, final net.minecraft.core.BlockPos pos,
                                          final net.minecraft.server.level.ServerPlayer player) {
        if (!listening(com.destroystokyo.paper.event.entity.PhantomPreSpawnEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PhantomPreSpawnEvent(
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level),
                player.getBukkitEntity(),
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL).callEvent();
    }


    /** PreSpawnerSpawnEvent。スポナーが中身を作る直前。 */
    public static boolean preSpawnerSpawn(final net.minecraft.world.level.Level level,
                                          final net.minecraft.world.entity.EntityType<?> type,
                                          final double x, final double y, final double z,
                                          final net.minecraft.core.BlockPos spawner) {
        if (!listening(com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent(
                new org.bukkit.Location(level.getWorld(), x, y, z),
                org.bukkit.craftbukkit.entity.CraftEntityType.minecraftToBukkit(type),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(spawner, level)).callEvent();
    }


    /** HangingBreakByEntityEvent。雷が額縁や絵に当たったとき。 */
    public static boolean hangingBreakByLightning(final Entity entity,
                                                  final net.minecraft.world.entity.LightningBolt lightning) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Hanging hanging)
                || !listening(org.bukkit.event.hanging.HangingBreakByEntityEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.hanging.HangingBreakByEntityEvent(hanging,
                lightning.getBukkitEntity()).callEvent();
    }

    /** ElderGuardianAppearanceEvent に登録があるか。並びを絞る前に見る。 */
    public static boolean elderGuardianListening() {
        return listening(io.papermc.paper.event.entity.ElderGuardianAppearanceEvent.getHandlerList());
    }

    /** ElderGuardianAppearanceEvent。エルダーガーディアンの幻を見せる直前。 */
    public static boolean elderGuardianAppearance(final Entity source,
                                                  final net.minecraft.server.level.ServerPlayer player) {
        if (!(source != null && source.getBukkitEntity() instanceof org.bukkit.entity.ElderGuardian guardian)
                || !listening(io.papermc.paper.event.entity.ElderGuardianAppearanceEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.ElderGuardianAppearanceEvent(
                guardian, player.getBukkitEntity()).callEvent();
    }


    /**
     * AreaEffectCloudApplyEvent。雲が効果をかける直前。
     *
     * <p>Paper はプラグインが絞った相手だけにかける。vanilla の行は元の並びを
     * 使うので、<b>渡しているのは取り消しだけ。</b>取り消されたら並びを空にする。
     */
    public static boolean areaEffectCloudApply(final net.minecraft.world.entity.AreaEffectCloud cloud,
                                               final java.util.List<LivingEntity> affected) {
        if (!listening(org.bukkit.event.entity.AreaEffectCloudApplyEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<org.bukkit.entity.LivingEntity> bukkit = new java.util.ArrayList<>();

        for (final LivingEntity one : affected) {
            bukkit.add(one.getBukkitLivingEntity());
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callAreaEffectCloudApplyEvent(cloud, bukkit)
                .isCancelled();
    }


    /**
     * EntityPathfindEvent。道を引く直前。
     *
     * @return 引いてよいか
     */
    public static boolean pathfind(final net.minecraft.world.entity.Mob mob,
                                   final net.minecraft.core.BlockPos target,
                                   final Entity targetEntity) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityPathfindEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EntityPathfindEvent(mob.getBukkitEntity(),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(target, mob.level()),
                targetEntity == null ? null : targetEntity.getBukkitEntity()).callEvent();
    }

    /**
     * 持ち主のいないウィザースカルの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code magic()} をそのまま渡すので、催しの「殴った者」が
     * 空になる。Paper は {@code customEventDamager} でスカル自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返すので、
     * 増えるのは static 呼び出しが 1 つ。
     *
     * <p>読んだ位置(Paper 1.20.6):
     *   Paper-Server src/main/java/net/minecraft/world/entity/projectile/WitherSkull.java:75
     */
    public static net.minecraft.world.damagesource.DamageSource unownedSkull(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity skull) {
        if (!listening(org.bukkit.event.entity.EntityDamageByEntityEvent.getHandlerList())) {
            return source;
        }

        return source.customEventDamager(skull);
    }

    /**
     * エンダーパールの落下の 5 ダメージの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code fall()} をそのまま渡すので、イベントの damager が
     * 空になる。Paper は {@code customEventDamager} でパール自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返す。
     *
     * <p>読んだ位置(Paper 1.21.1):
     *   Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/projectile/ThrownEnderpearl.java:92
     */
    public static net.minecraft.world.damagesource.DamageSource pearlDamage(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity pearl) {
        if (!listening(org.bukkit.event.entity.EntityDamageByEntityEvent.getHandlerList())) {
            return source;
        }

        return source.customEventDamager(pearl);
    }

    // ------------------------------------------------------------ ポーションの飛沫

    private static net.minecraft.world.phys.HitResult splashHit;

    /**
     * 割れた位置を置く({@code onHit} から。水・飛沫・残留のイベントに載せる)。
     * 1.21.1 の vanilla の {@code applyWater}、{@code applySplash}、{@code makeAreaOfEffectCloud} は割れた位置を受けないので、ここで控える。
     */
    public static void splashHit(final net.minecraft.world.phys.HitResult hitResult) {
        if (listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            splashHit = hitResult;
        }
    }

    /**
     * WaterBottleSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/projectile/ThrownPotion.java(applyWater)
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion) {
        final net.minecraft.world.phys.HitResult hit = splashHit;
        splashHit = null;

        if (!listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();
        final Set<org.bukkit.entity.LivingEntity> rehydrate = new HashSet<>();
        final Set<org.bukkit.entity.LivingEntity> extinguish = new HashSet<>();

        for (LivingEntity entity : potion.level().getEntitiesOfClass(LivingEntity.class, aabb,
                e -> net.minecraft.world.entity.projectile.ThrownPotion.WATER_SENSITIVE_OR_ON_FIRE.test(e) || e instanceof Axolotl)) {
            final org.bukkit.entity.LivingEntity bukkit = (org.bukkit.entity.LivingEntity) entity.getBukkitEntity();

            if (entity instanceof Axolotl) {
                rehydrate.add(bukkit);
            }

            if (potion.distanceToSqr(entity) < 16.0) {
                if (entity.isSensitiveToWater()) {
                    affected.put(bukkit, 1.0);
                }

                if (entity.isOnFire() && entity.isAlive()) {
                    extinguish.add(bukkit);
                }
            }
        }

        final io.papermc.paper.event.entity.WaterBottleSplashEvent event =
                CraftEventFactory.callWaterBottleSplashEvent(potion, hit, affected, rehydrate, extinguish);

        if (event.isCancelled()) {
            return false;
        }

        for (org.bukkit.entity.LivingEntity toDamage : event.getToDamage()) {
            ((CraftLivingEntity) toDamage).getHandle().hurt(potion.damageSources().indirectMagic(potion, potion.getOwner()), 1.0F);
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

    /**
     * PotionSplashEvent。{@code ThrownPotion.applySplash} の効果を与える塊を囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code applySplash} を呼ばない)。
     * Paper の PvP の設定による効果の除外(CraftBukkit の挙動の変更)は入れていない。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/projectile/ThrownPotion.java(applySplash)
     *
     * @return vanilla の塊へ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                       final Iterable<MobEffectInstance> mobEffects,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final net.minecraft.world.phys.HitResult hitResult = splashHit;
        splashHit = null;
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは 1.21.1 の vanilla と同じ(投げた物との距離、当たった相手は 1.0)
        for (LivingEntity entity : entities) {
            if (entity.isAffectedByPotions()) {
                final double dist = potion.distanceToSqr(entity);

                if (dist < 16.0) {
                    affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), entity == directHit ? 1.0 : 1.0 - Math.sqrt(dist) / 4.0);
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

                if (effect.value().isInstantenous()) {
                    effect.value().applyInstantenousEffect(potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
                } else {
                    final int duration = effectInstance.mapDuration(d -> (int) (scale * d + 0.5));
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

    /**
     * LingeringPotionSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.makeAreaOfEffectCloud} の、雲を世界に入れる行を囲む。
     * Paper と同じく、取り消されたとき・雲が消されたとき・効果が空になったとき(空を許していなければ)は入れない。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/projectile/ThrownPotion.java(makeAreaOfEffectCloud)
     *
     * @return vanilla のとおり雲を世界に入れてよいか
     */
    public static boolean lingeringSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion, final net.minecraft.world.entity.AreaEffectCloud cloud,
                                          final net.minecraft.world.item.alchemy.PotionContents contents) {
        final net.minecraft.world.phys.HitResult hit = splashHit;
        splashHit = null;

        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        // Paper の名前は noEffects だが、中身は「効果があったか」
        final boolean hadEffects = contents.hasEffects();
        final org.bukkit.event.entity.LingeringPotionSplashEvent event = CraftEventFactory.callLingeringPotionSplashEvent(potion, hit, cloud);

        if (!(event.isCancelled() || cloud.isRemoved()
                || (!event.allowsEmptyCreation() && hadEffects && !cloud.potionContents.hasEffects()))) {
            return true;
        }

        cloud.discard(null);

        return false;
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
     * VehicleExitEvent と EntityDismountEvent。乗り物から外す直前。Paper と同じく乗り物が世界にいないとき
     * (世界の生成中)は出さず、プラグインが別の乗り物に乗せ替えたら(乗り物が変わったら)取り消しと同じに扱う。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/Entity.java(removePassenger。this.valid は乗り物)
     *
     * @return 降りてよいか
     */
    public static boolean dismount(final Entity passenger, final Entity vehicle) {
        if (!vehicle.valid) {
            return true;
        }

        if (passenger instanceof LivingEntity exited
                && listening(org.bukkit.event.vehicle.VehicleExitEvent.getHandlerList())
                && vehicle.getBukkitEntity() instanceof org.bukkit.entity.Vehicle bukkitVehicle) {
            final org.bukkit.event.vehicle.VehicleExitEvent event =
                    new org.bukkit.event.vehicle.VehicleExitEvent(bukkitVehicle, exited.getBukkitLivingEntity(), true);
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

    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外が次元を移る直前。Paper 1.21.1 と同じく、門から出るときだけ EntityPortalExitEvent も出して
     * 行き先を作り直す。門の外(コマンドなど)では EntityTeleportEvent で変えた行き先は使われない(Paper 1.21.1 も同じ)。
     * 行き先の上下の向きは Paper と同じく今の向き(changeDimension は上下の向きを今のまま使う)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/Entity.java(changeDimension)
     *
     * <p>呼ぶ側は返したものを引数に入れ直す(呼び直すと Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     * @return 行き先。取り消されたら null。変わらなければ渡されたもの
     */
    public static net.minecraft.world.level.portal.DimensionTransition entityTeleport(
            final Entity entity, final net.minecraft.world.level.portal.DimensionTransition transition) {
        final boolean teleportListened = listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList());
        final boolean exitListened = entity.portalProcess != null
                && listening(org.bukkit.event.entity.EntityPortalExitEvent.getHandlerList());

        if (!teleportListened && !exitListened) {
            return transition;
        }

        org.bukkit.Location to = new org.bukkit.Location(transition.newLevel().getWorld(),
                transition.pos().x, transition.pos().y, transition.pos().z, transition.yRot(), entity.getXRot());
        net.minecraft.world.phys.Vec3 velocity = transition.speed();

        if (teleportListened) {
            final org.bukkit.event.entity.EntityTeleportEvent event;

            if (entity.portalProcess != null
                    && entity.portalProcess.isSamePortal((net.minecraft.world.level.block.EndGatewayBlock) net.minecraft.world.level.block.Blocks.END_GATEWAY)
                    && entity.level().getBlockEntity(entity.portalProcess.getEntryPosition())
                            instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
                event = new com.destroystokyo.paper.event.entity.EntityTeleportEndGatewayEvent(entity.getBukkitEntity(),
                        entity.getBukkitEntity().getLocation(), to,
                        new org.bukkit.craftbukkit.block.CraftEndGateway(to.getWorld(), gateway));
                event.callEvent();
            } else {
                event = CraftEventFactory.callEntityTeleportEvent(entity, to);
            }

            if (event.isCancelled() || event.getTo() == null) {
                return null;
            }

            to = event.getTo();
        }

        net.minecraft.world.level.portal.DimensionTransition result = transition;

        if (entity.portalProcess != null) {
            if (exitListened) {
                final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();
                final org.bukkit.event.entity.EntityPortalExitEvent event = new org.bukkit.event.entity.EntityPortalExitEvent(
                        bukkit, bukkit.getLocation(), to.clone(), bukkit.getVelocity(),
                        org.bukkit.craftbukkit.util.CraftVector.toBukkit(velocity));
                event.callEvent();

                if (!event.isCancelled() && event.getTo() != null) {
                    to = event.getTo().clone();
                    velocity = org.bukkit.craftbukkit.util.CraftVector.toNMS(event.getAfter());
                }
            }

            result = new net.minecraft.world.level.portal.DimensionTransition(
                    ((org.bukkit.craftbukkit.CraftWorld) to.getWorld()).getHandle(),
                    org.bukkit.craftbukkit.util.CraftLocation.toVec3D(to), velocity, to.getYaw(), to.getPitch(),
                    transition.missingRespawnBlock(), transition.postDimensionTransition());
        }

        if (entity.isRemoved()) {
            return null;
        }

        if (result.equals(transition)) {
            return transition;
        }

        return result;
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
            final net.minecraft.world.entity.projectile.Projectile projectile, final net.minecraft.world.phys.HitResult hitResult) {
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

    // ------------------------------------------------------------ リードを外す(EntityUnleashEvent)

    /**
     * EntityUnleashEvent(遠すぎる・乗り物に乗った)。vanilla の {@code dropLeash(true, true)} を囲む。
     * リードを落とさない指定なら、ここで {@code dropLeash(true, false)} する。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/Leashable.java(leashTooFarBehaviour)、Mob.java(startRiding)、
     * TamableAnimal.java(handleLeashAtDistance)
     *
     * @param cancellable 取り消しを見るか
     * @return vanilla の {@code dropLeash(true, true)} へ進んでよいか
     */
    public static boolean dropLeash(final net.minecraft.world.entity.Leashable leashable,
                                    final org.bukkit.event.entity.EntityUnleashEvent.UnleashReason reason,
                                    final boolean cancellable) {
        if (!listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList()) || !(leashable instanceof Entity entity)) {
            return true;
        }

        final org.bukkit.event.entity.EntityUnleashEvent event =
                new org.bukkit.event.entity.EntityUnleashEvent(entity.getBukkitEntity(), reason, true);

        if (!event.callEvent() && cancellable) {
            return false;
        }

        if (event.isDropLeash()) {
            return true;
        }

        leashable.dropLeash(true, false);

        return false;
    }

    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Leashable.tickLeash} の
     * {@code dropLeash(entity, true, true)} を囲む。本人が死んだときの理由は Paper と同じ PLAYER_UNLEASH。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/Leashable.java(tickLeash)
     */
    public static boolean unleashGone(final Entity entity, final net.minecraft.world.entity.Leashable leashable) {
        if (!listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.EntityUnleashEvent event = new org.bukkit.event.entity.EntityUnleashEvent(entity.getBukkitEntity(),
                entity.isAlive()
                        ? org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.HOLDER_GONE
                        : org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.PLAYER_UNLEASH,
                true);
        event.callEvent();

        if (event.isDropLeash()) {
            return true;
        }

        leashable.dropLeash(true, false);

        return false;
    }

    /**
     * EntityUnleashEvent(次元を移った)。{@code removeAfterChangingDimensions} の {@code dropLeash(true, false)} を囲む。
     * 既定はリードを落とさない。落とす指定なら自分で落として false。
     */
    public static boolean unleashDimension(final Entity entity, final net.minecraft.world.entity.Leashable leashable) {
        if (!leashable.isLeashed() || !listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.EntityUnleashEvent event = new org.bukkit.event.entity.EntityUnleashEvent(entity.getBukkitEntity(),
                org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.UNKNOWN, false);
        event.callEvent();

        if (!event.isDropLeash()) {
            return true;
        }

        leashable.dropLeash(true, true);

        return false;
    }

    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/projectile/AbstractArrow.java(playerTouch)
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

    /**
     * EntityTargetLivingEntityEvent(FOLLOW_LEADER)。子が大人へ歩き出す直前。
     *
     * @return 0 は取り消し、1 は歩く({@link #followLeaderTarget} が相手を返す)、2 は相手を外す
     */
    public static int followLeader(final net.minecraft.world.entity.Mob mob, final net.minecraft.world.entity.AgeableMob adult) {
        final org.bukkit.event.entity.EntityTargetLivingEntityEvent event = CraftEventFactory.callEntityTargetLivingEvent(
                mob, adult, org.bukkit.event.entity.EntityTargetEvent.TargetReason.FOLLOW_LEADER);
        followTarget = null;

        if (event.isCancelled()) {
            return 0;
        }

        if (event.getTarget() == null) {
            return 2;
        }

        if (((org.bukkit.craftbukkit.entity.CraftLivingEntity) event.getTarget()).getHandle() instanceof net.minecraft.world.entity.AgeableMob ageable) {
            followTarget = ageable;
        }

        return 1;
    }

    private static net.minecraft.world.entity.AgeableMob followTarget;

    /** {@link #followLeader} が 1 を返したときの相手。AgeableMob でない相手に変えられたら元の相手。 */
    public static net.minecraft.world.entity.AgeableMob followLeaderTarget(final net.minecraft.world.entity.AgeableMob adult) {
        final net.minecraft.world.entity.AgeableMob target = followTarget;
        followTarget = null;

        return target != null ? target : adult;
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
     * PlayerLeashEntityEvent(フェンスに繋ぐ・フェンスから自分へ)。{@code LeashFenceKnotEntity.interact} の
     * {@code setLeashedTo} を囲む。
     */
    public static boolean playerLeash(final net.minecraft.world.entity.Leashable leashed, final Entity holder, final Player player, final InteractionHand hand) {
        if (!listening(PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.21.1 の Paper は Entity を受けて、出したイベントを返す(Paper の LeashFenceKnotEntity.interact と同じ判定)
        // 読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/world/entity/decoration/LeashFenceKnotEntity.java:94
        return !(leashed instanceof final Entity leashedEntity)
            || !CraftEventFactory.callPlayerLeashEntityEvent(leashedEntity, holder, player, hand).isCancelled();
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
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の net/minecraft/world/entity/LivingEntity.java(knockback)、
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
     * <p>読んだ位置: Paper-Server@fb9c6c209c src/main/java/net/minecraft/world/entity/LivingEntity.java(Paper 1.21.1)(knockback)
     */
    public static void knockbackNonPositive(final LivingEntity entity, final double strength, double x, double z) {
        if (strength > 0.0 || (!listening(io.papermc.paper.event.entity.EntityKnockbackEvent.getHandlerList())
                    && !listening(org.bukkit.event.entity.EntityKnockbackEvent.getHandlerList()))) {
            return;
        }

        final net.minecraft.world.phys.Vec3 current = entity.getDeltaMovement();
        while (x * x + z * z < 1.0E-5F) {
            x = (Math.random() - Math.random()) * 0.01;
            z = (Math.random() - Math.random()) * 0.01;
        }

        final net.minecraft.world.phys.Vec3 push = new net.minecraft.world.phys.Vec3(x, 0.0, z).normalize().scale(strength);
        final double fx = current.x / 2.0 - push.x;
        final double fy = entity.onGround() ? Math.min(0.4, current.y / 2.0 + strength) : current.y;
        final double fz = current.z / 2.0 - push.z;
        final int result = knockback(entity, strength, fx - current.x, fy - current.y, fz - current.z);
        if (result == KNOCK_KEEP) {
            return;
        }

        entity.hasImpulse = true;
        entity.setDeltaMovement(result == KNOCK_REPLACE ? current.add(knockbackReplacement()) : new net.minecraft.world.phys.Vec3(fx, fy, fz));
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
     * {@code PrimedTnt.explode} が {@link #takeTntPrime} で受け取る。サーバー側でなければ出さない(vanilla もクライアント側では爆発させない)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/item/PrimedTnt.java:120(tick で discard より先に呼ぶ explode)、:157(explode で Explosive からイベントを作る)
     */
    public static void tntPrime(final net.minecraft.world.entity.Entity tnt) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return;
        }

        if (!(tnt.level() instanceof net.minecraft.server.level.ServerLevel)) {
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

    /**
     * ExplosionPrimeEvent(TNT 付きトロッコ)。CraftBukkit と同じく、半径を 4 + 乱数 × 1.5 × 強さ で 1 度だけ決めて出す。
     * 登録が無ければ乱数を引かずに null を返す(vanilla が explode の引数で引く)。
     */
    public static org.bukkit.event.entity.ExplosionPrimeEvent minecartPrime(final net.minecraft.world.entity.Entity cart,
                                                                         final double power) {
        if (org.bukkit.event.entity.ExplosionPrimeEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return null;
        }

        final org.bukkit.event.entity.ExplosionPrimeEvent event = new org.bukkit.event.entity.ExplosionPrimeEvent(
            cart.getBukkitEntity(), (float) (4.0D + cart.getRandom().nextDouble() * 1.5D * power), false);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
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

    private static boolean ramStarting;
    private static net.minecraft.world.entity.LivingEntity ramChanged;

    /**
     * {@code PrepareRamNearestTarget.start} の、相手を選ぶ文の前後で呼ぶ。
     *
     * <p>CraftBukkit はその文の ifPresent のラムダの中で EntityTargetLivingEntityEvent を出す。Shifu は選んだ相手を受け取る
     * {@code chooseRamPosition} の先頭で出し、そこへ来たのが {@code start} からかどうかをこの旗で見分ける
     * ({@code tick} も相手が動いたときに同じメソッドを呼ぶが、CraftBukkit はそこでは出さない)。
     */
    public static void ramStart(final boolean starting) {
        ramStarting = starting && org.bukkit.event.entity.EntityTargetEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    /**
     * EntityTargetLivingEntityEvent(ヤギが突進の相手を決めた)。{@code chooseRamPosition} の先頭。
     * {@link #ramStart} の間だけ出す。
     *
     * @return 渡された相手のまま vanilla を続けてよいか。false なら {@link #changedRamTarget} を見る
     *         (null なら取り消し。CraftBukkit と同じく、相手も位置も選ばなかったことにする)
     */
    public static boolean ramTarget(final net.minecraft.world.entity.Mob body, final net.minecraft.world.entity.LivingEntity target) {
        if (!ramStarting) {
            return true;
        }

        ramStarting = false;

        final org.bukkit.event.entity.EntityTargetLivingEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory
                .callEntityTargetLivingEvent(body, target, target instanceof net.minecraft.server.level.ServerPlayer
                        ? org.bukkit.event.entity.EntityTargetEvent.TargetReason.CLOSEST_PLAYER
                        : org.bukkit.event.entity.EntityTargetEvent.TargetReason.CLOSEST_ENTITY);

        if (event.isCancelled() || event.getTarget() == null) {
            ramChanged = null;

            return false;
        }

        final net.minecraft.world.entity.LivingEntity chosen = ((org.bukkit.craftbukkit.entity.CraftLivingEntity) event.getTarget()).getHandle();

        if (chosen == target) {
            return true;
        }

        ramChanged = chosen;

        return false;
    }

    /** {@link #ramTarget} が false を返したときの相手。取り消しなら null。 */
    public static net.minecraft.world.entity.LivingEntity changedRamTarget() {
        return ramChanged;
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

        return mob.getTarget() != target;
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
     * EntityTeleportEvent(シュルカーの瞬間移動、飼い主の元へ移る)。CraftBukkit の callEntityTeleportEvent と同じく、
     * 向きは今のまま、行き先を (x, y, z) にして出す。
     *
     * @return 行き先。取り消されたか、行き先が null にされたら null
     */
    public static org.bukkit.Location teleportTo(final net.minecraft.world.entity.Entity entity, final double x, final double y, final double z) {
        final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();
        final org.bukkit.Location from = bukkit.getLocation();
        final org.bukkit.event.entity.EntityTeleportEvent event = new org.bukkit.event.entity.EntityTeleportEvent(bukkit, from,
                new org.bukkit.Location(from.getWorld(), x, y, z, from.getYaw(), from.getPitch()));
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled() ? null : event.getTo();
    }

    /**
     * VehicleDestroyEvent(ボートが高い所から落ちて壊れる。壊した相手は null)。登録が無ければ出さずに true。
     *
     * @return 壊してよいか
     */
    public static boolean boatFallDestroy(final net.minecraft.world.entity.Entity boat) {
        if (org.bukkit.event.vehicle.VehicleDestroyEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return true;
        }

        final org.bukkit.event.vehicle.VehicleDestroyEvent event = new org.bukkit.event.vehicle.VehicleDestroyEvent(
                (org.bukkit.entity.Vehicle) boat.getBukkitEntity(), null);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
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
     * vanilla が行き先へ移して、ぶつからないと確かめた直後。
     * Paper は行き先を確かめたあと元の位置へ戻し、元の位置にいる状態で出す。
     * 行き先(今の位置)を控えて元の位置へ戻してから出し、通ればイベントの行き先へ移す。
     * プレイヤーは {@link ShifuEvents#randomTeleportPlayer} が PlayerTeleportEvent を出す。
     * 取り消されたら {@link ShifuEvents#chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/LivingEntity.java:4293
     *
     * @return 移ってよいか。取り消されたら false(元の位置にいる。vanilla が元の位置へ teleportTo して false を返す)
     */
    public static boolean randomTeleportMoved(final net.minecraft.world.entity.LivingEntity entity,
                                              final double fromX, final double fromY, final double fromZ) {
        if (!listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerTeleportEvent.getHandlerList())) {
            return true;
        }

        if (entity instanceof net.minecraft.server.level.ServerPlayer) {
            return ShifuEvents.randomTeleportPlayer((net.minecraft.server.level.ServerPlayer) entity, fromX, fromY, fromZ,
                    entity.getX(), entity.getY(), entity.getZ(), false) != 1;
        }

        if (!listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return true;
        }

        final double toX = entity.getX();
        final double toY = entity.getY();
        final double toZ = entity.getZ();
        entity.setPos(fromX, fromY, fromZ);

        final org.bukkit.World world = entity.getBukkitEntity().getWorld();
        final org.bukkit.event.entity.EntityTeleportEvent event = new org.bukkit.event.entity.EntityTeleportEvent(
                entity.getBukkitEntity(), new org.bukkit.Location(world, fromX, fromY, fromZ),
                new org.bukkit.Location(world, toX, toY, toZ));

        if (!event.callEvent() || event.getTo() == null) {
            ShifuEvents.chorusStop(entity);
            return false;
        }

        final org.bukkit.Location to = event.getTo();
        entity.teleportTo(to.getX(), to.getY(), to.getZ());

        return true;
    }

    /**
     * EntityDamageEvent(生き物でない実体が傷つく)。CraftBukkit の handleNonLivingEntityDamageEvent と同じ引数。
     *
     * @return 取り消されたか
     */
    public static boolean nonLivingDamage(final Entity entity, final net.minecraft.world.damagesource.DamageSource source,
                                           final float damage, final boolean ignoreInvulnerable) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return false;
        }

        return CraftEventFactory.handleNonLivingEntityDamageEvent(entity, source, damage, ignoreInvulnerable);
    }

    /**
     * PlayerItemFrameChangeEvent(REMOVE)。プレイヤーが額縁の中身を落とす直前(EntityDamageEvent のあと)。
     * プラグインが変えた物を入れてから落とす。
     *
     * @return 取り消されたか(hurt は true を返す。被害は取り消さず、中身の変化だけを取り消す)
     */
    public static boolean frameRemove(final net.minecraft.world.entity.decoration.ItemFrame frame,
                                      final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(io.papermc.paper.event.player.PlayerItemFrameChangeEvent.getHandlerList())
                || !(source.getEntity() instanceof net.minecraft.world.entity.player.Player)) {
            return false;
        }

        final io.papermc.paper.event.player.PlayerItemFrameChangeEvent event =
                new io.papermc.paper.event.player.PlayerItemFrameChangeEvent(
                        (org.bukkit.entity.Player) source.getEntity().getBukkitEntity(), (org.bukkit.entity.ItemFrame) frame.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(frame.getItem()),
                        io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction.REMOVE);

        if (!event.callEvent()) {
            return true;
        }

        frame.setItem(org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getItemStack()), false);

        return false;
    }

    /**
     * EntityDamageEvent(生き物でない実体が傷つく)で取り消されたか、イベントのあいだに取り除かれたか(額縁。CraftBukkit の
     * if の条件の || this.isRemoved() を、verify_additive が許す形にするためここで見る)。
     * 登録が無ければ取り除かれていても false を返す(vanilla は取り除かれた額縁でも dropItem まで進む)。
     */
    public static boolean nonLivingDamageOrGone(final Entity entity, final net.minecraft.world.damagesource.DamageSource source, final float damage, final boolean ignoreInvulnerable) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return false;
        }

        return nonLivingDamage(entity, source, damage, ignoreInvulnerable) || entity.isRemoved();
    }

    /**
     * PlayerItemFrameChangeEvent(PLACE)。{@code ItemFrame.interact} の {@code setItem(手の物)} を囲む。
     *
     * @return 0 = 取り消し(FAIL)、1 = vanilla、2 = 済み(差し替えた物を入れた)
     */
    public static int frameChange(final net.minecraft.world.entity.decoration.ItemFrame frame,
                                  final net.minecraft.world.entity.player.Player player,
                                  final net.minecraft.world.item.ItemStack itemStack) {
        if (!listening(io.papermc.paper.event.player.PlayerItemFrameChangeEvent.getHandlerList())) {
            return 1;
        }

        final io.papermc.paper.event.player.PlayerItemFrameChangeEvent event =
                new io.papermc.paper.event.player.PlayerItemFrameChangeEvent(
                        (org.bukkit.entity.Player) player.getBukkitEntity(), (org.bukkit.entity.ItemFrame) frame.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(itemStack),
                        io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction.PLACE);

        if (!event.callEvent()) {
            return 0;
        }

        final net.minecraft.world.item.ItemStack chosen = org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getItemStack());

        if (net.minecraft.world.item.ItemStack.matches(chosen, itemStack)) {
            return 1;
        }

        frame.setItem(chosen);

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
        return entity instanceof net.minecraft.world.entity.animal.Ocelot
                && ((net.minecraft.world.entity.animal.Ocelot) entity).isBaby()
                ? org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.OCELOT_BABY
                : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL;
    }

    // ------------------------------------------------------------ 組んだ生き物と巣を出るハチの湧きの取り消し

    /** カボチャで組んだゴーレムの湧きの理由。Paper の CarvedPumpkinBlock.spawnGolemInWorld と同じく種類で選ぶ。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason golemReason(final net.minecraft.world.entity.Entity golem) {
        return golem.getType() == net.minecraft.world.entity.EntityType.SNOW_GOLEM
                ? org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.BUILD_SNOWMAN
                : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.BUILD_IRONGOLEM;
    }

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
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/level/block/CarvedPumpkinBlock.java:95
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/level/block/WitherSkullBlock.java:83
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
            net.minecraft.advancements.CriteriaTriggers.SUMMONED_ENTITY.trigger(player, wither);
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
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason eggReason(final net.minecraft.world.entity.MobSpawnType reason) {
        return reason == net.minecraft.world.entity.MobSpawnType.DISPENSER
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

    // ------------------------------------------------------------ SpawnUtil の湧きの理由

    /** SpawnUtil.trySpawnMob の湧きの理由。Paper は呼び出し側が渡す(村人のゴーレムは VILLAGE_DEFENSE、ウォーデンは NATURAL、ほかは DEFAULT)。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason utilReason(final net.minecraft.world.entity.EntityType<?> type) {
        if (type == net.minecraft.world.entity.EntityType.IRON_GOLEM) {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.VILLAGE_DEFENSE;
        }
        if (type == net.minecraft.world.entity.EntityType.WARDEN) {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL;
        }
        return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT;
    }

    // ------------------------------------------------------------ 柵の結び目から外す

    /**
     * PlayerUnleashEntityEvent(柵の結び目を空の手で使い、結び目に繋がった生き物を外す)。{@code LeashFenceKnotEntity.interact} の
     * 結び目を消す枝の前で呼ぶ。聞いているプラグインがあれば、Paper と同じく生き物ごとに出して外す。
     *
     * @return 結び目を消してよいか(取り消されたものがあれば false)
     */
    public static boolean knotUnleash(final net.minecraft.world.entity.decoration.LeashFenceKnotEntity knot,
                                      final java.util.List<? extends net.minecraft.world.entity.Leashable> list,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return true;
        }

        boolean die = true;
        for (final net.minecraft.world.entity.Leashable mob : list) {
            if (mob.isLeashed() && mob.getLeashHolder() == knot) {
                boolean dropLeash = !player.hasInfiniteMaterials();
                if (mob instanceof net.minecraft.world.entity.Entity leashed) {
                    org.bukkit.event.player.PlayerUnleashEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerUnleashEntityEvent(leashed, player, hand, dropLeash);
                    dropLeash = event.isDropLeash();
                    if (event.isCancelled()) {
                        die = false;
                        continue;
                    }
                }
                mob.dropLeash(true, dropLeash);
            }
        }
        return die;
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

    /** {@code Mob.setTarget} を EntityTargetEvent を出さずに通す(Paper の fireEvent が false のとき)。 */
    public static void setTargetQuiet(final Mob mob, final LivingEntity target) {
        settingTarget = true;
        mob.setTarget(target);
        settingTarget = false;
    }

    // ------------------------------------------------------------ convertTo を通らない変身

    /**
     * EntityTransformEvent。キノコウシを刈る、村人が雷に打たれる、オタマジャクシが育つ。vanilla は {@code convertTo} を通らない。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/npc/Villager.java(thunderHit)、MushroomCow.java(shear)、animal/frog/Tadpole.java(ageUp)
     *
     * @return 変身してよいか
     */
    public static boolean transformDirect(final Mob original, final Mob converted,
                                          final EntityTransformEvent.TransformReason reason) {
        if (converted.spawnReason == null) {
            converted.spawnReason = spawnReasonOf(reason);
        }

        if (!listening(EntityTransformEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityTransformEvent(original, converted, reason).isCancelled();
    }

    /**
     * EntityTransformEvent(SHEARED)。vanilla は牛の位置を決める前に元の個体を消すので、消す前に出す。
     * Paper は位置・体力・向き・名前・persistence・無敵を入れた牛を渡すので、vanilla がこのあと入れるのと同じ値を
     * 先に入れてから出す(vanilla があとで同じ値を入れ直すので結果は変わらない)。
     * {@code cow} が null の版は牛が消したあとで作られるので、見せるための牛を別に作る(プラグインが変えた分は残らない)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/animal/MushroomCow.java:211
     *
     * @return 変身してよいか
     */
    public static boolean transformShear(final Mob mooshroom, final Mob cow) {
        if (!listening(EntityTransformEvent.getHandlerList())) {
            return true;
        }

        final Mob shown = cow != null ? cow : net.minecraft.world.entity.EntityType.COW.create(
                ((org.bukkit.craftbukkit.CraftWorld) mooshroom.getBukkitEntity().getWorld()).getHandle());

        if (shown == null) {
            return true;
        }

        final org.bukkit.Location at = mooshroom.getBukkitEntity().getLocation();
        shown.moveTo(at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
        shown.setHealth(mooshroom.getHealth());
        shown.yBodyRot = mooshroom.yBodyRot;

        if (mooshroom.hasCustomName()) {
            shown.setCustomName(mooshroom.getCustomName());
            shown.setCustomNameVisible(mooshroom.isCustomNameVisible());
        }

        if (mooshroom.isPersistenceRequired()) {
            shown.setPersistenceRequired();
        }

        shown.setInvulnerable(mooshroom.isInvulnerable());

        return !CraftEventFactory.callEntityTransformEvent(mooshroom, shown, EntityTransformEvent.TransformReason.SHEARED).isCancelled();
    }

    // ------------------------------------------------------------ ドラゴンの壁壊し

    /** {@link #dragonWallsPaper} が済ませたときの、checkWalls の戻り値(壁に当たったか)。 */
    private static boolean dragonHit;

    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のその版の checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     * <p>読んだ位置: Paper-Server@fb9c6c209c src/main/java/net/minecraft/world/entity/boss/enderdragon/EnderDragon.java(Paper 1.21.1)(checkWalls)
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.Level level = dragon.level();
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean bl = false;
        int i = net.minecraft.util.Mth.floor(box.minX);
        int j = net.minecraft.util.Mth.floor(box.minY);
        int k = net.minecraft.util.Mth.floor(box.minZ);
        int l = net.minecraft.util.Mth.floor(box.maxX);
        int m = net.minecraft.util.Mth.floor(box.maxY);
        int n = net.minecraft.util.Mth.floor(box.maxZ);

        for (int o = i; o <= l; o++) {
            for (int p = j; p <= m; p++) {
                for (int q = k; q <= n; q++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(o, p, q);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    if (!blockState.isAir() && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_TRANSPARENT)) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            bl = true;
                        }
                    }
                }
            }
        }

        dragonHit = bl;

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
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(level, dragon, null, null, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY, net.minecraft.core.particles.ParticleTypes.EXPLOSION, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos blockPos2 = new net.minecraft.core.BlockPos(i + dragon.getRandom().nextInt(l - i + 1), j + dragon.getRandom().nextInt(m - j + 1), k + dragon.getRandom().nextInt(n - k + 1));
        level.levelEvent(2008, blockPos2, 0);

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
     * <p>読んだ位置: Paper-Server@fb9c6c209c src/main/java/net/minecraft/world/entity/boss/enderdragon/EnderDragon.java(Paper 1.21.1)(checkWalls)
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level();
        org.bukkit.Material blockId = block.getType();
        if (blockId.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = craftBlock.getNMS().hasBlockEntity() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootParams.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootParams.Builder((net.minecraft.server.level.ServerLevel) level)).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(blockposition)).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            craftBlock.getNMS().getDrops(loottableinfo_builder).forEach((itemstack) -> {
                net.minecraft.world.level.block.Block.popResource(level, blockposition, itemstack);
            });
            craftBlock.getNMS().spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, blockposition, net.minecraft.world.item.ItemStack.EMPTY, false);
        }
        org.bukkit.block.Block tntBlock = org.bukkit.craftbukkit.block.CraftBlock.at(level, blockposition);
        if (!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getIndirectSourceEntity().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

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

    // ------------------------------------------------------------ 防具立ての EntityDeathEvent

    private static java.util.List<net.minecraft.world.entity.Entity.DefaultDrop> armorStandDrops;
    private static net.minecraft.world.entity.decoration.ArmorStand armorStandFired;

    /** {@code brokenByPlayer} で本体を落とす前と {@code brokenByAnything} の頭。落とし物を控え始める(2 度目は何もしない)。 */
    public static void armorStandBegin() {
        if (armorStandDrops == null) {
            armorStandDrops = ShifuEvents.beginDeathDrops();
        }
    }

    /**
     * EntityDeathEvent(防具立てが壊れた)。{@code brokenByAnything} の末尾。控えた落とし物を載せて出す。
     * 取り消しは {@code LivingEntity} の死亡と同じく効かない(落とし物は出て、{@code kill} も進む)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/decoration/ArmorStand.java(brokenByAnything、kill)
     */
    public static void armorStandDeath(final net.minecraft.world.entity.decoration.ArmorStand stand,
                                       final net.minecraft.world.damagesource.DamageSource source) {
        final java.util.List<net.minecraft.world.entity.Entity.DefaultDrop> drops = armorStandDrops;
        armorStandDrops = null;

        if (drops == null) {
            return;
        }

        armorStandFired = stand;
        ShifuEvents.entityDeath(stand, source, drops);
    }

    /**
     * EntityDeathEvent(壊れずに消える {@code ArmorStand.kill})。直前に {@link #armorStandDeath} が出していれば出さない。
     *
     * @return 消してよいか
     */
    public static boolean armorStandKill(final net.minecraft.world.entity.decoration.ArmorStand stand) {
        final net.minecraft.world.damagesource.DamageSource source = armorStandSourceFor == stand ? armorStandSource : null;
        armorStandSourceFor = null;
        armorStandSource = null;

        if (armorStandFired == stand) {
            armorStandFired = null;

            return true;
        }

        if (!listening(EntityDeathEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityDeathEvent(stand, source != null ? source : stand.damageSources().genericKill()).isCancelled();
    }

    private static net.minecraft.world.entity.decoration.ArmorStand armorStandSourceFor;
    private static net.minecraft.world.damagesource.DamageSource armorStandSource;

    /**
     * {@code ArmorStand.hurt} の BYPASSES_INVULNERABILITY(奈落・/kill)と creative のプレイヤーの経路で、{@code kill} の直前。
     * 次の {@link #armorStandKill} が EntityDeathEvent に載せる被害の元を控える。Paper はこの 2 か所で
     * {@code kill(source)} を呼び、その元でイベントを出す(ほかの経路は壊れたときに出し済みで、kill では出さない)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server@fb9c6c209 src/main/java/net/minecraft/world/entity/decoration/ArmorStand.java:498,544
     */
    public static void armorStandSource(final net.minecraft.world.entity.decoration.ArmorStand stand,
                                        final net.minecraft.world.damagesource.DamageSource source) {
        if (listening(EntityDeathEvent.getHandlerList())) {
            armorStandSourceFor = stand;
            armorStandSource = source;
        }
    }

    /**
     * EntityDeathEvent(エンダードラゴンを kill で消す)。{@code EnderDragon.kill} の頭。取り消されたら消さない(Paper と同じ)。
     *
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/boss/enderdragon/EnderDragon.java(kill)
     *
     * @return 消してよいか
     */
    public static boolean dragonKill(final net.minecraft.world.entity.LivingEntity dragon) {
        if (!listening(EntityDeathEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityDeathEvent(dragon, dragon.damageSources().genericKill()).isCancelled();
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
     * <p>読んだ位置(Paper 1.21.1): Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/animal/Cat.java(giveMorningGift)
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
