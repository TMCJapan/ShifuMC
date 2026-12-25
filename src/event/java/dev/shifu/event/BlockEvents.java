// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
// @1.20.2..
import net.minecraft.core.dispenser.BlockSource;
// @..1.20.1
import net.minecraft.core.BlockSource;
// @end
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
// @1.17.1..
import org.bukkit.craftbukkit.block.CraftBlockStates;
// @end
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftVector;

// dev.shifu.event.BlockEvents @..1.21.1,1.21.5..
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
// dev.shifu.event.BlockEvents @1.21.3..1.21.4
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
 * (火の {@link #fireSource} など)。
 */
public final class BlockEvents {
    private BlockEvents() {
    }

    private static boolean listening(final org.bukkit.event.HandlerList handlers) {
        return ShifuEvents.listening(handlers);
    }

// BlockEvents.lootGenerate @1.15.2..1.21.1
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

// BlockEvents.combustByBlock @1.20..1.21.1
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

// BlockEvents.combustByBlock @1.14.3..1.19.4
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

// BlockEvents.combustByBlock @..1.14.2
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

        entity.remainingFireTicks--; // 1.14.2 の Entity に火の時間の getter / setter は無い

        return false;
    }

    private static org.bukkit.block.Block bukkit(final LevelAccessor level, final BlockPos pos) {
        return CraftBlock.at(level, pos);
    }

    // ------------------------------------------------------------ ディスペンサー

// BlockEvents.lootGenerate @1.21.3..1.21.11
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

// BlockEvents.failedDispense @1.16.4..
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

// BlockEvents.preDispense @1.16.5..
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

// BlockEvents.dispenseItem @26.3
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

// BlockEvents.dispenseItem @1.21.5..26.2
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

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(itemEntity.getItem());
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

// BlockEvents.dispenseItem @1.21.3..1.21.4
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

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(itemEntity.getItem());
        final org.bukkit.event.block.BlockDispenseEvent event = new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(level, source.pos()), craftItem.clone(), CraftVector.toBukkit(itemEntity.getDeltaMovement()));

        if (!event.callEvent()) {
            // Paper と同じく、取り出した 1 個を戻す
            remaining.grow(1);

            return false;
        }

        itemEntity.setItem(CraftItemStack.asNMSCopy(event.getItem()));
        itemEntity.setDeltaMovement(CraftVector.toNMS(event.getVelocity()));

        return true;
    }

// BlockEvents.dispense @26.3..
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


// BlockEvents.dispense @1.20.2..1.21.1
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

// BlockEvents.dispense @1.21.3..26.2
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


// BlockEvents.dispense @1.20..1.20.1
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
                bukkit(source.getLevel(), source.getPos()), craftItem.clone(), CraftVector.toBukkit(velocity)).callEvent(); // 1.20.1 の BlockSource は interface(record は 1.20.2 から)
    }


// BlockEvents.dispense @1.19.3..1.19.4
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
                bukkit(source.getLevel(), source.getPos()), craftItem.clone(), CraftVector.toBukkit(velocity)).callEvent();
    }


// BlockEvents.one @..1.18.2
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


// BlockEvents.one @1.19..1.19.2
    /**
     * 1 個だけの写し。1.19.1 の {@code ItemStack} に {@code copyWithCount} は無い。
     * Paper は {@code split(1)} で元を減らしているが、ここは vanilla の行が続くので減らさない。
     */
    private static ItemStack one(final ItemStack stack) {
        final ItemStack copy = stack.copy();
        copy.setCount(1);

        return copy;
    }

// BlockEvents.dispense @..1.18.2
    public static boolean dispense(final BlockSource source, final ItemStack dispensed, final Vec3 velocity) {
        if (!listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return true;
        }

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(dispensed.isDamageableItem() ? dispensed : one(dispensed));

        return new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(source.getLevel(), source.getPos()), craftItem.clone(), CraftVector.toBukkit(velocity)).callEvent();
    }

// BlockEvents.dispense @1.19..1.19.2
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

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(dispensed.isDamageableItem() ? dispensed : one(dispensed));

        return new org.bukkit.event.block.BlockDispenseEvent(
                bukkit(source.getLevel(), source.getPos()), craftItem.clone(), CraftVector.toBukkit(velocity)).callEvent();
    }

// BlockEvents.dispense @1.16.1..
    /** 位置を渡すメソッド。 */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed, final BlockPos to) {
        return dispense(source, dispensed, Vec3.atLowerCornerOf(to));
    }

// BlockEvents.dispense @..1.15.2
    /** 位置を渡すメソッド。 */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed, final BlockPos to) {
        return dispense(source, dispensed, new Vec3(to.getX(), to.getY(), to.getZ()));
    }

    /** 速度も位置も取らないメソッド。 */
    public static boolean dispense(final BlockSource source, final ItemStack dispensed) {
        return dispense(source, dispensed, Vec3.ZERO);
    }

// BlockEvents.dispenseArmor @26.3..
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

// BlockEvents.shearByBlock @26.3..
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

// BlockEvents.dispenseChest @1.21.3..1.21.10
    /**
     * BlockDispenseArmorEvent(荷馬にチェスト)。1.21.10 の vanilla は手懐けているかとチェストを入れるのが 1 つの if で、
     * 差し込みの条件に vanilla の項は書けないので、手懐けていないときはここで発火せずに通す(vanilla の if がそのまま外れる)。
     *
     * @return 進めてよいか
     */
    public static boolean dispenseChest(final BlockSource source, final ItemStack dispensed,
                                        final net.minecraft.world.entity.animal.horse.AbstractChestedHorse horse) {
        return !horse.isTamed() || dispenseArmor(source, dispensed, horse);
    }

// BlockEvents.dispenseArmor @1.21.3..26.2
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

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(dispensed.isDamageableItem() ? dispensed : dispensed.copyWithCount(1));

        return new org.bukkit.event.block.BlockDispenseArmorEvent(
                bukkit(source.level(), source.pos()), craftItem.clone(),
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) target.getBukkitEntity()).callEvent();
    }


// BlockEvents.shearByBlock @1.20.4..1.21.1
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

// BlockEvents.shearByBlock @1.21.3..26.2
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


// BlockEvents.shearByBlock @1.20..1.20.2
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
                CraftItemStack.asCraftMirror(tool)).isCancelled(); // 1.20.2 のイベントは落とし物を持たない
    }



// BlockEvents.shearByBlock @1.16.1..1.19.4
    /**
     * BlockShearEntityEvent。ディスペンサーのハサミが生き物を刈る直前。
     *
     * <p>効かないもの: 落とし物の差し替え(vanilla の {@code shear} が自分で落とす)。
     * 1.19.4 のイベントは落とし物を持たない。
     *
     * @return 刈ってよいか
     */
    public static boolean shearByBlock(final ServerLevel level, final BlockPos dispenser, final Entity entity, final ItemStack tool) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callBlockShearEntityEvent(entity, bukkit(level, dispenser),
                CraftItemStack.asCraftMirror(tool)).isCancelled();
    }



// BlockEvents.shearByBlock @..1.15.2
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

// BlockEvents.shearingDispenser @1.16.1..1.21.1
    /**
     * ディスペンサーのハサミの側で、刈る生き物の位置は分かるがディスペンサーの位置と
     * 使った道具が分からないので置く。1.20.6 の {@code tryShearLivingEntity} は
     * 位置しか受け取らない(Paper は引数を 2 つ増やしている)。
     */
    private static BlockPos shearingDispenser;

// BlockEvents.shearingDispenser @1.21.3..
    /** ディスペンサーのハサミの側で、刈る生き物の位置は分かるがディスペンサーの位置が分からないので置く。 */
    private static BlockPos shearingDispenser;

// BlockEvents.shearing @1.21.3..
    public static void shearing(final BlockSource source) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return;
        }

        shearingDispenser = source.pos();
    }

// BlockEvents.shearingDispenser @1.21.3..
    public static BlockPos shearingDispenser(final BlockPos fallback) {
        final BlockPos at = shearingDispenser;
        shearingDispenser = null;

        return at == null ? fallback : at;
    }
// BlockEvents.shearingTool @1.16.1..1.21.1
    private static ItemStack shearingTool;

// BlockEvents.shearing @1.20.2..1.21.1
    public static void shearing(final BlockSource source, final ItemStack tool) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return;
        }

        shearingDispenser = source.pos();
        shearingTool = tool;
    }

// BlockEvents.shearing @1.16.1..1.20.1
    public static void shearing(final BlockSource source, final ItemStack tool) {
        if (!listening(org.bukkit.event.block.BlockShearEntityEvent.getHandlerList())) {
            return;
        }

        shearingDispenser = source.getPos();
        shearingTool = tool;
    }

// BlockEvents.shearingDispenser @1.16.1..1.21.1
    public static BlockPos shearingDispenser(final BlockPos fallback) {
        return shearingDispenser == null ? fallback : shearingDispenser;
    }

// BlockEvents.shearingTool @1.16.1..1.21.1
    public static ItemStack shearingTool(final ItemStack fallback) {
        return shearingTool == null ? fallback : shearingTool;
    }

// BlockEvents.projectileSource @1.20.2..
    /**
     * {@code Entity.projectileSource}({@code Projectile.getShooter} が読む)。ディスペンサーが撃った投射物の撃ち手を
     * そのディスペンサーにする。Paper はディスペンサーの挙動の中で {@code CraftBlockProjectileSource} を入れている。
     * イベントではなくフィールドなので、プラグインが 1 つでもあれば登録が無くても入れる(getShooter はイベントの外でも読める)。
     * プラグインが無ければ読む者がいないので作らない。
     */
    public static void projectileSource(final net.minecraft.world.entity.Entity projectile, final BlockSource source) {
        if (org.bukkit.Bukkit.getPluginManager().getPlugins().length == 0) {
            return;
        }

        projectile.projectileSource = new org.bukkit.craftbukkit.projectiles.CraftBlockProjectileSource(source.blockEntity());
    }

// BlockEvents.projectileSource @..1.15.2
    /**
     * ディスペンサーのハサミの側で、刈る生き物の位置は分かるがディスペンサーの位置と
     * 使った道具が分からないので置く。1.20.6 の {@code tryShearLivingEntity} は
     * 位置しか受け取らない(Paper は引数を 2 つ増やしている)。
     */
    /**
     * {@code Entity.projectileSource}({@code Projectile.getShooter} が読む)。ディスペンサーが撃った投射物の撃ち手を
     * そのディスペンサーにする。Paper はディスペンサーの挙動の中で {@code CraftBlockProjectileSource} を入れている。
     * イベントではなくフィールドなので、プラグインが 1 つでもあれば登録が無くても入れる(getShooter はイベントの外でも読める)。
     * プラグインが無ければ読む者がいないので作らない。
     */
    public static void projectileSource(final net.minecraft.world.entity.Entity projectile, final BlockSource source) {
        if (org.bukkit.Bukkit.getPluginManager().getPlugins().length == 0) {
            return;
        }

        projectile.projectileSource = new org.bukkit.craftbukkit.projectiles.CraftBlockProjectileSource((net.minecraft.world.level.block.entity.DispenserBlockEntity) source.getEntity());
    }

// BlockEvents.projectileSource @1.16.1..1.20.1
    /**
     * {@code Entity.projectileSource}({@code Projectile.getShooter} が読む)。ディスペンサーが撃った投射物の撃ち手を
     * そのディスペンサーにする。Paper はディスペンサーの挙動の中で {@code CraftBlockProjectileSource} を入れている。
     * イベントではなくフィールドなので、プラグインが 1 つでもあれば登録が無くても入れる(getShooter はイベントの外でも読める)。
     * プラグインが無ければ読む者がいないので作らない。
     */
    public static void projectileSource(final net.minecraft.world.entity.Entity projectile, final BlockSource source) {
        if (org.bukkit.Bukkit.getPluginManager().getPlugins().length == 0) {
            return;
        }

        projectile.projectileSource = new org.bukkit.craftbukkit.projectiles.CraftBlockProjectileSource((net.minecraft.world.level.block.entity.DispenserBlockEntity) source.getEntity());
    }

// BlockEvents.projectileDispenser @..1.16.5,1.21.3..
    /** {@link #dispensingProjectile} が置いたディスペンサー。{@link #dispensedProjectile} が取り出す。 */
    private static BlockSource projectileDispenser;

// BlockEvents.dispensingProjectile @..1.16.5
    /**
     * 投射物が局所変数に無い所で、作って世界に足す文の直前にディスペンサーを置く
     * (小さい火の玉は {@code addFreshEntity} の引数の中で作る)
     */
    public static void dispensingProjectile(final BlockSource source) {
        projectileDispenser = source;
    }

// BlockEvents.dispensingProjectile @1.21.3..
    /**
     * 投射物が局所変数に無い所で、作って世界に足す文の直前にディスペンサーを置く
     * ({@code ProjectileDispenseBehavior} は {@code Projectile.spawnProjectileUsingShoot} の中で撃って足す)
     */
    public static void dispensingProjectile(final BlockSource source) {
        projectileDispenser = source;
    }

// BlockEvents.dispensedProjectile @..1.16.5,26.3..
    /** {@link #dispensingProjectile} で置いたディスペンサーを取り出して、投射物の撃ち手にする。置かれていなければ何もしない。 */
    public static void dispensedProjectile(final net.minecraft.world.entity.Entity projectile) {
        final BlockSource source = projectileDispenser;

        if (source == null) {
            return;
        }

        projectileDispenser = null;
        projectileSource(projectile, source);
    }

// BlockEvents.spawningProjectile @1.21.3..26.2
    /** {@link #dispensedProjectile} が控えた投射物と、そのディスペンサー。{@link #dispensedProjectileSpawned} が使う。 */
    private static net.minecraft.world.entity.Entity spawningProjectile;
// BlockEvents.spawningDispenser @1.21.3..26.2
    private static BlockSource spawningDispenser;

// BlockEvents.dispensedProjectile @1.21.3..26.2
    /**
     * {@code Projectile.spawnProjectile} の {@code addFreshEntity} の直前。{@link #dispensingProjectile} で置いたディスペンサーを
     * 取り出し、この投射物のものとして控える。撃ち手は {@link #dispensedProjectileSpawned} で入れる。
     * 置かれていなければ何もしない。
     */
    public static void dispensedProjectile(final net.minecraft.world.entity.Entity projectile) {
        final BlockSource source = projectileDispenser;

        if (source == null) {
            return;
        }

        projectileDispenser = null;
        spawningProjectile = projectile;
        spawningDispenser = source;
    }

// BlockEvents.dispensedProjectileSpawned @1.21.3..26.2
    /**
     * {@code Projectile.spawnProjectile} の {@code applyOnProjectileSpawned} の直後。控えた投射物と同じ物なら、
     * 控えたディスペンサーを撃ち手にする。違えば何もしない。Paper と同じく、{@code spawnProjectileUsingShoot} の中の
     * 処理が済んでから入れる。
     */
    public static void dispensedProjectileSpawned(final net.minecraft.world.entity.Entity projectile) {
        if (spawningProjectile != projectile) {
            return;
        }

        final BlockSource source = spawningDispenser;
        spawningProjectile = null;
        spawningDispenser = null;
        projectileSource(projectile, source);
    }

    // ------------------------------------------------------------ 中に入った・踏んだ・触れた

// BlockEvents.insideBlock @1.21.3..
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

// BlockEvents.physicalInteract @1.21.3..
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



// BlockEvents.listeningPhysical @..1.21.1
    private static boolean listeningPhysical() {
        return listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())
                || listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList());
    }

// BlockEvents.listeningPhysical @1.21.3..
    private static boolean listeningPhysical() {
        return listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())
                || listening(org.bukkit.event.entity.EntityInteractEvent.getHandlerList());
    }

// BlockEvents.pressurePlateCount @1.21.3..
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


// BlockEvents.listeningPressurePlate @..1.21.1
    /** 感圧板の側で、登録があるときだけ生き物の一覧を取るための判定。 */
    public static boolean listeningPressurePlate() {
        return listeningPhysical();
    }

// BlockEvents.listeningPressurePlate @1.21.3..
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

// BlockEvents.oreLight @1.20.1..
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

// BlockEvents.oreLight @..1.20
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

// BlockEvents.entityChangeBlock @1.20.1..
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

// BlockEvents.entityChangeBlock @..1.20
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

// BlockEvents.griefEatPlant @1.21.11..
    /**
     * 羊などが草(背の高い草)を食べる。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefEatPlant @1.21.3..1.21.10
    /**
     * 羊などが草(背の高い草)を食べる。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefEatPlant(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, level.getBlockState(pos).getFluidState().createLegacyBlock(), true)) {
            level.destroyBlock(pos, false);
        }
    }

// BlockEvents.griefEatPlant @1.20.1..1.21.1
    /**
     * 羊などが草(背の高い草)を食べる。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefEatPlant @1.14.3..1.20
    /**
     * 羊などが草(背の高い草)を食べる。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefEatPlant @..1.14.2
    /**
     * 羊などが草(背の高い草)を食べる。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefEatPlant(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean("mobGriefing")) {
            return;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true).isCancelled()) {
            level.destroyBlock(pos, false);
        }
    }

// BlockEvents.griefEatGrass @26.3..
    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefEatGrass @1.21.11..26.2
    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefEatGrass(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), true)) {
            level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, pos, net.minecraft.world.level.block.Block.getId(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

// BlockEvents.griefEatGrass @1.21.10
    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefEatGrass(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), true)) {
            level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, pos, net.minecraft.world.level.block.Block.getId(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

// BlockEvents.griefEatGrass @1.21.3..1.21.9
    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefEatGrass(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), true)) {
            level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
        }
    }

// BlockEvents.griefEatGrass @1.20.1..1.21.1
    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefEatGrass @1.14.3..1.20
    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefEatGrass @..1.14.2
    /**
     * 羊などが草ブロックを食べて土にする。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefEatGrass(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean("mobGriefing")) {
            return;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), true).isCancelled()) {
            level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
        }
    }

// BlockEvents.griefCrop @1.21.11..
    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefCrop @1.21.3..1.21.10
    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefCrop(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || ((net.minecraft.server.level.ServerLevel) level).getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || !(entity instanceof net.minecraft.world.entity.monster.Ravager)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true)) {
            level.destroyBlock(pos, true, entity);
        }
    }

// BlockEvents.griefCrop @1.20.1..1.21.1
    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefCrop @1.15..1.20
    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefCrop @1.14.4
    /**
     * ラヴェジャーが作物を踏み壊す。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefCrop(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || !(entity instanceof net.minecraft.world.entity.monster.Ravager)) {
            return;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true).isCancelled()) {
            level.destroyBlock(pos, true);
        }
    }

// BlockEvents.griefSnow @1.21.11..
    /**
     * 燃えている mob が粉雪を溶かす。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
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

// BlockEvents.griefSnow @1.21.5..1.21.10
    /**
     * 燃えている mob が粉雪を溶かす。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     *
     */
    public static void griefSnow(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || !(level instanceof net.minecraft.server.level.ServerLevel) || ((net.minecraft.server.level.ServerLevel) level).getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || entity instanceof net.minecraft.world.entity.player.Player || !entity.isOnFire() || !entity.mayInteract((net.minecraft.server.level.ServerLevel) level, pos)) {
            return;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true)) {
            level.destroyBlock(pos, false);
        }
    }

// BlockEvents.griefSnow @1.21.3..1.21.4
    /**
     * 燃えている mob が粉雪を溶かす。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     * 取り消されたままなら、Paper と同じく火を消す前に戻らせる。
     *
     * @return vanilla を続けるか
     *
     */
    public static boolean griefSnow(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || !(level instanceof net.minecraft.server.level.ServerLevel) || ((net.minecraft.server.level.ServerLevel) level).getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || entity instanceof net.minecraft.world.entity.player.Player || !entity.isOnFire() || !entity.mayInteract((net.minecraft.server.level.ServerLevel) level, pos)) {
            return true;
        }

        if (CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true)) {
            level.destroyBlock(pos, false);
            return true;
        }

        return false;
    }

// BlockEvents.griefSnow @1.20.1..1.21.1
    /**
     * 燃えている mob が粉雪を溶かす。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     * 取り消されたままなら、Paper と同じく火を消す前に戻らせる。
     *
     * @return vanilla を続けるか
     *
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

// BlockEvents.griefSnow @1.17..1.20
    /**
     * 燃えている mob が粉雪を溶かす。mobGriefing が false のとき、登録があれば取り消した状態の EntityChangeBlockEvent を出し、
     * プラグインが取り消しを外せば mobGriefing が true のときと同じことをする(Paper と同じ)。登録が無ければ何もしない。
     * 取り消されたままなら、Paper と同じく火を消す前に戻らせる。
     *
     * @return vanilla を続けるか
     *
     */
    public static boolean griefSnow(final Entity entity, final net.minecraft.world.level.Level level, final BlockPos pos) {
        if (!listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING) || entity instanceof net.minecraft.world.entity.player.Player || !entity.isOnFire() || !entity.mayInteract(level, pos)) {
            return true;
        }

        if (!CraftEventFactory.callEntityChangeBlockEvent(entity, pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), true).isCancelled()) {
            level.destroyBlock(pos, false);
            return true;
        }

        return false;
    }

// BlockEvents.shovelChange @1.19.2..26.2
    /**
     * シャベルで道を作るとき(EntityChangeBlockEvent)。音の前で出す。Paper は音をイベントのあとへ回すので、
     * 取り消されたら鳴らない。クライアント側では出さない(Paper も !level.isClientSide の中)。
     *
     *
     * @return 進んでよいか
     */
    public static boolean shovelChange(final net.minecraft.world.level.Level level, final Entity player,
                                       final BlockPos pos, final BlockState newState) {
        return level.isClientSide() || entityChangeBlock(player, pos, newState);
    }

// BlockEvents.shovelDowse @1.19.2..26.2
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

// BlockEvents.cakeEat @1.21.3..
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

// BlockEvents.combustByBlock @1.21.3..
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

// BlockEvents.glowBerryPickListening @1.16.1..1.19.3
    /**
     * 光る液果を摘むときに出す 2 つ(EntityChangeBlockEvent と PlayerHarvestBlockEvent)の
     * どちらかに登録があるか。{@code CaveVinesBlock} / {@code CaveVinesPlantBlock} の {@code use} で、
     * 実が生っているかを見る前に呼ぶ。
     */
    public static boolean glowBerryPickListening() {
        return listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                || listening(org.bukkit.event.player.PlayerHarvestBlockEvent.getHandlerList());
    }
// @..1.21.1


// @end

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

// BlockEvents.iceMelt @1.21.11..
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

// BlockEvents.iceMelt @1.21.3..1.21.10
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


// BlockEvents.listeningForm @..1.21.1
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

// BlockEvents.listeningForm @1.21.3..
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

// BlockEvents.formReturn @26.1.1..
    public static boolean formReturn(final LevelAccessor level, final BlockPos pos, final BlockState newState) {
        if (!(level instanceof Level world) || !listening(org.bukkit.event.block.BlockFormEvent.getHandlerList())) {
            return true;
        }

        final CraftBlockState snapshot = CraftBlockStates.getBlockState(world, pos);
        snapshot.setBlock(newState);

        return new org.bukkit.event.block.BlockFormEvent(snapshot.getBlock(), snapshot).callEvent();
    }

// BlockEvents.formReturn @1.17.1..1.21.11
    public static boolean formReturn(final LevelAccessor level, final BlockPos pos, final BlockState newState) {
        if (!(level instanceof Level world) || !listening(org.bukkit.event.block.BlockFormEvent.getHandlerList())) {
            return true;
        }

        final CraftBlockState snapshot = CraftBlockStates.getBlockState(world, pos);
        snapshot.setData(newState);

        return new org.bukkit.event.block.BlockFormEvent(snapshot.getBlock(), snapshot).callEvent();
    }

// BlockEvents.formReturn @..1.17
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

// BlockEvents.fireSpread @1.21.4..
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

// BlockEvents.fireSpread @1.17.1..1.21.3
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

// BlockEvents.fireSpread @1.16.1..1.17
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

        final CraftBlockState snapshot = CraftBlockState.getBlockState(level, to);
        snapshot.setData(fire);

        return new org.bukkit.event.block.BlockSpreadEvent(snapshot.getBlock(), bukkit(level, from), snapshot).callEvent();
    }

// BlockEvents.fireSpread @1.15..1.15.2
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

// BlockEvents.fireSpread @..1.14.4
    /**
     * 火が広がる。BlockIgniteEvent(SPREAD)と BlockSpreadEvent。置く前。
     *
     * <p>効かないもの: BlockSpreadEvent の {@code getNewState()} の書き換え。
     *
     * @return 置いてよいか
     */
    public static boolean fireSpread(final Level level, final BlockPos from, final BlockPos to, final BlockState fire) {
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

// BlockEvents.listeningFireSpread @1.21.4..
    /** 火が広がるときだけ、vanilla は同じ判定を先に済ませているので二重に判定しない。 */
    public static boolean listeningFireSpread() {
        return listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList());
    }

// BlockEvents.listeningFireSpread @..1.21.3
    /** 火が広がるときだけ、vanilla は同じ判定を先に済ませているので二重に判定しない。 */
    public static boolean listeningFireSpread() {
        return listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList())
                || listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList());
    }

    private static BlockPos fireSource;

// BlockEvents.fireSource @..1.21.1,1.21.5..26.3
    /** 火の tick で、燃やす側の位置を置く(BlockBurnEvent の igniting block)。 */
    public static void fireSource(final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockBurnEvent.getHandlerList())) {
            return;
        }

        fireSource = pos;
    }

// BlockEvents.fireSource @26.4.1..
    /** 火の tick で、燃やす側の位置を置く(BlockBurnEvent の igniting block と、{@link #burnSpread} の元)。 */
    public static void fireSource(final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockBurnEvent.getHandlerList()) && !listeningBurnSpread()) {
            return;
        }

        fireSource = pos;
    }

// BlockEvents.listeningBurnSpread @26.4.1..
    /** {@link #burnSpread} に登録があるか。無ければ vanilla の行がそのまま置く。 */
    public static boolean listeningBurnSpread() {
        return listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList());
    }

// BlockEvents.burnSpread @26.4.1..
    /**
     * BlockSpreadEvent。燃えたブロックが火に変わる。置く前に出し、取り消されなければここで置く。
     * 元は燃やした火({@link #fireSource})。
     *
     * @return 置いたか。false なら呼ぶ側は、燃えたブロックを残して抜ける
     */
    public static boolean burnSpread(final Level level, final BlockPos pos, final BlockState fire) {
        return CraftEventFactory.handleBlockSpreadEvent(level, fireSource, pos, fire, net.minecraft.world.level.block.Block.UPDATE_ALL);
    }

// BlockEvents.fireSource @1.21.3..1.21.4
    /** 火の tick で、燃やす側の位置を置く(BlockBurnEvent の igniting block)。 */
    public static void fireSource(final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockBurnEvent.getHandlerList())
                && !listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())) {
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

// BlockEvents.construct @26.2..
    /**
     * EntityConstructEvent(カボチャでゴーレムを組む)。vanilla が型のブロックを消す前。
     * Paper はゴーレムの位置を決めたあと、ブロックを消す前に出し、取り消されたら何も消さずに抜ける。
     * vanilla は位置をブロックを消したあとで決めるので、vanilla と同じ式の位置を先に入れてから出す
     * (ゴーレムはまだ世界にいない。vanilla があとで同じ値を入れ直す)。
     *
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

// BlockEvents.witherConstruct @26.2..
    /**
     * EntityConstructEvent(ウィザー)。vanilla が型のブロックを消す前。
     * Paper は位置と向きを決めて makeInvulnerable を呼んだあと、ブロックを消す前に出し、取り消されたら何も消さずに抜ける。
     * vanilla はそれらをブロックを消したあとで行うので、vanilla と同じ行を先に行ってから出す
     * (ウィザーはまだ世界にいない。vanilla があとで同じ値を入れ直す)。
     *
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

// BlockEvents.golemNotAdded @26.2..
    /**
     * 銅のゴーレムが世界に足されなかったか(EntityConstructEvent か CreatureSpawnEvent で取り消された)。
     * 呼び手は true なら抜けて、銅のブロックの箱への置き換えと spawn を飛ばす。
     * Paper は spawnGolemInWorld のあと {@code !copperGolem.valid} で抜ける。登録が無ければ false で vanilla のまま。
     *
     */
    public static boolean golemNotAdded(final Entity golem) {
        if (!listening(io.papermc.paper.event.entity.EntityConstructEvent.getHandlerList())) {
            return false;
        }

        return !golem.valid;
    }

// BlockEvents.tntFire @1.21.3..1.21.4
    /**
     * 火が TNT に燃え移った(TNTPrimeEvent の FIRE)。Paper と同じく BlockBurnEvent のあと、
     * 燃え残りを決める前。点けたブロックは燃やした火({@link #fireSource})。
     *
     *
     * @return 燃え移りを続けてよいか
     */
    public static boolean tntFire(final Level level, final BlockPos pos, final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.block.TNTPrimeEvent.getHandlerList())
                || !(state.getBlock() instanceof net.minecraft.world.level.block.TntBlock)) {
            return true;
        }

        return ShifuEvents.tntPrime(level, pos, org.bukkit.event.block.TNTPrimeEvent.PrimeCause.FIRE, null, fireSource);
    }
// @..1.21.11

    // EntityConstructEvent は 26.x で入った Paper のイベントで、API には無い。
// @end

    // ------------------------------------------------------------ コンポスター

// BlockEvents.compostStack @26.3..
    private static ItemStack compostStack = ItemStack.EMPTY;
// BlockEvents.compostCancelled @26.3..
    private static boolean compostCancelled;

// BlockEvents.listeningCompost @26.3..
    private static boolean listeningCompost(final Entity sourceEntity) {
        return sourceEntity == null
                ? listening(io.papermc.paper.event.block.CompostItemEvent.getHandlerList())
                : listening(io.papermc.paper.event.entity.EntityCompostItemEvent.getHandlerList());
    }

// BlockEvents.compostStack @26.3..
    /** 入れる物を控える({@code addLayer} を呼ぶ直前)。前の取り消しの印も消す。 */
    public static void compostStack(final ItemStack itemStack) {
        compostCancelled = false;
        compostStack = itemStack;
    }

// BlockEvents.compostLayers @26.3..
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

// BlockEvents.compostChange @26.3..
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

