// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

// @1.21.5..
import java.util.EnumMap;
// @..1.21.4
import java.util.ArrayList;
// @end
import java.util.Iterator;
import java.util.List;
// @1.21.5..
import java.util.Map;
// @end
import net.minecraft.core.NonNullList;
// @1.21.5..
import net.minecraft.world.entity.EquipmentSlot;
// @end
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
// @1.21.3..
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
// @end
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.bukkit.craftbukkit.inventory.CraftItemStack;

// dev.shifu.event.DeathInventory @..1.21.1
/**
 * 死ぬ前の持ち物の控え。
 *
 * <p>vanilla は {@code dropAllDeathLoot} の中で持ち物を落として空にする。
 * Shifu はその順序を変えないので、{@code PlayerDeathEvent} が発火する時点で
 * 持ち物は既に空になっている。{@code setKeepInventory} や {@code getItemsToKeep} を
 * 効かせるために、落とす前の中身をここに写しておき、イベントのあとで戻す。
 *
 * <p>1.20.6 の {@code Inventory} は持ち物・防具・利き手でない側の 3 つの区画を
 * {@code compartments} で並べている(1.21.11 の {@code equipment} は無い)。
 * 区画ごとにそのまま写す。
 *
 * <p>参照した位置(Paper 26.2):
 * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:405,520}
 * ({@code shouldKeepDeathEventItem} と、持ち物を空にする手順)
 */
// dev.shifu.event.DeathInventory @1.21.3..1.21.4
/**
 * 死ぬ前の持ち物の控え。
 *
 * <p>vanilla は {@code dropAllDeathLoot} の中で持ち物を落として空にする。
 * Shifu はその順序を変えないので、{@code PlayerDeathEvent} が発火する時点で
 * 持ち物は既に空になっている。{@code setKeepInventory} や {@code getItemsToKeep} を
 * 効かせるために、落とす前の中身をここに写しておき、イベントのあとで戻す。
 *
 * <p>1.21.4 の {@code Inventory} は持ち物・防具・利き手でない側の 3 つの区画を
 * {@code compartments} で並べている(1.21.5 からの {@code equipment} は無い)。
 * 区画ごとにそのまま写す。
 *
 * <p>参照した位置(Paper 26.2):
 * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:405,520}
 * ({@code shouldKeepDeathEventItem} と、持ち物を空にする手順)
 */
// dev.shifu.event.DeathInventory @1.21.5..
/**
 * 死ぬ前の持ち物の控え。
 *
 * <p>vanilla は {@code dropAllDeathLoot} の中で持ち物を落として空にする。
 * Shifu はその順序を変えないので、{@code PlayerDeathEvent} が発火する時点で
 * 持ち物は既に空になっている。{@code setKeepInventory} や {@code getItemsToKeep} を
 * 効かせるために、落とす前の中身をここに写しておき、イベントのあとで戻す。
 *
 * <p>参照した位置(Paper 26.2):
 * {@code paper-server patches/sources/net/minecraft/server/level/ServerPlayer.java.patch:405,520}
 * ({@code shouldKeepDeathEventItem} と、持ち物を空にする手順)
 */
final class DeathInventory {
// DeathInventory.items @1.21.5..
    private final NonNullList<ItemStack> items;
// DeathInventory.equipment @1.21.5..
    private final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);

// DeathInventory.DeathInventory @1.21.5..
    DeathInventory(final Inventory inventory) {
        final NonNullList<ItemStack> source = inventory.getNonEquipmentItems();
        this.items = NonNullList.withSize(source.size(), ItemStack.EMPTY);

        for (int i = 0; i < source.size(); i++) {
            this.items.set(i, source.get(i).copy());
        }

        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            final ItemStack stack = inventory.equipment.get(slot);

            if (!stack.isEmpty()) {
                this.equipment.put(slot, stack.copy());
            }
        }
    }

// DeathInventory.restore @1.21.5..
    /** 控えた中身を丸ごと戻す。 */
    void restore(final Inventory inventory) {
        for (int i = 0; i < this.items.size(); i++) {
            inventory.getNonEquipmentItems().set(i, this.items.get(i).copy());
        }

        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            inventory.equipment.set(slot, this.equipment.getOrDefault(slot, ItemStack.EMPTY).copy());
        }
    }

// DeathInventory.restoreKept @1.21.5..
    /** 残す指定に合う物だけ戻す。合った物は指定から外す。 */
    void restoreKept(final Inventory inventory, final List<org.bukkit.inventory.ItemStack> toKeep) {
        if (toKeep.isEmpty()) {
            return;
        }

        for (int i = 0; i < this.items.size(); i++) {
            if (shouldKeep(toKeep, this.items.get(i))) {
                inventory.getNonEquipmentItems().set(i, this.items.get(i).copy());
            }
        }

        for (Map.Entry<EquipmentSlot, ItemStack> entry : this.equipment.entrySet()) {
            if (shouldKeep(toKeep, entry.getValue())) {
                inventory.equipment.set(entry.getKey(), entry.getValue().copy());
            }
        }
    }

// DeathInventory.clear @1.21.5..
    /** 残す指定に合う物を除いて空にする。vanilla が残した(keepInventory の)持ち物に使う。 */
    void clear(final Inventory inventory, final List<org.bukkit.inventory.ItemStack> toKeep) {
        final NonNullList<ItemStack> live = inventory.getNonEquipmentItems();

        for (int i = 0; i < live.size(); i++) {
            if (!shouldKeep(toKeep, live.get(i))) {
                live.set(i, ItemStack.EMPTY);
            }
        }

        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            if (!shouldKeep(toKeep, inventory.equipment.get(slot))) {
                inventory.equipment.set(slot, ItemStack.EMPTY);
            }
        }
    }

