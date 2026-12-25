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

// @1.18.2..
import net.minecraft.core.Holder;
// @end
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
// @1.21.3..
import net.minecraft.world.entity.Leashable;
// @1.16.1..
import net.minecraft.world.entity.LightningBolt;
// @..1.15.2
import net.minecraft.world.entity.global.LightningBolt;
// @end
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
// @1.17..
import net.minecraft.world.entity.animal.axolotl.Axolotl;
// @1.21.3..
import net.minecraft.world.entity.decoration.ArmorStand;
// @end
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
// @1.16.1..
import net.minecraft.world.entity.projectile.FishingHook;
// @..1.15.2
import net.minecraft.world.entity.fishing.FishingHook;
// @end
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
// @1.21.11..
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
// @..1.21.10
import net.minecraft.world.entity.projectile.AbstractArrow;
// @1.21.5..1.21.10
import net.minecraft.world.entity.projectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.ThrownSplashPotion;
// @1.21.3..1.21.4
import net.minecraft.world.entity.projectile.ThrownPotion;
// @1.20.4..
import net.minecraft.world.entity.vehicle.VehicleEntity;
// @end
import net.minecraft.world.item.ItemStack;
// @1.21.11..
import net.minecraft.world.level.gamerules.GameRules;
// @..1.21.10
import net.minecraft.world.level.GameRules;
// @end
import net.minecraft.world.phys.AABB;
// @1.21.3..
import net.minecraft.world.phys.HitResult;
// @end

// @1.19.2..
import org.bukkit.craftbukkit.CraftEquipmentSlot;
// @1.20.4..
import org.bukkit.craftbukkit.damage.CraftDamageSource;
// @end
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.event.HandlerList;
// @1.16.3..
import org.bukkit.event.entity.ArrowBodyCountChangeEvent;
// @end
import org.bukkit.event.entity.BatToggleSleepEvent;
import org.bukkit.event.entity.EntityAirChangeEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
// @1.16.5..
import org.bukkit.event.entity.EntityExhaustionEvent;
// @end
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
// @1.20.4..
import org.bukkit.event.entity.EntityRemoveEvent;
// @end
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTransformEvent;
// @1.21.3..
import org.bukkit.event.entity.EntityUnleashEvent;
// @end
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
// @1.19.4..
import org.bukkit.event.player.PlayerExpCooldownChangeEvent;
// @end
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

// EntityEvents.expChange @..1.21.1
    /** PlayerExpChangeEvent。Paper と同じく、残りが正のときだけ出す。 */
    public static int expChange(final Player player, final int amount) {
        if (amount <= 0 || !listening(org.bukkit.event.player.PlayerExpChangeEvent.getHandlerList())) {
            return amount;
        }

        return CraftEventFactory.callPlayerExpChangeEvent(player, amount).getAmount();
    }

    // ------------------------------------------------------------ 自然湧き


// EntityEvents.naturallySpawnCreatures @..1.21.1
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

// EntityEvents.naturallySpawnCreatures @1.21.3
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

// EntityEvents.naturallySpawnCreatures @1.21.4..26.3
    /**
     * PlayerNaturallySpawnCreaturesEvent。1 tick に 1 度、湧きを始める前に
     * プレイヤーごとに出す。イベントは各 ServerPlayer に控えて、chunk を選ぶときに読む。
     *
     * <p>半径の既定は Paper と同じ min(spigot の mob-spawn-range, 視距離, 8) チャンク。
     * 8 チャンクは vanilla の判定(16384 = 128 の 2 乗)と同じなので、
     * プラグインが縮めない限り vanilla と同じ範囲になる。
     *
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

// EntityEvents.naturallySpawnCreatures @26.4.1..
    /**
     * PlayerNaturallySpawnCreaturesEvent。1 tick に 1 度、湧きを始める前に
     * プレイヤーごとに出す。イベントは各 ServerPlayer に控えて、chunk を選ぶときに読む。
     *
     * <p>半径の既定は Paper と同じ min(paper の mob-spawn-range, 視距離, 8) チャンク。
     * 8 チャンクは vanilla の判定(16384 = 128 の 2 乗)と同じなので、
     * プラグインが縮めない限り vanilla と同じ範囲になる。
     *
     */
    public static void naturallySpawnCreatures(final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.PlayerNaturallySpawnCreaturesEvent.getHandlerList())) {
            return;
        }

        for (final ServerPlayer player : level.players()) {
            int chunkRange = Math.min(level.paperConfig().entities.spawning.mobSpawnRange, player.getBukkitEntity().getViewDistance());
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

// EntityEvents.combustByEntity @..1.21.1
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
    /** イベントの秒数が vanilla と違えば自分で点火して false。同じならフラグを立てて vanilla に任せる。 */
    /**
     * EntityCombustByEntityEvent(矢、小さな火の玉)。{@code igniteForSeconds(5)} を囲む。
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean combustByEntity(final Entity combuster, final Entity entity, final int seconds) {
        if (!listening(EntityCombustEvent.getHandlerList())) {
            return true;
        }

        // 1.20.6 のコンストラクタは秒数を int で取る(26.2 は float)
        final org.bukkit.event.entity.EntityCombustByEntityEvent event =
                new org.bukkit.event.entity.EntityCombustByEntityEvent(
                        combuster.getBukkitEntity(), entity.getBukkitEntity(), seconds);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), seconds);
    }

// EntityEvents.ignite @1.20.5..1.21.1
    private static boolean ignite(final Entity entity, final float duration, final float vanilla) {
        if (duration != vanilla) {
            entity.igniteForTicks(Mth.floor(duration * 20.0F));

            return false;
        }

        return true;
    }

// EntityEvents.ignite @1.21.3..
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
    /** イベントの秒数が vanilla と違えば自分で点火して false。同じならフラグを立てて vanilla に任せる。 */
    private static boolean ignite(final Entity entity, final float duration, final float vanilla) {
        if (duration != vanilla) {
            entity.igniteForTicks(Mth.floor(duration * 20.0F));

            return false;
        }

        return true;
    }

// EntityEvents.ignite @1.20..1.20.4
    private static boolean ignite(final Entity entity, final float duration, final float vanilla) {
        if (duration != vanilla) {
            entity.setRemainingFireTicks(Mth.floor(duration * 20.0F));

            return false;
        }

        return true;
    }


// EntityEvents.lavaContact @1.18..1.19.4
    /**
     * 最後に触れた溶岩の位置を控える。{@link #lavaIgnite} が EntityCombustByBlockEvent に載せる。
     * Paper は同じものを {@code lastLavaContact} というフィールドに持つ。
     */
    public static void lavaContact(final Entity entity, final net.minecraft.world.level.material.FluidState fluidState,
                                   final net.minecraft.core.BlockPos pos) {
        if ((!listening(EntityCombustEvent.getHandlerList()) && !listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()))
                || !fluidState.is(net.minecraft.tags.FluidTags.LAVA)) {
            return;
        }

        entity.shifuLastLavaContact = pos.immutable();
    }

// EntityEvents.lavaContact @1.20..1.21.1
    /**
     * 最後に触れた溶岩の位置を控える。{@link #lavaIgnite} が EntityCombustByBlockEvent に載せる。
     * Paper は同じものを {@code lastLavaContact} というフィールドに持つ。
     */
    public static void lavaContact(final Entity entity, final net.minecraft.world.level.material.FluidState fluidState,
                                   final net.minecraft.core.BlockPos pos) {
        if ((!listening(EntityCombustEvent.getHandlerList()) && !listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()))
                || !fluidState.is(net.minecraft.tags.FluidTags.LAVA)) {
            return;
        }

        entity.shifuLastLavaContact = pos.immutable();
    }

// EntityEvents.lavaContact @1.21.3..1.21.4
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

// EntityEvents.lavaContact @1.21.5..
    /**
     * EntityCombustByBlockEvent(溶岩)。{@code Entity.lavaIgnite} の {@code igniteForSeconds(15.0F)} を囲む。
     * Paper と同じく、生き物で、まだ燃えていないときだけ出す。それ以外は EntityCombustEvent も出さない。
     *
     */
    public static void lavaContact(final Entity entity, final net.minecraft.world.level.material.FluidState fluidState,
                                   final net.minecraft.core.BlockPos pos) {
        if ((!listening(EntityCombustEvent.getHandlerList()) && !listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()))
                || !fluidState.is(net.minecraft.tags.FluidTags.LAVA)) {
            return;
        }

        entity.shifuLastLavaContact = pos.immutable();
    }


// EntityEvents.lavaContact @1.16.1..1.17.1
    /**
     * 最後に触れた溶岩の位置を控える。{@link #lavaIgnite} が EntityCombustByBlockEvent に載せる。
     * Paper は同じものを {@code lastLavaContact} というフィールドに持つ。
     */
    public static void lavaContact(final Entity entity, final net.minecraft.world.level.material.FluidState fluidState,
                                   final net.minecraft.core.BlockPos pos) {
        if (!listening(EntityCombustEvent.getHandlerList()) || !fluidState.is(net.minecraft.tags.FluidTags.LAVA)) {
            return;
        }

        entity.shifuLastLavaContact = pos.immutable();
    }

// EntityEvents.lavaIgnite @1.21.3..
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

// EntityEvents.lavaIgnite @1.20..1.21.1
    /**
     * EntityCombustByBlockEvent(溶岩)。{@code Entity.lavaHurt} の {@code igniteForSeconds(15)} を囲む。
     * Paper と同じく、生き物で、まだ燃えていないときだけ出す。それ以外は EntityCombustEvent も出さない。
     *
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

// EntityEvents.lavaIgnite @1.16.1..1.19.4
    /**
     * EntityCombustByBlockEvent(溶岩)。{@code Entity.lavaHurt} の {@code setSecondsOnFire(15)} を囲む。
     * Paper と同じく、生き物で、まだ燃えていないときだけ出す。それ以外は EntityCombustEvent も出さない。
     *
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
                : org.bukkit.craftbukkit.block.CraftBlock.at(entity.level, lava);
        final EntityCombustByBlockEvent event = new EntityCombustByBlockEvent(block, entity.getBukkitEntity(), 15);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), 15);
    }


// EntityEvents.lavaIgnite @1.14.3..1.15.2
    /**
     * EntityCombustByBlockEvent(溶岩)。{@code Entity.lavaHurt} の {@code setSecondsOnFire(15)} を囲む。
     * Paper と同じく、生き物で、まだ燃えていないときだけ出す。それ以外は EntityCombustEvent も出さない。
     * 1.15.2 の Paper は溶岩のブロックを渡さない(null)。
     *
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

        final EntityCombustByBlockEvent event = new EntityCombustByBlockEvent(null, entity.getBukkitEntity(), 15);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), 15);
    }


// EntityEvents.lavaIgnite @..1.14.2
    /**
     * EntityCombustByBlockEvent(溶岩)。{@code Entity.lavaHurt} の {@code setSecondsOnFire(15)} を囲む。
     * Paper と同じく、生き物で、まだ燃えていないときだけ出す。それ以外は EntityCombustEvent も出さない。
     * 1.15.2 の Paper は溶岩のブロックを渡さない(null)。
     *
     *
     * @return vanilla の行へ進んでよいか
     */
    public static boolean lavaIgnite(final Entity entity) {
        if (!listening(EntityCombustEvent.getHandlerList())) {
            return true;
        }

        if (!(entity instanceof LivingEntity) || entity.remainingFireTicks > 0) { // 1.14.2 に getter は無い
            return true;
        }

        final EntityCombustByBlockEvent event = new EntityCombustByBlockEvent(null, entity.getBukkitEntity(), 15);

        if (!event.callEvent()) {
            return false;
        }

        return ignite(entity, event.getDuration(), 15);
    }

// EntityEvents.combustByEntity @1.21.3..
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

// EntityEvents.lightningCombust @1.21.3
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

// EntityEvents.lightningCombust @1.21.4..
    /**
     * EntityCombustByEntityEvent(雷)。{@code Entity.thunderHit} の {@code igniteForSeconds(8.0F)} を囲む。
     * 取り消されたら、直前に足した残り火の 1 tick を戻す(Paper と同じ)。
     *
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

// EntityEvents.lightningHanging @26.1.2..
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

// EntityEvents.lightningHanging @1.21.3..26.1.1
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
                HangingBreakEvent.RemoveCause.ENTITY).callEvent();
    }
// @..1.21.1




// @end

    // ------------------------------------------------------------ 押し

// EntityEvents.pusher @1.19.3..
    private static Entity pusher;
// EntityEvents.pushee @1.19.3..
    private static Entity pushee;

// EntityEvents.pushedBy @1.19.3..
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

// EntityEvents.pushed @1.21.11..
    /**
     * EntityPushedByEntityAttackEvent。{@code Entity.push(xa, ya, za)} の代入を囲む。
     * 主が置かれていなければ出さない(Paper も主が null なら出さない)。
     *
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

// EntityEvents.pushed @1.21.3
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
        entity.hasImpulse = true;

        return false;
    }

// EntityEvents.pushed @1.21.4..1.21.10
    /**
     * EntityPushedByEntityAttackEvent。{@code Entity.push(xa, ya, za)} の代入を囲む。
     * 主が置かれていなければ出さない(Paper も主が null なら出さない)。
     *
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
        entity.hasImpulse = true;

        return false;
    }

// EntityEvents.pushed @1.20.6..1.21.1
    /**
     * EntityPushedByEntityAttackEvent。{@code Entity.push(x, y, z)} の本体を囲む。
     * 主が置かれていなければ出さない(Paper も主が null なら出さない)。
     * 置かれていれば、この push の相手かどうかに関わらず消す。額縁や絵は push を上書きしていて
     * ここを通らないので、消さないと次にどれかが押されるまで主と相手がフィールドに残る。
     *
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

// EntityEvents.pushed @1.20..1.20.5
    /**
     * EntityPushedByEntityAttackEvent。{@code Entity.push(x, y, z)} の本体を囲む。
     * 主が置かれていなければ出さない(Paper も主が null なら出さない)。
     * 置かれていれば、この push の相手かどうかに関わらず消す。額縁や絵は push を上書きしていて
     * ここを通らないので、消さないと次にどれかが押されるまで主と相手がフィールドに残る。
     *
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
                        entity.getBukkitEntity(), by.getBukkitEntity(), new org.bukkit.util.Vector(x, y, z)); // 1.20.5 は Cause を受けない

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.util.Vector delta = event.getAcceleration();

        if (delta.getX() == x && delta.getY() == y && delta.getZ() == z) {
            return true;
        }

        entity.setDeltaMovement(entity.getDeltaMovement().add(delta.getX(), delta.getY(), delta.getZ()));
        entity.hasImpulse = true;

        return false;
    }

// EntityEvents.pushed @1.19.3..1.19.4
    /**
     * EntityPushedByEntityAttackEvent。{@code Entity.push(x, y, z)} の本体を囲む。
     * 主が置かれていなければ出さない(Paper も主が null なら出さない)。
     * 置かれていれば、この push の相手かどうかに関わらず消す。額縁や絵は push を上書きしていて
     * ここを通らないので、消さないと次にどれかが押されるまで主と相手がフィールドに残る。
     *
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
                        entity.getBukkitEntity(), by.getBukkitEntity(), new org.bukkit.util.Vector(x, y, z));

        if (!event.callEvent()) {
            return false;
        }

        final org.bukkit.util.Vector delta = event.getAcceleration();

        if (delta.getX() == x && delta.getY() == y && delta.getZ() == z) {
            return true;
        }

        entity.setDeltaMovement(entity.getDeltaMovement().add(delta.getX(), delta.getY(), delta.getZ()));
        entity.hasImpulse = true;

        return false;
    }
// @..1.21.1

// @..1.19.2
    // EntityPushedByEntityAttackEvent は Paper API に無い
// @..1.18.2

// @end

    // ------------------------------------------------------------ 落とし物

// EntityEvents.dropItem @1.21.3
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

// EntityEvents.dropItem @1.21.4..
    /**
     * EntityDropItemEvent。{@code Entity.spawnAtLocation} の {@code addFreshEntity} の直前。
     *
     * <p>未対応: 死亡ドロップの控え中は Paper は出さない(EntityDeathEvent に載せるだけ)が、
     * Shifu は控えの状態を発火層の外から見られないので出す。
     *
     */
    public static boolean dropItem(final Entity dropper, final ItemEntity item) {
        if (!listening(EntityDropItemEvent.getHandlerList())) {
            return true;
        }

        return new EntityDropItemEvent(dropper.getBukkitEntity(), (org.bukkit.entity.Item) item.getBukkitEntity()).callEvent();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ リード

// EntityEvents.playerUnleash @1.21.3
    /**
     * PlayerUnleashEntityEvent(プレイヤーが手で外す)。{@code Entity.interact} の
     * {@code dropLeash(true, 落とすか)} を囲む。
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

// EntityEvents.playerUnleash @1.21.4..1.21.5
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

// EntityEvents.playerUnleash @1.21.6..
    /**
     * PlayerUnleashEntityEvent(プレイヤーが手で外す)。{@code Entity.interact} の
     * {@code removeLeash / dropLeash} を囲む。
     *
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

// EntityEvents.resendLeash @1.21.3..
    private static void resendLeash(final Entity entity, final Leashable leashable, final Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityLinkPacket(entity, leashable.getLeashHolder()));
        }
    }

// EntityEvents.unleash @1.21.4..
    private static void unleash(final Leashable leashable, final boolean drop) {
        if (drop) {
            leashable.dropLeash();
        } else {
            leashable.removeLeash();
        }
    }

// EntityEvents.unleash @1.21.3
    private static void unleash(final Leashable leashable, final boolean drop) {
        if (drop) {
            leashable.dropLeash(true, true);
        } else {
            leashable.dropLeash(true, false);
        }
    }

// EntityEvents.dropLeash @1.21.4..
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

// EntityEvents.dropLeash @1.21.3
    /**
     * EntityUnleashEvent(距離・騎乗・ボートの破壊で外れる)。vanilla の {@code dropLeash(true, true)} を囲む。
     * リードを落とさない指定なら、ここで {@code dropLeash(true, false)} する。
     *
     * <p>Paper は呼び出し側に {@code boolean dropLeash = true;} を置いて {@code if} で分けていた。
     * その局所変数と分岐は登録が無くても走るので、発火層に入れた。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Leashable.java.patch、
     * Mob.java.patch(startRiding)、vehicle/boat/AbstractBoat.java.patch(remove)
     *
     * @param cancellable 取り消しを見るか。ボートの破壊では Paper も見ない
     * @return vanilla の {@code dropLeash(true, true)} へ進んでよいか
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

        leashable.dropLeash(true, false);

        return false;
    }

// EntityEvents.shearHand @1.21.3..
    private static InteractionHand shearHand;




// EntityEvents.unleashHandled @..1.21.1
    private static boolean unleashHandled;
// EntityEvents.unleashHandled @1.21.3..
    private static boolean unleashHandled;

// EntityEvents.shearHand @1.21.3..
    /** ハサミで全部外すとき、{@code dropAllLeashConnections} に渡す手を置く。 */
    public static void shearHand(final InteractionHand hand) {
        if (listening(EntityUnleashEvent.getHandlerList())) {
            shearHand = hand;
        }
    }

// EntityEvents.unleashSelf @1.21.4..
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

// EntityEvents.unleashSelf @1.21.3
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

        leashable.dropLeash(true, false);
        unleashHandled = true;

        return 2;
    }

// EntityEvents.unleashEach @1.21.4..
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

// EntityEvents.unleashEach @1.21.3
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
                leashable.dropLeash(true, false);
                unleashHandled = true;
            }
        }

        return kept;
    }




// EntityEvents.takeUnleashHandled @..1.21.1
    /** 直前の {@link #unleashSelf} / {@link #unleashEach} で、落とさずに外した個体があったか。 */
    public static boolean takeUnleashHandled() {
        final boolean handled = unleashHandled;
        unleashHandled = false;

        return handled;
    }

// EntityEvents.takeUnleashHandled @1.21.3..
    /** 直前の {@link #unleashSelf} / {@link #unleashEach} で、落とさずに外した個体があったか。 */
    public static boolean takeUnleashHandled() {
        final boolean handled = unleashHandled;
        unleashHandled = false;

        return handled;
    }

// EntityEvents.unleashGone @26.1.2..
    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Leashable.tickLeash} の
     * ゲームルールの if/else を囲む。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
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

// EntityEvents.unleashGone @1.21.11..26.1.1
    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Leashable.tickLeash} の
     * ゲームルールの if/else を囲む。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
     */
    public static boolean unleashGone(final ServerLevel level, final Entity entity, final Leashable leashable) {
        if (!listening(EntityUnleashEvent.getHandlerList())) {
            return true;
        }

        final boolean drop = level.getGameRules().get(GameRules.ENTITY_DROPS);
        final EntityUnleashEvent event = new EntityUnleashEvent(entity.getBukkitEntity(),
                EntityUnleashEvent.UnleashReason.HOLDER_GONE,
                drop);
        event.callEvent();

        if (event.isDropLeash() == drop) {
            return true;
        }

        unleash(leashable, event.isDropLeash());

        return false;
    }

// EntityEvents.unleashGone @1.21.4..1.21.7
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

        final boolean drop = level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS);
        final EntityUnleashEvent event = new EntityUnleashEvent(entity.getBukkitEntity(),
                EntityUnleashEvent.UnleashReason.HOLDER_GONE,
                drop);
        event.callEvent();

        if (event.isDropLeash() == drop) {
            return true;
        }

        unleash(leashable, event.isDropLeash());

        return false;
    }

// EntityEvents.unleashGone @1.21.8..1.21.10
    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Leashable.tickLeash} の
     * ゲームルールの if/else を囲む。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
     */
    public static boolean unleashGone(final ServerLevel level, final Entity entity, final Leashable leashable) {
        if (!listening(EntityUnleashEvent.getHandlerList())) {
            return true;
        }

        final boolean drop = level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS);
        final EntityUnleashEvent event = new EntityUnleashEvent(entity.getBukkitEntity(),
                EntityUnleashEvent.UnleashReason.HOLDER_GONE,
                drop);
        event.callEvent();

        if (event.isDropLeash() == drop) {
            return true;
        }

        unleash(leashable, event.isDropLeash());

        return false;
    }

// EntityEvents.unleashGone @1.21.3
    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Leashable.tickLeash} の
     * {@code dropLeash(entity, true, ゲームルール)} を囲む。本人が死んだときの理由は Paper と同じ PLAYER_UNLEASH。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
     * <p>読んだ位置(Paper 1.21.3): Paper-Server/src/main/java/net/minecraft/world/entity/Leashable.java(tickLeash)
     */
    public static boolean unleashGone(final ServerLevel level, final Entity entity, final Leashable leashable) {
        if (!listening(EntityUnleashEvent.getHandlerList())) {
            return true;
        }

        final boolean drop = level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS);
        final EntityUnleashEvent event = new EntityUnleashEvent(entity.getBukkitEntity(),
                entity.isAlive() ? EntityUnleashEvent.UnleashReason.HOLDER_GONE : EntityUnleashEvent.UnleashReason.PLAYER_UNLEASH,
                drop);
        event.callEvent();

        if (event.isDropLeash() == drop) {
            return true;
        }

        unleash(leashable, event.isDropLeash());

        return false;
    }

// EntityEvents.unleashDimension @1.21.4..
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

// EntityEvents.unleashDimension @1.21.3
    /**
     * EntityUnleashEvent(次元を移った)。{@code removeAfterChangingDimensions} の {@code dropLeash(true, false)} を囲む。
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

        leashable.dropLeash(true, true);

        return false;
    }

// EntityEvents.playerLeash @1.21.6..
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

// EntityEvents.playerLeash @1.21.3..1.21.5
    /**
     * PlayerLeashEntityEvent(フェンスに繋ぐ・フェンスから自分へ)。{@code LeashFenceKnotEntity.interact} の
     * {@code setLeashedTo} を囲む。
     */
    public static boolean playerLeash(final Leashable leashed, final Entity holder, final Player player, final InteractionHand hand) {
        if (!listening(PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.21.5 の Paper は Entity を受けて、出したイベントを返す(Paper の LeashFenceKnotEntity.interact と同じ判定)
        return !(leashed instanceof final Entity leashedEntity)
            || !CraftEventFactory.callPlayerLeashEntityEvent(leashedEntity, holder, player, hand).isCancelled();
    }

// EntityEvents.unleashByPlayer @1.21..1.21.1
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

// EntityEvents.unleashByPlayer @1.20.5..1.20.6
    /**
     * PlayerUnleashEntityEvent(持ち主が手で外す)。1.20.6 は Mob.interact が外す。
     *
     * <p>縄を落とすか(vanilla の {@code !player.hasInfiniteMaterials()})もここで求める。
     * 差し込み側で引数に書いていたときは、登録が無くても 1 回余分に呼んでいた。
     *
     * @return 発火したイベント。登録が無ければ null(呼ぶ側は vanilla の行で外す)
     */
    public static org.bukkit.event.player.PlayerUnleashEntityEvent unleashByPlayer(
            final Mob mob, final net.minecraft.world.entity.player.Player player, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, hand, !player.hasInfiniteMaterials());
    }

// EntityEvents.unleashByPlayer @1.19.2..1.19.4
    /**
     * PlayerUnleashEntityEvent(持ち主が手で外す)。Mob.interact が外す。
     *
     * <p>縄を落とすか(vanilla の {@code !player.getAbilities().instabuild})もここで求める。
     * 差し込み側で引数に書いていたときは、登録が無くても 1 回余分に読んでいた。
     *
     * @return 発火したイベント。登録が無ければ null(呼ぶ側は vanilla の行で外す)
     */
    public static org.bukkit.event.player.PlayerUnleashEntityEvent unleashByPlayer(
            final Mob mob, final net.minecraft.world.entity.player.Player player, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, hand, !player.getAbilities().instabuild);
    }

// EntityEvents.unleashByPlayer @1.20..1.20.4
    /**
     * PlayerUnleashEntityEvent(持ち主が手で外す)。1.20.6 は Mob.interact が外す。
     *
     * <p>縄を落とすか(vanilla の {@code !player.getAbilities().instabuild})もここで求める。
     * 差し込み側で引数に書いていたときは、登録が無くても 1 回余分に呼んでいた。
     *
     * @return 発火したイベント。登録が無ければ null(呼ぶ側は vanilla の行で外す)
     */
    public static org.bukkit.event.player.PlayerUnleashEntityEvent unleashByPlayer(
            final Mob mob, final net.minecraft.world.entity.player.Player player, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, hand, !player.getAbilities().instabuild);
    }

// EntityEvents.unleashByPlayer @1.17..1.19.1
    /**
     * PlayerUnleashEntityEvent(持ち主が手で外す)。Mob.interact が外す。
     *
     * <p>縄を落とすか(vanilla の {@code !player.getAbilities().instabuild})もここで求める。
     * 差し込み側で引数に書いていたときは、登録が無くても 1 回余分に読んでいた。
     *
     * @return 発火したイベント。登録が無ければ null(呼ぶ側は vanilla の行で外す)
     */
    public static org.bukkit.event.player.PlayerUnleashEntityEvent unleashByPlayer(
            final Mob mob, final net.minecraft.world.entity.player.Player player, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return null;
        }

        // callPlayerUnleashEntityEvent は手を取らない
        return CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, !player.getAbilities().instabuild);
    }

// EntityEvents.unleashByPlayer @1.16.5
    /**
     * PlayerUnleashEntityEvent(持ち主が手で外す)。Mob.interact が外す。
     *
     * <p>縄を落とすか(vanilla の {@code !player.getAbilities().instabuild})もここで求める。
     * 差し込み側で引数に書いていたときは、登録が無くても 1 回余分に読んでいた。
     *
     * @return 発火したイベント。登録が無ければ null(呼ぶ側は vanilla の行で外す)
     */
    public static org.bukkit.event.player.PlayerUnleashEntityEvent unleashByPlayer(
            final Mob mob, final net.minecraft.world.entity.player.Player player, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return null;
        }

        // 1.18.2 の callPlayerUnleashEntityEvent は手を取らない
        return CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, !player.abilities.instabuild);
    }

// EntityEvents.unleashByPlayer @..1.16.4
    /**
     * PlayerUnleashEntityEvent(持ち主が手で外す)。Mob.interact が外す。
     *
     * <p>縄を落とすか(vanilla の {@code !player.getAbilities().instabuild})もここで求める。
     * 差し込み側で引数に書いていたときは、登録が無くても 1 回余分に読んでいた。
     *
     * @return 発火したイベント。登録が無ければ null(呼ぶ側は vanilla の行で外す)
     */
    public static org.bukkit.event.player.PlayerUnleashEntityEvent unleashByPlayer(
            final Mob mob, final net.minecraft.world.entity.player.Player player, final InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return null;
        }

        // callPlayerUnleashEntityEvent は手も、縄を落とすかも取らない
        return CraftEventFactory.callPlayerUnleashEntityEvent(mob, player);
    }
// @..1.21.1



// @end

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

// EntityEvents.removeCause @1.20.4..
    private static EntityRemoveEvent.Cause removeCause;

// EntityEvents.removeCause @1.20.4..
    /** 次の {@code setRemoved} の理由を置く。アダプタ層(hand の {@code discard(cause)} など)から。 */
    public static void removeCause(final EntityRemoveEvent.Cause cause) {
        removeCause = cause;
    }

// EntityEvents.removed @1.21.3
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

// EntityEvents.removed @1.21.4..
    /**
     * EntityRemoveEvent。{@code Entity.setRemoved} の先頭(Paper と同じ)。
     *
     * <p>理由は置かれていればそれ、無ければ vanilla の {@code RemovalReason} から決める:
     * KILLED → DEATH、UNLOADED_TO_CHUNK → UNLOAD、UNLOADED_WITH_PLAYER → PLAYER_QUIT、
     * DISCARDED → DESPAWN。Paper は discard の呼び出し側ごとに細かい理由(PICKUP、MERGE、HIT …)を
     * 渡しているが、vanilla の呼び出し側は理由を持たないので DESPAWN とみなす。
     * CHANGED_DIMENSION は Paper も出さない。世界に入る前の個体も出さない。
     *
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

// EntityEvents.removed @1.20.4..1.21.1
    /**
     * EntityRemoveEvent。{@code Entity.setRemoved} の先頭(Paper と同じ)。
     *
     * <p>理由は置かれていればそれ、無ければ vanilla の {@code RemovalReason} から決める:
     * KILLED → DEATH、UNLOADED_TO_CHUNK → UNLOAD、UNLOADED_WITH_PLAYER → PLAYER_QUIT、
     * DISCARDED → DESPAWN。Paper は discard の呼び出し側ごとに細かい理由(PICKUP、MERGE、HIT …)を
     * 渡しているが、vanilla の呼び出し側は理由を持たないので DESPAWN とみなす。
     * CHANGED_DIMENSION は Paper も出さない。世界に入る前の個体とプレイヤーも出さない。
     *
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

// @1.21.3..
    // ------------------------------------------------------------ ヤギの突進の相手
// @end

// EntityEvents.ramStarting @1.21.3..
    /** {@code PrepareRamNearestTarget.start} が相手を選んでいる間(登録があるときだけ真)。 */
    private static boolean ramStarting;
// EntityEvents.ramChanged @1.21.3..
    private static LivingEntity ramChanged;

// EntityEvents.ramStart @1.21.3
    /**
     * {@code PrepareRamNearestTarget.start} の、相手を選ぶ文の前後で呼ぶ。
     *
     * <p>Paper はその文の Optional に {@code .map} のラムダを足して EntityTargetLivingEntityEvent を出す。
     * vanilla のクラスにラムダを足すと後ろのラムダの番号が繰り下がり、名前で狙う mixin が外れる。
     * Shifu は選んだ相手を受け取る {@code chooseRamPosition} の先頭で出し、そこへ来たのが
     * {@code start} からかどうかをこのフラグで見分ける({@code tick} も相手が動いたときに同じメソッドを呼ぶが、
     * Paper はそこでは出さない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/ai/behavior/PrepareRamNearestTarget.java.patch
     */
    public static void ramStart(final boolean starting) {
        ramStarting = starting && listening(EntityTargetEvent.getHandlerList());
    }

// EntityEvents.ramStart @1.21.4..
    /**
     * {@code PrepareRamNearestTarget.start} の、相手を選ぶ文の前後で呼ぶ。
     *
     * <p>Paper はその文の Optional に {@code .map} のラムダを足して EntityTargetLivingEntityEvent を出す。
     * vanilla のクラスにラムダを足すと後ろのラムダの番号が繰り下がり、名前で狙う mixin が外れる。
     * Shifu は選んだ相手を受け取る {@code chooseRamPosition} の先頭で出し、そこへ来たのが
     * {@code start} からかどうかをこのフラグで見分ける({@code tick} も相手が動いたときに同じメソッドを呼ぶが、
     * Paper はそこでは出さない)。
     *
     */
    public static void ramStart(final boolean starting) {
        ramStarting = starting && listening(EntityTargetEvent.getHandlerList());
    }

// EntityEvents.ramTarget @1.21.3..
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

// EntityEvents.changedRamTarget @1.21.3..
    /** {@link #ramTarget} が false を返したときの相手。取り消しなら null。 */
    public static LivingEntity changedRamTarget() {
        return ramChanged;
    }
// @1.20..1.20.2
    // EntityRemoveEvent は 1.20.2 の Bukkit API に無い(rule と hand の discard(cause) も外した)
// @..1.19.4
    // EntityRemoveEvent は Paper API に無い(呼ぶ所は無かった)
// @..1.20.2

// @end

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

// EntityEvents.pickupExperience @1.21.3..
    /**
     * PlayerPickupExperienceEvent。{@code ExperienceOrb.playerTouch} の拾うコードブロックを囲む。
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


// EntityEvents.xpCooldownListening @1.19.4..1.21.1
    /**
     * PlayerExpCooldownChangeEvent を聞いている登録があるか。{@link #xpCooldown} の代入を囲む。
     * 囲まないと、登録が無くても {@code takeXpDelay} の読み書きが 1 往復増え、
     * そのフィールドを {@code @At(FIELD)} で狙う mixin が 2 回当たる。
     */
    public static boolean xpCooldownListening() {
        return listening(PlayerExpCooldownChangeEvent.getHandlerList());
    }

// EntityEvents.xpCooldownListening @1.21.3..
    /**
     * PlayerExpCooldownChangeEvent を聞いている登録があるか。{@link #xpCooldown} の代入を囲む。
     * 囲まないと、登録が無くても {@code takeXpDelay} の読み書きが 1 往復増え、
     * そのフィールドを {@code @At(FIELD)} で狙う mixin が 2 回当たる。
     */
    public static boolean xpCooldownListening() {
        return listening(PlayerExpCooldownChangeEvent.getHandlerList());
    }

// EntityEvents.xpCooldown @1.19.4..
    /** PlayerExpCooldownChangeEvent。vanilla が入れた直後に、イベントの値で入れ直す。 */
    public static int xpCooldown(final Player player, final int newCooldown, final PlayerExpCooldownChangeEvent.ChangeReason reason) {
        if (!listening(PlayerExpCooldownChangeEvent.getHandlerList())) {
            return newCooldown;
        }

        return CraftEventFactory.callPlayerXpCooldownEvent(player, newCooldown, reason).getNewCooldown();
    }


