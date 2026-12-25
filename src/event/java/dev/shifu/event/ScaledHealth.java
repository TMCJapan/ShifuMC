// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.List;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;

/**
 * 体力の拡大表示(Player.setHealthScale)。
 *
 * <p>Paper は体力の値を CraftPlayer のフィールドに持ち、entityData には拡大した値を入れる。Shifu は entityData を vanilla の
 * まま(拡大しない値)にして、クライアントへ送る値だけを拡大する。拡大表示を使っていないプレイヤーでは何もしない。
 */
public final class ScaledHealth {
    private ScaledHealth() {
    }

    // ScaledHealth.pack @..1.19.2
    /** SynchedEntityData が送るために写した値の並びのうち、プレイヤーの体力を拡大した値に置き換える。 */
    @SuppressWarnings("unchecked")
    public static void pack(final Object entity, final List<SynchedEntityData.DataItem<?>> items) {
        if (items == null || !(entity instanceof ServerPlayer)) {
            return;
        }

        final CraftPlayer player = ((ServerPlayer) entity).getBukkitEntity();

        if (!player.isHealthScaled()) {
            return;
        }

        for (final SynchedEntityData.DataItem<?> item : items) {
            if (item.getAccessor() == LivingEntity.DATA_HEALTH_ID) {
                ((SynchedEntityData.DataItem<Float>) item).setValue(player.getScaledHealth());
            }
        }
    }

    // ScaledHealth.pack @1.19.3..
    /** SynchedEntityData が送るために写した値の並びのうち、プレイヤーの体力を拡大した値に置き換える。 */
    public static void pack(final Object entity, final List<SynchedEntityData.DataValue<?>> values) {
        if (values == null || !(entity instanceof ServerPlayer)) {
            return;
        }

        final CraftPlayer player = ((ServerPlayer) entity).getBukkitEntity();

        if (!player.isHealthScaled()) {
            return;
        }

        final SynchedEntityData.DataValue<Float> scaled =
                SynchedEntityData.DataValue.create(LivingEntity.DATA_HEALTH_ID, player.getScaledHealth());

        values.replaceAll(value -> value.id() == scaled.id() ? scaled : value);
    }

    /**
     * 拡大した最大体力と体力を送り直す。リスポーンと世界の移動のあと。
     * vanilla が送る値は拡大していないか、最大体力が変わっていなければ送られない。
     */
    public static void resend(final ServerPlayer player) {
        if (player.getBukkitEntity().isHealthScaled()) {
            player.getBukkitEntity().updateScaledHealth();
        }
    }
}