// BlockEvents.compostCancelled @26.3..
    /** 入れた側で、取り消されたかを読む(読むと消える)。 */
    public static boolean compostCancelled() {
        final boolean cancelled = compostCancelled;
        compostCancelled = false;

        return cancelled;
    }

// BlockEvents.compostNotConsumed @..26.2
    private static boolean compostNotConsumed;

// BlockEvents.compostItem @1.21.3..26.2
    /**
     * CompostItemEvent / EntityCompostItemEvent。段が上がるときは上がる直前、上がらないときは
     * vanilla がそう決めたあと。そのあと EntityChangeBlockEvent(上がるときだけ)。
     *
     * <p>効かないもの: 上がらないと決まったあとに {@code setWillRaiseLevel(true)} で上げること。
     *
     * @return 続けてよいか(上げてよいか)。取り消されたときはアイテムを消費しない
     */
    public static boolean compostItem(final Entity sourceEntity, final LevelAccessor level, final BlockPos pos,
                                      final ItemStack itemStack, final BlockState state, final boolean willRaiseLevel) {
        final boolean listeningCompost = sourceEntity == null
                ? listening(io.papermc.paper.event.block.CompostItemEvent.getHandlerList())
                : listening(io.papermc.paper.event.entity.EntityCompostItemEvent.getHandlerList());

        if (!listeningCompost && !(willRaiseLevel && sourceEntity != null && listeningEntityChangeBlock())) {
            return true;
        }

        boolean raise = willRaiseLevel;

        if (listeningCompost) {
            final io.papermc.paper.event.block.CompostItemEvent event = sourceEntity == null
                    ? new io.papermc.paper.event.block.CompostItemEvent(bukkit(level, pos), CraftItemStack.asCraftMirror(itemStack), willRaiseLevel)
                    : new io.papermc.paper.event.entity.EntityCompostItemEvent(sourceEntity.getBukkitEntity(), bukkit(level, pos), CraftItemStack.asCraftMirror(itemStack), willRaiseLevel);

            if (!event.callEvent()) {
                compostNotConsumed = true;

                return false;
            }

            raise = event.willRaiseLevel();
        }

        if (!willRaiseLevel || !raise) {
            return raise && willRaiseLevel;
        }

        if (sourceEntity != null && listeningEntityChangeBlock()
                && !CraftEventFactory.callEntityChangeBlockEvent(sourceEntity, pos,
                        state.setValue(net.minecraft.world.level.block.ComposterBlock.LEVEL, state.getValue(net.minecraft.world.level.block.ComposterBlock.LEVEL) + 1))) {
            compostNotConsumed = true;

            return false;
        }

        return true;
    }

// BlockEvents.compostUser @1.19.3
    /** 今コンポスターに入れている相手。投入口から入るときは null。 */
    private static net.minecraft.world.entity.Entity compostUser;

// BlockEvents.compostBy @1.19.3
    /**
     * 1.19.3 の addItem は入れた相手を受け取らないので、呼び手(ComposterBlock.use と
     * WorkAtComposter)が呼ぶ前に相手を渡し、呼んだあとに null を渡す。
     */
    public static void compostBy(final net.minecraft.world.entity.Entity user) {
        compostUser = user;
    }


// BlockEvents.compostConsumes @..1.21.1
    /** 入れた側で、取り消されたときはアイテムを減らさない。 */
    public static boolean compostConsumes() {
        final boolean cancelled = compostNotConsumed;
        compostNotConsumed = false;

        return !cancelled;
    }

// BlockEvents.compostConsumes @1.21.3..26.2
    /** 入れた側で、取り消されたときはアイテムを減らさない。 */
    public static boolean compostConsumes() {
        final boolean cancelled = compostNotConsumed;
        compostNotConsumed = false;

        return !cancelled;
    }

    // ------------------------------------------------------------ ホッパー・ドロッパー

// BlockEvents.hopperDisallowed @26.3..
    /** PrepareHopperTransferEvent でプラグインが止めた枠(1 ビットが 1 枠)。直前の {@link #hopperPrepare} が置き、ループの中で読む。 */
    private static long hopperDisallowed;

// BlockEvents.hopperPrepare @26.3..
    /**
     * PrepareHopperTransferEvent。ホッパーが出す・取る前に 1 回。止めた枠は {@link #hopperSlotBlocked} でループが飛ばす。
     * 元の入れ物が空なら出さない(Paper と同じ)。Paper は止めた枠を局所変数に持つが、Shifu はフィールドに持つ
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

// BlockEvents.hopperSlotBlocked @26.3..
    /** 直前の {@link #hopperPrepare} で止められた枠か(Paper の isSlotDisallowed と同じ式。64 以上の枠は 64 で割った余りの位置を見る)。 */
    public static boolean hopperSlotBlocked(final int slot) {
        return hopperDisallowed != 0L && (hopperDisallowed & (1L << slot)) != 0;
    }

// BlockEvents.inventoryOf @1.21.3..
    private static org.bukkit.inventory.Inventory inventoryOf(final Container container) {
        if (container instanceof net.minecraft.world.CompoundContainer compound) {
            return new org.bukkit.craftbukkit.inventory.CraftInventoryDoubleChest(compound);
        }

        if (container.getOwner() != null) {
            return container.getOwner().getInventory();
        }

        return new org.bukkit.craftbukkit.inventory.CraftInventory(container);
    }

// BlockEvents.moveItem @26.3..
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

// BlockEvents.moveItem @1.21.3..26.2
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

// BlockEvents.pickupItem @1.21.3..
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




// BlockEvents.listeningHopperSearch @1.19.4..1.21.1
    public static boolean listeningHopperSearch() {
        return listening(org.bukkit.event.inventory.HopperInventorySearchEvent.getHandlerList());
    }

// BlockEvents.listeningHopperSearch @1.21.3..
    public static boolean listeningHopperSearch() {
        return listening(org.bukkit.event.inventory.HopperInventorySearchEvent.getHandlerList());
    }




// BlockEvents.listeningHopperSearch @..1.18.2
    /** Paper-API に HopperInventorySearchEvent が無いので常に false。 */
    public static boolean listeningHopperSearch() {
        return false;
    }

// BlockEvents.hopperSearch @1.19.4..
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

// BlockEvents.hopperSearch @..1.18.2
    /**
     * HopperInventorySearchEvent。ホッパーが相手の容器を探した結果を差し替える。
     *
     * <p>Paper-API に HopperInventorySearchEvent が無いので vanilla の値をそのまま返す。
     * 1.19.4 では第 5 引数に {@code ContainerType} を取っていた。
     */
    public static Container hopperSearch(final Level level, final BlockPos hopper, final BlockPos searched,
                                         final Container found) {
        return found;
    }
// @1.19..1.19.3




    // HopperInventorySearchEvent は Paper-API に無い
// @end

    // ------------------------------------------------------------ レッドストーン

// BlockEvents.binaryRedstone @1.21.9..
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

// BlockEvents.redstoneChange @1.21.9..1.21.10,26.1.1
    /**
     * BlockRedstoneEvent(強さ)。レッドストーンダストの評価。
     *
     * @return プラグインが決めた強さ。登録が無ければそのまま
     */
    public static int redstoneChange(final LevelAccessor level, final BlockPos pos, final int oldCurrent, final int newCurrent) {
        if (oldCurrent == newCurrent || !listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return newCurrent;
        }

        return CraftEventFactory.callRedstoneChange(level, pos, oldCurrent, newCurrent).getNewCurrent();
    }

// BlockEvents.redstoneChange @1.21.11,26.1.2..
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

// BlockEvents.redstoneWire @26.3..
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

// BlockEvents.trapDoorRedstone @1.21.3..1.21.8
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

// BlockEvents.binaryRedstone @1.21.3..1.21.8
    /**
     * BlockRedstoneEvent(入り切り)。古い強さと新しい強さを 0 と 15 にして発火する。
     * 1.21.8 の CraftEventFactory には 2 値を取るメソッドが無いので、1.21.9 の callBinaryRedstoneChange と同じ形をここで作る。
     *
     * @return 変えてよいか(プラグインが値を元に戻していないか)
     */
    public static boolean binaryRedstone(final Level level, final BlockPos pos, final boolean willBePowered) {
        if (!listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return true;
        }

        final int oldCurrent = willBePowered ? 0 : 15;
        final int newCurrent = willBePowered ? 15 : 0;

        return CraftEventFactory.callRedstoneChange(level, pos, oldCurrent, newCurrent).getNewCurrent() == newCurrent;
    }

// BlockEvents.redstoneChange @1.21.3..1.21.8
    /**
     * BlockRedstoneEvent(強さ)。レッドストーンダストの評価。
     *
     * @return プラグインが決めた強さ。登録が無ければそのまま
     */
    public static int redstoneChange(final Level level, final BlockPos pos, final int oldCurrent, final int newCurrent) {
        if (oldCurrent == newCurrent || !listening(org.bukkit.event.block.BlockRedstoneEvent.getHandlerList())) {
            return newCurrent;
        }

        return CraftEventFactory.callRedstoneChange(level, pos, oldCurrent, newCurrent).getNewCurrent();
    }

// BlockEvents.redstoneWire @1.21.3..26.2
    /**
     * レッドストーンダスト。Paper は「置かれている状態が今の状態のとき」だけ発火する。
     */
    public static int redstoneWire(final Level level, final BlockPos pos, final BlockState state, final int targetStrength) {
        final int previous = state.getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER);

        if (previous == targetStrength || level.getBlockState(pos) != state) {
            return targetStrength;
        }

        return redstoneChange(level, pos, previous, targetStrength);
    }

// BlockEvents.targetStrength @1.21.3..
    /** {@link #targetHit} が false を返したときの強さ。取り消しなら -1。 */
    private static int targetStrength;

// BlockEvents.targetHit @1.21.3..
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

// BlockEvents.targetHitStrength @1.21.3..
    /** {@link #targetHit} が false を返したときの強さ。取り消しなら -1。 */
    public static int targetHitStrength() {
        return targetStrength;
    }

// BlockEvents.targetPower @1.21.11,26.1.2..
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
// @..1.21.1




// @end

    // ------------------------------------------------------------ トリップワイヤーフック

// BlockEvents.tripwireHook @1.21.3..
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
// @..1.21.1

// @end

    // ------------------------------------------------------------ スポンジ

    private static List<CraftBlockState> spongeAbsorbed;

    /** 吸い始める前に、控えの入れ物を用意する。登録が無ければ何もしない。 */
    public static void spongeBegin() {
        spongeAbsorbed = listening(org.bukkit.event.block.SpongeAbsorbEvent.getHandlerList()) ? new ArrayList<>() : null;
    }

// BlockEvents.spongeBefore @1.17.1..
    /** 吸う(空気にする)ブロックの控え。探索のラムダの中で、置く前に呼ぶ。 */
    public static void spongeBefore(final Level level, final BlockPos pos) {
        if (spongeAbsorbed != null) {
            spongeAbsorbed.add(CraftBlockStates.getBlockState(level, pos));
        }
    }

// BlockEvents.spongeBefore @..1.17
    /** 吸う(空気にする)ブロックの控え。探索のラムダの中で、置く前に呼ぶ。 */
    public static void spongeBefore(final Level level, final BlockPos pos) {
        if (spongeAbsorbed != null) {
            spongeAbsorbed.add(CraftBlockState.getBlockState(level, pos));
        }
    }

// BlockEvents.spongeAbsorb @1.21.5..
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

// BlockEvents.spongeAbsorb @1.21.3..1.21.4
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
// @..1.21.1

// @end

    // ------------------------------------------------------------ 流体

// BlockEvents.fromTo @1.21.3..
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

// BlockEvents.fromTo @..1.21.1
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

// BlockEvents.fluidLevelChange @1.21.3..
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

// BlockEvents.fluidLevelChange @..1.21.1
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

// @1.17..
    // ------------------------------------------------------------ 振動
// @end

// BlockEvents.listeningReceiveGameEvent @1.17..
    public static boolean listeningReceiveGameEvent() {
        return listening(org.bukkit.event.block.BlockReceiveGameEvent.getHandlerList());
    }

// BlockEvents.receiveGameEvent @1.21.11..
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

// BlockEvents.receiveGameEvent @1.21.3..1.21.10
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
// @..1.16.5
    // 1.17.1 の BlockReceiveGameEvent(振動)は 1.16.5 に無い
// @..1.21.1

// @end

    // ------------------------------------------------------------ ポータル

// BlockEvents.portalEnter @1.21..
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

// BlockEvents.portalReady @1.21.4..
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

// BlockEvents.portalReady @1.21..1.21.3
    /**
     * EntityPortalReadyEvent。行き先の世界が決まった直後。
     *
     * <p>取り消されたら Paper と同じく {@code portalProcess} を外す。外さないとポータルの中にいる間、
     * 毎 tick 用意ができた扱いになって発火し続ける。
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
            entity.portalProcess = null;
            return null;
        }

        return event.getTargetWorld() == null ? null : ((org.bukkit.craftbukkit.CraftWorld) event.getTargetWorld()).getHandle();
    }

// BlockEvents.portalDestination @1.21.10..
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

// BlockEvents.portalDestination @1.21..1.21.9
    /**
     * EntityPortalEvent / PlayerPortalEvent。ネザーの出口を探す直前(Paper の Entity / ServerPlayer の callPortalEvent)。
     *
     * <p>効かないもの: 探す半径・作る半径の差し替え(vanilla の {@code getExitPortal} は自分の値を使う)。
     * 行き先の世界と位置の差し替えは効く。
     *
     * @return 行き先。取り消されたら null
     */
    public static org.bukkit.craftbukkit.event.CraftPortalEvent portalDestination(final Entity entity, final ServerLevel newLevel, final BlockPos approximateExitPos) {
        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList())
                && !listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.Location exit = org.bukkit.craftbukkit.util.CraftLocation.toBukkit(approximateExitPos, newLevel);
        final org.bukkit.Location enter = entity.getBukkitEntity().getLocation();
        if (entity instanceof ServerPlayer player) {
            final org.bukkit.event.player.PlayerPortalEvent event = new org.bukkit.event.player.PlayerPortalEvent(player.getBukkitEntity(), enter, exit,
                    org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.NETHER_PORTAL, 128, true, 16);
            event.callEvent();
            if (event.isCancelled() || event.getTo() == null || event.getTo().getWorld() == null) {
                return null;
            }
            return new org.bukkit.craftbukkit.event.CraftPortalEvent(event);
        }

        final org.bukkit.event.entity.EntityPortalEvent event = new org.bukkit.event.entity.EntityPortalEvent(entity.getBukkitEntity(), enter, exit,
                128, true, 16, org.bukkit.PortalType.NETHER);
        event.callEvent();
        if (event.isCancelled() || event.getTo() == null || event.getTo().getWorld() == null || !entity.isAlive()) {
            return null;
        }
        return new org.bukkit.craftbukkit.event.CraftPortalEvent(event);
    }




// BlockEvents.listeningPortal @..1.20.6
    public static boolean listeningPortal() {
        return listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList())
                || listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList());
    }

// BlockEvents.listeningPortal @1.21..
    public static boolean listeningPortal() {
        return listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList())
                || listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList());
    }

    // ------------------------------------------------------------ 書見台・看板・鐘

// BlockEvents.insertLecternBook @26.3..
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

// BlockEvents.insertLecternBook @1.21.3..26.2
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
                CraftItemStack.asCraftMirror(book.copyWithCount(1))).callEvent();
    }

// BlockEvents.lecternPowered @1.21.3..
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



// BlockEvents.signFront @1.20..1.21.1
    private static boolean signFront = true;

// BlockEvents.signFront @1.21.3..26.2
    private static boolean signFront = true;

// BlockEvents.signListening @1.20..1.21.1
    /** SignChangeEvent を聞いている登録があるか。{@link #signChange} の代入を囲む。 */
    public static boolean signListening() {
        return ShifuEvents.listening(org.bukkit.event.block.SignChangeEvent.getHandlerList());
    }

// BlockEvents.signChange @1.20..1.21.1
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

// BlockEvents.signSide @1.20..26.2
    /** 看板の面。setMessages には渡らないので、書き換える側で置く。 */
    public static void signSide(final boolean front) {
        signFront = front;
    }

// BlockEvents.rawSignLines @1.21.5..
    /**
     * UncheckedSignChangeEvent に渡す行(濾す前の文)。
     *
     */
    public static List<net.kyori.adventure.text.Component> rawSignLines(final List<net.minecraft.server.network.FilteredText> lines) {
        final List<net.kyori.adventure.text.Component> components = new ArrayList<>(lines.size());

        for (final net.minecraft.server.network.FilteredText line : lines) {
            components.add(net.kyori.adventure.text.Component.text(line.raw()));
        }

        return components;
    }

// BlockEvents.signOriginal @26.3..
    private static net.minecraft.world.level.block.entity.SignText signOriginal;

// BlockEvents.signBefore @26.3..
    /** 書く前の文を控える(26.3)。登録が無ければ何もしない。 */
    public static void signBefore(final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                  final net.minecraft.world.level.block.entity.SignTextSlot slot) {
        signOriginal = listening(org.bukkit.event.block.SignChangeEvent.getHandlerList()) ? sign.getText(slot) : null;
    }

// BlockEvents.signAfter @26.3..
    /**
     * SignChangeEvent(26.3)。vanilla が文を書いたあと。取り消されたら書く前の文に戻し、
     * 行が差し替えられたらその行を置き直す。
     *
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

// BlockEvents.signCommand @26.3..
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

// BlockEvents.signListening @1.21.3..26.2
    /** SignChangeEvent を聞いている登録があるか。{@link #signChange} の代入を囲む。 */
    public static boolean signListening() {
        return listening(org.bukkit.event.block.SignChangeEvent.getHandlerList());
    }

// BlockEvents.signChange @1.21.3..26.2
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
    public static net.minecraft.world.level.block.entity.SignText signChange(final net.minecraft.world.level.block.entity.SignBlockEntity sign,
                                                                              final net.minecraft.world.entity.player.Player player,
                                                                              final net.minecraft.world.level.block.entity.SignText text,
                                                                              final List<net.minecraft.server.network.FilteredText> lines) {
        if (!(player instanceof ServerPlayer serverPlayer) || !listening(org.bukkit.event.block.SignChangeEvent.getHandlerList())) {
            return text;
        }

        final List<net.kyori.adventure.text.Component> componentLines = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            componentLines.add(io.papermc.paper.adventure.PaperAdventure.asAdventure(text.getMessage(i, player.isTextFilteringEnabled())));
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), serverPlayer.getBukkitEntity(), new ArrayList<>(componentLines),
                signFront ? org.bukkit.block.sign.Side.FRONT : org.bukkit.block.sign.Side.BACK);

        if (!event.callEvent()) {
            return sign.getText(signFront);
        }

        net.minecraft.world.level.block.entity.SignText result = text;
        final net.minecraft.network.chat.Component[] components = org.bukkit.craftbukkit.block.CraftSign.sanitizeLines(event.lines());

        for (int i = 0; i < components.length; i++) {
            if (!java.util.Objects.equals(componentLines.get(i), event.line(i))) {
                result = result.setMessage(i, components[i]);
            }
        }

        return result;
    }



// BlockEvents.signChange @1.19.1..1.19.4
    /**
     * SignChangeEvent。1.19.4 は看板に面が無く、行は ServerGamePacketListenerImpl.updateSignText で
     * 1 行ずつ setMessage される。その手前で発火する。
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
            final java.util.List<net.minecraft.server.network.FilteredText> lines) {
        changedSignLines = null;

        if (!ShifuEvents.listening(org.bukkit.event.block.SignChangeEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<net.kyori.adventure.text.Component> componentLines = new java.util.ArrayList<>();

        for (final net.minecraft.server.network.FilteredText line : lines) {
            componentLines.add(net.kyori.adventure.text.Component.text(
                    player.isTextFilteringEnabled() ? line.filteredOrEmpty() : line.raw()));
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), player.getBukkitEntity(),
                new java.util.ArrayList<>(componentLines));

        if (!event.callEvent()) {
            return false;
        }

        final java.util.List<net.minecraft.server.network.FilteredText> result = new java.util.ArrayList<>(lines);
        boolean changed = false;

        for (int i = 0; i < result.size() && i < event.lines().size(); i++) {
            if (!java.util.Objects.equals(componentLines.get(i), event.line(i))) {
                changed = true;
                result.set(i, net.minecraft.server.network.FilteredText.passThrough(
                        net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(event.line(i))));
            }
        }

        if (!changed) {
            return true;
        }

        changedSignLines = result;

        return false;
    }



// BlockEvents.signChange @1.19
    /**
     * SignChangeEvent。1.19.4 は看板に面が無く、行は ServerGamePacketListenerImpl.updateSignText で
     * 1 行ずつ setMessage される。その手前で発火する。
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
            final java.util.List<net.minecraft.server.network.FilteredText<String>> lines) {
        changedSignLines = null;

        if (!ShifuEvents.listening(org.bukkit.event.block.SignChangeEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<net.kyori.adventure.text.Component> componentLines = new java.util.ArrayList<>();

        for (final net.minecraft.server.network.FilteredText<String> line : lines) {
            componentLines.add(net.kyori.adventure.text.Component.text(
                    player.isTextFilteringEnabled() ? line.filteredOrElse("") : line.raw()));
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), player.getBukkitEntity(),
                new java.util.ArrayList<>(componentLines));

        if (!event.callEvent()) {
            return false;
        }

        final java.util.List<net.minecraft.server.network.FilteredText<String>> result = new java.util.ArrayList<>(lines);
        boolean changed = false;

        for (int i = 0; i < result.size() && i < event.lines().size(); i++) {
            if (!java.util.Objects.equals(componentLines.get(i), event.line(i))) {
                changed = true;
                result.set(i, net.minecraft.server.network.FilteredText.passThrough(
                        net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(event.line(i))));
            }
        }

        if (!changed) {
            return true;
        }

        changedSignLines = result;

        return false;
    }



// BlockEvents.signChange @1.17..1.18.2
    /**
     * SignChangeEvent。1.18.2 は看板に面が無く、行は ServerGamePacketListenerImpl.updateSignText で
     * 1 行ずつ setMessage される。その手前で発火する。
     *
     * <p>1.18.2 の濾した文字は {@code TextFilter} の中の {@code FilteredText}
     * ({@code getRaw()} / {@code getFiltered()})。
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
            final java.util.List<net.minecraft.server.network.TextFilter.FilteredText> lines) {
        changedSignLines = null;

        if (!ShifuEvents.listening(org.bukkit.event.block.SignChangeEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<net.kyori.adventure.text.Component> componentLines = new java.util.ArrayList<>();

        for (final net.minecraft.server.network.TextFilter.FilteredText line : lines) {
            componentLines.add(net.kyori.adventure.text.Component.text(
                    player.isTextFilteringEnabled() ? line.getFiltered() : line.getRaw()));
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), player.getBukkitEntity(),
                new java.util.ArrayList<>(componentLines));

        if (!event.callEvent()) {
            return false;
        }

        final java.util.List<net.minecraft.server.network.TextFilter.FilteredText> result =
                new java.util.ArrayList<>(lines);
        boolean changed = false;

        for (int i = 0; i < result.size() && i < event.lines().size(); i++) {
            if (!java.util.Objects.equals(componentLines.get(i), event.line(i))) {
                changed = true;
                result.set(i, net.minecraft.server.network.TextFilter.FilteredText.passThrough(
                        net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(event.line(i))));
            }
        }

        if (!changed) {
            return true;
        }

        changedSignLines = result;

        return false;
    }



// BlockEvents.signChange @1.16.5
    /**
     * SignChangeEvent。1.16.5 は看板に面が無く、行は ServerGamePacketListenerImpl.updateSignText で
     * 1 行ずつ setMessage される。その手前で発火する。
     *
     * <p>1.16.5 の行は濾したあとの文字列({@code List<String>})。濾す前と後を持つ
     * {@code FilteredText} は 1.17 から。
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

        final java.util.List<net.kyori.adventure.text.Component> componentLines = new java.util.ArrayList<>();

        for (final String line : lines) {
            componentLines.add(net.kyori.adventure.text.Component.text(line));
        }

        final org.bukkit.event.block.SignChangeEvent event = new org.bukkit.event.block.SignChangeEvent(
                bukkit(sign.getLevel(), sign.getBlockPos()), player.getBukkitEntity(),
                new java.util.ArrayList<>(componentLines));

        if (!event.callEvent()) {
            return false;
        }

        final java.util.List<String> result = new java.util.ArrayList<>(lines);
        boolean changed = false;

        for (int i = 0; i < result.size() && i < event.lines().size(); i++) {
            if (!java.util.Objects.equals(componentLines.get(i), event.line(i))) {
                changed = true;
                result.set(i, net.kyori.adventure.text.serializer.plain.PlainComponentSerializer.plain().serialize(event.line(i)));
            }
        }

        if (!changed) {
            return true;
        }

        changedSignLines = result;

        return false;
    }



// BlockEvents.signChange @..1.15.2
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



// BlockEvents.signChange @1.16.1..1.16.4
    /**
     * SignChangeEvent。1.16.5 は看板に面が無く、行は ServerGamePacketListenerImpl.updateSignText で
     * 1 行ずつ setMessage される。その手前で発火する。
     *
     * <p>1.16.5 の行は濾したあとの文字列({@code List<String>})。濾す前と後を持つ
     * {@code FilteredText} は 1.17 から。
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

// BlockEvents.signCommand @1.21.6..26.2
    /**
     * PlayerSignCommandPreprocessEvent。看板のコマンドを実行する直前。
     *
     * <p>効かないもの: {@code setMessage} での差し替え、実行するプレイヤーの差し替え。
     *
     * @return 実行してよいか
     */
    public static boolean signCommand(final net.minecraft.world.level.block.entity.SignBlockEntity sign, final ServerLevel level,
                                      final net.minecraft.world.entity.player.Player player, final String command, final boolean isFrontText) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !listening(io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        final String commandLine = command.startsWith("/") ? command : "/" + command;

        return new io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent(serverPlayer.getBukkitEntity(), commandLine,
                new org.bukkit.craftbukkit.util.LazyPlayerSet(level.getServer()),
                (org.bukkit.block.Sign) bukkit(sign.getLevel(), sign.getBlockPos()).getState(),
                isFrontText ? org.bukkit.block.sign.Side.FRONT : org.bukkit.block.sign.Side.BACK).callEvent();
    }

// BlockEvents.signCommand @1.21.5
    /**
     * PlayerSignCommandPreprocessEvent。看板のコマンドを実行する直前。
     *
     * <p>効かないもの: {@code setMessage} での差し替え、実行するプレイヤーの差し替え。
     *
     * @return 実行してよいか
     */
    public static boolean signCommand(final net.minecraft.world.level.block.entity.SignBlockEntity sign, final Level level,
                                      final net.minecraft.world.entity.player.Player player, final String command, final boolean isFrontText) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !listening(io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        final String commandLine = command.startsWith("/") ? command : "/" + command;

        return new io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent(serverPlayer.getBukkitEntity(), commandLine,
                new org.bukkit.craftbukkit.util.LazyPlayerSet(level.getServer()),
                (org.bukkit.block.Sign) bukkit(sign.getLevel(), sign.getBlockPos()).getState(),
                isFrontText ? org.bukkit.block.sign.Side.FRONT : org.bukkit.block.sign.Side.BACK).callEvent();
    }

// BlockEvents.signCommand @1.21.3..1.21.4
    /**
     * PlayerSignCommandPreprocessEvent。看板のコマンドを実行する直前。
     *
     * <p>効かないもの: {@code setMessage} での差し替え、実行するプレイヤーの差し替え。
     *
     * @return 実行してよいか
     */
    public static boolean signCommand(final net.minecraft.world.level.block.entity.SignBlockEntity sign, final Level level,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.network.chat.ClickEvent clickEvent, final boolean isFrontText) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !listening(io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent.getHandlerList())) {
            return true;
        }

        // 1.21.4 の ClickEvent はコマンドを getValue() で持つ
        final String command = clickEvent.getValue();
        final String commandLine = command.startsWith("/") ? command : "/" + command;

        return new io.papermc.paper.event.player.PlayerSignCommandPreprocessEvent(serverPlayer.getBukkitEntity(), commandLine,
                new org.bukkit.craftbukkit.util.LazyPlayerSet(level.getServer()),
                (org.bukkit.block.Sign) bukkit(sign.getLevel(), sign.getBlockPos()).getState(),
                isFrontText ? org.bukkit.block.sign.Side.FRONT : org.bukkit.block.sign.Side.BACK).callEvent();
    }

// BlockEvents.changedSignLines @1.19.1..1.19.4
    /** {@link #signChange} が false を返したときの、書き込む行。取り消しなら null。 */
    public static java.util.List<net.minecraft.server.network.FilteredText> changedSignLines() {
        return changedSignLines;
    }

// BlockEvents.changedSignLines @1.19.1..1.19.4
    private static java.util.List<net.minecraft.server.network.FilteredText> changedSignLines;

// BlockEvents.changedSignLines @1.19
    /** {@link #signChange} が false を返したときの、書き込む行。取り消しなら null。 */
    public static java.util.List<net.minecraft.server.network.FilteredText<String>> changedSignLines() {
        return changedSignLines;
    }

// BlockEvents.changedSignLines @1.19
    private static java.util.List<net.minecraft.server.network.FilteredText<String>> changedSignLines;

// BlockEvents.changedSignLines @1.17..1.18.2
    /** {@link #signChange} が false を返したときの、書き込む行。取り消しなら null。 */
    public static java.util.List<net.minecraft.server.network.TextFilter.FilteredText> changedSignLines() {
        return changedSignLines;
    }

// BlockEvents.changedSignLines @1.17..1.18.2
    private static java.util.List<net.minecraft.server.network.TextFilter.FilteredText> changedSignLines;

// BlockEvents.changedSignLines @..1.16.5
    /** {@link #signChange} が false を返したときの、書き込む行。取り消しなら null。 */
    public static java.util.List<String> changedSignLines() {
        return changedSignLines;
    }

// BlockEvents.changedSignLines @..1.16.5
    private static java.util.List<String> changedSignLines;

// BlockEvents.signSide @..1.19.4
    /**
     * 看板の面。{@code org.bukkit.block.sign.Side} は {@code FRONT} しか無く、
     * SignChangeEvent も面を取らないので、受け取った面は使わない。
     */
    public static void signSide(final boolean front) {
    }