// EntityEvents.xpCooldown @..1.18.2
    /**
     * PlayerExpCooldownChangeEvent。vanilla が入れた直後に、イベントの値で入れ直す。
     *
     * <p>Paper-API に PlayerExpCooldownChangeEvent が無いので何もしない。
     * 1.19.4 では第 3 引数に {@code ChangeReason} を取っていた。
     */
    public static int xpCooldown(final Player player, final int newCooldown) {
        return newCooldown;
    }

// EntityEvents.expChange @1.21.8..
    /** PlayerExpChangeEvent。Paper と同じく、残りが正のときだけ出す。 */
    public static int expChange(final Player player, final ExperienceOrb orb, final int amount) {
        if (amount <= 0 || !listening(org.bukkit.event.player.PlayerExpChangeEvent.getHandlerList())) {
            return amount;
        }

        return CraftEventFactory.callPlayerExpChangeEvent(player, orb, amount).getAmount();
    }

// EntityEvents.expChange @1.21.3..1.21.7
    /**
     * PlayerExpChangeEvent。Paper と同じく、残りが正のときだけ出す。
     *
     * <p>1.21.7 の Paper の callPlayerExpChangeEvent はオーブの値をそのまま量にする(修繕に使った分も入る)。
     * Shifu は vanilla が渡す残りを量にする(1.21.8 の Paper と同じ)。プラグインが変えなければ vanilla と同じ量になる。
     */
    public static int expChange(final Player player, final ExperienceOrb orb, final int amount) {
        if (amount <= 0 || !listening(org.bukkit.event.player.PlayerExpChangeEvent.getHandlerList())) {
            return amount;
        }

        final org.bukkit.event.player.PlayerExpChangeEvent event = new org.bukkit.event.player.PlayerExpChangeEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), (org.bukkit.entity.ExperienceOrb) orb.getBukkitEntity(), amount);
        event.callEvent();

        return event.getAmount();
    }

// EntityEvents.followTarget @1.21.3..1.21.5
    private static net.minecraft.world.entity.AgeableMob followTarget;

// EntityEvents.followLeader @1.21.3..1.21.5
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

// EntityEvents.followLeaderTarget @1.21.3..1.21.5
    /** {@link #followLeader} が 1 を返したときの相手。AgeableMob でない相手に変えられたら元の相手。 */
    public static net.minecraft.world.entity.AgeableMob followLeaderTarget(final net.minecraft.world.entity.AgeableMob adult) {
        final net.minecraft.world.entity.AgeableMob target = followTarget;
        followTarget = null;

        return target != null ? target : adult;
    }
// @1.19..1.19.3


    // PlayerExpCooldownChangeEvent は Paper-API に無い
// @..1.21.1

// @end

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
     * vanilla に無いので、アダプタ層は source を null にした vanilla のメソッドを呼んでいて、理由が UNKNOWN になっていた。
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

// EntityEvents.noneRemoved @1.21.3..
    /**
     * {@link #clearEffects} のあと、消えた効果が 1 つも無いか(全部取り消された)。
     * Paper はこのとき {@code removeAllEffects} が false を返す({@code !toRemove.isEmpty()})。
     * 呼ぶ側は {@code clearEffects} が null(登録が無い)なら呼ばない。
     */
    public static boolean noneRemoved(final Map<?, ?> removed) {
        return removed.isEmpty();
    }

// EntityEvents.addEffect @26.2..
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

// EntityEvents.addEffect @..26.1.2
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

// EntityEvents.effectTick @26.3..
    /**
     * EntityEffectTickEvent。{@code MobEffectInstance.tickServer} で効果を効かせる if 文を囲む。
     * 効かせる tick でなければ vanilla の if も何もしないので、発火しない(Paper と同じ)。
     *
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

// EntityEvents.effectTick @26.1.1..26.2
    /**
     * EntityEffectTickEvent。{@code MobEffectInstance.tickServer} で効果を効かせる if 文を囲む。
     * 効かせる tick でなければ vanilla の if も何もしないので、発火しない(Paper と同じ)。
     *
     *
     * @return vanilla の if へ進んでよいか。取り消されたら false(applyEffectTick を飛ばす)
     */
    public static boolean effectTick(final MobEffectInstance instance, final LivingEntity target, final int tickCount) {
        if (!listening(io.papermc.paper.event.entity.EntityEffectTickEvent.getHandlerList())
                || !instance.getEffect().value().shouldApplyEffectTickThisTick(tickCount, instance.getAmplifier())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityEffectTickEvent(target.getBukkitLivingEntity(),
                org.bukkit.craftbukkit.potion.CraftPotionEffectType.minecraftHolderToBukkit(instance.getEffect()),
                instance.getAmplifier()).callEvent();
    }

// EntityEvents.removeEffect @1.20.5..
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

// EntityEvents.removeEffect @..1.20.4
    /**
     * EntityPotionEffectEvent(REMOVED)。{@code removeEffectNoUpdate} で消す直前。
     *
     * <p>消す効果は登録があるときだけここで引く。差し込み側で {@code this.activeEffects.get(effect)} を
     * 引数にしていたときは、登録が無くても Map の引きが 1 回増えていた。
     */
    public static boolean removeEffect(final LivingEntity entity, final net.minecraft.world.effect.MobEffect effect) {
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

// EntityEvents.settingArrows @..1.15.2,1.16.3..
    private static boolean settingArrows;

// EntityEvents.arrowCount @1.16.3..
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

// EntityEvents.mobTarget @26.1.1..
    /**
     * EntityTargetLivingEntityEvent。{@code Mob.setTarget} の代入を囲む。
     * 同じ相手なら出さない(Paper と同じ)。理由が置かれていなければ、外すときは
     * {@code getForgotTargetReason}、それ以外は UNKNOWN。
     *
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

// EntityEvents.forgotTargetReason @1.16.1..1.21.1,1.21.5..1.21.11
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

// EntityEvents.forgotTargetReason @..1.15.2
    /**
     * 標的を忘れた理由。1.21.11 の {@code CraftEventFactory} には無いので同じ判定をここに置く
     * (26.2 では {@code getForgotTargetReason})。
     */
    private static EntityTargetEvent.TargetReason forgotTargetReason(final Mob mob, final LivingEntity previous) {
        if (previous != null && !previous.isAlive()) {
            return EntityTargetEvent.TargetReason.TARGET_DIED;
        }

        if (previous != null && !mob.canAttack(previous)) {
            return EntityTargetEvent.TargetReason.FORGOT_TARGET;
        }

        return EntityTargetEvent.TargetReason.FORGOT_TARGET;
    }

// EntityEvents.mobTarget @1.14.4..1.21.1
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

// EntityEvents.mobTarget @1.21.5..1.21.11
    /**
     * EntityTargetLivingEntityEvent。{@code Mob.setTarget} の代入を囲む。
     * 同じ相手なら出さない(Paper と同じ)。理由が置かれていなければ、外すときは
     * {@code getForgotTargetReason}、それ以外は UNKNOWN。
     *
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

// EntityEvents.setTargetQuietly @1.21.3..1.21.4
    /**
     * 発火せずに標的を入れる(hand の {@code setTarget(target, reason, false)})。
     * 1.21.4 の Paper は fireEvent が false のとき、同じ相手でなければそのまま入れる。
     */
    public static void setTargetQuietly(final Mob mob, final LivingEntity target) {
        settingTarget = true;
        mob.setTarget(target);
        settingTarget = false;
    }

// EntityEvents.mobTarget @1.21.3
    /**
     * EntityTargetLivingEntityEvent。{@code Mob.setTarget} の代入を囲む。
     * 同じ相手なら出さない(Paper と同じ)。理由が置かれていなければ UNKNOWN(外すときは上の判定)。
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

        // 1.21.4 の Paper は理由が UNKNOWN で外すときだけ、生きていれば FORGOT_TARGET、死んでいれば TARGET_DIED にする
        if (target == null && current != null && (reason == null || reason == EntityTargetEvent.TargetReason.UNKNOWN)) {
            reason = current.isAlive() ? EntityTargetEvent.TargetReason.FORGOT_TARGET : EntityTargetEvent.TargetReason.TARGET_DIED;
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

// EntityEvents.mobTarget @1.21.4
    /**
     * EntityTargetLivingEntityEvent。{@code Mob.setTarget} の代入を囲む。
     * 同じ相手なら出さない(Paper と同じ)。理由が置かれていなければ UNKNOWN(外すときは上の判定)。
     *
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

        // 1.21.4 の Paper は理由が UNKNOWN で外すときだけ、生きていれば FORGOT_TARGET、死んでいれば TARGET_DIED にする
        if (target == null && current != null && (reason == null || reason == EntityTargetEvent.TargetReason.UNKNOWN)) {
            reason = current.isAlive() ? EntityTargetEvent.TargetReason.FORGOT_TARGET : EntityTargetEvent.TargetReason.TARGET_DIED;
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

// EntityEvents.mobTarget @..1.14.3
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

        // 1.14.x の CraftEventFactory.callEntityTargetLivingEvent は相手が null だと落ちるので、Paper の Mob.setGoalTarget と同じく直に作る
        final EntityTargetLivingEntityEvent event = new EntityTargetLivingEntityEvent(mob.getBukkitEntity(),
                target == null ? null : (org.bukkit.entity.LivingEntity) target.getBukkitEntity(), reason);
        mob.getBukkitEntity().getServer().getPluginManager().callEvent(event);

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

// EntityEvents.mobPickupItem @1.14.1..1.21.3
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

// EntityEvents.mobPickupItem @1.21.4..
    /**
     * EntityPickupItemEvent。{@code Mob.pickUpItem} で装備する前。Paper は装備できないときも
     * 取り消し済みで出し、プラグインが解除すると無理に持たせる。
     *
     * <p>効かないもの: 取り消しの解除(vanilla が持てないと判定した物は持たない)。
     *
     */
    public static boolean mobPickupItem(final Mob mob, final ItemEntity item, final boolean canPickup) {
        return !CraftEventFactory.callEntityPickupItemEvent(mob, item, 0, !canPickup).isCancelled();
    }

// EntityEvents.mobPickupItem @..1.14
    /**
     * EntityPickupItemEvent。{@code Mob.pickUpItem} で装備する前。Paper は装備できないときも
     * 取り消し済みで出し、プラグインが解除すると無理に持たせる。
     *
     * <p>効かないもの: 取り消しの解除(vanilla が持てないと判定した物は持たない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Mob.java.patch(equipItemIfPossible)
     */
    public static boolean mobPickupItem(final Mob mob, final ItemEntity item, final boolean canPickup) {
        // 1.14 の CraftEventFactory に callEntityPickupItemEvent は無い(1.14.1 から)。Paper 1.14 の Mob と同じく、その場で作る
        final org.bukkit.event.entity.EntityPickupItemEvent event = new org.bukkit.event.entity.EntityPickupItemEvent(
                (org.bukkit.entity.LivingEntity) mob.getBukkitEntity(), (org.bukkit.entity.Item) item.getBukkitEntity(), 0);
        event.setCancelled(!canPickup);
        event.callEvent();

        return !event.isCancelled();
    }

// EntityEvents.transformReason @1.16.1..
    private static EntityTransformEvent.TransformReason transformReason;

// EntityEvents.silentConversion @1.21.3..
    /** 次の convertTo で EntityTransformEvent を出さずに置く湧きの理由。{@link #transform} が受け取って消す。 */
    private static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason silentConversion;

// EntityEvents.silentConversion @1.21.3..
    /**
     * 次の {@code convertTo} では EntityTransformEvent を出さず、湧きの理由だけ置く(豚の落雷・スライムの分裂)。
     * Paper はこの 2 つで convertTo に理由を渡さず、呼び出し側で PigZapEvent・EntityTransformEvent(SPLIT)を出す。
     */
    public static void silentConversion(final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        silentConversion = reason;
    }

// EntityEvents.conversionTrackerReason @26.3..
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

// EntityEvents.transformReason @1.16.1..
    /** 次の {@code convertTo} の理由を置く。変換で湧く実体の湧きの理由にも使うので、登録が無くても置く。 */
    public static void transformReason(final EntityTransformEvent.TransformReason reason) {
        transformReason = reason;
    }

// EntityEvents.transform @1.21.3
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

// EntityEvents.transform @1.21.4..
    /**
     * EntityTransformEvent。{@code Mob.convertTo} で {@code finalizeConversion} のあと、世界に入れる前。
     * 理由が置かれていなければ UNKNOWN(Paper は vanilla の呼び出し側ごとに DROWNED などを渡す)。
     *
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

// EntityEvents.transform @1.16.2..1.21.1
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

// EntityEvents.transform @1.16.1
    /**
     * EntityTransformEvent。{@code Mob.convertTo} の、世界に入れる前。
     * 理由が置かれていなければ DROWNED(Paper 1.16.1 の convertTo は呼び出し側によらず DROWNED を渡す)。
     *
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
                stashed == null ? EntityTransformEvent.TransformReason.DROWNED : stashed).isCancelled();
    }

// EntityEvents.transform @..1.15.2
    /**
     * EntityTransformEvent。新しい実体を世界に入れる前。1.15.2 には {@code Mob.convertTo} が無いので、
     * 変身させる各所(溺死ゾンビ・感染・治療・雷のウィッチ・キノコ牛の毛刈り)の rule が理由を付けて呼ぶ。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/Mob.java.patch(convertTo)
     */
    public static boolean transform(final Mob original, final Mob converted,
                                    final EntityTransformEvent.TransformReason reason) {
        if (!listening(EntityTransformEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityTransformEvent(original, converted, reason).isCancelled();
    }

// EntityEvents.transform @1.16.1
    /**
     * EntityTransformEvent。convertTo を通らない変身(感染・治療・雷・キノコの牛)で、世界に入れる前。
     * 1.16.1 の vanilla はこの 4 つを EntityType.create で作る(1.15.2 と同じ形)。
     */
    public static boolean transform(final Mob original, final Mob converted,
                                    final EntityTransformEvent.TransformReason reason) {
        if (!listening(EntityTransformEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityTransformEvent(original, converted, reason).isCancelled();
    }

// EntityEvents.transformed @..1.15.2
    /**
     * EntityTransformedEvent(Paper の古い変身のイベント。1.16.2 で消えた)。EntityTransformEvent が取り消されなかったあと。
     * 渡す 2 体は Paper と同じ(感染はゾンビと元の村人)。
     *
     * <p>読んだ位置(Paper 1.15.2): Paper-Server の net/minecraft/world/entity/animal/MushroomCow.java、monster/Zombie.java、
     * monster/ZombieVillager.java、npc/Villager.java
     *
     * @return 続けてよいか(取り消されたら false)
     */
    public static boolean transformed(final Entity entity, final Entity transformed,
                                      final com.destroystokyo.paper.event.entity.EntityTransformedEvent.TransformedReason reason) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityTransformedEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EntityTransformedEvent(
                entity.getBukkitEntity(), transformed.getBukkitEntity(), reason).callEvent();
    }

// EntityEvents.transformed @1.16.1
    /**
     * EntityTransformedEvent(Paper の古い変身のイベント。1.16.2 で消えた)。EntityTransformEvent が取り消されなかったあと。
     * 渡す 2 体は Paper と同じ(感染はゾンビと元の村人)。
     *
     * <p>読んだ位置(Paper 1.16.1): Paper-Server の net/minecraft/world/entity/Mob.java(convertTo)、animal/MushroomCow.java、
     * monster/Zombie.java、monster/ZombieVillager.java、npc/Villager.java
     *
     * @return 続けてよいか(取り消されたら false)
     */
    public static boolean transformed(final Entity entity, final Entity transformed,
                                      final com.destroystokyo.paper.event.entity.EntityTransformedEvent.TransformedReason reason) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityTransformedEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EntityTransformedEvent(
                entity.getBukkitEntity(), transformed.getBukkitEntity(), reason).callEvent();
    }

// EntityEvents.spawnReasonOf @1.16.1..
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

// EntityEvents.pearlDamage @1.21.4..
    /**
     * エンダーパールの落下の 5 ダメージの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code enderPearl()} をそのまま渡すので、イベントの damager が
     * 空になる。Paper は {@code eventEntityDamager} でパール自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返す。
     *
     */
    public static net.minecraft.world.damagesource.DamageSource pearlDamage(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity pearl) {
        if (!listening(org.bukkit.event.entity.EntityDamageByEntityEvent.getHandlerList())) {
            return source;
        }

        return source.eventEntityDamager(pearl);
    }

// EntityEvents.pearlDamage @1.21.3
    /**
     * エンダーパールの落下の 5 ダメージの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code enderPearl()} をそのまま渡すので、イベントの damager が
     * 空になる。Paper は {@code customEventDamager} でパール自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返す。
     *
     */
    public static net.minecraft.world.damagesource.DamageSource pearlDamage(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity pearl) {
        if (!listening(org.bukkit.event.entity.EntityDamageByEntityEvent.getHandlerList())) {
            return source;
        }

        return source.customEventDamager(pearl);
    }

    // ------------------------------------------------------------ 生き物でないものの被害・爆発

// EntityEvents.damageCancelled @1.21.3..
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

// EntityEvents.nonLivingDamage @1.14.4..1.21.1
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

// EntityEvents.nonLivingDamage @..1.14.3
    /**
     * EntityDamageEvent(生き物でないもの)。続けてよいかを返す。登録が無ければ true。
     * Paper の {@code handleNonLivingEntityDamageEvent} は取り消しで true を返すので、裏返して返す。
     */
    public static boolean nonLivingDamage(final Entity entity, final DamageSource source, final double damage,
                                          final boolean cancelOnZeroDamage, final boolean cancelled) {
        if (!listening(EntityDamageEvent.getHandlerList())) {
            return true;
        }

        // 1.14.3 の handleNonLivingEntityDamageEvent は取り消し済みのフラグを取らない(呼び手は全部 false を渡す)
        return !CraftEventFactory.handleNonLivingEntityDamageEvent(entity, source, damage, cancelOnZeroDamage);
    }

// EntityEvents.explosionPrime @1.20.1..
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

// EntityEvents.explosionPrime @1.20
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.20 の CraftEventFactory には組み立てる関数が無い(1.20.1 から)ので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }

// EntityEvents.crystalPrime @1.21.3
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

// EntityEvents.crystalPrime @1.21.4..
    /**
     * ExplosionPrimeEvent(エンドクリスタルが壊れたとき)。爆発の被害で壊れたときは Paper も出さない。
     * 被害の種類を見る {@code source.is(IS_EXPLOSION)} を呼ぶ側に置くと登録が無くても走るので、ここで見る。
     *
     */
    public static ExplosionPrimeEvent crystalPrime(final Entity crystal, final DamageSource source) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())
                || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            return null;
        }

        return CraftEventFactory.callExplosionPrimeEvent(crystal, 6.0F, false);
    }

// EntityEvents.crystalPrime @1.20..1.21.1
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

// EntityEvents.crystalPrime @1.19.4
    /**
     * エンドクリスタルが壊れたときの ExplosionPrimeEvent。爆発で壊れたときは vanilla も爆発しないので出さない。
     * 爆発かどうかの判定もここでする。差し込み側の三項演算子で見ていたときは、
     * 登録が無くても判定が 1 回増えていた。
     */
    public static ExplosionPrimeEvent crystalPrime(final Entity crystal, final DamageSource source) {
        if (!listening(ExplosionPrimeEvent.getHandlerList()) || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            return null;
        }

        return explosionPrime(crystal, 6.0F, false);
    }

// EntityEvents.crystalPrime @..1.19.3
    /**
     * エンドクリスタルが壊れたときの ExplosionPrimeEvent。爆発で壊れたときは vanilla も爆発しないので出さない。
     * 爆発かどうかの判定もここでする。差し込み側の三項演算子で見ていたときは、
     * 登録が無くても判定が 1 回増えていた。
     */
    public static ExplosionPrimeEvent crystalPrime(final Entity crystal, final DamageSource source) {
        if (!listening(ExplosionPrimeEvent.getHandlerList()) || source.isExplosion()) {
            return null;
        }

        return explosionPrime(crystal, 6.0F, false);
    }

// EntityEvents.endermanAttack @26.3..
    /**
     * EndermanAttackPlayerEvent。{@code Enderman.isBeingStaredBy} の先頭で、登録があるときだけ呼ばれる。
     * vanilla の判定(変装の頭を被っていない、かつ目が合っている)をここで同じように作り、取り消しの初期値にする。
     *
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

// EntityEvents.endermanAttack @1.21.4..26.2
    /**
     * EndermanAttackPlayerEvent。{@code EnderMan.isBeingStaredBy} の先頭で、登録があるときだけ呼ばれる。
     * vanilla の判定(変装の頭を被っていない、かつ目が合っている)をここで同じように作り、取り消しの初期値にする。
     *
     *
     * @return 見つめられているとして扱うか
     */
    public static boolean endermanAttack(final net.minecraft.world.entity.monster.EnderMan enderman, final Player player) {
        final boolean shouldAttack = LivingEntity.PLAYER_NOT_WEARING_DISGUISE_ITEM.test(player)
                && enderman.isLookingAtMe(player, 0.025, true, false, enderman.getEyeY());
        final com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent event =
                new com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent(
                        (org.bukkit.entity.Enderman) enderman.getBukkitEntity(), (org.bukkit.entity.Player) player.getBukkitEntity());
        event.setCancelled(!shouldAttack);

        return event.callEvent();
    }

// EntityEvents.endermanAttack @1.21.3
    /**
     * EndermanAttackPlayerEvent。{@code EnderMan.isBeingStaredBy} の先頭で、登録があるときだけ呼ばれる。
     * vanilla の判定(変装の頭を被っていない、かつ目が合っている)をここで同じように作り、取り消しの初期値にする。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/monster/EnderMan.java.patch(EndermanAttackPlayerEvent)
     *
     * @return 見つめられているとして扱うか
     */
    public static boolean endermanAttack(final net.minecraft.world.entity.monster.EnderMan enderman, final Player player) {
        final boolean shouldAttack = enderman.isLookingAtMe(player, 0.025, true, false, LivingEntity.PLAYER_NOT_WEARING_DISGUISE_ITEM,
                new java.util.function.DoubleSupplier[]{enderman::getEyeY});
        final com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent event =
                new com.destroystokyo.paper.event.entity.EndermanAttackPlayerEvent(
                        (org.bukkit.entity.Enderman) enderman.getBukkitEntity(), (org.bukkit.entity.Player) player.getBukkitEntity());
        event.setCancelled(!shouldAttack);

        return event.callEvent();
    }

// EntityEvents.regain @1.21.3..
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

// EntityEvents.deathAllowed @1.21.3..
    /**
     * EntityDeathEvent(落とし物の無い死。{@code kill} から)。Paper の {@code callEntityDeathEvent(level, victim, source)}
     * と同じものを作るが、Paper が続けて鳴らす死亡音は鳴らさない(vanilla の kill は鳴らさない)。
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

// EntityEvents.dragonKill @1.21.3..
    /** EntityDeathEvent。{@code EnderDragon.kill} の {@code remove} の前。 */
    public static boolean dragonKill(final ServerLevel level, final LivingEntity dragon) {
        return deathAllowed(level, dragon, dragon.damageSources().genericKill());
    }
// @..1.19.4

// @..1.21.1



// @end

    // ------------------------------------------------------------ 防具立て

// EntityEvents.armorStandSource @1.21.3..
    private static DamageSource armorStandSource;
// EntityEvents.armorStandOuter @1.21.3..
    private static List<Entity.DefaultDrop> armorStandOuter;
// EntityEvents.armorStandDeathFired @1.21.3..
    private static ArmorStand armorStandDeathFired;

// EntityEvents.armorStandDeathSource @1.21.3..
    /** 次の {@code ArmorStand.kill} が使う被害の元を置く(BYPASSES_INVULNERABILITY の経路)。 */
    public static void armorStandDeathSource(final DamageSource source) {
        if (listening(EntityDeathEvent.getHandlerList())) {
            armorStandSource = source;
        }
    }

// EntityEvents.armorStandBeginOuter @1.21.3..
    /** {@code brokenByPlayer} で、本体のアイテムを落とす前から控え始める(本体も EntityDeathEvent の落とし物に載せる)。 */
    public static void armorStandBeginOuter() {
        armorStandOuter = ShifuEvents.beginDeathDrops();
    }

// EntityEvents.armorStandBegin @1.21.3..
    /** {@code brokenByAnything} の先頭。外側で控え始めていればそれを引き継ぎ、無ければここから控える。 */
    public static List<Entity.DefaultDrop> armorStandBegin() {
        final List<Entity.DefaultDrop> outer = armorStandOuter;
        armorStandOuter = null;

        return outer != null ? outer : ShifuEvents.beginDeathDrops();
    }

// EntityEvents.armorStandDeath @1.21.3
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

// EntityEvents.armorStandDeath @1.21.4..
    /**
     * EntityDeathEvent(防具立てが壊れた)。{@code brokenByAnything} の末尾。控えた落とし物
     * (装備と、プレイヤーが壊したときは本体)を載せて {@link ShifuEvents#entityDeath} で出す。
     *
     * <p>未対応: 取り消し(LivingEntity の死亡と同じ。落とし物は出て、装備は空になり、kill も進む)。
     *
     */
    public static void armorStandDeath(final ServerLevel level, final ArmorStand stand, final DamageSource source,
                                       final List<Entity.DefaultDrop> drops) {
        if (drops == null) {
            return;
        }

        armorStandDeathFired = stand;
        ShifuEvents.entityDeath(level, stand, source, drops);
    }

// EntityEvents.armorStandKill @1.21.3..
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
// @..1.21.1





// @end

    // ------------------------------------------------------------ 額縁・絵・アイテム

// EntityEvents.hangingBreak @26.3..
    /**
     * HangingBreakEvent。{@code BlockAttachedEntity} の {@code discard / kill} と {@code dropItem} を囲む。
     * 出したあとに消えていたら(プラグインが消した)、vanilla の分は飛ばす(Paper と同じ)。
     */
    public static boolean hangingBreak(final Entity entity, final HangingBreakEvent.RemoveCause cause) {
        // 26.3 の Paper は HangingBreakEvent(掛け物だけ)に続けて EntityBreakEvent も出し、前の取り消しを引き継ぐ。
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

// EntityEvents.hangingBreak @1.21.3..26.2
    /**
     * HangingBreakEvent。{@code BlockAttachedEntity} の {@code discard / kill} と {@code dropItem} を囲む。
     * 出したあとに消えていたら(プラグインが消した)、vanilla の分は飛ばす(Paper と同じ)。
     */
    public static boolean hangingBreak(final Entity entity, final HangingBreakEvent.RemoveCause cause) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Hanging hanging)
                || !listening(HangingBreakEvent.getHandlerList())) {
            return true;
        }

        final HangingBreakEvent event = new HangingBreakEvent(hanging, cause);
        event.callEvent();

        return !entity.isRemoved() && !event.isCancelled();
    }

// EntityEvents.hangingBreakTick @26.3..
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

// EntityEvents.hangingBreakTick @1.21.3..26.2
    /** {@code BlockAttachedEntity.tick} 用。ブロックに埋まっていれば OBSTRUCTION、そうでなければ PHYSICS。 */
    public static boolean hangingBreakTick(final Entity entity) {
        if (!listening(HangingBreakEvent.getHandlerList())) {
            return true;
        }

        return hangingBreak(entity, entity.level().getBlockState(entity.blockPosition()).isAir()
                ? HangingBreakEvent.RemoveCause.PHYSICS
                : HangingBreakEvent.RemoveCause.OBSTRUCTION);
    }

// EntityEvents.frameChange @1.21.3..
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




