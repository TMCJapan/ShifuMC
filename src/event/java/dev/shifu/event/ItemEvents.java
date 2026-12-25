// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

// @1.16.5..
import io.papermc.paper.adventure.PaperAdventure;
// @end
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
// @1.19..
import net.minecraft.core.Holder;
// @end
import net.minecraft.core.IdMap;
// @1.19.3..
import net.minecraft.core.registries.Registries;
// @end
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
// @1.21.3..
import net.minecraft.world.entity.Leashable;
// @end
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
// @1.21.5..
import net.minecraft.world.entity.animal.sheep.Sheep;
// @..1.21.4
import net.minecraft.world.entity.animal.Sheep;
// @end
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
// @1.16.1..
import net.minecraft.world.entity.projectile.FishingHook;
// @..1.15.2
import net.minecraft.world.entity.fishing.FishingHook;
// @end
import net.minecraft.world.entity.projectile.Projectile;
// @1.21.11..
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
// @..1.21.10
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
// @end
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.Slot;
// @1.16.1..
import net.minecraft.world.inventory.SmithingMenu;
// @end
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
// @1.20.2..
import net.minecraft.world.item.crafting.RecipeHolder;
// @1.21.3..
import net.minecraft.world.item.crafting.SelectableRecipe;
// @..1.19.4
import net.minecraft.world.inventory.RecipeHolder;
// @end
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
// @1.19.2..
import org.bukkit.craftbukkit.CraftEquipmentSlot;
// @end
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.enchantments.CraftEnchantment;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftInventoryLectern;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
// @..1.19.4,1.20.2..
import org.bukkit.craftbukkit.potion.CraftPotionEffectType;
// @end
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.event.Event;
import org.bukkit.inventory.InventoryView;

/**
 * アイテムとメニュー({@code net.minecraft.world.item} / {@code world.inventory})のイベント。
 * 条件と返り値の向きは {@link ShifuEvents} と同じ。登録が無ければ何も作らず、vanilla を続けてよいと返す。
 *
 * <p>Paper が vanilla のメソッドを作り変えているものは、vanilla の行を残したまま
 * {@code if (listening) { Paper と同じ手順 } else { vanilla の行 }} の形で囲む
 * (投擲物・花火・釣り竿・弓)。登録が無いときに実行されるバイトコードは vanilla と同一。
 * 登録があるときも、通る経路の順番は vanilla に合わせてある。
 */
public final class ItemEvents {
    /** 取り消しを表す番号。ページ・レシピの番号として使われない値。 */
    public static final int CANCELLED = Integer.MIN_VALUE;

// ItemEvents.menuChoice @1.21.3..
    /**
     * 書見台のページ・石切台のレシピで、発火層が決めた番号({@link #lecternPage} / {@link #stonecutterRecipe} が
     * false を返したときだけ意味を持つ)。呼ぶ側の局所変数に受けると、公式の {@code clickMenuButton} にもある
     * int の局所変数が増え、MixinExtras の {@code @Local int} が当たらない。
     */
    private static int menuChoice;

// ItemEvents.menuChoice @1.21.3..
    public static int menuChoice() {
        return menuChoice;
    }

    private ItemEvents() {
    }

// ItemEvents.itemDamage @1.17.1..1.21.1
    /**
     * PlayerItemDamageEvent。耐久の減りが決まったあと、書き込む前。
     *
     * @return 減らす量。取り消されたら 0(vanilla は 0 なら何もしない)。登録が無ければ damage
     */
    public static int itemDamage(final ItemStack stack, final net.minecraft.server.level.ServerPlayer player,
                                 final int damage) {
        if (player == null) {
            return itemDamageByEntity(stack, damage);
        }

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemDamageEvent.getHandlerList())) {
            return damage;
        }

        final org.bukkit.event.player.PlayerItemDamageEvent event = new org.bukkit.event.player.PlayerItemDamageEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack), damage);

        return event.callEvent() ? event.getDamage() : 0;
    }

// ItemEvents.itemDamage @..1.17
    /**
     * PlayerItemDamageEvent。耐久の減りが決まったあと、書き込む前。
     *
     * @return 減らす量。取り消されたら 0(vanilla は 0 なら何もしない)。登録が無ければ damage
     */
    public static int itemDamage(final ItemStack stack, final net.minecraft.server.level.ServerPlayer player,
                                 final int damage) {
        if (player == null) {
            // 1.17.1 では持ち主が mob のとき EntityDamageItemEvent を出していた。API に無い
            return damage;
        }

        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemDamageEvent.getHandlerList())) {
            return damage;
        }

        final org.bukkit.event.player.PlayerItemDamageEvent event = new org.bukkit.event.player.PlayerItemDamageEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack), damage);

        return event.callEvent() ? event.getDamage() : 0;
    }

// ItemEvents.damagedStack @1.17.1..1.21.1
    /**
     * EntityDamageItemEvent。持ち主がプレイヤーでないときの
     * {@link #itemDamage}。
     *
     * <p>vanilla の {@code hurtAndBreak} は 3 つめが {@code ServerPlayer} なので、
     * mob はそこまで届かない。Paper は署名を {@code LivingEntity} に広げている。
     * Shifu は呼ぶ手前で控えて、同じ {@code ItemStack} のときだけ使う。
     *
     */
    private static ItemStack damagedStack;
// ItemEvents.damagedBy @1.17.1..1.21.1
    private static net.minecraft.world.entity.LivingEntity damagedBy;

// ItemEvents.armItemDamage @1.17.1..1.21.1
    /** 誰の道具かを控える。{@code hurtAndBreak(int, LivingEntity, EquipmentSlot)} の直前。 */
    public static void armItemDamage(final ItemStack stack, final net.minecraft.world.entity.LivingEntity entity) {
        if (entity instanceof net.minecraft.world.entity.player.Player
                || !ShifuEvents.listening(io.papermc.paper.event.entity.EntityDamageItemEvent.getHandlerList())) {
            damagedStack = null;
            damagedBy = null;

            return;
        }

        damagedStack = stack;
        damagedBy = entity;
    }

// ItemEvents.itemDamageByEntity @1.17.1..1.21.1
    private static int itemDamageByEntity(final ItemStack stack, final int damage) {
        final ItemStack armed = damagedStack;
        final net.minecraft.world.entity.LivingEntity entity = damagedBy;
        damagedStack = null;
        damagedBy = null;

        if (armed != stack || entity == null) {
            return damage;
        }

        final io.papermc.paper.event.entity.EntityDamageItemEvent event =
                new io.papermc.paper.event.entity.EntityDamageItemEvent(entity.getBukkitLivingEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack), damage);

        return event.callEvent() ? event.getDamage() : 0;
    }

    // ------------------------------------------------------------ InventoryDragEvent

// ItemEvents.dragBefore @1.21.3
    /**
     * ドラッグの控え。スロット → [置く前の参照, その写し]。登録が無ければ null。
     * 参照を控えるのは、vanilla が置いたスロットを「参照が変わった」ことで見分けるため
     * ({@code Slot.setByPlayer} は新しい {@code ItemStack} を置く)。
     *
     * <p>手持ちの写しも同じときに取って {@link #dragCarried} に置く。呼ぶ側で
     * {@code before == null ? null : getCarried().copy()} と分けると、登録が無くても比べが走る。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/AbstractContainerMenu.java.patch(InventoryDragEvent)
     */
    public static Map<Slot, ItemStack[]> dragBefore(final AbstractContainerMenu menu, final Set<Slot> slots) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryDragEvent.getHandlerList())) {
            return null;
        }

        final Map<Slot, ItemStack[]> before = new LinkedHashMap<>();

        for (final Slot slot : slots) {
            before.put(slot, new ItemStack[] {slot.getItem(), slot.getItem().copy()});
        }

        dragCarried = menu.getCarried().copy();

        return before;
    }

// ItemEvents.dragBefore @1.21.4..
    /**
     * ドラッグの控え。スロット → [置く前の参照, その写し]。登録が無ければ null。
     * 参照を控えるのは、vanilla が置いたスロットを「参照が変わった」ことで見分けるため
     * ({@code Slot.setByPlayer} は新しい {@code ItemStack} を置く)。
     *
     * <p>手持ちの写しも同じときに取って {@link #dragCarried} に置く。呼ぶ側で
     * {@code before == null ? null : getCarried().copy()} と分けると、登録が無くても比べが走る。
     *
     */
    public static Map<Slot, ItemStack[]> dragBefore(final AbstractContainerMenu menu, final Set<Slot> slots) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryDragEvent.getHandlerList())) {
            return null;
        }

        final Map<Slot, ItemStack[]> before = new LinkedHashMap<>();

        for (final Slot slot : slots) {
            before.put(slot, new ItemStack[] {slot.getItem(), slot.getItem().copy()});
        }

        dragCarried = menu.getCarried().copy();

        return before;
    }

// ItemEvents.dragSlots @..1.21.1
    /**
     * ドラッグの控え。スロット → [置く前の参照, その写し]。登録が無ければ null。
     * 参照を控えるのは、vanilla が置いたスロットを「参照が変わった」ことで見分けるため
     * ({@code Slot.setByPlayer} は新しい {@code ItemStack} を置く)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/AbstractContainerMenu.java.patch(InventoryDragEvent)
     */
    private static Map<Slot, ItemStack[]> dragSlots;
// ItemEvents.dragCarried @..1.21.1
    private static ItemStack dragCarried;

// ItemEvents.dragCarried @1.21.3..
    /** {@link #dragBefore} が取った手持ちの写し。{@link #drag} が読んで消す。 */
    private static ItemStack dragCarried;

// ItemEvents.drag @26.3..
    /**
     * InventoryDragEvent。vanilla がスロットと手持ちを置いたあと。取り消されたら控えに戻す。
     * 通ったときはカーソルをイベントの値にする(Paper と同じ。プラグインが触っていなければ同じ中身)。
     */
    public static void drag(final AbstractContainerMenu menu, final Map<Slot, ItemStack[]> before,
                            final boolean greedy, final Player player) {
        if (before == null) {
            return;
        }

        final ItemStack oldCarried = dragCarried;
        dragCarried = null;

        final InventoryView view = view(menu, player);

        if (view == null) {
            return;
        }

        final Map<Integer, org.bukkit.inventory.ItemStack> items = new HashMap<>();

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                items.put(slot.index, CraftItemStack.asBukkitCopy(slot.getItem()));
            }
        }

        final org.bukkit.event.inventory.InventoryDragEvent event = new org.bukkit.event.inventory.InventoryDragEvent(
                view, CraftItemStack.asBukkitMirror(menu.getCarried()), CraftItemStack.asBukkitCopy(oldCarried), greedy, items);
        event.callEvent();

        if (event.getResult() != Event.Result.DENY) {
            menu.setCarried(CraftItemStack.asNMSCopy(event.getCursor()));
            return;
        }

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                slot.set(entry.getValue()[1]);
            }
        }

        menu.setCarried(oldCarried);
    }

// ItemEvents.drag @1.21.3..26.2
    /**
     * InventoryDragEvent。vanilla がスロットと手持ちを置いたあと。取り消されたら控えに戻す。
     * 通ったときはカーソルをイベントの値にする(Paper と同じ。プラグインが触っていなければ同じ中身)。
     */
    public static void drag(final AbstractContainerMenu menu, final Map<Slot, ItemStack[]> before,
                            final boolean greedy, final Player player) {
        if (before == null) {
            return;
        }

        final ItemStack oldCarried = dragCarried;
        dragCarried = null;

        final InventoryView view = view(menu, player);

        if (view == null) {
            return;
        }

        final Map<Integer, org.bukkit.inventory.ItemStack> items = new HashMap<>();

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                items.put(slot.index, CraftItemStack.asBukkitCopy(slot.getItem()));
            }
        }

        final org.bukkit.event.inventory.InventoryDragEvent event = new org.bukkit.event.inventory.InventoryDragEvent(
                view, CraftItemStack.asCraftMirror(menu.getCarried()), CraftItemStack.asBukkitCopy(oldCarried), greedy, items);
        event.callEvent();

        if (event.getResult() != Event.Result.DENY) {
            menu.setCarried(CraftItemStack.asNMSCopy(event.getCursor()));
            return;
        }

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                slot.set(entry.getValue()[1]);
            }
        }

        menu.setCarried(oldCarried);
    }

// ItemEvents.dragBefore @1.17..1.21.1
    public static void dragBefore(final Set<Slot> slots, final AbstractContainerMenu menu) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryDragEvent.getHandlerList())) {
            dragSlots = null;
            dragCarried = null;

            return;
        }

        final Map<Slot, ItemStack[]> before = new LinkedHashMap<>();

        for (final Slot slot : slots) {
            before.put(slot, new ItemStack[] {slot.getItem(), slot.getItem().copy()});
        }

        dragSlots = before;
        dragCarried = menu.getCarried().copy();
    }

// ItemEvents.dragBefore @..1.16.5
    public static void dragBefore(final Set<Slot> slots, final AbstractContainerMenu menu, final Player player) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryDragEvent.getHandlerList())) {
            dragSlots = null;
            dragCarried = null;

            return;
        }

        final Map<Slot, ItemStack[]> before = new LinkedHashMap<>();

        for (final Slot slot : slots) {
            before.put(slot, new ItemStack[] {slot.getItem(), slot.getItem().copy()});
        }

        dragSlots = before;
        dragCarried = player.inventory.getCarried().copy();
    }

// ItemEvents.drag @1.17..1.21.1
    /**
     * InventoryDragEvent。vanilla がスロットと手持ちを置いたあと。取り消されたら控えに戻す。
     * 通ったときはカーソルをイベントの値にする(Paper と同じ。プラグインが触っていなければ同じ中身)。
     */
    public static void drag(final AbstractContainerMenu menu, final boolean greedy, final Player player) {
        final Map<Slot, ItemStack[]> before = dragSlots;
        final ItemStack oldCarried = dragCarried;
        dragSlots = null;
        dragCarried = null;

        if (before == null) {
            return;
        }

        final org.bukkit.inventory.InventoryView view = view(menu, player);

        if (view == null) {
            return;
        }

        final Map<Integer, org.bukkit.inventory.ItemStack> items = new HashMap<>();

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                items.put(slot.index, org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(slot.getItem()));
            }
        }

        final org.bukkit.event.inventory.InventoryDragEvent event = new org.bukkit.event.inventory.InventoryDragEvent(
                view,
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(menu.getCarried()),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(oldCarried),
                greedy, items);
        event.callEvent();

        if (event.getResult() != org.bukkit.event.Event.Result.DENY) {
            menu.setCarried(org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getCursor()));

            return;
        }

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                slot.set(entry.getValue()[1]);
            }
        }

        menu.setCarried(oldCarried);
    }

// ItemEvents.drag @..1.16.5
    /**
     * InventoryDragEvent。vanilla がスロットと手持ちを置いたあと。取り消されたら控えに戻す。
     * 通ったときはカーソルをイベントの値にする(Paper と同じ。プラグインが触っていなければ同じ中身)。
     */
    public static void drag(final AbstractContainerMenu menu, final boolean greedy, final Player player) {
        final Map<Slot, ItemStack[]> before = dragSlots;
        final ItemStack oldCarried = dragCarried;
        dragSlots = null;
        dragCarried = null;

        if (before == null) {
            return;
        }

        final org.bukkit.inventory.InventoryView view = view(menu, player);

        if (view == null) {
            return;
        }

        final Map<Integer, org.bukkit.inventory.ItemStack> items = new HashMap<>();

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                items.put(slot.index, org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(slot.getItem()));
            }
        }

        final org.bukkit.event.inventory.InventoryDragEvent event = new org.bukkit.event.inventory.InventoryDragEvent(
                view,
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(player.inventory.getCarried()),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(oldCarried),
                greedy, items);
        event.callEvent();

        if (event.getResult() != org.bukkit.event.Event.Result.DENY) {
            player.inventory.setCarried(org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getCursor()));

            return;
        }

        for (final Map.Entry<Slot, ItemStack[]> entry : before.entrySet()) {
            final Slot slot = entry.getKey();

            if (slot.getItem() != entry.getValue()[0]) {
                slot.set(entry.getValue()[1]);
            }
        }

        player.inventory.setCarried(oldCarried);
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ MOD のメニューの InventoryView

    /**
     * 型ごとに、getBukkitView の本体を持っているか。
     *
     * <p>shim は AbstractContainerMenu に getBukkitView を抽象メソッドとして足し、vanilla の
     * メニューには Paper の本体を足している。AbstractContainerMenu を直に継いだ MOD のメニューは
     * 本体を持たないので、呼ぶと AbstractMethodError になる(InventoryClickEvent に登録があると
     * MOD の画面をクリックした瞬間に落ちていた)。
     */
    private static final ClassValue<Boolean> OWN_VIEW = new ClassValue<>() {
        @Override
        protected Boolean computeValue(final Class<?> type) {
            try {
                return !java.lang.reflect.Modifier.isAbstract(type.getMethod("getBukkitView").getModifiers());
            } catch (final NoSuchMethodException e) {
                return false;
            }
        }
    };

    /**
     * {@code menu.getBukkitView()} の代わり。本体を持たない MOD のメニューには、画面のマスを
     * そのまま読み書きする view を作って返す(上の段は CHEST として見える)。
     * プレイヤーは持ち物のマスか、その画面を開いている人から引く。どちらも無ければ null。
     *
     * <p>プレイヤーを渡さずに呼ぶのは prepareResult(ItemCombinerMenu と vanilla の結果の枠を持つ
     * メニュー)だけ。ItemCombinerMenu はコンストラクタで必ず持ち物のマスを足すので、null にはならない。
     * ほかの呼び手は、その呼び出しの対象のプレイヤーを {@link #view(AbstractContainerMenu, Player)} に渡す。
     *
     * <p>shim の抽象メソッドに既定の本体を付ける形にしないのは、closure が vanilla のメニューに
     * getBukkitView を足す手掛かりが「抽象メソッドを実装していない」というコンパイルエラー
     * (required-members.txt の {@code abstract getBukkitView})だから。
     * 本体を付けるとその要求が出なくなり、vanilla のメニューも汎用の view になる。
     */
    public static InventoryView view(final AbstractContainerMenu menu) {
        return view(menu, null);
    }

// ItemEvents.view @1.21.3..
    /**
     * {@link #view(AbstractContainerMenu)} の、開いているプレイヤーが分かっているときの形。
     * 開く途中の画面は、まだ誰の containerMenu にもなっていないので探せない。
     *
     * @param known 開いているプレイヤー。null なら持ち物のマスと、その画面を開いている人から探す
     */
    public static InventoryView view(final AbstractContainerMenu menu, final Player known) {
        if (OWN_VIEW.get(menu.getClass())) {
            return menu.getBukkitView();
        }

        final Player viewer = known != null ? known : MenuSlots.viewer(menu);

        if (viewer == null) {
            return null;
        }

        return new org.bukkit.craftbukkit.inventory.CraftInventoryView<>(viewer.getBukkitEntity(),
                new org.bukkit.craftbukkit.inventory.CraftInventory(new MenuSlots(menu)), menu);
    }

// ItemEvents.view @..1.21.1
    /**
     * {@link #view(AbstractContainerMenu)} の、開いているプレイヤーが分かっているときの形。
     * 開く途中の画面は、まだ誰の containerMenu にもなっていないので探せない。
     *
     * @param known 開いているプレイヤー。null なら持ち物のマスと、その画面を開いている人から探す
     */
    public static InventoryView view(final AbstractContainerMenu menu, final Player known) {
        if (OWN_VIEW.get(menu.getClass())) {
            return menu.getBukkitView();
        }

        final Player viewer = known != null ? known : MenuSlots.viewer(menu);

        if (viewer == null) {
            return null;
        }

        return new org.bukkit.craftbukkit.inventory.CraftInventoryView(viewer.getBukkitEntity(),
                new org.bukkit.craftbukkit.inventory.CraftInventory(new MenuSlots(menu)), menu);
    }

// ItemEvents.menuType @1.15.2..
    /**
     * {@code CraftHumanEntity.openInventory(InventoryView)} が画面を開く packet に入れる種類。
     * Paper は上の段の Bukkit の種類から引くが、汎用の view の上の段は CHEST なので、
     * MOD の画面では MOD のメニュー自身の種類を使う(大きさが 9 の倍数でなければ引けず null になる)。
     */
    public static net.minecraft.world.inventory.MenuType<?> menuType(final AbstractContainerMenu menu,
                                                                     final org.bukkit.inventory.Inventory top) {
        if (OWN_VIEW.get(menu.getClass())) {
            return org.bukkit.craftbukkit.inventory.CraftContainer.getNotchInventoryType(top);
        }

        return menu.getType();
    }

// ItemEvents.menuType @..1.15.1
    /**
     * {@code CraftHumanEntity.openInventory(InventoryView)} が画面を開く packet に入れる種類。
     * Paper は上の段の Bukkit の種類から引くが、汎用の view の上の段は CHEST なので、
     * MOD の画面では MOD のメニュー自身の種類を使う(大きさが 9 の倍数でなければ引けず null になる)。
     */
    public static net.minecraft.world.inventory.MenuType<?> menuType(final AbstractContainerMenu menu,
                                                                     final org.bukkit.event.inventory.InventoryType type) {
        if (OWN_VIEW.get(menu.getClass())) {
            return org.bukkit.craftbukkit.inventory.CraftContainer.getNotchInventoryType(type);
        }

        return menu.getType();
    }

// ItemEvents.transferTo @..1.21.1,1.21.4..
    /**
     * {@code from.transferTo(to, who)}(shim が足した Paper の本体)の代わり。本体は両方の view の
     * 上下の段に onClose / onOpen を渡すだけなので、同じことを {@link #view} の view で行う。
     *
     */
    public static void transferTo(final AbstractContainerMenu from, final AbstractContainerMenu to,
                                  final org.bukkit.craftbukkit.entity.CraftHumanEntity who) {
        if (OWN_VIEW.get(from.getClass()) && OWN_VIEW.get(to.getClass())) {
            from.transferTo(to, who);

            return;
        }

        final InventoryView source = view(from, who.getHandle());
        final InventoryView destination = view(to, who.getHandle());

        if (source != null) {
            ((org.bukkit.craftbukkit.inventory.CraftInventory) source.getTopInventory()).getInventory().onClose(who);
            ((org.bukkit.craftbukkit.inventory.CraftInventory) source.getBottomInventory()).getInventory().onClose(who);
        }

        if (destination != null) {
            ((org.bukkit.craftbukkit.inventory.CraftInventory) destination.getTopInventory()).getInventory().onOpen(who);
            ((org.bukkit.craftbukkit.inventory.CraftInventory) destination.getBottomInventory()).getInventory().onOpen(who);
        }
    }

