// EntitySchedulers.java @1.20.1..
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Entity.getScheduler() に入れた処理を回し、実体が消えたら retire する。
 *
 * <p>Paper はすべての実体に CraftEntity を作らせる。Shifu は既にあるものだけを扱う。プラグインが触っていない実体には
 * 入れた処理も無く、CraftEntity を作れない MOD の実体もあるため。
 */
public final class EntitySchedulers {
    private EntitySchedulers() {
    }

    /** MinecraftServer.tickChildren から。処理の中で実体が増減するので、先に写す。 */
    public static void tick(final MinecraftServer server) {
        final List<Entity> entities = new ArrayList<>();

        for (final ServerLevel level : server.getAllLevels()) {
            for (final Entity entity : level.getAllEntities()) {
                if (entity.getBukkitEntityRaw() != null) {
                    entities.add(entity);
                }
            }
        }

        for (final Entity entity : entities) {
            if (!entity.isRemoved() && !entity.getBukkitEntityRaw().taskScheduler.isRetired()) {
                entity.getBukkitEntityRaw().taskScheduler.executeTick();
            }
        }
    }

    /** Entity.setRemoved の終わりから。次元を移るときは CraftEntity が移った先の実体に引き継がれる。 */
    public static void removed(final Entity entity, final Entity.RemovalReason reason) {
        // プレイヤーは復活でも世界から外れる。退出のときに PlayerList.remove から retire する
        if (!(entity instanceof ServerPlayer) && reason != Entity.RemovalReason.CHANGED_DIMENSION) {
            retire(entity);
        }
    }

    public static void retire(final Entity entity) {
        if (entity.getBukkitEntityRaw() != null && !entity.getBukkitEntityRaw().taskScheduler.isRetired()) {
            entity.getBukkitEntityRaw().taskScheduler.retire();
        }
    }
}