// EntityEvents.itemDespawn @..1.21.1
    /** ItemDespawnEvent。{@code ItemEntity.tick} で消える tick に、消す前。 */
    public static boolean itemDespawn(final ItemEntity item) {
        if (!listening(ItemDespawnEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callItemDespawnEvent(item).isCancelled();
    }

// EntityEvents.itemDespawn @1.21.3..
    /** ItemDespawnEvent。{@code ItemEntity.tick} で消える tick に、消す前。 */
    public static boolean itemDespawn(final ItemEntity item) {
        if (!listening(ItemDespawnEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callItemDespawnEvent(item).isCancelled();
    }
// @..1.19.4,1.20.5..

    // ------------------------------------------------------------ プレイヤーの攻撃
// @end

// EntityEvents.preAttack @1.21.3..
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


// EntityEvents.attackTarget @..1.19.4,1.20.5..1.21.1
    private static Entity attackTarget;

// EntityEvents.attackTarget @1.21.3..
    private static Entity attackTarget;
// EntityEvents.attackSource @..1.19.4,1.20.5..
    private static DamageSource attackSource;
// EntityEvents.attackDamage @..1.19.4,1.20.5..
    private static float attackDamage;

// EntityEvents.attacking @..1.19.4,1.20.5..
    /** 次の {@code deflectProjectile} に渡す、攻撃の元と魔法の追加ダメージを置く。 */
    public static void attacking(final Entity target, final DamageSource source, final float damage) {
        if (!listening(EntityDamageEvent.getHandlerList())) {
            return;
        }

        attackTarget = target;
        attackSource = source;
        attackDamage = damage;
    }

// EntityEvents.deflectListening @..1.19.4,1.20.5..
    public static boolean deflectListening() {
        return listening(EntityDamageEvent.getHandlerList());
    }

// EntityEvents.deflectAllowed @..1.19.4,1.20.5..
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

// EntityEvents.exhaustionReason @1.16.5..
    private static EntityExhaustionEvent.ExhaustionReason exhaustionReason;

// EntityEvents.exhaustionReason @1.16.5..
    /** 次の {@code causeFoodExhaustion} の理由を置く。登録が無ければ何もしない。 */
    public static void exhaustionReason(final EntityExhaustionEvent.ExhaustionReason reason) {
        if (!listening(EntityExhaustionEvent.getHandlerList())) {
            return;
        }

        exhaustionReason = reason;
    }

// EntityEvents.exhaustion @1.16.5..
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

// EntityEvents.attackCooldownReset @1.21.3..
    /** PlayerAttackEntityCooldownResetEvent。{@code Player.attack} の {@code onAttack()} を囲む。 */
    public static boolean attackCooldownReset(final Player player, final Entity target) {
        if (!listening(com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.player.PlayerAttackEntityCooldownResetEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), target.getBukkitEntity(),
                player.getAttackStrengthScale(0.0F)).callEvent();
    }
// @..1.15.2

// @..1.15.2,1.16.5..1.21.1

// @end

    // ------------------------------------------------------------ 花火・釣り・矢

// EntityEvents.fireworkExplode @1.21.4..
    /** FireworkExplodeEvent。{@code explode(level)} を囲む。取り消されたら Paper と同じく消す。 */
    public static boolean fireworkExplode(final FireworkRocketEntity firework) {
        if (!listening(org.bukkit.event.entity.FireworkExplodeEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.callFireworkExplodeEvent(firework);
    }

// EntityEvents.fireworkExplode @1.21.3
    /**
     * FireworkExplodeEvent。{@code explode(level)} を囲む。取り消されたら爆発しない。
     * 1.21.3 の Paper は取り消されても消さない(消すのは 1.21.4 から)。
     */
    public static boolean fireworkExplode(final FireworkRocketEntity firework) {
        if (!listening(org.bukkit.event.entity.FireworkExplodeEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callFireworkExplodeEvent(firework).isCancelled();
    }


// EntityEvents.fishingHand @..1.21.1
    private static InteractionHand fishingHand;

// EntityEvents.fishingHand @1.21.3..
    private static InteractionHand fishingHand;

    /** 釣りのイベントに載せる手を置く(hand の {@code retrieve(rod, hand)} など)。 */
    public static void fishingHand(final InteractionHand hand) {
        fishingHand = hand;
    }

// EntityEvents.fishingSlot @1.19.2..
    private static org.bukkit.inventory.EquipmentSlot fishingSlot() {
        return fishingHand == null ? null : CraftEquipmentSlot.getHand(fishingHand);
    }

// EntityEvents.fishingSlot @..1.19.1
    private static org.bukkit.inventory.EquipmentSlot fishingSlot() {
        return fishingHand == null ? null : ShifuEvents.hand(fishingHand);
    }

// EntityEvents.fishLured @1.21.3..
    /** PlayerFishEvent(LURED)。{@code catchingFish} で食いつくまでの時間を決めた直後。 */
    public static boolean fishLured(final FishingHook hook) {
        final Player owner = hook.getPlayerOwner();

        if (owner == null || !listening(PlayerFishEvent.getHandlerList())) {
            return true;
        }

        return new PlayerFishEvent((org.bukkit.entity.Player) owner.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(), PlayerFishEvent.State.LURED).callEvent();
    }

// EntityEvents.fishLured @1.20.6..1.21.1
    /** PlayerFishEvent(LURED)。かかるまでの間合いを決めた直後。 */
    public static boolean fishLured(final FishingHook hook) {
        final net.minecraft.world.entity.player.Player owner = hook.getPlayerOwner();

        if (owner == null || !listening(PlayerFishEvent.getHandlerList())) {
            return true;
        }

        return new PlayerFishEvent((org.bukkit.entity.Player) owner.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(), PlayerFishEvent.State.LURED).callEvent();
    }

// EntityEvents.fishCaught @1.21.3..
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

// EntityEvents.fishState @1.21.3..
    /** PlayerFishEvent(IN_GROUND / REEL_IN)。 */
    public static boolean fishState(final FishingHook hook, final Player owner, final PlayerFishEvent.State state) {
        if (!listening(PlayerFishEvent.getHandlerList())) {
            return true;
        }

        return new PlayerFishEvent((org.bukkit.entity.Player) owner.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(), fishingSlot(), state).callEvent();
    }
// @..1.19.4

    // PlayerFishEvent.State.LURED は Paper API に無い
// @end

// EntityEvents.fishCaught @..1.21.1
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




// EntityEvents.arrowPickupListening @..1.21.1
    public static boolean arrowPickupListening() {
        return listening(PlayerPickupArrowEvent.getHandlerList());
    }

// EntityEvents.arrowPickupListening @1.21.3..
    public static boolean arrowPickupListening() {
        return listening(PlayerPickupArrowEvent.getHandlerList());
    }

// EntityEvents.pickupArrow @1.21.3..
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
// @..1.21.1

// @end

    // ------------------------------------------------------------ ポーションの飛沫

// EntityEvents.splashHit @1.21.3..
    private static HitResult splashHit;

// EntityEvents.splashHit @1.21.6..
    /** 割れた位置を置く({@code onHit} から。水の飛沫のイベントに載せる)。 */
    public static void splashHit(final HitResult hitResult) {
        if (listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            splashHit = hitResult;
        }
    }

// EntityEvents.splashHit @1.21.3..1.21.4
    /**
     * 割れた位置を置く({@code onHit} から。水・飛沫・残留のイベントに載せる)。
     * 1.21.4 の vanilla の {@code applySplash} と {@code makeAreaOfEffectCloud} は割れた位置を受けないので、ここで控える。
     */
    public static void splashHit(final HitResult hitResult) {
        if (listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            splashHit = hitResult;
        }
    }

// EntityEvents.splashHit @1.21.5
    /**
     * 割れた位置を置く({@code onHit} から。水の飛沫とポーションの飛沫のイベントに載せる)。
     * 1.21.5 の vanilla の {@code onHitAsPotion} は割れた位置を受けないので、ここで控える。
     */
    public static void splashHit(final HitResult hitResult) {
        if (listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            splashHit = hitResult;
        }
    }

// EntityEvents.waterSplash @26.3..
    /**
     * WaterBottleSplashEvent。{@code AbstractThrownPotion.affectEntitiesAround} の頭で受ける。登録があれば
     * vanilla と同じ範囲・同じ判定(ポーションの札)で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     * Paper 26.3 と同じく、どのポーションでも発火する(相手が 0 でも)。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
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

// EntityEvents.waterSplash @1.21.5..1.21.10
    /**
     * WaterBottleSplashEvent。{@code AbstractThrownPotion.onHitAsWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/AbstractThrownPotion.java.patch
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final AbstractThrownPotion potion, final ServerLevel level) {
        final HitResult hit = splashHit;
        splashHit = null;

        if (!listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();
        final Set<org.bukkit.entity.LivingEntity> rehydrate = new HashSet<>();
        final Set<org.bukkit.entity.LivingEntity> extinguish = new HashSet<>();

        for (LivingEntity entity : potion.level().getEntitiesOfClass(LivingEntity.class, aabb,
                e -> AbstractThrownPotion.WATER_SENSITIVE_OR_ON_FIRE.test(e) || e instanceof Axolotl)) {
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

// EntityEvents.waterSplash @1.21.11..26.2
    /**
     * WaterBottleSplashEvent。{@code AbstractThrownPotion.onHitAsWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final AbstractThrownPotion potion, final ServerLevel level) {
        final HitResult hit = splashHit;
        splashHit = null;

        if (!listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();
        final Set<org.bukkit.entity.LivingEntity> rehydrate = new HashSet<>();
        final Set<org.bukkit.entity.LivingEntity> extinguish = new HashSet<>();

        for (LivingEntity entity : potion.level().getEntitiesOfClass(LivingEntity.class, aabb,
                e -> AbstractThrownPotion.WATER_SENSITIVE_OR_ON_FIRE.test(e) || e instanceof Axolotl)) {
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

// EntityEvents.waterSplash @1.21.3..1.21.4
    /**
     * WaterBottleSplashEvent。{@code ThrownPotion.applyWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final ThrownPotion potion, final ServerLevel level) {
        final HitResult hit = splashHit;
        splashHit = null;

        if (!listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();
        final Set<org.bukkit.entity.LivingEntity> rehydrate = new HashSet<>();
        final Set<org.bukkit.entity.LivingEntity> extinguish = new HashSet<>();

        for (LivingEntity entity : potion.level().getEntitiesOfClass(LivingEntity.class, aabb,
                e -> ThrownPotion.WATER_SENSITIVE_OR_ON_FIRE.test(e) || e instanceof Axolotl)) {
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



// EntityEvents.potionSplashListening @..1.21.1
    public static boolean potionSplashListening() {
        return listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList());
    }

// EntityEvents.potionSplashListening @1.21.3..
    public static boolean potionSplashListening() {
        return listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList());
    }

// EntityEvents.potionSplash @26.2..
    /**
     * PotionSplashEvent。{@code ThrownSplashPotion.onHitAsPotion} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code onHitAsPotion} を呼ばない)。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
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

// EntityEvents.potionSplash @1.21.6..1.21.10
    /**
     * PotionSplashEvent。{@code ThrownSplashPotion.onHitAsPotion} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code onHitAsPotion} を呼ばない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownSplashPotion.java.patch
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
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

                if (effect.value().isInstantenous()) {
                    effect.value().applyInstantenousEffect(level, potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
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

// EntityEvents.potionSplash @1.21.11..26.1.2
    /**
     * PotionSplashEvent。{@code ThrownSplashPotion.onHitAsPotion} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code onHitAsPotion} を呼ばない)。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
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

                if (effect.value().isInstantenous()) {
                    effect.value().applyInstantenousEffect(level, potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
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

// EntityEvents.potionSplash @1.21.5
    /**
     * PotionSplashEvent。{@code ThrownSplashPotion.onHitAsPotion} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code onHitAsPotion} を呼ばない)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownSplashPotion.java.patch
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final ThrownSplashPotion potion, final ServerLevel level,
                                       final Iterable<MobEffectInstance> mobEffects, final float durationScale,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final HitResult hitResult = splashHit;
        splashHit = null;
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは 1.21.5 の vanilla と同じ(投げた物との距離、当たった相手は 1.0)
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
                    effect.value().applyInstantenousEffect(level, potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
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

// EntityEvents.potionSplash @1.21.3..1.21.4
    /**
     * PotionSplashEvent。{@code ThrownPotion.applySplash} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code onHitAsPotion} を呼ばない)。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final ThrownPotion potion, final ServerLevel level,
                                       final Iterable<MobEffectInstance> mobEffects,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final HitResult hitResult = splashHit;
        splashHit = null;
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは 1.21.4 の vanilla と同じ(投げた物との距離、当たった相手は 1.0)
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
                    effect.value().applyInstantenousEffect(level, potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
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

// EntityEvents.lingeringSplash @1.21.3..1.21.4
    /**
     * LingeringPotionSplashEvent。{@code ThrownPotion.makeAreaOfEffectCloud} の、雲を世界に入れる行を囲む。
     * Paper と同じく、取り消されたとき・雲が消されたとき・効果が空になったとき(空を許していなければ)は入れない。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla のとおり雲を世界に入れてよいか
     */
    public static boolean lingeringSplash(final ThrownPotion potion, final net.minecraft.world.entity.AreaEffectCloud cloud,
                                          final net.minecraft.world.item.alchemy.PotionContents contents) {
        final HitResult hit = splashHit;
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
// @..1.21.1

// @end

    // ------------------------------------------------------------ 乗り物

// EntityEvents.attackerOf @1.21.3..
    private static org.bukkit.entity.Entity attackerOf(final DamageSource source) {
        final Entity direct = source.getDirectEntity();

        return direct == null ? null : direct.getBukkitEntity();
    }

// EntityEvents.vehicleDamage @26.1.2..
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

// EntityEvents.vehicleDamage @1.21.3..26.1.1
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
                attackerOf(source), damage).callEvent();
    }

// EntityEvents.vehicleDestroy @26.1.2..
    /** VehicleDestroyEvent。{@code discard} / {@code destroy} を囲む。取り消されたら傷を 40 にして true を返す(Paper)。 */
    public static boolean vehicleDestroy(final VehicleEntity vehicle, final DamageSource source) {
        if (!listening(VehicleDestroyEvent.getHandlerList())) {
            return true;
        }

        return new VehicleDestroyEvent((org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(),
                new CraftDamageSource(source), attackerOf(source)).callEvent();
    }

// EntityEvents.vehicleDestroy @1.21.3..26.1.1
    /** VehicleDestroyEvent。{@code discard} / {@code destroy} を囲む。取り消されたら傷を 40 にして true を返す(Paper)。 */
    public static boolean vehicleDestroy(final VehicleEntity vehicle, final DamageSource source) {
        if (!listening(VehicleDestroyEvent.getHandlerList())) {
            return true;
        }

        return new VehicleDestroyEvent((org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(),
                attackerOf(source)).callEvent();
    }




// EntityEvents.vehicleCollideListening @..1.21.1
    public static boolean vehicleCollideListening() {
        return listening(VehicleEntityCollisionEvent.getHandlerList());
    }

// EntityEvents.vehicleCollideListening @1.21.3..
    public static boolean vehicleCollideListening() {
        return listening(VehicleEntityCollisionEvent.getHandlerList());
    }

// EntityEvents.vehicleCollide @1.21.3..
    /** VehicleEntityCollisionEvent。{@code AbstractMinecart.canCollideWith} で、vanilla がぶつかると判定したあと。 */
    public static boolean vehicleCollide(final Entity vehicle, final Entity other) {
        return new VehicleEntityCollisionEvent((org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(), other.getBukkitEntity()).callEvent();
    }

// EntityEvents.igniteFuse @26.2..
    /**
     * EntityIgniteEvent。{@code MinecartTNT.primeFuse} で導火線を入れる前。
     *
     * @return 入れる長さ。取り消されたら {@code PrimedTnt.NO_FUSE}。登録が無ければ渡された値のまま
     */
    public static int igniteFuse(final Entity entity, final int fuseTime) {
        return CraftEventFactory.callEntityIgniteEvent(entity, fuseTime);
    }

// EntityEvents.areaEffectCloudApply @26.3
    /**
     * AreaEffectCloudApplyEvent。雲が効果をかける相手を決める直前({@code AreaEffectCloud.tick})。
     *
     * <p>vanilla と同じ判定(まだかけていない・効く・半径の内)で相手を集めて発火し、プラグインが
     * 外した相手(取り消しなら全部)を vanilla の並びから抜く。相手が 0 でも出す(Paper と同じ)。
     * プラグインが足した相手にはかけない。
     *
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

// EntityEvents.dragonFireballHit @26.3..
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

// EntityEvents.attemptSpinAttack @26.3..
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

// EntityEvents.vehicleCollision @..1.21.1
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

// EntityEvents.vehicleMoveListening @..1.21.1
    /** VehicleUpdateEvent か VehicleMoveEvent を聞いている登録があるか。 */
    private static boolean vehicleMoveListening() {
        return listening(org.bukkit.event.vehicle.VehicleUpdateEvent.getHandlerList())
                || listening(org.bukkit.event.vehicle.VehicleMoveEvent.getHandlerList());
    }

// EntityEvents.vehicleMoveBefore @1.20..1.21.1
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

// EntityEvents.vehicleMoveBefore @1.19.4
    /**
     * 動く前の位置を控える。{@code AbstractMinecart.tick} の頭から呼ぶ。
     * 登録が無ければ控えない({@code Location} も作らない)。
     */
    public static void vehicleMoveBefore(final net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        cart.shifuLastLocation = vehicleMoveListening()
                ? org.bukkit.craftbukkit.util.CraftLocation.toBukkit(
                        cart.position(), cart.level.getWorld(), cart.getYRot(), cart.getXRot())
                : null;
    }

// EntityEvents.vehicleMoveBefore @1.17..1.19.3
    /**
     * 動く前の位置を控える。{@code AbstractMinecart.tick} の頭から呼ぶ。
     * 登録が無ければ控えない({@code Location} も作らない)。
     */
    public static void vehicleMoveBefore(final net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        cart.shifuLastLocation = vehicleMoveListening()
                ? new org.bukkit.Location(cart.level.getWorld(),
                        cart.getX(), cart.getY(), cart.getZ(), cart.getYRot(), cart.getXRot())
                : null;
    }

// EntityEvents.vehicleMoveBefore @1.15..1.16.5
    /**
     * 動く前の位置を控える。{@code AbstractMinecart.tick} の頭から呼ぶ。
     * 登録が無ければ控えない({@code Location} も作らない)。
     */
    public static void vehicleMoveBefore(final net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        cart.shifuLastLocation = vehicleMoveListening()
                ? new org.bukkit.Location(cart.level.getWorld(),
                        cart.getX(), cart.getY(), cart.getZ(), cart.yRot, cart.xRot)
                : null;
    }

// EntityEvents.vehicleMoveBefore @..1.14.4
    /**
     * 動く前の位置を控える。{@code AbstractMinecart.tick} の頭から呼ぶ。
     * 登録が無ければ控えない({@code Location} も作らない)。
     */
    public static void vehicleMoveBefore(final net.minecraft.world.entity.vehicle.AbstractMinecart cart) {
        cart.shifuLastLocation = vehicleMoveListening()
                ? new org.bukkit.Location(cart.level.getWorld(),
                        cart.x, cart.y, cart.z, cart.yRot, cart.xRot)
                : null;
    }

// EntityEvents.vehicleMoveAfter @1.20..1.21.1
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

// EntityEvents.vehicleMoveAfter @1.19.4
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
                cart.position(), cart.level.getWorld(), cart.getYRot(), cart.getXRot());
        final org.bukkit.entity.Vehicle vehicle = (org.bukkit.entity.Vehicle) cart.getBukkitEntity();

        new org.bukkit.event.vehicle.VehicleUpdateEvent(vehicle).callEvent();

        if (!from.equals(to)) {
            new org.bukkit.event.vehicle.VehicleMoveEvent(vehicle, from, to).callEvent();
        }
    }

// EntityEvents.vehicleMoveAfter @1.17..1.19.3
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

        final org.bukkit.Location to = new org.bukkit.Location(cart.level.getWorld(),
                cart.getX(), cart.getY(), cart.getZ(), cart.getYRot(), cart.getXRot());
        final org.bukkit.entity.Vehicle vehicle = (org.bukkit.entity.Vehicle) cart.getBukkitEntity();

        new org.bukkit.event.vehicle.VehicleUpdateEvent(vehicle).callEvent();

        if (!from.equals(to)) {
            new org.bukkit.event.vehicle.VehicleMoveEvent(vehicle, from, to).callEvent();
        }
    }

// EntityEvents.vehicleMoveAfter @1.15..1.16.5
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

        final org.bukkit.Location to = new org.bukkit.Location(cart.level.getWorld(),
                cart.getX(), cart.getY(), cart.getZ(), cart.yRot, cart.xRot);
        final org.bukkit.entity.Vehicle vehicle = (org.bukkit.entity.Vehicle) cart.getBukkitEntity();

        new org.bukkit.event.vehicle.VehicleUpdateEvent(vehicle).callEvent();

        if (!from.equals(to)) {
            new org.bukkit.event.vehicle.VehicleMoveEvent(vehicle, from, to).callEvent();
        }
    }

// EntityEvents.vehicleMoveAfter @..1.14.4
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

        final org.bukkit.Location to = new org.bukkit.Location(cart.level.getWorld(),
                cart.x, cart.y, cart.z, cart.yRot, cart.xRot);
        final org.bukkit.entity.Vehicle vehicle = (org.bukkit.entity.Vehicle) cart.getBukkitEntity();

        new org.bukkit.event.vehicle.VehicleUpdateEvent(vehicle).callEvent();

        if (!from.equals(to)) {
            new org.bukkit.event.vehicle.VehicleMoveEvent(vehicle, from, to).callEvent();
        }
    }
// @..1.21.1

// @..1.21.11

    // io.papermc.paper.event.entity.EntityIgniteEvent は 26.x で入った Paper のイベントで、
    // 1.21.11 の API には無い。
// @end

// EntityEvents.areaEffectCloudApply @1.21.3..26.2
    /**
     * AreaEffectCloudApplyEvent。雲が効果をかける相手を決める直前({@code AreaEffectCloud.tick})。
     *
     * <p>vanilla と同じ判定(まだかけていない・効く・半径の内)で相手を集めて発火し、プラグインが
     * 外した相手(取り消しなら全部)を vanilla の並びから抜く。相手が 0 でも出す(Paper と同じ)。
     * プラグインが足した相手にはかけない。
     *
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
                bukkit.add(entity.getBukkitLivingEntity());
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

// EntityEvents.dragonFireballHit @1.21.11..26.2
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
            targets.add(one.getBukkitLivingEntity());
        }

        return new com.destroystokyo.paper.event.entity.EnderDragonFireballHitEvent(
                (org.bukkit.entity.DragonFireball) fireball.getBukkitEntity(), targets,
                (org.bukkit.entity.AreaEffectCloud) cloud.getBukkitEntity()).callEvent();
    }

// EntityEvents.dragonFireballHit @1.21.3..1.21.10
    /**
     * EnderDragonFireballHitEvent。ドラゴンの火の玉が雲を置く直前。
     *
     * @return 雲を置いてよいか
     */
    public static boolean dragonFireballHit(
            final net.minecraft.world.entity.projectile.DragonFireball fireball,
            final List<LivingEntity> hit, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        if (!listening(com.destroystokyo.paper.event.entity.EnderDragonFireballHitEvent.getHandlerList())) {
            return true;
        }

        final List<org.bukkit.entity.LivingEntity> targets = new ArrayList<>();

        for (final LivingEntity one : hit) {
            targets.add(one.getBukkitLivingEntity());
        }

        return new com.destroystokyo.paper.event.entity.EnderDragonFireballHitEvent(
                (org.bukkit.entity.DragonFireball) fireball.getBukkitEntity(), targets,
                (org.bukkit.entity.AreaEffectCloud) cloud.getBukkitEntity()).callEvent();
    }

// EntityEvents.attemptSpinAttack @1.21.8..26.2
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
                entity.getBukkitLivingEntity(), target.getBukkitLivingEntity()).callEvent();
    }

// EntityEvents.EquipmentChange @1.21.4..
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

// EntityEvents.equipmentChanged @26.3..
    /**
     * EntityEquipmentChangedEvent。{@code collectEquipmentChanges} が変化を集め終えた直後。
     * 前の物は vanilla がまだ書き換えていない {@code lastEquipmentItems} から読む。
     *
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

// EntityEvents.equipmentChanged @1.21.5..26.2
    /**
     * EntityEquipmentChangedEvent。{@code collectEquipmentChanges} が変化を集め終えた直後。
     * 前の物は vanilla がまだ書き換えていない {@code lastEquipmentItems} から読む。
     *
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

        new io.papermc.paper.event.entity.EntityEquipmentChangedEvent(entity.getBukkitLivingEntity(), changes).callEvent();
    }

// EntityEvents.equipmentChanged @1.21.4
    /**
     * EntityEquipmentChangedEvent。{@code collectEquipmentChanges} が変化を集め終えた直後。
     * 前の物は vanilla がまだ書き換えていない手・防具・体の前の物(getLastHandItem など)から読む。
     *
     */
    public static void equipmentChanged(final LivingEntity entity, final Map<EquipmentSlot, ItemStack> changed) {
        if (changed == null
                || !listening(io.papermc.paper.event.entity.EntityEquipmentChangedEvent.getHandlerList())) {
            return;
        }

        final Map<org.bukkit.inventory.EquipmentSlot, io.papermc.paper.event.entity.EntityEquipmentChangedEvent.EquipmentChange>
                changes = new java.util.EnumMap<>(org.bukkit.inventory.EquipmentSlot.class);

        for (final Map.Entry<EquipmentSlot, ItemStack> one : changed.entrySet()) {
            final ItemStack before = switch (one.getKey().getType()) {
                case HAND -> entity.getLastHandItem(one.getKey());
                case HUMANOID_ARMOR -> entity.getLastArmorItem(one.getKey());
                case ANIMAL_ARMOR -> entity.lastBodyItemStack;
            };
            changes.put(CraftEquipmentSlot.getSlot(one.getKey()), new EquipmentChange(
                    CraftItemStack.asBukkitCopy(before == null ? ItemStack.EMPTY : before),
                    CraftItemStack.asBukkitCopy(one.getValue())));
        }

        new io.papermc.paper.event.entity.EntityEquipmentChangedEvent(entity.getBukkitLivingEntity(), changes).callEvent();
    }

// EntityEvents.resurrect @26.3..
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

// EntityEvents.resurrect @1.21.3..26.2
    /**
     * EntityResurrectEvent。トーテムを見つけて、まだ減らす前。
     *
     * @return 守ってよいか。取り消されたら false(トーテムは減らない)
     */
    public static boolean resurrect(final LivingEntity entity, final InteractionHand hand) {
        if (!listening(org.bukkit.event.entity.EntityResurrectEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityResurrectEvent(entity.getBukkitLivingEntity(),
                CraftEquipmentSlot.getHand(hand)).callEvent();
    }

// EntityEvents.dragonPhaseAgain @26.1.1..
    /** {@link #dragonSetPhaseAgain} で setPhase を呼び直している最中か。 */
    private static boolean dragonPhaseAgain;

// EntityEvents.dragonChangePhase @26.1.1..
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

// EntityEvents.dragonPhase @26.1.1..
    /** {@link #dragonChangePhase} が決めた段階(取り消しは null)。 */
    private static net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> dragonPhase;

// EntityEvents.dragonPhaseRedirected @26.1.1..
    /** 決めた段階で setPhase を呼び直す(取り消しなら何もしない)。 */
    public static void dragonPhaseRedirected(
            final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager manager) {
        final net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase<?> phase = dragonPhase;
        dragonPhase = null;

        if (phase != null) {
            dragonSetPhaseAgain(manager, phase);
        }
    }

// EntityEvents.dragonSetPhaseAgain @26.1.1..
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

// EntityEvents.horseJump @1.18..1.18.2,1.19.4,1.20.6..1.21.1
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

// EntityEvents.horseJump @..1.17.1,1.19..1.19.3,1.20..1.20.5
    /**
     * HorseJumpEvent。乗り手が跳び始めたとき({@code handleStartJump} の頭)。
     * 強さは Paper と同じく、送られてきた溜めの値から出す。
     *
     * @return 跳んでよいか
     */
    public static boolean horseJump(final net.minecraft.world.entity.animal.horse.AbstractHorse horse,
                                    final int height) {
        if (!listening(org.bukkit.event.entity.HorseJumpEvent.getHandlerList())) {
            return true;
        }

        final float power = height >= 90 ? 1.0F : 0.4F + 0.4F * (float) height / 90.0F;

        return new org.bukkit.event.entity.HorseJumpEvent(
                (org.bukkit.entity.AbstractHorse) horse.getBukkitEntity(), power).callEvent();
    }


// EntityEvents.fireworkExplode @..1.21.1
    /** FireworkExplodeEvent。{@code explode()} を囲む。取り消されたら爆発しない。 */
    public static boolean fireworkExplode(final net.minecraft.world.entity.projectile.FireworkRocketEntity firework) {
        if (!listening(org.bukkit.event.entity.FireworkExplodeEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callFireworkExplodeEvent(firework).isCancelled();
    }

// EntityEvents.portalEnter @1.20..1.20.6
    /**
     * EntityPortalEnterEvent。ネザーポータルの中に入った。
     *
     * @return 続けてよいか
     */
    public static boolean portalEnter(final Entity entity, final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityPortalEnterEvent.getHandlerList())) {
            return true;
        }

        // 1.20.6 のコンストラクタは PortalType を取らない(26.2 の追加)
        return new org.bukkit.event.entity.EntityPortalEnterEvent(entity.getBukkitEntity(),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level)).callEvent();
    }

// EntityEvents.portalEnter @1.19.4
    /**
     * EntityPortalEnterEvent。ネザーポータルの中に入った。
     *
     * @return 続けてよいか
     */
    public static boolean portalEnter(final Entity entity, final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityPortalEnterEvent.getHandlerList())) {
            return true;
        }

        // 1.20.6 のコンストラクタは PortalType を取らない(26.2 の追加)
        return new org.bukkit.event.entity.EntityPortalEnterEvent(entity.getBukkitEntity(),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld())).callEvent();
    }

// EntityEvents.portalEnter @..1.19.3
    /**
     * EntityPortalEnterEvent。ネザーポータルの中に入った。
     *
     * @return 続けてよいか
     */
    public static boolean portalEnter(final Entity entity, final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityPortalEnterEvent.getHandlerList())) {
            return true;
        }

        // 1.20.6 のコンストラクタは PortalType を取らない(26.2 の追加)
        return new org.bukkit.event.entity.EntityPortalEnterEvent(entity.getBukkitEntity(),
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ())).callEvent();
    }


// EntityEvents.resurrect @1.19.2..1.20.6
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

// EntityEvents.resurrect @1.21..1.21.1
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


// EntityEvents.resurrect @..1.18.2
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

        // 1.18.2 のコンストラクタは使った手を取らない
        return new org.bukkit.event.entity.EntityResurrectEvent(
                (org.bukkit.entity.LivingEntity) entity.getBukkitEntity()).callEvent();
    }


// EntityEvents.resurrect @1.19..1.19.1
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

        // 1.19.1 のコンストラクタは使った手を取らない
        return new org.bukkit.event.entity.EntityResurrectEvent(
                (org.bukkit.entity.LivingEntity) entity.getBukkitEntity()).callEvent();
    }


// EntityEvents.entityZap @..1.21.1
    /** EntityZapEvent。雷に打たれた村人が魔女に変わる直前。 */
    public static boolean entityZap(final Entity entity, final Entity lightning, final Entity changed) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityZapEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityZapEvent(
                entity, lightning, changed).isCancelled();
    }

// EntityEvents.eggHatch @1.15.2..1.21.1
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

// EntityEvents.eggHatch @..1.15.1
    /**
     * PlayerEggThrowEvent。卵が割れて雛が出ると決まった直後。Paper-API に ThrownEggHatchEvent は無い。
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

        if (!player || !listening(org.bukkit.event.player.PlayerEggThrowEvent.getHandlerList())) {
            return hatches;
        }

        final org.bukkit.entity.Egg bukkitEgg = (org.bukkit.entity.Egg) egg.getBukkitEntity();
        boolean hatching = true;
        byte count = (byte) hatches;

        final org.bukkit.event.player.PlayerEggThrowEvent event = new org.bukkit.event.player.PlayerEggThrowEvent(
                (org.bukkit.entity.Player) shooter.getBukkitEntity(), bukkitEgg, hatching, count,
                org.bukkit.entity.EntityType.CHICKEN);
        event.callEvent();

        return event.isHatching() ? event.getNumHatches() : 0;
    }


// EntityEvents.vehicleDamage @1.20.4..1.21.1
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

// EntityEvents.vehicleDamage @..1.19.4
    /**
     * VehicleDamageEvent。乗り物が傷つく直前。
     *
     * <p>Paper はプラグインが直した傷の量を使う。vanilla の
     * {@code setDamage} の引数は変えられないので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean vehicleDamage(final Entity vehicle,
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


// EntityEvents.vehicleDamage @1.20..1.20.2
    /**
     * VehicleDamageEvent。乗り物が傷つく直前。
     *
     * <p>Paper はプラグインが直した傷の量を使う。vanilla の
     * {@code setDamage} の引数は変えられないので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean vehicleDamage(final Entity vehicle,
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

// EntityEvents.vehicleDestroy @1.20.4..1.21.1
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

// EntityEvents.vehicleDestroy @..1.20.2
    /** VehicleDestroyEvent。乗り物が壊れる直前。 */
    public static boolean vehicleDestroy(final Entity vehicle,
                                         final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(org.bukkit.event.vehicle.VehicleDestroyEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.vehicle.VehicleDestroyEvent(
                (org.bukkit.entity.Vehicle) vehicle.getBukkitEntity(),
                source.getEntity() == null ? null : source.getEntity().getBukkitEntity()).callEvent();
    }

// EntityEvents.mount @1.20.4..1.21.1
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

// EntityEvents.mount @..1.19.4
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

        // 1.19.4 の EntityMountEvent は org.spigotmc.event.entity(org.bukkit.event.entity は後のバージョン)
        if (!listening(org.spigotmc.event.entity.EntityMountEvent.getHandlerList())) {
            return true;
        }

        return new org.spigotmc.event.entity.EntityMountEvent(
                passenger.getBukkitEntity(), vehicle.getBukkitEntity()).callEvent();
    }

// EntityEvents.mount @1.20..1.20.2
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

        // 1.20.2 の EntityMountEvent は org.spigotmc.event.entity(org.bukkit.event.entity は後のバージョン。1.19.4 と同じ)
        if (!listening(org.spigotmc.event.entity.EntityMountEvent.getHandlerList())) {
            return true;
        }

        return new org.spigotmc.event.entity.EntityMountEvent(
                passenger.getBukkitEntity(), vehicle.getBukkitEntity()).callEvent();
    }


// EntityEvents.toggleSwim @..1.21.1
    /** EntityToggleSwimEvent。泳ぐ・やめるの切り替え直前。 */
    public static boolean toggleSwim(final LivingEntity entity, final boolean swimming) {
        if (!listening(org.bukkit.event.entity.EntityToggleSwimEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callToggleSwimEvent(entity, swimming).isCancelled();
    }


// EntityEvents.dragonChangePhase @..1.21.1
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

// EntityEvents.dragonFireballHit @..1.21.1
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


// EntityEvents.spawnerSpawn @..1.21.1
    /** SpawnerSpawnEvent。スポナーが出したものを世界に置く直前。 */
    public static boolean spawnerSpawn(final Entity entity, final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.entity.SpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callSpawnerSpawnEvent(entity, pos).isCancelled();
    }


// EntityEvents.hangingPlace @1.20..1.21.1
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


// EntityEvents.hangingPlace @1.19.2..1.19.4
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
                org.bukkit.craftbukkit.block.CraftBlock.at(hanging.level, clicked),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(face),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }


// EntityEvents.hangingPlace @1.17.1..1.18.2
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

        // 1.18.2 のコンストラクタは使った手を取らない
        return new org.bukkit.event.hanging.HangingPlaceEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(),
                player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.CraftBlock.at(hanging.level, clicked),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(face),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }


// EntityEvents.hangingPlace @1.19..1.19.1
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

        // 1.19.1 のコンストラクタは使った手を取らない
        return new org.bukkit.event.hanging.HangingPlaceEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(),
                player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.CraftBlock.at(hanging.level, clicked),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(face),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }


// EntityEvents.hangingPlace @1.17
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

        // 1.18.2 のコンストラクタは使った手を取らない
        return new org.bukkit.event.hanging.HangingPlaceEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(),
                player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.CraftBlock.at(hanging.level, clicked),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(face)).callEvent(); // 1.17 のコンストラクタは使った物も取らない
    }


// EntityEvents.hangingPlace @..1.16.5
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

        // 1.18.2 のコンストラクタは使った手を取らない
        return new org.bukkit.event.hanging.HangingPlaceEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(),
                player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                        ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.CraftBlock.at(hanging.level, clicked),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(face)).callEvent();
    }

// EntityEvents.hangingBreak @1.21..1.21.1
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

// EntityEvents.hangingBreak @1.20..1.20.6
    /** HangingBreakEvent。支えが無くなって落ちる直前。 */
    public static boolean hangingBreak(final net.minecraft.world.entity.decoration.HangingEntity hanging) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.hanging.HangingBreakEvent.RemoveCause cause =
                hanging.level().getBlockState(hanging.blockPosition()).isAir()
                        ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.PHYSICS
                        : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.OBSTRUCTION;

        return new org.bukkit.event.hanging.HangingBreakEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(), cause).callEvent();
    }

// EntityEvents.hangingBreak @1.16.1..1.19.4
    /** HangingBreakEvent。支えが無くなって落ちる直前。 */
    public static boolean hangingBreak(final net.minecraft.world.entity.decoration.HangingEntity hanging) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.hanging.HangingBreakEvent.RemoveCause cause =
                hanging.level.getBlockState(hanging.blockPosition()).isAir()
                        ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.PHYSICS
                        : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.OBSTRUCTION;

        return new org.bukkit.event.hanging.HangingBreakEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(), cause).callEvent();
    }

// EntityEvents.hangingBreak @..1.15.2
    /** HangingBreakEvent。支えが無くなって落ちる直前。 */
    public static boolean hangingBreak(final net.minecraft.world.entity.decoration.HangingEntity hanging) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.hanging.HangingBreakEvent.RemoveCause cause =
                hanging.level.getBlockState(hanging.getPos()).isAir()
                        ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.PHYSICS
                        : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.OBSTRUCTION;

        return new org.bukkit.event.hanging.HangingBreakEvent(
                (org.bukkit.entity.Hanging) hanging.getBukkitEntity(), cause).callEvent();
    }

// EntityEvents.hangingBreakTick @1.21..1.21.1
    /** {@code BlockAttachedEntity.tick} 用。ブロックに埋まっていれば OBSTRUCTION、そうでなければ PHYSICS。 */
    public static boolean hangingBreakTick(final Entity entity) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        return hangingBreak(entity, entity.level().getBlockState(entity.blockPosition()).isAir()
                ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.PHYSICS
                : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.OBSTRUCTION);
    }


// EntityEvents.raidFinish @1.14.4..1.20.6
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



// EntityEvents.raidFinish @1.21..1.21.1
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

// EntityEvents.raidSpawnWave @1.14.4..1.21.1
    /** RaidSpawnWaveEvent。1 波が出たあと。 */
    public static void raidSpawnWave(final net.minecraft.world.entity.raid.Raid raid,
                                     final net.minecraft.world.entity.raid.Raider leader,
                                     final java.util.List<net.minecraft.world.entity.raid.Raider> raiders) {
        if (!listening(org.bukkit.event.raid.RaidSpawnWaveEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callRaidSpawnWaveEvent(raid, leader, raiders);
    }
// @..1.14.3


    // RaidFinishEvent と RaidSpawnWaveEvent は、このバージョンの Paper-API に無い
// @end

// EntityEvents.entityTeleportCommand @..1.21.1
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

// EntityEvents.endGatewayTeleport @1.17.1..1.20.6
    /**
     * PlayerTeleportEndGatewayEvent と EntityTeleportEndGatewayEvent。
     * エンドゲートウェイで飛ばす直前。
     */
    public static boolean endGatewayTeleport(final Entity entity,
                                             final net.minecraft.server.level.ServerLevel level,
                                             final net.minecraft.core.BlockPos to,
                                             final net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
        final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();
        final org.bukkit.Location from = bukkit.getLocation();
        final org.bukkit.Location target = new org.bukkit.Location(level.getWorld(),
                to.getX() + 0.5, to.getY(), to.getZ() + 0.5, from.getYaw(), from.getPitch());

        if (bukkit instanceof org.bukkit.entity.Player player) {
            if (!listening(com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent.getHandlerList())) {
                return true;
            }

            return new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player, from, target,
                    new org.bukkit.craftbukkit.block.CraftEndGateway(level.getWorld(), gateway)).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.entity.EntityTeleportEndGatewayEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EntityTeleportEndGatewayEvent(bukkit, from, target,
                new org.bukkit.craftbukkit.block.CraftEndGateway(level.getWorld(), gateway)).callEvent();
    }

// EntityEvents.endGatewayTeleport @..1.17
    /**
     * PlayerTeleportEndGatewayEvent と EntityTeleportEndGatewayEvent。
     * エンドゲートウェイで飛ばす直前。
     */
    public static boolean endGatewayTeleport(final Entity entity,
                                             final net.minecraft.server.level.ServerLevel level,
                                             final net.minecraft.core.BlockPos to,
                                             final net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
        final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();
        final org.bukkit.Location from = bukkit.getLocation();
        final org.bukkit.Location target = new org.bukkit.Location(level.getWorld(),
                to.getX() + 0.5, to.getY(), to.getZ() + 0.5, from.getYaw(), from.getPitch());

        if (bukkit instanceof org.bukkit.entity.Player player) {
            if (!listening(com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent.getHandlerList())) {
                return true;
            }

            return new com.destroystokyo.paper.event.player.PlayerTeleportEndGatewayEvent(player, from, target,
                    new org.bukkit.craftbukkit.block.CraftEndGateway(org.bukkit.craftbukkit.block.CraftBlock.at(level, gateway.getBlockPos()))).callEvent();
        }

        if (!listening(com.destroystokyo.paper.event.entity.EntityTeleportEndGatewayEvent.getHandlerList())) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.EntityTeleportEndGatewayEvent(bukkit, from, target,
                new org.bukkit.craftbukkit.block.CraftEndGateway(org.bukkit.craftbukkit.block.CraftBlock.at(level, gateway.getBlockPos()))).callEvent();
    }



// EntityEvents.portalReady @1.19..1.20.6
    /** EntityPortalReadyEvent。ポータルで飛ぶ用意ができた直後。 */
    public static boolean portalReady(final Entity entity, final ServerLevel destination) {
        if (!listening(io.papermc.paper.event.entity.EntityPortalReadyEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityPortalReadyEvent(entity.getBukkitEntity(),
                destination == null ? null : destination.getWorld(), org.bukkit.PortalType.NETHER).callEvent();
    }
// @..1.18.2



// @1.16.1..1.18.2
    // EntityPortalReadyEvent は Paper API に無い
// @..1.15.2
    // EntityPortalReadyEvent は Paper API に無い(呼ぶ所は無かった)
// @end


// EntityEvents.dragonFlame @..1.20.6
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

// EntityEvents.dragonFlame @1.21..1.21.1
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


// EntityEvents.vehicleBlockCollision @1.20..1.21.1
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


// EntityEvents.vehicleBlockCollision @1.19.3..1.19.4
    /** VehicleBlockCollisionEvent。乗り物がブロックにぶつかった直後。 */
    public static void vehicleBlockCollision(final Entity entity,
                                            final net.minecraft.world.phys.Vec3 wanted,
                                            final net.minecraft.world.phys.Vec3 moved) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Vehicle vehicle)
                || !listening(org.bukkit.event.vehicle.VehicleBlockCollisionEvent.getHandlerList())) {
            return;
        }

        org.bukkit.block.Block block = entity.level.getWorld().getBlockAt(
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


// EntityEvents.vehicleBlockCollision @1.15..1.18.2
    /** VehicleBlockCollisionEvent。乗り物がブロックにぶつかった直後。 */
    public static void vehicleBlockCollision(final Entity entity,
                                            final net.minecraft.world.phys.Vec3 wanted,
                                            final net.minecraft.world.phys.Vec3 moved) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Vehicle vehicle)
                || !listening(org.bukkit.event.vehicle.VehicleBlockCollisionEvent.getHandlerList())) {
            return;
        }

        org.bukkit.block.Block block = entity.level.getWorld().getBlockAt(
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

        // 1.18.2 のコンストラクタはぶつかった向きを取らない
        new org.bukkit.event.vehicle.VehicleBlockCollisionEvent(vehicle, block).callEvent();
    }


// EntityEvents.vehicleBlockCollision @1.19..1.19.2
    /** VehicleBlockCollisionEvent。乗り物がブロックにぶつかった直後。 */
    public static void vehicleBlockCollision(final Entity entity,
                                            final net.minecraft.world.phys.Vec3 wanted,
                                            final net.minecraft.world.phys.Vec3 moved) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Vehicle vehicle)
                || !listening(org.bukkit.event.vehicle.VehicleBlockCollisionEvent.getHandlerList())) {
            return;
        }

        org.bukkit.block.Block block = entity.level.getWorld().getBlockAt(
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

        // 1.19.1 のコンストラクタはぶつかった向きを取らない
        new org.bukkit.event.vehicle.VehicleBlockCollisionEvent(vehicle, block).callEvent();
    }