// ItemEvents.transferTo @1.21.3
    /**
     * {@code from.transferTo(to, who)}(shim が足した Paper の本体)の代わり。本体は両方の view の
     * 上下の段に onClose / onOpen を渡すだけなので、同じことを {@link #view} の view で行う。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/AbstractContainerMenu.java.patch(transferTo)
     */
    public static void transferTo(final AbstractContainerMenu from, final AbstractContainerMenu to,
                                  final org.bukkit.craftbukkit.entity.CraftHumanEntity who) {
        if (OWN_VIEW.get(from.getClass()) && OWN_VIEW.get(to.getClass())) {
            from.transferTo(to, who);

            return;
        }

        final InventoryView source = view(from, who.getHandle());
        final InventoryView destination = view(to, who.getHandle());

        if (source != null) {
            ((org.bukkit.craftbukkit.inventory.CraftInventory) source.getTopInventory()).getInventory().onClose(who);
            ((org.bukkit.craftbukkit.inventory.CraftInventory) source.getBottomInventory()).getInventory().onClose(who);
        }

        if (destination != null) {
            ((org.bukkit.craftbukkit.inventory.CraftInventory) destination.getTopInventory()).getInventory().onOpen(who);
            ((org.bukkit.craftbukkit.inventory.CraftInventory) destination.getBottomInventory()).getInventory().onOpen(who);
        }
    }

    /**
     * 本体を持たない MOD のメニューの上の段。プレイヤーの持ち物より前にあるマスを、番号どおりに
     * 1 つずつ読み書きする。Bukkit の生の番号(上の段が先、持ち物が後)と揃えるため、
     * 数えるのは先頭から最初の持ち物のマスの手前まで。
     *
     * <p>MOD の Container を CraftInventory に直に渡さないのは、MOD が Container を直に実装していると
     * shim が Container に足した getViewers などの本体も無く、同じ AbstractMethodError になるから。
     */
    private static final class MenuSlots implements Container {
        /** onOpen / onClose で入った人。キーは弱参照で、閉じたメニューはそのまま消える。 */
        private static final Map<AbstractContainerMenu, List<org.bukkit.entity.HumanEntity>> MENU_VIEWERS =
                new java.util.WeakHashMap<>();

        private final AbstractContainerMenu menu;
        private final int size;

        MenuSlots(final AbstractContainerMenu menu) {
            int count = 0;

            while (count < menu.slots.size()
                    && !(menu.slots.get(count).container instanceof net.minecraft.world.entity.player.Inventory)) {
                count++;
            }

            this.menu = menu;
            this.size = count;
        }

        /** その画面を開いているプレイヤー。持ち物のマスから引き、無ければ開いている人を探す。 */
        static Player viewer(final AbstractContainerMenu menu) {
            for (final Slot slot : menu.slots) {
                if (slot.container instanceof net.minecraft.world.entity.player.Inventory inventory) {
                    return inventory.player;
                }
            }

            for (final ServerPlayer player : net.minecraft.server.MinecraftServer.getServer().getPlayerList().getPlayers()) {
                if (player.containerMenu == menu) {
                    return player;
                }
            }

            return null;
        }

        @Override
        public int getContainerSize() {
            return this.size;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < this.size; i++) {
                if (!this.menu.getSlot(i).getItem().isEmpty()) {
                    return false;
                }
            }

            return true;
        }

        @Override
        public ItemStack getItem(final int slot) {
            return this.menu.getSlot(slot).getItem();
        }

        @Override
        public ItemStack removeItem(final int slot, final int amount) {
            return this.menu.getSlot(slot).remove(amount);
        }

        @Override
        public ItemStack removeItemNoUpdate(final int slot) {
            final ItemStack stack = this.menu.getSlot(slot).getItem();
            this.menu.getSlot(slot).set(ItemStack.EMPTY);

            return stack;
        }

        @Override
        public void setItem(final int slot, final ItemStack stack) {
            this.menu.getSlot(slot).set(stack);
        }

        @Override
        public void setChanged() {
            for (int i = 0; i < this.size; i++) {
                this.menu.getSlot(i).setChanged();
            }
        }

        @Override
        public boolean stillValid(final Player player) {
            return this.menu.stillValid(player);
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < this.size; i++) {
                this.menu.getSlot(i).set(ItemStack.EMPTY);
            }
        }

        @Override
        public List<ItemStack> getContents() {
            final List<ItemStack> contents = new ArrayList<>(this.size);

            for (int i = 0; i < this.size; i++) {
                contents.add(this.menu.getSlot(i).getItem());
            }

            return contents;
        }

        // 開いている人は、transferTo が渡す onOpen / onClose(Paper の transaction と同じ)と、
        // その画面を containerMenu にしている人の和。view は呼ぶたびに作り直すので、控えはメニューに結ぶ。
        // containerMenu だけで数えると、InventoryOpenEvent の中(まだ containerMenu になっていない)で
        // 開く人が入らない。onOpen だけで数えると、InventoryOpenEvent の登録が無く transferTo を
        // 通らずに開いた人が入らない。
        @Override
        public void onOpen(final org.bukkit.craftbukkit.entity.CraftHumanEntity who) {
            synchronized (MENU_VIEWERS) {
                final List<org.bukkit.entity.HumanEntity> viewers =
                        MENU_VIEWERS.computeIfAbsent(this.menu, key -> new ArrayList<>());

                if (!viewers.contains(who)) {
                    viewers.add(who);
                }
            }
        }

        @Override
        public void onClose(final org.bukkit.craftbukkit.entity.CraftHumanEntity who) {
            synchronized (MENU_VIEWERS) {
                final List<org.bukkit.entity.HumanEntity> viewers = MENU_VIEWERS.get(this.menu);

                if (viewers != null) {
                    viewers.remove(who);
                }
            }
        }

        @Override
        public List<org.bukkit.entity.HumanEntity> getViewers() {
            final List<org.bukkit.entity.HumanEntity> viewers = new ArrayList<>();

            synchronized (MENU_VIEWERS) {
                viewers.addAll(MENU_VIEWERS.getOrDefault(this.menu, List.of()));
            }

            for (final ServerPlayer player : net.minecraft.server.MinecraftServer.getServer().getPlayerList().getPlayers()) {
                if (player.containerMenu == this.menu && !viewers.contains(player.getBukkitEntity())) {
                    viewers.add(player.getBukkitEntity());
                }
            }

            return viewers;
        }

        public org.bukkit.inventory.InventoryHolder getOwner() {
            return null;
        }

        @Override
        public void setMaxStackSize(final int size) {
        }

        @Override
        public org.bukkit.Location getLocation() {
            return null;
        }
    }

    // ------------------------------------------------------------ PrepareResultEvent 系

// ItemEvents.prepareResult @26.3..
    /**
     * PrepareAnvilEvent / PrepareGrindstoneEvent / PrepareSmithingEvent / PrepareResultEvent。
     * vanilla が結果スロットを埋めたあと(Paper の {@code callPrepareResultEvent} と同じ位置)。
     * イベントの結果を結果スロットに置き直し、Paper と同じく変更を送る。
     * どのイベントも {@code PrepareInventoryResultEvent} の HandlerList を共有している。
     *
     * <p>Paper が {@code createResult} の中で setItem を {@code callPrepareAnvilEvent} などに
     * 置き換えている箇所は、setItem と同じ働きしかしない(発火はここ)ので触らない。
     *
     */
    public static void prepareResult(final AbstractContainerMenu menu, final int resultSlot) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareInventoryResultEvent.getHandlerList())) {
            return;
        }

        final InventoryView view = view(menu);

        if (view == null) {
            return;
        }

        final org.bukkit.inventory.ItemStack original = view.getTopInventory().getItem(resultSlot);
        final CraftItemStack result = original != null ? (CraftItemStack) CraftItemStack.asBukkitMirror(CraftItemStack.asNMSCopy(original)) : null;
        final com.destroystokyo.paper.event.inventory.PrepareResultEvent event;

        if (menu instanceof AnvilMenu && view instanceof org.bukkit.inventory.view.AnvilView anvilView) {
            event = new org.bukkit.event.inventory.PrepareAnvilEvent(anvilView, result);
        } else if (menu instanceof GrindstoneMenu) {
            event = new org.bukkit.event.inventory.PrepareGrindstoneEvent(view, result);
        } else if (menu instanceof SmithingMenu) {
            event = new org.bukkit.event.inventory.PrepareSmithingEvent(view, result);
        } else {
            event = new com.destroystokyo.paper.event.inventory.PrepareResultEvent(view, result);
        }

        event.callEvent();
        event.getInventory().setItem(resultSlot, event.getResult());
        menu.broadcastChanges();
    }

// ItemEvents.prepareResult @1.21.3..26.2
    /**
     * PrepareAnvilEvent / PrepareGrindstoneEvent / PrepareSmithingEvent / PrepareResultEvent。
     * vanilla が結果スロットを埋めたあと(Paper の {@code callPrepareResultEvent} と同じ位置)。
     * イベントの結果を結果スロットに置き直し、Paper と同じく変更を送る。
     * どのイベントも {@code PrepareInventoryResultEvent} の HandlerList を共有している。
     *
     * <p>Paper が {@code createResult} の中で setItem を {@code callPrepareAnvilEvent} などに
     * 置き換えている箇所は、setItem と同じ働きしかしない(発火はここ)ので触らない。
     *
     */
    public static void prepareResult(final AbstractContainerMenu menu, final int resultSlot) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareInventoryResultEvent.getHandlerList())) {
            return;
        }

        final InventoryView view = view(menu);

        if (view == null) {
            return;
        }

        final org.bukkit.inventory.ItemStack original = view.getTopInventory().getItem(resultSlot);
        final CraftItemStack result = original != null ? CraftItemStack.asCraftCopy(original) : null;
        final com.destroystokyo.paper.event.inventory.PrepareResultEvent event;

        if (menu instanceof AnvilMenu && view instanceof org.bukkit.inventory.view.AnvilView anvilView) {
            event = new org.bukkit.event.inventory.PrepareAnvilEvent(anvilView, result);
        } else if (menu instanceof GrindstoneMenu) {
            event = new org.bukkit.event.inventory.PrepareGrindstoneEvent(view, result);
        } else if (menu instanceof SmithingMenu) {
            event = new org.bukkit.event.inventory.PrepareSmithingEvent(view, result);
        } else {
            event = new com.destroystokyo.paper.event.inventory.PrepareResultEvent(view, result);
        }

        event.callEvent();
        event.getInventory().setItem(resultSlot, event.getResult());
        menu.broadcastChanges();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 砥石の経験値

    public static boolean grindstoneExpListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BlockExpEvent.getHandlerList());
    }

// ItemEvents.grindstoneExp @1.17..1.21.3
    /**
     * BlockExpEvent(砥石)。vanilla の {@code ExperienceOrb.award} を飛ばし、イベントの量で出す。
     * 量の計算(乱数)は vanilla と同じ式を呼ぶ側が 1 回だけ評価する。常に false を返して
     * vanilla の行を飛ばす。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/GrindstoneMenu.java.patch(BlockExpEvent)
     */
    public static boolean grindstoneExp(final ServerLevel level, final BlockPos pos, final int amount) {
        final org.bukkit.event.block.BlockExpEvent event = new org.bukkit.event.block.BlockExpEvent(CraftBlock.at(level, pos), amount);
        event.callEvent();
        ExperienceOrb.award(level, Vec3.atCenterOf(pos), event.getExpToDrop());

        return false;
    }

// ItemEvents.grindstoneExp @1.21.4..
    /**
     * BlockExpEvent(砥石)。vanilla の {@code ExperienceOrb.award} を飛ばし、イベントの量で出す。
     * 量の計算(乱数)は vanilla と同じ式を呼ぶ側が 1 回だけ評価する。常に false を返して
     * vanilla の行を飛ばす。
     *
     */
    public static boolean grindstoneExp(final ServerLevel level, final BlockPos pos, final int amount) {
        final org.bukkit.event.block.BlockExpEvent event = new org.bukkit.event.block.BlockExpEvent(CraftBlock.at(level, pos), amount);
        event.callEvent();
        ExperienceOrb.award(level, Vec3.atCenterOf(pos), event.getExpToDrop());

        return false;
    }

// ItemEvents.grindstoneExp @1.16.1..1.16.5
    /**
     * BlockExpEvent(砥石)。vanilla の {@code ExperienceOrb.award} を飛ばし、イベントの量で出す。
     * 量の計算(乱数)は vanilla と同じ式を呼ぶ側が 1 回だけ評価する。常に false を返して
     * vanilla の行を飛ばす。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/GrindstoneMenu.java.patch(BlockExpEvent)
     */
    public static boolean grindstoneExp(final ServerLevel level, final BlockPos pos, final int amount) {
        final org.bukkit.event.block.BlockExpEvent event = new org.bukkit.event.block.BlockExpEvent(CraftBlock.at(level, pos), amount);
        event.callEvent();
        ShifuEvents.awardExperience(level, Vec3.atCenterOf(pos), event.getExpToDrop());

        return false;
    }

// ItemEvents.grindstoneExp @..1.15.2
    /**
     * BlockExpEvent(砥石)。vanilla の {@code ExperienceOrb.award} を飛ばし、イベントの量で出す。
     * 量の計算(乱数)は vanilla と同じ式を呼ぶ側が 1 回だけ評価する。常に false を返して
     * vanilla の行を飛ばす。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/GrindstoneMenu.java.patch(BlockExpEvent)
     */
    public static boolean grindstoneExp(final ServerLevel level, final BlockPos pos, final int amount) {
        final org.bukkit.event.block.BlockExpEvent event = new org.bukkit.event.block.BlockExpEvent(CraftBlock.at(level, pos), amount);
        event.callEvent();
        ShifuEvents.awardExperience(level, new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), event.getExpToDrop());

        return false;
    }

    // ------------------------------------------------------------ ビーコン

// ItemEvents.changeBeaconEffect @1.21.3
    /**
     * PlayerChangeBeaconEffectEvent。効果を書き込む前。取り消しと効果の差し替えは呼ぶ側が行う
     * (vanilla の局所変数 primaryEffect / secondaryEffect に代入する)。登録が無ければ null。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/BeaconMenu.java.patch
     */
    public static io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent changeBeaconEffect(
            final Player player, final ContainerLevelAccess access,
            final Holder<net.minecraft.world.effect.MobEffect> primary, final Holder<net.minecraft.world.effect.MobEffect> secondary) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.block.Block block = access.evaluate((level, pos) -> CraftBlock.at(level, pos)).orElse(null);
        final io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent event = new io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                primary == null ? null : CraftPotionEffectType.minecraftHolderToBukkit(primary),
                secondary == null ? null : CraftPotionEffectType.minecraftHolderToBukkit(secondary),
                block);
        event.callEvent();

        return event;
    }

// ItemEvents.changeBeaconEffect @1.21.4..
    /**
     * PlayerChangeBeaconEffectEvent。効果を書き込む前。取り消しと効果の差し替えは呼ぶ側が行う
     * (vanilla の局所変数 primaryEffect / secondaryEffect に代入する)。登録が無ければ null。
     *
     */
    public static io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent changeBeaconEffect(
            final Player player, final ContainerLevelAccess access,
            final Holder<net.minecraft.world.effect.MobEffect> primary, final Holder<net.minecraft.world.effect.MobEffect> secondary) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent.getHandlerList())) {
            return null;
        }

        final org.bukkit.block.Block block = access.evaluate((level, pos) -> CraftBlock.at(level, pos)).orElse(null);
        final io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent event = new io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                primary == null ? null : CraftPotionEffectType.minecraftHolderToBukkit(primary),
                secondary == null ? null : CraftPotionEffectType.minecraftHolderToBukkit(secondary),
                block);
        event.callEvent();

        return event;
    }


// ItemEvents.effect @1.20.5..1.21.1
    public static Holder<net.minecraft.world.effect.MobEffect> effect(final org.bukkit.potion.PotionEffectType type) {
        return type == null ? null : CraftPotionEffectType.bukkitToMinecraftHolder(type);
    }

// ItemEvents.effect @1.21.3..
    public static Holder<net.minecraft.world.effect.MobEffect> effect(final org.bukkit.potion.PotionEffectType type) {
        return type == null ? null : CraftPotionEffectType.bukkitToMinecraftHolder(type);
    }


// ItemEvents.effect @1.20.2..1.20.4
    public static net.minecraft.world.effect.MobEffect effect(final org.bukkit.potion.PotionEffectType type) {
        return type == null ? null : CraftPotionEffectType.bukkitToMinecraft(type);
    }


// ItemEvents.effect @..1.19.4
    public static net.minecraft.world.effect.MobEffect effect(final org.bukkit.potion.PotionEffectType type) {
        return type == null ? null : net.minecraft.world.effect.MobEffect.byId(type.getId());
    }


// ItemEvents.effect @1.20..1.20.1
    public static net.minecraft.world.effect.MobEffect effect(final org.bukkit.potion.PotionEffectType type) {
        // 1.20.1 は CraftBeacon と同じく番号で引く(CraftPotionEffectType.bukkitToMinecraft は 1.20.2 から)。
        return type == null ? null : net.minecraft.world.effect.MobEffect.byId(type.getId());
    }

    // ------------------------------------------------------------ エンチャント台

// ItemEvents.enchantItem @26.3..
    /**
     * EnchantItemEvent。経験値を払う前(Paper と同じ位置)。
     *
     * @return 付けるエンチャントの並び。取り消し(経験値不足、空、手掛かり無し)なら null。
     *         登録が無ければ渡された並びそのもの
     */
    public static List<EnchantmentInstance> enchantItem(final AbstractContainerMenu menu, final Level level, final BlockPos pos,
                                                        final Player player, final ItemStack item,
                                                        final List<EnchantmentInstance> enchantments, final int buttonId,
                                                        final int[] costs, final int[] enchantClue, final int[] levelClue) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.EnchantItemEvent.getHandlerList())) {
            return enchantments;
        }

        final IdMap<Holder<Enchantment>> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
        final Map<org.bukkit.enchantments.Enchantment, Integer> enchants = new HashMap<>();

        for (final EnchantmentInstance instance : enchantments) {
            enchants.put(CraftEnchantment.minecraftHolderToBukkit(instance.enchantment()), instance.level());
        }

        final Holder<Enchantment> holder = registry.byId(enchantClue[buttonId]);

        if (holder == null) {
            return null;
        }

        final CraftItemStack craftItem = (org.bukkit.craftbukkit.inventory.CraftItemStack) CraftItemStack.asBukkitMirror(item);
        final org.bukkit.event.enchantment.EnchantItemEvent event = new org.bukkit.event.enchantment.EnchantItemEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), menu.getBukkitView(), CraftBlock.at(level, pos),
                craftItem, costs[buttonId], enchants,
                CraftEnchantment.minecraftHolderToBukkit(holder), levelClue[buttonId], buttonId);
        enchantReplacement = null;
        event.callEvent();
        final int itemLevel = event.getExpLevelCost();

        if (event.isCancelled() || (itemLevel > player.experienceLevel && !player.getAbilities().instabuild)
                || event.getEnchantsToAdd().isEmpty()) {
            return null;
        }


        final List<EnchantmentInstance> out = new ArrayList<>();

        for (final Map.Entry<org.bukkit.enchantments.Enchantment, Integer> entry : event.getEnchantsToAdd().entrySet()) {
            final Holder<Enchantment> enchantment = CraftEnchantment.bukkitToMinecraftHolder(entry.getKey());

            if (enchantment != null) {
                out.add(new EnchantmentInstance(enchantment, entry.getValue()));
            }
        }

        if (out.isEmpty()) {
            return null;
        }

        enchantReplacement = CraftItemStack.getOrCloneOnMutation(craftItem, event.getItem());

        return out;
    }

// ItemEvents.enchantItem @1.21.5..26.2
    /**
     * EnchantItemEvent。経験値を払う前(Paper と同じ位置)。
     *
     * @return 付けるエンチャントの並び。取り消し(経験値不足、空、手掛かり無し)なら null。
     *         登録が無ければ渡された並びそのもの
     */
    public static List<EnchantmentInstance> enchantItem(final AbstractContainerMenu menu, final Level level, final BlockPos pos,
                                                        final Player player, final ItemStack item,
                                                        final List<EnchantmentInstance> enchantments, final int buttonId,
                                                        final int[] costs, final int[] enchantClue, final int[] levelClue) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.EnchantItemEvent.getHandlerList())) {
            return enchantments;
        }

        final IdMap<Holder<Enchantment>> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
        final Map<org.bukkit.enchantments.Enchantment, Integer> enchants = new HashMap<>();

        for (final EnchantmentInstance instance : enchantments) {
            enchants.put(CraftEnchantment.minecraftHolderToBukkit(instance.enchantment()), instance.level());
        }

        final Holder<Enchantment> holder = registry.byId(enchantClue[buttonId]);

        if (holder == null) {
            return null;
        }

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(item);
        final org.bukkit.event.enchantment.EnchantItemEvent event = new org.bukkit.event.enchantment.EnchantItemEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), menu.getBukkitView(), CraftBlock.at(level, pos),
                craftItem, costs[buttonId], enchants,
                CraftEnchantment.minecraftHolderToBukkit(holder), levelClue[buttonId], buttonId);
        enchantReplacement = null;
        event.callEvent();
        final int itemLevel = event.getExpLevelCost();

        if (event.isCancelled() || (itemLevel > player.experienceLevel && !player.getAbilities().instabuild)
                || event.getEnchantsToAdd().isEmpty()) {
            return null;
        }


        final List<EnchantmentInstance> out = new ArrayList<>();

        for (final Map.Entry<org.bukkit.enchantments.Enchantment, Integer> entry : event.getEnchantsToAdd().entrySet()) {
            final Holder<Enchantment> enchantment = CraftEnchantment.bukkitToMinecraftHolder(entry.getKey());

            if (enchantment != null) {
                out.add(new EnchantmentInstance(enchantment, entry.getValue()));
            }
        }

        if (out.isEmpty()) {
            return null;
        }

        enchantReplacement = CraftItemStack.getOrCloneOnMutation(craftItem, event.getItem());

        return out;
    }

// ItemEvents.enchantItem @1.21.3..1.21.4
    /**
     * EnchantItemEvent。経験値を払う前(Paper と同じ位置)。
     *
     * @return 付けるエンチャントの並び。取り消し(経験値不足、空、手掛かり無し)なら null。
     *         登録が無ければ渡された並びそのもの
     */
    public static List<EnchantmentInstance> enchantItem(final AbstractContainerMenu menu, final Level level, final BlockPos pos,
                                                        final Player player, final ItemStack item,
                                                        final List<EnchantmentInstance> enchantments, final int buttonId,
                                                        final int[] costs, final int[] enchantClue, final int[] levelClue) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.EnchantItemEvent.getHandlerList())) {
            return enchantments;
        }

        final IdMap<Holder<Enchantment>> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
        final Map<org.bukkit.enchantments.Enchantment, Integer> enchants = new HashMap<>();

        for (final EnchantmentInstance instance : enchantments) {
            enchants.put(CraftEnchantment.minecraftHolderToBukkit(instance.enchantment), instance.level);
        }

        final Holder<Enchantment> holder = registry.byId(enchantClue[buttonId]);

        if (holder == null) {
            return null;
        }

        final CraftItemStack craftItem = CraftItemStack.asCraftMirror(item);
        final org.bukkit.event.enchantment.EnchantItemEvent event = new org.bukkit.event.enchantment.EnchantItemEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), menu.getBukkitView(), CraftBlock.at(level, pos),
                craftItem, costs[buttonId], enchants,
                CraftEnchantment.minecraftHolderToBukkit(holder), levelClue[buttonId], buttonId);
        enchantReplacement = null;
        event.callEvent();
        final int itemLevel = event.getExpLevelCost();

        if (event.isCancelled() || (itemLevel > player.experienceLevel && !player.getAbilities().instabuild)
                || event.getEnchantsToAdd().isEmpty()) {
            return null;
        }


        final List<EnchantmentInstance> out = new ArrayList<>();

        for (final Map.Entry<org.bukkit.enchantments.Enchantment, Integer> entry : event.getEnchantsToAdd().entrySet()) {
            final Holder<Enchantment> enchantment = CraftEnchantment.bukkitToMinecraftHolder(entry.getKey());

            if (enchantment != null) {
                out.add(new EnchantmentInstance(enchantment, entry.getValue()));
            }
        }

        if (out.isEmpty()) {
            return null;
        }

        enchantReplacement = CraftItemStack.getOrCloneOnMutation(craftItem, event.getItem());

        return out;
    }