// BlockEvents.bellPos @..1.21.1
    private static BlockPos bellPos;

// BlockEvents.bellPos @1.21.3..
    private static BlockPos bellPos;
    private static java.util.Set<LivingEntity> bellHidden;

// BlockEvents.bellResonate @1.21.3..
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

// BlockEvents.revealRaider @1.21.3..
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
// @..1.21.1


// @end

    // ------------------------------------------------------------ ミツバチ

// BlockEvents.enterHive @1.21.11..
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

// BlockEvents.enterHive @1.21.4..1.21.10
    /**
     * EntityEnterBlockEvent。ハチが巣に入る直前。
     *
     * @return 入ってよいか
     */
    public static boolean enterHive(final BlockEntity hive, final net.minecraft.world.entity.animal.Bee bee) {
        if (hive.getLevel() == null || !listening(org.bukkit.event.entity.EntityEnterBlockEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.entity.EntityEnterBlockEvent(bee.getBukkitEntity(), bukkit(hive.getLevel(), hive.getBlockPos())).callEvent();
    }

// BlockEvents.enterHive @1.21.3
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
// @..1.21.1

// @end

    // ------------------------------------------------------------ 醸造台

// BlockEvents.brewingFuelPower @..26.2
    private static int brewingFuelPower = -1;
// BlockEvents.brewingConsumes @..26.2
    private static boolean brewingConsumes = true;

// BlockEvents.brewingConsumes @26.3..
    private static boolean brewingConsumes = true;

// BlockEvents.brewingFuelPower @26.3..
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

// BlockEvents.brewingFuelCancelled @26.3..
    private static boolean brewingFuelCancelled;
// BlockEvents.listenedFuel @26.3..
    private static boolean listenedFuel;

// BlockEvents.brewingFuelCancelled @26.3..
    /** 直前の BrewingStandFuelEvent が取り消されたか(読むと消える)。 */
    public static boolean brewingFuelCancelled() {
        final boolean cancelled = brewingFuelCancelled;
        brewingFuelCancelled = false;

        return cancelled;
    }

// BlockEvents.brewingConsumes @26.3..
    /** 燃料を減らしてよいか。発火したときは Paper と同じく、回数が 0 より大きく isConsuming のときだけ。 */
    public static boolean brewingConsumes(final int fuel) {
        final boolean listened = listenedFuel;
        listenedFuel = false;

        return !listened || (fuel > 0 && brewingConsumes);
    }

// BlockEvents.brewingStart @26.3..
    /**
     * BrewingStartEvent。醸造を始めた直後(vanilla が醸造の時間を入れたあと)。
     *
     * <p>効かないもの: {@code setRecipeBrewTime}(Paper だけのフィールド)。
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

// BlockEvents.brewBefore @26.3..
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

// BlockEvents.brewAfter @26.3..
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

// BlockEvents.brewingFuel @..26.2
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

// BlockEvents.brewingFuelPower @..26.2
    /** vanilla が 20 を入れたあと、イベントの値に差し替える。 */
    public static int brewingFuelPower(final int vanilla) {
        return brewingFuelPower < 0 ? vanilla : brewingFuelPower;
    }

// BlockEvents.brewingConsumes @..26.2
    /** 燃料を 1 減らしてよいか。 */
    public static boolean brewingConsumes() {
        return brewingConsumes;
    }

// BlockEvents.brewingStart @1.21.3..26.2
    /**
     * BrewingStartEvent。醸造を始めた直後(vanilla が 400 を入れたあと)。
     *
     * <p>効かないもの: {@code setRecipeBrewTime}(Paper だけのフィールド)。
     *
     * @return 醸造にかかる時間
     */
    public static int brewingStart(final Level level, final BlockPos pos, final ItemStack ingredient, final int vanilla) {
        if (!listening(org.bukkit.event.block.BrewingStartEvent.getHandlerList())) {
            return vanilla;
        }

        final org.bukkit.event.block.BrewingStartEvent event = new org.bukkit.event.block.BrewingStartEvent(
                bukkit(level, pos), CraftItemStack.asCraftMirror(ingredient), vanilla);
        event.callEvent();

        return event.getBrewingTime();
    }

// BlockEvents.brew @1.21.3..26.2
    /**
     * BrewEvent。醸造の結果を入れる直前。結果は vanilla と同じ {@code mix} で先に求める。
     *
     * @return 入れる結果(3 つ)。取り消されたら null。登録が無ければ null でなく空の一覧
     */
    public static List<ItemStack> brew(final Level level, final BlockPos pos, final net.minecraft.core.NonNullList<ItemStack> items,
                                       final ItemStack ingredient, final net.minecraft.world.item.alchemy.PotionBrewing potionBrewing) {
        if (!listening(org.bukkit.event.inventory.BrewEvent.getHandlerList())) {
            return List.of();
        }

        if (!(level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity entity)
                || entity.getOwner() == null) {
            return List.of();
        }

        final List<org.bukkit.inventory.ItemStack> results = new ArrayList<>(3);

        for (int dest = 0; dest < 3; dest++) {
            results.add(dest, CraftItemStack.asCraftMirror(potionBrewing.mix(ingredient, items.get(dest))));
        }

        final org.bukkit.event.inventory.BrewEvent event = new org.bukkit.event.inventory.BrewEvent(
                bukkit(level, pos), (org.bukkit.inventory.BrewerInventory) entity.getOwner().getInventory(), results, entity.fuel);

        if (!event.callEvent()) {
            return null;
        }

        final List<ItemStack> out = new ArrayList<>(3);

        for (int dest = 0; dest < 3; dest++) {
            out.add(dest < results.size() ? CraftItemStack.asNMSCopy(results.get(dest)) : ItemStack.EMPTY);
        }

        return out;
    }



// BlockEvents.brewApply @..1.21.1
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

// BlockEvents.brewApply @1.21.3..26.2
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

// BlockEvents.furnaceBurn @26.3..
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

// BlockEvents.furnaceBurn @1.21.3..26.2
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
                bukkit(level, pos), CraftItemStack.asCraftMirror(fuel), burnTime);

        if (!event.callEvent()) {
            return -1;
        }

        furnaceConsumesFuel = event.willConsumeFuel();

        return event.isBurning() ? event.getBurnTime() : 0;
    }

// BlockEvents.furnaceBurn @1.16.5..1.21.1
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

// BlockEvents.furnaceBurn @..1.16.4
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
     * 燃料を減らしてよいか。登録が無ければ見ない({@link #furnaceBurn} は登録があるときだけフィールドを書くので、
     * 前にイベントが false にした値が残っていることがある)。
     */
    public static boolean furnaceConsumesFuel() {
        return !listening(org.bukkit.event.inventory.FurnaceBurnEvent.getHandlerList()) || furnaceConsumesFuel;
    }

// BlockEvents.listeningFurnaceStart @1.17.1..
    public static boolean listeningFurnaceStart() {
        return listening(org.bukkit.event.inventory.FurnaceStartSmeltEvent.getHandlerList());
    }

// BlockEvents.furnaceStartSmelt @26.3..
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

// BlockEvents.furnaceStartSmelt @1.21.3..26.2
    /**
     * FurnaceStartSmeltEvent。焼き始め(cookingTimer が 0)のとき。登録があるときだけ呼ばれる。
     *
     * @return 焼くのにかかる時間
     */
    public static int furnaceStartSmelt(final ServerLevel level, final BlockPos pos, final ItemStack ingredient,
                                        final net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe) {
        final org.bukkit.event.inventory.FurnaceStartSmeltEvent event = new org.bukkit.event.inventory.FurnaceStartSmeltEvent(
                bukkit(level, pos), CraftItemStack.asCraftMirror(ingredient),
                (org.bukkit.inventory.CookingRecipe<?>) recipe.toBukkitRecipe(), recipe.value().cookingTime());
        event.callEvent();

        return event.getTotalCookTime();
    }

// BlockEvents.smeltResult @26.1.1..
    /** {@link #furnaceSmelt} が決めた結果。登録が無ければ null(vanilla の結果のまま)。 */
    private static ItemStack smeltResult;

// BlockEvents.furnaceSmelt @26.3..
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

// BlockEvents.furnaceSmelt @26.1.1..26.2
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
                bukkit(level, pos), CraftItemStack.asCraftMirror(ingredient), CraftItemStack.asBukkitCopy(result),
                (org.bukkit.inventory.CookingRecipe<?>) recipe.toBukkitRecipe());

        if (!event.callEvent()) {
            return false;
        }

        final ItemStack replaced = CraftItemStack.asNMSCopy(event.getResult());
        final ItemStack slot = items.get(2);

        if (!replaced.isEmpty() && !slot.isEmpty() && !CraftItemStack.asCraftMirror(slot).isSimilar(event.getResult())) {
            return false;
        }

        smeltResult = replaced;

        return true;
    }


// BlockEvents.furnaceSmelt @1.20.2..1.21.1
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

// BlockEvents.furnaceSmelt @1.21.3..1.21.11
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


// BlockEvents.furnaceSmelt @1.20..1.20.1
    /**
     * FurnaceSmeltEvent。焼き上がりを結果の枠に入れる直前(呼び出し側で)。
     *
     * @return 入れる結果。取り消されたら null。差し替えた結果が枠の物と重ねられないときも null
     */
    public static ItemStack furnaceSmelt(final ServerLevel level, final BlockPos pos, final net.minecraft.core.NonNullList<ItemStack> items,
                                         final ItemStack ingredient, final ItemStack result,
                                         final net.minecraft.world.item.crafting.Recipe<?> recipe) { // 1.20.1 に RecipeHolder(1.20.2 から)は無い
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

// BlockEvents.smeltResult @26.1.1..
    /** {@link #furnaceSmelt} が true を返したときの、入れる結果。vanilla の結果のままなら null。 */
    public static ItemStack smeltResult() {
        return smeltResult;
    }

// BlockEvents.furnaceSmeltLevel @1.21.3..1.21.11
    private static ServerLevel furnaceSmeltLevel;
// @..1.17

    // 1.17.1 の FurnaceStartSmeltEvent は API に無い
// @end


// BlockEvents.furnaceSmelt @1.16.5..1.19.4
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


// BlockEvents.furnaceSmelt @..1.16.4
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

// BlockEvents.furnaceSmeltLevel @..1.21.1
    private static net.minecraft.world.level.Level furnaceSmeltLevel;
// BlockEvents.furnaceSmeltPos @..1.21.11
    private static BlockPos furnaceSmeltPos;

// BlockEvents.furnaceSmeltAt @1.21.3..1.21.11
    /** 焼き上がりを入れる前に、かまどの位置を置く(static な burn には渡らない)。 */
    public static void furnaceSmeltAt(final ServerLevel level, final BlockPos pos) {
        if (!listening(org.bukkit.event.inventory.FurnaceSmeltEvent.getHandlerList())) {
            return;
        }

        furnaceSmeltLevel = level;
        furnaceSmeltPos = pos;
    }

// BlockEvents.furnaceSmeltAt @..1.21.1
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

// BlockEvents.furnaceSmelt @1.21.3..1.21.11
    /** 位置を控えから取るメソッド。 */
    public static ItemStack furnaceSmelt(final net.minecraft.core.NonNullList<ItemStack> items, final ItemStack ingredient, final ItemStack result,
                                         final net.minecraft.world.item.crafting.RecipeHolder<? extends net.minecraft.world.item.crafting.AbstractCookingRecipe> recipe) {
        final ServerLevel level = furnaceSmeltLevel;
        final BlockPos pos = furnaceSmeltPos;
        furnaceSmeltLevel = null;
        furnaceSmeltPos = null;

        if (level == null || pos == null) {
            return result;
        }

        return furnaceSmelt(level, pos, items, ingredient, result, recipe);
    }

// BlockEvents.furnaceSmelt @1.20.2..1.21.1
    /**
     * FurnaceSmeltEvent。static な burn の中で、{@link #furnaceSmeltAt} が控えた位置で出す。
     * 重ねる先が同じ物なら、差し替えた結果の数から 1 を引いた分を先に足す(vanilla の行が 1 つ足す。Paper は結果の数だけ足す)。
     *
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

// BlockEvents.furnaceSmelt @..1.20.1
    /**
     * FurnaceSmeltEvent。static な burn の中で、{@link #furnaceSmeltAt} が控えた位置で出す。
     * 重ねる先が同じ物なら、差し替えた結果の数から 1 を引いた分を先に足す(vanilla の行が 1 つ足す。Paper は結果の数だけ足す)。
     *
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


// BlockEvents.furnaceAt @..1.21.1
    private static BlockPos furnaceAt;

// BlockEvents.furnaceAt @1.21.3..
    private static BlockPos furnaceAt;

    /** 経験値を出す前に、かまどの位置を置く(static な createExperience には渡らない)。 */
    public static void furnaceExpAt(final BlockPos pos) {
        if (!listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            return;
        }

        furnaceAt = pos;
    }

// BlockEvents.furnaceExp @1.21.11..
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

// BlockEvents.furnaceExp @1.21.3..1.21.10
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
                ? new org.bukkit.event.inventory.FurnaceExtractEvent(shifuTaker, bukkit(level, pos), org.bukkit.craftbukkit.inventory.CraftItemType.minecraftToBukkit(taken.getItem()), count, xp)
                : new org.bukkit.event.block.BlockExpEvent(bukkit(level, pos), xp);
        event.callEvent();

        return event.getExpToDrop();
    }

// BlockEvents.furnaceTaker @..1.21.1
    /** 結果の枠から取り出した人。FurnaceExtractEvent に載せる。 */
    private static ServerPlayer furnaceTaker;

// BlockEvents.furnaceTaken @..1.21.1
    /** 取り出した数と品。 */
    private static net.minecraft.world.item.ItemStack furnaceTaken;

// BlockEvents.furnaceCount @..1.21.1
    private static int furnaceCount;

// BlockEvents.furnaceTakeBy @..1.21.1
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

// BlockEvents.furnaceExp @1.20.4..1.21.1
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

// BlockEvents.furnaceExp @..1.20.2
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

// BlockEvents.cook @26.3..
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

// BlockEvents.cook @1.16.5..26.2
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

// BlockEvents.cook @..1.16.4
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

// BlockEvents.campfireStart @26.3..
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

// BlockEvents.campfireStart @1.21.3..26.2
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
                bukkit(campfire.getLevel(), campfire.getBlockPos()), CraftItemStack.asCraftMirror(placeItem),
                (org.bukkit.inventory.CampfireRecipe) recipe.toBukkitRecipe());
        event.callEvent();

        return event.getTotalCookTime();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 怪しい砂・トライアルスポナー・宝物庫

// BlockEvents.brush @1.20.1..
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

// BlockEvents.brush @..1.19.4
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

// BlockEvents.brush @1.20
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

        return !CraftEventFactory.callEntityChangeBlockEvent(user, brushable.getBlockPos(), next).isCancelled();
    }

// BlockEvents.brushDrop @1.21.3..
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

// BlockEvents.trialSpawn @1.21.3..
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

// BlockEvents.dispenseLoot @1.21.8..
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

// BlockEvents.dispenseLoot @1.21.3..1.21.7
    /**
     * BlockDispenseLootEvent。トライアルスポナーと宝物庫が報酬を出す直前。
     *
     * @return 出す物。取り消されたら null
     */
    public static List<ItemStack> dispenseLoot(final ServerLevel level, final BlockPos pos, final net.minecraft.world.entity.player.Player player,
                                               final List<ItemStack> loot) {
        if (!listening(org.bukkit.event.block.BlockDispenseLootEvent.getHandlerList())) {
            return loot;
        }

        // 1.21.7 の Paper は戦利品の表を渡さない(BlockDispenseLootEvent に表が載るのは 1.21.8 から)
        final org.bukkit.event.block.BlockDispenseLootEvent event = CraftEventFactory.callBlockDispenseLootEvent(level, pos, player, loot);

        if (event.isCancelled()) {
            return null;
        }

        return event.getDispensedLoot().stream().map(CraftItemStack::asNMSCopy).toList();
    }

// BlockEvents.vaultState @26.1.1..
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

// BlockEvents.vaultState @1.21.5..1.21.11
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
                org.bukkit.craftbukkit.block.data.CraftBlockData.toBukkit(from, org.bukkit.block.data.type.Vault.State.class),
                org.bukkit.craftbukkit.block.data.CraftBlockData.toBukkit(to, org.bukkit.block.data.type.Vault.State.class)).callEvent();
    }

// BlockEvents.vaultDisplay @1.21.3..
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
// @..1.19.2,1.20..1.21.1



// @..1.19.2
    // ------------------------------------------------------------ 錠
// @1.19..1.21.1

// @1.19.3..1.21.1

// @1.19.3..1.21.1,1.21.11..

    // ------------------------------------------------------------ 錠
// @end

// BlockEvents.listeningLockCheck @1.19.3..1.21.1,1.21.11..
    public static boolean listeningLockCheck() {
        return listening(io.papermc.paper.event.block.BlockLockCheckEvent.getHandlerList());
    }

// BlockEvents.listeningLockCheck @..1.18.2
    /** Paper-API に BlockLockCheckEvent が無いので常に false。 */
    public static boolean listeningLockCheck() {
        return false;
    }
// @1.19..1.19.2
    // BlockLockCheckEvent は Paper API に無い
// @end

    // ------------------------------------------------------------ ビーコン

// BlockEvents.beaconLevels @1.16.5..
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

// BlockEvents.beaconDeactivated @1.16.5..
    public static void beaconDeactivated(final Level level, final BlockPos pos) {
        if (level == null || !listening(io.papermc.paper.event.block.BeaconDeactivatedEvent.getHandlerList())) {
            return;
        }

        new io.papermc.paper.event.block.BeaconDeactivatedEvent(bukkit(level, pos)).callEvent();
    }

// BlockEvents.beaconEffect @1.21.3..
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
// @..1.15.2,1.16.5..1.21.1

// @end

    // ------------------------------------------------------------ ハチの巣を刈る

// BlockEvents.shearBlock @26.3..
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

// BlockEvents.shearBlock @1.21.3..26.2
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
                CraftItemStack.asCraftMirror(itemStack), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand), new ArrayList<>()).callEvent();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 生長と広がり(置く前に発火する形)

    /** 登録が無ければ true。重い式を引数に渡す前に短絡させるためのもの。 */
    public static boolean silentSpread() {
        return !listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList());
    }

    /** 登録が無ければ true。上と同じ。 */
    public static boolean silentGrow() {
        return !listening(org.bukkit.event.block.BlockGrowEvent.getHandlerList());
    }

// BlockEvents.spreadTo @26.1.1..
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

// BlockEvents.spreadTo @1.17.1..1.21.11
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

// BlockEvents.spreadTo @..1.17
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

// BlockEvents.growAt @26.1.1..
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

// BlockEvents.growAt @1.17.1..1.21.11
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

// BlockEvents.growAt @..1.17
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

// BlockEvents.amethystGrow @1.17..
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
// @..1.16.5

    // 1.17.1 のアメジストの芽(amethystGrow)は 1.16.5 に無い
// @end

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
// BlockEvents.cauldronFired @26.1.1..
    /** 手前で出し終えた。次の {@code lowerFillLevel} では出さない。 */
    private static boolean cauldronFired;

// BlockEvents.cauldronLowerBefore @26.1.1..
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

// BlockEvents.cauldronLowered @1.21.3..1.21.11
    /**
     * CauldronLevelChangeEvent(水位が 1 段下がる)。vanilla が置いたあと。
     * 理由が置かれていなければ UNKNOWN。
     *
     * <p>ただし: vanilla は瓶や防具の書き換えを先に済ませてから水位を下げるので、
     * 取り消しても手元の物は戻らない(Paper は下げる判定を先に行う)。
     */
    public static void cauldronLowered(final Level level, final BlockPos pos, final CraftBlockState before) {
        final Entity entity = cauldronEntity;
        final org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason reason = cauldronReason;
        cauldronEntity = null;
        cauldronReason = null;

        ShifuEvents.cauldronLevelChange(level, pos, before, entity,
                reason == null ? org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason.UNKNOWN : reason);
    }

// BlockEvents.cauldronLowered @26.1.1..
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

// BlockEvents.cauldronBefore @26.1.1..
    /** 大釜の水位のイベントの控えを取る。{@link ShifuEvents#blockChangeBefore} の言い換え。 */
    public static CraftBlockState cauldronBefore(final Level level, final BlockPos pos) {
        if (cauldronFired) {
            cauldronFired = false;

            return null;
        }

        return ShifuEvents.blockChangeBefore(level, pos, org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList());
    }


// BlockEvents.cauldronBefore @..1.21.1
    /** 大釜の水位のイベントの控えを取る。{@link ShifuEvents#blockChangeBefore} の言い換え。 */
    public static CraftBlockState cauldronBefore(final Level level, final BlockPos pos) {
        return ShifuEvents.blockChangeBefore(level, pos, org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList());
    }

// BlockEvents.cauldronBefore @1.21.3..1.21.11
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

// BlockEvents.lightningClearsCopper @1.20.1..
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

// BlockEvents.lightningClearsCopper @..1.20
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

// BlockEvents.chunkLoaded @26.1.1..
    /**
     * ChunkLoadEvent と ChunkPopulateEvent。チャンクが FULL になって読み込み済みになった直後(main の上)。
     * 新しく作ったチャンク(Paper の needsDecoration)なら、世界の BlockPopulator を Paper と同じ乱数で回してから
     * ChunkPopulateEvent を出す。BlockPopulator は登録が無くても回す(プラグインが世界に足したものだけ)。
     *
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

// BlockEvents.targetHit @1.16.4..1.21.1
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


// BlockEvents.moistureChange @..1.15.2,1.16.4..1.21.1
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

// BlockEvents.moistureChange @1.16.1..1.16.3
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

// BlockEvents.canBuildListening @..1.21.1
    /** BlockCanBuildEvent に登録があるか。vanilla の判定を作り直す前に見る。 */
    public static boolean canBuildListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BlockCanBuildEvent.getHandlerList());
    }

// BlockEvents.canBuild @1.20.1..1.21.1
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

// BlockEvents.canBuild @1.16.2..1.19.4
    /**
     * BlockCanBuildEvent。置けるかどうかの判定を返したあと、プラグインに委ねる。
     *
     * <p>1.19.4 のイベントは使った手を取らない。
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
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), allowed);
        event.callEvent();

        return event.isBuildable();
    }

// BlockEvents.canBuild @1.20
    /**
     * BlockCanBuildEvent。置けるかどうかの判定を返したあと、プラグインに委ねる。
     *
     * <p>1.20 のイベントは使った手を取らない。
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
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), allowed);
        event.callEvent();

        return event.isBuildable();
    }

// BlockEvents.canBuild @..1.16.1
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


// BlockEvents.bellRing @1.19.4..1.21.1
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


// BlockEvents.bellRing @1.16.2..1.19.3
    /**
     * BellRingEvent。鐘が鳴る直前。
     *
     * <p>CraftEventFactory に {@code handleBellRingEvent} は無い。Paper と同じく
     * ブロックと鳴らした者だけを載せて直に出す。
     *
     */
    public static boolean bellRing(final net.minecraft.world.level.Level level,
                                   final net.minecraft.core.BlockPos pos,
                                   final net.minecraft.core.Direction direction,
                                   final net.minecraft.world.entity.Entity entity) {
        if (!ShifuEvents.listening(io.papermc.paper.event.block.BellRingEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.block.BellRingEvent(bukkit(level, pos),
                entity == null ? null : entity.getBukkitEntity()).callEvent();
    }

// BlockEvents.bellResonateListening @1.19.4..1.21.1
    /** BellResonateEvent か BellRevealRaiderEvent に登録があるか。 */
    public static boolean bellResonateListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BellResonateEvent.getHandlerList())
                || ShifuEvents.listening(io.papermc.paper.event.block.BellRevealRaiderEvent.getHandlerList());
    }

// BlockEvents.bellResonateListening @1.16.5..1.19.3
    /**
     * BellRevealRaiderEvent に登録があるか。
     *
     * <p>Bukkit の BellResonateEvent は API に無い。
     */
    public static boolean bellResonateListening() {
        return ShifuEvents.listening(io.papermc.paper.event.block.BellRevealRaiderEvent.getHandlerList());
    }

// BlockEvents.bellResonate @1.20..1.21.1
    /**
     * BellResonateEvent と BellRevealRaiderEvent。鐘の共鳴で襲撃者が光る直前。
     *
     * <p>登録があるときだけ vanilla の絞り込みを作り直して呼ぶ。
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

// BlockEvents.bellResonate @1.19.4
    /**
     * BellResonateEvent と BellRevealRaiderEvent。鐘の共鳴で襲撃者が光る直前。
     *
     * <p>登録があるときだけ vanilla の絞り込みを作り直して呼ぶ。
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
                                    org.bukkit.craftbukkit.block.CraftBlock.at(entity.level, pos),
                                    (org.bukkit.entity.Raider) entity.getBukkitEntity()).callEvent()) {
                        return;
                    }

                    entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.GLOWING, 60));
                });
    }

// BlockEvents.bellResonate @1.18.2..1.19.3
    /**
     * BellRevealRaiderEvent。鐘の共鳴で襲撃者が光る直前。
     *
     * <p>登録があるときだけ vanilla の絞り込みを作り直して呼ぶ。
     * 光らせる中身({@code addEffect})は vanilla の {@code glow} と同じ。
     *
     */
    public static void bellResonate(final net.minecraft.world.level.Level level,
                                    final net.minecraft.core.BlockPos pos,
                                    final java.util.List<net.minecraft.world.entity.LivingEntity> heard) {
        for (final net.minecraft.world.entity.LivingEntity entity : heard) {
            if (!entity.isAlive() || entity.isRemoved() || !pos.closerToCenterThan(entity.position(), 48.0)
                    || !entity.getType().is(net.minecraft.tags.EntityTypeTags.RAIDERS)) {
                continue;
            }

            if (!new io.papermc.paper.event.block.BellRevealRaiderEvent(bukkit(level, pos),
                    (org.bukkit.entity.Raider) entity.getBukkitEntity()).callEvent()) {
                continue;
            }

            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.GLOWING, 60));
        }
    }

// BlockEvents.bellResonate @1.17..1.18.1
    /**
     * BellRevealRaiderEvent。鐘の共鳴で襲撃者が光る直前。
     *
     * <p>登録があるときだけ vanilla の絞り込みを作り直して呼ぶ。
     * 光らせる中身({@code addEffect})は vanilla の {@code glow} と同じ。
     *
     */
    public static void bellResonate(final net.minecraft.world.level.Level level,
                                    final net.minecraft.core.BlockPos pos,
                                    final java.util.List<net.minecraft.world.entity.LivingEntity> heard) {
        for (final net.minecraft.world.entity.LivingEntity entity : heard) {
            if (!entity.isAlive() || entity.isRemoved() || !pos.closerThan(entity.position(), 48.0)
                    || !entity.getType().is(net.minecraft.tags.EntityTypeTags.RAIDERS)) {
                continue;
            }

            if (!new io.papermc.paper.event.block.BellRevealRaiderEvent(bukkit(level, pos),
                    (org.bukkit.entity.Raider) entity.getBukkitEntity()).callEvent()) {
                continue;
            }

            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.GLOWING, 60));
        }
    }

// BlockEvents.bellResonate @1.16.5
    /**
     * BellRevealRaiderEvent。鐘の共鳴で襲撃者が光る直前。
     *
     * <p>登録があるときだけ vanilla の絞り込みを作り直して呼ぶ。
     * 光らせる中身({@code addEffect})は vanilla の {@code glow} と同じ。
     *
     */
    public static void bellResonate(final net.minecraft.world.level.Level level,
                                    final net.minecraft.core.BlockPos pos,
                                    final java.util.List<net.minecraft.world.entity.LivingEntity> heard) {
        for (final net.minecraft.world.entity.LivingEntity entity : heard) {
            if (!entity.isAlive() || entity.removed || !pos.closerThan(entity.position(), 48.0)
                    || !entity.getType().is(net.minecraft.tags.EntityTypeTags.RAIDERS)) {
                continue;
            }

            if (!new io.papermc.paper.event.block.BellRevealRaiderEvent(bukkit(level, pos),
                    (org.bukkit.entity.Raider) entity.getBukkitEntity()).callEvent()) {
                continue;
            }

            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.GLOWING, 60));
        }
    }

// BlockEvents.compostItem @1.19.4..1.21.1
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

// BlockEvents.compostItem @1.19.3
    /**
     * CompostItemEvent と EntityCompostItemEvent。コンポスターの中身が 1 段上がる直前。
     *
     * <p>Paper は上がらないときも出す。vanilla はその判定を乱数ごと 1 つの式で
     * 済ませていて、外から作り直すと乱数を 2 度引く。<b>出しているのは上がるときだけ。</b>
     *
     * <p>入れた相手は {@link #compostBy} で呼び手が渡したもの。
     *
     * @return 上げてよいか
     */
    public static boolean compostItem(final net.minecraft.world.level.LevelAccessor level,
                                      final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.item.ItemStack stack) {
        final net.minecraft.world.entity.Entity user = compostUser;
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




// BlockEvents.beaconEffect @1.20.5..1.21.1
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
// @..1.19.2

// @1.19..1.19.2
    // CompostItemEvent と EntityCompostItemEvent は Paper API に無い
// @1.16.2..1.18.2
    // CompostItemEvent と EntityCompostItemEvent は Paper API に無い(呼ぶ所は無かった)
// @..1.16.1

    // CompostItemEvent と EntityCompostItemEvent は Paper API に無い(呼ぶ所は無かった)
// @end

// BlockEvents.beaconEffect @..1.19.4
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




// BlockEvents.beaconEffect @1.20..1.20.4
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

// BlockEvents.inventoryPickup @..1.21.1
    /**
     * InventoryPickupItemEvent。ホッパーが落ちている物を吸う直前。
     *
     * <p>渡す入れ物は {@code CraftInventory} をそのまま作る。Paper は
     * 二重チェストなどを見分けているが、その振り分けは 1.20.6 のツリーに無い。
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

// BlockEvents.brewingStartListening @1.19.3..1.21.1
    /** BrewingStartEvent に登録があるか。 */
    public static boolean brewingStartListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BrewingStartEvent.getHandlerList());
    }

// BlockEvents.brewingStartListening @..1.18.2
    /** Paper-API に BrewingStartEvent が無いので常に false。 */
    public static boolean brewingStartListening() {
        return false;
    }