// EntityEvents.vehicleBlockCollision @1.14.4
    /** VehicleBlockCollisionEvent。乗り物がブロックにぶつかった直後。 */
    public static void vehicleBlockCollision(final Entity entity,
                                            final net.minecraft.world.phys.Vec3 wanted,
                                            final net.minecraft.world.phys.Vec3 moved) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Vehicle vehicle)
                || !listening(org.bukkit.event.vehicle.VehicleBlockCollisionEvent.getHandlerList())) {
            return;
        }

        org.bukkit.block.Block block = entity.level.getWorld().getBlockAt(
                net.minecraft.util.Mth.floor(entity.x),
                net.minecraft.util.Mth.floor(entity.y),
                net.minecraft.util.Mth.floor(entity.z));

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

        // 1.18.2 のコンストラクタはぶつかった向きを取らない
        new org.bukkit.event.vehicle.VehicleBlockCollisionEvent(vehicle, block).callEvent();
    }


// EntityEvents.vehicleBlockCollision @..1.14.3
    /** VehicleBlockCollisionEvent。乗り物がブロックにぶつかった直後。 */
    public static void vehicleBlockCollision(final Entity entity,
                                            final net.minecraft.world.phys.Vec3 wanted,
                                            final net.minecraft.world.phys.Vec3 moved) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Vehicle vehicle)
                || !listening(org.bukkit.event.vehicle.VehicleBlockCollisionEvent.getHandlerList())) {
            return;
        }

        org.bukkit.block.Block block = entity.level.getWorld().getBlockAt(
                net.minecraft.util.Mth.floor(entity.x),
                net.minecraft.util.Mth.floor(entity.y),
                net.minecraft.util.Mth.floor(entity.z));

        if (wanted.x > moved.x) {
            block = block.getRelative(org.bukkit.block.BlockFace.EAST);
        } else if (wanted.x < moved.x) {
            block = block.getRelative(org.bukkit.block.BlockFace.WEST);
        } else if (wanted.z > moved.z) {
            block = block.getRelative(org.bukkit.block.BlockFace.SOUTH);
        } else if (wanted.z < moved.z) {
            block = block.getRelative(org.bukkit.block.BlockFace.NORTH);
        }

        // 1.14.3 の Bukkit に Material.isAir は無い。Paper の isEmpty が同じ 3 種の空気を見る
        if (block.getType().isEmpty()) {
            return;
        }

        // 1.18.2 のコンストラクタはぶつかった向きを取らない
        new org.bukkit.event.vehicle.VehicleBlockCollisionEvent(vehicle, block).callEvent();
    }


// EntityEvents.phantomPreSpawn @1.20..1.21.1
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


// EntityEvents.phantomPreSpawn @1.19.4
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
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld()),
                player.getBukkitEntity(),
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL).callEvent();
    }


// EntityEvents.phantomPreSpawn @..1.19.3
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
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                player.getBukkitEntity(),
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.NATURAL).callEvent();
    }


// EntityEvents.preSpawnerSpawn @1.20.2..1.21.1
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


// EntityEvents.preSpawnerSpawn @1.20..1.20.1
    /** PreSpawnerSpawnEvent。スポナーが中身を作る直前。 */
    public static boolean preSpawnerSpawn(final net.minecraft.world.level.Level level,
                                          final net.minecraft.world.entity.EntityType<?> type,
                                          final double x, final double y, final double z,
                                          final net.minecraft.core.BlockPos spawner) {
        if (!listening(com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        // 1.20.1 の Paper はキーの名前で Bukkit の型を引き、無ければ発火しない(CraftEntityType は 1.20.2 から)
        final org.bukkit.entity.EntityType bukkitType = org.bukkit.entity.EntityType.fromName(
                net.minecraft.world.entity.EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent(
                new org.bukkit.Location(level.getWorld(), x, y, z), bukkitType,
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(spawner, level)).callEvent();
    }


// EntityEvents.preSpawnerSpawn @1.19.4
    /**
     * PreSpawnerSpawnEvent。スポナーが中身を作る直前。
     *
     */
    public static boolean preSpawnerSpawn(final net.minecraft.world.level.Level level,
                                          final net.minecraft.world.entity.EntityType<?> type,
                                          final double x, final double y, final double z,
                                          final net.minecraft.core.BlockPos spawner) {
        if (!listening(com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.EntityType bukkitType = org.bukkit.entity.EntityType.fromName(
                net.minecraft.world.entity.EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent(
                new org.bukkit.Location(level.getWorld(), x, y, z), bukkitType,
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(spawner, level.getWorld())).callEvent();
    }


// EntityEvents.preSpawnerSpawn @..1.19.3
    /**
     * PreSpawnerSpawnEvent。スポナーが中身を作る直前。
     *
     */
    public static boolean preSpawnerSpawn(final net.minecraft.world.level.Level level,
                                          final net.minecraft.world.entity.EntityType<?> type,
                                          final double x, final double y, final double z,
                                          final net.minecraft.core.BlockPos spawner) {
        if (!listening(com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.EntityType bukkitType = org.bukkit.entity.EntityType.fromName(
                net.minecraft.world.entity.EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent(
                new org.bukkit.Location(level.getWorld(), x, y, z), bukkitType,
                new org.bukkit.Location(level.getWorld(), spawner.getX(), spawner.getY(), spawner.getZ())).callEvent();
    }


// EntityEvents.hangingBreakByLightning @1.16.1..1.21.1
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


// EntityEvents.hangingBreakByLightning @..1.15.2
    /** HangingBreakByEntityEvent。雷が額縁や絵に当たったとき。 */
    public static boolean hangingBreakByLightning(final Entity entity,
                                                  final net.minecraft.world.entity.global.LightningBolt lightning) {
        if (!(entity.getBukkitEntity() instanceof org.bukkit.entity.Hanging hanging)
                || !listening(org.bukkit.event.hanging.HangingBreakByEntityEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.hanging.HangingBreakByEntityEvent(hanging,
                lightning.getBukkitEntity()).callEvent();
    }

// EntityEvents.elderGuardianListening @1.16.5..1.21.1
    /** ElderGuardianAppearanceEvent に登録があるか。並びを絞る前に見る。 */
    public static boolean elderGuardianListening() {
        return listening(io.papermc.paper.event.entity.ElderGuardianAppearanceEvent.getHandlerList());
    }

// EntityEvents.elderGuardianAppearance @1.16.5..1.21.1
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


// EntityEvents.areaEffectCloudApply @..1.15.2,1.16.5..1.21.1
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

// EntityEvents.areaEffectCloudApply @1.16.1..1.16.4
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

// EntityEvents.areaEffectCloudApply @26.4.1..
    /**
     * AreaEffectCloudApplyEvent。雲が効果をかける相手を決める直前({@code AreaEffectCloud.tick})。
     *
     * <p>vanilla と同じ判定(まだかけていない・効く・半径の内)で相手を集めて発火し、プラグインが
     * 外した相手(取り消しなら全部)を vanilla の並びから抜く。相手が 0 でも出す(Paper と同じ)。
     * プラグインが足した相手にはかけない。
     *
     */
    public static void areaEffectCloudApply(final net.minecraft.world.entity.AreaEffectCloud cloud,
                                            final List<LivingEntity> entities, final List<MobEffectInstance> effects,
                                            final float radius, final Map<Entity, Integer> victims) {
        if (entities.isEmpty() || !listening(org.bukkit.event.entity.AreaEffectCloudApplyEvent.getHandlerList())) {
            return;
        }

        final List<LivingEntity> affected = new ArrayList<>();
        final List<org.bukkit.entity.LivingEntity> bukkit = new ArrayList<>();

        // 使うたびに縮む分を引き、尽きたところで打ち切る(vanilla と Paper と同じ)
        float walkRadius = radius;
        int walkDuration = cloud.getDuration();

        for (final LivingEntity entity : entities) {
            if (victims.containsKey(entity) || !entity.isAffectedByPotions()
                    || effects.stream().noneMatch(entity::canBeAffected)) {
                continue;
            }

            final double xd = entity.getX() - cloud.getX();
            final double zd = entity.getZ() - cloud.getZ();

            if (xd * xd + zd * zd <= walkRadius * walkRadius) {
                affected.add(entity);
                bukkit.add(entity.getBukkitEntity());

                if (cloud.getRadiusOnUse() != 0.0F) {
                    walkRadius += cloud.getRadiusOnUse();

                    if (walkRadius < 0.5F) {
                        break;
                    }
                }

                if (cloud.getDurationOnUse() != 0 && walkDuration != net.minecraft.world.entity.AreaEffectCloud.INFINITE_DURATION) {
                    walkDuration += cloud.getDurationOnUse();

                    if (walkDuration <= 0) {
                        break;
                    }
                }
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


// EntityEvents.pathfind @1.20..1.21.1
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


// EntityEvents.pathfind @1.19.4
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
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(target, mob.level.getWorld()),
                targetEntity == null ? null : targetEntity.getBukkitEntity()).callEvent();
    }


// EntityEvents.pathfind @..1.19.3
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
                new org.bukkit.Location(mob.level.getWorld(), target.getX(), target.getY(), target.getZ()),
                targetEntity == null ? null : targetEntity.getBukkitEntity()).callEvent();
    }

// EntityEvents.unownedSkull @1.20.4..1.21.1
    /**
     * 持ち主のいないウィザースカルの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code magic()} をそのまま渡すので、催しの「殴った者」が
     * 空になる。Paper は {@code customEventDamager} でスカル自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返すので、
     * 増えるのは static 呼び出しが 1 つ。
     *
     */
    public static net.minecraft.world.damagesource.DamageSource unownedSkull(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity skull) {
        if (!listening(org.bukkit.event.entity.EntityDamageByEntityEvent.getHandlerList())) {
            return source;
        }

        return source.customEventDamager(skull);
    }

// EntityEvents.pearlDamage @1.20.4..1.21.1
    /**
     * エンダーパールの落下の 5 ダメージの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code fall()} をそのまま渡すので、イベントの damager が
     * 空になる。Paper は {@code customEventDamager} でパール自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返す。
     *
     */
    public static net.minecraft.world.damagesource.DamageSource pearlDamage(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity pearl) {
        if (!listening(org.bukkit.event.entity.EntityDamageByEntityEvent.getHandlerList())) {
            return source;
        }

        return source.customEventDamager(pearl);
    }

// EntityEvents.playerTrade @1.16.4..1.17
    /**
     * PlayerTradeEvent。取引が成立した直後。
     *
     * <p>Paper は {@code processTrade} に引数を足して、取り消しと
     * 「使用回数を増やすか」を通している。vanilla の署名は変えられないので、
     * <b>渡しているのは出すことだけ。</b>
     */
    public static void playerTrade(final net.minecraft.world.entity.npc.AbstractVillager villager,
                                   final net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!(villager.getTradingPlayer() instanceof net.minecraft.server.level.ServerPlayer player)
                || !listening(io.papermc.paper.event.player.PlayerTradeEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.player.PlayerTradeEvent(player.getBukkitEntity(),
                (org.bukkit.entity.AbstractVillager) villager.getBukkitEntity(),
                offer.asBukkit(), true, true).callEvent();
    }

// EntityEvents.unownedSkull @..1.19.4
    /**
     * 持ち主のいないウィザースカルの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code magic()} をそのまま渡すので、催しの「殴った者」が
     * 空になる。Paper は {@code customEventDamager} でスカル自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返すので、
     * 増えるのは static 呼び出しが 1 つ。
     *
     */
    public static net.minecraft.world.damagesource.DamageSource unownedSkull(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity skull) {
        // 1.19.4 の DamageSource に customEventDamager は無い(Paper も殴った者を入れていない)。
        return source;
    }

// EntityEvents.unownedSkull @1.20..1.20.2
    /**
     * 持ち主のいないウィザースカルの EntityDamageByEntityEvent。
     *
     * <p>vanilla は {@code magic()} をそのまま渡すので、催しの「殴った者」が
     * 空になる。Paper は {@code customEventDamager} でスカル自身を入れる。
     * 聞き手がいなければ渡された damage source をそのまま返すので、
     * 増えるのは static 呼び出しが 1 つ。
     *
     */
    public static net.minecraft.world.damagesource.DamageSource unownedSkull(
            final net.minecraft.world.damagesource.DamageSource source,
            final net.minecraft.world.entity.Entity skull) {
        // 1.20.2 の DamageSource に customEventDamager は無い(Paper 1.20.2 も magic() をそのまま渡す。
        return source;
    }

// EntityEvents.pickupArrow @1.20..1.20.6
    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     *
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


// EntityEvents.explosionPrime @..1.14
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.14): Paper-Server@0a81a414b src/main/java/net/minecraft/world/entity/monster/Creeper.java:241、boss/wither/WitherBoss.java:246、boss/enderdragon/EndCrystal.java:117、
        // Paper-API@0690f18fd src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.14.1
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.14.1): Paper-Server@603035ab5 src/main/java/net/minecraft/world/entity/monster/Creeper.java:241、boss/wither/WitherBoss.java:246、boss/enderdragon/EndCrystal.java:117、
        // Paper-API@677941145 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.14.2
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.14.2): Paper-Server@85437d8ee src/main/java/net/minecraft/world/entity/monster/Creeper.java:241、boss/wither/WitherBoss.java:246、boss/enderdragon/EndCrystal.java:116、
        // Paper-API@edf2b8fe8 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.14.3
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.14.3): Paper-Server@aebb49a09 src/main/java/net/minecraft/world/entity/monster/Creeper.java:242、boss/wither/WitherBoss.java:247、boss/enderdragon/EndCrystal.java:116、
        // Paper-API@f7cc1fdbb src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.14.4
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.14.4): Paper-Server@6953e0031 src/main/java/net/minecraft/world/entity/monster/Creeper.java:242、boss/wither/WitherBoss.java:247、boss/enderdragon/EndCrystal.java:116、
        // Paper-API@1bcffbee3 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.15
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.15): Paper-Server@a6b110ba0 src/main/java/net/minecraft/world/entity/monster/Creeper.java:244、boss/wither/WitherBoss.java:247、boss/enderdragon/EndCrystal.java:113、
        // Paper-API@4d56ecfd1 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.15.1
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.15.1): Paper-Server@90de801e5 src/main/java/net/minecraft/world/entity/monster/Creeper.java:244、boss/wither/WitherBoss.java:247、boss/enderdragon/EndCrystal.java:113、
        // Paper-API@f92d96bf9 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.15.2
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.15.2): Paper-Server@4409c673f src/main/java/net/minecraft/world/entity/monster/Creeper.java:244、boss/wither/WitherBoss.java:247、boss/enderdragon/EndCrystal.java:113、
        // Paper-API@023bfbfe8 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.16.1
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.16.1): Paper-Server@ebb4d167c src/main/java/net/minecraft/world/entity/monster/Creeper.java:245、boss/wither/WitherBoss.java:248、boss/enderdragon/EndCrystal.java:114、
        // Paper-API@de51d9a63 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.16.2
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.16.2): Paper-Server@ded1d9161 src/main/java/net/minecraft/world/entity/monster/Creeper.java:246、boss/wither/WitherBoss.java:248、boss/enderdragon/EndCrystal.java:114、
        // Paper-API@5fd7c7f72 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.16.3
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.16.3): Paper-Server@ea3fd8a86 src/main/java/net/minecraft/world/entity/monster/Creeper.java:246、boss/wither/WitherBoss.java:248、boss/enderdragon/EndCrystal.java:114、
        // Paper-API@5a08c1ec9 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.16.4
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.16.4): Paper-Server@2b4f9f7b6 src/main/java/net/minecraft/world/entity/monster/Creeper.java:246、boss/wither/WitherBoss.java:248、boss/enderdragon/EndCrystal.java:114、
        // Paper-API@1e04e8dfb src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.16.5
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.16.5): Paper-Server@ce62a217e src/main/java/net/minecraft/world/entity/monster/Creeper.java:246、boss/wither/WitherBoss.java:254、boss/enderdragon/EndCrystal.java:128、
        // Paper-API@d9a01222a src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.17
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.17): Paper-Server@ffe6e3ce7 src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:258、boss/enderdragon/EndCrystal.java:130、
        // Paper-API@3b82e9462 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.17.1
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.17.1): Paper-Server@267054901 src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:258、boss/enderdragon/EndCrystal.java:130、
        // Paper-API@4e68e4401 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.18
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.18): Paper-Server@62e1ced1b src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:269、boss/enderdragon/EndCrystal.java:129、
        // Paper-API@7753b6faa src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.18.1
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.18.1): Paper-Server@6ea5bcff5 src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:269、boss/enderdragon/EndCrystal.java:129、
        // Paper-API@abfbbee0b src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.18.2
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.18.2): Paper-Server@9c28dabcf src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:268、boss/enderdragon/EndCrystal.java:129、
        // Paper-API@81c518105 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.19
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.19): Paper-Server@bb5013d4e src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:268、boss/enderdragon/EndCrystal.java:129、
        // Paper-API@d0dd52a58 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.19.1
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.19.1): Paper-Server@9e796c70a src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:268、boss/enderdragon/EndCrystal.java:129、
        // Paper-API@182a6c1ad src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.19.2
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.19.2): Paper-Server@4d7b9a645 src/main/java/net/minecraft/world/entity/monster/Creeper.java:266、boss/wither/WitherBoss.java:268、boss/enderdragon/EndCrystal.java:129、
        // Paper-API@357f2d833 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.19.3
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.19.3): Paper-Server@42f369ca8 src/main/java/net/minecraft/world/entity/monster/Creeper.java:272、boss/wither/WitherBoss.java:266、boss/enderdragon/EndCrystal.java:129、
        // Paper-API@537f56fbc src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }


// EntityEvents.explosionPrime @1.19.4
    /**
     * ExplosionPrimeEvent。登録があれば発火して返す。呼ぶ側は null なら vanilla の explode を、
     * そうでなければ取り消しを見て、イベントの半径と火で explode する。
     * 1.19.4 の CraftEventFactory には組み立てる関数が無いので、Paper の EndCrystal と同じ形で作る。
     */
    public static ExplosionPrimeEvent explosionPrime(final Entity entity, final float radius, final boolean fire) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        // Paper の Creeper・WitherBoss・EndCrystal は Entity を取るコンストラクタで作る。この 3 つの Bukkit の実体は Explosive ではない
        // 読んだ位置(Paper 1.19.4): Paper-Server@d24de6212 src/main/java/net/minecraft/world/entity/monster/Creeper.java:270、boss/wither/WitherBoss.java:267、boss/enderdragon/EndCrystal.java:130、
        // Paper-API@84ba44a11 src/main/java/org/bukkit/event/entity/ExplosionPrimeEvent.java:18
        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(entity.getBukkitEntity(), radius, fire);
        event.callEvent();

        return event;
    }

// EntityEvents.ignite @1.14.3..1.19.4
    /** EntityCombustEvent の秒数が vanilla と違えばその秒数で燃やし、false を返す(vanilla の行は飛ばす)。 */
    private static boolean ignite(final Entity entity, final float duration, final float vanilla) {
        if (duration != vanilla) {
            entity.setRemainingFireTicks(Mth.floor(duration * 20.0F));

            return false;
        }

        return true;
    }

// EntityEvents.ignite @..1.14.2
    /** EntityCombustEvent の秒数が vanilla と違えばその秒数で燃やし、false を返す(vanilla の行は飛ばす)。 */
    private static boolean ignite(final Entity entity, final float duration, final float vanilla) {
        if (duration != vanilla) {
            entity.remainingFireTicks = Mth.floor(duration * 20.0F); // 1.14.2 に setter は無い

            return false;
        }

        return true;
    }
// EntityEvents.pickupArrow @1.18..1.19.4
    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     *
     */
    public static boolean pickupArrow(final AbstractArrow arrow, final Player player, final ItemStack pickupItem) {
        if (arrow.pickup != AbstractArrow.Pickup.ALLOWED || pickupItem.isEmpty()
                || player.getInventory().canHold(pickupItem) <= 0) {
            return true;
        }

        final ItemEntity item = new ItemEntity(arrow.getLevel(), arrow.getX(), arrow.getY(), arrow.getZ(), pickupItem);

        return new PlayerPickupArrowEvent((org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.entity.Item) item.getBukkitEntity(), (org.bukkit.entity.AbstractArrow) arrow.getBukkitEntity()).callEvent();
    }
// EntityEvents.pickupArrow @1.17..1.17.1
    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     *
     */
    public static boolean pickupArrow(final AbstractArrow arrow, final Player player, final ItemStack pickupItem) {
        if (arrow.pickup != AbstractArrow.Pickup.ALLOWED || pickupItem.isEmpty()
                || player.getInventory().canHold(pickupItem) <= 0) {
            return true;
        }

        final ItemEntity item = new ItemEntity(arrow.level, arrow.getX(), arrow.getY(), arrow.getZ(), pickupItem);

        return new PlayerPickupArrowEvent((org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.entity.Item) item.getBukkitEntity(), (org.bukkit.entity.AbstractArrow) arrow.getBukkitEntity()).callEvent();
    }
// EntityEvents.pickupArrow @1.15..1.16.5
    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     *
     */
    public static boolean pickupArrow(final AbstractArrow arrow, final Player player, final ItemStack pickupItem) {
        if (arrow.pickup != AbstractArrow.Pickup.ALLOWED || pickupItem.isEmpty()
                || player.inventory.canHold(pickupItem) <= 0) {
            return true;
        }

        final ItemEntity item = new ItemEntity(arrow.level, arrow.getX(), arrow.getY(), arrow.getZ(), pickupItem);

        return new PlayerPickupArrowEvent((org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.entity.Item) item.getBukkitEntity(), (org.bukkit.entity.AbstractArrow) arrow.getBukkitEntity()).callEvent();
    }
// EntityEvents.pickupArrow @..1.14.4
    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     *
     */
    public static boolean pickupArrow(final AbstractArrow arrow, final Player player, final ItemStack pickupItem) {
        if (arrow.pickup != AbstractArrow.Pickup.ALLOWED || pickupItem.isEmpty()
                || player.inventory.canHold(pickupItem) <= 0) {
            return true;
        }

        final ItemEntity item = new ItemEntity(arrow.level, arrow.x, arrow.y, arrow.z, pickupItem);

        return new PlayerPickupArrowEvent((org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.entity.Item) item.getBukkitEntity(), (org.bukkit.entity.AbstractArrow) arrow.getBukkitEntity()).callEvent();
    }
// @..1.21.1

    // ------------------------------------------------------------ ポーションの飛沫
// @end

// EntityEvents.splashHit @1.20.2..1.21.1
    private static net.minecraft.world.phys.HitResult splashHit;

// EntityEvents.splashHit @1.20.2..1.21.1
    /**
     * 割れた位置を置く({@code onHit} から。水・飛沫・残留のイベントに載せる)。
     * vanilla の {@code applyWater}、{@code applySplash}、{@code makeAreaOfEffectCloud} は割れた位置を受けないので、ここで控える。
     */
    public static void splashHit(final net.minecraft.world.phys.HitResult hitResult) {
        if (listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList())
                || listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            splashHit = hitResult;
        }
    }

// EntityEvents.waterSplash @1.20.4..1.21.1
    /**
     * WaterBottleSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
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

// EntityEvents.waterSplash @1.20.2
    /**
     * WaterBottleSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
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

        // Paper 1.20.2 は割れた位置を載せずに直接作る
        final io.papermc.paper.event.entity.WaterBottleSplashEvent event = new io.papermc.paper.event.entity.WaterBottleSplashEvent(
                (org.bukkit.entity.ThrownPotion) potion.getBukkitEntity(), affected, rehydrate, extinguish);
        event.callEvent();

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

// EntityEvents.waterSplash @1.20..1.20.1
    /**
     * WaterBottleSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion) {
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

        // Paper は割れた位置を載せずに直接作る
        final io.papermc.paper.event.entity.WaterBottleSplashEvent event = new io.papermc.paper.event.entity.WaterBottleSplashEvent(
                (org.bukkit.entity.ThrownPotion) potion.getBukkitEntity(), affected, rehydrate, extinguish);
        event.callEvent();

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

// EntityEvents.waterSplash @1.19.4
    /**
     * WaterBottleSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion) {
        if (!listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();
        final Set<org.bukkit.entity.LivingEntity> rehydrate = new HashSet<>();
        final Set<org.bukkit.entity.LivingEntity> extinguish = new HashSet<>();

        for (LivingEntity entity : potion.getLevel().getEntitiesOfClass(LivingEntity.class, aabb,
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

        // Paper 1.20 は割れた位置を載せずに直接作る
        final io.papermc.paper.event.entity.WaterBottleSplashEvent event = new io.papermc.paper.event.entity.WaterBottleSplashEvent(
                (org.bukkit.entity.ThrownPotion) potion.getBukkitEntity(), affected, rehydrate, extinguish);
        event.callEvent();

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

// EntityEvents.waterSplash @1.19.3
    /**
     * WaterBottleSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。登録があれば
     * vanilla と同じ範囲・同じ判定で相手を集めて発火し、イベントの結果で傷つける・消火する・潤す。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion) {
        if (!listening(io.papermc.paper.event.entity.WaterBottleSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();
        final Set<org.bukkit.entity.LivingEntity> rehydrate = new HashSet<>();
        final Set<org.bukkit.entity.LivingEntity> extinguish = new HashSet<>();

        for (LivingEntity entity : potion.getLevel().getEntitiesOfClass(LivingEntity.class, aabb,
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

        // Paper 1.20 は割れた位置を載せずに直接作る
        final io.papermc.paper.event.entity.WaterBottleSplashEvent event = new io.papermc.paper.event.entity.WaterBottleSplashEvent(
                (org.bukkit.entity.ThrownPotion) potion.getBukkitEntity(), affected, rehydrate, extinguish);
        event.callEvent();

        if (event.isCancelled()) {
            return false;
        }

        for (org.bukkit.entity.LivingEntity toDamage : event.getToDamage()) {
            ((CraftLivingEntity) toDamage).getHandle().hurt(
                    net.minecraft.world.damagesource.DamageSource.indirectMagic(potion, potion.getOwner()), 1.0F);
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

// EntityEvents.waterSplash @1.18..1.19.2
    /**
     * PotionSplashEvent(水のポーション)。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。
     * Paper は WaterBottleSplashEvent を持たず、水でも PotionSplashEvent を出す。登録があれば vanilla と同じ範囲で
     * 相手を集め(水に弱いものは距離で弱めた強さ、ウーパールーパーは 1.0)、取り消されなければ、強さが 0 より大きい
     * ウーパールーパーは潤し、ほかは傷つける(Paper と同じ)。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion) {
        if (!listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        for (LivingEntity entity : potion.getLevel().getEntitiesOfClass(LivingEntity.class, aabb,
                net.minecraft.world.entity.projectile.ThrownPotion.WATER_SENSITIVE)) {
            final double dist = potion.distanceToSqr(entity);

            if (dist < 16.0 && entity.isSensitiveToWater()) {
                affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), 1.0 - Math.sqrt(dist) / 4.0);
            }
        }

        for (Axolotl axolotl : potion.getLevel().getEntitiesOfClass(Axolotl.class, aabb)) {
            affected.put((org.bukkit.entity.LivingEntity) axolotl.getBukkitEntity(), 1.0);
        }

        final org.bukkit.event.entity.PotionSplashEvent event = CraftEventFactory.callPotionSplashEvent(potion, affected);

        if (event.isCancelled()) {
            return false;
        }

        for (org.bukkit.entity.LivingEntity victim : event.getAffectedEntities()) {
            final LivingEntity entity = ((CraftLivingEntity) victim).getHandle();

            if (entity instanceof Axolotl axolotl && event.getIntensity(victim) > 0) {
                axolotl.rehydrate();
            } else {
                entity.hurt(net.minecraft.world.damagesource.DamageSource.indirectMagic(potion, potion.getOwner()), 1.0F);
            }
        }

        return false;
    }

// EntityEvents.waterSplash @1.17..1.17.1
    /**
     * PotionSplashEvent(水のポーション)。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。
     * 1.18.2 の Paper は WaterBottleSplashEvent を持たず、水でも PotionSplashEvent を出す。登録があれば vanilla と同じ範囲で
     * 相手を集め(水に弱いものは距離で弱めた強さ、ウーパールーパーは 1.0)、取り消されなければ、強さが 0 より大きい
     * ウーパールーパーは潤し、ほかは傷つける(Paper と同じ)。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion) {
        if (!listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        for (LivingEntity entity : potion.level.getEntitiesOfClass(LivingEntity.class, aabb,
                net.minecraft.world.entity.projectile.ThrownPotion.WATER_SENSITIVE)) {
            final double dist = potion.distanceToSqr(entity);

            if (dist < 16.0 && entity.isSensitiveToWater()) {
                affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), 1.0 - Math.sqrt(dist) / 4.0);
            }
        }

        for (Axolotl axolotl : potion.level.getEntitiesOfClass(Axolotl.class, aabb)) {
            affected.put((org.bukkit.entity.LivingEntity) axolotl.getBukkitEntity(), 1.0);
        }

        final org.bukkit.event.entity.PotionSplashEvent event = CraftEventFactory.callPotionSplashEvent(potion, affected);

        if (event.isCancelled()) {
            return false;
        }

        for (org.bukkit.entity.LivingEntity victim : event.getAffectedEntities()) {
            final LivingEntity entity = ((CraftLivingEntity) victim).getHandle();

            if (entity instanceof Axolotl axolotl && event.getIntensity(victim) > 0) {
                axolotl.rehydrate();
            } else {
                // 1.17.1 の vanilla と Paper は傷の元を当たった相手にしている
                entity.hurt(net.minecraft.world.damagesource.DamageSource.indirectMagic(entity, potion.getOwner()), 1.0F);
            }
        }

        return false;
    }

// EntityEvents.waterSplash @1.16.5
    /**
     * PotionSplashEvent(水のポーション)。{@code net.minecraft.world.entity.projectile.ThrownPotion.applyWater} の本体を囲む。
     * 1.16.5 の Paper は WaterBottleSplashEvent を持たず、水でも PotionSplashEvent を出す。登録があれば vanilla と同じ範囲で
     * 相手を集め(水に弱いものは距離で弱めた強さ)、取り消されなければ傷つける(Paper と同じ。ウーパールーパーは 1.17 から)。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla の本体へ進んでよいか
     */
    public static boolean waterSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion) {
        if (!listening(org.bukkit.event.entity.PotionSplashEvent.getHandlerList())) {
            return true;
        }

        final AABB aabb = potion.getBoundingBox().inflate(4.0, 2.0, 4.0);
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        for (LivingEntity entity : potion.level.getEntitiesOfClass(LivingEntity.class, aabb,
                net.minecraft.world.entity.projectile.ThrownPotion.WATER_SENSITIVE)) {
            final double dist = potion.distanceToSqr(entity);

            if (dist < 16.0 && entity.isSensitiveToWater()) {
                affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), 1.0 - Math.sqrt(dist) / 4.0);
            }
        }

        final org.bukkit.event.entity.PotionSplashEvent event = CraftEventFactory.callPotionSplashEvent(potion, affected);

        if (event.isCancelled()) {
            return false;
        }

        for (org.bukkit.entity.LivingEntity victim : event.getAffectedEntities()) {
            final LivingEntity entity = ((CraftLivingEntity) victim).getHandle();
            // 1.16.5 の vanilla と Paper は傷の元を当たった相手にしている
            entity.hurt(net.minecraft.world.damagesource.DamageSource.indirectMagic(entity, potion.getOwner()), 1.0F);
        }

        return false;
    }