// ItemEvents.enchantReplacement @..1.21.1
    private static ItemStack enchantReplacement;

// ItemEvents.enchantReplacement @1.21.3..
    private static ItemStack enchantReplacement;

// ItemEvents.enchantedItem @..1.21.3
    /**
     * エンチャントする物の差し替え({@code EnchantItemEvent.setItem})。直前の
     * {@link #enchantItem} が置いたものを取り出して、元の物と違えば枠にも入れる。
     * 差し替えが無ければ渡された物をそのまま返す。
     *
     * <p>差し替えた物が本のときは効かない。vanilla の {@code transmuteCopy} は元の物から
     * 付与済みの本を作るので、そこで上書きされる。
     *
     * 読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/EnchantmentMenu.java.patch(EnchantItemEvent)
     */
    public static ItemStack enchantedItem(final Container slots, final ItemStack original, final ItemStack current) {
        final ItemStack replaced = enchantReplacement;
        enchantReplacement = null;

        if (replaced == null || replaced == current) {
            return current;
        }

        if (replaced != original) {
            slots.setItem(0, replaced);
        }

        return replaced;
    }

// ItemEvents.enchantedItem @1.21.4..
    /**
     * エンチャントする物の差し替え({@code EnchantItemEvent.setItem})。直前の
     * {@link #enchantItem} が置いたものを取り出して、元の物と違えば枠にも入れる。
     * 差し替えが無ければ渡された物をそのまま返す。
     *
     * <p>差し替えた物が本のときは効かない。vanilla の {@code transmuteCopy} は元の物から
     * 付与済みの本を作るので、そこで上書きされる。
     *
     */
    public static ItemStack enchantedItem(final Container slots, final ItemStack original, final ItemStack current) {
        final ItemStack replaced = enchantReplacement;
        enchantReplacement = null;

        if (replaced == null || replaced == current) {
            return current;
        }

        if (replaced != original) {
            slots.setItem(0, replaced);
        }

        return replaced;
    }

    // ------------------------------------------------------------ 書見台

// ItemEvents.lecternPage @1.21.3..26.3
    /**
     * PlayerLecternPageChangeEvent。ページを書き込む前。
     *
     * @return vanilla の書き込みへ進んでよいか(登録が無い、またはページが変わっていない)。false のときは
     *         {@link #menuChoice} が新しいページ、取り消されたら {@link #CANCELLED}
     */
    public static boolean lecternPage(final AbstractContainerMenu menu, final Player player,
                                  final io.papermc.paper.event.player.PlayerLecternPageChangeEvent.PageChangeDirection direction,
                                  final int current, final int next) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLecternPageChangeEvent.getHandlerList())) {
            return true;
        }

        final CraftInventoryLectern inventory = (CraftInventoryLectern) menu.getBukkitView().getTopInventory();
        final io.papermc.paper.event.player.PlayerLecternPageChangeEvent event = new io.papermc.paper.event.player.PlayerLecternPageChangeEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), inventory.getHolder(), inventory.getBook(), direction, current, next);

        menuChoice = event.callEvent() ? event.getNewPage() : CANCELLED;

        return menuChoice == next;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 機織り機

// ItemEvents.LoomChoice @1.19..
    /** 機織り機の選び直し。index が {@link #CANCELLED} なら取り消し。 */
    public record LoomChoice(int index, Holder<BannerPattern> pattern) {
        public boolean cancelled() {
            return this.index == CANCELLED;
        }
    }

// ItemEvents.LoomChoice @..1.18.2
    /** 機織り機の選び直し。index が {@link #CANCELLED} なら取り消し。 */
    public record LoomChoice(int index, BannerPattern pattern) {
        public boolean cancelled() {
            return this.index == CANCELLED;
        }
    }

// ItemEvents.loomPattern @1.21.3..
    /**
     * PlayerLoomPatternSelectEvent。模様を書き込む前。
     *
     * @return null なら vanilla のまま進める(登録が無い、または模様が変わっていない)。
     *         それ以外は呼ぶ側が index と pattern を置く(一覧に無い模様は index が -1)
     */
    public static LoomChoice loomPattern(final AbstractContainerMenu menu, final Player player,
                                        final List<Holder<BannerPattern>> patterns, final int buttonId) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLoomPatternSelectEvent.getHandlerList())) {
            return null;
        }

        final io.papermc.paper.event.player.PlayerLoomPatternSelectEvent event = new io.papermc.paper.event.player.PlayerLoomPatternSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.inventory.LoomInventory) menu.getBukkitView().getTopInventory(),
                org.bukkit.craftbukkit.block.banner.CraftPatternType.minecraftHolderToBukkit(patterns.get(buttonId)));

        if (!event.callEvent()) {
            return new LoomChoice(CANCELLED, null);
        }

        final Holder<BannerPattern> chosen = org.bukkit.craftbukkit.block.banner.CraftPatternType.bukkitToMinecraftHolder(event.getPatternType());

        for (int i = 0; i < patterns.size(); i++) {
            if (chosen.equals(patterns.get(i))) {
                return i == buttonId ? null : new LoomChoice(i, patterns.get(i));
            }
        }

        return new LoomChoice(-1, chosen);
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 石切台

// ItemEvents.stonecutterRecipe @1.21.11..
    /**
     * PlayerStonecutterRecipeSelectEvent。vanilla が番号を書き込んだあと、結果を置く前(Paper と同じ)。
     *
     * @return vanilla の続きへ進んでよいか(登録が無い、またはレシピが変わっていない)。false のときは
     *         {@link #menuChoice} が使うレシピの番号、取り消されたら {@link #CANCELLED}
     */
    public static boolean stonecutterRecipe(final AbstractContainerMenu menu, final Player player,
                                        final SelectableRecipe.SingleInputSet<StonecutterRecipe> recipes, final int buttonId) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent.getHandlerList())) {
            return true;
        }

        final Optional<RecipeHolder<StonecutterRecipe>> recipe = recipes.entries().get(buttonId).recipe().recipe();

        if (recipe.isEmpty()) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent event = new io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.inventory.StonecutterInventory) menu.getBukkitView().getTopInventory(),
                (org.bukkit.inventory.StonecuttingRecipe) recipe.get().toBukkitRecipe());

        if (!event.callEvent()) {
            menuChoice = CANCELLED;

            return false;
        }

        final net.minecraft.resources.Identifier key = CraftNamespacedKey.toMinecraft(event.getStonecuttingRecipe().getKey());

        if (recipe.get().id().identifier().equals(key)) {
            return true;
        }

        for (int i = 0; i < recipes.entries().size(); i++) {
            if (recipes.entries().get(i).recipe().recipe().filter(r -> r.id().identifier().equals(key)).isPresent()) {
                menuChoice = i;

                return false;
            }
        }

        return true;
    }

// ItemEvents.stonecutterRecipe @1.21.3..1.21.10
    /**
     * PlayerStonecutterRecipeSelectEvent。vanilla が番号を書き込んだあと、結果を置く前(Paper と同じ)。
     *
     * @return vanilla の続きへ進んでよいか(登録が無い、またはレシピが変わっていない)。false のときは
     *         {@link #menuChoice} が使うレシピの番号、取り消されたら {@link #CANCELLED}
     */
    public static boolean stonecutterRecipe(final AbstractContainerMenu menu, final Player player,
                                        final SelectableRecipe.SingleInputSet<StonecutterRecipe> recipes, final int buttonId) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent.getHandlerList())) {
            return true;
        }

        final Optional<RecipeHolder<StonecutterRecipe>> recipe = recipes.entries().get(buttonId).recipe().recipe();

        if (recipe.isEmpty()) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent event = new io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.inventory.StonecutterInventory) menu.getBukkitView().getTopInventory(),
                (org.bukkit.inventory.StonecuttingRecipe) recipe.get().toBukkitRecipe());

        if (!event.callEvent()) {
            menuChoice = CANCELLED;

            return false;
        }

        final net.minecraft.resources.ResourceLocation key = CraftNamespacedKey.toMinecraft(event.getStonecuttingRecipe().getKey());

        if (recipe.get().id().location().equals(key)) {
            return true;
        }

        for (int i = 0; i < recipes.entries().size(); i++) {
            if (recipes.entries().get(i).recipe().recipe().filter(r -> r.id().location().equals(key)).isPresent()) {
                menuChoice = i;

                return false;
            }
        }

        return true;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ BlockCanBuildEvent

    public static boolean canBuildListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BlockCanBuildEvent.getHandlerList());
    }

// ItemEvents.canBuild @26.1.1..
    /**
     * BlockCanBuildEvent。vanilla の判定の式は呼ぶ側が同じ形で評価して渡す。
     *
     */
    public static boolean canBuild(final Level level, final BlockPos pos, final Player player, final BlockState state,
                                   final boolean vanilla, final InteractionHand hand) {
        final org.bukkit.event.block.BlockCanBuildEvent event = new org.bukkit.event.block.BlockCanBuildEvent(
                CraftBlock.at(level, pos),
                player instanceof ServerPlayer serverPlayer ? serverPlayer.getBukkitEntity() : null,
                state.asBlockData(), vanilla, CraftEquipmentSlot.getHand(hand));
        event.callEvent();

        return event.isBuildable();
    }

// ItemEvents.canBuild @1.21.3
    /**
     * BlockCanBuildEvent。vanilla の判定の式は呼ぶ側が同じ形で評価して渡す。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/item/BlockItem.java.patch、StandingAndWallBlockItem.java.patch
     */
    public static boolean canBuild(final Level level, final BlockPos pos, final Player player, final BlockState state,
                                   final boolean vanilla, final InteractionHand hand) {
        final org.bukkit.event.block.BlockCanBuildEvent event = new org.bukkit.event.block.BlockCanBuildEvent(
                CraftBlock.at(level, pos),
                player instanceof ServerPlayer serverPlayer ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), vanilla, CraftEquipmentSlot.getHand(hand));
        event.callEvent();

        return event.isBuildable();
    }

// ItemEvents.canBuild @1.21.4..1.21.11
    /**
     * BlockCanBuildEvent。vanilla の判定の式は呼ぶ側が同じ形で評価して渡す。
     *
     */
    public static boolean canBuild(final Level level, final BlockPos pos, final Player player, final BlockState state,
                                   final boolean vanilla, final InteractionHand hand) {
        final org.bukkit.event.block.BlockCanBuildEvent event = new org.bukkit.event.block.BlockCanBuildEvent(
                CraftBlock.at(level, pos),
                player instanceof ServerPlayer serverPlayer ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), vanilla, CraftEquipmentSlot.getHand(hand));
        event.callEvent();

        return event.isBuildable();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ ボート・トロッコ

// ItemEvents.boatInteract @1.16.4..
    /** ボートを置くときの PlayerInteractEvent(RIGHT_CLICK_BLOCK)。Paper と同じくボートを作る前。 */
    public static boolean boatInteract(final Player player, final BlockHitResult hit, final ItemStack stack, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                hit.getBlockPos(), hit.getDirection(), stack, false, hand, hit.getLocation()).isCancelled();
    }

// ItemEvents.boatInteract @..1.16.3
    /** ボートを置くときの PlayerInteractEvent(RIGHT_CLICK_BLOCK)。Paper と同じくボートを作る前。 */
    public static boolean boatInteract(final Player player, final BlockHitResult hit, final ItemStack stack, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                hit.getBlockPos(), hit.getDirection(), stack, false, hand).isCancelled();
    }

// ItemEvents.entityPlace @1.19.2..
    /** EntityPlaceEvent。世界に足す前。 */
    public static boolean entityPlace(final Level level, final BlockPos pos, final Direction face, final Player player,
                                      final Entity entity, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityPlaceEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityPlaceEvent(level, pos, face, player, entity, hand).isCancelled();
    }

// ItemEvents.entityPlace @1.19..1.19.1
    /** EntityPlaceEvent。世界に足す前。 */
    public static boolean entityPlace(final Level level, final BlockPos pos, final Direction face, final Player player,
                                      final Entity entity, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityPlaceEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callEntityPlaceEvent(level, pos, face, player, entity).isCancelled(); // 1.19.1 は手を取らない
    }

// ItemEvents.entityPlace @1.15.1..1.18.2
    /** EntityPlaceEvent。世界に足す前。 */
    public static boolean entityPlace(final Level level, final BlockPos pos, final Direction face, final Player player,
                                      final Entity entity, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityPlaceEvent.getHandlerList())) {
            return true;
        }

        // 1.18.2 の callEntityPlaceEvent は手を取らない
        return !CraftEventFactory.callEntityPlaceEvent(level, pos, face, player, entity).isCancelled();
    }

// ItemEvents.entityPlace @..1.15
    /** EntityPlaceEvent。世界に足す前。 */
    public static boolean entityPlace(final Level level, final BlockPos pos, final Direction face, final Player player,
                                      final Entity entity, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityPlaceEvent.getHandlerList())) {
            return true;
        }

        // CraftEventFactory.callEntityPlaceEvent は UseOnContext を取る。同じ形で作る
        // (読んだ位置: Paper-Server(HEAD)src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java:335)
        final org.bukkit.entity.Player who = player == null ? null : (org.bukkit.entity.Player) player.getBukkitEntity();

        return new org.bukkit.event.entity.EntityPlaceEvent(entity.getBukkitEntity(), who,
                org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.block.CraftBlock.notchToBlockFace(face)).callEvent();
    }

    /**
     * addFreshEntity が false を返しうる(スポーン系のイベントに登録がある)か。
     * true のとき、呼ぶ側は Paper と同じく addFreshEntity の返り値を見て PASS で抜ける。
     */
    public static boolean spawnCancelListening() {
        return ShifuEvents.listening(org.bukkit.event.vehicle.VehicleCreateEvent.getHandlerList())
                || ShifuEvents.listening(org.bukkit.event.entity.EntitySpawnEvent.getHandlerList());
    }

    // ------------------------------------------------------------ クロスボウ

// ItemEvents.loadCrossbow @26.3..
    /**
     * EntityLoadCrossbowEvent。装填する前。
     *
     * <p>効かないもの: {@code setConsumeItem(false)}(vanilla の tryLoadProjectiles は必ず消費する)。
     */
    public static boolean loadCrossbow(final LivingEntity entity, final ItemStack stack) {
        if (!ShifuEvents.listening(io.papermc.paper.event.entity.EntityLoadCrossbowEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityLoadCrossbowEvent(
                (org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), CraftItemStack.asBukkitMirror(stack),
                CraftEquipmentSlot.getHand(entity.getUsedItemHand())).callEvent();
    }

// ItemEvents.loadCrossbow @1.21.3..26.2
    /**
     * EntityLoadCrossbowEvent。装填する前。
     *
     * <p>効かないもの: {@code setConsumeItem(false)}(vanilla の tryLoadProjectiles は必ず消費する)。
     */
    public static boolean loadCrossbow(final LivingEntity entity, final ItemStack stack) {
        if (!ShifuEvents.listening(io.papermc.paper.event.entity.EntityLoadCrossbowEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.entity.EntityLoadCrossbowEvent(
                (org.bukkit.entity.LivingEntity) entity.getBukkitEntity(), CraftItemStack.asCraftMirror(stack),
                CraftEquipmentSlot.getHand(entity.getUsedItemHand())).callEvent();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 染料

// ItemEvents.dyeWool @1.21.3..
    /**
     * SheepDyeWoolEvent。色を書き込む前。
     *
     * @return 使う色。取り消されたら null。登録が無ければ color
     */
    public static DyeColor dyeWool(final Sheep sheep, final Player player, final DyeColor color) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.SheepDyeWoolEvent.getHandlerList())) {
            return color;
        }

        final org.bukkit.event.entity.SheepDyeWoolEvent event = new org.bukkit.event.entity.SheepDyeWoolEvent(
                (org.bukkit.entity.Sheep) sheep.getBukkitEntity(), org.bukkit.DyeColor.getByWoolData((byte) color.getId()),
                (org.bukkit.entity.Player) player.getBukkitEntity());

        if (!event.callEvent()) {
            return null;
        }

        return DyeColor.byId((byte) event.getColor().getWoolData());
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 投擲物(雪玉・卵・エンダーパール・経験値瓶・投げポーション)

    public static boolean launchListening() {
        return ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent.getHandlerList());
    }

// ItemEvents.launch @26.3..
    /**
     * PlayerLaunchProjectileEvent。登録があるとき、vanilla の「音 → 生成と発射 → 統計 → 消費」を
     * ここで同じ順に行い、生成と発火だけを音の前に置く(Paper と同じく、取り消されたら音も出ない)。
     * 生成は {@code Projectile.spawnProjectileFromRotation} と同じ手順。
     *
     * @param sound 音。無ければ null(投げポーション)
     * @return 続けてよいか。取り消されたら手元を送り直して false(呼ぶ側は FAIL を返す)
     */
    public static <T extends Projectile> boolean launch(final Projectile.ProjectileFactory<T> creator, final ServerLevel level,
                                                        final ItemStack stack, final Player player, final InteractionHand hand,
                                                        final float yOffset, final float pow, final float uncertainty,
                                                        final SoundEvent sound, final SoundSource source, final Item item) {
        final T projectile = creator.create(level, player, stack);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, uncertainty);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asBukkitMirror(stack),
                (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent()) {
            if (projectile instanceof ThrownEnderpearl pearl && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.deregisterEnderPearl(pearl);
                serverPlayer.connection.send(new ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(stack), 0));
            }

            player.containerMenu.forceHeldSlot(hand);

            return false;
        }

        if (sound != null) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, source, 0.5F,
                    0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        level.addFreshEntity(projectile);
        projectile.applyOnProjectileSpawned(level, stack);
        player.awardStat(Stats.ITEM_USED.get(item));

        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else {
            player.containerMenu.forceHeldSlot(hand);
        }

        return true;
    }

// ItemEvents.launch @1.21.7..26.2
    /**
     * PlayerLaunchProjectileEvent。登録があるとき、vanilla の「音 → 生成と発射 → 統計 → 消費」を
     * ここで同じ順に行い、生成と発火だけを音の前に置く(Paper と同じく、取り消されたら音も出ない)。
     * 生成は {@code Projectile.spawnProjectileFromRotation} と同じ手順。
     *
     * @param sound 音。無ければ null(投げポーション)
     * @return 続けてよいか。取り消されたら手元を送り直して false(呼ぶ側は FAIL を返す)
     */
    public static <T extends Projectile> boolean launch(final Projectile.ProjectileFactory<T> creator, final ServerLevel level,
                                                        final ItemStack stack, final Player player, final InteractionHand hand,
                                                        final float yOffset, final float pow, final float uncertainty,
                                                        final SoundEvent sound, final SoundSource source, final Item item) {
        final T projectile = creator.create(level, player, stack);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, uncertainty);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent()) {
            if (projectile instanceof ThrownEnderpearl pearl && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.deregisterEnderPearl(pearl);
                serverPlayer.connection.send(new ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(stack), 0));
            }

            player.containerMenu.forceHeldSlot(hand);

            return false;
        }

        if (sound != null) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, source, 0.5F,
                    0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        level.addFreshEntity(projectile);
        projectile.applyOnProjectileSpawned(level, stack);
        player.awardStat(Stats.ITEM_USED.get(item));

        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else {
            player.containerMenu.forceHeldSlot(hand);
        }

        return true;
    }

// ItemEvents.launch @1.21.3..1.21.6
    /**
     * PlayerLaunchProjectileEvent。登録があるとき、vanilla の「音 → 生成と発射 → 統計 → 消費」を
     * ここで同じ順に行い、生成と発火だけを音の前に置く(Paper と同じく、取り消されたら音も出ない)。
     * 生成は {@code Projectile.spawnProjectileFromRotation} と同じ手順。
     *
     * @param sound 音。無ければ null(投げポーション)
     * @return 続けてよいか。取り消されたら手元を送り直して false(呼ぶ側は FAIL を返す)
     */
    public static <T extends Projectile> boolean launch(final Projectile.ProjectileFactory<T> creator, final ServerLevel level,
                                                        final ItemStack stack, final Player player, final InteractionHand hand,
                                                        final float yOffset, final float pow, final float uncertainty,
                                                        final SoundEvent sound, final SoundSource source, final Item item) {
        final T projectile = creator.create(level, player, stack);
        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, uncertainty);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent()) {
            if (projectile instanceof ThrownEnderpearl pearl && player instanceof ServerPlayer serverPlayer) {
                serverPlayer.deregisterEnderPearl(pearl);
                serverPlayer.connection.send(new ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(stack), 0));
            }

            player.containerMenu.sendAllDataToRemote();

            return false;
        }

        if (sound != null) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, source, 0.5F,
                    0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        level.addFreshEntity(projectile);
        projectile.applyOnProjectileSpawned(level, stack);
        player.awardStat(Stats.ITEM_USED.get(item));

        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else {
            player.containerMenu.sendAllDataToRemote();
        }

        return true;
    }

// ItemEvents.launchFirework @1.16.1..1.21.1
    /**
     * PlayerLaunchProjectileEvent(花火をブロックに向けて使う)。
     *
     * <p>1.20.6 に {@code Projectile.spawnProjectile} は無いので、vanilla と同じく
     * {@code addFreshEntity} で出す。
     *
     * @return 手元を消費するか。取り消されたら null
     */
    public static Boolean launchFirework(final net.minecraft.world.level.Level level,
                                         final net.minecraft.world.entity.player.Player player,
                                         final net.minecraft.world.InteractionHand hand,
                                         final ItemStack stack, final net.minecraft.world.phys.Vec3 clickLocation,
                                         final Direction direction) {
        final net.minecraft.world.entity.projectile.FireworkRocketEntity rocket =
                new net.minecraft.world.entity.projectile.FireworkRocketEntity(
                        level, player,
                        clickLocation.x + direction.getStepX() * 0.15,
                        clickLocation.y + direction.getStepY() * 0.15,
                        clickLocation.z + direction.getStepZ() * 0.15,
                        stack);

        if (player == null) {
            level.addFreshEntity(rocket);

            return Boolean.TRUE;
        }

        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event =
                new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                        (org.bukkit.entity.Player) player.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                        (org.bukkit.entity.Firework) rocket.getBukkitEntity());

        if (!event.callEvent()) {
            return null;
        }

        level.addFreshEntity(rocket);

        return event.shouldConsume();
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 花火

// ItemEvents.launchFirework @26.3..
    /**
     * PlayerLaunchProjectileEvent(ブロックに向けて使った花火)。
     *
     * @return null なら取り消し(PASS)。true なら消費する。false なら消費しない
     */
    public static Boolean launchFirework(final ServerLevel level, final Player player, final InteractionHand hand,
                                         final ItemStack stack, final Vec3 clickLocation, final Direction direction) {
        final FireworkRocketEntity rocket = new FireworkRocketEntity(
                level, player,
                clickLocation.x + direction.getStepX() * 0.15,
                clickLocation.y + direction.getStepY() * 0.15,
                clickLocation.z + direction.getStepZ() * 0.15,
                stack);

        if (player == null) {
            Projectile.spawnProjectile(rocket, level, stack);

            return Boolean.TRUE;
        }

        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asBukkitMirror(stack),
                (org.bukkit.entity.Firework) rocket.getBukkitEntity());

        if (!event.callEvent()) {
            return null;
        }

        Projectile.spawnProjectile(rocket, level, stack);

        return event.shouldConsume();
    }