// DeathInventory.shouldKeep @26.3..
    /** Paper の {@code shouldKeepDeathEventItem} と同じ判定。 */
    private static boolean shouldKeep(final List<org.bukkit.inventory.ItemStack> toKeep, final ItemStack item) {
        if (toKeep.isEmpty() || item.isEmpty()
                || EnchantmentHelper.has(item, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
            return false;
        }

        final org.bukkit.inventory.ItemStack bukkit = CraftItemStack.asBukkitMirror(item);
        final Iterator<org.bukkit.inventory.ItemStack> iterator = toKeep.iterator();

        while (iterator.hasNext()) {
            if (bukkit.equals(iterator.next())) {
                iterator.remove();

                return true;
            }
        }

        return false;
    }
// DeathInventory.compartments @..1.21.4
    private final List<NonNullList<ItemStack>> compartments = new ArrayList<>();

// DeathInventory.DeathInventory @..1.21.4
    DeathInventory(final Inventory inventory) {
        for (NonNullList<ItemStack> source : inventory.compartments) {
            final NonNullList<ItemStack> saved = NonNullList.withSize(source.size(), ItemStack.EMPTY);

            for (int i = 0; i < source.size(); i++) {
                saved.set(i, source.get(i).copy());
            }

            this.compartments.add(saved);
        }
    }

// DeathInventory.restore @..1.21.4
    /** 控えた中身を丸ごと戻す。 */
    void restore(final Inventory inventory) {
        for (int c = 0; c < this.compartments.size(); c++) {
            final NonNullList<ItemStack> saved = this.compartments.get(c);
            final NonNullList<ItemStack> live = inventory.compartments.get(c);

            for (int i = 0; i < saved.size(); i++) {
                live.set(i, saved.get(i).copy());
            }
        }
    }

// DeathInventory.restoreKept @..1.21.4
    /** 残す指定に合う物だけ戻す。合った物は指定から外す。 */
    void restoreKept(final Inventory inventory, final List<org.bukkit.inventory.ItemStack> toKeep) {
        if (toKeep.isEmpty()) {
            return;
        }

        for (int c = 0; c < this.compartments.size(); c++) {
            final NonNullList<ItemStack> saved = this.compartments.get(c);
            final NonNullList<ItemStack> live = inventory.compartments.get(c);

            for (int i = 0; i < saved.size(); i++) {
                if (shouldKeep(toKeep, saved.get(i))) {
                    live.set(i, saved.get(i).copy());
                }
            }
        }
    }

// DeathInventory.clear @..1.21.4
    /** 残す指定に合う物を除いて空にする。vanilla が残した(keepInventory の)持ち物に使う。 */
    void clear(final Inventory inventory, final List<org.bukkit.inventory.ItemStack> toKeep) {
        for (NonNullList<ItemStack> live : inventory.compartments) {
            for (int i = 0; i < live.size(); i++) {
                if (!shouldKeep(toKeep, live.get(i))) {
                    live.set(i, ItemStack.EMPTY);
                }
            }
        }
    }

// DeathInventory.shouldKeep @1.21.3..26.2
    /** Paper の {@code shouldKeepDeathEventItem} と同じ判定。 */
    private static boolean shouldKeep(final List<org.bukkit.inventory.ItemStack> toKeep, final ItemStack item) {
        if (toKeep.isEmpty() || item.isEmpty()
                || EnchantmentHelper.has(item, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
            return false;
        }

        final org.bukkit.inventory.ItemStack bukkit = CraftItemStack.asCraftMirror(item);
        final Iterator<org.bukkit.inventory.ItemStack> iterator = toKeep.iterator();

        while (iterator.hasNext()) {
            if (bukkit.equals(iterator.next())) {
                iterator.remove();

                return true;
            }
        }

        return false;
    }

// DeathInventory.shouldKeep @1.21..1.21.1
    /**
     * Paper の {@code shouldKeepDeathEventItem} と同じ判定。
     *
     * <p>1.21 から消滅の呪いは効果の成分({@code EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP})で見る。
     */
    private static boolean shouldKeep(final List<org.bukkit.inventory.ItemStack> toKeep, final ItemStack item) {
        if (toKeep.isEmpty() || item.isEmpty() || EnchantmentHelper.has(item, net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
            return false;
        }

        final org.bukkit.inventory.ItemStack bukkit = CraftItemStack.asCraftMirror(item);
        final Iterator<org.bukkit.inventory.ItemStack> iterator = toKeep.iterator();

        while (iterator.hasNext()) {
            if (bukkit.equals(iterator.next())) {
                iterator.remove();

                return true;
            }
        }

        return false;
    }

// DeathInventory.shouldKeep @..1.20.6
    /**
     * Paper の {@code shouldKeepDeathEventItem} と同じ判定。
     *
     * <p>1.21.11 は {@code EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP} で見るが、
     * 1.20.6 に効果の成分は無い。同じことを消滅の呪いで見る。
     */
    private static boolean shouldKeep(final List<org.bukkit.inventory.ItemStack> toKeep, final ItemStack item) {
        if (toKeep.isEmpty() || item.isEmpty() || EnchantmentHelper.hasVanishingCurse(item)) {
            return false;
        }

        final org.bukkit.inventory.ItemStack bukkit = CraftItemStack.asCraftMirror(item);
        final Iterator<org.bukkit.inventory.ItemStack> iterator = toKeep.iterator();

        while (iterator.hasNext()) {
            if (bukkit.equals(iterator.next())) {
                iterator.remove();

                return true;
            }
        }

        return false;
    }
}