// EntityEvents.potionSplash @1.20.5..1.21.1
    /**
     * PotionSplashEvent。{@code ThrownPotion.applySplash} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code applySplash} を呼ばない)。
     * Paper の PvP の設定による効果の除外(CraftBukkit の挙動の変更)は入れていない。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                       final Iterable<MobEffectInstance> mobEffects,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final net.minecraft.world.phys.HitResult hitResult = splashHit;
        splashHit = null;
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは vanilla と同じ(投げた物との距離、当たった相手は 1.0)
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

// EntityEvents.potionSplash @1.20.2..1.20.4
    /**
     * PotionSplashEvent。{@code ThrownPotion.applySplash} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code applySplash} を呼ばない)。
     * Paper の PvP の設定による効果の除外は {@link #splashPvpBlocked}(世界の pvpMode がサーバーの設定と違うときだけ)。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                       final Iterable<MobEffectInstance> mobEffects,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final net.minecraft.world.phys.HitResult hitResult = splashHit;
        splashHit = null;
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは 1.20.4 の vanilla と同じ(投げた物との距離、当たった相手は 1.0)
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
                final MobEffect effect = effectInstance.getEffect();
                if (splashPvpBlocked(potion, entity, effect)) {
                    continue;
                }


                if (effect.isInstantenous()) {
                    effect.applyInstantenousEffect(potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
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

// EntityEvents.potionSplash @1.19.4..1.20.1
    /**
     * PotionSplashEvent。{@code ThrownPotion.applySplash} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code applySplash} を呼ばない)。
     * Paper の PvP の設定による効果の除外は {@link #splashPvpBlocked}(世界の pvpMode がサーバーの設定と違うときだけ)。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                       final Iterable<MobEffectInstance> mobEffects,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは 1.20.4 の vanilla と同じ(投げた物との距離、当たった相手は 1.0)
        for (LivingEntity entity : entities) {
            if (entity.isAffectedByPotions()) {
                final double dist = potion.distanceToSqr(entity);

                if (dist < 16.0) {
                    affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), entity == directHit ? 1.0 : 1.0 - Math.sqrt(dist) / 4.0);
                }
            }
        }

        final org.bukkit.event.entity.PotionSplashEvent event = CraftEventFactory.callPotionSplashEvent(potion, affected);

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
                final MobEffect effect = effectInstance.getEffect();
                if (splashPvpBlocked(potion, entity, effect)) {
                    continue;
                }


                if (effect.isInstantenous()) {
                    effect.applyInstantenousEffect(potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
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

// EntityEvents.potionSplash @1.17..1.19.3
    /**
     * PotionSplashEvent。{@code ThrownPotion.applySplash} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code applySplash} を呼ばない)。
     * Paper の PvP の設定による効果の除外は {@link #splashPvpBlocked}(世界の pvpMode がサーバーの設定と違うときだけ)。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                       final Iterable<MobEffectInstance> mobEffects,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは vanilla と同じ(投げた物との距離、当たった相手は 1.0)
        for (LivingEntity entity : entities) {
            if (entity.isAffectedByPotions()) {
                final double dist = potion.distanceToSqr(entity);

                if (dist < 16.0) {
                    affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), entity == directHit ? 1.0 : 1.0 - Math.sqrt(dist) / 4.0);
                }
            }
        }

        final org.bukkit.event.entity.PotionSplashEvent event = CraftEventFactory.callPotionSplashEvent(potion, affected);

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
                final MobEffect effect = effectInstance.getEffect();
                if (splashPvpBlocked(potion, entity, effect)) {
                    continue;
                }


                if (effect.isInstantenous()) {
                    effect.applyInstantenousEffect(potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
                } else {
                    final int duration = (int) (scale * effectInstance.getDuration() + 0.5);

                    if (duration > 20) {
                        entity.addEffect(new MobEffectInstance(
                                effect, duration, effectInstance.getAmplifier(), effectInstance.isAmbient(), effectInstance.isVisible()), effectSource);
                    }
                }
            }
        }

        return false;
    }

// EntityEvents.lingeringSplash @1.20.5..1.21.1
    /**
     * LingeringPotionSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.makeAreaOfEffectCloud} の、雲を世界に入れる行を囲む。
     * Paper と同じく、取り消されたとき・雲が消されたとき・効果が空になったとき(空を許していなければ)は入れない。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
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

// EntityEvents.splashPvpBlocked @1.20..1.20.4
    /**
     * スプラッシュポーションの効果を、投げたプレイヤーとは別のプレイヤーに与えないか。世界の pvpMode が false で
     * サーバーの pvp の設定(true)と違うときだけ、Paper と同じ 7 種(移動低下・採掘低下・負傷・盲目・空腹・弱体化・毒)を除く。
     * pvpMode がサーバーの設定と同じなら vanilla のまま(Paper はサーバーの設定が false のときも除く)。
     *
     */
    public static boolean splashPvpBlocked(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                           final LivingEntity target, final net.minecraft.world.effect.MobEffect effect) {
        final net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) potion.level();
        if (level.pvpMode || !level.getServer().isPvpAllowed()) {
            return false;
        }

        final Entity owner = potion.getOwner();
        if (!(owner instanceof net.minecraft.server.level.ServerPlayer)
                || !(target instanceof net.minecraft.server.level.ServerPlayer) || target == owner) {
            return false;
        }

        return effect == net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN || effect == net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN || effect == net.minecraft.world.effect.MobEffects.HARM
                || effect == net.minecraft.world.effect.MobEffects.BLINDNESS || effect == net.minecraft.world.effect.MobEffects.HUNGER || effect == net.minecraft.world.effect.MobEffects.WEAKNESS
                || effect == net.minecraft.world.effect.MobEffects.POISON;
    }

// EntityEvents.lingeringSplash @1.20.4
    /**
     * LingeringPotionSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.makeAreaOfEffectCloud} の、雲を世界に入れる行を囲む。
     * Paper と同じく、取り消されたとき・雲が消されたとき・効果が空になったとき(空を許していなければ)は入れない。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla のとおり雲を世界に入れてよいか
     */
    public static boolean lingeringSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        final net.minecraft.world.phys.HitResult hit = splashHit;
        splashHit = null;

        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        // Paper の「効果が空のまま作らない」は、効果が無かったときだけ見る。vanilla は効果があるときしか雲を作らないので見ない
        final org.bukkit.event.entity.LingeringPotionSplashEvent event = CraftEventFactory.callLingeringPotionSplashEvent(potion, hit, cloud);

        if (!(event.isCancelled() || cloud.isRemoved())) {
            return true;
        }

        cloud.discard(null);

        return false;
    }

// EntityEvents.witchReadyPotion @1.20.4..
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

// EntityEvents.phantomPreSpawn @1.21.3..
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

// EntityEvents.phantomAbort @1.21.3..
    /** 直前の {@link #phantomPreSpawn} が群れの残りもやめさせたか。 */
    private static boolean phantomAbort;

// EntityEvents.phantomAbort @1.21.3..
    /** 群れの残りもやめるか(shouldAbortSpawn)。 */
    public static boolean phantomAbort() {
        return phantomAbort;
    }

// EntityEvents.eggHatchListening @1.21.3..
    /** 卵が割れたときのイベント(PlayerEggThrowEvent か ThrownEggHatchEvent)に登録があるか。 */
    public static boolean eggHatchListening() {
        return listening(org.bukkit.event.player.PlayerEggThrowEvent.getHandlerList())
                || listening(com.destroystokyo.paper.event.entity.ThrownEggHatchEvent.getHandlerList());
    }

// EntityEvents.eggHit @26.1.1..
    /**
     * 卵が割れたとき、Paper と同じ手順で孵す({@link #eggHatchListening} のときだけ。vanilla の本体は飛ばす)。
     *
     * <p>孵るかを引き、数は孵らないときも引く。投げたのがプレイヤーなら PlayerEggThrowEvent、
     * 続けて ThrownEggHatchEvent を出し、受け取った種類と数で生む。生むときの理由は EGG。
     *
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

// EntityEvents.eggHit @1.21.11
    /**
     * 卵が割れたとき、Paper と同じ手順で孵す({@link #eggHatchListening} のときだけ。vanilla の本体は飛ばす)。
     *
     * <p>孵るかを引き、数は孵らないときも引く。投げたのがプレイヤーなら PlayerEggThrowEvent、
     * 続けて ThrownEggHatchEvent を出し、受け取った種類と数で生む。生むときの理由は EGG。
     *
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
                        .flatMap(eitherHolder -> eitherHolder.unwrap(egg.registryAccess()))
                        .ifPresent(chicken::setVariant);
            }

            if (!chick.fudgePositionAfterSizeChange(zero)) {
                break;
            }

            chick.spawnReason = org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.EGG;
            egg.level().addFreshEntity(chick);
        }
    }

// EntityEvents.eggHit @1.21.5..1.21.10
    /**
     * 卵が割れたとき、Paper と同じ手順で孵す({@link #eggHatchListening} のときだけ。vanilla の本体は飛ばす)。
     *
     * <p>孵るかを引き、数は孵らないときも引く。投げたのがプレイヤーなら PlayerEggThrowEvent、
     * 続けて ThrownEggHatchEvent を出し、受け取った種類と数で生む。生むときの理由は EGG。
     *
     */
    public static void eggHit(final net.minecraft.world.entity.projectile.ThrownEgg egg) {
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

            if (chick instanceof net.minecraft.world.entity.animal.Chicken chicken) {
                java.util.Optional.ofNullable(egg.getItem().get(net.minecraft.core.component.DataComponents.CHICKEN_VARIANT))
                        .flatMap(eitherHolder -> eitherHolder.unwrap(egg.registryAccess()))
                        .ifPresent(chicken::setVariant);
            }

            if (!chick.fudgePositionAfterSizeChange(zero)) {
                break;
            }

            chick.spawnReason = org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.EGG;
            egg.level().addFreshEntity(chick);
        }
    }

// EntityEvents.eggHit @1.21.3..1.21.4
    /**
     * 卵が割れたとき、Paper と同じ手順で孵す({@link #eggHatchListening} のときだけ。vanilla の本体は飛ばす)。
     *
     * <p>孵るかを引き、数は孵らないときも引く。投げたのがプレイヤーなら PlayerEggThrowEvent、
     * 続けて ThrownEggHatchEvent を出し、受け取った種類と数で生む。生むときの理由は EGG。
     *
     */
    public static void eggHit(final net.minecraft.world.entity.projectile.ThrownEgg egg) {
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

            chick.moveTo(egg.getX(), egg.getY(), egg.getZ(), egg.getYRot(), 0.0F);


            if (!chick.fudgePositionAfterSizeChange(zero)) {
                break;
            }

            chick.spawnReason = org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.EGG;
            egg.level().addFreshEntity(chick);
        }
    }

// EntityEvents.lingeringSplash @1.21.11..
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

// EntityEvents.lingeringSplash @1.21.6..1.21.10
    /**
     * LingeringPotionSplashEvent。残留ポーションの雲を置く直前。
     *
     * @return 雲を置いてよいか
     */
    public static boolean lingeringSplash(
            final net.minecraft.world.entity.projectile.ThrownLingeringPotion potion,
            final HitResult hit, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.LingeringPotionSplashEvent event =
                CraftEventFactory.callLingeringPotionSplashEvent(potion, hit, cloud);

        return !event.isCancelled() && !cloud.isRemoved();
    }

// EntityEvents.lingeringSplash @1.21.5
    /**
     * LingeringPotionSplashEvent。残留ポーションの雲を置く直前。
     *
     * @return 雲を置いてよいか
     */
    public static boolean lingeringSplash(
            final net.minecraft.world.entity.projectile.ThrownLingeringPotion potion,
            final net.minecraft.world.entity.AreaEffectCloud cloud) {
        // 1.21.5 の onHitAsPotion は割れた位置を受けないので、onHit の頭で控えた位置を使う({@link #splashHit})
        final HitResult hit = splashHit;
        splashHit = null;

        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.entity.LingeringPotionSplashEvent event =
                CraftEventFactory.callLingeringPotionSplashEvent(potion, hit, cloud);

        return !event.isCancelled() && !cloud.isRemoved();
    }

// EntityEvents.lingeringSplash @1.20.2
    /**
     * LingeringPotionSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.makeAreaOfEffectCloud} の、雲を世界に入れる行を囲む。
     * Paper と同じく、取り消されたとき・雲が消されたとき・効果が空になったとき(空を許していなければ)は入れない。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla のとおり雲を世界に入れてよいか
     */
    public static boolean lingeringSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        final net.minecraft.world.phys.HitResult hit = splashHit;
        splashHit = null;

        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        // Paper の「効果が空のまま作らない」は、効果が無かったときだけ見る。vanilla は効果があるときしか雲を作らないので見ない
        final org.bukkit.event.entity.LingeringPotionSplashEvent event = CraftEventFactory.callLingeringPotionSplashEvent(potion, hit, cloud);

        if (!(event.isCancelled() || cloud.isRemoved())) {
            return true;
        }

        cloud.discard();

        return false;
    }

// EntityEvents.mount @1.21.3..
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

// EntityEvents.dismount @26.3..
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

// EntityEvents.dismount @1.21.3..26.2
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

// EntityEvents.dismount @1.20.4..1.21.1
    /**
     * VehicleExitEvent と EntityDismountEvent。乗り物から外す直前。Paper と同じく乗り物が世界にいないとき
     * (世界の生成中)は出さず、プラグインが別の乗り物に乗せ替えたら(乗り物が変わったら)取り消しと同じに扱う。
     *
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

// EntityEvents.vehicleBlockCollision @1.21.3..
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

// EntityEvents.entityTeleportAgain @1.21.4..
    /** {@link #entityTeleport} が作り直した行き先で teleport を呼び直している個体。呼び直しでは出さない。 */
    private static Entity entityTeleportAgain;

// EntityEvents.entityTeleport @26.3..
    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外のテレポートの直前。Paper と同じく、ポータルから出るときだけ EntityPortalExitEvent も出し、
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

// EntityEvents.entityTeleport @1.21.9..26.2
    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外のテレポートの直前。Paper と同じく、ポータルから出るときだけ EntityPortalExitEvent も出し、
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
                        new org.bukkit.craftbukkit.block.CraftEndGateway(to.getWorld(), gateway));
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

// EntityEvents.entityTeleport @1.21.5..1.21.8
    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外のテレポートの直前。Paper と同じく、ポータルから出るときだけ EntityPortalExitEvent も出し、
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
                transition.newLevel().getWorld(), absolute.yRot(), absolute.xRot());
        boolean changed = false;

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

// EntityEvents.entityTeleport @1.21.4
    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外のテレポートの直前。Paper と同じく、ポータルから出るときだけ EntityPortalExitEvent も出し、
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
                transition.newLevel().getWorld(), absolute.yRot(), absolute.xRot());
        boolean changed = false;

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
                    velocity = org.bukkit.craftbukkit.util.CraftVector.toNMS(event.getBefore());
                } else {
                    to = event.getTo().clone();
                    velocity = org.bukkit.craftbukkit.util.CraftVector.toNMS(event.getAfter());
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
                org.bukkit.craftbukkit.util.CraftLocation.toVec3D(to), velocity, to.getYaw(), to.getPitch(),
                transition.missingRespawnBlock(), transition.asPassenger(), java.util.Set.of(),
                transition.postTeleportTransition());

        return entityTeleportResult;
    }

// EntityEvents.entityTeleport @1.21.3
    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外のテレポートの直前。Paper と同じく、ポータルから出るときだけ EntityPortalExitEvent も出し、
     * その取り消しはテレポートを止めずに位置と速度を元へ戻す(Paper の古い癖)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/world/entity/Entity.java.patch
     *   (teleport(TeleportTransition))
     *
     * <p>呼ぶ側は返したものを引数に入れ直す(呼び直すと Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     * @return 行き先。取り消されたら null。変わらなければ渡されたもの
     */
    public static net.minecraft.world.level.portal.TeleportTransition entityTeleport(
            final Entity entity, final net.minecraft.world.level.portal.TeleportTransition transition) {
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
                transition.newLevel().getWorld(), absolute.yRot(), absolute.xRot());
        boolean changed = false;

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
                    velocity = org.bukkit.craftbukkit.util.CraftVector.toNMS(event.getBefore());
                } else {
                    to = event.getTo().clone();
                    velocity = org.bukkit.craftbukkit.util.CraftVector.toNMS(event.getAfter());
                }

                changed = true;
            }
        }

        if (entity.isRemoved()) {
            return null;
        }

        if (!changed) {
            return transition;
        }

        return new net.minecraft.world.level.portal.TeleportTransition(
                ((org.bukkit.craftbukkit.CraftWorld) to.getWorld()).getHandle(),
                org.bukkit.craftbukkit.util.CraftLocation.toVec3D(to), velocity, to.getYaw(), to.getPitch(),
                transition.missingRespawnBlock(), transition.asPassenger(), java.util.Set.of(),
                transition.postTeleportTransition());
    }

// EntityEvents.entityTeleport @1.21.1
    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外が次元を移る直前。Paper 1.21.1 と同じく、ポータルから出るときだけ EntityPortalExitEvent も出して
     * 行き先を作り直す。ポータルの外(コマンドなど)では EntityTeleportEvent で変えた行き先は使われない(Paper 1.21.1 も同じ)。
     * 行き先の上下の向きは Paper と同じく今の向き(changeDimension は上下の向きを今のまま使う)。
     *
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

// EntityEvents.entityTeleport @1.21
    /**
     * EntityTeleportEvent(end gateway なら EntityTeleportEndGatewayEvent)と EntityPortalExitEvent。
     * プレイヤー以外が次元を移る直前。Paper 1.21 と同じく、ポータルの外(コマンドなど)でも EntityPortalExitEvent を出して
     * 行き先を作り直す(ポータルから出るときだけにしたのは Paper 1.21.1 から)。
     * 行き先の上下の向きは Paper と同じく今の向き(changeDimension は上下の向きを今のまま使う)。
     *
     *
     * <p>呼ぶ側は返したものを引数に入れ直す(呼び直すと Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     * @return 行き先。取り消されたら null。変わらなければ渡されたもの
     */
    public static net.minecraft.world.level.portal.DimensionTransition entityTeleport(
            final Entity entity, final net.minecraft.world.level.portal.DimensionTransition transition) {
        final boolean teleportListened = listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList());
        final boolean exitListened = listening(org.bukkit.event.entity.EntityPortalExitEvent.getHandlerList());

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

        final net.minecraft.world.level.portal.DimensionTransition result = new net.minecraft.world.level.portal.DimensionTransition(
                ((org.bukkit.craftbukkit.CraftWorld) to.getWorld()).getHandle(),
                org.bukkit.craftbukkit.util.CraftLocation.toVec3D(to), velocity, to.getYaw(), to.getPitch(),
                transition.missingRespawnBlock(), transition.postDimensionTransition());

        if (entity.isRemoved()) {
            return null;
        }

        if (result.equals(transition)) {
            return transition;
        }

        return result;
    }

// EntityEvents.entityTeleportRedirected @1.21.4..
    /** {@link #entityTeleport} が渡されたものと違う値を返したときに呼ぶ。取り消しなら null、変わったなら呼び直した結果。 */
    public static Entity entityTeleportRedirected(final Entity entity) {
        final net.minecraft.world.level.portal.TeleportTransition changed = entityTeleportResult;
        entityTeleportResult = null;

        return changed == null ? null : entity.teleport(changed);
    }

// EntityEvents.entityTeleportResult @1.21.4..
    /** {@link #entityTeleport} が決めた行き先(取り消しは null)。 */
    private static net.minecraft.world.level.portal.TeleportTransition entityTeleportResult;

// EntityEvents.addToWorld @1.21.3..
    /** EntityAddToWorldEvent。エンティティが世界の追跡に入った直後(valid を立てたあと)。 */
    public static void addToWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityAddToWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityAddToWorldEvent(entity.getBukkitEntity(), level.getWorld())
                .callEvent();
    }

// EntityEvents.removeFromWorld @1.21.3..
    /** EntityRemoveFromWorldEvent。エンティティが世界の追跡から出た直後。 */
    public static void removeFromWorld(final Entity entity, final ServerLevel level) {
        if (!listening(com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent.getHandlerList())) {
            return;
        }

        new com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent(entity.getBukkitEntity(), level.getWorld())
                .callEvent();
    }

// EntityEvents.entitiesLoaded @1.21.3..
    /**
     * EntitiesLoadEvent。チャンクのエンティティを読み込んで並べた直後。Paper と同じく、そのチャンクに
     * 今いるエンティティ(読み込んだもののうち消えていないもの)を渡す。
     *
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

// EntityEvents.entitiesUnloading @1.21.3..
    /** チャンクの読み捨てで、エンティティを書き出している最中か(自動保存では EntitiesUnloadEvent を出さない)。 */
    private static boolean entitiesUnloading;

// EntityEvents.entitiesUnloading @1.21.3..
    /** 読み捨ての書き出しの前後で印を立てる。 */
    public static void entitiesUnloading(final boolean unloading) {
        entitiesUnloading = unloading;
    }

// EntityEvents.entitiesUnload @26.1.1..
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

// EntityEvents.entitiesUnload @1.21.3..1.21.11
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
                new net.minecraft.world.level.ChunkPos(chunkPos), entities);
    }

// EntityEvents.raidFinish @1.21.5..
    /**
     * RaidFinishEvent。襲撃が勝ちか負けで終わったとき。勝った人は村の英雄のうち、観戦でないプレイヤー。
     *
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

// EntityEvents.raidFinish @1.21.3..1.21.4
    /**
     * RaidFinishEvent。襲撃が勝ちか負けで終わったとき。勝った人は村の英雄のうち、観戦でないプレイヤー。
     *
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

        CraftEventFactory.callRaidFinishEvent(raid, winners);
    }

// EntityEvents.raidSpawnWave @1.21.5..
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

// EntityEvents.raidSpawnWave @1.21.4
    /** RaidSpawnWaveEvent。襲撃の波を湧かせ終えた直後。 */
    public static void raidSpawnWave(final ServerLevel level, final net.minecraft.world.entity.raid.Raid raid,
                                     final net.minecraft.world.entity.raid.Raider leader,
                                     final Set<net.minecraft.world.entity.raid.Raider> raiders) {
        if (leader == null || raiders == null
                || !listening(org.bukkit.event.raid.RaidSpawnWaveEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callRaidSpawnWaveEvent(raid, leader, raiders);
    }

// EntityEvents.raidSpawnWave @1.21.3
    /** RaidSpawnWaveEvent。襲撃の波を湧かせ終えた直後。 */
    public static void raidSpawnWave(final ServerLevel level, final net.minecraft.world.entity.raid.Raid raid,
                                     final net.minecraft.world.entity.raid.Raider leader,
                                     final Set<net.minecraft.world.entity.raid.Raider> raiders) {
        if (leader == null || raiders == null
                || !listening(org.bukkit.event.raid.RaidSpawnWaveEvent.getHandlerList())) {
            return;
        }

        CraftEventFactory.callRaidSpawnWaveEvent(raid, leader, new java.util.ArrayList<>(raiders));
    }

// EntityEvents.zapBy @1.21.3..
    /** EntityZapEvent に載せる雷(thunderHit が convertTo を呼ぶ前に置く)。 */
    private static LightningBolt zapBy;

// EntityEvents.conversionCancelled @1.21.3..
    /** 変換の仕上げの中で取り消された、変換後の個体(Mob.convertTo が見て null を返す)。 */
    private static Entity conversionCancelled;

// EntityEvents.zapBy @1.21.3..
    /** 村人を打った雷を置く。 */
    public static void zapBy(final LightningBolt lightning) {
        zapBy = lightning;
    }

// EntityEvents.zap @1.21.3..
    /**
     * EntityZapEvent。雷に打たれた村人が魔女に変わるとき(魔女を作った直後、仕上げる前)。
     *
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

// EntityEvents.conversionCancelled @1.21.3..
    /** 変換の仕上げの中で取り消されたか(読んだら消す)。 */
    public static boolean conversionCancelled(final Entity converted) {
        if (conversionCancelled != converted) {
            return false;
        }

        conversionCancelled = null;

        return true;
    }

// EntityEvents.wardenAngerAgain @26.1.1..
    /** {@link #wardenAngerAgain} で increaseAngerAt を呼び直している最中か。 */
    private static boolean wardenAngerAgain;

// EntityEvents.wardenAnger @26.1.1..
    /**
     * WardenAngerChangeEvent。ウォーデンの怒りを足す直前。
     *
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

// EntityEvents.wardenAngerRedirected @26.1.1..
    /** {@link #wardenAnger} が渡された量と違う値を返したときに呼ぶ。取り消しなら何もしない。 */
    public static void wardenAngerRedirected(final net.minecraft.world.entity.monster.warden.Warden warden,
                                             final Entity entity, final boolean playSound) {
        if (wardenAmount != Integer.MIN_VALUE) {
            wardenAngerAgain(warden, entity, wardenAmount, playSound);
        }
    }

// EntityEvents.wardenAmount @26.1.1..
    /** {@link #wardenAnger} が決めた量(取り消しは Integer.MIN_VALUE)。 */
    private static int wardenAmount;

// EntityEvents.wardenAngerAgain @26.1.1..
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

// EntityEvents.pathfindTarget @1.21.3..
    /** EntityPathfindEvent に載せる追う相手(createPath(Entity, int) の頭で置く)。 */
    private static Entity pathfindTarget;

// EntityEvents.pathfindAgain @1.21.3..
    /** 呼び直した createPath では出さない。 */
    private static boolean pathfindAgain;

// EntityEvents.pathfindTarget @1.21.3..
    /** 追う相手を置く。 */
    public static void pathfindTarget(final Entity target) {
        pathfindTarget = target;
    }

// EntityEvents.pathfind @1.21.3..
    /**
     * EntityPathfindEvent。道を引く直前。行き先ごとに出し、取り消された行き先を外す。
     *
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

// EntityEvents.pathfindLeft @1.21.3..
    /** {@link #pathfind} が行き先を外したあと、残りがあるか。 */
    public static boolean pathfindLeft() {
        return pathfindChanged != null && !pathfindChanged.isEmpty();
    }

// EntityEvents.pathfindTargets @1.21.3..
    /** {@link #pathfind} が残した行き先(読んだら消す)。 */
    public static Set<net.minecraft.core.BlockPos> pathfindTargets() {
        final Set<net.minecraft.core.BlockPos> left = pathfindChanged;
        pathfindChanged = null;
        return left;
    }

// EntityEvents.pathfindChanged @1.21.3..
    /** {@link #pathfind} が外したあとの行き先。 */
    private static Set<net.minecraft.core.BlockPos> pathfindChanged;

// EntityEvents.potentSulfurLaunch @26.3..
    /**
     * EntityPotentSulfurLaunchEvent。硫黄の間欠泉がエンティティを打ち上げる直前(知らせるだけ)。
     *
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
// @..1.16.4

// @1.16.1..1.16.4
    // 水のポーションは、Paper が何も出さない(水の PotionSplashEvent は 1.16.5 から)
// @..1.15.2
    // 水のポーションは、1.15.2 の Paper が何も出さない(水の PotionSplashEvent は 1.16.5 から)
// @end

// EntityEvents.potionSplash @..1.16.5
    /**
     * PotionSplashEvent。{@code ThrownPotion.applySplash} の効果を与えるコードブロックを囲む。登録があれば
     * vanilla と同じ計算で強さを集めて発火し、イベントの相手と強さで効果を与える。
     *
     * <p>未対応: 効果の無いポーション(Paper は出す。vanilla は {@code applySplash} を呼ばない)。
     * Paper の PvP の設定による効果の除外は {@link #splashPvpBlocked}(世界の pvpMode がサーバーの設定と違うときだけ)。
     *
     *
     * @return vanilla のコードブロックへ進んでよいか(登録があれば常に false)
     */
    public static boolean potionSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                       final Iterable<MobEffectInstance> mobEffects,
                                       final List<LivingEntity> entities, final Entity directHit, final Entity effectSource) {
        final Map<org.bukkit.entity.LivingEntity, Double> affected = new HashMap<>();

        // 強さは 1.16.5 の vanilla と同じ(投げた物との距離、当たった相手は 1.0)
        for (LivingEntity entity : entities) {
            if (entity.isAffectedByPotions()) {
                final double dist = potion.distanceToSqr(entity);

                if (dist < 16.0) {
                    affected.put((org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), entity == directHit ? 1.0 : 1.0 - Math.sqrt(dist) / 4.0);
                }
            }
        }

        final org.bukkit.event.entity.PotionSplashEvent event = CraftEventFactory.callPotionSplashEvent(potion, affected);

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
                final MobEffect effect = effectInstance.getEffect();
                if (splashPvpBlocked(potion, entity, effect)) {
                    continue;
                }


                if (effect.isInstantenous()) {
                    effect.applyInstantenousEffect(potion, potion.getOwner(), entity, effectInstance.getAmplifier(), scale);
                } else {
                    final int duration = (int) (scale * effectInstance.getDuration() + 0.5);

                    if (duration > 20) {
                        // 1.16.5 の addEffect は効果の元を受けない
                        entity.addEffect(new MobEffectInstance(
                                effect, duration, effectInstance.getAmplifier(), effectInstance.isAmbient(), effectInstance.isVisible()));
                    }
                }
            }
        }

        return false;
    }

// EntityEvents.splashPvpBlocked @..1.19.4
    /**
     * スプラッシュポーションの効果を、投げたプレイヤーとは別のプレイヤーに与えないか。世界の pvpMode が false で
     * サーバーの pvp の設定(true)と違うときだけ、Paper と同じ 7 種(移動低下・採掘低下・負傷・盲目・空腹・弱体化・毒)を除く。
     * pvpMode がサーバーの設定と同じなら vanilla のまま(Paper はサーバーの設定が false のときも除く)。
     *
     */
    public static boolean splashPvpBlocked(final net.minecraft.world.entity.projectile.ThrownPotion potion,
                                           final LivingEntity target, final net.minecraft.world.effect.MobEffect effect) {
        final net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) potion.level;
        if (level.pvpMode || !level.getServer().isPvpAllowed()) {
            return false;
        }

        final Entity owner = potion.getOwner();
        if (!(owner instanceof net.minecraft.server.level.ServerPlayer)
                || !(target instanceof net.minecraft.server.level.ServerPlayer) || target == owner) {
            return false;
        }

        return effect == net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN || effect == net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN || effect == net.minecraft.world.effect.MobEffects.HARM
                || effect == net.minecraft.world.effect.MobEffects.BLINDNESS || effect == net.minecraft.world.effect.MobEffects.HUNGER || effect == net.minecraft.world.effect.MobEffects.WEAKNESS
                || effect == net.minecraft.world.effect.MobEffects.POISON;
    }

// EntityEvents.lingeringSplash @1.17..1.20.1
    /**
     * LingeringPotionSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.makeAreaOfEffectCloud} の、雲を世界に入れる行を囲む。
     * Paper と同じく、取り消されたとき・雲が消されたとき・効果が空になったとき(空を許していなければ)は入れない。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla のとおり雲を世界に入れてよいか
     */
    public static boolean lingeringSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        // Paper の「効果が空のまま作らない」は、効果が無かったときだけ見る。vanilla は効果があるときしか雲を作らないので見ない
        final org.bukkit.event.entity.LingeringPotionSplashEvent event = CraftEventFactory.callLingeringPotionSplashEvent(potion, cloud);

        if (!(event.isCancelled() || cloud.isRemoved())) {
            return true;
        }

        cloud.discard();

        return false;
    }

// EntityEvents.lingeringSplash @..1.16.5
    /**
     * LingeringPotionSplashEvent。{@code net.minecraft.world.entity.projectile.ThrownPotion.makeAreaOfEffectCloud} の、雲を世界に入れる行を囲む。
     * Paper と同じく、取り消されたとき・雲が消されたとき・効果が空になったとき(空を許していなければ)は入れない。
     *
     * <p>効かないもの: 取り消したときの飛沫の粒子の抑制(Paper は出さない。vanilla は出す)。
     *
     *
     * @return vanilla のとおり雲を世界に入れてよいか
     */
    public static boolean lingeringSplash(final net.minecraft.world.entity.projectile.ThrownPotion potion, final net.minecraft.world.entity.AreaEffectCloud cloud) {
        if (!listening(org.bukkit.event.entity.LingeringPotionSplashEvent.getHandlerList())) {
            return true;
        }

        // Paper の「効果が空のまま作らない」は、効果が無かったときだけ見る。vanilla は効果があるときしか雲を作らないので見ない
        final org.bukkit.event.entity.LingeringPotionSplashEvent event = CraftEventFactory.callLingeringPotionSplashEvent(potion, cloud);

        if (!(event.isCancelled() || cloud.removed)) {
            return true;
        }

        cloud.remove();

        return false;
    }

// EntityEvents.witchReadyPotion @..1.20.2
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

        // Paper 1.20.2 は WitchReadyPotionEvent.process で出す(取り消されたら null → 空)
        return CraftItemStack.asNMSCopy(com.destroystokyo.paper.event.entity.WitchReadyPotionEvent.process(
                (org.bukkit.entity.Witch) witch.getBukkitEntity(), CraftItemStack.asCraftMirror(potion)));
    }

// EntityEvents.dismount @..1.20.2
    /**
     * VehicleExitEvent と EntityDismountEvent。乗り物から外す直前。Paper と同じく乗り物が世界にいないとき
     * (世界の生成中)は出さず、プラグインが別の乗り物に乗せ替えたら(乗り物が変わったら)取り消しと同じに扱う。
     *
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

        if (!listening(org.spigotmc.event.entity.EntityDismountEvent.getHandlerList())) {
            return true;
        }

        return new org.spigotmc.event.entity.EntityDismountEvent(passenger.getBukkitEntity(), vehicle.getBukkitEntity(),
                true).callEvent();
    }

// EntityEvents.projectileHitting @1.16.5..1.20.4
    /** {@link #projectileHit} で preOnHit へ渡している最中の投射物。 */
    private static Entity projectileHitting;

// EntityEvents.projectileHitting @1.20.5..
    /** {@link #projectileHit} で preHitTargetOrDeflectSelf へ渡している最中の投射物(中から呼び直された命中では渡さない)。 */
    private static Entity projectileHitting;

// EntityEvents.projectileHitListening @1.16.5..1.20.4
    /** 命中を preOnHit へ渡すか(ProjectileHitEvent に登録があり、渡している最中でない)。 */
    public static boolean projectileHitListening(final net.minecraft.world.entity.projectile.Projectile projectile) {
        return projectileHitting != projectile && listening(org.bukkit.event.entity.ProjectileHitEvent.getHandlerList());
    }

// EntityEvents.projectileHitListening @1.20.5..
    /** 命中を preHitTargetOrDeflectSelf へ渡すか(ProjectileHitEvent に登録があり、呼び直しの中でない)。 */
    public static boolean projectileHitListening(final net.minecraft.world.entity.projectile.Projectile projectile) {
        return projectileHitting != projectile && listening(org.bukkit.event.entity.ProjectileHitEvent.getHandlerList());
    }

// EntityEvents.projectileHit @1.21.3..
    /**
     * ProjectileHitEvent。投射物が何かに当たる直前。Paper の preHitTargetOrDeflectSelf(shim が写した本体)を呼ぶ。
     * 本体は発火して hitCancelled を置き、エンティティへの命中が取り消されなければ hitTargetOrDeflectSelf を呼び直す。
     *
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

// EntityEvents.projectileHit @1.20.5..1.21.1
    /**
     * ProjectileHitEvent。投射物が何かに当たる直前。Paper の preHitTargetOrDeflectSelf(shim が写した本体)を呼ぶ。
     * 本体は発火して hitCancelled を置き、エンティティへの命中が取り消されなければ hitTargetOrDeflectSelf を呼び直す。
     *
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

// EntityEvents.projectileHit @1.19.3..1.20.4
    /**
     * ProjectileHitEvent。投射物が何かに当たる直前。Paper の preOnHit(shim が写した本体)を呼ぶ。
     * 本体は発火して hitCancelled を置き、エンティティへの命中が取り消されなければ onHit を呼ぶ。
     *
     */
    public static void projectileHit(final net.minecraft.world.entity.projectile.Projectile projectile,
                                     final net.minecraft.world.phys.HitResult hitResult) {
        projectileHitting = projectile;

        try {
            projectile.preOnHit(hitResult);
        } finally {
            projectileHitting = null;
        }
    }

// EntityEvents.projectileHit @1.16.5..1.19.2
    /**
     * ProjectileHitEvent。投射物が何かに当たる直前。Paper の preOnHit(shim が写した本体)を呼ぶ。
     * 本体は発火して hitCancelled を置き、エンティティへの命中が取り消されなければ onHit を呼ぶ。
     *
     */
    public static void projectileHit(final net.minecraft.world.entity.projectile.Projectile projectile,
                                     final net.minecraft.world.phys.HitResult hitResult) {
        projectileHitting = projectile;

        try {
            projectile.shifuPreOnHit(hitResult);
        } finally {
            projectileHitting = null;
        }
    }