// ItemEvents.launchFirework @1.21.3..26.2
    /**
     * PlayerLaunchProjectileEvent(ブロックに向けて使った花火)。
     *
     * @return null なら取り消し(PASS)。true なら消費する。false なら消費しない
     */
    public static Boolean launchFirework(final ServerLevel level, final Player player, final InteractionHand hand,
                                         final ItemStack stack, final Vec3 clickLocation, final Direction direction) {
        final FireworkRocketEntity rocket = new FireworkRocketEntity(
                level, player,
                clickLocation.x + direction.getStepX() * 0.15,
                clickLocation.y + direction.getStepY() * 0.15,
                clickLocation.z + direction.getStepZ() * 0.15,
                stack);

        if (player == null) {
            Projectile.spawnProjectile(rocket, level, stack);

            return Boolean.TRUE;
        }

        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Firework) rocket.getBukkitEntity());

        if (!event.callEvent()) {
            return null;
        }

        Projectile.spawnProjectile(rocket, level, stack);

        return event.shouldConsume();
    }


// ItemEvents.elytraBoostListening @..1.21.1
    public static boolean elytraBoostListening() {
        return ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerElytraBoostEvent.getHandlerList());
    }

// ItemEvents.elytraBoostListening @1.21.3..
    public static boolean elytraBoostListening() {
        return ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerElytraBoostEvent.getHandlerList());
    }

// ItemEvents.elytraBoost @26.3..
    /**
     * PlayerElytraBoostEvent。登録があるとき、vanilla の「リード切り → 生成と発射 → 消費 → 統計」を
     * ここで同じ順に行い、生成と発火だけを先に置く。取り消されたら手元を送り直すだけ。
     */
    public static void elytraBoost(final Level level, final ServerLevel serverLevel, final Player player,
                                   final InteractionHand hand, final ItemStack stack, final Item item) {
        final FireworkRocketEntity rocket = new FireworkRocketEntity(level, stack, player);
        final com.destroystokyo.paper.event.player.PlayerElytraBoostEvent event = new com.destroystokyo.paper.event.player.PlayerElytraBoostEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asBukkitMirror(stack),
                (org.bukkit.entity.Firework) rocket.getBukkitEntity(), CraftEquipmentSlot.getHand(hand));

        if (!event.callEvent()) {
            player.containerMenu.forceHeldSlot(hand);

            return;
        }

        if (player.dropAllLeashConnections(null)) {
            level.playSound(null, player, net.minecraft.sounds.SoundEvents.LEAD_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        }

        Projectile.spawnProjectile(rocket, serverLevel, stack);

        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else {
            player.containerMenu.forceHeldSlot(hand);
        }

        player.awardStat(Stats.ITEM_USED.get(item));
    }

// ItemEvents.elytraBoost @1.21.7..26.2
    /**
     * PlayerElytraBoostEvent。登録があるとき、vanilla の「リード切り → 生成と発射 → 消費 → 統計」を
     * ここで同じ順に行い、生成と発火だけを先に置く。取り消されたら手元を送り直すだけ。
     */
    public static void elytraBoost(final Level level, final ServerLevel serverLevel, final Player player,
                                   final InteractionHand hand, final ItemStack stack, final Item item) {
        final FireworkRocketEntity rocket = new FireworkRocketEntity(level, stack, player);
        final com.destroystokyo.paper.event.player.PlayerElytraBoostEvent event = new com.destroystokyo.paper.event.player.PlayerElytraBoostEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Firework) rocket.getBukkitEntity(), CraftEquipmentSlot.getHand(hand));

        if (!event.callEvent()) {
            player.containerMenu.forceHeldSlot(hand);

            return;
        }

        if (player.dropAllLeashConnections(null)) {
            level.playSound(null, player, net.minecraft.sounds.SoundEvents.LEAD_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        }

        Projectile.spawnProjectile(rocket, serverLevel, stack);

        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else {
            player.containerMenu.forceHeldSlot(hand);
        }

        player.awardStat(Stats.ITEM_USED.get(item));
    }

// ItemEvents.elytraBoost @1.21.6
    /**
     * PlayerElytraBoostEvent。登録があるとき、vanilla の「リード切り → 生成と発射 → 消費 → 統計」を
     * ここで同じ順に行い、生成と発火だけを先に置く。取り消されたら手元を送り直すだけ。
     */
    public static void elytraBoost(final Level level, final ServerLevel serverLevel, final Player player,
                                   final InteractionHand hand, final ItemStack stack, final Item item) {
        final FireworkRocketEntity rocket = new FireworkRocketEntity(level, stack, player);
        final com.destroystokyo.paper.event.player.PlayerElytraBoostEvent event = new com.destroystokyo.paper.event.player.PlayerElytraBoostEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Firework) rocket.getBukkitEntity(), CraftEquipmentSlot.getHand(hand));

        if (!event.callEvent()) {
            player.containerMenu.sendAllDataToRemote();

            return;
        }

        if (player.dropAllLeashConnections(null)) {
            level.playSound(null, player, net.minecraft.sounds.SoundEvents.LEAD_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        }

        Projectile.spawnProjectile(rocket, serverLevel, stack);

        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else {
            player.containerMenu.sendAllDataToRemote();
        }

        player.awardStat(Stats.ITEM_USED.get(item));
    }

// ItemEvents.elytraBoost @1.21.3..1.21.5
    /**
     * PlayerElytraBoostEvent。登録があるとき、vanilla の「生成と発射 → 消費 → 統計」を
     * ここで同じ順に行い、生成と発火だけを先に置く。取り消されたら手元を送り直すだけ。
     */
    public static void elytraBoost(final Level level, final ServerLevel serverLevel, final Player player,
                                   final InteractionHand hand, final ItemStack stack, final Item item) {
        final FireworkRocketEntity rocket = new FireworkRocketEntity(level, stack, player);
        final com.destroystokyo.paper.event.player.PlayerElytraBoostEvent event = new com.destroystokyo.paper.event.player.PlayerElytraBoostEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Firework) rocket.getBukkitEntity(), CraftEquipmentSlot.getHand(hand));

        if (!event.callEvent()) {
            player.containerMenu.sendAllDataToRemote();

            return;
        }

        Projectile.spawnProjectile(rocket, serverLevel, stack);

        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else {
            player.containerMenu.sendAllDataToRemote();
        }

        player.awardStat(Stats.ITEM_USED.get(item));
    }


// ItemEvents.launch @1.20.5..1.21.1
    /**
     * PlayerLaunchProjectileEvent(雪玉・卵・エンダーパール・経験値瓶・投げポーション)。
     *
     * <p>vanilla は 音 → 生成 → addFreshEntity → 統計 → 消費 を分岐なしで並べる。
     * Paper は音と統計と消費を addFreshEntity の後ろへ動かして、取り消したら
     * 何も起きない形にしている。Shifu は vanilla の行を動かせないので、登録が
     * あるときだけ音・統計・消費を飛ばし({@code if (!launchListening())})、
     * その分をここで行う。飛ばしたままだと投擲物が減らず、無限に投げられた。
     *
     * <p>{@code shouldConsume()} が false のときは手元を送り直す(MC-99075)。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は fail を返す
     */
    public static boolean launch(final net.minecraft.world.level.Level level, final Player user,
                                 final ItemStack stack, final net.minecraft.world.entity.Entity projectile,
                                 final net.minecraft.sounds.SoundEvent sound,
                                 final net.minecraft.sounds.SoundSource source,
                                 final int cooldown) {
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event =
                new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                        (org.bukkit.entity.Player) user.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                        (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent() || !level.addFreshEntity(projectile)) {
            if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
                sender.getBukkitEntity().updateInventory();
            }

            return false;
        }

        user.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(stack.getItem()));

        if (event.shouldConsume()) {
            stack.consume(1, user);
        } else if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
            sender.getBukkitEntity().updateInventory();
        }

        if (sound != null) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), sound, source,
                    0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        if (cooldown > 0) {
            user.getCooldowns().addCooldown(stack.getItem(), cooldown);
        }

        return true;
    }


// ItemEvents.launch @1.18..1.20.4
    /**
     * PlayerLaunchProjectileEvent(雪玉・卵・エンダーパール・経験値瓶・投げポーション)。
     *
     * <p>vanilla は 音 → 生成 → addFreshEntity → 統計 → 消費 を分岐なしで並べる。
     * Paper は音と統計と消費を addFreshEntity の後ろへ動かして、取り消したら
     * 何も起きない形にしている。Shifu は vanilla の行を動かせないので、登録が
     * あるときだけ音・統計・消費を飛ばし({@code if (!launchListening())})、
     * その分をここで行う。飛ばしたままだと投擲物が減らず、無限に投げられた。
     *
     * <p>{@code shouldConsume()} が false のときは手元を送り直す(MC-99075)。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は fail を返す
     */
    public static boolean launch(final net.minecraft.world.level.Level level, final Player user,
                                 final ItemStack stack, final net.minecraft.world.entity.Entity projectile,
                                 final net.minecraft.sounds.SoundEvent sound,
                                 final net.minecraft.sounds.SoundSource source,
                                 final int cooldown) {
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event =
                new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                        (org.bukkit.entity.Player) user.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                        (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent() || !level.addFreshEntity(projectile)) {
            if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
                sender.getBukkitEntity().updateInventory();
            }

            return false;
        }

        user.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(stack.getItem()));

        if (event.shouldConsume()) {
            if (!user.getAbilities().instabuild) {
                stack.shrink(1);
            }
        } else if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
            sender.getBukkitEntity().updateInventory();
        }

        if (sound != null) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), sound, source,
                    0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        if (cooldown > 0) {
            user.getCooldowns().addCooldown(stack.getItem(), cooldown);
        }

        return true;
    }


// ItemEvents.launch @1.17..1.17.1
    /**
     * PlayerLaunchProjectileEvent(雪玉・卵・エンダーパール・経験値瓶・投げポーション)。
     *
     * <p>vanilla は 音 → 生成 → addFreshEntity → 統計 → 消費 を分岐なしで並べる。
     * Paper は音と統計と消費を addFreshEntity の後ろへ動かして、取り消したら
     * 何も起きない形にしている。Shifu は vanilla の行を動かせないので、登録が
     * あるときだけ音・統計・消費を飛ばし({@code if (!launchListening())})、
     * その分をここで行う。飛ばしたままだと投擲物が減らず、無限に投げられた。
     *
     * <p>{@code shouldConsume()} が false のときは手元を送り直す(MC-99075)。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は fail を返す
     */
    public static boolean launch(final net.minecraft.world.level.Level level, final Player user,
                                 final ItemStack stack, final net.minecraft.world.entity.Entity projectile,
                                 final net.minecraft.sounds.SoundEvent sound,
                                 final net.minecraft.sounds.SoundSource source,
                                 final int cooldown) {
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event =
                new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                        (org.bukkit.entity.Player) user.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                        (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent() || !level.addFreshEntity(projectile)) {
            if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
                sender.getBukkitEntity().updateInventory();
            }

            return false;
        }

        // 手の最後の 1 つを減らすと stack.getItem() は AIR を返す。vanilla は Item の this に付ける
        final net.minecraft.world.item.Item item = stack.getItem();
        user.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(item));

        if (event.shouldConsume()) {
            if (!user.getAbilities().instabuild) {
                stack.shrink(1);
            }
        } else if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
            sender.getBukkitEntity().updateInventory();
        }

        if (sound != null) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), sound, source,
                    0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        if (cooldown > 0) {
            user.getCooldowns().addCooldown(item, cooldown);
        }

        return true;
    }


// ItemEvents.launch @1.15..1.16.5
    /**
     * PlayerLaunchProjectileEvent(雪玉・卵・エンダーパール・経験値瓶・投げポーション)。
     *
     * <p>vanilla は 音 → 生成 → addFreshEntity → 統計 → 消費 を分岐なしで並べる。
     * Paper は音と統計と消費を addFreshEntity の後ろへ動かして、取り消したら
     * 何も起きない形にしている。Shifu は vanilla の行を動かせないので、登録が
     * あるときだけ音・統計・消費を飛ばし({@code if (!launchListening())})、
     * その分をここで行う。飛ばしたままだと投擲物が減らず、無限に投げられた。
     *
     * <p>{@code shouldConsume()} が false のときは手元を送り直す(MC-99075)。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は fail を返す
     */
    public static boolean launch(final net.minecraft.world.level.Level level, final Player user,
                                 final ItemStack stack, final net.minecraft.world.entity.Entity projectile,
                                 final net.minecraft.sounds.SoundEvent sound,
                                 final net.minecraft.sounds.SoundSource source,
                                 final int cooldown) {
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event =
                new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                        (org.bukkit.entity.Player) user.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                        (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent() || !level.addFreshEntity(projectile)) {
            if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
                sender.getBukkitEntity().updateInventory();
            }

            return false;
        }

        // 手の最後の 1 つを減らすと stack.getItem() は AIR を返す。vanilla は Item の this に付ける
        final net.minecraft.world.item.Item item = stack.getItem();
        user.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(item));

        if (event.shouldConsume()) {
            if (!user.abilities.instabuild) {
                stack.shrink(1);
            }
        } else if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
            sender.getBukkitEntity().updateInventory();
        }

        if (sound != null) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), sound, source,
                    0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        if (cooldown > 0) {
            user.getCooldowns().addCooldown(item, cooldown);
        }

        return true;
    }


// ItemEvents.launch @..1.14.4
    /**
     * PlayerLaunchProjectileEvent(雪玉・卵・エンダーパール・経験値瓶・投げポーション)。
     *
     * <p>vanilla は 音 → 生成 → addFreshEntity → 統計 → 消費 を分岐なしで並べる。
     * Paper は音と統計と消費を addFreshEntity の後ろへ動かして、取り消したら
     * 何も起きない形にしている。Shifu は vanilla の行を動かせないので、登録が
     * あるときだけ音・統計・消費を飛ばし({@code if (!launchListening())})、
     * その分をここで行う。飛ばしたままだと投擲物が減らず、無限に投げられた。
     *
     * <p>{@code shouldConsume()} が false のときは手元を送り直す(MC-99075)。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は fail を返す
     */
    public static boolean launch(final net.minecraft.world.level.Level level, final Player user,
                                 final ItemStack stack, final net.minecraft.world.entity.Entity projectile,
                                 final net.minecraft.sounds.SoundEvent sound,
                                 final net.minecraft.sounds.SoundSource source,
                                 final int cooldown) {
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event =
                new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                        (org.bukkit.entity.Player) user.getBukkitEntity(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                        (org.bukkit.entity.Projectile) projectile.getBukkitEntity());

        if (!event.callEvent() || !level.addFreshEntity(projectile)) {
            if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
                sender.getBukkitEntity().updateInventory();
            }

            return false;
        }

        // 手の最後の 1 つを減らすと stack.getItem() は AIR を返す。vanilla は Item の this に付ける
        final net.minecraft.world.item.Item item = stack.getItem();
        user.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(item));

        if (event.shouldConsume()) {
            if (!user.abilities.instabuild) {
                stack.shrink(1);
            }
        } else if (user instanceof net.minecraft.server.level.ServerPlayer sender) {
            sender.getBukkitEntity().updateInventory();
        }

        if (sound != null) {
            level.playSound(null, user.x, user.y, user.z, sound, source,
                    0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        }

        if (cooldown > 0) {
            user.getCooldowns().addCooldown(item, cooldown);
        }

        return true;
    }

// ItemEvents.castFishingHook @1.19.2..1.21.1
    /**
     * PlayerFishEvent(FISHING)。釣り竿を投げるとき。
     *
     * <p>投げ入れの音も、登録があるときは item-menu.rules で飛ばしてあるので、
     * 取り消されなかったときにここで鳴らす。取り消されたら浮きは出さず、
     * {@code user.fishing} を戻す。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は pass を返す
     */
    public static boolean castFishingHook(final net.minecraft.world.level.Level level, final Player user,
                                          final net.minecraft.world.InteractionHand hand,
                                          final net.minecraft.world.entity.projectile.FishingHook hook) {
        final org.bukkit.event.player.PlayerFishEvent event = new org.bukkit.event.player.PlayerFishEvent(
                (org.bukkit.entity.Player) user.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(hand),
                org.bukkit.event.player.PlayerFishEvent.State.FISHING);

        if (!event.callEvent()) {
            user.fishing = null;

            return false;
        }

        level.playSound(null, user.getX(), user.getY(), user.getZ(),
                net.minecraft.sounds.SoundEvents.FISHING_BOBBER_THROW, net.minecraft.sounds.SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        level.addFreshEntity(hook);

        return true;
    }

// ItemEvents.castFishingHook @1.16.1..1.19.1
    /**
     * PlayerFishEvent(FISHING)。釣り竿を投げるとき。
     *
     * <p>投げ入れの音も、登録があるときは item-menu.rules で飛ばしてあるので、
     * 取り消されなかったときにここで鳴らす。取り消されたら浮きは出さず、
     * {@code user.fishing} を戻す。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は pass を返す
     */
    public static boolean castFishingHook(final net.minecraft.world.level.Level level, final Player user,
                                          final net.minecraft.world.InteractionHand hand,
                                          final net.minecraft.world.entity.projectile.FishingHook hook) {
        final org.bukkit.event.player.PlayerFishEvent event = new org.bukkit.event.player.PlayerFishEvent(
                (org.bukkit.entity.Player) user.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(),
                org.bukkit.event.player.PlayerFishEvent.State.FISHING);

        if (!event.callEvent()) {
            user.fishing = null;

            return false;
        }

        level.playSound(null, user.getX(), user.getY(), user.getZ(),
                net.minecraft.sounds.SoundEvents.FISHING_BOBBER_THROW, net.minecraft.sounds.SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        level.addFreshEntity(hook);

        return true;
    }

// ItemEvents.castFishingHook @1.15..1.15.2
    /**
     * PlayerFishEvent(FISHING)。釣り竿を投げるとき。
     *
     * <p>投げ入れの音も、登録があるときは item-menu.rules で飛ばしてあるので、
     * 取り消されなかったときにここで鳴らす。取り消されたら浮きは出さず、
     * {@code user.fishing} を戻す。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は pass を返す
     */
    public static boolean castFishingHook(final net.minecraft.world.level.Level level, final Player user,
                                          final net.minecraft.world.InteractionHand hand,
                                          final net.minecraft.world.entity.fishing.FishingHook hook) {
        final org.bukkit.event.player.PlayerFishEvent event = new org.bukkit.event.player.PlayerFishEvent(
                (org.bukkit.entity.Player) user.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(),
                org.bukkit.event.player.PlayerFishEvent.State.FISHING);

        if (!event.callEvent()) {
            user.fishing = null;

            return false;
        }

        level.playSound(null, user.getX(), user.getY(), user.getZ(),
                net.minecraft.sounds.SoundEvents.FISHING_BOBBER_THROW, net.minecraft.sounds.SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        level.addFreshEntity(hook);

        return true;
    }

// ItemEvents.launchSplit @..1.14.4
    /**
     * 投げポーションの PlayerLaunchProjectileEvent(1.14.4)。vanilla の SplashPotionItem / LingeringPotionItem は
     * 投げる前に手の物を 1 つ割る(split)。割った 1 つを手に戻してから {@link #launch} と同じ形で出す。
     * 消費するかは launch が決める(Paper 1.14.4 も手の物はイベントのあとで 1 つ減らす)。
     *
     */
    public static boolean launchSplit(final net.minecraft.world.level.Level level, final Player user,
                                      final ItemStack stack, final net.minecraft.world.entity.Entity projectile,
                                      final net.minecraft.sounds.SoundEvent sound,
                                      final net.minecraft.sounds.SoundSource source) {
        if (!user.abilities.instabuild) {
            stack.grow(1);
        }

        return launch(level, user, stack, projectile, sound, source, 0);
    }

// ItemEvents.castFishingHook @..1.14.4
    /**
     * PlayerFishEvent(FISHING)。釣り竿を投げるとき。
     *
     * <p>投げ入れの音も、登録があるときは item-menu.rules で飛ばしてあるので、
     * 取り消されなかったときにここで鳴らす。取り消されたら浮きは出さず、
     * {@code user.fishing} を戻す。
     *
     *
     * @return vanilla の続きへ進んでよいか。false なら呼ぶ側は pass を返す
     */
    public static boolean castFishingHook(final net.minecraft.world.level.Level level, final Player user,
                                          final net.minecraft.world.InteractionHand hand,
                                          final net.minecraft.world.entity.fishing.FishingHook hook) {
        final org.bukkit.event.player.PlayerFishEvent event = new org.bukkit.event.player.PlayerFishEvent(
                (org.bukkit.entity.Player) user.getBukkitEntity(), null,
                (org.bukkit.entity.FishHook) hook.getBukkitEntity(),
                org.bukkit.event.player.PlayerFishEvent.State.FISHING);

        if (!event.callEvent()) {
            user.fishing = null;

            return false;
        }

        level.playSound(null, user.x, user.y, user.z,
                net.minecraft.sounds.SoundEvents.FISHING_BOBBER_THROW, net.minecraft.sounds.SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        level.addFreshEntity(hook);

        return true;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 釣り竿

    public static boolean fishListening() {
        return ShifuEvents.listening(org.bukkit.event.player.PlayerFishEvent.getHandlerList());
    }

// ItemEvents.fish @1.21.4..
    /**
     * PlayerFishEvent(FISHING)。登録があるとき、浮きを作ってから発火し、通れば vanilla と同じく
     * 音を鳴らして世界に足す。取り消されたら {@code player.fishing} を外す(浮きのコンストラクタが付けている)。
     */
    public static boolean fish(final Level level, final ServerLevel serverLevel, final Player player, final InteractionHand hand,
                               final ItemStack stack, final int luck, final int lureSpeed) {
        final FishingHook hook = new FishingHook(player, level, luck, lureSpeed);
        final org.bukkit.event.player.PlayerFishEvent event = new org.bukkit.event.player.PlayerFishEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), null, (org.bukkit.entity.FishHook) hook.getBukkitEntity(),
                CraftEquipmentSlot.getHand(hand), org.bukkit.event.player.PlayerFishEvent.State.FISHING);

        if (!event.callEvent()) {
            player.fishing = null;

            return false;
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.FISHING_BOBBER_THROW,
                SoundSource.NEUTRAL, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        Projectile.spawnProjectile(hook, serverLevel, stack);

        return true;
    }

// ItemEvents.fish @1.21.3
    /**
     * PlayerFishEvent(FISHING)。登録があるとき、浮きを作ってから発火し、通れば vanilla と同じく
     * 音を鳴らして世界に足す。取り消されたら {@code player.fishing} を外す(浮きのコンストラクタが付けている)。
     */
    public static boolean fish(final Level level, final ServerLevel serverLevel, final Player player, final InteractionHand hand,
                               final ItemStack stack, final int luck, final int lureSpeed) {
        final FishingHook hook = new FishingHook(player, level, luck, lureSpeed, stack); // 1.21.3 のコンストラクタは竿を受け取る
        final org.bukkit.event.player.PlayerFishEvent event = new org.bukkit.event.player.PlayerFishEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), null, (org.bukkit.entity.FishHook) hook.getBukkitEntity(),
                CraftEquipmentSlot.getHand(hand), org.bukkit.event.player.PlayerFishEvent.State.FISHING);

        if (!event.callEvent()) {
            player.fishing = null;

            return false;
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.FISHING_BOBBER_THROW,
                SoundSource.NEUTRAL, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        Projectile.spawnProjectile(hook, serverLevel, stack);

        return true;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 弓・クロスボウの発射

    public static boolean shootBowListening() {
        return ShifuEvents.listening(org.bukkit.event.entity.EntityShootBowEvent.getHandlerList());
    }

// ItemEvents.shootBow @1.21.3..
    /**
     * EntityShootBowEvent。矢を作って発射方向を付けたあと、世界に足す前(呼ぶ側が作る。
     * createProjectile / shootProjectile は protected なので中でしか呼べない)。
     *
     * @return 続けてよいか(耐久を減らす)。取り消し、または足したあと消えていたら false
     */
    public static boolean shootBow(final ServerLevel level, final LivingEntity shooter, final ItemStack weapon, final ItemStack ammo,
                                   final Projectile projectile, final InteractionHand hand, final float power) {
        final org.bukkit.event.entity.EntityShootBowEvent event = CraftEventFactory.callEntityShootBowEvent(
                shooter, weapon, ammo, projectile, hand, power, true);

        if (event.isCancelled()) {
            event.getProjectile().remove();

            return false;
        }

        if (event.getProjectile() == projectile.getBukkitEntity()) {
            return !Projectile.spawnProjectile(projectile, level, ammo).isRemoved();
        }

        return true;
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ 壊れた入れ物の中身

    public static boolean containerDropListening() {
        return ShifuEvents.listening(org.bukkit.event.entity.EntityDropItemEvent.getHandlerList());
    }

// ItemEvents.containerDrop @1.21.3..
    /** EntityDropItemEvent。入れ物(アイテムエンティティ)が壊れて中身を出すとき、1 つずつ。 */
    public static void containerDrop(final ItemEntity container, final Level level, final ItemStack stack) {
        final ItemEntity dropped = new ItemEntity(level, container.getX(), container.getY(), container.getZ(), stack);
        final org.bukkit.event.entity.EntityDropItemEvent event = new org.bukkit.event.entity.EntityDropItemEvent(
                container.getBukkitEntity(), (org.bukkit.entity.Item) dropped.getBukkitEntity());

        if (event.callEvent()) {
            level.addFreshEntity(dropped);
        }
    }
// @..1.21.1

// @end

    // ------------------------------------------------------------ リード

// ItemEvents.leashHand @1.19.2..
    private static InteractionHand leashHand;
// ItemEvents.leashHandPlayer @1.19.2..
    private static Player leashHandPlayer;

// ItemEvents.leashHand @1.21.3..
    /**
     * 次の {@code LeadItem.bindPlayerMobs} で使った手を置く。vanilla の bindPlayerMobs は手を受け取らない
     * (Paper は引数を足している)。柵を素手で右クリックした経路は context が null で、MAIN_HAND を置く。
     *
     * <p>手は登録があるときだけ引いて置く。差し込み側で {@code context.getHand()} を引数にしていたときは、
     * 登録が無くても手の読み出しとフィールドへの書き込みが毎回あった。
     */
    public static void leashHand(final Player player, final net.minecraft.world.item.context.UseOnContext context) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.hanging.HangingPlaceEvent.getHandlerList())) {
            return;
        }

        leashHand = context != null ? context.getHand() : InteractionHand.MAIN_HAND;
        leashHandPlayer = player;
    }

// ItemEvents.leashHand @1.19.2..1.21.1
    /**
     * 次の {@code LeadItem.bindPlayerMobs} で使った手を置く。vanilla の bindPlayerMobs は手を受け取らない
     * (Paper は引数を足している)。柵を素手で右クリックした経路は context が null で、MAIN_HAND を置く。
     *
     * <p>手は登録があるときだけ引いて置く。差し込み側で {@code context.getHand()} を引数にしていたときは、
     * 登録が無くても手の読み出しとフィールドへの書き込みが毎回あった。
     */
    public static void leashHand(final Player player, final net.minecraft.world.item.context.UseOnContext context) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return;
        }

        leashHand = context != null ? context.getHand() : InteractionHand.MAIN_HAND;
        leashHandPlayer = player;
    }