// BlockEvents.brewingStart @1.19.3..1.21.1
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

// BlockEvents.brewingStart @..1.18.2
    /**
     * BrewingStartEvent。醸造が始まる直後。
     *
     * <p>Paper-API に BrewingStartEvent が無いので vanilla の時間をそのまま返す。
     *
     * @return 醸造にかける時間
     */
    public static int brewingStart(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                   final net.minecraft.world.item.ItemStack ingredient, final int brewTime) {
        return brewTime;
    }

// BlockEvents.campfireStartListening @1.19.3..1.21.1
    /** CampfireStartEvent に登録があるか。 */
    public static boolean campfireStartListening() {
        return ShifuEvents.listening(org.bukkit.event.block.CampfireStartEvent.getHandlerList());
    }

// BlockEvents.campfireStartListening @..1.18.2
    /** Paper-API に CampfireStartEvent が無いので常に false。 */
    public static boolean campfireStartListening() {
        return false;
    }

// BlockEvents.campfireStart @1.20.2..1.21.1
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

// BlockEvents.campfireStart @1.19.3..1.20.1
    /**
     * CampfireStartEvent。焚き火に載せた直後。
     *
     * @return 焼くのにかける時間
     */
    public static int campfireStart(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final net.minecraft.world.item.ItemStack food,
                                    final net.minecraft.world.item.crafting.CampfireCookingRecipe recipe,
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

// BlockEvents.campfireStart @..1.18.2
    /**
     * CampfireStartEvent。焚き火に載せた直後。
     *
     * <p>Paper-API に CampfireStartEvent が無いので vanilla の時間をそのまま返す。
     *
     * @return 焼くのにかける時間
     */
    public static int campfireStart(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final net.minecraft.world.item.ItemStack food,
                                    final net.minecraft.world.item.crafting.CampfireCookingRecipe recipe,
                                    final int cookTime) {
        return cookTime;
    }


// BlockEvents.genericGameEvent @1.20.5..1.21.1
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


// BlockEvents.genericGameEvent @1.20.1..1.20.4
    /**
     * GenericGameEvent。ゲームイベントを配る直前。
     *
     * <p>Paper はプラグインが直した通知の半径を使う。vanilla は半径を
     * 局所変数に入れたあとの分岐で使い回すので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean genericGameEvent(final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.Entity source,
                                           final int radius) {
        if (!ShifuEvents.listening(org.bukkit.event.world.GenericGameEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.world.GenericGameEvent(
                org.bukkit.craftbukkit.CraftGameEvent.minecraftToBukkit(event),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld()),
                source == null ? null : source.getBukkitEntity(), radius,
                !org.bukkit.Bukkit.isPrimaryThread()).callEvent();
    }


// BlockEvents.genericGameEvent @1.19.4
    /**
     * GenericGameEvent。ゲームイベントを配る直前。
     *
     * <p>Paper はプラグインが直した通知の半径を使う。vanilla は半径を
     * 局所変数に入れたあとの分岐で使い回すので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean genericGameEvent(final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.Entity source,
                                           final int radius) {
        if (!ShifuEvents.listening(org.bukkit.event.world.GenericGameEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.world.GenericGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(
                        net.minecraft.core.registries.BuiltInRegistries.GAME_EVENT.getKey(event))),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld()),
                source == null ? null : source.getBukkitEntity(), radius,
                !org.bukkit.Bukkit.isPrimaryThread()).callEvent();
    }


// BlockEvents.genericGameEvent @1.20
    /**
     * GenericGameEvent。ゲームイベントを配る直前。
     *
     * <p>Paper はプラグインが直した通知の半径を使う。vanilla は半径を
     * 局所変数に入れたあとの分岐で使い回すので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean genericGameEvent(final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.Entity source,
                                           final int radius) {
        if (!ShifuEvents.listening(org.bukkit.event.world.GenericGameEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.world.GenericGameEvent(
                // 1.20 の Paper はキーで引く(CraftGameEvent は 1.20.1 から)
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(
                        net.minecraft.core.registries.BuiltInRegistries.GAME_EVENT.getKey(event))),
                org.bukkit.craftbukkit.util.CraftLocation.toBukkit(pos, level.getWorld()),
                source == null ? null : source.getBukkitEntity(), radius,
                !org.bukkit.Bukkit.isPrimaryThread()).callEvent();
    }


// BlockEvents.genericGameEvent @1.19.3
    /**
     * GenericGameEvent。ゲームイベントを配る直前。
     *
     * <p>Paper はプラグインが直した通知の半径を使う。vanilla は半径を
     * 局所変数に入れたあとの分岐で使い回すので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean genericGameEvent(final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.Entity source,
                                           final int radius) {
        if (!ShifuEvents.listening(org.bukkit.event.world.GenericGameEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.world.GenericGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(
                        net.minecraft.core.registries.BuiltInRegistries.GAME_EVENT.getKey(event))),
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                source == null ? null : source.getBukkitEntity(), radius,
                !org.bukkit.Bukkit.isPrimaryThread()).callEvent();
    }


// BlockEvents.inventoryMoveItem @1.20.2..1.21.1
    /**
     * InventoryMoveItemEvent。ホッパーなどが 1 個ずつ移す直前。
     *
     * <p>渡す入れ物は {@code CraftInventory} をそのまま作る。Paper は
     * 二重チェストなどを見分けているが、その振り分けは 1.20.6 のツリーに無い。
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


// BlockEvents.brew @1.20.5..1.21.1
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
// @..1.16.5,1.19..1.19.2

// @1.19..1.19.2
    // BrewingStartEvent と CampfireStartEvent は 1.19.1 の Bukkit API に無い
// @end


// BlockEvents.genericGameEvent @1.19..1.19.2
    /**
     * GenericGameEvent。ゲームイベントを配る直前。
     *
     * <p>Paper はプラグインが直した通知の半径を使う。vanilla は半径を
     * 局所変数に入れたあとの分岐で使い回すので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean genericGameEvent(final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.Entity source,
                                           final int radius) {
        if (!ShifuEvents.listening(org.bukkit.event.world.GenericGameEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.world.GenericGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(
                        net.minecraft.core.Registry.GAME_EVENT.getKey(event))),
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                source == null ? null : source.getBukkitEntity(), radius,
                !org.bukkit.Bukkit.isPrimaryThread()).callEvent();
    }


// BlockEvents.genericGameEvent @1.17..1.18.2
    /**
     * GenericGameEvent。ゲームイベントを配る直前。
     *
     * <p>Paper はプラグインが直した通知の半径を使う。vanilla は半径を
     * 局所変数に入れたあとの分岐で使い回すので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean genericGameEvent(final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.core.BlockPos pos,
                                           final net.minecraft.world.entity.Entity source,
                                           final int radius) {
        if (!ShifuEvents.listening(org.bukkit.event.world.GenericGameEvent.getHandlerList())) {
            return true;
        }

        return new org.bukkit.event.world.GenericGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(
                        net.minecraft.core.Registry.GAME_EVENT.getKey(event))),
                new org.bukkit.Location(level.getWorld(), pos.getX(), pos.getY(), pos.getZ()),
                source == null ? null : source.getBukkitEntity(), radius).callEvent();
    }
// @..1.16.5

    // 1.17.1 の GenericGameEvent(ゲームイベント)は 1.16.5 に無い
// @end


// BlockEvents.inventoryMoveItem @..1.19.4
    /**
     * InventoryMoveItemEvent。ホッパーなどが 1 個ずつ移す直前。
     *
     * <p>渡す入れ物は {@code CraftInventory} をそのまま作る。Paper は
     * 二重チェストなどを見分けているが、その振り分けは 1.19.4 のツリーに無い。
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


// BlockEvents.inventoryMoveItem @1.20..1.20.1
    /**
     * InventoryMoveItemEvent。ホッパーなどが 1 個ずつ移す直前。
     *
     * <p>渡す入れ物は {@code CraftInventory} をそのまま作る。Paper は
     * 二重チェストなどを見分けているが、その振り分けは 1.20.6 のツリーに無い。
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

        // 1.20.1 の Paper のホッパーは InventoryMoveItemEvent を出す(PaperInventoryMoveItemEvent は 1.20.2 から)
        return new org.bukkit.event.inventory.InventoryMoveItemEvent(
                new org.bukkit.craftbukkit.inventory.CraftInventory(from),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                new org.bukkit.craftbukkit.inventory.CraftInventory(to),
                from instanceof net.minecraft.world.level.block.entity.Hopper).callEvent();
    }


// BlockEvents.brew @1.17.1..1.20.4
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
        final java.util.List<org.bukkit.inventory.ItemStack> results = new java.util.ArrayList<>();

        for (int i = 0; i < 3; i++) {
            results.add(i, org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(
                    net.minecraft.world.item.alchemy.PotionBrewing.mix(ingredient, slots.get(i))));
        }

        return new org.bukkit.event.inventory.BrewEvent(block,
                (org.bukkit.inventory.BrewerInventory) state.getInventory(), results, fuel).callEvent();
    }


// BlockEvents.brew @..1.16.5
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


// BlockEvents.brew @1.17
    /**
     * BrewEvent。醸造が終わって中身を書き換える直前。
     *
     * <p>1.17 の BrewEvent は結果を持たない(結果を書き換える API は 1.17.1 から)。
     * Paper 1.17 も取り消しだけを見る。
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


// BlockEvents.dragonEggForm @1.17.1..1.21.1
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


// BlockEvents.dragonEggForm @1.16.5..1.17
    /** DragonEggFormEvent。ドラゴンを倒して卵を置く直前。 */
    public static boolean dragonEggForm(final net.minecraft.server.level.ServerLevel level,
                                        final net.minecraft.core.BlockPos pos,
                                        final net.minecraft.world.level.dimension.end.EndDragonFight fight) {
        if (!ShifuEvents.listening(io.papermc.paper.event.block.DragonEggFormEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.craftbukkit.block.CraftBlockState state =
                org.bukkit.craftbukkit.block.CraftBlockState.getBlockState(level, pos);
        state.setData(net.minecraft.world.level.block.Blocks.DRAGON_EGG.defaultBlockState());

        return new io.papermc.paper.event.block.DragonEggFormEvent(
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos), state,
                new org.bukkit.craftbukkit.boss.CraftDragonBattle(fight)).callEvent();
    }



// BlockEvents.pistonMove @..1.15.2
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


// BlockEvents.pistonMove @1.16.1..1.21.1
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

// BlockEvents.pistonRetractEmpty @..1.21.1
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


// BlockEvents.borderBounds @1.16.5..1.21.1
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

// BlockEvents.borderCenter @1.16.5..1.21.1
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


// BlockEvents.sculkBloom @1.20.1..1.21.1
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




// BlockEvents.sculkSourceArm @1.19..1.19.4
    /**
     * スカルクカタリストが広げる間、BlockSpreadEvent の広がった元をカタリストにする
     * ({@code CraftEventFactory.sourceBlockOverride}、SPIGOT-7068)。
     *
     * <p>読むのは {@link ShifuEvents#blockSpread} だけで、そこへは BlockSpreadEvent の登録が
     * あるときしか来ない。CraftBukkit はカタリストの tick ごとに登録の有無に関係なく入れて外していた。
     *
     */
    public static void sculkSourceArm(final net.minecraft.core.BlockPos catalyst) {
        if (ShifuEvents.listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList())) {
            org.bukkit.craftbukkit.event.CraftEventFactory.sourceBlockOverride = catalyst;
        }
    }

// BlockEvents.sculkSourceDone @1.19..1.19.4
    /** {@link #sculkSourceArm} で入れたものを外す。 */
    public static void sculkSourceDone() {
        if (org.bukkit.craftbukkit.event.CraftEventFactory.sourceBlockOverride != null) {
            org.bukkit.craftbukkit.event.CraftEventFactory.sourceBlockOverride = null;
        }
    }





// BlockEvents.dispenseArmor @..1.15.2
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


// BlockEvents.dispenseArmor @1.16.1..1.16.4,1.19..1.19.2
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




// BlockEvents.dispenseArmor @1.16.5..1.18.2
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
// @..1.19.2,1.20


// @1.20
    // SculkBloomEvent は 1.20 の Bukkit API に無い
// @end

// BlockEvents.sculkSourceArm @1.20..1.21.1
    /**
     * スカルクカタリストが広げる間、BlockSpreadEvent の広がった元をカタリストにする
     * ({@code CraftEventFactory.sourceBlockOverride}、SPIGOT-7068)。
     *
     * <p>読むのは {@link ShifuEvents#blockSpread} だけで、そこへは BlockSpreadEvent の登録が
     * あるときしか来ない。CraftBukkit はカタリストの tick ごとに登録の有無に関係なく入れて外していた。
     *
     */
    public static void sculkSourceArm(final BlockPos catalyst) {
        if (ShifuEvents.listening(org.bukkit.event.block.BlockSpreadEvent.getHandlerList())) {
            CraftEventFactory.sourceBlockOverride = catalyst;
        }
    }

// BlockEvents.sculkSourceDone @1.20..1.21.1
    /** {@link #sculkSourceArm} で入れたものを外す。 */
    public static void sculkSourceDone() {
        if (CraftEventFactory.sourceBlockOverride != null) {
            CraftEventFactory.sourceBlockOverride = null;
        }
    }


// BlockEvents.dispenseArmor @1.20.2..1.21.1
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


// BlockEvents.dispenseArmor @1.19.3..1.20.1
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
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(armor.copyWithCount(1)).clone(),
                (org.bukkit.craftbukkit.entity.CraftLivingEntity) target.getBukkitEntity()).callEvent();
    }


// BlockEvents.breakProgress @1.20.4..1.21.1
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
// @..1.19.2
    // BlockBreakProgressUpdateEvent は Paper API に無い
// @end

// BlockEvents.StructureSearch @1.19..1.19.2
    /** StructuresLocateEvent の結果。取り消し、プラグインの答え、差し替えた探す条件。 */
    public record StructureSearch(
            com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> result,
            net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
            BlockPos pos, int radius, boolean unexplored, boolean cancelled) {
    }

// BlockEvents.structuresLocate @1.19.2
    /**
     * StructuresLocateEvent。構造物を探し始める直前(findNearestMapStructure の頭)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * 1.19.2 の API は {@code ConfiguredStructure} の並びを取り、Paper の {@code PaperRegistry} が写す。
     *
     *
     * @return 登録が無い、または写せる構造物が無ければ null
     */
    public static StructureSearch structuresLocate(final ServerLevel level,
                                                   final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
                                                   final BlockPos center, final int radius, final boolean findUnexplored) {
        if (!ShifuEvents.listening(io.papermc.paper.event.world.StructuresLocateEvent.getHandlerList())) {
            return null;
        }

        final var registry = io.papermc.paper.registry.PaperRegistry.getRegistry(
                io.papermc.paper.registry.RegistryKey.CONFIGURED_STRUCTURE_REGISTRY);
        final java.util.List<io.papermc.paper.world.structure.ConfiguredStructure> api = new java.util.ArrayList<>();
        registry.convertToApi(structures, api::add, false);

        if (api.isEmpty()) {
            return null;
        }

        final io.papermc.paper.event.world.StructuresLocateEvent event = new io.papermc.paper.event.world.StructuresLocateEvent(
                level.getWorld(), io.papermc.paper.util.MCUtil.toLocation(level, center), api, radius, findUnexplored);

        if (!event.callEvent()) {
            return new StructureSearch(null, structures, center, radius, findUnexplored, true);
        }

        if (event.getResult() != null) {
            return new StructureSearch(com.mojang.datafixers.util.Pair.of(io.papermc.paper.util.MCUtil.toBlockPosition(event.getResult().position()),
                    registry.getMinecraftHolder(event.getResult().configuredStructure())),
                    structures, center, radius, findUnexplored, false);
        }

        return new StructureSearch(null,
                net.minecraft.core.HolderSet.direct(registry::getMinecraftHolder, event.getConfiguredStructures()),
                io.papermc.paper.util.MCUtil.toBlockPosition(event.getOrigin()), event.getRadius(), event.shouldFindUnexplored(), false);
    }

// BlockEvents.structuresLocate @1.19..1.19.1
    /**
     * StructuresLocateEvent。構造物を探し始める直前(findNearestMapStructure の頭)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * API は {@code ConfiguredStructure} の並びを取り、Paper の {@code PaperRegistry} が写す。
     *
     *
     * @return 登録が無い、または写せる構造物が無ければ null
     */
    public static StructureSearch structuresLocate(final ServerLevel level,
                                                   final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
                                                   final BlockPos center, final int radius, final boolean findUnexplored) {
        if (!ShifuEvents.listening(io.papermc.paper.event.world.StructuresLocateEvent.getHandlerList())) {
            return null;
        }

        final var registry = io.papermc.paper.registry.PaperRegistry.getRegistry(
                io.papermc.paper.registry.RegistryKey.CONFIGURED_STRUCTURE_REGISTRY);
        final java.util.List<io.papermc.paper.world.structure.ConfiguredStructure> api = new java.util.ArrayList<>();
        registry.convertToApi(structures, api::add, false);

        if (api.isEmpty()) {
            return null;
        }

        final io.papermc.paper.event.world.StructuresLocateEvent event = new io.papermc.paper.event.world.StructuresLocateEvent(
                level.getWorld(), net.minecraft.server.MCUtil.toLocation(level, center), api, radius, findUnexplored);

        if (!event.callEvent()) {
            return new StructureSearch(null, structures, center, radius, findUnexplored, true);
        }

        if (event.getResult() != null) {
            return new StructureSearch(com.mojang.datafixers.util.Pair.of(net.minecraft.server.MCUtil.toBlockPosition(event.getResult().position()),
                    registry.getMinecraftHolder(event.getResult().configuredStructure())),
                    structures, center, radius, findUnexplored, false);
        }

        return new StructureSearch(null,
                net.minecraft.core.HolderSet.direct(registry::getMinecraftHolder, event.getConfiguredStructures()),
                net.minecraft.server.MCUtil.toBlockPosition(event.getOrigin()), event.getRadius(), event.shouldFindUnexplored(), false);
    }

// BlockEvents.StructureSearch @1.18.2
    /** StructuresLocateEvent の結果。取り消し、プラグインの答え、差し替えた探す条件。 */
    public record StructureSearch(
            com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature<?, ?>>> result,
            net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature<?, ?>> structures,
            BlockPos pos, int radius, boolean unexplored, boolean cancelled) {
    }

// BlockEvents.structuresLocate @1.18.2
    /**
     * StructuresLocateEvent。構造物を探し始める直前(findNearestMapFeature の頭)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * 1.18.2 の API は {@code ConfiguredStructure} の並びを取り、Paper の {@code PaperRegistry} が写す。
     *
     *
     * @return 登録が無い、または写せる構造物が無ければ null
     */
    public static StructureSearch structuresLocate(final ServerLevel level,
                                                   final net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature<?, ?>> structures,
                                                   final BlockPos center, final int radius, final boolean findUnexplored) {
        if (!ShifuEvents.listening(io.papermc.paper.event.world.StructuresLocateEvent.getHandlerList())) {
            return null;
        }

        final var registry = io.papermc.paper.registry.PaperRegistry.getRegistry(
                io.papermc.paper.registry.RegistryKey.CONFIGURED_STRUCTURE_REGISTRY);
        final java.util.List<io.papermc.paper.world.structure.ConfiguredStructure> api = new java.util.ArrayList<>();
        for (final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredStructureFeature<?, ?>> one : structures) {
            api.add(registry.convertToApi(one));
        }

        if (api.isEmpty()) {
            return null;
        }

        final io.papermc.paper.event.world.StructuresLocateEvent event = new io.papermc.paper.event.world.StructuresLocateEvent(
                level.getWorld(), net.minecraft.server.MCUtil.toLocation(level, center), api, radius, findUnexplored);

        if (!event.callEvent()) {
            return new StructureSearch(null, structures, center, radius, findUnexplored, true);
        }

        if (event.getResult() != null) {
            return new StructureSearch(com.mojang.datafixers.util.Pair.of(net.minecraft.server.MCUtil.toBlockPosition(event.getResult().position()),
                    registry.getMinecraftHolder(event.getResult().configuredStructure())),
                    structures, center, radius, findUnexplored, false);
        }

        return new StructureSearch(null,
                net.minecraft.core.HolderSet.direct(registry::getMinecraftHolder, event.getConfiguredStructures()),
                net.minecraft.server.MCUtil.toBlockPosition(event.getOrigin()), event.getRadius(), event.shouldFindUnexplored(), false);
    }

// BlockEvents.borderFinish @1.16.5..1.17.1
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


// BlockEvents.borderFinish @1.18..1.19.2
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
// @..1.20.2

// @..1.15.2,1.16.5..1.20.2

// @1.19.3..1.20.2
    // BlockBreakProgressUpdateEvent は Paper API に無い
// @end

// BlockEvents.StructureSearch @1.19.3..1.21.1
    /** StructuresLocateEvent の結果。取り消し、プラグインの答え、差し替えた探す条件。 */
    public record StructureSearch(
            com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> result,
            net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures,
            BlockPos pos, int radius, boolean unexplored, boolean cancelled) {
    }

// BlockEvents.structuresLocate @1.20.4..1.21.1
    /**
     * StructuresLocateEvent。構造物を探し始める直前(findNearestMapStructure の頭)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * API に写せない構造物は飛ばし、1 つも写せなければ出さない。
     *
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

// BlockEvents.structuresLocate @1.20..1.20.2
    /**
     * StructuresLocateEvent。構造物を探し始める直前(findNearestMapStructure の頭)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * API に写せない構造物は飛ばし、1 つも写せなければ出さない。
     *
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
            final org.bukkit.generator.structure.Structure bukkit = org.bukkit.craftbukkit.generator.structure.CraftStructure.minecraftToBukkit(one.value(), level.registryAccess());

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

// BlockEvents.structuresLocate @1.19.3..1.19.4
    /**
     * StructuresLocateEvent。構造物を探し始める直前(findNearestMapStructure の頭)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * API に写せない構造物は飛ばし、1 つも写せなければ出さない。
     *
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
            final org.bukkit.generator.structure.Structure bukkit = org.bukkit.craftbukkit.generator.strucutre.CraftStructure.minecraftToBukkit(one.value(), level.registryAccess());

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
                    registry.wrapAsHolder(org.bukkit.craftbukkit.generator.strucutre.CraftStructure.bukkitToMinecraft(event.getResult().structure()))),
                    structures, center, radius, findUnexplored, false);
        }

        return new StructureSearch(null,
                net.minecraft.core.HolderSet.direct(one -> registry.wrapAsHolder(org.bukkit.craftbukkit.generator.strucutre.CraftStructure.bukkitToMinecraft(one)), event.getStructures()),
                io.papermc.paper.util.MCUtil.toBlockPosition(event.getOrigin()), event.getRadius(), event.shouldFindUnexplored(), false);
    }


// BlockEvents.borderFinish @1.19.3..1.21.1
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


// BlockEvents.structureSpawn @1.20.4..1.21.1
    /**
     * AsyncStructureSpawnEvent。構造物の置き場所が決まった直後、
     * チャンクへ書き込む手前。
     *
     * <p>世界生成の担い手の上で走るので、Paper と同じく main ではない。
     *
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


// BlockEvents.structureSpawn @1.20..1.20.2
    /**
     * AsyncStructureSpawnEvent。構造物の置き場所が決まった直後、
     * チャンクへ書き込む手前。
     *
     * <p>世界生成の担い手の上で走るので、Paper と同じく main ではない。
     *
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
                org.bukkit.craftbukkit.generator.structure.CraftStructure.minecraftToBukkit(
                        structure, accessor.level.registryAccess()),
                new org.bukkit.util.BoundingBox(box.minX(), box.minY(), box.minZ(),
                        box.maxX(), box.maxY(), box.maxZ()),
                pos.x, pos.z).callEvent();
    }


// BlockEvents.structureSpawn @1.19.4
    /**
     * AsyncStructureSpawnEvent。構造物の置き場所が決まった直後、
     * チャンクへ書き込む手前。
     *
     * <p>世界生成の担い手の上で走るので、Paper と同じく main ではない。
     *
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
                org.bukkit.craftbukkit.generator.strucutre.CraftStructure.minecraftToBukkit(
                        structure, accessor.level.registryAccess()),
                new org.bukkit.util.BoundingBox(box.minX(), box.minY(), box.minZ(),
                        box.maxX(), box.maxY(), box.maxZ()),
                pos.x, pos.z).callEvent();
    }


// BlockEvents.structureAccess @1.20.2..1.21.1
    /** 構造物を書き込むあいだだけ差し替える世界。担い手ごとに 1 つ。 */
    private static final ThreadLocal<org.bukkit.craftbukkit.util.TransformerGeneratorAccess> structureAccess =
            new ThreadLocal<>();

// BlockEvents.structureAccess @1.20.2..1.21.1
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

// BlockEvents.structureAccessDone @1.20.2..1.21.1
    /** 1 チャンク分の部品を書き終えたところ。包みを片付ける。 */
    public static void structureAccessDone() {
        final org.bukkit.craftbukkit.util.TransformerGeneratorAccess access = structureAccess.get();

        if (access == null) {
            return;
        }

        structureAccess.remove();
        access.getStructureTransformer().discard();
    }
// @1.16.1..1.18.2
    // AsyncStructureSpawnEvent は Paper API に無い(呼ぶ所は無かった)
// @end


// BlockEvents.structureAccess @1.16.1..1.18.2
    /**
     * AsyncStructureGenerateEvent。構造物の部品を書き込む直前。
     *
     * <p>Paper-API に AsyncStructureGenerateEvent が無いので何もしない。
     *
     * @return 書き込み先の世界
     */
    public static net.minecraft.world.level.WorldGenLevel structureAccess(
            final net.minecraft.world.level.WorldGenLevel world,
            final net.minecraft.world.level.StructureFeatureManager accessor,
            final net.minecraft.world.level.levelgen.structure.StructureStart start,
            final net.minecraft.world.level.levelgen.structure.BoundingBox box,
            final net.minecraft.world.level.ChunkPos pos) {
        return world;
    }
// @..1.18.2,1.19.3

// @1.16.1..1.18.2
    // AsyncStructureGenerateEvent は Paper API に無い(呼ぶ所は無かった)
// @1.16.1..1.18.2,1.19.3

// @1.19..1.19.3
    // AsyncStructureSpawnEvent は Paper-API に無い
// @end


// BlockEvents.structureAccess @1.19..1.19.4
    /**
     * AsyncStructureGenerateEvent。構造物の部品を書き込む直前。
     *
     * @return 書き込み先の世界
     */
    public static net.minecraft.world.level.WorldGenLevel structureAccess(
            final net.minecraft.world.level.WorldGenLevel world,
            final net.minecraft.world.level.StructureManager accessor,
            final net.minecraft.world.level.levelgen.structure.StructureStart start,
            final net.minecraft.world.level.levelgen.structure.BoundingBox box,
            final net.minecraft.world.level.ChunkPos pos) {
        // AsyncStructureGenerateEvent は Paper API に無い。
        return world;
    }
// @1.19..1.20.1

// @1.19..1.19.4
    // AsyncStructureGenerateEvent は Paper API に無い(呼ぶ所は無かった)
// @1.19..1.20.1

// @1.20..1.20.1
    // AsyncStructureGenerateEvent は Paper API に無い
// @..1.21.1


    // ------------------------------------------------------------ 木の育ち
// @end

// BlockEvents.hasCapturedTreeBlock @1.15.2..1.21.1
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
     */
    public static boolean hasCapturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.containsKey(pos);
    }

// BlockEvents.hasCapturedTreeBlock @..1.15.1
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
     */
    public static boolean hasCapturedTreeBlock(final Level level, final BlockPos pos) {
        return capturedAt(level, pos) != null;
    }

// BlockEvents.capturedTreeBlock @1.15.2..1.21.1
    /** 控えた状態。{@link #hasCapturedTreeBlock} が true のときだけ呼ぶ。 */
    public static BlockState capturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.get(pos).getHandle();
    }

// BlockEvents.capturedTreeBlock @..1.15.1
    /** 控えた状態。{@link #hasCapturedTreeBlock} が true のときだけ呼ぶ。 */
    public static BlockState capturedTreeBlock(final Level level, final BlockPos pos) {
        return capturedAt(level, pos).getHandle();
    }

// BlockEvents.captureTreeBlock @1.15.2..1.21.1
    /**
     * 木が育つあいだのブロックを控える。{@code Level.setBlock} の先頭。
     *
     * <p>StructureGrowEvent と BlockFertilizeEvent は「どの位置が変わったか」を
     * プラグインに渡し、外された分は置かない。位置は生成の中で決まるので、
     * 置く手前で押さえるほかない。押さえるのは
     * {@code captureTreeGeneration} を立てているあいだだけで、立てるのは
     * 聞き手がいるときだけなので、いないときは真偽値 1 つの比較で終わる。
     *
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

// BlockEvents.treeType @1.19.3..1.21.1
    /**
     * 育てようとしている木の種類を控える。{@code TreeGrower.growTree} の中、
     * 生成物が決まった直後。StructureGrowEvent が種類を要る。
     *
     * <p>控えている最中でなければ何もしない。Paper は知らない生成物で例外を
     * 投げるが、MOD が足したツリーで落ちるので、Shifu は種類を空のままにする
     * (StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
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

// BlockEvents.treeType @1.18.2..1.19.2
    /**
     * 育てようとしている木の種類を控える。{@code TreeGrower.growTree} の中、
     * 生成物が決まった直後。StructureGrowEvent が種類を要る。
     *
     * <p>控えている最中でなければ何もしない。Paper は知らない生成物で例外を
     * 投げるが、MOD が足したツリーで落ちるので、Shifu は種類を空のままにする
     * (StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     */
    public static void treeType(final Level level,
                                final net.minecraft.core.Holder<? extends
                                        net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> holder) {
        if (!level.captureTreeGeneration) {
            return;
        }

        // getConfiguredFeature は Holder<? extends ConfiguredFeature<?, ?>> を返すので、
        // unwrapKey() のキーも capture になる。raw を挟んで ConfiguredFeature<?, ?> のキーに戻す。
        @SuppressWarnings("unchecked")
        final net.minecraft.resources.ResourceKey<
                net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> key =
                        (net.minecraft.resources.ResourceKey<
                                net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>>)
                                (net.minecraft.resources.ResourceKey<?>) holder.unwrapKey().orElse(null);

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(key);
    }