// EntityEvents.projectileHit @1.16.1..1.16.4
    /**
     * ProjectileHitEvent。投射物が何かに当たったとき({@code Projectile.onHit} の頭)。1.16.4 の Paper と同じく取り消せない。
     *
     */
    public static void projectileHit(final net.minecraft.world.entity.projectile.Projectile projectile,
                                     final net.minecraft.world.phys.HitResult hitResult) {
        if (listening(org.bukkit.event.entity.ProjectileHitEvent.getHandlerList())) {
            CraftEventFactory.callProjectileHitEvent(projectile, hitResult);
        }
    }

// EntityEvents.projectileHit @..1.15.2
    /**
     * ProjectileHitEvent。投射物が何かに当たったとき。1.15.2 の Paper と同じく取り消せない。
     * 1.15.2 の Projectile は interface なので、投射物の種類ごとの rule から呼ぶ。
     *
     */
    public static void projectileHit(final net.minecraft.world.entity.Entity projectile,
                                     final net.minecraft.world.phys.HitResult hitResult) {
        if (listening(org.bukkit.event.entity.ProjectileHitEvent.getHandlerList())) {
            CraftEventFactory.callProjectileHitEvent(projectile, hitResult);
        }
    }

// EntityEvents.projectileHitCancelled @1.16.5..
    /** ブロックへの命中が取り消されたか(取り消されたら onHitBlock でブロックの onProjectileHit を呼ばない)。 */
    public static boolean projectileHitCancelled(final net.minecraft.world.entity.projectile.Projectile projectile) {
        return listening(org.bukkit.event.entity.ProjectileHitEvent.getHandlerList()) && projectile.shifuHitCancelled();
    }

// EntityEvents.projectileCollideCancelled @1.16.5..1.19.2
    /**
     * ProjectileCollideEvent。投射物がエンティティに当たる直前(Paper。矢・火の玉・投げた物の tick)。
     * Paper は撃った側から見えないプレイヤーには出さずに取り消すが、見えないプレイヤーに当てないのは Paper の動作の変更なので、
     * Shifu は出す。
     *
     *
     * @return 取り消されたか(取り消されたら当てない)
     */
    public static boolean projectileCollideCancelled(final Entity projectile, final net.minecraft.world.phys.EntityHitResult hit) {
        if (!listening(com.destroystokyo.paper.event.entity.ProjectileCollideEvent.getHandlerList())) {
            return false;
        }

        return !new com.destroystokyo.paper.event.entity.ProjectileCollideEvent(
                (org.bukkit.entity.Projectile) projectile.getBukkitEntity(), hit.getEntity().getBukkitEntity()).callEvent();
    }

// EntityEvents.projectileCollideCancelled @..1.15.2
    /**
     * ProjectileCollideEvent。投射物がエンティティに当たる直前(Paper。矢・火の玉・投げた物・釣り針)。
     * エンティティへの当たりでなければ出さない。Paper は撃った側から見えないプレイヤーには出さずに取り消すが、
     * 見えないプレイヤーに当てないのは Paper の動作の変更なので、Shifu は出す。
     *
     *
     * @return 取り消されたか(取り消されたら当てない)
     */
    public static boolean projectileCollideCancelled(final Entity projectile, final net.minecraft.world.phys.HitResult hit) {
        if (!(hit instanceof net.minecraft.world.phys.EntityHitResult)
                || !listening(com.destroystokyo.paper.event.entity.ProjectileCollideEvent.getHandlerList())) {
            return false;
        }

        return !new com.destroystokyo.paper.event.entity.ProjectileCollideEvent(
                (org.bukkit.entity.Projectile) projectile.getBukkitEntity(),
                ((net.minecraft.world.phys.EntityHitResult) hit).getEntity().getBukkitEntity()).callEvent();
    }

// EntityEvents.projectileCollideCancelled @1.16.1..1.16.4
    /**
     * ProjectileCollideEvent。投射物がエンティティに当たる直前(Paper。矢・火の玉・投げた物の tick)。
     * エンティティへの当たりでなければ出さない。Paper は撃った側から見えないプレイヤーには出さずに取り消すが、
     * 見えないプレイヤーに当てないのは Paper の動作の変更なので、Shifu は出す。
     *
     *
     * @return 取り消されたか(取り消されたら当てない)
     */
    public static boolean projectileCollideCancelled(final Entity projectile, final net.minecraft.world.phys.HitResult hit) {
        if (!(hit instanceof net.minecraft.world.phys.EntityHitResult)
                || !listening(com.destroystokyo.paper.event.entity.ProjectileCollideEvent.getHandlerList())) {
            return false;
        }

        return !new com.destroystokyo.paper.event.entity.ProjectileCollideEvent(
                (org.bukkit.entity.Projectile) projectile.getBukkitEntity(),
                ((net.minecraft.world.phys.EntityHitResult) hit).getEntity().getBukkitEntity()).callEvent();
    }
// @..1.21.1

// @1.21..1.21.1
    // ------------------------------------------------------------ リードを外す(EntityUnleashEvent)
// @end

// EntityEvents.dropLeash @1.21
    /**
     * EntityUnleashEvent(遠すぎる・乗り物に乗った)。座っている飼われた動物の距離では Paper 1.21 も出さない。vanilla の {@code dropLeash(true, true)} を囲む。
     * リードを落とさない指定なら、ここで {@code dropLeash(true, false)} する。
     *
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

// EntityEvents.dropLeash @1.21.1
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

// EntityEvents.unleashGone @1.21..1.21.1
    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Leashable.tickLeash} の
     * {@code dropLeash(entity, true, true)} を囲む。本人が死んだときの理由は Paper と同じ PLAYER_UNLEASH。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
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

// EntityEvents.unleashDimension @1.21..1.21.1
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

// EntityEvents.pickupArrow @1.21..1.21.1
    /**
     * PlayerPickupArrowEvent。{@code AbstractArrow.playerTouch} の {@code tryPickup} の前。
     * Paper と同じく、拾える設定で、物があって、持てる余地があるときだけ出す。
     *
     * <p>効かないもの: 拾う物の差し替え(vanilla の tryPickup は自分で {@code getPickupItem} を見る)。
     *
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
// @..1.20.6
    // ------------------------------------------------------------ リードを外す(EntityUnleashEvent。1.20.6 は Mob が持つ)
// @end

// EntityEvents.unleashDrop @1.16.5..1.20.6
    /** {@link #unleashCancelled} が決めた、リードを落とすか。{@link #unleashWithoutItem} が読む。 */
    private static boolean unleashDrop = true;

// EntityEvents.unleashCancelled @1.16.5..1.20.6
    /**
     * EntityUnleashEvent(遠すぎる・乗り物に乗った)。vanilla の {@code dropLeash(true, true)} の前。
     *
     *
     * @return 取り消されたか(呼ぶ側は外さずに抜ける)
     */
    public static boolean unleashCancelled(final Mob mob, final org.bukkit.event.entity.EntityUnleashEvent.UnleashReason reason) {
        unleashDrop = true;

        if (!listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            return false;
        }

        final org.bukkit.event.entity.EntityUnleashEvent event =
                new org.bukkit.event.entity.EntityUnleashEvent(mob.getBukkitEntity(), reason, true);

        if (!event.callEvent()) {
            return true;
        }

        unleashDrop = event.isDropLeash();

        return false;
    }

// EntityEvents.unleashCancelled @..1.15.2
    /**
     * EntityUnleashEvent(遠すぎる・保存から読んだリードの相手が無い)。vanilla の {@code dropLeash} の前。
     * 1.15.2 の Paper のイベントは取り消せず、落とすかも変えられない(出してから vanilla と同じに外す)。
     *
     *
     * @return 取り消されたか(1.15.2 では常に false)
     */
    public static boolean unleashCancelled(final Mob mob, final org.bukkit.event.entity.EntityUnleashEvent.UnleashReason reason) {
        if (listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            new org.bukkit.event.entity.EntityUnleashEvent(mob.getBukkitEntity(), reason).callEvent();
        }

        return false;
    }

// EntityEvents.unleashCancelled @1.16.1..1.16.4
    /**
     * EntityUnleashEvent(遠すぎる・乗り物に乗った)。vanilla の {@code dropLeash(true, true)} の前。
     * 1.16.4 の Paper のイベントは取り消せず、落とすかも変えられない(出してから vanilla と同じに外す)。
     *
     *
     * @return 取り消されたか(1.16.4 では常に false)
     */
    public static boolean unleashCancelled(final Mob mob, final org.bukkit.event.entity.EntityUnleashEvent.UnleashReason reason) {
        if (listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            new org.bukkit.event.entity.EntityUnleashEvent(mob.getBukkitEntity(), reason).callEvent();
        }

        return false;
    }

// EntityEvents.unleashWithoutItem @1.16.5..1.20.6
    /** {@link #unleashCancelled} のあと。リードを落とさない指定なら、ここで外す(続く vanilla の dropLeash は何もしない)。 */
    public static void unleashWithoutItem(final Mob mob) {
        if (!unleashDrop) {
            unleashDrop = true;
            mob.dropLeash(true, false);
        }
    }

// EntityEvents.unleashWithoutItem @..1.16.4
    /** {@link #unleashCancelled} のあと。落とすかを変えられないので何もしない。 */
    public static void unleashWithoutItem(final Mob mob) {
    }

// EntityEvents.unleashGone @1.16.5..1.20.6
    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Mob.tickLeash} の {@code dropLeash(true, true)} の前。
     * 本人が死んだときの理由は Paper と同じ PLAYER_UNLEASH。落とさない指定なら、ここで外す。
     *
     * <p>効かないもの: Paper の {@code pluginRemoved}(プラグインが持ち主を消したときはリードを落とさない)。
     *
     */
    public static void unleashGone(final Mob mob) {
        if (!listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.event.entity.EntityUnleashEvent event = new org.bukkit.event.entity.EntityUnleashEvent(mob.getBukkitEntity(),
                mob.isAlive()
                        ? org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.HOLDER_GONE
                        : org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.PLAYER_UNLEASH,
                true);
        event.callEvent();

        if (!event.isDropLeash()) {
            mob.dropLeash(true, false);
        }
    }

// EntityEvents.unleashGone @..1.16.4
    /**
     * EntityUnleashEvent(持ち主か本人が世界から消えた)。{@code Mob.tickLeash} の {@code dropLeash(true, true)} の前。
     * 本人が死んだときの理由は Paper と同じ PLAYER_UNLEASH。
     *
     */
    public static void unleashGone(final Mob mob) {
        if (listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            new org.bukkit.event.entity.EntityUnleashEvent(mob.getBukkitEntity(), mob.isAlive()
                    ? org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.HOLDER_GONE
                    : org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.PLAYER_UNLEASH).callEvent();
        }
    }

// EntityEvents.unleashDimension @1.16.5..1.20.6
    /**
     * EntityUnleashEvent(次元を移った)。{@code Mob.removeAfterChangingDimensions} の {@code dropLeash(true, false)} の前。
     * 既定はリードを落とさない。落とす指定なら、ここで落として外す。Paper 1.20.6 と同じく、つながれていなくても出す。
     *
     */
    public static void unleashDimension(final Mob mob) {
        if (!listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            return;
        }

        final org.bukkit.event.entity.EntityUnleashEvent event = new org.bukkit.event.entity.EntityUnleashEvent(mob.getBukkitEntity(),
                org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.UNKNOWN, false);
        event.callEvent();

        if (event.isDropLeash()) {
            mob.dropLeash(true, true);
        }
    }

// EntityEvents.unleashDimension @1.16.1..1.16.4
    /**
     * EntityUnleashEvent(次元を移った)。{@code Mob.removeAfterChangingDimensions} の {@code dropLeash(true, false)} の前。
     * Paper 1.16.4 と同じく、つながれていなくても出す。
     *
     */
    public static void unleashDimension(final Mob mob) {
        if (listening(org.bukkit.event.entity.EntityUnleashEvent.getHandlerList())) {
            new org.bukkit.event.entity.EntityUnleashEvent(mob.getBukkitEntity(),
                    org.bukkit.event.entity.EntityUnleashEvent.UnleashReason.UNKNOWN).callEvent();
        }
    }
// @..1.15.2

    // EntityUnleashEvent(次元を移った)は、1.15.2 の vanilla が次元を移ってもリードを落とさないので出さない
// @end

// EntityEvents.dropItem @..1.21.1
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

// EntityEvents.followLeader @1.20..1.21.1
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

// EntityEvents.followTarget @1.20..1.21.1
    private static net.minecraft.world.entity.AgeableMob followTarget;

// EntityEvents.followLeaderTarget @1.20..1.21.1
    /** {@link #followLeader} が 1 を返したときの相手。AgeableMob でない相手に変えられたら元の相手。 */
    public static net.minecraft.world.entity.AgeableMob followLeaderTarget(final net.minecraft.world.entity.AgeableMob adult) {
        final net.minecraft.world.entity.AgeableMob target = followTarget;
        followTarget = null;

        return target != null ? target : adult;
    }

// EntityEvents.lightningCombust @1.21..1.21.1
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

// EntityEvents.lightningCombust @1.20.5..1.20.6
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
                bolt.getBukkitEntity(), entity.getBukkitEntity(), 8);

        if (!event.callEvent()) {
            entity.setRemainingFireTicks(entity.getRemainingFireTicks() - 1);

            return false;
        }

        return ignite(entity, event.getDuration(), 8.0F);
    }

// EntityEvents.playerLeash @1.21..1.21.1
    /**
     * PlayerLeashEntityEvent(フェンスに繋ぐ・フェンスから自分へ)。{@code LeashFenceKnotEntity.interact} の
     * {@code setLeashedTo} を囲む。
     */
    public static boolean playerLeash(final net.minecraft.world.entity.Leashable leashed, final Entity holder, final Player player, final InteractionHand hand) {
        if (!listening(PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.21.1 の Paper は Entity を受けて、出したイベントを返す(Paper の LeashFenceKnotEntity.interact と同じ判定)
        return !(leashed instanceof final Entity leashedEntity)
            || !CraftEventFactory.callPlayerLeashEntityEvent(leashedEntity, holder, player, hand).isCancelled();
    }

// EntityEvents.playerLeash @1.20.6
    /**
     * PlayerLeashEntityEvent(フェンスに繋ぐ・フェンスから自分へ)。{@code LeashFenceKnotEntity.interact} の
     * {@code setLeashedTo} を囲む。
     */
    public static boolean playerLeash(final net.minecraft.world.entity.Mob leashed, final Entity holder, final Player player, final InteractionHand hand) {
        if (!listening(PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.20.6 は Leashable が無く、Paper は Mob を渡す
        return !CraftEventFactory.callPlayerLeashEntityEvent(leashed, holder, player, hand).isCancelled();
    }

// EntityEvents.regain @..1.21.1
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

// EntityEvents.KNOCK_VANILLA @..1.20.2,1.20.6..
    /** {@link #knockback} の答え: vanilla の書き換えへ進む / 書き換えない / {@link #knockbackReplacement} を足して書く。 */
    public static final int KNOCK_VANILLA = 0;

// EntityEvents.KNOCK_VANILLA @1.20.4..1.20.5
    /** {@link #knockback} の答え: vanilla の書き換えへ進む / 書き換えない / {@link #knockbackReplacement} にする。 */
    public static final int KNOCK_VANILLA = 0;
    public static final int KNOCK_KEEP = 1;
    public static final int KNOCK_REPLACE = 2;

    private static LivingEntity knockTarget;
    private static Entity knockAttacker;
// EntityEvents.knockCause @1.20.6..
    private static io.papermc.paper.event.entity.EntityKnockbackEvent.Cause knockCause;
// EntityEvents.knockCause @1.20.4..1.20.5
    private static org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause knockCause;
    private static LivingEntity takenTarget;
    private static Entity takenAttacker;
// EntityEvents.takenCause @1.20.6..
    private static io.papermc.paper.event.entity.EntityKnockbackEvent.Cause takenCause;
// EntityEvents.takenCause @1.20.4..1.20.5
    private static org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause takenCause;
    private static net.minecraft.world.phys.Vec3 knockReplacement;

// EntityEvents.knockbackBy @1.20.6..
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

// EntityEvents.knockbackBy @1.20.4..1.20.5
    /**
     * knockback を呼ぶ直前に、押す相手・攻撃者・理由を控える(Paper が knockback に足した引数の代わり)。
     * 控えは次の {@link #knockbackTake} が 1 度だけ受け取る。
     */
    public static void knockbackBy(final LivingEntity target, final Entity attacker,
                                   final org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause cause) {
        knockTarget = target;
        knockAttacker = attacker;
        knockCause = cause;
    }

// EntityEvents.knockbackBy @..1.20.2
    /** knockback を呼ぶ直前に、押す相手と押した相手を控える(Paper が knockback に足した引数の代わり)。 */
    public static void knockbackBy(final LivingEntity target, final Entity attacker) {
        knockTarget = target;
        knockAttacker = attacker;
    }

// EntityEvents.knockbackTake @1.20.6..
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

// EntityEvents.knockbackTake @1.20.4..1.20.5
    /** knockback の頭。控えた相手が自分なら受け取り、違えば理由は UNKNOWN。控えはここで消す。 */
    public static void knockbackTake(final LivingEntity entity) {
        final boolean mine = knockTarget == entity;
        takenTarget = entity;
        takenAttacker = mine ? knockAttacker : null;
        takenCause = mine && knockCause != null ? knockCause : org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause.UNKNOWN;
        knockTarget = null;
        knockAttacker = null;
        knockCause = null;
    }

// EntityEvents.knockbackTake @..1.20.2
    /** knockback の頭。控えた相手が自分なら受け取る。控えはここで消す。 */
    public static void knockbackTake(final LivingEntity entity) {
        takenTarget = entity;
        takenAttacker = knockTarget == entity ? knockAttacker : null;
        knockTarget = null;
        knockAttacker = null;
    }

// EntityEvents.knockback @1.21..1.21.1,1.21.4..
    /**
     * EntityKnockbackEvent / EntityKnockbackByEntityEvent(と Bukkit の古い EntityKnockbackEvent)。knockback が速度を書き換える直前。
     * 攻撃者がいれば ByEntity の方になる(Paper の callEntityKnockbackEvent と同じ)。
     *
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

// EntityEvents.knockback @1.21.3
    /**
     * EntityKnockbackEvent / EntityKnockbackByEntityEvent(と Bukkit の古い EntityKnockbackEvent)。knockback が速度を書き換える直前。
     * 攻撃者がいれば ByEntity の方になる(Paper の callEntityKnockbackEvent と同じ)。
     *
     * <p>読んだ位置(Paper 1.21.3): paper-server patches/sources/net/minecraft/world/entity/LivingEntity.java.patch(knockback)、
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

// EntityEvents.knockback @1.20.6
    /**
     * EntityKnockbackEvent / EntityKnockbackByEntityEvent(と Bukkit の古い EntityKnockbackEvent)。knockback が速度を書き換える直前。
     * 攻撃者がいれば ByEntity の方になる(Paper の callEntityKnockbackEvent と同じ)。
     *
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
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) entity.getBukkitEntity(), attacker, cause, power, new net.minecraft.world.phys.Vec3(x, y, z));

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

// EntityEvents.knockback @1.20.4..1.20.5
    /**
     * EntityKnockbackEvent(Bukkit)と、攻撃者がいればそのあとに EntityKnockbackByEntityEvent(Paper)。knockback が速度を
     * 書き換える直前。raw は vanilla が押す向きの量、x・y・z は vanilla が書く速度。
     *
     *
     * @return KNOCK_VANILLA・KNOCK_KEEP(取り消し)・KNOCK_REPLACE(変えられた)
     */
    public static int knockback(final LivingEntity entity, final double power, final net.minecraft.world.phys.Vec3 raw,
                                final double x, final double y, final double z) {
        final Entity attacker = takenTarget == entity ? takenAttacker : null;
        final org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause cause = takenTarget == entity && takenCause != null
                ? takenCause : org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause.UNKNOWN;
        takenTarget = null;
        takenAttacker = null;
        takenCause = null;

        if (!listening(org.bukkit.event.entity.EntityKnockbackEvent.getHandlerList())
                && !listening(com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent.getHandlerList())) {
            return KNOCK_VANILLA;
        }

        final org.bukkit.event.entity.EntityKnockbackEvent event = CraftEventFactory.callEntityKnockbackEvent(
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) entity.getBukkitEntity(), attacker, cause, power, raw, x, y, z);
        if (event.isCancelled()) {
            return KNOCK_KEEP;
        }

        final org.bukkit.util.Vector current = entity.getBukkitEntity().getVelocity();
        org.bukkit.util.Vector result = event.getFinalKnockback();
        if (attacker != null) {
            final com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent byEntity =
                    new com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent(
                            (org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), attacker.getBukkitEntity(),
                            (float) event.getForce(), result.clone().subtract(current));
            if (!byEntity.callEvent()) {
                return KNOCK_KEEP;
            }
            result = current.clone().add(byEntity.getAcceleration());
        }

        if (result.getX() == x && result.getY() == y && result.getZ() == z) {
            return KNOCK_VANILLA;
        }

        knockReplacement = new net.minecraft.world.phys.Vec3(result.getX(), result.getY(), result.getZ());
        return KNOCK_REPLACE;
    }

// EntityEvents.knockback @..1.20.2
    /**
     * EntityKnockbackByEntityEvent(Paper)。knockback が速度を書き換える直前。押した相手がいるときだけ出す(Paper と同じ)。
     * x・y・z は vanilla が今の速度に足す量。
     *
     *
     * @return KNOCK_VANILLA・KNOCK_KEEP(取り消し)・KNOCK_REPLACE(変えられた)
     */
    public static int knockback(final LivingEntity entity, final double power, final double x, final double y, final double z) {
        final Entity attacker = takenTarget == entity ? takenAttacker : null;
        takenTarget = null;
        takenAttacker = null;

        if (attacker == null || !listening(com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent.getHandlerList())) {
            return KNOCK_VANILLA;
        }

        final org.bukkit.util.Vector delta = new org.bukkit.util.Vector(x, y, z);
        final com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent event =
                new com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent(
                        (org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), attacker.getBukkitEntity(), (float) power, delta);
        if (!event.callEvent()) {
            return KNOCK_KEEP;
        }

        final org.bukkit.util.Vector result = event.getAcceleration();
        if (result.getX() == x && result.getY() == y && result.getZ() == z) {
            return KNOCK_VANILLA;
        }

        knockReplacement = new net.minecraft.world.phys.Vec3(result.getX(), result.getY(), result.getZ());
        return KNOCK_REPLACE;
    }

// EntityEvents.knockbackReplacement @..1.20.2,1.20.6..
    /** {@link #knockback} が KNOCK_REPLACE を返したときの、今の速度に足す量。 */
    public static net.minecraft.world.phys.Vec3 knockbackReplacement() {
        final net.minecraft.world.phys.Vec3 value = knockReplacement;
        knockReplacement = null;
        return value;
    }

// EntityEvents.knockbackReplacement @1.20.4..1.20.5
    /** {@link #knockback} が KNOCK_REPLACE を返したときの、書く速度。 */
    public static net.minecraft.world.phys.Vec3 knockbackReplacement() {
        final net.minecraft.world.phys.Vec3 value = knockReplacement;
        knockReplacement = null;
        return value;
    }

// EntityEvents.knockbackNonPositive @1.21.11..
    /**
     * 力が 0 以下のノックバック。vanilla は何もしないが、Paper は力が 0 以下でも速度を計算して EntityKnockbackEvent を出し、
     * 取り消されなければその速度にする。登録があるときだけ Paper と同じことをする。knockback の、力を見る if の前で呼ぶ。
     *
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

// EntityEvents.knockbackNonPositive @1.21..1.21.10
    /**
     * 力が 0 以下のノックバック。vanilla は何もしないが、Paper は力が 0 以下でも速度を計算して EntityKnockbackEvent を出し、
     * 取り消されなければその速度にする。登録があるときだけ Paper と同じことをする。knockback の、力を見る if の前で呼ぶ。
     *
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

// EntityEvents.knockbackNonPositive @1.20.6
    /**
     * 力が 0 以下のノックバック。vanilla は何もしないが、Paper は力が 0 以下でも速度を計算して EntityKnockbackEvent を出し、
     * 取り消されなければその速度にする。登録があるときだけ Paper と同じことをする。knockback の、力を見る if の前で呼ぶ。
     *
     */
    public static void knockbackNonPositive(final LivingEntity entity, final double strength, double x, double z) {
        if (strength > 0.0 || (!listening(io.papermc.paper.event.entity.EntityKnockbackEvent.getHandlerList())
                    && !listening(org.bukkit.event.entity.EntityKnockbackEvent.getHandlerList()))) {
            return;
        }

        final net.minecraft.world.phys.Vec3 current = entity.getDeltaMovement();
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

// EntityEvents.knockbackNonPositive @1.20.4..1.20.5
    /**
     * 力が 0 以下のノックバック。vanilla は何もしないが、Paper は力が 0 以下でも速度を計算して EntityKnockbackEvent を出し、
     * 取り消されなければその速度にする。登録があるときだけ Paper と同じことをする。knockback の、力を見る if の前で呼ぶ。
     *
     */
    public static void knockbackNonPositive(final LivingEntity entity, final double strength, double x, double z) {
        if (strength > 0.0 || (!listening(org.bukkit.event.entity.EntityKnockbackEvent.getHandlerList())
                    && !listening(com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent.getHandlerList()))) {
            return;
        }

        final net.minecraft.world.phys.Vec3 current = entity.getDeltaMovement();
        final net.minecraft.world.phys.Vec3 push = new net.minecraft.world.phys.Vec3(x, 0.0, z).normalize().scale(strength);
        final double fx = current.x / 2.0 - push.x;
        final double fy = entity.onGround() ? Math.min(0.4, current.y / 2.0 + strength) : current.y;
        final double fz = current.z / 2.0 - push.z;
        final int result = knockback(entity, strength, push, fx, fy, fz);
        if (result == KNOCK_KEEP) {
            return;
        }

        entity.hasImpulse = true;
        entity.setDeltaMovement(result == KNOCK_REPLACE ? knockbackReplacement() : new net.minecraft.world.phys.Vec3(fx, fy, fz));
    }

// EntityEvents.minecartPrime @1.21.11..
    /**
     * ExplosionPrimeEvent(TNT 付きトロッコ)。登録が無ければ乱数を引かずに null を返す(vanilla が explode の引数で引く)。
     * 登録があれば Paper と同じく、半径を vanilla と同じ式で 1 度だけ引いて決め、火は isIncendiary で出す。
     * 呼ぶ側は vanilla の行を通らずにイベントの半径と火で爆発させるので、乱数を引くのは 1 度だけ。
     *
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

// EntityEvents.minecartPrime @1.21.4..1.21.10
    /**
     * ExplosionPrimeEvent(TNT 付きトロッコ)。登録が無ければ乱数を引かずに null を返す(vanilla が explode の引数で引く)。
     * 登録があれば Paper と同じく、半径を vanilla と同じ式で 1 度だけ引いて決め、火は isIncendiary で出す。
     * 呼ぶ側は vanilla の行を通らずにイベントの半径と火で爆発させるので、乱数を引くのは 1 度だけ。
     *
     */
    public static ExplosionPrimeEvent minecartPrime(final net.minecraft.world.entity.vehicle.MinecartTNT cart, final double speed) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(cart.getBukkitEntity(),
                (float)(cart.explosionPowerBase + cart.explosionSpeedFactor * cart.getRandom().nextDouble() * 1.5 * speed), cart.isIncendiary);
        event.callEvent();
        return event;
    }

// EntityEvents.minecartPrime @1.21.3
    /**
     * ExplosionPrimeEvent(TNT 付きトロッコ)。登録が無ければ乱数を引かずに null を返す(vanilla が explode の引数で引く)。
     * 登録があれば Paper と同じく、半径を vanilla と同じ式で 1 度だけ引いて決め、火は isIncendiary で出す。
     * 呼ぶ側は vanilla の行を通らずにイベントの半径と火で爆発させるので、乱数を引くのは 1 度だけ。
     *
     */
    public static ExplosionPrimeEvent minecartPrime(final net.minecraft.world.entity.vehicle.MinecartTNT cart, final double speed) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return null;
        }

        final ExplosionPrimeEvent event = new ExplosionPrimeEvent(cart.getBukkitEntity(),
                (float)((double)cart.explosionPowerBase + cart.getRandom().nextDouble() * 1.5 * speed), cart.isIncendiary);
        event.callEvent();
        return event;
    }

    /**
     * {@link #explosionPrime} の結果から、vanilla の爆発をそのまま呼ぶか(登録が無くイベントを出さなかったか)。
     * rule の条件を発火の呼び出しだけで作るためのもの。
     */
    public static boolean primeVanilla(final ExplosionPrimeEvent event) {
        return event == null;
    }

    /** {@link #tntPrime} が出したイベントと、それを出した TNT。{@link #takeTntPrime} が受け取って空にする。 */
    private static ExplosionPrimeEvent tntPrimeEvent;
    private static net.minecraft.world.entity.Entity tntPrimeEntity;

// EntityEvents.tntPrime @1.21.11..
    /**
     * ExplosionPrimeEvent(TNT)。{@code PrimedTnt.tick} の、導火線が尽きて TNT を消す行の前で呼ぶ。
     * Paper は TNT を消す前に explode を呼び、Explosive の値(TNTPrimed の setYield / setIsIncendiary が書くフィールド)で出す。
     * Shifu は vanilla の順(消してから explode)を変えないので、イベントだけ消す前に出して控え、
     * {@code PrimedTnt.explode} が {@link #takeTntPrime} で受け取る。vanilla が爆発させない(サーバー側でない、または tntExplodes が false)ときは出さない。
     *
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

// EntityEvents.tntPrime @1.21.5..1.21.10
    /**
     * ExplosionPrimeEvent(TNT)。{@code PrimedTnt.tick} の、導火線が尽きて TNT を消す行の前で呼ぶ。
     * Paper は TNT を消す前に explode を呼び、Explosive の値(TNTPrimed の setYield / setIsIncendiary が書くフィールド)で出す。
     * Shifu は vanilla の順(消してから explode)を変えないので、イベントだけ消す前に出して控え、
     * {@code PrimedTnt.explode} が {@link #takeTntPrime} で受け取る。vanilla が爆発させない(サーバー側でない、または tntExplodes が false)ときは出さない。
     *
     */
    public static void tntPrime(final net.minecraft.world.entity.Entity tnt) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return;
        }

        if (!(tnt.level() instanceof net.minecraft.server.level.ServerLevel shifuLevel && shifuLevel.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_TNT_EXPLODES))) {
            return;
        }

        final ExplosionPrimeEvent event = new ExplosionPrimeEvent((org.bukkit.entity.Explosive) tnt.getBukkitEntity());
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        tntPrimeEvent = event;
        tntPrimeEntity = tnt;
    }