// ItemEvents.peekLeashHand @1.19.2..
    /**
     * 置かれた手。1 回の bindPlayerMobs で結び目と繋ぐ相手(複数)の両方が読むので消さない。
     * 置いた相手と違うプレイヤー(柵を素手で右クリックした経路)なら MAIN_HAND とみなす。
     */
    private static InteractionHand peekLeashHand(final Player player) {
        return leashHand == null || leashHandPlayer != player ? InteractionHand.MAIN_HAND : leashHand;
    }

// ItemEvents.knotPlace @1.21.3..
    /** HangingPlaceEvent。柵に新しく結び目を作るとき。 */
    public static boolean knotPlace(final LeashFenceKnotEntity knot, final Player player, final Level level, final BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.hanging.HangingPlaceEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.event.hanging.HangingPlaceEvent event = new org.bukkit.event.hanging.HangingPlaceEvent(
                (org.bukkit.entity.Hanging) knot.getBukkitEntity(),
                player != null ? (org.bukkit.entity.Player) player.getBukkitEntity() : null,
                CraftBlock.at(level, pos), org.bukkit.block.BlockFace.SELF, CraftEquipmentSlot.getHand(peekLeashHand(player)));

        return event.callEvent();
    }

// ItemEvents.leash @1.21.6..
    /** PlayerLeashEntityEvent。1 匹ずつ、結び目に繋ぐ前。 */
    public static boolean leash(final Leashable leashable, final Entity holder, final Player player) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        return CraftEventFactory.handlePlayerLeashEntityEvent(leashable, holder, player, peekLeashHand(player));
    }

// ItemEvents.leash @1.21.3..1.21.5
    /** PlayerLeashEntityEvent。1 匹ずつ、結び目に繋ぐ前。 */
    public static boolean leash(final Leashable leashable, final Entity holder, final Player player) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.21.5 の Paper は Entity を受けて、出したイベントを返す(Paper の LeadItem.bindPlayerMobs と同じ判定)
        return !(leashable instanceof final Entity leashed)
            || !CraftEventFactory.callPlayerLeashEntityEvent(leashed, holder, player, peekLeashHand(player)).isCancelled();
    }

// ItemEvents.leash @1.21..1.21.1
    /**
     * PlayerLeashEntityEvent(縄で柵に繋ぐ。1 匹ずつ)。
     * 1.20.6 に Leashable は無いので Mob を受ける。
     */
    public static boolean leash(final net.minecraft.world.entity.Leashable leashable,
                                final net.minecraft.world.entity.Entity holder, final Player player) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.21.1 の Paper は Entity のときだけ出す(LeadItem.bindPlayerMobs の leashable instanceof Entity)
        return !(leashable instanceof final net.minecraft.world.entity.Entity leashed)
            || !CraftEventFactory.callPlayerLeashEntityEvent(leashed, holder, player, peekLeashHand(player)).isCancelled();
    }

// ItemEvents.leash @1.19.2..1.20.6
    /**
     * PlayerLeashEntityEvent(縄で柵に繋ぐ。1 匹ずつ)。
     * 1.20.6 に Leashable は無いので Mob を受ける。
     */
    public static boolean leash(final net.minecraft.world.entity.Mob mob,
                                final net.minecraft.world.entity.Entity holder, final Player player) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callPlayerLeashEntityEvent(mob, holder, player, peekLeashHand(player)).isCancelled();
    }

// ItemEvents.leash @..1.18.2
    /**
     * PlayerLeashEntityEvent(縄で柵に繋ぐ。1 匹ずつ)。
     * 1.18.2 に Leashable は無いので Mob を受ける。
     */
    public static boolean leash(final net.minecraft.world.entity.Mob mob,
                                final net.minecraft.world.entity.Entity holder, final Player player) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.18.2 の callPlayerLeashEntityEvent は手を取らない
        return !CraftEventFactory.callPlayerLeashEntityEvent(mob, holder, player).isCancelled();
    }

// ItemEvents.leash @1.19..1.19.1
    /**
     * PlayerLeashEntityEvent(縄で柵に繋ぐ。1 匹ずつ)。
     * 1.19.1 に Leashable は無いので Mob を受ける。
     */
    public static boolean leash(final net.minecraft.world.entity.Mob mob,
                                final net.minecraft.world.entity.Entity holder, final Player player) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.PlayerLeashEntityEvent.getHandlerList())) {
            return true;
        }

        // 1.19.1 の callPlayerLeashEntityEvent は手を取らない
        return !CraftEventFactory.callPlayerLeashEntityEvent(mob, holder, player).isCancelled();
    }
// @..1.21.1


// @..1.21.1,1.21.4..

    // ------------------------------------------------------------ メイス
// @end

// ItemEvents.smashListening @1.21.4..
    public static boolean smashListening() {
        return ShifuEvents.listening(io.papermc.paper.event.entity.EntityAttemptSmashAttackEvent.getHandlerList());
    }

// ItemEvents.smashAttack @1.21.4..
    /**
     * EntityAttemptSmashAttackEvent。
     *
     * <p>効かないもの: vanilla が打たない場面を {@code Result.ALLOW} で打たせること
     * (vanilla の判定の行は変えられない)。DENY は効く。
     *
     * @return vanilla の判定へ進んでよいか
     */
    public static boolean smashAttack(final ItemStack stack, final LivingEntity target, final LivingEntity attacker, final boolean vanilla) {
        final io.papermc.paper.event.entity.EntityAttemptSmashAttackEvent event = new io.papermc.paper.event.entity.EntityAttemptSmashAttackEvent(
                (org.bukkit.entity.LivingEntity) attacker.getBukkitEntity(), (org.bukkit.entity.LivingEntity) target.getBukkitEntity(),
                CraftItemStack.asBukkitCopy(stack), vanilla);
        event.callEvent();

        return event.getResult() != Event.Result.DENY;
    }
// @..1.21.1


// @end

    // ------------------------------------------------------------ 名札

// ItemEvents.nameEntity @1.21.3..
    /** PlayerNameEntityEvent。名前を書き込む前。登録が無い、またはプレイヤーでなければ null。 */
    public static io.papermc.paper.event.player.PlayerNameEntityEvent nameEntity(final Player player, final LivingEntity target, final Component name) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || !ShifuEvents.listening(io.papermc.paper.event.player.PlayerNameEntityEvent.getHandlerList())) {
            return null;
        }

        final io.papermc.paper.event.player.PlayerNameEntityEvent event = new io.papermc.paper.event.player.PlayerNameEntityEvent(
                serverPlayer.getBukkitEntity(), (org.bukkit.entity.LivingEntity) target.getBukkitEntity(),
                PaperAdventure.asAdventure(name), true);
        event.callEvent();

        return event;
    }


// ItemEvents.applyName @1.16.5..1.21.1
    /** 通った PlayerNameEntityEvent の中身を書き込む(vanilla の 2 文の代わり)。 */
    public static void applyName(final io.papermc.paper.event.player.PlayerNameEntityEvent event) {
        final LivingEntity entity = ((org.bukkit.craftbukkit.entity.CraftLivingEntity) event.getEntity()).getHandle();
        entity.setCustomName(event.getName() != null ? PaperAdventure.asVanilla(event.getName()) : null);

        if (event.isPersistent() && entity instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
    }

// ItemEvents.applyName @1.21.3..
    /** 通った PlayerNameEntityEvent の中身を書き込む(vanilla の 2 文の代わり)。 */
    public static void applyName(final io.papermc.paper.event.player.PlayerNameEntityEvent event) {
        final LivingEntity entity = ((org.bukkit.craftbukkit.entity.CraftLivingEntity) event.getEntity()).getHandle();
        entity.setCustomName(event.getName() != null ? PaperAdventure.asVanilla(event.getName()) : null);

        if (event.isPersistent() && entity instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
    }
// @..1.16.4

// @end

    // ------------------------------------------------------------ 道具の耐久

// ItemEvents.itemDamage @26.3..
    /**
     * PlayerItemDamageEvent。耐久の減りが決まったあと、書き込む前。
     *
     * @return 減らす量。取り消されたら 0(vanilla は 0 なら何もしない)。登録が無ければ damage
     */
    public static int itemDamage(final ItemStack stack, final ServerPlayer player, final int damage, final int original) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemDamageEvent.getHandlerList())) {
            return damage;
        }

        final org.bukkit.event.player.PlayerItemDamageEvent event = new org.bukkit.event.player.PlayerItemDamageEvent(
                player.getBukkitEntity(), CraftItemStack.asBukkitMirror(stack), damage, original);

        return event.callEvent() ? event.getDamage() : 0;
    }

// ItemEvents.itemDamage @1.21.3..26.2
    /**
     * PlayerItemDamageEvent。耐久の減りが決まったあと、書き込む前。
     *
     * @return 減らす量。取り消されたら 0(vanilla は 0 なら何もしない)。登録が無ければ damage
     */
    public static int itemDamage(final ItemStack stack, final ServerPlayer player, final int damage, final int original) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemDamageEvent.getHandlerList())) {
            return damage;
        }

        final org.bukkit.event.player.PlayerItemDamageEvent event = new org.bukkit.event.player.PlayerItemDamageEvent(
                player.getBukkitEntity(), CraftItemStack.asCraftMirror(stack), damage, original);

        return event.callEvent() ? event.getDamage() : 0;
    }

// ItemEvents.itemDamageTo @1.21.3..
    /**
     * PlayerItemDamageEvent({@code hurtWithoutBreaking})。登録があるときだけ呼ばれる。
     *
     * <p>減った後の耐久値を返し、呼ぶ側は vanilla の局所変数に書き戻す。減りを返して呼ぶ側の局所変数に
     * 受けていたときは、公式の {@code hurtWithoutBreaking} にもある int の局所変数が増え、
     * MixinExtras の {@code @Local int} が当たらない。
     *
     * @return 書き込む耐久値。取り消された(減りが 0 になった)ら {@link #CANCELLED}
     */
    public static int itemDamageTo(final ItemStack stack, final ServerPlayer player, final int newDamage, final int original) {
        final int damage = itemDamage(stack, player, newDamage - stack.getDamageValue(), original);

        return damage == 0 ? CANCELLED : Math.min(stack.getDamageValue() + damage, stack.getMaxDamage() - 1);
    }

// ItemEvents.inventoryCreative @1.21.3..
    /**
     * InventoryCreativeEvent。クリエイティブで持ち物の枠に直に入れる(か外へ落とす)直前。
     * 枠の種類の決め方は Paper と同じ(落とすなら OUTSIDE、5〜8 は防具、36 未満は CONTAINER、ほかは QUICKBAR)。
     *
     * <p>読んだ位置(Paper 26.3): paper-server patches/sources/net/minecraft/server/network/ServerGamePacketListenerImpl.java.patch
     *   (handleSetCreativeModeSlot)
     *
     * @return 出したイベント(呼び側がカーソルと結果を読む)
     */
    public static org.bukkit.event.inventory.InventoryCreativeEvent inventoryCreative(
            final net.minecraft.server.level.ServerPlayer player, final int slot, final boolean drop,
            final ItemStack stack) {
        org.bukkit.event.inventory.InventoryType.SlotType type = org.bukkit.event.inventory.InventoryType.SlotType.QUICKBAR;

        if (drop) {
            type = org.bukkit.event.inventory.InventoryType.SlotType.OUTSIDE;
        } else if (slot < 36) {
            type = slot >= 5 && slot < 9
                    ? org.bukkit.event.inventory.InventoryType.SlotType.ARMOR
                    : org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER;
        }

        final org.bukkit.event.inventory.InventoryCreativeEvent event = new org.bukkit.event.inventory.InventoryCreativeEvent(
                player.inventoryMenu.getBukkitView(), type,
                drop ? AbstractContainerMenu.SLOT_CLICKED_OUTSIDE : slot,
                org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(stack));
        event.callEvent();

        return event;
    }

// ItemEvents.inventoryCreativeDenied @1.21.3..
    /** InventoryCreativeEvent が DENY のとき、枠とカーソルを送り直す(Paper と同じ)。 */
    public static void inventoryCreativeDenied(final net.minecraft.server.level.ServerPlayer player, final int slot) {
        if (slot < 0) {
            return;
        }

        player.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(
                player.inventoryMenu.containerId, player.inventoryMenu.incrementStateId(), slot,
                player.inventoryMenu.getSlot(slot).getItem()));
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCursorItemPacket(ItemStack.EMPTY.copy()));
    }

// ItemEvents.tradeSelect @26.1.1..
    /**
     * TradeSelectEvent。取引の一覧で選んだ直後。取り消されたら画面を送り直す。
     *
     * @return 続けてよいか
     */
    public static boolean tradeSelect(final net.minecraft.server.level.ServerPlayer player, final int selection,
                                      final net.minecraft.world.inventory.MerchantMenu menu) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.TradeSelectEvent.getHandlerList())) {
            return true;
        }

        if (org.bukkit.craftbukkit.event.CraftEventFactory.callTradeSelectEvent(selection, menu).isCancelled()) {
            player.containerMenu.sendAllDataToRemote();
            return false;
        }

        return true;
    }

// ItemEvents.lootGenerate @26.1.1..
    /**
     * LootGenerateEvent。入れ物の戦利品を引いた直後、詰める前。
     *
     *
     * @return 詰める並び(プラグインが変えたもの)。取り消されたら渡された並び({@link #lootCancelled} が true)
     */
    public static it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> lootGenerate(
            final net.minecraft.world.Container container, final net.minecraft.world.level.storage.loot.LootTable table,
            final net.minecraft.world.level.storage.loot.LootContext context,
            final it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> items, final boolean plugin) {
        if (!ShifuEvents.listening(org.bukkit.event.world.LootGenerateEvent.getHandlerList())) {
            return items;
        }

        final org.bukkit.event.world.LootGenerateEvent event =
                org.bukkit.craftbukkit.event.CraftEventFactory.callLootGenerateEvent(container, table, context, items, plugin);

        if (event.isCancelled()) {
            lootCancelled = true;
            return items;
        }

        final it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack> loot = new it.unimi.dsi.fastutil.objects.ObjectArrayList<>();

        for (final org.bukkit.inventory.ItemStack one : event.getLoot()) {
            loot.add(org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(one));
        }

        return loot;
    }

// ItemEvents.lootCancelled @26.1.1..
    /** 直前の {@link #lootGenerate} が取り消されたか(読んだら消す)。 */
    public static boolean lootCancelled() {
        final boolean cancelled = lootCancelled;
        lootCancelled = false;
        return cancelled;
    }

// ItemEvents.lootCancelled @26.1.1..
    /** 直前の {@link #lootGenerate} が取り消されたか。 */
    private static boolean lootCancelled;

// ItemEvents.damageItemOwner @1.21.3..
    /** EntityDamageItemEvent に載せる持ち主(プレイヤーでない生き物)。hurtAndBreak の前後で置く。 */
    private static net.minecraft.world.entity.LivingEntity damageItemOwner;

// ItemEvents.damageItemOwner @1.21.3..
    /** 持ち物の持ち主を置く。 */
    public static void damageItemOwner(final net.minecraft.world.entity.LivingEntity owner) {
        damageItemOwner = owner instanceof net.minecraft.server.level.ServerPlayer ? null : owner;
    }

// ItemEvents.entityItemDamage @26.3..
    /**
     * EntityDamageItemEvent。プレイヤーでない生き物の持ち物が傷む直前。
     *
     *
     * @return 傷む量(プラグインが変えたもの)。取り消されたら 0
     */
    public static int entityItemDamage(final ItemStack item, final int amount) {
        final net.minecraft.world.entity.LivingEntity owner = damageItemOwner;

        if (owner == null) {
            return amount;
        }

        final io.papermc.paper.event.entity.EntityDamageItemEvent event = new io.papermc.paper.event.entity.EntityDamageItemEvent(
                owner.getBukkitEntity(), org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitMirror(item), amount);

        return event.callEvent() ? event.getDamage() : 0;
    }

// ItemEvents.entityItemDamage @1.21.3..26.2
    /**
     * EntityDamageItemEvent。プレイヤーでない生き物の持ち物が傷む直前。
     *
     *
     * @return 傷む量(プラグインが変えたもの)。取り消されたら 0
     */
    public static int entityItemDamage(final ItemStack item, final int amount) {
        final net.minecraft.world.entity.LivingEntity owner = damageItemOwner;

        if (owner == null) {
            return amount;
        }

        final io.papermc.paper.event.entity.EntityDamageItemEvent event = new io.papermc.paper.event.entity.EntityDamageItemEvent(
                owner.getBukkitEntity(), org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item), amount);

        return event.callEvent() ? event.getDamage() : 0;
    }

// ItemEvents.crafterPreview @26.3..
    /**
     * PrepareItemCraftEvent(オートクラフターの画面の見本)。結果のマスに置く前。修理のレシピかどうかは、vanilla と同じく
     * CrafterBlock.getPotentialResults で引き直して見る(レシピの控えから引くので重くない)。
     *
     * @return 置く結果(プラグインが変えたらその物)
     */
    public static ItemStack crafterPreview(final AbstractContainerMenu menu, final net.minecraft.world.inventory.CraftingContainer container,
                                           final net.minecraft.world.Container resultContainer,
                                           final net.minecraft.server.level.ServerLevel level,
                                           final net.minecraft.world.item.crafting.CraftingInput input, final ItemStack result,
                                           final Player player) {
        final boolean repair = net.minecraft.world.level.block.CrafterBlock.getPotentialResults(level, input)
                .map(net.minecraft.world.item.crafting.RecipeHolder::value)
                .orElse(null) instanceof net.minecraft.world.item.crafting.RepairItemRecipe;

        return CraftEventFactory.callPreCraftEvent(container, resultContainer, result, view(menu, player), repair);
    }


// ItemEvents.dyeWool @1.17.1..1.21.1
    /**
     * SheepDyeWoolEvent。色を書き込む前。
     *
     * @return 使う色。取り消されたら null。登録が無ければ color
     */
    public static net.minecraft.world.item.DyeColor dyeWool(final net.minecraft.world.entity.animal.Sheep sheep,
                                                            final net.minecraft.world.entity.player.Player player,
                                                            final net.minecraft.world.item.DyeColor color) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.SheepDyeWoolEvent.getHandlerList())) {
            return color;
        }

        final org.bukkit.event.entity.SheepDyeWoolEvent event = new org.bukkit.event.entity.SheepDyeWoolEvent(
                (org.bukkit.entity.Sheep) sheep.getBukkitEntity(),
                org.bukkit.DyeColor.getByWoolData((byte) color.getId()),
                (org.bukkit.entity.Player) player.getBukkitEntity());

        if (!event.callEvent()) {
            return null;
        }

        return net.minecraft.world.item.DyeColor.byId(event.getColor().getWoolData());
    }


// ItemEvents.dyeWool @..1.17
    /**
     * SheepDyeWoolEvent。色を書き込む前。
     *
     * @return 使う色。取り消されたら null。登録が無ければ color
     */
    public static net.minecraft.world.item.DyeColor dyeWool(final net.minecraft.world.entity.animal.Sheep sheep,
                                                            final net.minecraft.world.entity.player.Player player,
                                                            final net.minecraft.world.item.DyeColor color) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.SheepDyeWoolEvent.getHandlerList())) {
            return color;
        }

        final org.bukkit.event.entity.SheepDyeWoolEvent event = new org.bukkit.event.entity.SheepDyeWoolEvent(
                (org.bukkit.entity.Sheep) sheep.getBukkitEntity(),
                org.bukkit.DyeColor.getByWoolData((byte) color.getId()));

        if (!event.callEvent()) {
            return null;
        }

        return net.minecraft.world.item.DyeColor.byId(event.getColor().getWoolData());
    }