// BlockEvents.treeType @1.16.1..1.17.1
    /**
     * 育てようとしている木の種類を控える。{@code TreeGrower.growTree} の中、
     * 生成物が決まった直後。StructureGrowEvent が種類を要る。
     *
     * <p>控えている最中でなければ何もしない。Paper は知らない生成物で例外を
     * 投げるが、MOD が足したツリーで落ちるので、Shifu は種類を空のままにする
     * (StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     * <p>1.17.1 は生成物を Holder ではなく ConfiguredFeature のまま返し、Paper は Features の定数と
     * 同じものかで見分ける(AbstractTreeGrower.setTreeType)。
     *
     * <p>読んだ位置(Paper 1.17.1):
     *   Paper-Server の HEAD:src/main/java/net/minecraft/world/level/block/grower/AbstractTreeGrower.java:34,62-102
     */
    public static void treeType(final Level level,
                                final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> feature) {
        if (!level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
    }

// BlockEvents.treeType @1.18..1.18.1
    /**
     * 育てようとしている木の種類を控える。{@code TreeGrower.growTree} の中、
     * 生成物が決まった直後。StructureGrowEvent が種類を要る。
     *
     * <p>控えている最中でなければ何もしない。Paper は知らない生成物で例外を
     * 投げるが、MOD が足したツリーで落ちるので、Shifu は種類を空のままにする
     * (StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     */
    public static void treeType(final Level level,
                                final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> feature) {
        if (!level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
    }

// BlockEvents.treeTypeOf @1.20.6..1.21.1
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
            return org.bukkit.TreeType.MEGA_PINE;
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

// BlockEvents.treeTypeOf @1.20..1.20.5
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

// BlockEvents.capturedAt @..1.15.1
    /**
     * CraftBukkit は控えを位置の表ではなく CraftBlockState の並び(ArrayList)で持つ。位置で探す。
     *
     */
    private static CraftBlockState capturedAt(final Level level, final BlockPos pos) {
        for (final CraftBlockState previous : level.capturedBlockStates) {
            if (previous.getPosition().equals(pos)) {
                return previous;
            }
        }

        return null;
    }

// BlockEvents.captureTreeBlock @..1.15.1
    /**
     * 木が育つあいだのブロックを控える。{@code Level.setBlock} の先頭。
     *
     * <p>StructureGrowEvent と BlockFertilizeEvent は「どの位置が変わったか」を
     * プラグインに渡し、外された分は置かない。位置は生成の中で決まるので、
     * 置く手前で押さえるほかない。押さえるのは
     * {@code captureTreeGeneration} を立てているあいだだけで、立てるのは
     * 聞き手がいるときだけなので、いないときは真偽値 1 つの比較で終わる。
     *
     */
    public static boolean captureTreeBlock(final Level level, final BlockPos pos,
                                           final BlockState state, final int flags) {
        // Paper の Level.setBlock と同じ。同じ位置の控えは外して、新しい状態を末尾に置き直す
        CraftBlockState captured = capturedAt(level, pos);

        if (captured != null) {
            level.capturedBlockStates.remove(captured);
        } else {
            captured = CraftBlockState.getBlockState(level, pos, flags);
        }

        captured.setData(state);
        level.capturedBlockStates.add(captured);

        return true;
    }

// BlockEvents.treeType @1.15..1.15.2
    /**
     * 育てようとしている木の種類を控える。{@code TreeGrower.growTree} の中、
     * 生成物が決まった直後。StructureGrowEvent が種類を要る。
     *
     * <p>控えている最中でなければ何もしない。Paper は知らない生成物で例外を
     * 投げるが、MOD が足したツリーで落ちるので、Shifu は種類を空のままにする
     * (StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     * <p>1.15.2 には Features の定数が無く、Paper は ConfiguredFeature の設定(config)が BiomeDefaultFeatures の
     * 定数と同じものかで見分ける(AbstractTreeGrower.setTreeType)。
     *
     */
    public static void treeType(final net.minecraft.world.level.LevelAccessor accessor,
                                final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> feature) {
        if (!(accessor instanceof Level level) || !level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
    }

// BlockEvents.treeType @..1.14.4
    /**
     * 育てようとしている木の種類を控える。{@code TreeGrower.growTree} の中、
     * 生成物が決まった直後。StructureGrowEvent が種類を要る。
     *
     * <p>控えている最中でなければ何もしない。Paper は知らない生成物で例外を
     * 投げるが、MOD が足したツリーで落ちるので、Shifu は種類を空のままにする
     * (StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     * <p>1.15.2 には Features の定数が無く、Paper は ConfiguredFeature の設定(config)が BiomeDefaultFeatures の
     * 定数と同じものかで見分ける(AbstractTreeGrower.setTreeType)。
     *
     */
    public static void treeType(final net.minecraft.world.level.LevelAccessor accessor,
                                final net.minecraft.world.level.levelgen.feature.AbstractTreeFeature<?> feature) {
        if (!(accessor instanceof Level level) || !level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
    }


// BlockEvents.armTreeGrow @..1.19.4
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

// BlockEvents.armTreeGrow @1.20..1.21.1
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

// BlockEvents.treeGrow @..1.21.1
    /** StructureGrowEvent。苗木が自分で育ったとき。 */
    public static void treeGrow(final Level level, final BlockPos pos) {
        fireGrow(level, pos, null, false, false);
    }

// BlockEvents.fertilize @..1.21.1
    /** StructureGrowEvent と BlockFertilizeEvent。骨粉をまいたとき。 */
    public static void fertilize(final Level level, final BlockPos pos, final Entity user) {
        fireGrow(level, pos, user instanceof ServerPlayer player ? player : null, true, true);
    }

// BlockEvents.fireGrow @1.20.4..1.21.1
    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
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

// BlockEvents.insertLecternBook @1.21.1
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
                CraftItemStack.asCraftMirror(book.copyWithCount(1))).callEvent();
    }

// BlockEvents.trialSpawn @1.21..1.21.1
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

// BlockEvents.dispenseLoot @1.21.1
    /**
     * BlockDispenseLootEvent。トライアルスポナーと宝物庫が報酬を出す直前。
     *
     * @return 出す物。取り消されたら null
     */
    public static List<ItemStack> dispenseLoot(final ServerLevel level, final BlockPos pos, final net.minecraft.world.entity.player.Player player,
                                               final List<ItemStack> loot) {
        if (!listening(org.bukkit.event.block.BlockDispenseLootEvent.getHandlerList())) {
            return loot;
        }

        // Paper 1.21.1 は戦利品の表を渡さない(BlockDispenseLootEvent に表が載るのは 1.21.8 から)
        final org.bukkit.event.block.BlockDispenseLootEvent event = CraftEventFactory.callBlockDispenseLootEvent(level, pos, player, loot);

        if (event.isCancelled()) {
            return null;
        }

        return event.getDispensedLoot().stream().map(CraftItemStack::asNMSCopy).toList();
    }

// BlockEvents.vaultDisplay @1.21.1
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

// BlockEvents.chunkLoaded @1.21..1.21.11
    /**
     * ChunkLoadEvent と ChunkPopulateEvent。チャンクが FULL になって読み込み済みになった直後(main の上)。
     * 新しく作ったチャンク(Paper の needsDecoration)なら、世界の BlockPopulator を Paper と同じ乱数で回してから
     * ChunkPopulateEvent を出す。BlockPopulator は登録が無くても回す(プラグインが世界に足したものだけ)。
     *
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

// BlockEvents.chunkUnloading @1.21..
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

// BlockEvents.portalEntity @1.21..
    /** PortalCreateEvent に載せる、ポータルを通った個体(呼ぶ側で置いて、呼び終えたら null に戻す)。 */
    private static Entity portalEntity;

// BlockEvents.portalEntity @1.21..
    /** ポータルを通った個体を置く。 */
    public static void portalEntity(final Entity entity) {
        portalEntity = entity;
    }

// BlockEvents.portalCapture @1.21..
    /**
     * ポータルを作る範囲(from から to の箱)の前の状態を控える(PortalCreateEvent に登録があるときだけ)。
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

// BlockEvents.portalForcerCapture @1.21.3..26.3
    /**
     * PortalForcer.createPortal が足場・枠・ポータルを置く範囲の前の状態を控える。置く位置は vanilla と同じ式で決める
     * (見つからなかったときは origin から作り直す。作り直す高さが取れないときは vanilla も何も置かない)。
     *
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

// BlockEvents.portalForcerCapture @1.21..1.21.1
    /**
     * PortalForcer.createPortal が足場・枠・ポータルを置く範囲の前の状態を控える。置く位置は vanilla と同じ式で決める
     * (見つからなかったときは origin から作り直す。作り直す高さが取れないときは vanilla も何も置かない)。
     *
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

// BlockEvents.endPlatformCapture @1.21..
    /** end の足場(origin のまわり 5x5、高さ -1〜2)の前の状態を控える。Paper と同じくポータルを通った個体があるときだけ。 */
    public static java.util.Map<BlockPos, BlockState> endPlatformCapture(final LevelAccessor level, final BlockPos origin) {
        if (portalEntity == null) {
            return null;
        }

        return portalCapture(level, origin.offset(-2, -1, -2), origin.offset(2, 2, 2));
    }

// BlockEvents.portalCreated @1.21..
    /**
     * PortalCreateEvent。vanilla がポータル(か end の足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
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

// BlockEvents.sculkLevel @1.21.3..
    /** SculkBloomEvent に載せる世界。触媒が addCursors を呼ぶ前後で置く(置かれていなければ出さない)。 */
    private static ServerLevel sculkLevel;

// BlockEvents.sculkLevel @1.21.3..
    /** スカルクの触媒の世界を置く。 */
    public static void sculkLevel(final ServerLevel level) {
        sculkLevel = level;
    }

// BlockEvents.sculkBloom @1.21.3..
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

// BlockEvents.StructureSearch @26.1.1..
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

// BlockEvents.structureSearchAgain @26.1.1..
    /** 変えた条件で findNearestMapStructure を呼び直している最中か。 */
    private static boolean structureSearchAgain;

// BlockEvents.structuresLocate @26.1.1..
    /**
     * StructuresLocateEvent。構造物を探し始める直前。
     *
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

// BlockEvents.pistonMove @1.21.3..
    /**
     * BlockPistonExtendEvent / BlockPistonRetractEvent。ピストンが動かすブロックを決めた直後。並びは動かす物、
     * 続けて壊す物(Paper と同じく、読むたびに CraftBlock を作る並び)。取り消されたら、壊す・動かすはずだった
     * 位置をクライアントへ送り直す。
     *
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

// BlockEvents.breakBlockSource @1.21.3..
    /** BlockBreakBlockEvent に載せる流体の流れてきた元(WaterFluid の beforeDestroyingBlock の手前で置く)。 */
    private static BlockPos breakBlockSource;

// BlockEvents.breakBlockSource @1.21.3..
    /** 流体の流れてきた元を置く。 */
    public static void breakBlockSource(final BlockPos source) {
        breakBlockSource = source;
    }

// BlockEvents.takeBreakBlockSource @26.4.1..
    /** 置いてある流れてきた元を取り出して空にする。{@code Level.destroyBlock} が落とし物を出す直前。 */
    public static BlockPos takeBreakBlockSource() {
        final BlockPos source = breakBlockSource;
        breakBlockSource = null;

        return source;
    }

// BlockEvents.iceMelter @26.4.1..
    /** 割れやすい氷を踏んだエンティティ。vanilla の {@code CrackingIceBlock.slightlyMelt} の引数には無い。 */
    private static Entity iceMelter;

// BlockEvents.iceMelter @26.4.1..
    /** 踏んだエンティティを置く({@code BrittleIceBlock.stepOn})。 */
    public static void iceMelter(final Entity entity) {
        iceMelter = entity;
    }

// BlockEvents.takeIceMelter @26.4.1..
    /** 踏んだエンティティを取り出して空にする。踏んだのでなければ null。 */
    public static Entity takeIceMelter() {
        final Entity entity = iceMelter;
        iceMelter = null;

        return entity;
    }

// BlockEvents.crackIce @26.4.1..
    /**
     * EntityChangeBlockEvent(踏んだエンティティがあるとき)と BlockFadeEvent。氷のひびを進める直前。
     *
     * <p>読んだ位置(Paper 26.4.1): paper-server patches/sources/net/minecraft/world/level/block/CrackingIceBlock.java.patch(slightlyMelt)
     *
     * @return ひびを進めてよいか
     */
    public static boolean crackIce(final Level level, final BlockPos pos, final BlockState newState, final Entity entity) {
        if (entity != null && listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList())
                && !CraftEventFactory.callEntityChangeBlockEvent(entity, pos, newState)) {
            return false;
        }

        return fade(level, pos, newState);
    }

// BlockEvents.breakBlock @1.21.3..26.3
    /**
     * BlockBreakBlockEvent。ピストンや流体がブロックを壊して落とす直前。登録があれば、vanilla と同じ落とし物で発火し、
     * プラグインが変えた物を落として、経験値は vanilla と同じく spawnAfterBreak に任せる(Paper の setExpToDrop は効かない)。
     *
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

// BlockEvents.breakBlock @26.4.1..
    /**
     * BlockBreakBlockEvent。ピストンや流体がブロックを壊して落とす直前。登録があれば、vanilla と同じ落とし物で発火し、
     * プラグインが変えた物を落として、経験値は vanilla と同じく spawnAfterBreak に任せる(Paper の setExpToDrop は効かない)。
     *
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

        for (final ItemStack drop : Block.getDrops(state, serverLevel, pos, blockEntity, null, ItemStack.EMPTY)) {
            items.add(CraftItemStack.asBukkitCopy(drop));
        }

        final io.papermc.paper.event.block.BlockBreakBlockEvent event = new io.papermc.paper.event.block.BlockBreakBlockEvent(
                CraftBlock.at(level, pos), CraftBlock.at(level, from), items);
        event.callEvent();

        for (final org.bukkit.inventory.ItemStack drop : event.getDrops()) {
            Block.popResource(serverLevel, pos, CraftItemStack.asNMSCopy(drop));
        }

        state.spawnAfterBreak(serverLevel, pos, ItemStack.EMPTY, true, null);

        return false;
    }

// BlockEvents.hasCapturedTreeBlock @1.21.3..
    /**
     * 木が育つあいだに控えた位置か。{@code Level.getBlockState} の先頭。有無と中身を別々に聞く形にして、
     * vanilla のメソッドに局所変数を増やさない。
     *
     */
    public static boolean hasCapturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.containsKey(pos);
    }

// BlockEvents.capturedTreeBlock @1.21.3..
    /** 控えた状態。{@link #hasCapturedTreeBlock} が true のときだけ呼ぶ。 */
    public static BlockState capturedTreeBlock(final Level level, final BlockPos pos) {
        return level.capturedBlockStates.get(pos).getHandle();
    }

// BlockEvents.captureTreeBlock @26.1.1..
    /**
     * 木が育つあいだのブロックを控える。{@code Level.setBlock} の先頭。控えるのは captureTreeGeneration を
     * 立てているあいだだけで、立てるのは聞き手がいるときだけ。
     *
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

// BlockEvents.captureTreeBlock @1.21.5..1.21.11
    /**
     * 木が育つあいだのブロックを控える。{@code Level.setBlock} の先頭。控えるのは captureTreeGeneration を
     * 立てているあいだだけで、立てるのは聞き手がいるときだけ。
     *
     */
    public static boolean captureTreeBlock(final Level level, final BlockPos pos, final BlockState state, final int flags) {
        CraftBlockState captured = level.capturedBlockStates.get(pos);

        if (captured == null) {
            captured = org.bukkit.craftbukkit.block.CapturedBlockState.getTreeBlockState(level, pos, flags);
            level.capturedBlockStates.put(pos.immutable(), captured);
        }

        captured.setData(state);
        captured.setFlags(flags);

        return true;
    }

// BlockEvents.captureTreeBlock @1.21.3..1.21.4
    /**
     * 木が育つあいだのブロックを控える。{@code Level.setBlock} の先頭。控えるのは captureTreeGeneration を
     * 立てているあいだだけで、立てるのは聞き手がいるときだけ。
     *
     */
    public static boolean captureTreeBlock(final Level level, final BlockPos pos, final BlockState state, final int flags) {
        CraftBlockState captured = level.capturedBlockStates.get(pos);

        if (captured == null) {
            captured = org.bukkit.craftbukkit.block.CapturedBlockState.getTreeBlockState(level, pos, flags);
            level.capturedBlockStates.put(pos.immutable(), captured);
        }

        captured.setData(state);
        captured.setFlag(flags);

        return true;
    }

// BlockEvents.treeType @26.3..
    /**
     * 育てようとしている木の種類を控える(TreeGrower.growTree の中、生成物が決まった直後)。控えている最中で
     * なければ何もしない。Paper は知らない生成物で例外を投げるが、MOD が足したツリーで落ちるので、Shifu は種類を
     * 空のままにする(StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     */
    public static void treeType(final Level level,
                                final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.Feature> feature) {
        if (!level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
    }

// BlockEvents.treeType @1.21.3..26.2
    /**
     * 育てようとしている木の種類を控える(TreeGrower.growTree の中、生成物が決まった直後)。控えている最中で
     * なければ何もしない。Paper は知らない生成物で例外を投げるが、MOD が足したツリーで落ちるので、Shifu は種類を
     * 空のままにする(StructureGrowEvent は出ず、BlockFertilizeEvent だけが出る)。
     *
     */
    public static void treeType(final Level level,
                                final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> feature) {
        if (!level.captureTreeGeneration) {
            return;
        }

        net.minecraft.world.level.block.SaplingBlock.treeType = treeTypeOf(feature);
    }

// BlockEvents.treeTypeOf @26.3..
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

// BlockEvents.treeTypeOf @1.21.4..26.2
    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> feature) {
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
        }

        return null;
    }

// BlockEvents.treeTypeOf @1.21.3
    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.core.Holder<net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?>> feature) {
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
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.PALE_OAK)) {
            return org.bukkit.TreeType.PALE_OAK;
        } else if (feature.is(net.minecraft.data.worldgen.features.TreeFeatures.PALE_OAK_CREAKING)) {
            return org.bukkit.TreeType.PALE_OAK_CREAKING;
        }

        return null;
    }

// BlockEvents.treeTypeOf @1.19..1.19.4
    /** ツリーの feature のキーから Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。 */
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
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_JUNGLE_TREE) {
            return org.bukkit.TreeType.JUNGLE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.AZALEA_TREE) {
            return org.bukkit.TreeType.AZALEA;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.MANGROVE) {
            return org.bukkit.TreeType.MANGROVE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.TALL_MANGROVE) {
            return org.bukkit.TreeType.TALL_MANGROVE;
        }

        return null;
    }

// BlockEvents.treeTypeOf @1.18.2
    /** ツリーの feature のキーから Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。 */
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
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_JUNGLE_TREE) {
            return org.bukkit.TreeType.JUNGLE;
        } else if (key == net.minecraft.data.worldgen.features.TreeFeatures.AZALEA_TREE) {
            return org.bukkit.TreeType.AZALEA;
        }

        return null;
    }

// BlockEvents.treeTypeOf @1.18..1.18.1
    /**
     * ツリーの feature から Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。
     * Paper 1.18.1 の AbstractTreeGrower.setTreeType と同じ並び(Paper は無いと例外を投げる)。
     */
    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> feature) {
        if (feature == null) {
            return null;
        }

        if (feature == net.minecraft.data.worldgen.features.TreeFeatures.OAK
                || feature == net.minecraft.data.worldgen.features.TreeFeatures.OAK_BEES_005) {
            return org.bukkit.TreeType.TREE;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.HUGE_RED_MUSHROOM) {
            return org.bukkit.TreeType.RED_MUSHROOM;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.HUGE_BROWN_MUSHROOM) {
            return org.bukkit.TreeType.BROWN_MUSHROOM;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE) {
            return org.bukkit.TreeType.COCOA_TREE;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_TREE_NO_VINE) {
            return org.bukkit.TreeType.SMALL_JUNGLE;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.PINE) {
            return org.bukkit.TreeType.TALL_REDWOOD;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.SPRUCE) {
            return org.bukkit.TreeType.REDWOOD;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.ACACIA) {
            return org.bukkit.TreeType.ACACIA;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.BIRCH
                || feature == net.minecraft.data.worldgen.features.TreeFeatures.BIRCH_BEES_005) {
            return org.bukkit.TreeType.BIRCH;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.SUPER_BIRCH_BEES_0002) {
            return org.bukkit.TreeType.TALL_BIRCH;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.SWAMP_OAK) {
            return org.bukkit.TreeType.SWAMP;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK
                || feature == net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK_BEES_005) {
            return org.bukkit.TreeType.BIG_TREE;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.JUNGLE_BUSH) {
            return org.bukkit.TreeType.JUNGLE_BUSH;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.DARK_OAK) {
            return org.bukkit.TreeType.DARK_OAK;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_SPRUCE
                || feature == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_PINE) {
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.MEGA_JUNGLE_TREE) {
            return org.bukkit.TreeType.JUNGLE;
        } else if (feature == net.minecraft.data.worldgen.features.TreeFeatures.AZALEA_TREE) {
            return org.bukkit.TreeType.AZALEA;
        }

        return null;
    }

// BlockEvents.treeTypeOf @1.17..1.17.1
    /** ツリーの feature から Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。 */
    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> key) {
        if (key == null) {
            return null;
        }

        if (key == net.minecraft.data.worldgen.Features.OAK
                || key == net.minecraft.data.worldgen.Features.OAK_BEES_005) {
            return org.bukkit.TreeType.TREE;
        } else if (key == net.minecraft.data.worldgen.Features.HUGE_RED_MUSHROOM) {
            return org.bukkit.TreeType.RED_MUSHROOM;
        } else if (key == net.minecraft.data.worldgen.Features.HUGE_BROWN_MUSHROOM) {
            return org.bukkit.TreeType.BROWN_MUSHROOM;
        } else if (key == net.minecraft.data.worldgen.Features.JUNGLE_TREE) {
            return org.bukkit.TreeType.COCOA_TREE;
        } else if (key == net.minecraft.data.worldgen.Features.JUNGLE_TREE_NO_VINE) {
            return org.bukkit.TreeType.SMALL_JUNGLE;
        } else if (key == net.minecraft.data.worldgen.Features.PINE) {
            return org.bukkit.TreeType.TALL_REDWOOD;
        } else if (key == net.minecraft.data.worldgen.Features.SPRUCE) {
            return org.bukkit.TreeType.REDWOOD;
        } else if (key == net.minecraft.data.worldgen.Features.ACACIA) {
            return org.bukkit.TreeType.ACACIA;
        } else if (key == net.minecraft.data.worldgen.Features.BIRCH
                || key == net.minecraft.data.worldgen.Features.BIRCH_BEES_005) {
            return org.bukkit.TreeType.BIRCH;
        } else if (key == net.minecraft.data.worldgen.Features.SUPER_BIRCH_BEES_0002) {
            return org.bukkit.TreeType.TALL_BIRCH;
        } else if (key == net.minecraft.data.worldgen.Features.SWAMP_OAK) {
            return org.bukkit.TreeType.SWAMP;
        } else if (key == net.minecraft.data.worldgen.Features.FANCY_OAK
                || key == net.minecraft.data.worldgen.Features.FANCY_OAK_BEES_005) {
            return org.bukkit.TreeType.BIG_TREE;
        } else if (key == net.minecraft.data.worldgen.Features.JUNGLE_BUSH) {
            return org.bukkit.TreeType.JUNGLE_BUSH;
        } else if (key == net.minecraft.data.worldgen.Features.DARK_OAK) {
            return org.bukkit.TreeType.DARK_OAK;
        } else if (key == net.minecraft.data.worldgen.Features.MEGA_SPRUCE
                || key == net.minecraft.data.worldgen.Features.MEGA_PINE) {
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (key == net.minecraft.data.worldgen.Features.MEGA_JUNGLE_TREE) {
            return org.bukkit.TreeType.JUNGLE;
        } else if (key == net.minecraft.data.worldgen.Features.AZALEA_TREE) {
            return org.bukkit.TreeType.AZALEA;
        }

        return null;
    }

// BlockEvents.treeTypeOf @1.16.2..1.16.5
    /** ツリーの feature から Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。 */
    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> key) {
        if (key == null) {
            return null;
        }

        if (key == net.minecraft.data.worldgen.Features.OAK
                || key == net.minecraft.data.worldgen.Features.OAK_BEES_005) {
            return org.bukkit.TreeType.TREE;
        } else if (key == net.minecraft.data.worldgen.Features.HUGE_RED_MUSHROOM) {
            return org.bukkit.TreeType.RED_MUSHROOM;
        } else if (key == net.minecraft.data.worldgen.Features.HUGE_BROWN_MUSHROOM) {
            return org.bukkit.TreeType.BROWN_MUSHROOM;
        } else if (key == net.minecraft.data.worldgen.Features.JUNGLE_TREE) {
            return org.bukkit.TreeType.COCOA_TREE;
        } else if (key == net.minecraft.data.worldgen.Features.JUNGLE_TREE_NO_VINE) {
            return org.bukkit.TreeType.SMALL_JUNGLE;
        } else if (key == net.minecraft.data.worldgen.Features.PINE) {
            return org.bukkit.TreeType.TALL_REDWOOD;
        } else if (key == net.minecraft.data.worldgen.Features.SPRUCE) {
            return org.bukkit.TreeType.REDWOOD;
        } else if (key == net.minecraft.data.worldgen.Features.ACACIA) {
            return org.bukkit.TreeType.ACACIA;
        } else if (key == net.minecraft.data.worldgen.Features.BIRCH
                || key == net.minecraft.data.worldgen.Features.BIRCH_BEES_005) {
            return org.bukkit.TreeType.BIRCH;
        } else if (key == net.minecraft.data.worldgen.Features.SUPER_BIRCH_BEES_0002) {
            return org.bukkit.TreeType.TALL_BIRCH;
        } else if (key == net.minecraft.data.worldgen.Features.SWAMP_TREE) {
            return org.bukkit.TreeType.SWAMP;
        } else if (key == net.minecraft.data.worldgen.Features.FANCY_OAK
                || key == net.minecraft.data.worldgen.Features.FANCY_OAK_BEES_005) {
            return org.bukkit.TreeType.BIG_TREE;
        } else if (key == net.minecraft.data.worldgen.Features.JUNGLE_BUSH) {
            return org.bukkit.TreeType.JUNGLE_BUSH;
        } else if (key == net.minecraft.data.worldgen.Features.DARK_OAK) {
            return org.bukkit.TreeType.DARK_OAK;
        } else if (key == net.minecraft.data.worldgen.Features.MEGA_SPRUCE
                || key == net.minecraft.data.worldgen.Features.MEGA_PINE) {
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (key == net.minecraft.data.worldgen.Features.MEGA_JUNGLE_TREE) {
            return org.bukkit.TreeType.JUNGLE;
        }

        return null;
    }

// BlockEvents.treeTypeOf @1.15.2
    /** ツリーの feature から Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。 */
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

// BlockEvents.treeTypeOf @1.16.1
    /**
     * ツリーの feature から Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。
     *
     * <p>1.16.1 には Features の定数が無く、Paper は ConfiguredFeature の設定(config)が BiomeDefaultFeatures の
     * 定数と同じものかで見分ける(1.15.2 と同じ形)。
     *
     */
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

// BlockEvents.treeTypeOf @1.15..1.15.1
    /** ツリーの feature から Bukkit の TreeType を引く。無ければ null(苗木でない育ち)。 */
    private static org.bukkit.TreeType treeTypeOf(
            final net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> key) {
        if (key == null) {
            return null;
        }

        final Object config = key.config;

        if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.NORMAL_TREE_CONFIG) {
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
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.BIRCH_TREE_CONFIG) {
            return org.bukkit.TreeType.BIRCH;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.SUPER_BIRCH_TREE_CONFIG) {
            return org.bukkit.TreeType.TALL_BIRCH;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.SWAMP_TREE_CONFIG) {
            return org.bukkit.TreeType.SWAMP;
        } else if (config == net.minecraft.world.level.biome.BiomeDefaultFeatures.FANCY_TREE_CONFIG) {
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

// BlockEvents.treeTypeOf @..1.14.4
    /**
     * ツリーの feature から Bukkit の TreeType を引く。CraftBukkit 1.14.4 の AbstractTreeGrower.setTreeType と同じ並び
     * (TreeFeature を継ぐものがあるので、TreeFeature は最後に見る)。知らない feature は null。
     *
     */
    private static org.bukkit.TreeType treeTypeOf(final net.minecraft.world.level.levelgen.feature.AbstractTreeFeature<?> feature) {
        if (feature instanceof net.minecraft.world.level.levelgen.feature.SavannaTreeFeature) {
            return org.bukkit.TreeType.ACACIA;
        } else if (feature instanceof net.minecraft.world.level.levelgen.feature.BigTreeFeature) {
            return org.bukkit.TreeType.BIG_TREE;
        } else if (feature instanceof net.minecraft.world.level.levelgen.feature.BirchFeature) {
            return org.bukkit.TreeType.BIRCH;
        } else if (feature instanceof net.minecraft.world.level.levelgen.feature.DarkOakFeature) {
            return org.bukkit.TreeType.DARK_OAK;
        } else if (feature instanceof net.minecraft.world.level.levelgen.feature.MegaJungleTreeFeature) {
            return org.bukkit.TreeType.JUNGLE;
        } else if (feature instanceof net.minecraft.world.level.levelgen.feature.MegaPineTreeFeature) {
            return org.bukkit.TreeType.MEGA_REDWOOD;
        } else if (feature instanceof net.minecraft.world.level.levelgen.feature.PineFeature
                || feature instanceof net.minecraft.world.level.levelgen.feature.SpruceFeature) {
            return org.bukkit.TreeType.REDWOOD;
        } else if (feature instanceof net.minecraft.world.level.levelgen.feature.TreeFeature) {
            return org.bukkit.TreeType.TREE;
        }

        return null;
    }

// BlockEvents.armTreeGrow @1.21.3..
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

// BlockEvents.treeGrow @1.21.3..
    /** StructureGrowEvent。苗木が自分で育ったとき。 */
    public static void treeGrow(final Level level, final BlockPos pos) {
        fireGrow(level, pos, null, false, false);
    }

// BlockEvents.fertilize @1.21.3..
    /** StructureGrowEvent と BlockFertilizeEvent。骨粉をまいたとき。 */
    public static void fertilize(final Level level, final BlockPos pos, final Entity user) {
        fireGrow(level, pos, user instanceof ServerPlayer player ? player : null, true, true);
    }

// BlockEvents.fireGrow @1.21.5..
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

// BlockEvents.fireGrow @1.21.3..1.21.4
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
                // 1.21.4 の Paper と同じく CapturedBlockState.setBlockState で置く(SaplingBlock.java.patch)
                org.bukkit.craftbukkit.block.CapturedBlockState.setBlockState(craft);

                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.checkCapturedTreeStateForObserverNotify(pos, craft);
                }
            }
        }
    }