// EntityEvents.tntPrime @1.20..1.21.4
    /**
     * ExplosionPrimeEvent(TNT)。{@code PrimedTnt.tick} の、導火線が尽きて TNT を消す行の前で呼ぶ。
     * Paper は TNT を消す前に explode を呼び、Explosive の値(TNTPrimed の setYield / setIsIncendiary が書くフィールド)で出す。
     * Shifu は vanilla の順(消してから explode)を変えないので、イベントだけ消す前に出して控え、
     * {@code PrimedTnt.explode} が {@link #takeTntPrime} で受け取る。サーバー側でなければ出さない(vanilla もクライアント側では爆発させない)。
     *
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

// EntityEvents.tntPrime @..1.19.4
    /**
     * ExplosionPrimeEvent(TNT)。{@code PrimedTnt.tick} の、導火線が尽きて TNT を消す行の前で呼ぶ。
     * Paper は TNT を消す前に explode を呼び、Explosive の値(TNTPrimed の setYield / setIsIncendiary が書くフィールド)で出す。
     * Shifu は vanilla の順(消してから explode)を変えないので、イベントだけ消す前に出して控え、
     * {@code PrimedTnt.explode} が {@link #takeTntPrime} で受け取る。サーバー側でなければ出さない(vanilla もクライアント側では爆発させない)。
     *
     */
    public static void tntPrime(final net.minecraft.world.entity.Entity tnt) {
        if (!listening(ExplosionPrimeEvent.getHandlerList())) {
            return;
        }

        if (!(tnt.level instanceof net.minecraft.server.level.ServerLevel)) {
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

// EntityEvents.minecartPrime @1.21..1.21.1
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

// EntityEvents.minecartPrime @1.19.2..1.20.6
    /**
     * ExplosionPrimeEvent(TNT 付きトロッコ)。CraftBukkit と同じく、半径を 4 + 乱数 × 1.5 × 強さ で 1 度だけ決めて出す。
     * 登録が無ければ乱数を引かずに null を返す(vanilla が explode の引数で引く)。乱数はトロッコの random
     * (1.20.6 以下は Entity.getRandom が無いので呼ぶ側から渡す)。
     */
    public static org.bukkit.event.entity.ExplosionPrimeEvent minecartPrime(final net.minecraft.world.entity.Entity cart,
                                                                         final double power,
                                                                         final net.minecraft.util.RandomSource random) {
        if (org.bukkit.event.entity.ExplosionPrimeEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return null;
        }

        final org.bukkit.event.entity.ExplosionPrimeEvent event = new org.bukkit.event.entity.ExplosionPrimeEvent(
            cart.getBukkitEntity(), (float) (4.0D + random.nextDouble() * 1.5D * power), false);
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

// EntityEvents.teleportTo @1.15.2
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

// EntityEvents.targetSame @..1.16.4
    /** {@link #mobTarget} が、登録があって前と同じ相手を入れ直すのを見たか。次の {@link #targetNotSet} が受け取って消す。 */
    private static boolean targetSame;

// EntityEvents.targetNotSet @..1.16.4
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

// EntityEvents.forgetReason @1.16.1..1.16.5,1.19.2
    private static org.bukkit.event.entity.EntityTargetEvent.TargetReason forgetReason;

// EntityEvents.forgetReason @1.16.1..1.16.5,1.19.2
    /** {@code StopAttackingIfTargetInvalid.start} で、相手を外す分岐の頭で理由を置く(登録が無ければ置かない)。 */
    public static void forgetReason(final org.bukkit.event.entity.EntityTargetEvent.TargetReason reason) {
        forgetReason = org.bukkit.event.entity.EntityTargetEvent.getHandlerList().getRegisteredListeners().length != 0 ? reason : null;
    }

// EntityEvents.brainForget @1.16.1..1.16.5,1.19.2
    /**
     * EntityTargetLivingEntityEvent(攻撃の相手を外す、相手は null)。{@code StopAttackingIfTargetInvalid.clearAttackTarget} の先頭。
     * 取り消されたら外さない。相手を替えられても外す(Paper はそこで相手を入れる処理を外している)。
     *
     * @return vanilla の外す処理へ進んでよいか
     */
    public static boolean brainForget(final net.minecraft.world.entity.Mob mob) {
        final org.bukkit.event.entity.EntityTargetEvent.TargetReason reason = forgetReason;
        forgetReason = null;

        if (reason == null) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityTargetLivingEvent(mob, null, reason).isCancelled();
    }

// EntityEvents.followLeader @1.19.2..1.19.3
    /**
     * EntityTargetLivingEntityEvent(FOLLOW_LEADER)。子が大人へ歩き出す直前。
     *
     * @return 0 は取り消し、1 は歩く({@link #followLeaderTarget} が相手を返す)、2 は相手を外す
     */
    public static int followLeader(final net.minecraft.world.entity.Mob mob, final net.minecraft.world.entity.AgeableMob adult) {
        final org.bukkit.event.entity.EntityTargetLivingEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callEntityTargetLivingEvent(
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

// EntityEvents.followTarget @1.19.2..1.19.3
    private static net.minecraft.world.entity.AgeableMob followTarget;

// EntityEvents.followLeaderTarget @1.19.2..1.19.3
    /** {@link #followLeader} が 1 を返したときの相手。AgeableMob でない相手に変えられたら元の相手。 */
    public static net.minecraft.world.entity.AgeableMob followLeaderTarget(final net.minecraft.world.entity.AgeableMob adult) {
        final net.minecraft.world.entity.AgeableMob target = followTarget;
        followTarget = null;

        return target != null ? target : adult;
    }

// EntityEvents.followLeaderMoved @1.19.2
    /**
     * {@link #followLeader} が 1 を返したあと、相手が別の大人に替えられていればその大人へ歩かせて true。
     * 古い Behavior の BabyFollowAdult.start から呼ぶ(局所変数を足さないため、歩かせるのもここで行う)。
     */
    public static boolean followLeaderMoved(final net.minecraft.world.entity.LivingEntity mob, final net.minecraft.world.entity.AgeableMob adult,
                                            final float speed, final int closeEnough) {
        final net.minecraft.world.entity.AgeableMob target = followLeaderTarget(adult);

        if (target == adult) {
            return false;
        }

        net.minecraft.world.entity.ai.behavior.BehaviorUtils.setWalkAndLookTargetMemories(mob, target, speed, closeEnough);
        return true;
    }

// EntityEvents.targetSame @1.16.5..1.21
    /** {@link #mobTarget} が、登録があって前と同じ相手を入れ直すのを見たか。次の {@link #targetNotSet} が受け取って消す。 */
    private static boolean targetSame;

// EntityEvents.targetNotSet @1.16.5..1.21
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

// EntityEvents.ramStarting @1.18.2..1.21.1
    private static boolean ramStarting;
// EntityEvents.ramChanged @1.18.2..1.21.1
    private static net.minecraft.world.entity.LivingEntity ramChanged;

// EntityEvents.ramStart @1.18.2..1.21.1
    /**
     * {@code PrepareRamNearestTarget.start} の、相手を選ぶ文の前後で呼ぶ。
     *
     * <p>CraftBukkit はその文の ifPresent のラムダの中で EntityTargetLivingEntityEvent を出す。Shifu は選んだ相手を受け取る
     * {@code chooseRamPosition} の先頭で出し、そこへ来たのが {@code start} からかどうかをこのフラグで見分ける
     * ({@code tick} も相手が動いたときに同じメソッドを呼ぶが、CraftBukkit はそこでは出さない)。
     */
    public static void ramStart(final boolean starting) {
        ramStarting = starting && org.bukkit.event.entity.EntityTargetEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

// EntityEvents.ramTarget @1.18.2..1.21.1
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

// EntityEvents.changedRamTarget @1.18.2..1.21.1
    /** {@link #ramTarget} が false を返したときの相手。取り消しなら null。 */
    public static net.minecraft.world.entity.LivingEntity changedRamTarget() {
        return ramChanged;
    }

// EntityEvents.targetSame @1.21.1..
    /** {@link #mobTarget} が、登録があって前と同じ相手を入れ直すのを見たか。次の {@link #targetNotSet} が受け取って消す。 */
    private static boolean targetSame;

// EntityEvents.targetNotSet @26.1.1..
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

// EntityEvents.targetNotSet @1.21.1..1.21.11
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

// EntityEvents.followLeader @1.19.4
    /**
     * EntityTargetLivingEntityEvent(FOLLOW_LEADER)。子が大人へ歩き出す直前。
     *
     * @return 0 は取り消し、1 は歩く({@link #followLeaderTarget} が相手を返す)、2 は相手を外す
     */
    public static int followLeader(final net.minecraft.world.entity.Mob mob, final net.minecraft.world.entity.AgeableMob adult) {
        final org.bukkit.event.entity.EntityTargetLivingEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callEntityTargetLivingEvent(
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

// EntityEvents.followTarget @1.19.4
    private static net.minecraft.world.entity.AgeableMob followTarget;

// EntityEvents.followLeaderTarget @1.19.4
    /** {@link #followLeader} が 1 を返したときの相手。AgeableMob でない相手に変えられたら元の相手。 */
    public static net.minecraft.world.entity.AgeableMob followLeaderTarget(final net.minecraft.world.entity.AgeableMob adult) {
        final net.minecraft.world.entity.AgeableMob target = followTarget;
        followTarget = null;

        return target != null ? target : adult;
    }

// EntityEvents.forgetReason @1.17..1.19.1
    private static org.bukkit.event.entity.EntityTargetEvent.TargetReason forgetReason;

// EntityEvents.forgetReason @1.17..1.19.1
    /** {@code StopAttackingIfTargetInvalid.start} で、相手を外す分岐の頭で理由を置く(登録が無ければ置かない)。 */
    public static void forgetReason(final org.bukkit.event.entity.EntityTargetEvent.TargetReason reason) {
        forgetReason = org.bukkit.event.entity.EntityTargetEvent.getHandlerList().getRegisteredListeners().length != 0 ? reason : null;
    }

// EntityEvents.brainForget @1.17..1.19.1
    /**
     * EntityTargetLivingEntityEvent(攻撃の相手を外す、相手は null)。{@code StopAttackingIfTargetInvalid.clearAttackTarget} の先頭。
     * 取り消されたら外さない。相手を替えられても外す(Paper はそこで相手を入れる処理を外している)。
     *
     * @return vanilla の外す処理へ進んでよいか
     */
    public static boolean brainForget(final net.minecraft.world.entity.Mob mob) {
        final org.bukkit.event.entity.EntityTargetEvent.TargetReason reason = forgetReason;
        forgetReason = null;

        if (reason == null) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityTargetLivingEvent(mob, null, reason).isCancelled();
    }

// EntityEvents.carrierPickup @1.16.5..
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

// EntityEvents.entityTeleportCommand @1.21.3..1.21.9
    /**
     * EntityTeleportEvent。{@code /teleport} で プレイヤー以外を飛ばす直前。
     *
     * <p>プレイヤーは {@code PlayerTeleportEvent} の側(teleportCause)で出している。
     *
     * @return 飛ばしてよいか
     */
    public static boolean entityTeleportCommand(final Entity target, final net.minecraft.server.level.ServerLevel level,
                                                final double x, final double y, final double z) {
        if (target instanceof net.minecraft.server.level.ServerPlayer
                || !listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityTeleportEvent(target.getBukkitEntity(),
                target.getBukkitEntity().getLocation(),
                new org.bukkit.Location(level.getWorld(), x, y, z)).callEvent();
    }

// EntityEvents.teleportTo @..1.15.1,1.16.1..1.21.1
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

// EntityEvents.boatFallDestroy @..1.21.1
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

// EntityEvents.itemEntityDamage @1.17..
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

// EntityEvents.itemEntityDamage @..1.16.5
    /**
     * EntityDamageEvent(落ちているアイテムが傷つく)。{@code ItemEntity} の markHurt の前。
     *
     * @return 取り消されたか
     */
    public static boolean itemEntityDamage(final Entity item, final net.minecraft.world.damagesource.DamageSource source,
                                           final float damage) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()) || removedInExplosion(item, source)) {
            return false;
        }

        return CraftEventFactory.handleNonLivingEntityDamageEvent(item, source, damage);
    }

// EntityEvents.randomTeleport @26.3..
    /**
     * EntityTeleportEvent と PlayerTeleportEvent(randomTeleport。エンダーマン、コーラスフルーツを食べた生き物とプレイヤーなど)。
     * checkPositionAndTeleport で行き先を確かめたあと、移す直前。元の位置は Paper と同じく oldPosition。
     * プレイヤーは {@link ShifuEvents#randomTeleportPlayer} が PlayerTeleportEvent を出す(Paper は connection.teleport(..., 理由) から出す)。
     * 取り消されたら {@link ShifuEvents#chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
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

// EntityEvents.removedInExplosion @..1.16.1
    /**
     * 爆発が remove() 済みの実体を傷つけるところか。Paper は爆発の範囲の実体を集めるときに
     * !dead で絞るので、そこで落ちた実体には EntityDamageEvent が出ない。vanilla は
     * remove() した同じ tick のうちは実体をチャンクの一覧に残し、爆発はそれも拾って hurt を呼ぶ。
     * 落とし物・飛び道具の hurt には removed を見る分岐が無いので、ここで見る。
     *
     * <p>爆発以外では見ない。Paper の EntityItem.damageEntity などは dead を見ずに発火する。
     *
     */
    private static boolean removedInExplosion(final Entity entity, final net.minecraft.world.damagesource.DamageSource source) {
        return entity.removed && source.isExplosion();
    }

// EntityEvents.removedInExplosion @1.16.2..1.16.5
    /**
     * 爆発が remove() 済みの実体を傷つけるところか。Paper は爆発の範囲の実体を集めるときに
     * isAlive() で絞るので、そこで落ちた実体には EntityDamageEvent が出ない。vanilla は
     * remove() した同じ tick のうちは実体をチャンクの一覧に残し、爆発はそれも拾って hurt を呼ぶ。
     * 落とし物・飛び道具の hurt には removed を見る分岐が無いので、ここで見る。
     *
     * <p>爆発以外では見ない。Paper の EntityItem.damageEntity などは dead を見ずに発火する。
     *
     */
    private static boolean removedInExplosion(final Entity entity, final net.minecraft.world.damagesource.DamageSource source) {
        return entity.removed && source.isExplosion();
    }

// EntityEvents.randomTeleportMoved @1.16.5..26.2
    /**
     * EntityTeleportEvent と PlayerTeleportEvent(randomTeleport。エンダーマン、コーラスフルーツを食べた生き物とプレイヤーなど)。
     * vanilla が行き先へ移して、ぶつからないと確かめた直後。
     * Paper は行き先を確かめたあと元の位置へ戻し、元の位置にいる状態で出す。
     * 行き先(今の位置)を控えて元の位置へ戻してから出し、通ればイベントの行き先へ移す。
     * プレイヤーは {@link ShifuEvents#randomTeleportPlayer} が PlayerTeleportEvent を出す。
     * 取り消されたら {@link ShifuEvents#chorusStop} で、コーラスフルーツの繰り返しを抜ける印を立てる。
     *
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

// EntityEvents.randomTeleportMoved @..1.14.4
    /**
     * EntityTeleportEvent(randomTeleport。エンダーマン・コーラスフルーツを食べた生き物など)。vanilla が行き先へ移して、
     * ぶつからないと確かめた直後。プレイヤーは PlayerTeleportEvent の側で出す。プラグインが行き先を変えたらそこへ移す。
     *
     * @return 移ったままでよいか。取り消されたら false(vanilla が元の位置に戻して false を返す)
     */
    public static boolean randomTeleportMoved(final net.minecraft.world.entity.LivingEntity entity,
                                              final double fromX, final double fromY, final double fromZ) {
        if (entity instanceof net.minecraft.server.level.ServerPlayer
                || !listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.Location here = entity.getBukkitEntity().getLocation();
        final org.bukkit.event.entity.EntityTeleportEvent event = new org.bukkit.event.entity.EntityTeleportEvent(
                entity.getBukkitEntity(), new org.bukkit.Location(here.getWorld(), fromX, fromY, fromZ),
                new org.bukkit.Location(here.getWorld(), here.getX(), here.getY(), here.getZ()));

        if (!event.callEvent() || event.getTo() == null) {
            return false;
        }

        final org.bukkit.Location to = event.getTo();

        if (to.getX() != here.getX() || to.getY() != here.getY() || to.getZ() != here.getZ()) {
            entity.teleportTo(to.getX(), to.getY(), to.getZ());
        }

        return true;
    }

// EntityEvents.frameChange @1.20.6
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

// EntityEvents.nonLivingDamage @1.17..1.21.1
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

// EntityEvents.frameRemove @1.18..1.21.1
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

// EntityEvents.nonLivingDamageOrGone @1.17..1.21.1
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

// EntityEvents.frameChange @1.18..1.20.5,1.21..1.21.1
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

// EntityEvents.randomTeleportEvent @1.15..1.16.4
    /**
     * EntityTeleportEvent(randomTeleport。エンダーマン・コーラスフルーツを食べた生き物など)。vanilla が行き先へ移す直前で、
     * 元の位置にいる。Paper と同じくプレイヤーにも出す。プレイヤーを移すときの PlayerTeleportEvent(UNKNOWN)は、
     * このあと vanilla の teleportTo から出る。
     * Paper はこのバージョンでは行き先を確かめる前に出し、通ればイベントの行き先へ移してから確かめる。
     * 続きは {@link #randomTeleportVanilla} と {@link #randomTeleportElsewhere} がこのイベントを見て決める。
     *
     *
     * @return 出したイベント。登録が無いときは null(vanilla のまま移して確かめる)
     */
    public static org.bukkit.event.entity.EntityTeleportEvent randomTeleportEvent(
            final net.minecraft.world.entity.LivingEntity entity, final double fromX, final double fromY, final double fromZ,
            final double x, final double y, final double z) {
        if (!listening(org.bukkit.event.entity.EntityTeleportEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.World world = entity.getBukkitEntity().getWorld();
        final org.bukkit.event.entity.EntityTeleportEvent event = new org.bukkit.event.entity.EntityTeleportEvent(
                entity.getBukkitEntity(), new org.bukkit.Location(world, fromX, fromY, fromZ),
                new org.bukkit.Location(world, x, y, z));
        event.callEvent();

        return event;
    }

// EntityEvents.randomTeleportVanilla @1.15..1.16.4
    /**
     * {@link #randomTeleportEvent} のあと、vanilla の行で vanilla の行き先 (x, y, z) へ移して確かめてよいか。
     *
     * @return イベントが無いか、取り消されずに行き先が (x, y, z) のままなら true。
     *         取り消されたか、行き先が null か、プラグインが行き先を変えたら false
     */
    public static boolean randomTeleportVanilla(final org.bukkit.event.entity.EntityTeleportEvent event,
                                                final double x, final double y, final double z) {
        if (event == null) {
            return true;
        }

        final org.bukkit.Location to = event.getTo();

        return !event.isCancelled() && to != null && to.getX() == x && to.getY() == y && to.getZ() == z;
    }

// EntityEvents.randomTeleportElsewhere @1.15..1.16.4
    /**
     * プラグインが行き先を変えたとき、変えた行き先へ移して確かめる(Paper と同じく、ぶつかるか液体があれば失敗)。
     * 失敗したら vanilla が元の位置へ teleportTo して false を返す。
     *
     * @return flag に入れ直す値。行き先を変えていなければ渡された flag のまま
     */
    public static boolean randomTeleportElsewhere(final net.minecraft.world.entity.LivingEntity entity,
                                                  final org.bukkit.event.entity.EntityTeleportEvent event,
                                                  final double x, final double y, final double z, final boolean flag) {
        if (event == null) {
            return flag;
        }

        final org.bukkit.Location to = event.getTo();

        if (event.isCancelled() || to == null || to.getX() == x && to.getY() == y && to.getZ() == z) {
            return flag;
        }

        entity.teleportTo(to.getX(), to.getY(), to.getZ());

        return entity.level.noCollision(entity) && !entity.level.containsAnyLiquid(entity.getBoundingBox());
    }

// EntityEvents.nonLivingDamage @..1.16.4
    /**
     * EntityDamageEvent(生き物でない実体が傷つく)。CraftBukkit の handleNonLivingEntityDamageEvent と同じ引数。
     *
     * @return 取り消されたか
     */
    public static boolean nonLivingDamage(final Entity entity, final net.minecraft.world.damagesource.DamageSource source,
                                           final float damage) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()) || removedInExplosion(entity, source)) {
            return false;
        }

        return CraftEventFactory.handleNonLivingEntityDamageEvent(entity, source, damage);
    }

// EntityEvents.nonLivingDamageOrGone @..1.16.4
    /**
     * EntityDamageEvent(生き物でない実体が傷つく)で取り消されたか、イベントのあいだに取り除かれたか(額縁。CraftBukkit の
     * if の条件の || this.removed を、verify_additive が許す形にするためここで見る)。
     * 登録が無ければ取り除かれていても false を返す(vanilla は取り除かれた額縁でも dropItem まで進む)。
     */
    public static boolean nonLivingDamageOrGone(final Entity entity, final net.minecraft.world.damagesource.DamageSource source, final float damage, final boolean ignoreInvulnerable) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return false;
        }

        return nonLivingDamage(entity, source, damage, ignoreInvulnerable) || entity.removed;
    }

// EntityEvents.nonLivingDamage @..1.16.5
    /**
     * EntityDamageEvent(生き物でない実体が傷つく)。CraftBukkit の handleNonLivingEntityDamageEvent と同じ引数。
     *
     * @return 取り消されたか
     */
    public static boolean nonLivingDamage(final Entity entity, final net.minecraft.world.damagesource.DamageSource source,
                                           final float damage, final boolean ignoreInvulnerable) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList()) || removedInExplosion(entity, source)) {
            return false;
        }

        return CraftEventFactory.handleNonLivingEntityDamageEvent(entity, source, damage, ignoreInvulnerable);
    }

// EntityEvents.nonLivingDamageOrGone @1.16.5
    /**
     * EntityDamageEvent(生き物でない実体が傷つく)で取り消されたか、イベントのあいだに取り除かれたか(額縁。CraftBukkit の
     * if の条件の || this.removed を、verify_additive が許す形にするためここで見る)。
     * 登録が無ければ取り除かれていても false を返す(vanilla は取り除かれた額縁でも dropItem まで進む)。
     */
    public static boolean nonLivingDamageOrGone(final Entity entity, final net.minecraft.world.damagesource.DamageSource source, final float damage, final boolean ignoreInvulnerable) {
        if (!listening(org.bukkit.event.entity.EntityDamageEvent.getHandlerList())) {
            return false;
        }

        return nonLivingDamage(entity, source, damage, ignoreInvulnerable) || entity.removed;
    }

// EntityEvents.doorInteract @1.14.4..1.19.2
    /**
     * EntityInteractEvent(村人などが扉を開ける。InteractWithDoor)。
     *
     * @return 開けてよいか
     */
    public static boolean doorInteract(final Entity entity, final net.minecraft.core.BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();

        return new org.bukkit.event.entity.EntityInteractEvent(bukkit, bukkit.getWorld().getBlockAt(pos.getX(), pos.getY(), pos.getZ()))
                .callEvent();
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

// EntityEvents.shoulderAdds @26.1.1
    /**
     * 肩の中身を降ろす 1 回ごとの枠(26.1.1)。{@link #shoulderBegin} が null を積み、最初に世界に入る実体
     * (肩の実体)を {@link #shoulderAdding} が入れ、{@link #shoulderDone} が下ろす。
     */
    private static final java.util.ArrayList<net.minecraft.world.entity.Entity> shoulderAdds = new java.util.ArrayList<>();

// EntityEvents.shoulderBegin @26.1.1
    /**
     * removeEntitiesOnShoulder の respawnEntityOnShoulder の前(26.1.1。patches/events/generated/net-minecraft-server-level-ServerPlayer-shoulder.rules)。
     * 枠を 1 つ積む。登録が無ければ積まない。
     */
    public static void shoulderBegin() {
        if (!ShifuEvents.entityAddListening()) {
            return;
        }

        shoulderAdds.add(null);
    }

// EntityEvents.shoulderAdding @26.1.1
    /**
     * ServerLevel.addEntity の発火層(ShifuEvents.addEntityGoesOn)から(26.1.1)。いちばん上の枠が空なら、入ろうとしている
     * 実体が肩の実体。枠に入れて湧きの理由 SHOULDER_ENTITY を置く(Paper は addWithUUID(実体, SHOULDER_ENTITY) で渡す)。
     * 枠が埋まっていれば何もしないので、肩の実体のイベントの中で湧く実体には置かない。
     */
    public static void shoulderAdding(final net.minecraft.world.entity.Entity entity) {
        if (shoulderAdds.isEmpty() || shoulderAdds.get(shoulderAdds.size() - 1) != null) {
            return;
        }

        shoulderAdds.set(shoulderAdds.size() - 1, entity);
        spawnReason(entity, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SHOULDER_ENTITY);
    }

// EntityEvents.shoulderDone @26.1.1
    /**
     * 肩に入れ直す中身(26.1.1。patches/expr/shoulder-mount.rules)。vanilla の {@code new CompoundTag()} を包む。
     * いちばん上の枠を下ろし、枠の実体を {@link #shoulderSpawned} に渡してから {@link #shoulderTag} の値を返す。
     * 枠が空のまま(肩が空だった、実体を作れなかった)でも下ろす。枠が無ければ vanilla の値をそのまま返す。
     */
    public static net.minecraft.nbt.CompoundTag shoulderDone(final net.minecraft.nbt.CompoundTag empty,
                                                             final net.minecraft.nbt.CompoundTag current) {
        if (shoulderAdds.isEmpty()) {
            return empty;
        }

        final net.minecraft.world.entity.Entity added = shoulderAdds.remove(shoulderAdds.size() - 1);

        if (added != null) {
            shoulderSpawned(added);
        }

        return shoulderTag(empty, current);
    }

// EntityEvents.naturalReason @1.21.11..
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

// EntityEvents.naturalReason @1.19.2..1.21.10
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

// EntityEvents.golemReason @1.19.3..1.21.8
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
     */
    public static boolean patternDefer(final net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch match) {
        if (!ShifuEvents.entityAddListening()) {
            return false;
        }

        patternDeferred.add(match);
        return true;
    }

// EntityEvents.golemCancelled @1.19.3..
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

// EntityEvents.golemCancelled @..1.16.1,1.17..1.19.2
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

        clearPattern(level, match, match.getWidth(), match.getHeight());
        return false;
    }

// EntityEvents.golemCancelled @1.16.2..1.16.5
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

        clearPattern(level, match, golem instanceof net.minecraft.world.entity.animal.SnowGolem ? 1 : 3, 3);
        return false;
    }

// EntityEvents.witherBuilt @26.2..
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

// EntityEvents.witherBuilt @1.19.3..26.1.2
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

// EntityEvents.witherBuilt @..1.16.1,1.17..1.19.2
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

        clearPattern(level, match, match.getWidth(), match.getHeight());

        for (final net.minecraft.server.level.ServerPlayer player
                : level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, wither.getBoundingBox().inflate(50.0))) {
            net.minecraft.advancements.CriteriaTriggers.SUMMONED_ENTITY.trigger(player, wither);
        }

        return false;
    }

// EntityEvents.witherBuilt @1.16.2..1.16.5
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

        clearPattern(level, match, 3, 3);

        for (final net.minecraft.server.level.ServerPlayer player
                : level.getEntitiesOfClass(net.minecraft.server.level.ServerPlayer.class, wither.getBoundingBox().inflate(50.0))) {
            net.minecraft.advancements.CriteriaTriggers.SUMMONED_ENTITY.trigger(player, wither);
        }

        return false;
    }

// EntityEvents.clearPattern @..1.19.2
    /**
     * 型のブロックを、1.19.2 以下の vanilla の for 文(CarvedPumpkinBlock.trySpawnGolem・WitherSkullBlock.checkSpawn)と
     * 同じ順で消す。空気に flag 2 で替え、照合のときに読んだ状態で levelEvent 2001 を出す。
     */
    private static void clearPattern(final net.minecraft.world.level.Level level,
                                     final net.minecraft.world.level.block.state.pattern.BlockPattern.BlockPatternMatch match,
                                     final int width, final int height) {
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                final net.minecraft.world.level.block.state.pattern.BlockInWorld block = match.getBlock(i, j, 0);
                level.setBlock(block.getPos(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                level.levelEvent(2001, block.getPos(), net.minecraft.world.level.block.Block.getId(block.getState()));
            }
        }
    }

// EntityEvents.hiveBefore @1.15.1..
    /** 巣に蜂蜜を足す前の状態。{@link #hiveReleased} が受け取って消す。 */
    private static net.minecraft.world.level.block.state.BlockState hiveBefore;

// EntityEvents.hiveHoney @1.15.1..
    /** 巣を出るハチが蜂蜜を渡す前に、巣の今の状態を控える(登録があるときだけ)。 */
    public static void hiveHoney(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos) {
        if (ShifuEvents.entityAddListening()) {
            hiveBefore = level.getBlockState(pos);
        }
    }

// EntityEvents.hiveReleased @1.15.1..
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

// EntityEvents.takeSpawnReason @1.19.3..
    /** 控えた湧きの理由を受け取って消す。無ければ null。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason takeSpawnReason() {
        final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason = nextSpawnReason;
        nextSpawnReason = null;
        return reason;
    }

// EntityEvents.eggReason @1.21.3..
    /** 物から湧かせるときの理由(Paper の EntityType.spawn と同じ)。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason eggReason(final net.minecraft.world.entity.EntitySpawnReason reason) {
        return reason == net.minecraft.world.entity.EntitySpawnReason.DISPENSER
                ? org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DISPENSE_EGG
                : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SPAWNER_EGG;
    }

// EntityEvents.takeSpawnReasonOr @..1.19.2
    /** 控えた湧きの理由を受け取って消す。無ければ渡された既定の理由。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason takeSpawnReasonOr(
            final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason fallback) {
        final org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason = nextSpawnReason;
        nextSpawnReason = null;
        return reason != null ? reason : fallback;
    }

// EntityEvents.eggReason @1.19.2..1.21.1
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

// EntityEvents.preCreatureSpawn @1.20.2..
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

// EntityEvents.preCreatureSpawn @1.20..1.20.1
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

        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(net.minecraft.world.entity.EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level),
                bukkitType,
                reason != null ? reason : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT).callEvent();
    }

// EntityEvents.preCreatureSpawn @1.19.4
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

        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(net.minecraft.world.entity.EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld()),
                bukkitType,
                reason != null ? reason : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT).callEvent();
    }

// EntityEvents.preCreatureSpawn @1.16.5..1.19.3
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

        final org.bukkit.entity.EntityType bukkitType =
                org.bukkit.entity.EntityType.fromName(net.minecraft.world.entity.EntityType.getKey(type).getPath());

        if (bukkitType == null) {
            return true;
        }

        return new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                bukkitType,
                reason != null ? reason : org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT).callEvent();
    }

// EntityEvents.spawnCancelled @1.17..
    /** 世界に足したあと消えていれば true(CreatureSpawnEvent の取り消し。登録が無ければ false で vanilla のまま)。 */
    public static boolean spawnCancelled(final net.minecraft.world.entity.Entity entity) {
        return ShifuEvents.entityAddListening() && entity.isRemoved();
    }

// EntityEvents.spawnCancelled @..1.16.5
    /** 世界に足したあと消えていれば true(CreatureSpawnEvent の取り消し。登録が無ければ false で vanilla のまま)。 */
    public static boolean spawnCancelled(final net.minecraft.world.entity.Entity entity) {
        return ShifuEvents.entityAddListening() && entity.removed;
    }

// EntityEvents.golemReason @1.21.9..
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
// @1.19..

    // ------------------------------------------------------------ SpawnUtil の湧きの理由
// @end

// EntityEvents.utilReason @26.2..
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

// EntityEvents.utilReason @1.20.2..26.1.2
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

// EntityEvents.utilReason @1.19..1.20.1
    /** SpawnUtil.trySpawnMob の湧きの理由。Paper は呼び出し側が渡す(村人のゴーレムは VILLAGE_DEFENSE、ほかは DEFAULT)。 */
    public static org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason utilReason(final net.minecraft.world.entity.EntityType<?> type) {
        if (type == net.minecraft.world.entity.EntityType.IRON_GOLEM) {
            return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.VILLAGE_DEFENSE;
        }
        return org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT;
    }
// @..1.21.5

// @..1.20.5
    // ------------------------------------------------------------ 柵の結び目のリード
// @end

// EntityEvents.playerLeash @1.19.2..1.20.5
    /**
     * PlayerLeashEntityEvent(柵の結び目からリードを繋ぎ直す)。{@code LeashFenceKnotEntity.interact} の
     * {@code setLeashedTo} を囲む(1.20.6 以降と同じ)。
     *
     * @return 繋いでよいか
     */
    public static boolean playerLeash(final net.minecraft.world.entity.Mob leashed, final net.minecraft.world.entity.Entity holder,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerLeashEntityEvent(leashed, holder, player, hand).isCancelled();
    }

// EntityEvents.playerLeash @..1.19.1
    /**
     * PlayerLeashEntityEvent(柵の結び目からリードを繋ぎ直す)。{@code LeashFenceKnotEntity.interact} の
     * {@code setLeashedTo} を囲む(1.20.6 以降と同じ)。
     *
     * @return 繋いでよいか
     */
    public static boolean playerLeash(final net.minecraft.world.entity.Mob leashed, final net.minecraft.world.entity.Entity holder,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerLeashEntityEvent(leashed, holder, player).isCancelled();
    }
// @..1.20.5

// @..1.21.5
    // ------------------------------------------------------------ 柵の結び目から外す
// @end

// EntityEvents.knotUnleash @1.21.4..1.21.5
    /**
     * PlayerUnleashEntityEvent(柵の結び目を空の手で使い、結び目に繋がった生き物を外す)。{@code LeashFenceKnotEntity.interact} の
     * 結び目を消す分岐の前で呼ぶ。聞いているプラグインがあれば、Paper と同じく生き物ごとに出して外す。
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
                if (!dropLeash) {
                    mob.removeLeash();
                } else {
                    mob.dropLeash();
                }
            }
        }
        return die;
    }

// EntityEvents.knotUnleash @1.21..1.21.3
    /**
     * PlayerUnleashEntityEvent(柵の結び目を空の手で使い、結び目に繋がった生き物を外す)。{@code LeashFenceKnotEntity.interact} の
     * 結び目を消す分岐の前で呼ぶ。聞いているプラグインがあれば、Paper と同じく生き物ごとに出して外す。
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

// EntityEvents.knotUnleash @1.19.2..1.20.6
    /**
     * PlayerUnleashEntityEvent(柵の結び目を空の手で使い、結び目に繋がった生き物を外す)。{@code LeashFenceKnotEntity.interact} の
     * 結び目を消す分岐の前で呼ぶ。聞いているプラグインがあれば、Paper と同じく生き物ごとに出して外す。
     *
     * @return 結び目を消してよいか(取り消されたものがあれば false)
     */
    public static boolean knotUnleash(final net.minecraft.world.entity.decoration.LeashFenceKnotEntity knot,
                                      final java.util.List<? extends net.minecraft.world.entity.Mob> list,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return true;
        }

        boolean die = true;
        for (final net.minecraft.world.entity.Mob mob : list) {
            if (mob.isLeashed() && mob.getLeashHolder() == knot) {
                org.bukkit.event.player.PlayerUnleashEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, hand, !player.getAbilities().instabuild);
                if (event.isCancelled()) {
                    die = false;
                    continue;
                }
                mob.dropLeash(true, event.isDropLeash());
            }
        }
        return die;
    }

// EntityEvents.knotUnleash @1.17..1.19.1
    /**
     * PlayerUnleashEntityEvent(柵の結び目を空の手で使い、結び目に繋がった生き物を外す)。{@code LeashFenceKnotEntity.interact} の
     * 結び目を消す分岐の前で呼ぶ。聞いているプラグインがあれば、Paper と同じく生き物ごとに出して外す。
     *
     * @return 結び目を消してよいか(取り消されたものがあれば false)
     */
    public static boolean knotUnleash(final net.minecraft.world.entity.decoration.LeashFenceKnotEntity knot,
                                      final java.util.List<? extends net.minecraft.world.entity.Mob> list,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return true;
        }

        boolean die = true;
        for (final net.minecraft.world.entity.Mob mob : list) {
            if (mob.isLeashed() && mob.getLeashHolder() == knot) {
                org.bukkit.event.player.PlayerUnleashEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, !player.getAbilities().instabuild);
                if (event.isCancelled()) {
                    die = false;
                    continue;
                }
                mob.dropLeash(true, event.isDropLeash());
            }
        }
        return die;
    }

// EntityEvents.knotUnleash @1.16.5
    /**
     * PlayerUnleashEntityEvent(柵の結び目を空の手で使い、結び目に繋がった生き物を外す)。{@code LeashFenceKnotEntity.interact} の
     * 結び目を消す分岐の前で呼ぶ。聞いているプラグインがあれば、Paper と同じく生き物ごとに出して外す。
     *
     * @return 結び目を消してよいか(取り消されたものがあれば false)
     */
    public static boolean knotUnleash(final net.minecraft.world.entity.decoration.LeashFenceKnotEntity knot,
                                      final java.util.List<? extends net.minecraft.world.entity.Mob> list,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return true;
        }

        boolean die = true;
        for (final net.minecraft.world.entity.Mob mob : list) {
            if (mob.isLeashed() && mob.getLeashHolder() == knot) {
                org.bukkit.event.player.PlayerUnleashEntityEvent event = org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerUnleashEntityEvent(mob, player, !player.abilities.instabuild);
                if (event.isCancelled()) {
                    die = false;
                    continue;
                }
                mob.dropLeash(true, event.isDropLeash());
            }
        }
        return die;
    }

// EntityEvents.knotUnleash @..1.16.4
    /**
     * PlayerUnleashEntityEvent(柵の結び目を空の手で使い、結び目に繋がった生き物を外す)。{@code LeashFenceKnotEntity.interact} の
     * 結び目を消す分岐の前で呼ぶ。聞いているプラグインがあれば、Paper と同じく生き物ごとに出して外す。
     *
     * @return 結び目を消してよいか(取り消されたものがあれば false)
     */
    public static boolean knotUnleash(final net.minecraft.world.entity.decoration.LeashFenceKnotEntity knot,
                                      final java.util.List<? extends net.minecraft.world.entity.Mob> list,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.InteractionHand hand) {
        if (!listening(org.bukkit.event.player.PlayerUnleashEntityEvent.getHandlerList())) {
            return true;
        }

        boolean die = true;
        for (final net.minecraft.world.entity.Mob mob : list) {
            if (mob.isLeashed() && mob.getLeashHolder() == knot) {
                if (org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerUnleashEntityEvent(mob, player).isCancelled()) {
                    die = false;
                    continue;
                }
                mob.dropLeash(true, !player.abilities.instabuild);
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

// EntityEvents.hangingHurt @1.20.4..1.20.6
    /**
     * HangingBreakEvent・HangingBreakByEntityEvent。{@code HangingEntity.hurt} で壊す前(Paper と同じ位置)。
     *
     * @return 壊してよいか
     */
    public static boolean hangingHurt(final net.minecraft.world.entity.decoration.HangingEntity hanging,
                                      final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.entity.Entity damager = (source.isIndirect() && source.getEntity() != null) ? source.getEntity() : source.getDirectEntity();
        org.bukkit.event.hanging.HangingBreakEvent event;
        if (damager != null) {
            event = new org.bukkit.event.hanging.HangingBreakByEntityEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), damager.getBukkitEntity(), source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.ENTITY);
        } else {
            event = new org.bukkit.event.hanging.HangingBreakEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.DEFAULT);
        }
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (hanging.isRemoved() || event.isCancelled()) {
            return false;
        }
        return true;
    }