// ItemEvents.itemBreak @1.21..1.21.1
    /**
     * PlayerItemBreakEvent。壊れた合図を送る直前。持ち主がプレイヤーのときだけ。
     * 1.21 から重なった道具も壊れる処理を通る。Paper 1.21.1 と同じく 1 個のときだけ出す
     * (読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/world/item/ItemStack.java:706)。
     */
    public static void itemBreak(final net.minecraft.world.entity.LivingEntity entity, final ItemStack stack) {
        if (stack.getCount() != 1
                || !(entity instanceof net.minecraft.server.level.ServerPlayer player)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerItemBreakEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerItemBreakEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }

// ItemEvents.itemBreak @..1.20.6
    /**
     * PlayerItemBreakEvent。壊れた合図を送る直前。持ち主がプレイヤーのときだけ。
     */
    public static void itemBreak(final net.minecraft.world.entity.LivingEntity entity, final ItemStack stack) {
        if (!(entity instanceof net.minecraft.server.level.ServerPlayer player)
                || !ShifuEvents.listening(org.bukkit.event.player.PlayerItemBreakEvent.getHandlerList())) {
            return;
        }

        new org.bukkit.event.player.PlayerItemBreakEvent(
                player.getBukkitEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }


// ItemEvents.itemMend @1.21..1.21.1
    /**
     * PlayerItemMendEvent。修繕で直す量が決まった直後。
     *
     * @return 直す量。取り消されたら -1
     */
    public static int itemMend(final Player player, final ExperienceOrb orb, final ItemStack item,
                               final net.minecraft.world.entity.EquipmentSlot slot, final int repair, final int consumedExperience) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemMendEvent.getHandlerList())) {
            return repair;
        }

        final org.bukkit.event.player.PlayerItemMendEvent event =
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerItemMendEvent(
                        player, orb, item, slot, repair, consumedExperience);

        return event.isCancelled() ? -1 : event.getRepairAmount();
    }


// ItemEvents.itemMend @1.19.4..1.20.6
    /**
     * PlayerItemMendEvent。修繕で直す量が決まった直後。
     *
     * @return 直す量。取り消されたら -1
     */
    public static int itemMend(final Player player, final ExperienceOrb orb, final ItemStack item,
                               final net.minecraft.world.entity.EquipmentSlot slot, final int repair) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemMendEvent.getHandlerList())) {
            return repair;
        }

        final org.bukkit.event.player.PlayerItemMendEvent event =
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerItemMendEvent(
                        player, orb, item, slot, repair, orb::durabilityToXp);

        return event.isCancelled() ? -1 : event.getRepairAmount();
    }


// ItemEvents.itemMend @1.19.2..1.19.3
    /**
     * PlayerItemMendEvent。修繕で直す量が決まった直後。
     *
     * @return 直す量。取り消されたら -1
     */
    public static int itemMend(final Player player, final ExperienceOrb orb, final ItemStack item,
                               final net.minecraft.world.entity.EquipmentSlot slot, final int repair) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemMendEvent.getHandlerList())) {
            return repair;
        }

        final org.bukkit.event.player.PlayerItemMendEvent event =
                // 1.19.3 の callPlayerItemMendEvent は耐久 → 経験値の変換を取らない
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerItemMendEvent(
                        player, orb, item, slot, repair);

        return event.isCancelled() ? -1 : event.getRepairAmount();
    }


// ItemEvents.itemMend @..1.19.1
    /**
     * PlayerItemMendEvent。修繕で直す量が決まった直後。
     *
     * @return 直す量。取り消されたら -1
     */
    public static int itemMend(final Player player, final ExperienceOrb orb, final ItemStack item,
                               final net.minecraft.world.entity.EquipmentSlot slot, final int repair) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerItemMendEvent.getHandlerList())) {
            return repair;
        }

        final org.bukkit.event.player.PlayerItemMendEvent event =
                // callPlayerItemMendEvent は枠も耐久 → 経験値の変換も取らない
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerItemMendEvent(
                        player, orb, item, repair);

        return event.isCancelled() ? -1 : event.getRepairAmount();
    }

// ItemEvents.playerPickup @1.17..1.21.1
    /**
     * 落ちている物をプレイヤーが拾うとき。PlayerAttemptPickupItemEvent と、
     * 拾える分があれば PlayerPickupItemEvent と EntityPickupItemEvent。
     *
     * <p>Paper は拾える分だけに数を書き換えてから拾わせる。vanilla の行を
     * 変えずには入らないので、<b>数の分割はしていない。</b>出すのと取り消しだけ。
     *
     * @return 拾ってよいか
     */
    public static boolean playerPickup(final Player player, final ItemEntity item, final ItemStack stack,
                                       final int pickupDelay) {
        if (pickupDelay > 0) {
            return true;
        }

        final int count = stack.getCount();
        final int remaining = count - player.getInventory().canHold(stack);
        final org.bukkit.entity.Player bukkitPlayer = (org.bukkit.entity.Player) player.getBukkitEntity();
        final org.bukkit.entity.Item bukkitItem = (org.bukkit.entity.Item) item.getBukkitEntity();

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerAttemptPickupItemEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerAttemptPickupItemEvent attempt =
                    new org.bukkit.event.player.PlayerAttemptPickupItemEvent(bukkitPlayer, bukkitItem, remaining);

            if (!attempt.callEvent()) {
                if (attempt.getFlyAtPlayer()) {
                    player.take(item, count);
                }

                return false;
            }
        }

        if (remaining >= count) {
            return true;
        }

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerPickupItemEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerPickupItemEvent legacy =
                    new org.bukkit.event.player.PlayerPickupItemEvent(bukkitPlayer, bukkitItem, remaining);
            legacy.setCancelled(!bukkitPlayer.getCanPickupItems());

            if (!legacy.callEvent()) {
                if (legacy.getFlyAtPlayer()) {
                    player.take(item, count);
                }

                return false;
            }
        }

        if (ShifuEvents.listening(org.bukkit.event.entity.EntityPickupItemEvent.getHandlerList())) {
            final org.bukkit.event.entity.EntityPickupItemEvent modern =
                    new org.bukkit.event.entity.EntityPickupItemEvent(bukkitPlayer, bukkitItem, remaining);
            modern.setCancelled(!bukkitPlayer.getCanPickupItems());

            if (!modern.callEvent()) {
                return false;
            }
        }

        return true;
    }

// ItemEvents.playerPickup @..1.16.5
    /**
     * 落ちている物をプレイヤーが拾うとき。PlayerAttemptPickupItemEvent と、
     * 拾える分があれば PlayerPickupItemEvent と EntityPickupItemEvent。
     *
     * <p>Paper は拾える分だけに数を書き換えてから拾わせる。vanilla の行を
     * 変えずには入らないので、<b>数の分割はしていない。</b>出すのと取り消しだけ。
     *
     * @return 拾ってよいか
     */
    public static boolean playerPickup(final Player player, final ItemEntity item, final ItemStack stack,
                                       final int pickupDelay) {
        if (pickupDelay > 0) {
            return true;
        }

        final int count = stack.getCount();
        final int remaining = count - player.inventory.canHold(stack);
        final org.bukkit.entity.Player bukkitPlayer = (org.bukkit.entity.Player) player.getBukkitEntity();
        final org.bukkit.entity.Item bukkitItem = (org.bukkit.entity.Item) item.getBukkitEntity();

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerAttemptPickupItemEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerAttemptPickupItemEvent attempt =
                    new org.bukkit.event.player.PlayerAttemptPickupItemEvent(bukkitPlayer, bukkitItem, remaining);

            if (!attempt.callEvent()) {
                if (attempt.getFlyAtPlayer()) {
                    player.take(item, count);
                }

                return false;
            }
        }

        if (remaining >= count) {
            return true;
        }

        if (ShifuEvents.listening(org.bukkit.event.player.PlayerPickupItemEvent.getHandlerList())) {
            final org.bukkit.event.player.PlayerPickupItemEvent legacy =
                    new org.bukkit.event.player.PlayerPickupItemEvent(bukkitPlayer, bukkitItem, remaining);
            legacy.setCancelled(!bukkitPlayer.getCanPickupItems());

            if (!legacy.callEvent()) {
                if (legacy.getFlyAtPlayer()) {
                    player.take(item, count);
                }

                return false;
            }
        }

        if (ShifuEvents.listening(org.bukkit.event.entity.EntityPickupItemEvent.getHandlerList())) {
            final org.bukkit.event.entity.EntityPickupItemEvent modern =
                    new org.bukkit.event.entity.EntityPickupItemEvent(bukkitPlayer, bukkitItem, remaining);
            modern.setCancelled(!bukkitPlayer.getCanPickupItems());

            if (!modern.callEvent()) {
                return false;
            }
        }

        return true;
    }


// ItemEvents.shootBow @1.16.2..1.21.1
    /**
     * EntityShootBowEvent。矢を世界に置く直前。
     *
     * <p>Paper は耐久の減りをイベントのあとに移している。vanilla は先に減らすので、
     * <b>取り消しても耐久は戻らない。</b>差し替えた矢({@code setProjectile})も使っていない。
     */
    public static boolean shootBow(final net.minecraft.world.entity.LivingEntity shooter, final ItemStack bow,
                                   final ItemStack arrow, final Projectile projectile,
                                   final InteractionHand hand, final float speed) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityShootBowEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityShootBowEvent(
                shooter, bow, arrow, projectile, hand, speed, true).isCancelled();
    }


// ItemEvents.shootBow @..1.15.2
    /**
     * EntityShootBowEvent。矢を世界に置く直前。
     *
     * <p>Paper は耐久の減りをイベントのあとに移している。vanilla は先に減らすので、
     * <b>取り消しても耐久は戻らない。</b>差し替えた矢({@code setProjectile})も使っていない。
     */
    public static boolean shootBow(final net.minecraft.world.entity.LivingEntity shooter, final ItemStack bow,
                                   final ItemStack arrow, final Projectile projectile,
                                   final InteractionHand hand, final float speed) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityShootBowEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityShootBowEvent(
                shooter, bow, arrow, projectile, speed).isCancelled();
    }


// ItemEvents.shootBow @1.16.1
    /**
     * EntityShootBowEvent。矢を世界に置く直前。
     *
     * <p>Paper は耐久の減りをイベントのあとに移している。vanilla は先に減らすので、
     * <b>取り消しても耐久は戻らない。</b>差し替えた矢({@code setProjectile})も使っていない。
     */
    public static boolean shootBow(final net.minecraft.world.entity.LivingEntity shooter, final ItemStack bow,
                                   final ItemStack arrow, final Projectile projectile,
                                   final InteractionHand hand, final float speed) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityShootBowEvent.getHandlerList())) {
            return true;
        }

        // 1.16.1 の callEntityShootBowEvent は手と「矢を使うか」を取らない
        return !org.bukkit.craftbukkit.event.CraftEventFactory.callEntityShootBowEvent(
                shooter, bow, arrow, projectile, speed).isCancelled();
    }


// ItemEvents.loadCrossbowListening @1.16.4..1.21.1
    /** EntityLoadCrossbowEvent に登録があるか。 */
    public static boolean loadCrossbowListening() {
        return ShifuEvents.listening(io.papermc.paper.event.entity.EntityLoadCrossbowEvent.getHandlerList());
    }

// ItemEvents.loadCrossbow @1.19.2..1.21.1
    /**
     * EntityLoadCrossbowEvent。クロスボウに矢を込める直前。
     *
     * <p>{@code shouldConsumeItem} は vanilla の {@code tryLoadProjectiles} が
     * 常に矢を消すので使っていない。
     */
    public static boolean loadCrossbow(final net.minecraft.world.entity.LivingEntity user, final ItemStack crossbow) {
        return new io.papermc.paper.event.entity.EntityLoadCrossbowEvent(user.getBukkitLivingEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(crossbow),
                org.bukkit.craftbukkit.CraftEquipmentSlot.getHand(user.getUsedItemHand())).callEvent();
    }

// ItemEvents.loadCrossbow @1.16.4..1.19.1
    /**
     * EntityLoadCrossbowEvent。クロスボウに矢を込める直前。
     *
     * <p>{@code shouldConsumeItem} は vanilla の {@code tryLoadProjectiles} が
     * 常に矢を消すので使っていない。
     */
    public static boolean loadCrossbow(final net.minecraft.world.entity.LivingEntity user, final ItemStack crossbow) {
        return new io.papermc.paper.event.entity.EntityLoadCrossbowEvent(user.getBukkitLivingEntity(),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(crossbow),
                ShifuEvents.hand(user.getUsedItemHand())).callEvent();
    }



// ItemEvents.tradeSelect @..1.15.2
    /** TradeSelectEvent。取引を選んだ直前。 */
    public static boolean tradeSelect(final net.minecraft.server.level.ServerPlayer player, final int index,
                                      final net.minecraft.world.inventory.MerchantMenu menu) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.TradeSelectEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callTradeSelectEvent(player, index, menu)
                .isCancelled();
    }


// ItemEvents.tradeSelect @1.16.1..1.21.1
    /** TradeSelectEvent。取引を選んだ直前。 */
    public static boolean tradeSelect(final net.minecraft.server.level.ServerPlayer player, final int index,
                                      final net.minecraft.world.inventory.MerchantMenu menu) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.TradeSelectEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callTradeSelectEvent(player, index, menu)
                .isCancelled();
    }

// ItemEvents.stonecutterSelect @1.20.2..1.21.1
    /** PlayerStonecutterRecipeSelectEvent。石切台のレシピを選んだ直前。 */
    public static boolean stonecutterSelect(final net.minecraft.world.entity.player.Player player,
                                            final net.minecraft.world.inventory.StonecutterMenu menu,
                                            final net.minecraft.world.item.crafting.RecipeHolder<
                                                    net.minecraft.world.item.crafting.StonecutterRecipe> recipe) {
        if (!ShifuEvents.listening(
                io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent.getHandlerList())) {
            return true;
        }

        final boolean allowed = new io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.inventory.StonecutterInventory) menu.getBukkitView().getTopInventory(),
                (org.bukkit.inventory.StonecuttingRecipe) recipe.toBukkitRecipe()).callEvent();

        if (!allowed) {
            player.containerMenu.sendAllDataToRemote();
        }

        return allowed;
    }

// ItemEvents.stonecutterSelect @1.17..1.20.1
    /** PlayerStonecutterRecipeSelectEvent。石切台のレシピを選んだ直前。 */
    public static boolean stonecutterSelect(final net.minecraft.world.entity.player.Player player,
                                            final net.minecraft.world.inventory.StonecutterMenu menu,
                                            final net.minecraft.world.item.crafting.StonecutterRecipe recipe) {
        if (!ShifuEvents.listening(
                io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent.getHandlerList())) {
            return true;
        }

        final boolean allowed = new io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.inventory.StonecutterInventory) menu.getBukkitView().getTopInventory(),
                (org.bukkit.inventory.StonecuttingRecipe) recipe.toBukkitRecipe()).callEvent();

        if (!allowed) {
            player.containerMenu.sendAllDataToRemote();
        }

        return allowed;
    }

// ItemEvents.stonecutterSelect @1.16.5
    /** PlayerStonecutterRecipeSelectEvent。石切台のレシピを選んだ直前。 */
    public static boolean stonecutterSelect(final net.minecraft.world.entity.player.Player player,
                                            final net.minecraft.world.inventory.StonecutterMenu menu,
                                            final net.minecraft.world.item.crafting.StonecutterRecipe recipe) {
        if (!ShifuEvents.listening(
                io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent.getHandlerList())) {
            return true;
        }

        final boolean allowed = new io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.inventory.StonecutterInventory) menu.getBukkitView().getTopInventory(),
                (org.bukkit.inventory.StonecuttingRecipe) recipe.toBukkitRecipe()).callEvent();

        if (!allowed) {
            ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();
        }

        return allowed;
    }

// ItemEvents.loomSelect @1.20.5..1.21.1
    /** PlayerLoomPatternSelectEvent。機織り機の模様を選んだ直前。 */
    public static boolean loomSelect(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.inventory.LoomMenu menu,
                                     final net.minecraft.core.Holder<
                                             net.minecraft.world.level.block.entity.BannerPattern> pattern) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLoomPatternSelectEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.banner.PatternType type =
                org.bukkit.craftbukkit.block.banner.CraftPatternType.minecraftHolderToBukkit(pattern);
        final boolean allowed = new io.papermc.paper.event.player.PlayerLoomPatternSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.craftbukkit.inventory.CraftInventoryLoom) menu.getBukkitView().getTopInventory(),
                type).callEvent();

        if (!allowed) {
            player.containerMenu.sendAllDataToRemote();
        }

        return allowed;
    }

// ItemEvents.loomSelect @1.19..1.19.4
    /**
     * PlayerLoomPatternSelectEvent。機織り機の模様を選んだ直前。
     *
     */
    public static boolean loomSelect(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.inventory.LoomMenu menu,
                                     final net.minecraft.core.Holder<
                                             net.minecraft.world.level.block.entity.BannerPattern> pattern) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLoomPatternSelectEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.banner.PatternType type =
                org.bukkit.block.banner.PatternType.getByIdentifier(pattern.value().getHashname());
        final boolean allowed = new io.papermc.paper.event.player.PlayerLoomPatternSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.craftbukkit.inventory.CraftInventoryLoom) menu.getBukkitView().getTopInventory(),
                type).callEvent();

        if (!allowed) {
            player.containerMenu.sendAllDataToRemote();
        }

        return allowed;
    }

// ItemEvents.loomSelect @1.20..1.20.4
    /** PlayerLoomPatternSelectEvent。機織り機の模様を選んだ直前。 */
    public static boolean loomSelect(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.inventory.LoomMenu menu,
                                     final net.minecraft.core.Holder<
                                             net.minecraft.world.level.block.entity.BannerPattern> pattern) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLoomPatternSelectEvent.getHandlerList())) {
            return true;
        }

        // 1.20.4 の PatternType は enum で、Paper も模様の hashname から引く
        // (読んだ位置: Paper-Server HEAD:src/main/java/net/minecraft/world/inventory/LoomMenu.java:180)
        final org.bukkit.block.banner.PatternType type =
                org.bukkit.block.banner.PatternType.getByIdentifier(pattern.value().getHashname());
        final boolean allowed = new io.papermc.paper.event.player.PlayerLoomPatternSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.craftbukkit.inventory.CraftInventoryLoom) menu.getBukkitView().getTopInventory(),
                type).callEvent();

        if (!allowed) {
            player.containerMenu.sendAllDataToRemote();
        }

        return allowed;
    }

// ItemEvents.loomSelect @1.17..1.18.2
    /**
     * PlayerLoomPatternSelectEvent。機織り機の模様を選んだ直前。
     *
     */
    public static boolean loomSelect(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.inventory.LoomMenu menu,
                                     final net.minecraft.world.level.block.entity.BannerPattern pattern) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLoomPatternSelectEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.banner.PatternType type =
                org.bukkit.block.banner.PatternType.getByIdentifier(pattern.getHashname());
        final boolean allowed = new io.papermc.paper.event.player.PlayerLoomPatternSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.craftbukkit.inventory.CraftInventoryLoom) menu.getBukkitView().getTopInventory(),
                type).callEvent();

        if (!allowed) {
            player.containerMenu.sendAllDataToRemote();
        }

        return allowed;
    }

// ItemEvents.loomSelect @1.16.4..1.16.5
    /**
     * PlayerLoomPatternSelectEvent。機織り機の模様を選んだ直前。
     *
     */
    public static boolean loomSelect(final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.inventory.LoomMenu menu,
                                     final net.minecraft.world.level.block.entity.BannerPattern pattern) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLoomPatternSelectEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.banner.PatternType type =
                org.bukkit.block.banner.PatternType.getByIdentifier(pattern.getHashname());
        final boolean allowed = new io.papermc.paper.event.player.PlayerLoomPatternSelectEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(),
                (org.bukkit.craftbukkit.inventory.CraftInventoryLoom) menu.getBukkitView().getTopInventory(),
                type).callEvent();

        if (!allowed) {
            ((org.bukkit.entity.Player) player.getBukkitEntity()).updateInventory();
        }

        return allowed;
    }


// ItemEvents.prepareCraft @1.20.2..1.21.1
    /**
     * PrepareItemCraftEvent。作業台の結果が決まった直後。
     *
     *
     * @return 結果のアイテム。プラグインが差し替えたらそれ
     */
    public static ItemStack prepareCraft(final AbstractContainerMenu menu, final Player player, final ItemStack result,
                                     final java.util.Optional<?> recipe) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareItemCraftEvent.getHandlerList())) {
            return result;
        }

        final org.bukkit.inventory.InventoryView view = view(menu, player);

        if (view == null || !(view.getTopInventory() instanceof org.bukkit.inventory.CraftingInventory inventory)) {
            return result;
        }

        inventory.setResult(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(result));
        // Paper と同じく、修理のレシピのときだけ isRepair を立てる
        final boolean repair = recipe.orElse(null) instanceof net.minecraft.world.item.crafting.RecipeHolder<?> holder
                && holder.value() instanceof net.minecraft.world.item.crafting.RepairItemRecipe;
        new org.bukkit.event.inventory.PrepareItemCraftEvent(inventory, view, repair).callEvent();

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(inventory.getResult());
    }


// ItemEvents.prepareCraft @1.17..1.20.1
    /**
     * PrepareItemCraftEvent。作業台の結果が決まった直後。
     *
     *
     * @return 結果のアイテム。プラグインが差し替えたらそれ
     */
    public static ItemStack prepareCraft(final AbstractContainerMenu menu, final Player player, final ItemStack result,
                                     final java.util.Optional<?> recipe) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareItemCraftEvent.getHandlerList())) {
            return result;
        }

        final org.bukkit.inventory.InventoryView view = view(menu, player);

        if (view == null || !(view.getTopInventory() instanceof org.bukkit.inventory.CraftingInventory inventory)) {
            return result;
        }

        inventory.setResult(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(result));
        // Paper と同じく、修理のレシピのときだけ isRepair を立てる
        final boolean repair = recipe.orElse(null) instanceof net.minecraft.world.item.crafting.RepairItemRecipe;
        new org.bukkit.event.inventory.PrepareItemCraftEvent(inventory, view, repair).callEvent();

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(inventory.getResult());
    }


// ItemEvents.prepareCraft @..1.15.2,1.16.4..1.16.5
    /**
     * PrepareItemCraftEvent。作業台の結果が決まった直後。
     *
     * @return 結果のアイテム。プラグインが差し替えたらそれ
     */
    public static ItemStack prepareCraft(final AbstractContainerMenu menu, final Player player, final ItemStack result) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareItemCraftEvent.getHandlerList())) {
            return result;
        }

        final org.bukkit.inventory.InventoryView view = view(menu, player);

        if (view == null || !(view.getTopInventory() instanceof org.bukkit.inventory.CraftingInventory inventory)) {
            return result;
        }

        inventory.setResult(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(result));
        new org.bukkit.event.inventory.PrepareItemCraftEvent(inventory, view, false).callEvent();

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(inventory.getResult());
    }

// ItemEvents.prepareCraft @1.16.1..1.16.3
    /**
     * PrepareItemCraftEvent。作業台の結果が決まった直後。
     *
     * @return 結果のアイテム。プラグインが差し替えたらそれ
     */
    public static ItemStack prepareCraft(final AbstractContainerMenu menu, final Player player, final ItemStack result) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareItemCraftEvent.getHandlerList())) {
            return result;
        }

        final org.bukkit.inventory.InventoryView view = view(menu, player);

        if (view == null || !(view.getTopInventory() instanceof org.bukkit.inventory.CraftingInventory inventory)) {
            return result;
        }

        inventory.setResult(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(result));
        new org.bukkit.event.inventory.PrepareItemCraftEvent(inventory, view, false).callEvent();

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(inventory.getResult());
    }