// BlockEvents.fireGrow @1.20.1..1.20.2
    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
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
            one.update(true); // Paper 1.20.2 の SaplingBlock と同じ(CapturedBlockState.setBlockState は後のバージョン)

            if (one instanceof CraftBlockState craft) {
                level.checkCapturedTreeStateForObserverNotify(pos, craft);
            }
        }
    }

// BlockEvents.fireGrow @1.19.4
    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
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
            one.update(true);
        }
    }

// BlockEvents.fireGrow @1.20
    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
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
            // Paper 1.20 の SaplingBlock と同じ(checkCapturedTreeStateForObserverNotify は 1.20.1 から)
            one.update(true);
        }
    }

// BlockEvents.fireGrow @1.15.2..1.19.3
    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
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

// BlockEvents.fireGrow @..1.15.1
    /**
     * 控えを閉じて発火する。通ったものだけ世界へ入れる。
     *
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
                new ArrayList<>(level.capturedBlockStates);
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

// BlockEvents.physicsSource @1.21.3..
    /** BlockPhysicsEvent の元の位置。CollectingNeighborUpdater がまとめて更新する 1 回ぶんだけ持つ。 */
    private static net.minecraft.core.BlockPos physicsSource;

// BlockEvents.physicsSource @1.21.3..
    /** まとめた更新(MultiNeighborUpdate)の元の位置を控える。次の {@link #neighborPhysics} が受け取る。 */
    public static void physicsSource(final net.minecraft.core.BlockPos sourcePos) {
        physicsSource = sourcePos;
    }

// BlockEvents.neighborPhysics @1.21.3..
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

// BlockEvents.neighborPhysics @26.1.1..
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

// BlockEvents.shapePhysics @26.1.1..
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
// BlockEvents.spongeAbsorb @1.17.1..1.19.4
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

// BlockEvents.spongeAbsorb @1.20..1.21.1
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
// BlockEvents.spongeAbsorb @1.17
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
            ShifuEvents.placeState(before.get(i), Block.UPDATE_ALL);
        }

        return false;
    }
// BlockEvents.spongeAbsorb @..1.16.5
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
// @1.19.3..1.21.1

    // ------------------------------------------------------------ 鍵の確認(BlockLockCheckEvent)
// @end

// BlockEvents.lockDecision @1.19.3..1.21.1
    /** {@link #lockCheck} が決めた結果。次の {@code canUnlock} が読む。決めていなければ null。 */
    private static Boolean lockDecision;

// BlockEvents.lockCheck @1.21.1
    /**
     * BlockLockCheckEvent。鍵つきの入れ物と信号灯を開く直前({@code canUnlock} を呼ぶ行の前)。
     * Paper と同じく、プレイヤーが開くとき、ブロックエンティティが世界に置かれているときだけ出す。
     * 結果は置いておき、続く {@code canUnlock} が vanilla の判定の代わりに返す。
     * 開けないときの文と音は、イベントのもの(変えられていればそれ)を送る。
     *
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
        final io.papermc.paper.event.block.BlockLockCheckEvent event = new io.papermc.paper.event.block.BlockLockCheckEvent(
                CraftBlock.at(blockEntity.getLevel(), blockEntity.getBlockPos()), serverPlayer.getBukkitEntity(),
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

// BlockEvents.lockCheck @1.19.3..1.21
    /**
     * BlockLockCheckEvent。鍵つきの入れ物と信号灯を開く直前({@code canUnlock} を呼ぶ行の前)。
     * Paper と同じく、プレイヤーが開くとき、ブロックエンティティが世界に置かれているときだけ出す。
     * 結果は置いておき、続く {@code canUnlock} が vanilla の判定の代わりに返す。
     * 開けないときの文と音は、イベントのもの(変えられていればそれ)を送る。
     *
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
        // Paper のコンストラクタはブロックの状態(LockableTileState)も受ける(1.21.1 で外れた)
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

// BlockEvents.lockDecided @1.19.3..1.21.1
    /** {@link #lockCheck} が結果を決めたか。 */
    public static boolean lockDecided() {
        return lockDecision != null;
    }

// BlockEvents.takeLockDecision @1.19.3..1.21.1
    /** {@link #lockCheck} が決めた結果を返して消す。 */
    public static boolean takeLockDecision() {
        final boolean decided = lockDecision;
        lockDecision = null;

        return decided;
    }

// BlockEvents.chunkLoaded @..1.20.6
    /**
     * ChunkLoadEvent と ChunkPopulateEvent。チャンクが FULL になって読み込み済みになった直後(main の上)。
     * 新しく作ったチャンク(Paper の needsDecoration)なら、世界の BlockPopulator を Paper と同じ乱数で回してから
     * ChunkPopulateEvent を出す。BlockPopulator は登録が無くても回す(プラグインが世界に足したものだけ)。
     *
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

// BlockEvents.chunkUnloading @..1.20.6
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
// @..1.20.6

// @1.16.2..1.20.6
    // ------------------------------------------------------------ ポータル(1.20.6 は changeDimension(ServerLevel) がポータルの入口)
// @end

// BlockEvents.PortalPlan @1.17.1..1.20.6
    /** ポータルの行き先の段取り。入口の発火層が置き、呼び直した changeDimension と findDimensionEntryPoint の頭が読む。 */
    private static final class PortalPlan {
        Entity owner;
        boolean cancelled;
        ServerLevel world;
        /** 決めた行き先(ServerPlayer の上書きも済んだもの)。プレイヤーの findDimensionEntryPoint がそのまま返す */
        net.minecraft.world.level.portal.PortalInfo decided;
        /** ポータルを探す位置(ネザーポータル)。Entity の findDimensionEntryPoint がここで探す */
        BlockPos search;
        int searchRadius;
        boolean canCreate;
        /** そのまま置く位置(エンドポータル) */
        Vec3 direct;
    }

// BlockEvents.PortalPlan @1.16.2..1.17
    /** ポータルの行き先の段取り。入口の発火層が置き、呼び直した changeDimension と findDimensionEntryPoint の頭が読む。 */
    private static final class PortalPlan {
        Entity owner;
        boolean cancelled;
        ServerLevel world;
        /** 決めた行き先(ServerPlayer の上書きも済んだもの)。プレイヤーの findDimensionEntryPoint がそのまま返す */
        net.minecraft.world.level.portal.PortalInfo decided;
        /** ポータルを探す位置(ネザーポータル)。Entity の findDimensionEntryPoint がここで探す */
        BlockPos search;
        int searchRadius;
        boolean canCreate;
        /** そのまま置く位置(エンドポータル、ポータルから出る位置を変えられたとき) */
        Vec3 direct;
        Vec3 speed;
        Float yaw;
        Float pitch;
        /** EntityPortalExitEvent を出し終えた(呼び直しでは出さない) */
        boolean exited;
    }

// BlockEvents.portalPlan @1.16.2..1.20.6
    private static PortalPlan portalPlan;

// BlockEvents.PortalTarget @1.16.2..1.20.6
    /** ポータルの出口を Paper と同じに決めた値(行き先・理由・探す半径・探すか)。vanilla が出口を返さない組み合わせなら null。 */
    private record PortalTarget(org.bukkit.Location exit, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause, int searchRadius, boolean search) {}

// BlockEvents.portalTarget @1.18..1.20.6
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

// BlockEvents.portalTarget @1.16.2..1.17.1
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
            final BlockPos pos = clampToBorder(destination.getWorldBorder(), entity.getX() * scale, entity.getY(), entity.getZ() * scale);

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

// BlockEvents.planTarget @1.18..1.20.6
    /** ポータルのイベントで変えられた行き先を段取りに置く。探すポータルなら、その世界の境界の中へ寄せた位置で探す。 */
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

// BlockEvents.planTarget @1.16.2..1.17.1
    /** ポータルのイベントで変えられた行き先を段取りに置く。探すポータルなら、その世界の境界の中へ寄せた位置で探す。 */
    private static void planTarget(final PortalPlan plan, final PortalTarget target, final org.bukkit.Location to, final int searchRadius,
                                   final boolean canCreate) {
        plan.world = ((org.bukkit.craftbukkit.CraftWorld) to.getWorld()).getHandle();

        if (target.search()) {
            plan.search = clampToBorder(plan.world.getWorldBorder(), to.getX(), to.getY(), to.getZ());
            plan.searchRadius = searchRadius;
            plan.canCreate = canCreate;
        } else {
            plan.direct = new Vec3(to.getX(), to.getY(), to.getZ());
        }
    }

// BlockEvents.playerPortal @1.20..1.20.6
    /**
     * PlayerPortalEvent と PlayerTeleportEvent。{@code ServerPlayer.changeDimension} の入口。
     * エンドからオーバーワールドへ戻る(クレジット)ときは出さない(Paper と同じ)。
     *
     * <p>効かないもの: PlayerPortalEvent のポータルを作る半径(vanilla の 16 で作る)。
     *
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

        // 行き先を先に決める(ポータルを作るのもここ。Paper も PlayerTeleportEvent の前に作る)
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

// BlockEvents.playerPortal @1.19.4
    /**
     * PlayerPortalEvent と PlayerTeleportEvent。{@code ServerPlayer.changeDimension} の入口。
     * エンドからオーバーワールドへ戻る(クレジット)ときは出さない(Paper と同じ)。
     *
     * <p>効かないもの: PlayerPortalEvent のポータルを作る半径(vanilla の 16 で作る)。
     *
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

        final ServerLevel from = player.getLevel();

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

        // 行き先を先に決める(ポータルを作るのもここ。Paper も PlayerTeleportEvent の前に作る)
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

// BlockEvents.playerPortal @1.17..1.19.3
    /**
     * PlayerPortalEvent と PlayerTeleportEvent。{@code ServerPlayer.changeDimension} の入口。
     * エンドからオーバーワールドへ戻る(クレジット)ときは出さない(Paper と同じ)。
     *
     * <p>効かないもの: PlayerPortalEvent のポータルを作る半径(vanilla の 16 で作る)。
     *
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

        final ServerLevel from = player.getLevel();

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

        // 行き先を先に決める(ポータルを作るのもここ。Paper も PlayerTeleportEvent の前に作る)
        portalPlan = plan.search != null || plan.direct != null ? plan : null;
        net.minecraft.world.level.portal.PortalInfo info;

        try {
            info = player.shifuFindDimensionEntryPoint(plan.world);
        } finally {
            portalPlan = null;
        }

        if (info != null && teleportListened) {
            final org.bukkit.Location exit = new org.bukkit.Location(plan.world.getWorld(), info.pos.x, info.pos.y, info.pos.z, info.yRot, info.xRot);
            final org.bukkit.event.player.PlayerTeleportEvent event = new org.bukkit.event.player.PlayerTeleportEvent(
                    player.getBukkitEntity(), enter, exit.clone(), target.cause());
            event.callEvent();

            if (event.isCancelled() || event.getTo() == null) {
                info = null;
            } else if (!event.getTo().equals(exit)) {
                plan.world = ((org.bukkit.craftbukkit.CraftWorld) event.getTo().getWorld()).getHandle();
                info = new net.minecraft.world.level.portal.PortalInfo(new Vec3(event.getTo().getX(), event.getTo().getY(), event.getTo().getZ()), info.speed,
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

// BlockEvents.playerPortal @1.16.2..1.16.5
    /**
     * PlayerPortalEvent と PlayerTeleportEvent。{@code ServerPlayer.changeDimension} の入口。
     * エンドからオーバーワールドへ戻る(クレジット)ときは出さない(Paper と同じ)。
     *
     * <p>効かないもの: PlayerPortalEvent のポータルを作る半径(vanilla の 16 で作る)。
     *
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

        final ServerLevel from = player.getLevel();

        if (from.dimension() == net.minecraft.world.level.Level.END && destination.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            return false;
        }

        final PortalTarget target = portalTarget(player, from, destination, player.yRot, player.xRot);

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

        // 行き先を先に決める(ポータルを作るのもここ。Paper も PlayerTeleportEvent の前に作る)
        portalPlan = plan.search != null || plan.direct != null ? plan : null;
        net.minecraft.world.level.portal.PortalInfo info;

        try {
            info = player.shifuFindDimensionEntryPoint(plan.world);
        } finally {
            portalPlan = null;
        }

        if (info != null && teleportListened) {
            final org.bukkit.Location exit = new org.bukkit.Location(plan.world.getWorld(), info.pos.x, info.pos.y, info.pos.z, info.yRot, info.xRot);
            final org.bukkit.event.player.PlayerTeleportEvent event = new org.bukkit.event.player.PlayerTeleportEvent(
                    player.getBukkitEntity(), enter, exit.clone(), target.cause());
            event.callEvent();

            if (event.isCancelled() || event.getTo() == null) {
                info = null;
            } else if (!event.getTo().equals(exit)) {
                plan.world = ((org.bukkit.craftbukkit.CraftWorld) event.getTo().getWorld()).getHandle();
                info = new net.minecraft.world.level.portal.PortalInfo(new Vec3(event.getTo().getX(), event.getTo().getY(), event.getTo().getZ()), info.speed,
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

// BlockEvents.entityPortal @1.20..1.20.6
    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。行き先や探す半径が変えられたら、
     * 段取りを置いて行き先の世界を返し、呼ぶ側は destination に入れ直す。findDimensionEntryPoint がその世界で探す。
     * changeDimension は呼び直さない(Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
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

// BlockEvents.entityPortal @1.19.3..1.19.4
    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。行き先や探す半径が変えられたら、
     * 段取りを置いて行き先の世界を返し、呼ぶ側は destination に入れ直す。findDimensionEntryPoint がその世界で探す。
     * changeDimension は呼び直さない(Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     *
     * @return 行き先の世界。取り消されたら null。変えられなければ渡されたもの
     */
    public static ServerLevel entityPortal(final Entity entity, final ServerLevel destination) {
        if (portalPlan != null && portalPlan.owner == entity) {
            // 前の段取りが使われずに残っている(出口を探す前に changeDimension を抜けた)
            portalPlan = null;
        }

        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList()) || !(entity.getLevel() instanceof ServerLevel from)) {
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

// BlockEvents.entityPortal @1.18..1.19.2
    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。行き先や探す半径が変えられたら、
     * 段取りを置いて行き先の世界を返し、呼ぶ側は destination に入れ直す。findDimensionEntryPoint がその世界で探す。
     * changeDimension は呼び直さない(Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     *
     * @return 行き先の世界。取り消されたら null。変えられなければ渡されたもの
     */
    public static ServerLevel entityPortal(final Entity entity, final ServerLevel destination) {
        if (portalPlan != null && portalPlan.owner == entity) {
            // 前の段取りが使われずに残っている(出口を探す前に changeDimension を抜けた)
            portalPlan = null;
        }

        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList()) || !(entity.getLevel() instanceof ServerLevel from)) {
            return destination;
        }

        // Paper の Entity.callPortalEvent は出口の向きを付けない
        final PortalTarget target = portalTarget(entity, from, destination, 0.0F, 0.0F);

        if (target == null) {
            return destination;
        }

        final org.bukkit.event.entity.EntityPortalEvent event = new org.bukkit.event.entity.EntityPortalEvent(
                entity.getBukkitEntity(), entity.getBukkitEntity().getLocation(), target.exit().clone(), target.searchRadius());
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

// BlockEvents.entityPortal @1.16.2..1.17.1
    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。行き先や探す半径が変えられたら、
     * 段取りを置いて行き先の世界を返し、呼ぶ側は destination に入れ直す。findDimensionEntryPoint がその世界で探す。
     * changeDimension は呼び直さない(Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
     *
     * @return 行き先の世界。取り消されたら null。変えられなければ渡されたもの
     */
    public static ServerLevel entityPortal(final Entity entity, final ServerLevel destination) {
        if (portalPlan != null && portalPlan.owner == entity) {
            // 前の段取りが使われずに残っている(出口を探す前に changeDimension を抜けた)
            portalPlan = null;
        }

        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList()) || !(entity.level instanceof ServerLevel from)) {
            return destination;
        }

        // Paper の Entity.callPortalEvent は出口の向きを付けない
        final PortalTarget target = portalTarget(entity, from, destination, 0.0F, 0.0F);

        if (target == null) {
            return destination;
        }

        final org.bukkit.event.entity.EntityPortalEvent event = new org.bukkit.event.entity.EntityPortalEvent(
                entity.getBukkitEntity(), entity.getBukkitEntity().getLocation(), target.exit().clone(), target.searchRadius());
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

// BlockEvents.portalRedirected @1.16.2..1.20.6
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

// BlockEvents.portalDecided @1.16.2..1.20.6
    /** プレイヤーの行き先が先に決まっているか(ServerPlayer.findDimensionEntryPoint の頭)。 */
    public static boolean portalDecided(final Entity entity) {
        return portalPlan != null && portalPlan.owner == entity && portalPlan.decided != null;
    }

// BlockEvents.takePortalDecided @1.16.2..1.20.6
    public static net.minecraft.world.level.portal.PortalInfo takePortalDecided(final Entity entity) {
        final net.minecraft.world.level.portal.PortalInfo info = portalPlan.decided;
        portalPlan.decided = null;

        return info;
    }

// BlockEvents.portalPlanned @1.16.2..1.20.6
    /** ポータルのイベントで変えられた行き先があるか(Entity.findDimensionEntryPoint の頭)。 */
    public static boolean portalPlanned(final Entity entity) {
        return portalPlan != null && portalPlan.owner == entity && !portalPlan.cancelled
                && (portalPlan.search != null || portalPlan.direct != null);
    }

// BlockEvents.plannedPortal @1.17.1..1.20.6
    /** 変えられた行き先で出口を決める(ポータルを探すか、その位置へ置く)。決めたら段取りから外す。 */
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

// BlockEvents.searchPortal @1.20..1.20.6
    /**
     * 別の世界でポータルを探す(なければプレイヤーなら作る)。vanilla の findDimensionEntryPoint のネザーポータルの分と同じ形で、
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

// BlockEvents.searchPortal @1.19.3..1.19.4
    /**
     * 別の世界でポータルを探す(なければプレイヤーなら作る)。vanilla の findDimensionEntryPoint のネザーポータルの分と同じ形で、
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
        final BlockState entranceState = entrance == null ? null : entity.getLevel().getBlockState(entrance);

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
                        entrance, axis, 21, Direction.Axis.Y, 21, p -> entity.getLevel().getBlockState(p) == entranceState);
                relative = entity.shifuRelativePortalPosition(axis, around);
            } else {
                axis = Direction.Axis.X;
                relative = new Vec3(0.5, 0.0, 0.0);
            }

            return net.minecraft.world.level.portal.PortalShape.createPortalInfo(world, rect, axis, relative, entity,
                    entity.getDeltaMovement(), entity.getYRot(), entity.getXRot());
        }).orElse(null);
    }

// BlockEvents.searchPortal @1.18..1.19.2
    /**
     * 別の世界でポータルを探す(なければプレイヤーなら作る)。vanilla の findDimensionEntryPoint のネザーポータルの分と同じ形で、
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
        final BlockState entranceState = entrance == null ? null : entity.getLevel().getBlockState(entrance);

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
                        entrance, axis, 21, Direction.Axis.Y, 21, p -> entity.getLevel().getBlockState(p) == entranceState);
                relative = entity.shifuRelativePortalPosition(axis, around);
            } else {
                axis = Direction.Axis.X;
                relative = new Vec3(0.5, 0.0, 0.0);
            }

            return net.minecraft.world.level.portal.PortalShape.createPortalInfo(world, rect, axis, relative,
                    entity.getDimensions(entity.getPose()), entity.getDeltaMovement(), entity.getYRot(), entity.getXRot());
        }).orElse(null);
    }

// BlockEvents.findPortal @1.19..1.20.6
    /**
     * vanilla の {@code PortalForcer.findPortalAround} と同じ探し方で、半径だけを変える
     * (Paper はこの形の重ね定義を足している。1.20.6 の vanilla のメソッドは半径を行き先で決める)。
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

// BlockEvents.findPortal @1.18..1.18.2
    /**
     * vanilla の {@code PortalForcer.findPortalAround} と同じ探し方で、半径だけを変える
     * (Paper はこの形の重ね定義を足している。1.20.6 の vanilla のメソッドは半径を行き先で決める)。
     */
    private static java.util.Optional<net.minecraft.BlockUtil.FoundRectangle> findPortal(final ServerLevel level, final BlockPos pos,
                                                                                   final net.minecraft.world.level.border.WorldBorder border,
                                                                                   final int radius) {
        final net.minecraft.world.entity.ai.village.poi.PoiManager poiManager = level.getPoiManager();
        poiManager.ensureLoadedAndValid(level, pos, radius);
        final java.util.Optional<net.minecraft.world.entity.ai.village.poi.PoiRecord> optional = poiManager.getInSquare(
                        poiType -> poiType == net.minecraft.world.entity.ai.village.poi.PoiType.NETHER_PORTAL, pos, radius,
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

// BlockEvents.plannedWorld @1.16.2..1.17
    public static ServerLevel plannedWorld() {
        return portalPlan.world;
    }

// BlockEvents.plannedPortal @1.17
    /** 変えられた行き先で出口を決める(ポータルを探すか、その位置へ置く)。決めたら段取りから外す。 */
    public static net.minecraft.world.level.portal.PortalInfo plannedPortal(final Entity entity) {
        final PortalPlan plan = portalPlan;

        if (plan.direct != null) {
            final net.minecraft.world.level.portal.PortalInfo info = new net.minecraft.world.level.portal.PortalInfo(plan.direct,
                    plan.speed != null ? plan.speed : entity.getDeltaMovement(),
                    plan.yaw != null ? plan.yaw : entity.getYRot(), plan.pitch != null ? plan.pitch : entity.getXRot());
            plan.direct = null;

            return info;
        }

        final BlockPos pos = plan.search;
        plan.search = null;

        return searchPortal(entity, plan.world, pos, plan.searchRadius, plan.canCreate);
    }

// BlockEvents.plannedPortal @1.16.2..1.16.5
    /** 変えられた行き先で出口を決める(ポータルを探すか、その位置へ置く)。決めたら段取りから外す。 */
    public static net.minecraft.world.level.portal.PortalInfo plannedPortal(final Entity entity) {
        final PortalPlan plan = portalPlan;

        if (plan.direct != null) {
            final net.minecraft.world.level.portal.PortalInfo info = new net.minecraft.world.level.portal.PortalInfo(plan.direct,
                    plan.speed != null ? plan.speed : entity.getDeltaMovement(),
                    plan.yaw != null ? plan.yaw : entity.yRot, plan.pitch != null ? plan.pitch : entity.xRot);
            plan.direct = null;

            return info;
        }

        final BlockPos pos = plan.search;
        plan.search = null;

        return searchPortal(entity, plan.world, pos, plan.searchRadius, plan.canCreate);
    }

// BlockEvents.searchPortal @1.17..1.17.1
    /**
     * 別の世界でポータルを探す(なければプレイヤーなら作る)。vanilla の findDimensionEntryPoint のネザーポータルの分と同じ形で、
     * 探す半径だけを変える。
     */
    private static net.minecraft.world.level.portal.PortalInfo searchPortal(final Entity entity, final ServerLevel world, final BlockPos pos,
                                                                         final int searchRadius, final boolean canCreate) {
        final net.minecraft.world.level.border.WorldBorder border = world.getWorldBorder();
        final boolean toNether = world.dimension() == net.minecraft.world.level.Level.NETHER;
        // 半径が vanilla の既定(ネザー 16・それ以外 128)なら vanilla の探し方をそのまま使う
        java.util.Optional<net.minecraft.BlockUtil.FoundRectangle> found = searchRadius == (toNether ? 16 : 128)
                ? world.getPortalForcer().findPortalAround(pos, toNether)
                : findPortal(world, pos, border, searchRadius);
        final BlockPos entrance = entity.shifuPortalEntrancePos();
        final BlockState entranceState = entrance == null ? null : entity.level.getBlockState(entrance);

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
                        entrance, axis, 21, Direction.Axis.Y, 21, p -> entity.level.getBlockState(p) == entranceState);
                relative = entity.shifuRelativePortalPosition(axis, around);
            } else {
                axis = Direction.Axis.X;
                relative = new Vec3(0.5, 0.0, 0.0);
            }

            return net.minecraft.world.level.portal.PortalShape.createPortalInfo(world, rect, axis, relative,
                    entity.getDimensions(entity.getPose()), entity.getDeltaMovement(), entity.getYRot(), entity.getXRot());
        }).orElse(null);
    }

// BlockEvents.searchPortal @1.16.2..1.16.5
    /**
     * 別の世界でポータルを探す(なければプレイヤーなら作る)。vanilla の findDimensionEntryPoint のネザーポータルの分と同じ形で、
     * 探す半径だけを変える。
     */
    private static net.minecraft.world.level.portal.PortalInfo searchPortal(final Entity entity, final ServerLevel world, final BlockPos pos,
                                                                         final int searchRadius, final boolean canCreate) {
        final net.minecraft.world.level.border.WorldBorder border = world.getWorldBorder();
        final boolean toNether = world.dimension() == net.minecraft.world.level.Level.NETHER;
        // 半径が vanilla の既定(ネザー 16・それ以外 128)なら vanilla の探し方をそのまま使う
        java.util.Optional<net.minecraft.BlockUtil.FoundRectangle> found = searchRadius == (toNether ? 16 : 128)
                ? world.getPortalForcer().findPortalAround(pos, toNether)
                : findPortal(world, pos, border, searchRadius);
        final BlockPos entrance = entity.shifuPortalEntrancePos();
        final BlockState entranceState = entrance == null ? null : entity.level.getBlockState(entrance);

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
                        entrance, axis, 21, Direction.Axis.Y, 21, p -> entity.level.getBlockState(p) == entranceState);
                relative = entity.shifuRelativePortalPosition(axis, around);
            } else {
                axis = Direction.Axis.X;
                relative = new Vec3(0.5, 0.0, 0.0);
            }

            return net.minecraft.world.level.portal.PortalShape.createPortalInfo(world, rect, axis, relative,
                    entity.getDimensions(entity.getPose()), entity.getDeltaMovement(), entity.yRot, entity.xRot);
        }).orElse(null);
    }

// BlockEvents.clampToBorder @1.16.2..1.17.1
    /**
     * ポータルの行き先を世界の境界の内に丸める。1.17.1 の vanilla の {@code Entity.findDimensionEntryPoint} と同じ式
     * (境界から 16 内側、±2.9999872E7 まで。{@code WorldBorder.clampToBounds} は 1.18 から)。
     */
    private static BlockPos clampToBorder(final net.minecraft.world.level.border.WorldBorder border,
                                          final double x, final double y, final double z) {
        final double minX = Math.max(-2.9999872E7, border.getMinX() + 16.0);
        final double minZ = Math.max(-2.9999872E7, border.getMinZ() + 16.0);
        final double maxX = Math.min(2.9999872E7, border.getMaxX() - 16.0);
        final double maxZ = Math.min(2.9999872E7, border.getMaxZ() - 16.0);

        return new BlockPos(net.minecraft.util.Mth.clamp(x, minX, maxX), y, net.minecraft.util.Mth.clamp(z, minZ, maxZ));
    }

// BlockEvents.findPortal @1.16.2..1.17.1
    /**
     * vanilla の {@code PortalForcer.findPortalAround} と同じ探し方で、半径だけを変える
     * (Paper はこの形の重ね定義を足している。1.20.6 の vanilla のメソッドは半径を行き先で決める)。
     */
    private static java.util.Optional<net.minecraft.BlockUtil.FoundRectangle> findPortal(final ServerLevel level, final BlockPos pos,
                                                                                   final net.minecraft.world.level.border.WorldBorder border,
                                                                                   final int radius) {
        final net.minecraft.world.entity.ai.village.poi.PoiManager poiManager = level.getPoiManager();
        poiManager.ensureLoadedAndValid(level, pos, radius);
        final java.util.Optional<net.minecraft.world.entity.ai.village.poi.PoiRecord> optional = poiManager.getInSquare(
                        poiType -> poiType == net.minecraft.world.entity.ai.village.poi.PoiType.NETHER_PORTAL, pos, radius,
                        net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY)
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

// BlockEvents.portalExit @1.16.2..1.20.6
    /** {@link #portalExit} が決めた、ポータルから出る位置。 */
    private static net.minecraft.world.level.portal.PortalInfo portalExit;

// BlockEvents.portalExitWorld @1.17.1..1.20.6
    /** {@link #portalExit} が決めた、ポータルから出る世界(変えられていなければ null)。 */
    private static ServerLevel portalExitWorld;

// BlockEvents.portalExit @1.17.1..1.20.6
    /**
     * EntityPortalExitEvent。プレイヤー以外がポータルから出る位置を決めた直後(Paper と同じく向きの上下は今の値)。
     * 位置・向き・速さ・世界が変えられたら true を返し、呼ぶ側は {@link #portalExitWorld} で destination を入れ直して
     * {@link #takePortalExit} を受ける。changeDimension は呼び直さない(Fabric API の AFTER_ENTITY_CHANGE_WORLD が RETURN で 2 回出る)。
     *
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

// BlockEvents.portalExit @1.17
    /**
     * EntityPortalExitEvent。プレイヤー以外がポータルから出る位置を決めた直後(Paper と同じく向きの上下は今の値)。
     * 位置・向き・速さが変えられたら true を返し、呼ぶ側は {@link #takePortalExit} を受ける。別の世界へ変えられたら
     * 段取りを置いて true を返し、呼ぶ側はその世界で changeDimension を呼び直す(呼び直しでは出さない)。
     *
     */
    public static boolean portalExit(final Entity entity, final ServerLevel destination,
                                     final net.minecraft.world.level.portal.PortalInfo info) {
        if (portalPlan != null && portalPlan.owner == entity && portalPlan.exited) {
            return false;
        }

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
            final PortalPlan plan = new PortalPlan();
            plan.owner = entity;
            plan.world = ((org.bukkit.craftbukkit.CraftWorld) changed.getWorld()).getHandle();
            plan.direct = new Vec3(changed.getX(), changed.getY(), changed.getZ());
            plan.speed = speed;
            plan.yaw = changed.getYaw();
            plan.pitch = changed.getPitch();
            plan.exited = true;
            portalPlan = plan;

            return true;
        }

        portalExit = new net.minecraft.world.level.portal.PortalInfo(new Vec3(changed.getX(), changed.getY(), changed.getZ()), speed,
                changed.getYaw(), changed.getPitch());

        return true;
    }