// EntityEvents.hangingHurt @1.19.4..1.20.2
    /**
     * HangingBreakEvent・HangingBreakByEntityEvent。{@code HangingEntity.hurt} で壊す前(Paper と同じ位置)。
     *
     * @return 壊してよいか
     */
    public static boolean hangingHurt(final net.minecraft.world.entity.decoration.HangingEntity hanging,
                                      final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.entity.Entity damager = (source.isIndirect()) ? source.getEntity() : source.getDirectEntity();
        org.bukkit.event.hanging.HangingBreakEvent event;
        if (damager != null) {
            event = new org.bukkit.event.hanging.HangingBreakByEntityEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), damager.getBukkitEntity(), source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.ENTITY);
        } else {
            event = new org.bukkit.event.hanging.HangingBreakEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.DEFAULT);
        }
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (hanging.isRemoved() || event.isCancelled()) {
            return false;
        }
        return true;
    }

// EntityEvents.lightningCause @..1.15.2
    private static org.bukkit.event.weather.LightningStrikeEvent.Cause lightningCause;

// EntityEvents.lightningCause @..1.15.2
    /** 次の addGlobalEntity の落雷の理由を置く。 */
    public static void lightningCause(final org.bukkit.event.weather.LightningStrikeEvent.Cause cause) {
        lightningCause = cause;
    }

// EntityEvents.lightningStrike @..1.15.2
    /** {@code addGlobalEntity} の頭。理由が置かれていなければ UNKNOWN(Paper の strikeLightning(落雷) と同じ)。 */
    public static boolean lightningStrike(final net.minecraft.world.entity.Entity bolt) {
        final org.bukkit.event.weather.LightningStrikeEvent.Cause cause = lightningCause == null
                ? org.bukkit.event.weather.LightningStrikeEvent.Cause.UNKNOWN : lightningCause;
        lightningCause = null;

        return lightningStrike(bolt, cause);
    }
// @..1.19.3

    // ------------------------------------------------------------ 投げた物の持ち主
// @end

// EntityEvents.projectileOwner @..1.19.3
    /** {@code Entity.projectileSource}。Paper は持ち主を入れる行で一緒に入れる({@code Projectile.getShooter} が読む)。 */
    public static void projectileOwner(final net.minecraft.world.entity.Entity projectile, final net.minecraft.world.entity.Entity owner) {
        final org.bukkit.entity.Entity bukkit = owner == null ? null : owner.getBukkitEntity();

        projectile.projectileSource = bukkit instanceof org.bukkit.projectiles.ProjectileSource
                ? (org.bukkit.projectiles.ProjectileSource) bukkit : null;
    }

// EntityEvents.hangingHurt @1.17..1.19.3
    /**
     * HangingBreakEvent・HangingBreakByEntityEvent。{@code HangingEntity.hurt} で壊す前(Paper と同じ位置)。
     *
     * @return 壊してよいか
     */
    public static boolean hangingHurt(final net.minecraft.world.entity.decoration.HangingEntity hanging,
                                      final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.entity.Entity damager = (source instanceof net.minecraft.world.damagesource.IndirectEntityDamageSource) ? ((net.minecraft.world.damagesource.IndirectEntityDamageSource) source).getProximateDamageSource() : source.getEntity();
        org.bukkit.event.hanging.HangingBreakEvent event;
        if (damager != null) {
            event = new org.bukkit.event.hanging.HangingBreakByEntityEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), damager.getBukkitEntity(), source.isExplosion() ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.ENTITY);
        } else {
            event = new org.bukkit.event.hanging.HangingBreakEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), source.isExplosion() ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.DEFAULT);
        }
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (hanging.isRemoved() || event.isCancelled()) {
            return false;
        }
        return true;
    }

// EntityEvents.hangingHurt @1.14.4..1.16.5
    /**
     * HangingBreakEvent・HangingBreakByEntityEvent。{@code HangingEntity.hurt} で壊す前(Paper と同じ位置)。
     *
     * @return 壊してよいか
     */
    public static boolean hangingHurt(final net.minecraft.world.entity.decoration.HangingEntity hanging,
                                      final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        net.minecraft.world.entity.Entity damager = (source instanceof net.minecraft.world.damagesource.IndirectEntityDamageSource) ? ((net.minecraft.world.damagesource.IndirectEntityDamageSource) source).getProximateDamageSource() : source.getEntity();
        org.bukkit.event.hanging.HangingBreakEvent event;
        if (damager != null) {
            event = new org.bukkit.event.hanging.HangingBreakByEntityEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), damager.getBukkitEntity(), source.isExplosion() ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.ENTITY);
        } else {
            event = new org.bukkit.event.hanging.HangingBreakEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), source.isExplosion() ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.DEFAULT);
        }
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (hanging.removed || event.isCancelled()) {
            return false;
        }
        return true;
    }

// EntityEvents.hangingHurt @..1.14.3
    /**
     * HangingBreakEvent・HangingBreakByEntityEvent。{@code HangingEntity.hurt} で壊す前(Paper と同じ位置)。
     *
     * @return 壊してよいか
     */
    public static boolean hangingHurt(final net.minecraft.world.entity.decoration.HangingEntity hanging,
                                      final net.minecraft.world.damagesource.DamageSource source) {
        if (!listening(org.bukkit.event.hanging.HangingBreakEvent.getHandlerList())) {
            return true;
        }

        org.bukkit.event.hanging.HangingBreakEvent event = new org.bukkit.event.hanging.HangingBreakEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.DEFAULT);
        if (source.getEntity() != null) {
            event = new org.bukkit.event.hanging.HangingBreakByEntityEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), source.getEntity() == null ? null : source.getEntity().getBukkitEntity(), source.isExplosion() ? org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION : org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.ENTITY);
        } else if (source.isExplosion()) {
            event = new org.bukkit.event.hanging.HangingBreakEvent((org.bukkit.entity.Hanging) hanging.getBukkitEntity(), org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION);
        }
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (hanging.removed || event.isCancelled()) {
            return false;
        }
        return true;
    }

// EntityEvents.setTargetQuiet @..1.21.1
    /** {@code Mob.setTarget} を EntityTargetEvent を出さずに通す(Paper の fireEvent が false のとき)。 */
    public static void setTargetQuiet(final Mob mob, final LivingEntity target) {
        settingTarget = true;
        mob.setTarget(target);
        settingTarget = false;
    }
// @..1.14.2,1.14.4..

// @1.21.3..
    // ------------------------------------------------------------ トロッコの移動
// @end

// EntityEvents.cartX @1.21.3..
    private static double cartX;
// EntityEvents.cartY @1.21.3..
    private static double cartY;
// EntityEvents.cartZ @1.21.3..
    private static double cartZ;
// EntityEvents.cartYaw @1.21.3..
    private static float cartYaw;
// EntityEvents.cartPitch @1.21.3..
    private static float cartPitch;

// EntityEvents.cartTickBegin @1.21.3..
    /** VehicleMoveEvent の from。{@code AbstractMinecart.tick} の頭で控える。 */
    public static void cartTickBegin(final net.minecraft.world.entity.Entity cart) {
        cartX = cart.getX();
        cartY = cart.getY();
        cartZ = cart.getZ();
        cartYaw = cart.getYRot();
        cartPitch = cart.getXRot();
    }

// EntityEvents.cartTickEnd @1.21.3..
    /**
     * VehicleUpdateEvent と VehicleMoveEvent。{@code behavior.tick()} の直後(Paper と同じ位置)。
     *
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

// EntityEvents.firePos @1.21.3..
    /** {@code entityInside} で火に入った場所。Paper は効果と一緒に覚える(InsideBlockEffectApplier の RecordedEffect)。 */
    private static net.minecraft.core.BlockPos firePos;

// EntityEvents.firePos @1.21.3..
    public static void firePos(final net.minecraft.core.BlockPos pos) {
        firePos = pos.immutable();
    }

// EntityEvents.firePos @1.21.3..
    public static net.minecraft.core.BlockPos firePos() {
        return firePos;
    }

// EntityEvents.fireCombust @1.21.3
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

// EntityEvents.fireCombust @1.21.4..
    /**
     * EntityCombustByBlockEvent(火のブロック)。{@code igniteForSeconds(8.0F)} を囲む。
     * 取り消されたら Paper と同じく残り火の時間を 1 戻す。
     *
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
// @1.16.2..1.21.1
    // ------------------------------------------------------------ convertTo を通らない変身
// @end

// EntityEvents.transformDirect @1.16.2..1.21.1
    /**
     * EntityTransformEvent。キノコウシを刈る、村人が雷に打たれる、オタマジャクシが育つ。vanilla は {@code convertTo} を通らない。
     *
     * <p>読んだ位置: Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/npc/Villager.java(thunderHit)、MushroomCow.java(shear)、animal/frog/Tadpole.java(ageUp)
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

// EntityEvents.transformShear @1.16.2..1.21.1
    /**
     * EntityTransformEvent(SHEARED)。vanilla は牛の位置を決める前に元の個体を消すので、消す前に出す。
     * Paper は位置・体力・向き・名前・persistence・無敵を入れた牛を渡すので、vanilla がこのあと入れるのと同じ値を
     * 先に入れてから出す(vanilla があとで同じ値を入れ直すので結果は変わらない)。
     * {@code cow} が null のイベントは牛が消したあとで作られるので、見せるための牛を別に作る(プラグインが変えた分は残らない)。
     *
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
// @1.14.3,1.16.2..

// @end
    // ------------------------------------------------------------ ドラゴンの壁壊し

    /** {@link #dragonWallsPaper} が済ませたときの、checkWalls の戻り値(壁に当たったか)。 */
    private static boolean dragonHit;

// EntityEvents.dragonWallsPaper @26.1.1..
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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

// EntityEvents.dragonWallsPaper @1.21.11
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    if (!blockState.isAir() && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_TRANSPARENT)) {
                        if (level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING) && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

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

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DRAGON_BLOCK_BREAK, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @1.21.10
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    if (!blockState.isAir() && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_TRANSPARENT)) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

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

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DRAGON_BLOCK_BREAK, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @1.21.4..1.21.9
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    if (!blockState.isAir() && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_TRANSPARENT)) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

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

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(2008, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @1.21.3
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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
            final net.minecraft.world.level.ServerExplosion explosion = new net.minecraft.world.level.ServerExplosion((net.minecraft.server.level.ServerLevel) level, dragon, null, null, new net.minecraft.world.phys.Vec3(Double.NaN, Double.NaN, Double.NaN), Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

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

// EntityEvents.dragonWallsPaper @1.21..1.21.1
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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

// EntityEvents.dragonWallsPaper @1.20.4..1.20.6
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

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

// EntityEvents.dragonWallsPaper @1.20..1.20.2
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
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
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(level, dragon, null, null, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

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

// EntityEvents.dragonWallsPaper @1.19.4
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.Level level = dragon.level;
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    if (!blockState.isAir() && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_TRANSPARENT)) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

        if (blocks.isEmpty()) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = dragon.getBukkitEntity();
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(level, dragon, null, null, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(2008, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @1.19..1.19.3
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.Level level = dragon.level;
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    if (!blockState.isAir() && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_TRANSPARENT)) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

        if (blocks.isEmpty()) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = dragon.getBukkitEntity();
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(null, dragon, null, null, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(2008, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @1.17..1.18.2
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.Level level = dragon.level;
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    if (!blockState.isAir() && blockState.getMaterial() != net.minecraft.world.level.material.Material.FIRE) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !blockState.is(net.minecraft.tags.BlockTags.DRAGON_IMMUNE)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

        if (blocks.isEmpty()) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = dragon.getBukkitEntity();
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(null, dragon, null, null, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(2008, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @1.16.1..1.16.5
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.Level level = dragon.level;
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    net.minecraft.world.level.block.Block block = blockState.getBlock();
                    if (!blockState.isAir() && blockState.getMaterial() != net.minecraft.world.level.material.Material.FIRE) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !net.minecraft.tags.BlockTags.DRAGON_IMMUNE.contains(block)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

        if (blocks.isEmpty()) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = dragon.getBukkitEntity();
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(null, dragon, null, null, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(2008, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @1.14.3..1.15.2
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.Level level = dragon.level;
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    net.minecraft.world.level.block.Block block = blockState.getBlock();
                    if (!blockState.isAir() && blockState.getMaterial() != net.minecraft.world.level.material.Material.FIRE) {
                        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) && !net.minecraft.tags.BlockTags.DRAGON_IMMUNE.contains(block)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

        if (blocks.isEmpty()) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = dragon.getBukkitEntity();
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(null, dragon, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(2008, blockPos1, 0);

        return true;
    }

// EntityEvents.dragonWallsPaper @..1.14.2
    /**
     * EntityExplodeEvent。{@code EnderDragon.checkWalls} の vanilla のループの前。登録があれば、Paper のそのバージョンの checkWalls と同じく、
     * vanilla と同じ範囲と条件で壊す場所を集めてイベントを出し、blockList の順で壊し、粒子を出す。範囲・条件・粒子の行は
     * vanilla の checkWalls を写したもの。登録が無ければ何もしない。
     *
     *
     * @return 済ませたか(済ませたら checkWalls は {@link #dragonHit} を返して戻る)
     */
    public static boolean dragonWallsPaper(final net.minecraft.world.entity.boss.enderdragon.EnderDragon dragon,
                                           final net.minecraft.world.phys.AABB box) {
        if (!listening(org.bukkit.event.entity.EntityExplodeEvent.getHandlerList())) {
            return false;
        }

        final net.minecraft.world.level.Level level = dragon.level;
        final java.util.List<org.bukkit.block.Block> blocks = new java.util.ArrayList<>();
        boolean flag = false;
        int floor = net.minecraft.util.Mth.floor(box.minX);
        int floor1 = net.minecraft.util.Mth.floor(box.minY);
        int floor2 = net.minecraft.util.Mth.floor(box.minZ);
        int floor3 = net.minecraft.util.Mth.floor(box.maxX);
        int floor4 = net.minecraft.util.Mth.floor(box.maxY);
        int floor5 = net.minecraft.util.Mth.floor(box.maxZ);

        for (int i = floor; i <= floor3; i++) {
            for (int i1 = floor1; i1 <= floor4; i1++) {
                for (int i2 = floor2; i2 <= floor5; i2++) {
                    net.minecraft.core.BlockPos blockPos = new net.minecraft.core.BlockPos(i, i1, i2);
                    net.minecraft.world.level.block.state.BlockState blockState = level.getBlockState(blockPos);
                    net.minecraft.world.level.block.Block block = blockState.getBlock();
                    if (!blockState.isAir() && blockState.getMaterial() != net.minecraft.world.level.material.Material.FIRE) {
                        if (level.getGameRules().getBoolean("mobGriefing") && !net.minecraft.tags.BlockTags.DRAGON_IMMUNE.contains(block)) {
                            blocks.add(org.bukkit.craftbukkit.block.CraftBlock.at(level, blockPos));
                        } else {
                            flag = true;
                        }
                    }
                }
            }
        }

        dragonHit = flag;

        if (blocks.isEmpty()) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = dragon.getBukkitEntity();
        final org.bukkit.event.entity.EntityExplodeEvent event = new org.bukkit.event.entity.EntityExplodeEvent(bukkit, bukkit.getLocation(), blocks, 0F);

        bukkit.getServer().getPluginManager().callEvent(event);

        if (event.isCancelled()) {
            return true;
        }

        if (event.getYield() == 0F) {
            for (final org.bukkit.block.Block block : event.blockList()) {
                level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
            }
        } else {
            final net.minecraft.world.level.Explosion explosion = new net.minecraft.world.level.Explosion(null, dragon, Double.NaN, Double.NaN, Double.NaN, Float.NaN, true, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);

            for (final org.bukkit.block.Block block : event.blockList()) {
                if (dragonExplodeBlock(dragon, event, explosion, block)) {
                    level.removeBlock(new net.minecraft.core.BlockPos(block.getX(), block.getY(), block.getZ()), false);
                }
            }
        }

        net.minecraft.core.BlockPos blockPos1 = new net.minecraft.core.BlockPos(
            floor + dragon.getRandom().nextInt(floor3 - floor + 1),
            floor1 + dragon.getRandom().nextInt(floor4 - floor1 + 1),
            floor2 + dragon.getRandom().nextInt(floor5 - floor2 + 1)
        );
        level.levelEvent(2008, blockPos1, 0);

        return true;
    }

    /** {@link #dragonWallsPaper} が済ませたときの、checkWalls の戻り値(壁に当たったか)。 */
    public static boolean dragonHit() {
        return dragonHit;
    }

// EntityEvents.dragonExplodeBlock @26.1.1..26.3
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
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

// EntityEvents.dragonExplodeBlock @1.21.4..1.21.11
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.ServerExplosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level();
        org.bukkit.Material blockType = block.getType();
        if (blockType.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos pos = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity blockEntity = craftBlock.getNMS().hasBlockEntity() ? level.getBlockEntity(pos) : null;
            net.minecraft.world.level.storage.loot.LootParams.Builder builder = new net.minecraft.world.level.storage.loot.LootParams.Builder((net.minecraft.server.level.ServerLevel) level)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(pos))
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield())
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, blockEntity);
            craftBlock.getNMS().getDrops(builder).forEach((stack) -> {
                net.minecraft.world.level.block.Block.popResource(level, pos, stack);
            });
            craftBlock.getNMS().spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, pos, net.minecraft.world.item.ItemStack.EMPTY, false);
        }
        org.bukkit.block.Block tntBlock = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        if (!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getIndirectSourceEntity().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded((net.minecraft.server.level.ServerLevel) level, pos, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.21.3
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.ServerExplosion explosion, final org.bukkit.block.Block block) {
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
        nmsBlock.wasExploded((net.minecraft.server.level.ServerLevel) level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.20.4..1.21.1
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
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

// EntityEvents.dragonExplodeBlock @1.20..1.20.2
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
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
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getIndirectSourceEntity().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.19.3..1.19.4
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level;
        org.bukkit.Material blockId = block.getType();
        if (blockId.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = craftBlock.getNMS().hasBlockEntity() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootContext.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootContext.Builder((net.minecraft.server.level.ServerLevel) level)).withRandom(level.random).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(blockposition)).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            craftBlock.getNMS().getDrops(loottableinfo_builder).forEach((itemstack) -> {
                net.minecraft.world.level.block.Block.popResource(level, blockposition, itemstack);
            });
            craftBlock.getNMS().spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, blockposition, net.minecraft.world.item.ItemStack.EMPTY, false);
        }
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getIndirectSourceEntity().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.19..1.19.2
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level;
        org.bukkit.Material blockId = block.getType();
        if (blockId.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = craftBlock.getNMS().hasBlockEntity() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootContext.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootContext.Builder((net.minecraft.server.level.ServerLevel) level)).withRandom(level.random).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(blockposition)).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            craftBlock.getNMS().getDrops(loottableinfo_builder).forEach((itemstack) -> {
                net.minecraft.world.level.block.Block.popResource(level, blockposition, itemstack);
            });
            craftBlock.getNMS().spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, blockposition, net.minecraft.world.item.ItemStack.EMPTY, false);
        }
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getSourceMob().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.17..1.18.2
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level;
        org.bukkit.Material blockId = block.getType();
        if (blockId.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = craftBlock.getNMS().hasBlockEntity() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootContext.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootContext.Builder((net.minecraft.server.level.ServerLevel) level)).withRandom(level.random).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(blockposition)).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            craftBlock.getNMS().getDrops(loottableinfo_builder).forEach((itemstack) -> {
                net.minecraft.world.level.block.Block.popResource(level, blockposition, itemstack);
            });
            craftBlock.getNMS().spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, blockposition, net.minecraft.world.item.ItemStack.EMPTY);
        }
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getSourceMob().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.16.2..1.16.5
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level;
        org.bukkit.Material blockId = block.getType();
        if (blockId.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = nmsBlock.isEntityBlock() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootContext.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootContext.Builder((net.minecraft.server.level.ServerLevel) level)).withRandom(level.random).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(blockposition)).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            craftBlock.getNMS().getDrops(loottableinfo_builder).forEach((itemstack) -> {
                net.minecraft.world.level.block.Block.popResource(level, blockposition, itemstack);
            });
            craftBlock.getNMS().spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, blockposition, net.minecraft.world.item.ItemStack.EMPTY);
        }
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getSourceMob().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.15.2..1.16.1
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level;
        org.bukkit.Material blockId = block.getType();
        if (blockId.isAir()) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = nmsBlock.isEntityBlock() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootContext.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootContext.Builder((net.minecraft.server.level.ServerLevel) level)).withRandom(level.random).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_POS, blockposition).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            craftBlock.getNMS().getDrops(loottableinfo_builder).forEach((itemstack) -> {
                net.minecraft.world.level.block.Block.popResource(level, blockposition, itemstack);
            });
            craftBlock.getNMS().spawnAfterBreak(level, blockposition, net.minecraft.world.item.ItemStack.EMPTY);
        }
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getSourceMob().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @1.15..1.15.1
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level;
        org.bukkit.Material blockId = block.getType();
        if (blockId == org.bukkit.Material.AIR) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = nmsBlock.isEntityBlock() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootContext.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootContext.Builder((net.minecraft.server.level.ServerLevel) level)).withRandom(level.random).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_POS, blockposition).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            craftBlock.getNMS().getDrops(loottableinfo_builder).forEach((itemstack) -> {
                net.minecraft.world.level.block.Block.popResource(level, blockposition, itemstack);
            });
            craftBlock.getNMS().spawnAfterBreak(level, blockposition, net.minecraft.world.item.ItemStack.EMPTY);
        }
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getSourceMob().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @..1.14.4
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
     *
     * @return 壊してよいか
     */
    private static boolean dragonExplodeBlock(final Entity dragon, final org.bukkit.event.entity.EntityExplodeEvent event,
                                              final net.minecraft.world.level.Explosion explosion, final org.bukkit.block.Block block) {
        final net.minecraft.world.level.Level level = dragon.level;
        org.bukkit.Material blockId = block.getType();
        if (blockId == org.bukkit.Material.AIR) {
            return false;
        }
        org.bukkit.craftbukkit.block.CraftBlock craftBlock = ((org.bukkit.craftbukkit.block.CraftBlock) block);
        net.minecraft.core.BlockPos blockposition = craftBlock.getPosition();
        net.minecraft.world.level.block.Block nmsBlock = craftBlock.getNMS().getBlock();
        if (nmsBlock.dropFromExplosion(explosion)) {
            net.minecraft.world.level.block.entity.BlockEntity tileentity = nmsBlock.isEntityBlock() ? level.getBlockEntity(blockposition) : null;
            net.minecraft.world.level.storage.loot.LootContext.Builder loottableinfo_builder = (new net.minecraft.world.level.storage.loot.LootContext.Builder((net.minecraft.server.level.ServerLevel) level)).withRandom(level.random).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_POS, blockposition).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS, 1.0F / event.getYield()).withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY, tileentity);
            net.minecraft.world.level.block.Block.dropResources(craftBlock.getNMS(), loottableinfo_builder);
        }
        org.bukkit.block.Block tntBlock = level.getWorld().getBlockAt(blockposition.getX(), blockposition.getY(), blockposition.getZ());
        if(!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getSourceMob().getBukkitEntity()).callEvent()) {
            return false;
        }
        nmsBlock.wasExploded(level, blockposition, explosion);

        return true;
    }

// EntityEvents.dragonExplodeBlock @26.4.1..
    /**
     * 収率が 0 でないときの 1 ブロックの壊し方。Paper の checkWalls の、removeBlock の前までを写したもの。空気なら壊さない。
     * 爆発で落ちるブロックならルートテーブルを収率で引いて落とす。TNTPrimeEvent が取り消されたら壊さない。そのあと wasExploded。
     *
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
            state.spawnAfterBreak((net.minecraft.server.level.ServerLevel) level, pos, net.minecraft.world.item.ItemStack.EMPTY, false, null);
        }
        org.bukkit.block.Block tntBlock = org.bukkit.craftbukkit.block.CraftBlock.at(level, pos);
        if (!new com.destroystokyo.paper.event.block.TNTPrimeEvent(tntBlock, com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION, explosion.getIndirectSourceEntity().getBukkitEntity()).callEvent()) {
            return false;
        }
        block.wasExploded((net.minecraft.server.level.ServerLevel) level, pos, explosion);

        return true;
    }

// EntityEvents.entityJump @1.15.2..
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

// EntityEvents.effectTick @1.21.4..1.21.11
    /**
     * EntityEffectTickEvent。毎 tick の効果を掛ける直前(掛ける tick だけ)。Paper は vanilla の if の条件の真ん中に項を足す。
     *
     *
     * @return 掛けてよいか。取り消されたら false
     */
    public static boolean effectTick(final net.minecraft.world.effect.MobEffectInstance instance,
                                     final net.minecraft.world.entity.LivingEntity target, final int tickCount) {
        if (!listening(io.papermc.paper.event.entity.EntityEffectTickEvent.getHandlerList())
                || !instance.getEffect().value().shouldApplyEffectTickThisTick(tickCount, instance.getAmplifier())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityEffectTickEvent(target.getBukkitLivingEntity(),
                org.bukkit.craftbukkit.potion.CraftPotionEffectType.minecraftHolderToBukkit(instance.getEffect()),
                instance.getAmplifier()).callEvent();
    }
// @..1.21.1

    // ------------------------------------------------------------ 防具立ての EntityDeathEvent
// @end

// EntityEvents.armorStandDrops @1.20.2..1.21.1
    private static java.util.List<net.minecraft.world.entity.Entity.DefaultDrop> armorStandDrops;

// EntityEvents.armorStandDrops @..1.20.1
    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> armorStandDrops;
// EntityEvents.armorStandFired @..1.21.1
    private static net.minecraft.world.entity.decoration.ArmorStand armorStandFired;

// EntityEvents.armorStandBegin @..1.21.1
    /** {@code brokenByPlayer} で本体を落とす前と {@code brokenByAnything} の頭。落とし物を控え始める(2 度目は何もしない)。 */
    public static void armorStandBegin() {
        if (armorStandDrops == null) {
            armorStandDrops = ShifuEvents.beginDeathDrops();
        }
    }

// EntityEvents.armorStandDeath @1.20.6..1.21.1
    /**
     * EntityDeathEvent(防具立てが壊れた)。{@code brokenByAnything} の末尾。控えた落とし物を載せて出す。
     * 取り消しは {@code LivingEntity} の死亡と同じく効かない(落とし物は出て、{@code kill} も進む)。
     *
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

// EntityEvents.armorStandDeath @1.20.2..1.20.5
    /**
     * EntityDeathEvent(防具立てが壊れた)。{@code brokenByAnything} の末尾。控えた落とし物を載せて出す。
     * 取り消しは {@code LivingEntity} の死亡と同じく効かない(落とし物は出て、{@code kill} も進む)。
     *
     */
    public static void armorStandDeath(final net.minecraft.world.entity.decoration.ArmorStand stand,
                                       final net.minecraft.world.damagesource.DamageSource source) {
        final java.util.List<net.minecraft.world.entity.Entity.DefaultDrop> drops = armorStandDrops;
        armorStandDrops = null;

        if (drops == null) {
            return;
        }

        armorStandFired = stand;
        ShifuEvents.entityDeath(stand, drops);
    }

// EntityEvents.armorStandDeath @..1.20.1
    /**
     * EntityDeathEvent(防具立てが壊れた)。{@code brokenByAnything} の末尾。控えた落とし物を載せて出す。
     * 取り消しは {@code LivingEntity} の死亡と同じく効かない(落とし物は出て、{@code kill} も進む)。
     *
     */
    public static void armorStandDeath(final net.minecraft.world.entity.decoration.ArmorStand stand,
                                       final net.minecraft.world.damagesource.DamageSource source) {
        final java.util.List<net.minecraft.world.entity.item.ItemEntity> drops = armorStandDrops;
        armorStandDrops = null;

        if (drops == null) {
            return;
        }

        armorStandFired = stand;
        ShifuEvents.entityDeath(stand, drops);
    }

// EntityEvents.armorStandKill @1.20.6..1.21.1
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

// EntityEvents.armorStandKill @..1.20.5
    /**
     * EntityDeathEvent(壊れずに消える {@code ArmorStand.kill})。直前に {@link #armorStandDeath} が出していれば出さない。
     *
     * @return 消してよいか
     */
    public static boolean armorStandKill(final net.minecraft.world.entity.decoration.ArmorStand stand) {
        if (armorStandFired == stand) {
            armorStandFired = null;

            return true;
        }

        if (!listening(EntityDeathEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityDeathEvent(stand).isCancelled();
    }

// EntityEvents.armorStandSourceFor @1.20.6..1.21.1
    private static net.minecraft.world.entity.decoration.ArmorStand armorStandSourceFor;
// EntityEvents.armorStandSource @1.20.6..1.21.1
    private static net.minecraft.world.damagesource.DamageSource armorStandSource;

// EntityEvents.armorStandSource @1.20.6..1.21.1
    /**
     * {@code ArmorStand.hurt} の BYPASSES_INVULNERABILITY(奈落・/kill)と creative のプレイヤーの経路で、{@code kill} の直前。
     * 次の {@link #armorStandKill} が EntityDeathEvent に載せる被害の元を控える。Paper はこの 2 か所で
     * {@code kill(source)} を呼び、その元でイベントを出す(ほかの経路は壊れたときに出し済みで、kill では出さない)。
     *
     */
    public static void armorStandSource(final net.minecraft.world.entity.decoration.ArmorStand stand,
                                        final net.minecraft.world.damagesource.DamageSource source) {
        if (listening(EntityDeathEvent.getHandlerList())) {
            armorStandSourceFor = stand;
            armorStandSource = source;
        }
    }

// EntityEvents.dragonKill @1.20.6..1.21.1
    /**
     * EntityDeathEvent(エンダードラゴンを kill で消す)。{@code EnderDragon.kill} の頭。取り消されたら消さない(Paper と同じ)。
     *
     *
     * @return 消してよいか
     */
    public static boolean dragonKill(final net.minecraft.world.entity.LivingEntity dragon) {
        if (!listening(EntityDeathEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityDeathEvent(dragon, dragon.damageSources().genericKill()).isCancelled();
    }

// EntityEvents.dragonKill @1.20.1..1.20.5
    /**
     * EntityDeathEvent(エンダードラゴンを kill で消す)。{@code EnderDragon.kill} の頭。取り消されたら消さない(Paper と同じ)。
     *
     *
     * @return 消してよいか
     */
    public static boolean dragonKill(final net.minecraft.world.entity.LivingEntity dragon) {
        if (!listening(EntityDeathEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityDeathEvent(dragon).isCancelled();
    }

// EntityEvents.golemAbort @1.16.5..1.18.2
    /** 直前の {@link #golemPreSpawn} が湧きをやめさせたか(PreCreatureSpawnEvent.shouldAbortSpawn)。 */
    private static boolean golemAbort;

// EntityEvents.golemPreSpawn @1.16.5..1.18.2
    /**
     * PreCreatureSpawnEvent(村人が鉄ゴーレムを呼ぶ。理由は VILLAGE_DEFENSE)。ゴーレムを作る前。
     * 湧きをやめさせたときは、Paper と同じく村人にゴーレムを見たことにして、しばらく呼ばせない。
     *
     *
     * @return 作ってよいか。false のときは {@link #golemAbort()} で、この村人の呼び出しをやめるかを見る
     */
    public static boolean golemPreSpawn(final net.minecraft.world.entity.npc.Villager villager,
                                        final net.minecraft.server.level.ServerLevel level, final net.minecraft.core.BlockPos pos) {
        golemAbort = false;
        if (!listening(com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent.getHandlerList())) {
            return true;
        }

        final com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent event = new com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent(
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()), org.bukkit.entity.EntityType.IRON_GOLEM,
                org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.VILLAGE_DEFENSE);
        if (event.callEvent()) {
            return true;
        }

        if (event.shouldAbortSpawn()) {
            net.minecraft.world.entity.ai.sensing.GolemSensor.golemDetected(villager);
            golemAbort = true;
        }

        return false;
    }

// EntityEvents.golemAbort @1.16.5..1.18.2
    public static boolean golemAbort() {
        return golemAbort;
    }

// EntityEvents.giftCat @1.16.5..
    /** 朝の贈り物を渡している猫。この間に addFreshEntity へ来た品で EntityDropItemEvent を出す。登録が無ければ null。 */
    private static Entity giftCat;

// EntityEvents.giftBegin @1.16.5..
    /** 猫が朝の贈り物を渡す直前。 */
    public static void giftBegin(final Entity cat) {
        giftCat = listening(org.bukkit.event.entity.EntityDropItemEvent.getHandlerList()) ? cat : null;
    }

// EntityEvents.giftEnd @1.16.5..
    /** 猫が朝の贈り物を渡し終えた直後。 */
    public static void giftEnd() {
        giftCat = null;
    }

// EntityEvents.giftCancelled @1.16.5..1.21.3
    /**
     * EntityDropItemEvent(猫の朝の贈り物)。贈り物を渡している間に addFreshEntity の入口へ来た品で出す。
     * Paper は品の ItemEntity を作ってから出し、取り消されたら足さない。vanilla は品を作るのと足すのが 1 つの文なので、入口で出す。
     *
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

// EntityEvents.giftCancelled @1.21.4..1.21.10
    /**
     * EntityDropItemEvent(猫の朝の贈り物)。贈り物を渡している間に addFreshEntity の入口へ来た品で出す。
     * Paper は品の ItemEntity を作ってから出し、取り消されたら足さない。vanilla は品を作るのと足すのが 1 つの文なので、入口で出す。
     *
     * <p>読んだ位置: paper-server/patches/sources/net/minecraft/world/entity/animal/Cat.java.patch(giveMorningGift)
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

// EntityEvents.giftCancelled @1.21.11..
    /**
     * EntityDropItemEvent(猫の朝の贈り物)。贈り物を渡している間に addFreshEntity の入口へ来た品で出す。
     * Paper は品の ItemEntity を作ってから出し、取り消されたら足さない。vanilla は品を作るのと足すのが 1 つの文なので、入口で出す。
     *
     * <p>読んだ位置: paper-server/patches/sources/net/minecraft/world/entity/animal/feline/Cat.java.patch(giveMorningGift)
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

// EntityEvents.doorOpener @..1.14.3
    /** 扉を開ける村人。このバージョンの vanilla は扉を開けるメソッドに村人を渡さない(Paper は署名に足して渡す)。 */
    private static Entity doorOpener;

// EntityEvents.doorOpenerBegin @..1.14.3
    /** 扉を開ける前に、開ける村人を置く。 */
    public static void doorOpenerBegin(final Entity entity) {
        doorOpener = entity;
    }

// EntityEvents.doorOpenerEnd @..1.14.3
    /** 扉を開け終えたら外す。 */
    public static void doorOpenerEnd() {
        doorOpener = null;
    }

// EntityEvents.doorInteract @..1.14.3
    /**
     * EntityInteractEvent(村人などが扉を開ける。InteractWithDoor)。開ける村人は {@link #doorOpenerBegin} で置いたもの。
     *
     *
     * @return 開けてよいか
     */
    public static boolean doorInteract(final net.minecraft.core.BlockPos pos) {
        if (doorOpener == null || !listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.entity.Entity bukkit = doorOpener.getBukkitEntity();

        return new org.bukkit.event.entity.EntityInteractEvent(bukkit, bukkit.getWorld().getBlockAt(pos.getX(), pos.getY(), pos.getZ()))
                .callEvent();
    }
}