// ItemEvents.enchantItem @1.21..1.21.1
    /**
     * EnchantItemEvent。エンチャントを付ける直前。
     *
     * <p>Paper はプラグインが差し替えた付与内容と経験値の量を使う。vanilla の
     * 行はその場で決めた並びをそのまま使うので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean enchantItem(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.item.ItemStack item,
                                      final java.util.List<net.minecraft.world.item.enchantment.EnchantmentInstance> list,
                                      final int cost, final int button, final int clueId, final int clueLevel,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(org.bukkit.event.enchantment.EnchantItemEvent.getHandlerList())) {
            return true;
        }

        final java.util.Map<org.bukkit.enchantments.Enchantment, Integer> enchants = new java.util.LinkedHashMap<>();

        for (final net.minecraft.world.item.enchantment.EnchantmentInstance one : list) {
            enchants.put(org.bukkit.craftbukkit.enchantments.CraftEnchantment.minecraftHolderToBukkit(one.enchantment),
                    one.level);
        }

        final org.bukkit.enchantments.Enchantment hint = clueId >= 0
                // 1.21 からエンチャントは登録の Holder。Paper 1.21.1 と同じく登録の番号から引く
                ? org.bukkit.craftbukkit.enchantments.CraftEnchantment.minecraftHolderToBukkit(
                        level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).asHolderIdMap().byId(clueId))
                : null;

        return new org.bukkit.event.enchantment.EnchantItemEvent(serverPlayer.getBukkitEntity(),
                menu.getBukkitView(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item),
                cost, enchants, hint, clueLevel, button).callEvent();
    }


// ItemEvents.enchantItem @1.20.4..1.20.6
    /**
     * EnchantItemEvent。エンチャントを付ける直前。
     *
     * <p>Paper はプラグインが差し替えた付与内容と経験値の量を使う。vanilla の
     * 行はその場で決めた並びをそのまま使うので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean enchantItem(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.item.ItemStack item,
                                      final java.util.List<net.minecraft.world.item.enchantment.EnchantmentInstance> list,
                                      final int cost, final int button, final int clueId, final int clueLevel,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(org.bukkit.event.enchantment.EnchantItemEvent.getHandlerList())) {
            return true;
        }

        final java.util.Map<org.bukkit.enchantments.Enchantment, Integer> enchants = new java.util.LinkedHashMap<>();

        for (final net.minecraft.world.item.enchantment.EnchantmentInstance one : list) {
            enchants.put(org.bukkit.craftbukkit.enchantments.CraftEnchantment.minecraftToBukkit(one.enchantment),
                    one.level);
        }

        final org.bukkit.enchantments.Enchantment hint = clueId >= 0
                ? org.bukkit.craftbukkit.enchantments.CraftEnchantment.minecraftToBukkit(
                        net.minecraft.world.item.enchantment.Enchantment.byId(clueId))
                : null;

        return new org.bukkit.event.enchantment.EnchantItemEvent(serverPlayer.getBukkitEntity(),
                menu.getBukkitView(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item),
                cost, enchants, hint, clueLevel, button).callEvent();
    }


// ItemEvents.enchantItem @1.20..1.20.2
    /**
     * EnchantItemEvent。エンチャントを付ける直前。
     *
     * <p>Paper はプラグインが差し替えた付与内容と経験値の量を使う。vanilla の
     * 行はその場で決めた並びをそのまま使うので、<b>渡しているのは取り消しだけ。</b>
     */
    public static boolean enchantItem(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.item.ItemStack item,
                                      final java.util.List<net.minecraft.world.item.enchantment.EnchantmentInstance> list,
                                      final int cost, final int button, final int clueId, final int clueLevel,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(org.bukkit.event.enchantment.EnchantItemEvent.getHandlerList())) {
            return true;
        }

        final java.util.Map<org.bukkit.enchantments.Enchantment, Integer> enchants = new java.util.LinkedHashMap<>();

        for (final net.minecraft.world.item.enchantment.EnchantmentInstance one : list) {
            enchants.put(bukkitEnchantment(one.enchantment),
                    one.level);
        }

        final org.bukkit.enchantments.Enchantment hint = clueId >= 0
                ? bukkitEnchantment(
                        net.minecraft.world.item.enchantment.Enchantment.byId(clueId))
                : null;

        return new org.bukkit.event.enchantment.EnchantItemEvent(serverPlayer.getBukkitEntity(),
                menu.getBukkitView(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item),
                cost, enchants, hint, clueLevel, button).callEvent();
    }


// ItemEvents.prepareEnchant @1.21..1.21.1
    /**
     * PrepareItemEnchantEvent。3 つの候補が決まった直後。
     *
     * <p>プラグインが直した候補({@code EnchantmentOffer})の必要レベルは
     * {@code costs} に書き戻す。取り消されたら候補を全部消す。
     * 付ける中身({@code enchantClue} / {@code levelClue})は vanilla が
     * 付与のときに引き直すので、書き戻していない。
     */
    public static void prepareEnchant(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.item.ItemStack item,
                                      final int[] costs, final int[] enchantClue, final int[] levelClue,
                                      final int bookshelves,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.PrepareItemEnchantEvent.getHandlerList())) {
            return;
        }

        if (!(menu.getBukkitView().getPlayer() instanceof org.bukkit.entity.Player player)) {
            return;
        }

        final org.bukkit.enchantments.EnchantmentOffer[] offers = new org.bukkit.enchantments.EnchantmentOffer[3];

        for (int i = 0; i < 3; i++) {
            final org.bukkit.enchantments.Enchantment enchantment = enchantClue[i] >= 0
                    ? org.bukkit.craftbukkit.enchantments.CraftEnchantment.minecraftHolderToBukkit(
                            level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).asHolderIdMap().byId(enchantClue[i]))
                    : null;
            offers[i] = enchantment != null
                    ? new org.bukkit.enchantments.EnchantmentOffer(enchantment, levelClue[i], costs[i]) : null;
        }

        final org.bukkit.event.enchantment.PrepareItemEnchantEvent event =
                new org.bukkit.event.enchantment.PrepareItemEnchantEvent(player, menu.getBukkitView(),
                        org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item), offers, bookshelves);
        event.setCancelled(!item.isEnchantable());
        event.callEvent();

        for (int i = 0; i < 3; i++) {
            if (event.isCancelled()) {
                costs[i] = 0;
                enchantClue[i] = -1;
                levelClue[i] = -1;
            } else if (event.getOffers()[i] != null) {
                costs[i] = event.getOffers()[i].getCost();
            }
        }
    }


// ItemEvents.prepareEnchant @1.20.4..1.20.6
    /**
     * PrepareItemEnchantEvent。3 つの候補が決まった直後。
     *
     * <p>プラグインが直した候補({@code EnchantmentOffer})の必要レベルは
     * {@code costs} に書き戻す。取り消されたら候補を全部消す。
     * 付ける中身({@code enchantClue} / {@code levelClue})は vanilla が
     * 付与のときに引き直すので、書き戻していない。
     */
    public static void prepareEnchant(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.item.ItemStack item,
                                      final int[] costs, final int[] enchantClue, final int[] levelClue,
                                      final int bookshelves,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.PrepareItemEnchantEvent.getHandlerList())) {
            return;
        }

        if (!(menu.getBukkitView().getPlayer() instanceof org.bukkit.entity.Player player)) {
            return;
        }

        final org.bukkit.enchantments.EnchantmentOffer[] offers = new org.bukkit.enchantments.EnchantmentOffer[3];

        for (int i = 0; i < 3; i++) {
            final org.bukkit.enchantments.Enchantment enchantment = enchantClue[i] >= 0
                    ? org.bukkit.craftbukkit.enchantments.CraftEnchantment.minecraftToBukkit(
                            net.minecraft.world.item.enchantment.Enchantment.byId(enchantClue[i]))
                    : null;
            offers[i] = enchantment != null
                    ? new org.bukkit.enchantments.EnchantmentOffer(enchantment, levelClue[i], costs[i]) : null;
        }

        final org.bukkit.event.enchantment.PrepareItemEnchantEvent event =
                new org.bukkit.event.enchantment.PrepareItemEnchantEvent(player, menu.getBukkitView(),
                        org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item), offers, bookshelves);
        event.setCancelled(!item.isEnchantable());
        event.callEvent();

        for (int i = 0; i < 3; i++) {
            if (event.isCancelled()) {
                costs[i] = 0;
                enchantClue[i] = -1;
                levelClue[i] = -1;
            } else if (event.getOffers()[i] != null) {
                costs[i] = event.getOffers()[i].getCost();
            }
        }
    }


// ItemEvents.prepareEnchant @1.20..1.20.2
    /**
     * PrepareItemEnchantEvent。3 つの候補が決まった直後。
     *
     * <p>プラグインが直した候補({@code EnchantmentOffer})の必要レベルは
     * {@code costs} に書き戻す。取り消されたら候補を全部消す。
     * 付ける中身({@code enchantClue} / {@code levelClue})は vanilla が
     * 付与のときに引き直すので、書き戻していない。
     */
    public static void prepareEnchant(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.item.ItemStack item,
                                      final int[] costs, final int[] enchantClue, final int[] levelClue,
                                      final int bookshelves,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.PrepareItemEnchantEvent.getHandlerList())) {
            return;
        }

        if (!(menu.getBukkitView().getPlayer() instanceof org.bukkit.entity.Player player)) {
            return;
        }

        final org.bukkit.enchantments.EnchantmentOffer[] offers = new org.bukkit.enchantments.EnchantmentOffer[3];

        for (int i = 0; i < 3; i++) {
            final org.bukkit.enchantments.Enchantment enchantment = enchantClue[i] >= 0
                    ? bukkitEnchantment(
                            net.minecraft.world.item.enchantment.Enchantment.byId(enchantClue[i]))
                    : null;
            offers[i] = enchantment != null
                    ? new org.bukkit.enchantments.EnchantmentOffer(enchantment, levelClue[i], costs[i]) : null;
        }

        final org.bukkit.event.enchantment.PrepareItemEnchantEvent event =
                new org.bukkit.event.enchantment.PrepareItemEnchantEvent(player, menu.getBukkitView(),
                        org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item), offers, bookshelves);
        event.setCancelled(!item.isEnchantable());
        event.callEvent();

        for (int i = 0; i < 3; i++) {
            if (event.isCancelled()) {
                costs[i] = 0;
                enchantClue[i] = -1;
                levelClue[i] = -1;
            } else if (event.getOffers()[i] != null) {
                costs[i] = event.getOffers()[i].getCost();
            }
        }
    }

// ItemEvents.repairGrid @1.14.3..1.14.4
    /** 作業台がレシピの assemble を呼んでいる間の容器(修理のレシピの PrepareItemCraftEvent に使う)。登録が無ければ null。 */
    private static net.minecraft.world.inventory.CraftingContainer repairGrid;

// ItemEvents.repairPlayer @1.14.3..1.14.4
    /** その作業台を開いている人。 */
    private static Player repairPlayer;

// ItemEvents.repairBegin @1.14.3..1.14.4
    /** 作業台がレシピの assemble を呼ぶ直前(slotChangedCraftingGrid)。 */
    public static void repairBegin(final net.minecraft.world.inventory.CraftingContainer grid, final Player player) {
        repairGrid = ShifuEvents.listening(org.bukkit.event.inventory.PrepareItemCraftEvent.getHandlerList()) ? grid : null;
        repairPlayer = player;
    }

// ItemEvents.repairEnd @1.14.3..1.14.4
    /** 作業台がレシピの assemble を呼び終えた直後。 */
    public static void repairEnd() {
        repairGrid = null;
        repairPlayer = null;
    }

// ItemEvents.prepareRepair @1.14.3..1.14.4
    /**
     * PrepareItemCraftEvent(isRepair=true)。修理のレシピが結果を作った直後。作業台が assemble を呼んでいる間
     * ({@link #repairBegin} から {@link #repairEnd})に、その作業台の容器で来たときだけ出す。
     * このあと作業台の側の {@link #prepareCraft}(isRepair=false)が、ここで決まった結果で続く(Paper と同じく 2 回)。
     *
     * <p>Paper は CraftBukkit が容器に足したフィールド(結果の容器と menu)で上の段を作り、出す前に修理の仮のレシピ
     * (minecraft:repairitem の ShapelessRecipe)を容器に置く。Shifu は {@link #prepareCraft} と同じく画面の上の段
     * (作業台の容器と結果の容器の CraftInventoryCrafting)を使い、容器にレシピは置かない。
     *
     * <p>読んだ位置: Paper-Server の HEAD:src/main/java/net/minecraft/world/item/crafting/RepairItemRecipe.java(assemble)、
     * Paper-Server の HEAD:src/main/java/org/bukkit/craftbukkit/event/CraftEventFactory.java(callPreCraftEvent)
     *
     * @return 結果のアイテム。プラグインが差し替えたらそれ
     */
    public static ItemStack prepareRepair(final net.minecraft.world.inventory.CraftingContainer grid, final ItemStack result) {
        if (repairGrid == null || grid != repairGrid) {
            return result;
        }

        final org.bukkit.inventory.InventoryView view = view(grid.menu, repairPlayer);

        if (view == null || !(view.getTopInventory() instanceof org.bukkit.inventory.CraftingInventory inventory)) {
            return result;
        }

        inventory.setResult(org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(result));
        new org.bukkit.event.inventory.PrepareItemCraftEvent(inventory, view, true).callEvent();

        return org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(inventory.getResult());
    }


// ItemEvents.enchantItem @..1.19.4
    /**
     * EnchantItemEvent。エンチャントを付ける直前。
     *
     * <p>Paper はプラグインが差し替えた付与内容と経験値の量を使う。vanilla の
     * 行はその場で決めた並びをそのまま使うので、<b>渡しているのは取り消しだけ。</b>
     *
     * <p>1.19.4 の EnchantItemEvent は当たりの見せ札を持たないので、clueId と clueLevel は渡していない。
     *
     */
    public static boolean enchantItem(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.item.ItemStack item,
                                      final java.util.List<net.minecraft.world.item.enchantment.EnchantmentInstance> list,
                                      final int cost, final int button, final int clueId, final int clueLevel,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(org.bukkit.event.enchantment.EnchantItemEvent.getHandlerList())) {
            return true;
        }

        final java.util.Map<org.bukkit.enchantments.Enchantment, Integer> enchants = new java.util.LinkedHashMap<>();

        for (final net.minecraft.world.item.enchantment.EnchantmentInstance one : list) {
            enchants.put(bukkitEnchantment(one.enchantment), one.level);
        }

        return new org.bukkit.event.enchantment.EnchantItemEvent(serverPlayer.getBukkitEntity(),
                menu.getBukkitView(), org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item),
                cost, enchants, button).callEvent();
    }


// ItemEvents.prepareEnchant @1.17..1.19.4
    /**
     * PrepareItemEnchantEvent。3 つの候補が決まった直後。
     *
     * <p>プラグインが直した候補({@code EnchantmentOffer})の必要レベルは
     * {@code costs} に書き戻す。取り消されたら候補を全部消す。
     * 付ける中身({@code enchantClue} / {@code levelClue})は vanilla が
     * 付与のときに引き直すので、書き戻していない。
     *
     */
    public static void prepareEnchant(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.item.ItemStack item,
                                      final int[] costs, final int[] enchantClue, final int[] levelClue,
                                      final int bookshelves,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.PrepareItemEnchantEvent.getHandlerList())) {
            return;
        }

        if (!(menu.getBukkitView().getPlayer() instanceof org.bukkit.entity.Player player)) {
            return;
        }

        final org.bukkit.enchantments.EnchantmentOffer[] offers = new org.bukkit.enchantments.EnchantmentOffer[3];

        for (int i = 0; i < 3; i++) {
            final org.bukkit.enchantments.Enchantment enchantment = enchantClue[i] >= 0
                    ? bukkitEnchantment(net.minecraft.world.item.enchantment.Enchantment.byId(enchantClue[i]))
                    : null;
            offers[i] = enchantment != null
                    ? new org.bukkit.enchantments.EnchantmentOffer(enchantment, levelClue[i], costs[i]) : null;
        }

        final org.bukkit.event.enchantment.PrepareItemEnchantEvent event =
                new org.bukkit.event.enchantment.PrepareItemEnchantEvent(player, menu.getBukkitView(),
                        org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item), offers, bookshelves);
        event.setCancelled(!item.isEnchantable());
        event.callEvent();

        for (int i = 0; i < 3; i++) {
            if (event.isCancelled()) {
                costs[i] = 0;
                enchantClue[i] = -1;
                levelClue[i] = -1;
            } else if (event.getOffers()[i] != null) {
                costs[i] = event.getOffers()[i].getCost();
            }
        }
    }


// ItemEvents.prepareEnchant @..1.16.5
    /**
     * PrepareItemEnchantEvent。3 つの候補が決まった直後。
     *
     * <p>プラグインが直した候補({@code EnchantmentOffer})の必要レベルは
     * {@code costs} に書き戻す。取り消されたら候補を全部消す。
     * 付ける中身({@code enchantClue} / {@code levelClue})は vanilla が
     * 付与のときに引き直すので、書き戻していない。
     *
     */
    public static void prepareEnchant(final net.minecraft.world.inventory.EnchantmentMenu menu,
                                      final net.minecraft.world.item.ItemStack item,
                                      final int[] costs, final int[] enchantClue, final int[] levelClue,
                                      final int bookshelves,
                                      final net.minecraft.world.level.Level level,
                                      final net.minecraft.core.BlockPos pos) {
        if (!ShifuEvents.listening(org.bukkit.event.enchantment.PrepareItemEnchantEvent.getHandlerList())) {
            return;
        }

        if (!(menu.getBukkitView().getPlayer() instanceof org.bukkit.entity.Player player)) {
            return;
        }

        final org.bukkit.enchantments.EnchantmentOffer[] offers = new org.bukkit.enchantments.EnchantmentOffer[3];

        for (int i = 0; i < 3; i++) {
            final org.bukkit.enchantments.Enchantment enchantment = enchantClue[i] >= 0
                    ? bukkitEnchantment(net.minecraft.core.Registry.ENCHANTMENT.byId(enchantClue[i]))
                    : null;
            offers[i] = enchantment != null
                    ? new org.bukkit.enchantments.EnchantmentOffer(enchantment, levelClue[i], costs[i]) : null;
        }

        final org.bukkit.event.enchantment.PrepareItemEnchantEvent event =
                new org.bukkit.event.enchantment.PrepareItemEnchantEvent(player, menu.getBukkitView(),
                        org.bukkit.craftbukkit.block.CraftBlock.at(level, pos),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(item), offers, bookshelves);
        event.setCancelled(!item.isEnchantable());
        event.callEvent();

        for (int i = 0; i < 3; i++) {
            if (event.isCancelled()) {
                costs[i] = 0;
                enchantClue[i] = -1;
                levelClue[i] = -1;
            } else if (event.getOffers()[i] != null) {
                costs[i] = event.getOffers()[i].getCost();
            }
        }
    }


// ItemEvents.anvilDamagedListening @..1.21.1
    /** AnvilDamagedEvent に登録があるか。 */
    public static boolean anvilDamagedListening() {
        return ShifuEvents.listening(com.destroystokyo.paper.event.block.AnvilDamagedEvent.getHandlerList());
    }

// ItemEvents.anvilDamaged @..1.21.1
    /**
     * AnvilDamagedEvent。金床が傷む直前。
     *
     * @param before 傷む前の状態。取り消されたときの印にも使う
     * @param after  vanilla が決めた傷んだあとの状態。壊れるときは null
     * @return 実際に置く状態。{@code before} がそのまま返ったら取り消し
     */
    public static net.minecraft.world.level.block.state.BlockState anvilDamaged(
            final net.minecraft.world.inventory.AnvilMenu menu,
            final net.minecraft.world.level.block.state.BlockState before,
            final net.minecraft.world.level.block.state.BlockState after) {
        final com.destroystokyo.paper.event.block.AnvilDamagedEvent event =
                new com.destroystokyo.paper.event.block.AnvilDamagedEvent(menu.getBukkitView(),
                        after != null ? org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(after) : null);

        if (!event.callEvent()) {
            return before;
        }

        if (event.getDamageState() == com.destroystokyo.paper.event.block.AnvilDamagedEvent.DamageState.BROKEN) {
            return null;
        }

        return ((org.bukkit.craftbukkit.block.data.CraftBlockData) event.getDamageState().getMaterial()
                .createBlockData()).getState().setValue(
                        net.minecraft.world.level.block.AnvilBlock.FACING,
                        before.getValue(net.minecraft.world.level.block.AnvilBlock.FACING));
    }


// ItemEvents.changeBeaconEffect @1.20.5..1.21.1
    /**
     * PlayerChangeBeaconEffectEvent。ビーコンの効果を決める直前。
     *
     * <p>差し替えた効果({@code setPrimary} / {@code setSecondary})は
     * vanilla の行が引数を持つので使っていない。渡しているのは取り消しだけ。
     */
    public static boolean changeBeaconEffect(final net.minecraft.world.inventory.BeaconMenu menu,
                                             final net.minecraft.world.entity.player.Player player,
                                             final java.util.Optional<net.minecraft.core.Holder<
                                                     net.minecraft.world.effect.MobEffect>> primary,
                                             final java.util.Optional<net.minecraft.core.Holder<
                                                     net.minecraft.world.effect.MobEffect>> secondary) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent(serverPlayer.getBukkitEntity(),
                convert(primary), convert(secondary),
                menu.getBukkitView().getTopInventory().getLocation() == null
                        ? null : menu.getBukkitView().getTopInventory().getLocation().getBlock()).callEvent();
    }


// ItemEvents.changeBeaconEffect @1.16.5..1.20.4
    /**
     * PlayerChangeBeaconEffectEvent。ビーコンの効果を決める直前。
     *
     * <p>差し替えた効果({@code setPrimary} / {@code setSecondary})は
     * vanilla の行が引数を持つので使っていない。渡しているのは取り消しだけ。
     */
    public static boolean changeBeaconEffect(final net.minecraft.world.inventory.BeaconMenu menu,
                                             final net.minecraft.world.entity.player.Player player,
                                             final java.util.Optional<net.minecraft.world.effect.MobEffect> primary,
                                             final java.util.Optional<net.minecraft.world.effect.MobEffect> secondary) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent.getHandlerList())) {
            return true;
        }

        return new io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent(serverPlayer.getBukkitEntity(),
                convert(primary), convert(secondary),
                menu.getBukkitView().getTopInventory().getLocation() == null
                        ? null : menu.getBukkitView().getTopInventory().getLocation().getBlock()).callEvent();
    }

// ItemEvents.convert @1.20.5..1.21.1
    private static org.bukkit.potion.PotionEffectType convert(
            final java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> effect) {
        return effect.map(holder -> org.bukkit.craftbukkit.potion.CraftPotionEffectType.minecraftHolderToBukkit(holder))
                .orElse(null);
    }

// ItemEvents.convert @1.20.2..1.20.4
    private static org.bukkit.potion.PotionEffectType convert(
            final java.util.Optional<net.minecraft.world.effect.MobEffect> effect) {
        return effect.map(one -> org.bukkit.craftbukkit.potion.CraftPotionEffectType.minecraftToBukkit(one))
                .orElse(null);
    }