// BlockEvents.portalExit @1.16.2..1.16.5
    /**
     * EntityPortalExitEvent。プレイヤー以外がポータルから出る位置を決めた直後(Paper と同じく向きの上下は今の値)。
     * 位置・向き・速さが変えられたら true を返し、呼ぶ側は {@link #takePortalExit} を受ける。別の世界へ変えられたら
     * 段取りを置いて true を返し、呼ぶ側はその世界で changeDimension を呼び直す(呼び直しでは出さない)。
     *
     */
    public static boolean portalExit(final Entity entity, final ServerLevel destination,
                                     final net.minecraft.world.level.portal.PortalInfo info) {
        if (portalPlan != null && portalPlan.owner == entity && portalPlan.exited) {
            return false;
        }

        if (!listening(org.bukkit.event.entity.EntityPortalExitEvent.getHandlerList())) {
            return false;
        }

        final org.bukkit.entity.Entity bukkit = entity.getBukkitEntity();
        final org.bukkit.Location to = new org.bukkit.Location(destination.getWorld(), info.pos.x, info.pos.y, info.pos.z, info.yRot, entity.xRot);
        final org.bukkit.util.Vector after = org.bukkit.craftbukkit.util.CraftVector.toBukkit(info.speed);
        final org.bukkit.event.entity.EntityPortalExitEvent event = new org.bukkit.event.entity.EntityPortalExitEvent(
                bukkit, bukkit.getLocation(), to.clone(), bukkit.getVelocity(), after);
        event.callEvent();

        if (entity.removed) {
            return true;
        }

        if (event.isCancelled() || event.getTo() == null || (to.equals(event.getTo()) && after.equals(event.getAfter()))) {
            return false;
        }

        final org.bukkit.Location changed = event.getTo();
        final Vec3 speed = org.bukkit.craftbukkit.util.CraftVector.toNMS(event.getAfter());

        if (changed.getWorld() != null && ((org.bukkit.craftbukkit.CraftWorld) changed.getWorld()).getHandle() != destination) {
            final PortalPlan plan = new PortalPlan();
            plan.owner = entity;
            plan.world = ((org.bukkit.craftbukkit.CraftWorld) changed.getWorld()).getHandle();
            plan.direct = new Vec3(changed.getX(), changed.getY(), changed.getZ());
            plan.speed = speed;
            plan.yaw = changed.getYaw();
            plan.pitch = changed.getPitch();
            plan.exited = true;
            portalPlan = plan;

            return true;
        }

        portalExit = new net.minecraft.world.level.portal.PortalInfo(new Vec3(changed.getX(), changed.getY(), changed.getZ()), speed,
                changed.getYaw(), changed.getPitch());

        return true;
    }

// BlockEvents.takePortalExit @1.16.2..1.20.6
    public static net.minecraft.world.level.portal.PortalInfo takePortalExit() {
        final net.minecraft.world.level.portal.PortalInfo info = portalExit;
        portalExit = null;

        return info;
    }

// BlockEvents.portalExitWorld @1.17.1..1.20.6
    /** {@link #portalExit} が別の世界へ変えたらその世界、変えていなければ渡されたもの。 */
    public static ServerLevel portalExitWorld(final ServerLevel destination) {
        final ServerLevel world = portalExitWorld;
        portalExitWorld = null;

        return world != null ? world : destination;
    }
// @1.16.2..1.20.6

    // ------------------------------------------------------------ PortalCreateEvent
// @end

// BlockEvents.portalEntity @1.16.2..1.20.6
    /** PortalCreateEvent に載せる、ポータルを通った個体(呼ぶ側で置いて、呼び終えたら null に戻す)。 */
    private static Entity portalEntity;

// BlockEvents.portalEntity @1.16.2..1.20.6
    /** ポータルを通った個体を置く。 */
    public static void portalEntity(final Entity entity) {
        portalEntity = entity;
    }

// BlockEvents.portalCapture @1.16.2..1.20.6
    /**
     * ポータルを作る範囲(from から to の箱)の前の状態を控える(PortalCreateEvent に登録があるときだけ)。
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

// BlockEvents.endPlatformCapture @1.16.2..1.20.6
    /** end の足場(origin のまわり 5x5、高さ -1〜2)の前の状態を控える。Paper と同じくポータルを通った個体があるときだけ。 */
    public static java.util.Map<BlockPos, BlockState> endPlatformCapture(final LevelAccessor level, final BlockPos origin) {
        if (portalEntity == null) {
            return null;
        }

        return portalCapture(level, origin.offset(-2, -1, -2), origin.offset(2, 2, 2));
    }

// BlockEvents.portalCreated @1.17.1..1.20.6
    /**
     * PortalCreateEvent。vanilla がポータル(か end の足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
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

// BlockEvents.portalCreated @1.17
    /**
     * PortalCreateEvent。vanilla がポータル(か end の足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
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
                changed.add(CraftBlockState.getBlockState(level, one.getKey()));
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

// BlockEvents.portalCreated @1.16.2..1.16.5
    /**
     * PortalCreateEvent。vanilla がポータル(か end の足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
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
                changed.add(CraftBlockState.getBlockState(level, one.getKey()));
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
                level.setBlock(one.getPosition(), before.get(one.getPosition()), 2 /* UPDATE_CLIENTS */);
            }
        }

        return !event.isCancelled();
    }

// BlockEvents.portalForcerCapture @1.17..1.20.6
    /**
     * PortalForcer.createPortal が足場・枠・ポータルを置く範囲の前の状態を控える。置く位置は 1.20.6 の vanilla と同じ式で決める
     * (見つからなかったときは pos の真上から作る。作り直す高さが取れないときは vanilla も何も置かない)。
     *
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

// BlockEvents.portalForcerCapture @1.16.2..1.16.5
    /**
     * PortalForcer.createPortal が足場・枠・ポータルを置く範囲の前の状態を控える。置く位置は 1.20.6 の vanilla と同じ式で決める
     * (見つからなかったときは pos の真上から作る。作り直す高さが取れないときは vanilla も何も置かない)。
     *
     */
    public static java.util.Map<BlockPos, BlockState> portalForcerCapture(final ServerLevel level, final BlockPos closest,
                                                                         final double closestDistance, final BlockPos origin,
                                                                         final Direction direction, final int maxPlaceableY) {
        if (!listening(org.bukkit.event.world.PortalCreateEvent.getHandlerList())) {
            return null;
        }

        BlockPos base = closest;

        if (closestDistance == -1.0) {
            // 1.16.5 の vanilla は高さ 70 から世界の高さ - 10 の間に作る
            base = new BlockPos(origin.getX(), net.minecraft.util.Mth.clamp(origin.getY(), 70, level.getHeight() - 10), origin.getZ());
        }

        if (base == null) {
            return null;
        }

        final Direction clockWise = direction.getClockWise();

        return portalCapture(level,
                base.relative(direction, -1).relative(clockWise, -1).below(),
                base.relative(direction, 2).relative(clockWise, 1).above(3));
    }

// BlockEvents.portalForcerCapture @26.4.1..
    /**
     * PortalForcer.createPortal が足場・枠・ポータルを置く範囲の前の状態を控える。置く位置は vanilla と同じ式で決める
     * (見つからなかったときは origin から作り直す。作り直す高さが取れないときは vanilla も何も置かない)。
     *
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
                    Math.clamp(origin.getY(), minStartY, maxStartY), origin.getZ() - direction.getStepZ()));
        }

        if (base == null) {
            return null;
        }

        final Direction clockWise = direction.getClockWise();

        return portalCapture(level,
                base.relative(direction, -1).relative(clockWise, -1).below(),
                base.relative(direction, 2).relative(clockWise, 1).above(3));
    }

// BlockEvents.portalEntityCapture @1.16.2..1.20.6
    /** 範囲の前の状態を控える。ポータルを通った個体があるときだけ(エンドの足場。Paper は個体を載せて出す)。 */
    public static java.util.Map<BlockPos, BlockState> portalEntityCapture(final LevelAccessor level, final BlockPos from, final BlockPos to) {
        if (portalEntity == null) {
            return null;
        }

        return portalCapture(level, from, to);
    }

// BlockEvents.enterHive @1.20.5..1.21.1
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
// @1.16.1
    // ポータル(PlayerPortalEvent・EntityPortalEvent・EntityPortalExitEvent・PortalCreateEvent)は、1.16.1 のポータルの作りが
// @..1.15.2
    // ポータル(PlayerPortalEvent・EntityPortalEvent・EntityPortalExitEvent・PortalCreateEvent)は、1.15.2 のポータルの作りが
// @..1.16.1
    // 1.16.2 より前の形(Entity.changeDimension の中で BlockPattern.PortalInfo を探す)なので、まだ出していない
// @end

// BlockEvents.iceMelt @1.16.1..1.21.1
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

// BlockEvents.iceMelt @..1.15.2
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

// BlockEvents.insideBlock @1.19.4..1.21.1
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

// BlockEvents.inventoryOf @..1.21
    private static org.bukkit.inventory.Inventory inventoryOf(final Container container) {
        if (container instanceof net.minecraft.world.CompoundContainer compound) {
            return new org.bukkit.craftbukkit.inventory.CraftInventoryDoubleChest(compound);
        }

        if (container.getOwner() != null) {
            return container.getOwner().getInventory();
        }

        return new org.bukkit.craftbukkit.inventory.CraftInventory(container);
    }

// BlockEvents.moveItem @1.20.4..1.21.1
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

// BlockEvents.moveItem @1.19.3..1.20.2
    /**
     * InventoryMoveItemEvent。ホッパーとドロッパーが容器へ 1 個入れる直前、ホッパーが容器から
     * 1 個取る直前。
     *
     * <p>効かないもの: {@code setItem} での差し替え(vanilla の行が取り出して渡す)。
     * Spigot の hopperAmount(まとめて運ぶ数)は入れていない。
     *
     * <p>このバージョンの HopperBlockEntity.setCooldown は private で、呼ぶ rule はドロッパーだけなので、ホッパーの待ち時間は置かない。
     *
     * @return 運んでよいか
     */
    public static boolean moveItem(final Container from, final Container to, final ItemStack itemStack, final boolean didSourceInitiate) {
        if (!listening(org.bukkit.event.inventory.InventoryMoveItemEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.inventory.InventoryMoveItemEvent event = new org.bukkit.event.inventory.InventoryMoveItemEvent(
                inventoryOf(from), CraftItemStack.asCraftMirror(itemStack.copyWithCount(1)), inventoryOf(to), didSourceInitiate);

        return event.callEvent();
    }

// BlockEvents.moveItem @..1.19.2
    /**
     * InventoryMoveItemEvent。ホッパーとドロッパーが容器へ 1 個入れる直前、ホッパーが容器から
     * 1 個取る直前。
     *
     * <p>効かないもの: {@code setItem} での差し替え(vanilla の行が取り出して渡す)。
     * Spigot の hopperAmount(まとめて運ぶ数)は入れていない。
     *
     * <p>このバージョンの HopperBlockEntity.setCooldown は private で、呼ぶ rule はドロッパーだけなので、ホッパーの待ち時間は置かない。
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

// BlockEvents.physicalInteract @1.17..1.21.1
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

// BlockEvents.receiveGameEvent @1.20.5..1.21.1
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

// BlockEvents.receiveGameEvent @1.20.1..1.20.4
    /**
     * BlockReceiveGameEvent。スカルクセンサーなどが振動を受ける直前。登録があるときだけ呼ばれる。
     *
     * <p>効かないもの: vanilla が受けないと判定したものを、取り消しを外して受けさせること。
     *
     * @return 受けてよいか
     */
    public static boolean receiveGameEvent(final ServerLevel level, final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.world.level.gameevent.GameEvent.Context context, final Vec3 destination, final boolean vanillaReceives) {
        final Entity entity = context.sourceEntity();
        final org.bukkit.event.block.BlockReceiveGameEvent bukkitEvent = new org.bukkit.event.block.BlockReceiveGameEvent(
                org.bukkit.craftbukkit.CraftGameEvent.minecraftToBukkit(event), bukkit(level, BlockPos.containing(destination)),
                entity == null ? null : entity.getBukkitEntity());
        bukkitEvent.setCancelled(!vanillaReceives);
        bukkitEvent.callEvent();

        return !bukkitEvent.isCancelled();
    }

// BlockEvents.receiveGameEvent @1.20
    /**
     * BlockReceiveGameEvent。スカルクセンサーなどが振動を受ける直前。登録があるときだけ呼ばれる。
     *
     * <p>効かないもの: vanilla が受けないと判定したものを、取り消しを外して受けさせること。
     *
     * @return 受けてよいか
     */
    public static boolean receiveGameEvent(final ServerLevel level, final net.minecraft.world.level.gameevent.GameEvent event,
                                           final net.minecraft.world.level.gameevent.GameEvent.Context context, final Vec3 destination, final boolean vanillaReceives) {
        final Entity entity = context.sourceEntity();
        final org.bukkit.event.block.BlockReceiveGameEvent bukkitEvent = new org.bukkit.event.block.BlockReceiveGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(
                        net.minecraft.core.registries.BuiltInRegistries.GAME_EVENT.getKey(event))), bukkit(level, BlockPos.containing(destination)),
                entity == null ? null : entity.getBukkitEntity());
        bukkitEvent.setCancelled(!vanillaReceives);
        bukkitEvent.callEvent();

        return !bukkitEvent.isCancelled();
    }

// BlockEvents.trapDoorRedstone @1.20..1.21.1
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

// BlockEvents.inventoryOf @1.21.1
    private static org.bukkit.inventory.Inventory inventoryOf(final Container container) {
        if (container instanceof net.minecraft.world.CompoundContainer compound) {
            return new org.bukkit.craftbukkit.inventory.CraftInventoryDoubleChest(compound);
        }

        if (container.getOwner() != null) {
            return container.getOwner().getInventory();
        }

        return new org.bukkit.craftbukkit.inventory.CraftInventory(container);
    }

// BlockEvents.StructureLocate @1.16.5..1.18.1
    /**
     * StructureLocateEvent の結果。取り消し、プラグインの答え、差し替えた探す条件。
     */
    public static final class StructureLocate {
        public final BlockPos result;
        public final boolean cancelled;
        public final ServerLevel level;
        public final BlockPos pos;
        public final int radius;
        public final boolean unexplored;
        public final net.minecraft.world.level.levelgen.feature.StructureFeature<?> feature;

        StructureLocate(final BlockPos result, final boolean cancelled, final ServerLevel level, final BlockPos pos, final int radius,
                        final boolean unexplored, final net.minecraft.world.level.levelgen.feature.StructureFeature<?> feature) {
            this.result = result;
            this.cancelled = cancelled;
            this.level = level;
            this.pos = pos;
            this.radius = radius;
            this.unexplored = unexplored;
            this.feature = feature;
        }
    }

// BlockEvents.structureLocate @1.17.1..1.18.1
    /**
     * StructureLocateEvent。構造物を探し始める直前(findNearestMapFeature の頭。/locate、地図、イルカ、エンダーアイなど)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * Bukkit の StructureType に無い種類は、Paper だと null を @NotNull の引数に渡すが、ここでは出さない。
     * 差し替えた種類が vanilla の表に無ければ元の種類で探す(Paper は null のまま探して落ちる)。
     *
     *
     * @return 登録が無い、または Bukkit の種類に写せなければ null
     */
    public static StructureLocate structureLocate(final ServerLevel level,
                                                  final net.minecraft.world.level.levelgen.feature.StructureFeature<?> feature,
                                                  final BlockPos center, final int radius, final boolean findUnexplored) {
        if (!ShifuEvents.listening(io.papermc.paper.event.world.StructureLocateEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.StructureType type = org.bukkit.StructureType.getStructureTypes().get(feature.getFeatureName());
        if (type == null) {
            return null;
        }

        final org.bukkit.World world = level.getWorld();
        final io.papermc.paper.event.world.StructureLocateEvent event = new io.papermc.paper.event.world.StructureLocateEvent(
                world, new org.bukkit.Location(world, center.getX(), center.getY(), center.getZ()), type, radius, findUnexplored);

        if (!event.callEvent()) {
            return new StructureLocate(null, true, level, center, radius, findUnexplored, feature);
        }

        if (event.getResult() != null) {
            return new StructureLocate(new BlockPos(event.getResult().getBlockX(), event.getResult().getBlockY(), event.getResult().getBlockZ()),
                    false, level, center, radius, findUnexplored, feature);
        }

        final org.bukkit.Location origin = event.getOrigin();
        final net.minecraft.world.level.levelgen.feature.StructureFeature<?> changed =
                net.minecraft.world.level.levelgen.feature.StructureFeature.STRUCTURES_REGISTRY.get(event.getType().getName());

        return new StructureLocate(null, false,
                level,
                new BlockPos(origin.getBlockX(), origin.getBlockY(), origin.getBlockZ()),
                event.getRadius(), event.shouldFindUnexplored(), changed != null ? changed : feature);
    }

// BlockEvents.structureLocate @1.17
    /**
     * StructureLocateEvent。構造物を探し始める直前(findNearestMapFeature の頭。/locate、地図、イルカ、エンダーアイなど)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * Bukkit の StructureType に無い種類は、Paper だと null を @NotNull の引数に渡すが、ここでは出さない。
     * 差し替えた種類が vanilla の表に無ければ元の種類で探す(Paper は null のまま探して落ちる)。
     *
     *
     * @return 登録が無い、または Bukkit の種類に写せなければ null
     */
    public static StructureLocate structureLocate(final ServerLevel level,
                                                  final net.minecraft.world.level.levelgen.feature.StructureFeature<?> feature,
                                                  final BlockPos center, final int radius, final boolean findUnexplored) {
        if (!ShifuEvents.listening(io.papermc.paper.event.world.StructureLocateEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.StructureType type = org.bukkit.StructureType.getStructureTypes().get(feature.getFeatureName());
        if (type == null) {
            return null;
        }

        final org.bukkit.World world = level.getWorld();
        final io.papermc.paper.event.world.StructureLocateEvent event = new io.papermc.paper.event.world.StructureLocateEvent(
                world, new org.bukkit.Location(world, center.getX(), center.getY(), center.getZ()), type, radius, findUnexplored);

        if (!event.callEvent()) {
            return new StructureLocate(null, true, level, center, radius, findUnexplored, feature);
        }

        if (event.getResult() != null) {
            return new StructureLocate(new BlockPos(event.getResult().getBlockX(), event.getResult().getBlockY(), event.getResult().getBlockZ()),
                    false, level, center, radius, findUnexplored, feature);
        }

        final org.bukkit.Location origin = event.getOrigin();
        final net.minecraft.world.level.levelgen.feature.StructureFeature<?> changed =
                net.minecraft.world.level.levelgen.feature.StructureFeature.STRUCTURES_REGISTRY.get(event.getType().getName());

        return new StructureLocate(null, false,
                origin.getWorld() instanceof org.bukkit.craftbukkit.CraftWorld craft ? craft.getHandle() : level,
                new BlockPos(origin.getBlockX(), origin.getBlockY(), origin.getBlockZ()),
                event.getRadius(), event.shouldFindUnexplored(), changed != null ? changed : feature);
    }

// BlockEvents.structureLocate @1.16.5
    /**
     * StructureLocateEvent。構造物を探し始める直前(findNearestMapFeature の頭。/locate、地図、イルカ、エンダーアイなど)。
     * 取り消し、プラグインの答え、差し替えた探す条件を返す(呼ぶ側が null を返す、答えを返す、引数を差し替える)。
     * Bukkit の StructureType に無い種類は、Paper だと null を @NotNull の引数に渡すが、ここでは出さない。
     * 差し替えた種類が vanilla の表に無ければ元の種類で探す(Paper は null のまま探して落ちる)。
     *
     *
     * @return 登録が無い、または Bukkit の種類に写せなければ null
     */
    public static StructureLocate structureLocate(final ServerLevel level,
                                                  final net.minecraft.world.level.levelgen.feature.StructureFeature<?> feature,
                                                  final BlockPos center, final int radius, final boolean findUnexplored) {
        if (!ShifuEvents.listening(io.papermc.paper.event.world.StructureLocateEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.StructureType type = org.bukkit.StructureType.getStructureTypes().get(feature.getFeatureName());
        if (type == null) {
            return null;
        }

        final org.bukkit.World world = level.getWorld();
        final io.papermc.paper.event.world.StructureLocateEvent event = new io.papermc.paper.event.world.StructureLocateEvent(
                world, new org.bukkit.Location(world, center.getX(), center.getY(), center.getZ()), type, radius, findUnexplored);

        if (!event.callEvent()) {
            return new StructureLocate(null, true, level, center, radius, findUnexplored, feature);
        }

        if (event.getResult() != null) {
            return new StructureLocate(new BlockPos(event.getResult().getBlockX(), event.getResult().getBlockY(), event.getResult().getBlockZ()),
                    false, level, center, radius, findUnexplored, feature);
        }

        final org.bukkit.Location origin = event.getOrigin();
        final net.minecraft.world.level.levelgen.feature.StructureFeature<?> changed =
                net.minecraft.world.level.levelgen.feature.StructureFeature.STRUCTURES_REGISTRY.get(event.getType().getName());

        return new StructureLocate(null, false,
                origin.getWorld() instanceof org.bukkit.craftbukkit.CraftWorld ? ((org.bukkit.craftbukkit.CraftWorld) origin.getWorld()).getHandle() : level,
                new BlockPos(origin.getBlockX(), origin.getBlockY(), origin.getBlockZ()),
                event.getRadius(), event.shouldFindUnexplored(), changed != null ? changed : feature);
    }

// BlockEvents.neighborPhysics @..1.21.11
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

// BlockEvents.shapePhysics @..1.21.11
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

// BlockEvents.doorPower @1.21.10..1.21.11
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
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

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, open).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }

        return false;
    }

// BlockEvents.doorPower @1.21.5..1.21.9
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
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

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, open).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 2);
        }

        return false;
    }

// BlockEvents.poweredRailRedstone @..1.21.1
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

// BlockEvents.redstoneWireTo @..1.21.1
    /**
     * BlockRedstoneEvent(レッドストーンダスト)。CraftBukkit と同じく、強さが変わるときだけ出す。
     *
     * @return 書く強さ(プラグインが決めた強さ。変わらないときと登録が無いときは newCurrent)
     */
    public static int redstoneWireTo(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                     final int oldCurrent, final int newCurrent) {
        return oldCurrent == newCurrent ? newCurrent : redstonePower(level, pos, oldCurrent, newCurrent);
    }

// BlockEvents.doorPower @1.20..1.21.4
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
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

// BlockEvents.doorPower @1.19.4
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
     *
     * @return vanilla を続けてよいか(登録が無いときだけ true)
     */
    public static boolean doorPower(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final net.minecraft.world.level.block.state.BlockState state,
                                    final net.minecraft.world.level.block.state.properties.BlockSetType type) {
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
                level.playSound(null, pos, open ? type.doorOpen() : type.doorClose(), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
                level.gameEvent(null, open ? net.minecraft.world.level.gameevent.GameEvent.BLOCK_OPEN : net.minecraft.world.level.gameevent.GameEvent.BLOCK_CLOSE, pos);
            }

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, open).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 2);
        }

        return false;
    }

// BlockEvents.doorPower @1.19.3
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
     *
     * @return vanilla を続けてよいか(登録が無いときだけ true)
     */
    public static boolean doorPower(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final net.minecraft.world.level.block.state.BlockState state,
                                    final net.minecraft.sounds.SoundEvent openSound, final net.minecraft.sounds.SoundEvent closeSound) {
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
                level.playSound(null, pos, open ? openSound : closeSound, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
                level.gameEvent(null, open ? net.minecraft.world.level.gameevent.GameEvent.BLOCK_OPEN : net.minecraft.world.level.gameevent.GameEvent.BLOCK_CLOSE, pos);
            }

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, open).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 2);
        }

        return false;
    }

// BlockEvents.doorPower @1.19..1.19.2
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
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
                level.gameEvent(null, open ? net.minecraft.world.level.gameevent.GameEvent.BLOCK_OPEN : net.minecraft.world.level.gameevent.GameEvent.BLOCK_CLOSE, pos);
            }

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, open).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 2);
        }

        return false;
    }

// BlockEvents.doorPower @1.17..1.18.2
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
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
                level.gameEvent(open ? net.minecraft.world.level.gameevent.GameEvent.BLOCK_OPEN : net.minecraft.world.level.gameevent.GameEvent.BLOCK_CLOSE, pos);
            }

            level.setBlock(pos, state.setValue(net.minecraft.world.level.block.DoorBlock.POWERED, open).setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 2);
        }

        return false;
    }

// BlockEvents.doorPower @..1.16.5
    /**
     * BlockRedstoneEvent(扉)。Paper と同じく、上下のどちらかの受ける強さの大きい方を新しい強さ、電源が入っていれば 15 を
     * 古い強さにして、0 かどうかが変わるときだけ出し、プラグインが決めた強さが 0 より大きいかで開け閉めする
     * (音・ゲームイベント・置き直しは vanilla の neighborChanged と同じ)。vanilla の条件(隣が扉でない・電源の有無が
     * 変わった)は見ない。登録が無ければ何もしない。
     *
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

// BlockEvents.redstoneCount @..1.21.11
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

// BlockEvents.trappedChest @1.16.1..1.21.11
    /** 罠付きチェスト(ContainerOpenersCounter)。そこが罠付きチェストのときだけ {@link #redstoneCount} を出す。 */
    public static void trappedChest(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final int oldCount, final int newCount) {
        if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.TRAPPED_CHEST)) {
            redstoneCount(level, pos, oldCount, newCount);
        }
    }

// BlockEvents.trappedChest @..1.15.2
    /** 罠付きチェスト(ContainerOpenersCounter)。そこが罠付きチェストのときだけ {@link #redstoneCount} を出す。 */
    public static void trappedChest(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                    final int oldCount, final int newCount) {
        if (level.getBlockState(pos).getBlock() == net.minecraft.world.level.block.Blocks.TRAPPED_CHEST) {
            redstoneCount(level, pos, oldCount, newCount);
        }
    }

// BlockEvents.trappedChestEntity @..1.16.5
    /** 罠付きチェスト(1.16.5 以下の ChestBlockEntity)。世界に置かれた罠付きチェストのときだけ出す。 */
    public static void trappedChestEntity(final net.minecraft.world.level.block.entity.BlockEntity chest,
                                          final int oldCount, final int newCount) {
        if (chest.getLevel() != null && chest.getBlockState().getBlock() == net.minecraft.world.level.block.Blocks.TRAPPED_CHEST) {
            redstoneCount(chest.getLevel(), chest.getBlockPos(), oldCount, newCount);
        }
    }

// BlockEvents.lecternRedstone @..1.21.11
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

// BlockEvents.trapDoorRedstone @..1.19.4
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

// BlockEvents.physicalInteract @..1.16.5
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

// BlockEvents.pressurePlateCount @..1.21.1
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

// BlockEvents.weightedPlateSignal @..1.21.1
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

// BlockEvents.weavingSource @1.21..
    private static Entity weavingSource;

// BlockEvents.weavingSource @1.21..
    /** 蜘蛛の巣の効果で死んだ実体を置く(null で外す)。登録が無ければ置かない。 */
    public static void weavingSource(final Entity entity) {
        weavingSource = entity != null && listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList()) ? entity : null;
    }

// BlockEvents.weavingCobweb @1.21..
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

// BlockEvents.tiltSource @1.17..
    private static Entity tiltSource;

// BlockEvents.tiltSource @1.17..
    /** ビッグドリップリーフを傾ける元(乗った実体・当たった飛び道具)を置く。登録が無ければ置かない。 */
    public static void tiltSource(final Entity entity) {
        tiltSource = listening(org.bukkit.event.entity.EntityChangeBlockEvent.getHandlerList()) ? entity : null;
    }

// BlockEvents.tiltChange @1.17..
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

// BlockEvents.transformBlock @26.3..
    /**
     * アイテムの部品 BlockTransformer でブロックを変える(斧で皮を剥ぐ・錆を落とす・蝋を剥がすなど)。EntityChangeBlockEvent。
     * 取り消されたら、積めるアイテムで無限の素材でなければ手のスロットを送り直す。使った相手がいなければ出さない。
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

// BlockEvents.statueReanimate @1.21.9..
    /**
     * 斧で銅のゴーレムの像から戻す。EntityChangeBlockEvent(流体の古いブロックへ)。像から作るゴーレムが無ければ出さない。
     *
     * @return 戻してよいか
     */
    public static boolean statueReanimate(final Entity player, final Level level, final BlockPos pos, final Entity golem) {
        return golem == null || entityChangeBlock(player, pos, level.getFluidState(pos).createLegacyBlock());
    }

// BlockEvents.farmTrample @..1.19.3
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
// @..1.16.5,1.21.3..

// @1.21.3..
    // ------------------------------------------------------------ カボチャを刈る
// @end

// BlockEvents.pumpkinCaught @1.21.9..
    /** 戦利品の表で落とすはずだった実体。登録があるあいだ {@link #pumpkinCatch} が控え、{@link #pumpkinShearCaught} が落とす。 */
    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> pumpkinCaught;

// BlockEvents.pumpkinCatch @1.21.9..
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

// BlockEvents.pumpkinShearCaught @26.3..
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

// BlockEvents.pumpkinShearCaught @1.21.9..26.2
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
            drops.add(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(entity.getItem()));
        }
        final io.papermc.paper.event.block.PlayerShearBlockEvent event = new io.papermc.paper.event.block.PlayerShearBlockEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(tool), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand), drops);
        if (!event.callEvent()) {
            return false;
        }

        pumpkinSpawn(level, pos, made, event.getDrops(), direction);
        return true;
    }