// ItemEvents.convert @1.20..1.20.1
    private static org.bukkit.potion.PotionEffectType convert(
            final java.util.Optional<net.minecraft.world.effect.MobEffect> effect) {
        // 1.20.1 の Paper の BeaconMenu.convert と同じくキーで引く
        return effect.flatMap(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT::getResourceKey)
                .map(key -> org.bukkit.potion.PotionEffectType.getByKey(
                        org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(key.location())))
                .orElse(null);
    }



// ItemEvents.prepareResult @1.19.3..1.19.4
    /**
     * PrepareResultEvent 系(金床は PrepareAnvilEvent、砥石は PrepareGrindstoneEvent、
     * 鍛冶台は PrepareSmithingEvent)。結果の枠が決まった直後。
     */
    public static void prepareResult(final AbstractContainerMenu menu, final int resultSlot) {
        if (!ShifuEvents.listening(com.destroystokyo.paper.event.inventory.PrepareResultEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callPrepareResultEvent(menu, resultSlot);
    }


// ItemEvents.prepareResult @1.20..1.21.1
    /**
     * PrepareResultEvent 系(金床は PrepareAnvilEvent、砥石は PrepareGrindstoneEvent、
     * 鍛冶台は PrepareSmithingEvent)。結果の枠が決まった直後。
     */
    public static void prepareResult(final AbstractContainerMenu menu, final int resultSlot) {
        if (!ShifuEvents.listening(com.destroystokyo.paper.event.inventory.PrepareResultEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callPrepareResultEvent(menu, resultSlot);
    }


// ItemEvents.prepareResult @1.16.1..1.16.4
    /**
     * PrepareResultEvent 系(金床は PrepareAnvilEvent、砥石は PrepareGrindstoneEvent、
     * 鍛冶台は PrepareSmithingEvent)。結果の枠が決まった直後。
     */
    public static void prepareResult(final AbstractContainerMenu menu, final int resultSlot) {
        // PrepareAnvilEvent・PrepareSmithingEvent は自前の HandlerList を持つ(1.19.3 から 1 つにまとまる)
        if (!ShifuEvents.listening(com.destroystokyo.paper.event.inventory.PrepareResultEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.inventory.PrepareAnvilEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.inventory.PrepareSmithingEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callPrepareResultEvent(menu, resultSlot);
    }



// ItemEvents.prepareResult @1.16.5..1.19.2
    /**
     * PrepareResultEvent 系(金床は PrepareAnvilEvent、砥石は PrepareGrindstoneEvent、
     * 鍛冶台は PrepareSmithingEvent)。結果の枠が決まった直後。
     */
    public static void prepareResult(final AbstractContainerMenu menu, final int resultSlot) {
        // PrepareAnvilEvent・PrepareSmithingEvent は自前の HandlerList を持つ(1.19.3 から 1 つにまとまる)
        if (!ShifuEvents.listening(com.destroystokyo.paper.event.inventory.PrepareResultEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.inventory.PrepareAnvilEvent.getHandlerList())
                && !ShifuEvents.listening(org.bukkit.event.inventory.PrepareSmithingEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callPrepareResultEvent(menu, resultSlot);
    }





// ItemEvents.inventoryCreative @..1.15.2
    /**
     * InventoryCreativeEvent。クリエイティブで枠に直接入れる直前。
     *
     * <p>差し替えたアイテム({@code setCursor})は vanilla の行が持つので使っていない。
     *
     * @return 入れてよいか
     */
    public static boolean inventoryCreative(final net.minecraft.server.level.ServerPlayer player,
                                            final int slot, final ItemStack stack) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryCreativeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.inventory.InventoryView view = player.inventoryMenu.getBukkitView();
        final org.bukkit.event.inventory.InventoryType.SlotType type = view.getSlotType(slot);

        return new org.bukkit.event.inventory.InventoryCreativeEvent(view, type, slot,
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }


// ItemEvents.inventoryCreative @1.16.1..1.21.1
    /**
     * InventoryCreativeEvent。クリエイティブで枠に直接入れる直前。
     *
     * <p>差し替えたアイテム({@code setCursor})は vanilla の行が持つので使っていない。
     *
     * @return 入れてよいか
     */
    public static boolean inventoryCreative(final net.minecraft.server.level.ServerPlayer player,
                                            final int slot, final ItemStack stack) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.InventoryCreativeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.inventory.InventoryView view = player.inventoryMenu.getBukkitView();
        final org.bukkit.event.inventory.InventoryType.SlotType type = view.getSlotType(slot);

        return new org.bukkit.event.inventory.InventoryCreativeEvent(view, type, slot,
                org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack)).callEvent();
    }


// ItemEvents.lecternOf @1.14.1..1.21.1
    /** 書見台の入れ物から Bukkit の {@code Lectern} を引く。ブロックでなければ null。 */
    private static org.bukkit.block.Lectern lecternOf(final net.minecraft.world.Container lectern) {
        if (!(lectern instanceof net.minecraft.world.level.block.entity.LecternBlockEntity entity)
                || entity.getLevel() == null) {
            return null;
        }

        final org.bukkit.block.BlockState state =
                org.bukkit.craftbukkit.block.CraftBlock.at(entity.getLevel(), entity.getBlockPos()).getState();

        return state instanceof org.bukkit.block.Lectern found ? found : null;
    }

// ItemEvents.lecternPage @1.16.4..1.21.1
    /**
     * PlayerLecternPageChangeEvent。書見台のページを送る直前。
     *
     * @return 送ってよいか
     */
    public static boolean lecternPage(final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.Container lectern,
                                      final int from, final int to) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        io.papermc.paper.event.player.PlayerLecternPageChangeEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.Lectern holder = lecternOf(lectern);

        if (holder == null) {
            return true;
        }

        final io.papermc.paper.event.player.PlayerLecternPageChangeEvent.PageChangeDirection direction = to > from
                ? io.papermc.paper.event.player.PlayerLecternPageChangeEvent.PageChangeDirection.RIGHT
                : io.papermc.paper.event.player.PlayerLecternPageChangeEvent.PageChangeDirection.LEFT;

        return new io.papermc.paper.event.player.PlayerLecternPageChangeEvent(serverPlayer.getBukkitEntity(),
                holder, holder.getInventory().getItem(0), direction, from, to).callEvent();
    }

// ItemEvents.lecternPage @26.4.1..
    /**
     * PlayerLecternPageChangeEvent。ページを書き込む前。
     *
     * @return vanilla の書き込みへ進んでよいか(登録が無い、またはページが変わっていない)。false のときは
     *         {@link #menuChoice} が新しいページ、取り消されたら {@link #CANCELLED}
     */
    public static boolean lecternPage(final AbstractContainerMenu menu, final Player player,
                                  final io.papermc.paper.event.player.PlayerLecternPageChangeEvent.PageChangeDirection direction,
                                  final int current, final int next) {
        if (!ShifuEvents.listening(io.papermc.paper.event.player.PlayerLecternPageChangeEvent.getHandlerList())) {
            return true;
        }

        final CraftInventoryLectern inventory = (CraftInventoryLectern) menu.getBukkitView().getTopInventory();
        final io.papermc.paper.event.player.PlayerLecternPageChangeEvent event = new io.papermc.paper.event.player.PlayerLecternPageChangeEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), inventory, inventory.getHolder(), inventory.getBook(), direction, current, next);

        menuChoice = event.callEvent() ? event.getNewPage() : CANCELLED;

        return menuChoice == next;
    }

// ItemEvents.lecternTake @1.14.1..1.21.1
    /**
     * PlayerTakeLecternBookEvent。書見台から本を取る直前。
     *
     * @return 取ってよいか
     */
    public static boolean lecternTake(final net.minecraft.world.entity.player.Player player,
                                      final net.minecraft.world.Container lectern) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                || !ShifuEvents.listening(
                        org.bukkit.event.player.PlayerTakeLecternBookEvent.getHandlerList())) {
            return true;
        }

        final org.bukkit.block.Lectern holder = lecternOf(lectern);

        if (holder == null) {
            return true;
        }

        return new org.bukkit.event.player.PlayerTakeLecternBookEvent(serverPlayer.getBukkitEntity(),
                holder).callEvent();
    }

// ItemEvents.bukkitEnchantment @1.20..1.20.2
    /** 1.20.2 の CraftEnchantment に nms から引く口は無い。CraftBukkit と同じくキーで引く(1.19.4 と同じ)。 */
    private static org.bukkit.enchantments.Enchantment bukkitEnchantment(
            final net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return org.bukkit.enchantments.Enchantment.getByKey(org.bukkit.craftbukkit.util.CraftNamespacedKey.fromMinecraft(
                net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT.getKey(enchantment)));
    }


// ItemEvents.bukkitEnchantment @..1.14
    /** 1.18.2 の CraftEnchantment に nms から引く口は無い。CraftBukkit と同じくキーで引く。 */
    private static org.bukkit.enchantments.Enchantment bukkitEnchantment(
            final net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return org.bukkit.enchantments.Enchantment.getByKey(CraftNamespacedKey.fromMinecraft(
                net.minecraft.core.Registry.ENCHANTMENT.getKey(enchantment)));
    }

// ItemEvents.bukkitEnchantment @1.14.1..1.18.2
    /** 1.18.2 の CraftEnchantment に nms から引く口は無い。CraftBukkit と同じくキーで引く。 */
    private static org.bukkit.enchantments.Enchantment bukkitEnchantment(
            final net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return org.bukkit.enchantments.Enchantment.getByKey(CraftNamespacedKey.fromMinecraft(
                net.minecraft.core.Registry.ENCHANTMENT.getKey(enchantment)));
    }

// ItemEvents.bukkitEnchantment @1.19..1.19.2
    /** 1.19.4 の CraftEnchantment に nms から引く口は無い。CraftBukkit と同じくキーで引く。 */
    private static org.bukkit.enchantments.Enchantment bukkitEnchantment(
            final net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return org.bukkit.enchantments.Enchantment.getByKey(CraftNamespacedKey.fromMinecraft(
                net.minecraft.core.Registry.ENCHANTMENT.getKey(enchantment)));
    }

// ItemEvents.bukkitEnchantment @1.19.3..1.19.4
    /** 1.19.4 の CraftEnchantment に nms から引く口は無い。CraftBukkit と同じくキーで引く。 */
    private static org.bukkit.enchantments.Enchantment bukkitEnchantment(
            final net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return org.bukkit.enchantments.Enchantment.getByKey(CraftNamespacedKey.fromMinecraft(
                net.minecraft.core.registries.BuiltInRegistries.ENCHANTMENT.getKey(enchantment)));
    }

// ItemEvents.canBuild @1.20.1..1.21.1
    /**
     * BlockCanBuildEvent。vanilla の判定の式は呼ぶ側が同じ形で評価して渡す。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/item/BlockItem.java.patch、StandingAndWallBlockItem.java.patch
     */
    public static boolean canBuild(final Level level, final BlockPos pos, final Player player, final BlockState state,
                                   final boolean vanilla, final InteractionHand hand) {
        final org.bukkit.event.block.BlockCanBuildEvent event = new org.bukkit.event.block.BlockCanBuildEvent(
                CraftBlock.at(level, pos),
                player instanceof ServerPlayer serverPlayer ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), vanilla, CraftEquipmentSlot.getHand(hand));
        event.callEvent();

        return event.isBuildable();
    }

// ItemEvents.containerDrop @1.21.1
    /** EntityDropItemEvent。入れ物(アイテムエンティティ)が壊れて中身を出すとき、1 つずつ。 */
    public static void containerDrop(final ItemEntity container, final Level level, final ItemStack stack) {
        final ItemEntity dropped = new ItemEntity(level, container.getX(), container.getY(), container.getZ(), stack);
        final org.bukkit.event.entity.EntityDropItemEvent event = new org.bukkit.event.entity.EntityDropItemEvent(
                container.getBukkitEntity(), (org.bukkit.entity.Item) dropped.getBukkitEntity());

        if (event.callEvent()) {
            level.addFreshEntity(dropped);
        }
    }

// ItemEvents.convert @..1.14
    // PlayerTakeLecternBookEvent は、
    // 1.14 の Paper-API に無い
    /** 1.18.2 のビーコンは MobEffect を Optional で持つ。Bukkit の型へ。 */
    private static org.bukkit.potion.PotionEffectType convert(
            final java.util.Optional<net.minecraft.world.effect.MobEffect> effect) {
        return effect.map(one -> org.bukkit.potion.PotionEffectType.getById(net.minecraft.world.effect.MobEffect.getId(one)))
                .orElse(null);
    }

// ItemEvents.convert @1.14.1..1.18.2
    /** 1.18.2 のビーコンは MobEffect を Optional で持つ。Bukkit の型へ。 */
    private static org.bukkit.potion.PotionEffectType convert(
            final java.util.Optional<net.minecraft.world.effect.MobEffect> effect) {
        return effect.map(one -> org.bukkit.potion.PotionEffectType.getById(net.minecraft.world.effect.MobEffect.getId(one)))
                .orElse(null);
    }

// ItemEvents.convert @1.19..1.19.4
    /** 1.19.4 のビーコンは MobEffect を Optional で持つ。Bukkit の型へ。 */
    private static org.bukkit.potion.PotionEffectType convert(
            final java.util.Optional<net.minecraft.world.effect.MobEffect> effect) {
        return effect.map(one -> org.bukkit.potion.PotionEffectType.getById(net.minecraft.world.effect.MobEffect.getId(one)))
                .orElse(null);
    }

// ItemEvents.prepareAnvil @..1.15.2
    /**
     * PrepareAnvilEvent。金床の結果の枠に置いた直後。イベントの結果を枠に置き直す(Paper の callPrepareAnvilEvent が置く)。
     *
     */
    public static void prepareAnvil(final net.minecraft.world.inventory.AnvilMenu menu, final ItemStack result) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareAnvilEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callPrepareAnvilEvent(menu.getBukkitView(), result);
    }
// @..1.15.1,1.21..

// @1.21..
    // ------------------------------------------------------------ ウィンドチャージ
// @end

// ItemEvents.windCharge @26.3..
    /**
     * PlayerLaunchProjectileEvent(ウィンドチャージを投げる)。登録があるとき、vanilla の
     * {@code Projectile.spawnProjectileFromRotation} の代わりに同じ手順で作って撃ち、発火してから世界に足す。
     * 通ったら Paper と同じく統計と消費をここで行う(vanilla の行は飛ばす)。
     *
     * @return 続けてよいか。取り消されたら(足せなかったときも)手元とクールダウンを送り直して false(呼ぶ側は FAIL を返す)
     */
    public static boolean windCharge(final net.minecraft.server.level.ServerLevel level, final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.entity.player.Player player, final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.item.Item item,
                                     final float yOffset, final float pow, final float uncertainty) {
        final net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge charge = new net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge(
                player, level, player.position().x(), player.getEyePosition().y(), player.position().z());
        charge.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, uncertainty);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitMirror(stack),
                (org.bukkit.entity.Projectile) charge.getBukkitEntity());
        if (!event.callEvent() || !level.addFreshEntity(charge)) {
            player.containerMenu.forceHeldSlot(hand);
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(stack), 0));
            }
            return false;
        }

        charge.applyOnProjectileSpawned(level, stack);
        player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(item));
        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else if (!player.hasInfiniteMaterials()) {
            player.containerMenu.forceHeldSlot(hand);
        }
        return true;
    }

// ItemEvents.windCharge @1.21.11..26.2
    /**
     * PlayerLaunchProjectileEvent(ウィンドチャージを投げる)。登録があるとき、vanilla の
     * {@code Projectile.spawnProjectileFromRotation} の代わりに同じ手順で作って撃ち、発火してから世界に足す。
     * 通ったら Paper と同じく統計と消費をここで行う(vanilla の行は飛ばす)。
     *
     * @return 続けてよいか。取り消されたら(足せなかったときも)手元とクールダウンを送り直して false(呼ぶ側は FAIL を返す)
     */
    public static boolean windCharge(final net.minecraft.server.level.ServerLevel level, final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.entity.player.Player player, final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.item.Item item,
                                     final float yOffset, final float pow, final float uncertainty) {
        final net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge charge = new net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge(
                player, level, player.position().x(), player.getEyePosition().y(), player.position().z());
        charge.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, uncertainty);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Projectile) charge.getBukkitEntity());
        if (!event.callEvent() || !level.addFreshEntity(charge)) {
            player.containerMenu.forceHeldSlot(hand);
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(stack), 0));
            }
            return false;
        }

        charge.applyOnProjectileSpawned(level, stack);
        player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(item));
        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else if (!player.hasInfiniteMaterials()) {
            player.containerMenu.forceHeldSlot(hand);
        }
        return true;
    }

// ItemEvents.windCharge @1.21.7..1.21.10
    /**
     * PlayerLaunchProjectileEvent(ウィンドチャージを投げる)。登録があるとき、vanilla の
     * {@code Projectile.spawnProjectileFromRotation} の代わりに同じ手順で作って撃ち、発火してから世界に足す。
     * 通ったら Paper と同じく統計と消費をここで行う(vanilla の行は飛ばす)。
     *
     * @return 続けてよいか。取り消されたら(足せなかったときも)手元とクールダウンを送り直して false(呼ぶ側は FAIL を返す)
     */
    public static boolean windCharge(final net.minecraft.server.level.ServerLevel level, final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.entity.player.Player player, final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.item.Item item,
                                     final float yOffset, final float pow, final float uncertainty) {
        final net.minecraft.world.entity.projectile.windcharge.WindCharge charge = new net.minecraft.world.entity.projectile.windcharge.WindCharge(
                player, level, player.position().x(), player.getEyePosition().y(), player.position().z());
        charge.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, uncertainty);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Projectile) charge.getBukkitEntity());
        if (!event.callEvent() || !level.addFreshEntity(charge)) {
            player.containerMenu.forceHeldSlot(hand);
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(stack), 0));
            }
            return false;
        }

        charge.applyOnProjectileSpawned(level, stack);
        player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(item));
        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else if (!player.hasInfiniteMaterials()) {
            player.containerMenu.forceHeldSlot(hand);
        }
        return true;
    }

// ItemEvents.windCharge @1.21.3..1.21.6
    /**
     * PlayerLaunchProjectileEvent(ウィンドチャージを投げる)。登録があるとき、vanilla の
     * {@code Projectile.spawnProjectileFromRotation} の代わりに同じ手順で作って撃ち、発火してから世界に足す。
     * 通ったら Paper と同じく統計と消費をここで行う(vanilla の行は飛ばす)。
     *
     * @return 続けてよいか。取り消されたら(足せなかったときも)手元とクールダウンを送り直して false(呼ぶ側は FAIL を返す)
     */
    public static boolean windCharge(final net.minecraft.server.level.ServerLevel level, final net.minecraft.world.item.ItemStack stack,
                                     final net.minecraft.world.entity.player.Player player, final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.item.Item item,
                                     final float yOffset, final float pow, final float uncertainty) {
        final net.minecraft.world.entity.projectile.windcharge.WindCharge charge = new net.minecraft.world.entity.projectile.windcharge.WindCharge(
                player, level, player.position().x(), player.getEyePosition().y(), player.position().z());
        charge.shootFromRotation(player, player.getXRot(), player.getYRot(), yOffset, pow, uncertainty);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Projectile) charge.getBukkitEntity());
        if (!event.callEvent() || !level.addFreshEntity(charge)) {
            player.containerMenu.sendAllDataToRemote();
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundCooldownPacket(player.getCooldowns().getCooldownGroup(stack), 0));
            }
            return false;
        }

        charge.applyOnProjectileSpawned(level, stack);
        player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(item));
        if (event.shouldConsume()) {
            stack.consume(1, player);
        } else if (!player.hasInfiniteMaterials()) {
            player.containerMenu.sendAllDataToRemote();
        }
        return true;
    }

// ItemEvents.windChargeConsume @1.21..1.21.1
    /** ウィンドチャージのイベントの shouldConsume。{@link #windChargeConsume} が読んで true に戻す。 */
    private static boolean windChargeConsume = true;

// ItemEvents.windCharge @1.21..1.21.1
    /**
     * PlayerLaunchProjectileEvent(ウィンドチャージを投げる)。撃ったあと、世界に足す前に出し、通ったら足す。
     *
     * @return 続けてよいか。取り消されたら(足せなかったときも)手元とクールダウンを送り直して false(呼ぶ側は失敗を返す)
     */
    public static boolean windCharge(final net.minecraft.world.level.Level level, final net.minecraft.world.entity.player.Player player,
                                     final net.minecraft.world.InteractionHand hand,
                                     final net.minecraft.world.entity.projectile.windcharge.WindCharge charge,
                                     final net.minecraft.world.item.Item item) {
        final net.minecraft.world.item.ItemStack stack = player.getItemInHand(hand);
        final com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent event = new com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent(
                (org.bukkit.entity.Player) player.getBukkitEntity(), org.bukkit.craftbukkit.inventory.CraftItemStack.asCraftMirror(stack),
                (org.bukkit.entity.Projectile) charge.getBukkitEntity());
        if (!event.callEvent() || !level.addFreshEntity(charge)) {
            player.containerMenu.sendAllDataToRemote();
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundCooldownPacket(item, 0));
            }
            return false;
        }

        windChargeConsume = event.shouldConsume();
        if (!windChargeConsume && !player.hasInfiniteMaterials()) {
            player.containerMenu.sendAllDataToRemote();
        }
        return true;
    }

// ItemEvents.windChargeConsume @1.21..1.21.1
    /** 減らしてよいか(直前のウィンドチャージのイベントの shouldConsume。イベントが無ければ true)。 */
    public static boolean windChargeConsume() {
        final boolean consume = windChargeConsume;
        windChargeConsume = true;
        return consume;
    }

// ItemEvents.canBuild @1.19.2..1.20
    /**
     * BlockCanBuildEvent。vanilla の判定の式は呼ぶ側が同じ形で評価して渡す。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/item/BlockItem.java.patch、StandingAndWallBlockItem.java.patch
     */
    public static boolean canBuild(final Level level, final BlockPos pos, final Player player, final BlockState state,
                                   final boolean vanilla, final InteractionHand hand) {
        final org.bukkit.event.block.BlockCanBuildEvent event = new org.bukkit.event.block.BlockCanBuildEvent(
                CraftBlock.at(level, pos),
                player instanceof ServerPlayer serverPlayer ? serverPlayer.getBukkitEntity() : null,
                org.bukkit.craftbukkit.block.data.CraftBlockData.fromData(state), vanilla); // このバージョンの API は手を受けない
        event.callEvent();

        return event.isBuildable();
    }

// ItemEvents.prepareGrindstone @1.15.2
    /**
     * PrepareGrindstoneEvent。砥石の結果が決まった直後。イベントの結果を枠に置き直す(Paper と同じ)。
     *
     */
    public static void prepareGrindstone(final net.minecraft.world.inventory.GrindstoneMenu menu, final Container resultSlots) {
        if (!ShifuEvents.listening(com.destroystokyo.paper.event.inventory.PrepareGrindstoneEvent.getHandlerList())) {
            return;
        }

        final com.destroystokyo.paper.event.inventory.PrepareGrindstoneEvent event =
                new com.destroystokyo.paper.event.inventory.PrepareGrindstoneEvent(menu.getBukkitView(),
                        org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(resultSlots.getItem(0)));
        event.callEvent();
        resultSlots.setItem(0, org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(event.getResult()));
    }
// @..1.15.1
    // PrepareGrindstoneEvent は Paper に無い(1.15.2 から)
// @end
}