// BlockEvents.pumpkinDrops @1.21.3..1.21.8
    /** 刈る前のイベントが通ったときの落とす物。登録が無ければ null。{@link #pumpkinDrop} が読む。 */
    private static java.util.List<org.bukkit.inventory.ItemStack> pumpkinDrops;

// BlockEvents.pumpkinShear @1.21.3..1.21.8
    /**
     * PlayerShearBlockEvent(カボチャをハサミで刈る)。Paper と同じく、刈る前に種 4 つを落とす物として出す。
     *
     * @return 刈ってよいか
     */
    public static boolean pumpkinShear(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                       final net.minecraft.world.entity.player.Player player,
                                       final net.minecraft.world.InteractionHand hand,
                                       final net.minecraft.world.item.ItemStack tool) {
        pumpkinDrops = null;
        if (!(player instanceof net.minecraft.server.level.ServerPlayer)
                || !ShifuEvents.listening(io.papermc.paper.event.block.PlayerShearBlockEvent.getHandlerList())) {
            return true;
        }

        final java.util.List<org.bukkit.inventory.ItemStack> drops = new java.util.ArrayList<>();
        drops.add(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PUMPKIN_SEEDS, 4)));
        final io.papermc.paper.event.block.PlayerShearBlockEvent event = new io.papermc.paper.event.block.PlayerShearBlockEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(tool), org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand), drops);
        if (!event.callEvent()) {
            return false;
        }

        pumpkinDrops = event.getDrops();
        return true;
    }

// BlockEvents.pumpkinDrop @1.21.3..1.21.8
    /**
     * 刈ったカボチャの種を落とす。刈る前のイベントが無ければ vanilla のまま(true)。あれば Paper と同じく
     * イベントの落とす物を 1 つずつ落とし(最初の 1 つは vanilla が作った実体に入れる)、false を返す。
     */
    public static boolean pumpkinDrop(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                      final net.minecraft.world.entity.item.ItemEntity entity,
                                      final net.minecraft.core.Direction direction) {
        final java.util.List<org.bukkit.inventory.ItemStack> drops = pumpkinDrops;
        pumpkinDrops = null;
        if (drops == null) {
            return true;
        }

        pumpkinSpawn(level, pos, java.util.Collections.singletonList(entity), drops, direction);
        return false;
    }

// BlockEvents.pumpkinSpawn @1.21.3..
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

// BlockEvents.furnaceTaker @1.21.3..
    private static net.minecraft.server.level.ServerPlayer furnaceTaker;
// BlockEvents.furnaceTaken @1.21.3..
    private static net.minecraft.world.item.ItemStack furnaceTaken;
// BlockEvents.furnaceCount @1.21.3..
    private static int furnaceCount;

// BlockEvents.furnaceTakeBy @1.21.3..
    /** FurnaceExtractEvent。{@code FurnaceResultSlot.checkTakeAchievements} で取り出した人と数を控える。経験値を出す {@link #furnaceExp} が読む。 */
    public static void furnaceTakeBy(final net.minecraft.world.entity.player.Player player, final net.minecraft.world.item.ItemStack stack, final int count) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer && listening(org.bukkit.event.block.BlockExpEvent.getHandlerList())) {
            furnaceTaker = serverPlayer;
            furnaceTaken = stack.copy();
            furnaceCount = count;
        }
    }

// BlockEvents.dispenseItem @1.20.2..1.21.1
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
// @..1.16.5
    // ------------------------------------------------------------ 大釜(1 つのブロックの CauldronBlock)
// @end

// BlockEvents.cauldronDone @..1.16.5
    /** 分かれ目で出して通った大釜の位置。そのあとの setWaterLevel(cauldronSet)で二重に出さないため。 */
    private static net.minecraft.core.BlockPos cauldronDone;

// BlockEvents.cauldronChange @..1.16.5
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

// BlockEvents.cauldronSet @..1.16.5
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

// BlockEvents.cauldronRain @..1.16.5
    /** 雨で満ちる(UNKNOWN。vanilla のとおり 1 つ増やす)。 */
    public static boolean cauldronRain(final net.minecraft.world.level.Level level, final net.minecraft.core.BlockPos pos,
                                       final net.minecraft.world.level.block.state.BlockState state) {
        if (!listening(org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList())) {
            return true;
        }

        return cauldronEvent(level, pos, state, state.getValue(net.minecraft.world.level.block.CauldronBlock.LEVEL) + 1, null,
                org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason.UNKNOWN);
    }

// BlockEvents.cauldronEvent @..1.16.5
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

// BlockEvents.dispenseItem @..1.20.1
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

// BlockEvents.dispenseItem @26.4.1..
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
            dispenseDenied = true;

            return false;
        }

        itemEntity.setItem(CraftItemStack.asNMSCopy(event.getItem()));
        itemEntity.setDeltaMovement(CraftVector.toVec3(event.getVelocity()));

        return true;
    }

// BlockEvents.takeDispenseDenied @26.4.1..
    /** {@link #dispenseItem} が取り消されていたか。{@code DropItemDispenseBehavior} が失敗を返すために見る。 */
    public static boolean takeDispenseDenied() {
        final boolean denied = dispenseDenied;
        dispenseDenied = false;

        return denied;
    }

// BlockEvents.dispenseDenied @26.4.1..
    private static boolean dispenseDenied;

// BlockEvents.behaviourLookup @26.4.1..
    /** そのディスペンサー(ドロッパー)でアイテムごとの挙動を引く。 */
    public static net.minecraft.core.dispenser.DispenseBehavior.DispenseBehaviourLookup behaviourLookup(final BlockSource source) {
        return stack -> ((net.minecraft.world.level.block.DispenserBlock) source.state().getBlock()).shifuDispenseMethods(source.level(), stack);
    }

// BlockEvents.dispenseResult @26.4.1..
    /**
     * BlockDispenseEvent。Paper が {@code CraftEventFactory.handleBlockDispenseEvent} で出す所。
     *
     * @return 取り消しか、種類の違うアイテムに差し替えられたときの結果。続けてよければ null
     */
    public static net.minecraft.core.dispenser.DispenseBehavior.DispenseResult dispenseResult(
            final BlockSource source, final BlockPos to, final ItemStack dispensed, final net.minecraft.core.dispenser.DispenseBehavior behavior) {
        if (!listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return null;
        }

        return CraftEventFactory.handleBlockDispenseEvent(source, to, dispensed, behavior);
    }

// BlockEvents.igniteSource @26.4.1..
    private static BlockSource igniteSource;

// BlockEvents.igniteItem @26.4.1..
    private static ItemStack igniteItem;

// BlockEvents.igniteBehavior @26.4.1..
    private static net.minecraft.core.dispenser.DispenseBehavior igniteBehavior;

// BlockEvents.igniteResult @26.4.1..
    private static net.minecraft.core.dispenser.DispenseBehavior.DispenseResult igniteResult;

// BlockEvents.igniting @26.4.1..
    /**
     * {@code IgniteDispenseBehavior.execute} が {@code tryIgnite} を呼ぶ直前。static な {@code tryIgnite} には
     * ディスペンサーが渡らないので、ここで置く。
     */
    public static void igniting(final BlockSource source, final ItemStack dispensed, final net.minecraft.core.dispenser.DispenseBehavior behavior) {
        igniteSource = source;
        igniteItem = dispensed;
        igniteBehavior = behavior;
        igniteResult = null;
    }

// BlockEvents.igniteStopped @26.4.1..
    /** 火を付ける相手が決まったところ。BlockDispenseEvent を 1 度だけ出す。@return 止めるか */
    public static boolean igniteStopped(final BlockPos to) {
        if (igniteItem != null) {
            igniteResult = dispenseResult(igniteSource, to, igniteItem, igniteBehavior);
            igniteItem = null;
        }

        return igniteResult != null;
    }

// BlockEvents.igniteFire @26.4.1..
    /** BlockIgniteEvent。ディスペンサーが火を置く直前。@return 置いてよいか */
    public static boolean igniteFire(final Level level, final BlockPos pos) {
        return !listening(org.bukkit.event.block.BlockIgniteEvent.getHandlerList())
                || !CraftEventFactory.callBlockIgniteEvent(level, pos, igniteSource.pos()).isCancelled();
    }

// BlockEvents.igniteTntStopped @26.4.1..
    /**
     * {@code tryIgnite} の先頭。TNT に火を付けるなら BlockDispenseEvent を出し、続く TNTPrimeEvent の理由を置く。
     * vanilla の行は {@code else if} の条件の中で {@code TntBlock.prime} を呼ぶので、その前で済ませる。
     *
     * @return 止めるか
     */
    public static boolean igniteTntStopped(final ServerLevel level, final BlockPos pos, final BlockState target) {
        if (!(target.getBlock() instanceof net.minecraft.world.level.block.TntBlock)
                || !level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.TNT_EXPLODES)) {
            return false;
        }

        if (igniteStopped(pos)) {
            return true;
        }

        ShifuEvents.tntPrimeCause(org.bukkit.event.block.TNTPrimeEvent.PrimeCause.DISPENSER, null, null);

        return false;
    }

// BlockEvents.takeIgniteResult @26.4.1..
    /** {@link #igniteStopped} が止めたときの結果を取り出す。止めていなければ null。 */
    public static net.minecraft.core.dispenser.DispenseBehavior.DispenseResult takeIgniteResult() {
        final net.minecraft.core.dispenser.DispenseBehavior.DispenseResult result = igniteResult;
        igniteSource = null;
        igniteItem = null;
        igniteBehavior = null;
        igniteResult = null;

        return result;
    }

// BlockEvents.transformByDispenser @26.4.1..
    /**
     * ディスペンサーがアイテムの部品 BlockTransformer でブロックを変える直前(ハニカムで蝋を塗る、斧で皮を剥ぐなど)。
     * 変えるものが無ければ出さない。Paper は {@code transformBlock} に発火を渡して中で出すが、vanilla の行は
     * {@code return} の式で呼ぶので、変えるかどうかを先に調べる。
     *
     * @return {@link #dispenseResult} と同じ
     */
    public static net.minecraft.core.dispenser.DispenseBehavior.DispenseResult transformByDispenser(
            final BlockSource source, final BlockPos pos, final ItemStack dispensed,
            final net.minecraft.core.component.BlockTransformer transformer, final net.minecraft.core.dispenser.DispenseBehavior behavior) {
        if (!listening(org.bukkit.event.block.BlockDispenseEvent.getHandlerList())) {
            return null;
        }

        final net.minecraft.core.Direction face = source.state().getValue(net.minecraft.world.level.block.DispenserBlock.FACING).getOpposite();
        final net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create();

        for (final net.minecraft.core.component.BlockTransformer.BlockTransformData data : transformer.transforms()) {
            if (!data.disallowedFaces().contains(face)
                    && data.blockStateProvider().value().getOptionalState(source.level(), random, pos) != null) {
                return dispenseResult(source, pos, dispensed, behavior);
            }
        }

        return null;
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

// BlockEvents.vibrationListen @1.17..1.18.2
    /**
     * BlockReceiveGameEvent。振動を受ける判定の直前。vanilla の判定を既定の取り消しとして渡す。
     * vanilla の判定はこのあとにも残るので、取り消しを外しても受けない(1.20 以降と同じ)。
     *
     * @return 受けてよいか
     */
    public static boolean vibrationListen(final net.minecraft.world.level.Level level, final net.minecraft.world.level.gameevent.GameEvent event,
                                          final net.minecraft.world.entity.Entity source, final net.minecraft.core.BlockPos at, final boolean listen) {
        final org.bukkit.event.block.BlockReceiveGameEvent received = new org.bukkit.event.block.BlockReceiveGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(net.minecraft.core.Registry.GAME_EVENT.getKey(event))),
                org.bukkit.craftbukkit.block.CraftBlock.at(level, at), source == null ? null : source.getBukkitEntity());
        received.setCancelled(!listen);

        return received.callEvent();
    }

// BlockEvents.multifaceSource @1.17..1.18.2
    /** マルチフェイスの広がりの元(Paper は spreadToFace の署名に足して渡す)。世界の生成では出さないので覚えない。 */
    private static BlockPos multifaceSource;

// BlockEvents.multifaceSource @1.19..
    /** マルチフェイスの広がりの元(Paper は SpreadPos に持たせる)。世界の生成では出さないので覚えない。 */
    private static BlockPos multifaceSource;

// BlockEvents.multifaceSource @1.17..
    public static void multifaceSource(final Object level, final BlockPos pos) {
        if (level instanceof net.minecraft.world.level.Level) {
            multifaceSource = pos.immutable();
        }
    }

// BlockEvents.multifaceSource @1.17..
    public static BlockPos multifaceSource() {
        return multifaceSource;
    }

// BlockEvents.crafterMoveCancelled @1.21..
    private static boolean crafterMoveCancelled;

// BlockEvents.crafterMove @26.3..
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

// BlockEvents.crafterMove @1.21..26.2
    /**
     * InventoryMoveItemEvent。クラフターが作った物を前の入れ物へ移す直前。
     *
     * <p>読んだ位置: CrafterBlock(dispenseItem の InventoryMoveItemEvent)
     *
     * @return 移す物(プラグインが変えていれば変えた物)
     */
    public static net.minecraft.world.item.ItemStack crafterMove(final net.minecraft.world.Container from, final net.minecraft.world.Container into,
                                                                 final net.minecraft.world.item.ItemStack stack) {
        final org.bukkit.event.inventory.InventoryMoveItemEvent event = new org.bukkit.event.inventory.InventoryMoveItemEvent(inventoryOf(from),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack), inventoryOf(into), true);
        crafterMoveCancelled = !event.callEvent();

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getItem());
    }

// BlockEvents.crafterMoveCancelled @1.21..
    /** 取り消されたか(読むと消える)。 */
    public static boolean crafterMoveCancelled() {
        final boolean cancelled = crafterMoveCancelled;
        crafterMoveCancelled = false;

        return cancelled;
    }

// BlockEvents.sculkActivating @26.1.1..
    /** {@link #sculkActivate} が強さを変えて activate を呼び直している間。 */
    private static boolean sculkActivating;

// BlockEvents.sculkActivate @26.1.1..
    /**
     * BlockRedstoneEvent(スカルクセンサーが振動で起動して出力が上がる)。Paper は activate の引数の強さを書き換えて続け、
     * 0 にされたら起動しない。vanilla の引数は final なので、強さを変えられたらその強さで activate を呼び直す(呼び直しでは出さない)。
     *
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

// BlockEvents.lockCheck @1.21.3..1.21.10
    /**
     * BlockLockCheckEvent(鍵つきの容器)。Paper は {@code BaseContainerBlockEntity.canUnlock} に容器を渡す形を足し、
     * その中で出す。呼ぶのは容器を開くとき({@code canOpen})とビーコンを開くとき。
     *
     *
     * @return 開けてよいか
     */
    public static boolean lockCheck(final net.minecraft.world.entity.player.Player player, final net.minecraft.world.LockCode code,
                                    final net.minecraft.network.chat.Component displayName,
                                    final net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) || blockEntity.getLevel() == null
                || blockEntity.getLevel().getBlockEntity(blockEntity.getBlockPos()) != blockEntity) {
            return net.minecraft.world.level.block.entity.BaseContainerBlockEntity.canUnlock(player, code, displayName);
        }

        final org.bukkit.block.Block block = org.bukkit.craftbukkit.block.CraftBlock.at(blockEntity.getLevel(), blockEntity.getBlockPos());
        final net.kyori.adventure.text.Component lockedMessage = net.kyori.adventure.text.Component.translatable("container.isLocked",
                io.papermc.paper.adventure.PaperAdventure.asAdventure(displayName));
        final net.kyori.adventure.sound.Sound lockedSound = net.kyori.adventure.sound.Sound.sound(org.bukkit.Sound.BLOCK_CHEST_LOCKED,
                net.kyori.adventure.sound.Sound.Source.BLOCK, 1.0F, 1.0F);
        final io.papermc.paper.event.block.BlockLockCheckEvent event = new io.papermc.paper.event.block.BlockLockCheckEvent(block,
                serverPlayer.getBukkitEntity(), lockedMessage, lockedSound);
        event.callEvent();
        if (event.getResult() == org.bukkit.event.Event.Result.ALLOW) {
            return true;
        }

        if (event.getResult() == org.bukkit.event.Event.Result.DENY || (!player.isSpectator() && !code.unlocksWith(event.isUsingCustomKeyItemStack()
                ? org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getKeyItem()) : player.getMainHandItem()))) {
            if (event.getLockedMessage() != null) {
                event.getPlayer().sendActionBar(event.getLockedMessage());
            }

            if (event.getLockedSound() != null) {
                event.getPlayer().playSound(event.getLockedSound());
            }

            return false;
        }

        return true;
    }

// BlockEvents.listeningLockCheck @1.21.3..1.21.10
    /** BlockLockCheckEvent に登録があるか。 */
    public static boolean listeningLockCheck() {
        return listening(io.papermc.paper.event.block.BlockLockCheckEvent.getHandlerList());
    }

// BlockEvents.brushDrop @1.20..1.21.1
    /**
     * BlockDropItemEvent(ブラシで怪しい砂・砂利から掘り出す)。Paper は {@code dropContent} の {@code addFreshEntity} を
     * {@code handleBlockDropItemEvent} に置き換え、取り消されなければその中で世界に足す。
     *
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

// BlockEvents.vibrationListen @1.19.3..1.19.4
    /**
     * BlockReceiveGameEvent。振動を受ける判定の直前。vanilla の判定を既定の取り消しとして渡す。
     * vanilla の判定はこのあとにも残るので、取り消しを外しても受けない(1.20 以降と同じ)。
     *
     * @return 受けてよいか
     */
    public static boolean vibrationListen(final net.minecraft.world.level.Level level, final net.minecraft.world.level.gameevent.GameEvent event,
                                          final net.minecraft.world.entity.Entity source, final net.minecraft.core.BlockPos at, final boolean listen) {
        final org.bukkit.event.block.BlockReceiveGameEvent received = new org.bukkit.event.block.BlockReceiveGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(net.minecraft.core.registries.BuiltInRegistries.GAME_EVENT.getKey(event))),
                org.bukkit.craftbukkit.block.CraftBlock.at(level, at), source == null ? null : source.getBukkitEntity());
        received.setCancelled(!listen);

        return received.callEvent();
    }

// BlockEvents.vibrationListen @1.19..1.19.2
    /**
     * BlockReceiveGameEvent。振動を受ける判定の直前。vanilla の判定を既定の取り消しとして渡す。
     * vanilla の判定はこのあとにも残るので、取り消しを外しても受けない(1.20 以降と同じ)。
     *
     * @return 受けてよいか
     */
    public static boolean vibrationListen(final net.minecraft.world.level.Level level, final net.minecraft.world.level.gameevent.GameEvent event,
                                          final net.minecraft.world.entity.Entity source, final net.minecraft.core.BlockPos at, final boolean listen) {
        final org.bukkit.event.block.BlockReceiveGameEvent received = new org.bukkit.event.block.BlockReceiveGameEvent(
                org.bukkit.GameEvent.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(net.minecraft.core.Registry.GAME_EVENT.getKey(event))),
                org.bukkit.craftbukkit.block.CraftBlock.at(level, at), source == null ? null : source.getBukkitEntity());
        received.setCancelled(!listen);

        return received.callEvent();
    }

// BlockEvents.lilyBefore @..1.15.2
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

// BlockEvents.lilyPlace @..1.15.2
    /**
     * スイレンの葉を置いたあと。取り消されたら控えに戻す(Paper と同じ)。
     *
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
// @..1.16.1

    // ------------------------------------------------------------ ポータル(1.16.1 以下の作り)
// @end

// BlockEvents.oldPortalOwner @..1.16.1
    /** 入口の発火で変えられた行き先。持ち主の changeDimension の中だけで読む。 */
    private static Entity oldPortalOwner;
// BlockEvents.oldPortalWorld @..1.16.1
    private static ServerLevel oldPortalWorld;
// BlockEvents.oldPortalExit @..1.16.1
    private static double[] oldPortalExit;

// BlockEvents.portalWorld @1.16.1
    /** 入口の発火で変えられた世界(変えられていなければ渡されたもの)。 */
    public static ServerLevel portalWorld(final Entity entity, final ServerLevel destination) {
        return oldPortalOwner == entity && oldPortalWorld != null ? oldPortalWorld : destination;
    }

// BlockEvents.portalWorld @..1.15.2
    /** 入口の発火で変えられた世界(変えられていなければ渡されたもの)。 */
    public static net.minecraft.world.level.dimension.DimensionType portalWorld(final Entity entity, final net.minecraft.world.level.dimension.DimensionType destination) {
        return oldPortalOwner == entity && oldPortalWorld != null ? oldPortalWorld.getDimension().getType() : destination;
    }

// BlockEvents.portalX @..1.16.1
    /** 入口の発火で変えられた位置(変えられていなければ渡されたもの)。 */
    public static double portalX(final Entity entity, final double x) {
        return oldPortalOwner == entity && oldPortalExit != null ? oldPortalExit[0] : x;
    }

// BlockEvents.portalY @..1.16.1
    public static double portalY(final Entity entity, final double y) {
        return oldPortalOwner == entity && oldPortalExit != null ? oldPortalExit[1] : y;
    }

// BlockEvents.portalZ @..1.16.1
    public static double portalZ(final Entity entity, final double z) {
        return oldPortalOwner == entity && oldPortalExit != null ? oldPortalExit[2] : z;
    }

// BlockEvents.playerPortal @1.16.1
    /**
     * PlayerPortalEvent。{@code ServerPlayer.changeDimension} の入口。エンドからオーバーワールドへ戻る(クレジット)ときは出さない
     * (Paper と同じ)。出口は vanilla と同じ計算で出す(vanilla は計算する前に新しい世界の Respawn を送るので、入口で出す)。
     * 取り消されたら true を返し、呼ぶ側は null を返す。変えられた世界と位置は {@link #portalWorld}・{@link #portalX} などで差し替える。
     *
     * <p>効かないもの: ポータルを探す半径・作る半径・作るか(vanilla のポータルの探し方には渡せない)。
     *
     *
     * @return 取り消されたか
     */
    public static boolean playerPortal(final ServerPlayer player, final ServerLevel destination) {
        oldPortalOwner = null;
        oldPortalWorld = null;
        oldPortalExit = null;
        if (!listening(org.bukkit.event.player.PlayerPortalEvent.getHandlerList())) {
            return false;
        }

        final ServerLevel from = player.getLevel();
        if (from.dimension() == net.minecraft.world.level.Level.END && destination.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            return false;
        }

        final ServerLevel to = destination;
        final boolean toEnd = to.dimension() == net.minecraft.world.level.Level.END;
        final boolean end = toEnd || from.dimension() == net.minecraft.world.level.Level.END;
        final org.bukkit.Location at = player.getBukkitEntity().getLocation();
        double x = at.getX();
        double y = at.getY();
        double z = at.getZ();
        float yaw = at.getYaw();
        float pitch = at.getPitch();
        if (toEnd) {
            final BlockPos spawn = ServerLevel.END_SPAWN_POINT;
            x = spawn.getX();
            y = spawn.getY();
            z = spawn.getZ();
            yaw = 90.0F;
            pitch = 0.0F;
        } else if (!from.dimensionType().shrunk() && to.dimensionType().shrunk()) {
            x /= 8.0;
            z /= 8.0;
        } else if (from.dimensionType().shrunk() && !to.dimensionType().shrunk()) {
            x *= 8.0;
            z *= 8.0;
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

// BlockEvents.playerPortal @1.15.1..1.15.2
    /**
     * PlayerPortalEvent。{@code ServerPlayer.changeDimension} の入口。エンドからオーバーワールドへ戻る(クレジット)ときは出さない
     * (Paper と同じ)。出口は vanilla と同じ計算で出す(vanilla は計算する前に新しい世界の Respawn を送るので、入口で出す)。
     * 取り消されたら true を返し、呼ぶ側は null を返す。変えられた世界と位置は {@link #portalWorld}・{@link #portalX} などで差し替える。
     *
     * <p>効かないもの: ポータルを探す半径・作る半径・作るか(vanilla のポータルの探し方には渡せない)。
     *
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

// BlockEvents.playerPortal @..1.15
    /**
     * PlayerPortalEvent。{@code ServerPlayer.changeDimension} の入口。エンドからオーバーワールドへ戻る(クレジット)ときは出さない
     * (Paper と同じ)。出口は vanilla と同じ計算で出す(vanilla は計算する前に新しい世界の Respawn を送るので、入口で出す)。
     * 取り消されたら true を返し、呼ぶ側は null を返す。変えられた世界と位置は {@link #portalWorld}・{@link #portalX} などで差し替える。
     *
     * <p>効かないもの: ポータルを探す半径・作る半径・作るか(vanilla のポータルの探し方には渡せない)。
     *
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
        // このバージョンの Paper-API の PlayerPortalEvent には半径を受けるコンストラクタが無い
        final org.bukkit.event.player.PlayerPortalEvent event = new org.bukkit.event.player.PlayerPortalEvent(
                player.getBukkitEntity(), enter, exit.clone(), cause);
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

// BlockEvents.portalPos @..1.16.1
    /** 入口の発火で変えられた出口のブロックの位置(変えられていなければ渡されたもの)。 */
    public static BlockPos portalPos(final Entity entity, final BlockPos pos) {
        return oldPortalOwner == entity && oldPortalExit != null
                ? new BlockPos(oldPortalExit[0], oldPortalExit[1], oldPortalExit[2]) : pos;
    }

// BlockEvents.entityPortal @1.16.1
    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。出口の位置は vanilla と同じ計算で出す
     * (vanilla は先に乗り物から降ろすので、入口で出す)。取り消されたら true を返し、呼ぶ側は null を返す。
     * 変えられた世界と位置は {@link #portalWorld}・{@link #portalPos} で差し替える。
     *
     * <p>効かないもの: ポータルを探す半径。
     *
     *
     * @return 取り消されたか
     */
    public static boolean entityPortal(final Entity entity, final ServerLevel destination) {
        oldPortalOwner = null;
        oldPortalWorld = null;
        oldPortalExit = null;
        if (!listening(org.bukkit.event.entity.EntityPortalEvent.getHandlerList()) || !(entity.level instanceof ServerLevel)) {
            return false;
        }

        final ServerLevel from = (ServerLevel) entity.level;
        final ServerLevel to = destination;
        final org.bukkit.Location at = entity.getBukkitEntity().getLocation();
        final BlockPos exitPos;
        boolean search = false;
        if (from.dimension() == net.minecraft.world.level.Level.END && to.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            exitPos = to.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, to.getSharedSpawnPos());
        } else if (to.dimension() == net.minecraft.world.level.Level.END) {
            exitPos = ServerLevel.END_SPAWN_POINT;
        } else {
            double x = at.getX();
            double z = at.getZ();
            if (!from.dimensionType().shrunk() && to.dimensionType().shrunk()) {
                x /= 8.0;
                z /= 8.0;
            } else if (from.dimensionType().shrunk() && !to.dimensionType().shrunk()) {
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

// BlockEvents.entityPortal @1.15.1..1.15.2
    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。出口の位置は vanilla と同じ計算で出す
     * (vanilla は先に乗り物から降ろすので、入口で出す)。取り消されたら true を返し、呼ぶ側は null を返す。
     * 変えられた世界と位置は {@link #portalWorld}・{@link #portalPos} で差し替える。
     *
     * <p>効かないもの: ポータルを探す半径。
     *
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

// BlockEvents.entityPortal @..1.15
    /**
     * EntityPortalEvent。プレイヤー以外の {@code Entity.changeDimension} の入口。出口の位置は vanilla と同じ計算で出す
     * (vanilla は先に乗り物から降ろすので、入口で出す)。取り消されたら true を返し、呼ぶ側は null を返す。
     * 変えられた世界と位置は {@link #portalWorld}・{@link #portalPos} で差し替える。
     *
     * <p>効かないもの: ポータルを探す半径。
     *
     * <p>読んだ位置: Paper-Server の HEAD:src/main/java/net/minecraft/world/entity/Entity.java(teleportTo)、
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
        // このバージョンの Paper-API の EntityPortalEvent には半径を受けるコンストラクタが無い
        final org.bukkit.event.entity.EntityPortalEvent event = new org.bukkit.event.entity.EntityPortalEvent(
                entity.getBukkitEntity(), enter, exit.clone());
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

// BlockEvents.portalEntity @..1.16.1
    /** ポータルを通った個体(エンドの足場の PortalCreateEvent に載せる)。 */
    private static Entity portalEntity;

// BlockEvents.portalEntity @..1.16.1
    /** ポータルを通った個体を置く。 */
    public static void portalEntity(final Entity entity) {
        portalEntity = entity;
    }

// BlockEvents.portalCapture @..1.16.1
    /**
     * ポータルを作る範囲(from から to の箱)の前の状態を控える(PortalCreateEvent に登録があるときだけ)。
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

// BlockEvents.portalCreated @1.14.1..1.16.1
    /**
     * PortalCreateEvent。vanilla がポータル(かエンドの足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
     * 取り消されたら全部、プラグインが並びから外したブロックはそれだけを前の状態に戻す(1.16.2 以上と同じ)。
     * Paper は置く前に出し、取り消されたら置かない。
     *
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

// BlockEvents.portalCreated @..1.14
    /**
     * PortalCreateEvent。vanilla がポータル(かエンドの足場)を置き終えた直後。控えた範囲のうち変わったブロックを載せて出し、
     * 取り消されたら全部、プラグインが並びから外したブロックはそれだけを前の状態に戻す(1.16.2 以上と同じ)。
     * Paper は置く前に出し、取り消されたら置かない。
     *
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

        // このバージョンの Paper-API の PortalCreateEvent には個体を受けるコンストラクタが無い
        final org.bukkit.event.world.PortalCreateEvent event = new org.bukkit.event.world.PortalCreateEvent(
                changed, ((ServerLevel) level).getWorld(), reason);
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

// BlockEvents.portalCreatedByEntity @..1.16.1
    /** エンドの足場。ポータルを通った個体({@link #portalEntity})を載せる。 */
    public static boolean portalCreatedByEntity(final net.minecraft.world.level.LevelAccessor level,
                                                final java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> before,
                                                final org.bukkit.event.world.PortalCreateEvent.CreateReason reason) {
        return portalCreated(level, before, reason, portalEntity);
    }
}
