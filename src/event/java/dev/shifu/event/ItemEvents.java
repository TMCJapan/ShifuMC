// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.IdMap;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.fishing.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.RecipeHolder;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.enchantments.CraftEnchantment;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftInventoryLectern;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.potion.CraftPotionEffectType;
import org.bukkit.craftbukkit.util.CraftNamespacedKey;
import org.bukkit.event.Event;
import org.bukkit.inventory.InventoryView;

/**
 * アイテムとメニュー({@code net.minecraft.world.item} / {@code world.inventory})のイベント。
 * 条件と返り値の向きは {@link ShifuEvents} と同じ。登録が無ければ何も作らず、vanilla を続けてよいと返す。
 *
 * <p>Paper が vanilla のメソッドを作り変えているものは、vanilla の行を残したまま
 * {@code if (listening) { Paper と同じ手順 } else { vanilla の行 }} の形で囲む
 * (投擲物・花火・釣り竿・弓)。登録が無いときに実行される命令列は vanilla と同一。
 * 登録があるときも、通る経路の順番は vanilla に合わせてある。
 */
public final class ItemEvents {
    /** 取り消しを表す番号。ページ・レシピの番号として使われない値。 */
    public static final int CANCELLED = Integer.MIN_VALUE;

    private ItemEvents() {
    }

    /**
     * PlayerItemDamageEvent。耐久の減りが決まったあと、書き込む前。
     *
     * @return 減らす量。取り消されたら 0(vanilla は 0 なら何もしない)。登録が無ければ damage
     */
    public static int itemDamage(final ItemStack stack, final net.minecraft.server.level.ServerPlayer player,
                                 final int damage) {
        if (player == null) {
            // 1.17.1 では持ち主が mob のとき EntityDamageItemEvent を出していた。1.16.5 の API に無い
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

    // ------------------------------------------------------------ InventoryDragEvent

    /**
     * ドラッグの控え。スロット → [置く前の参照, その写し]。登録が無ければ null。
     * 参照を控えるのは、vanilla が置いたスロットを「参照が変わった」ことで見分けるため
     * ({@code Slot.setByPlayer} は新しい {@code ItemStack} を置く)。
     *
     * <p>読んだ位置: paper-server patches/sources/net/minecraft/world/inventory/AbstractContainerMenu.java.patch(InventoryDragEvent)
     */
    private static Map<Slot, ItemStack[]> dragSlots;
    private static ItemStack dragCarried;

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
     * メニュー)だけ。ItemCombinerMenu は構築子で必ず持ち物のマスを足すので、null にはならない。
     * ほかの呼び手は、その呼び出しの対象のプレイヤーを {@link #view(AbstractContainerMenu, Player)} に渡す。
     *
     * <p>shim の抽象メソッドに既定の本体を付ける形にしないのは、closure が vanilla のメニューに
     * getBukkitView を足す手掛かりが「抽象メソッドを実装していない」というコンパイルエラー
     * (docs/backlog/required-members.txt の {@code abstract getBukkitView})だから。
     * 本体を付けるとその要求が出なくなり、vanilla のメニューも汎用の view になる。
     */
    public static InventoryView view(final AbstractContainerMenu menu) {
        return view(menu, null);
    }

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

    /**
     * {@code from.transferTo(to, who)}(shim が足した Paper の本体)の代わり。本体は両方の view の
     * 上下の段に onClose / onOpen を渡すだけなので、同じことを {@link #view} の view で行う。
     *
     * <p>読んだ位置: Paper-Server@HEAD src/main/java/net/minecraft/world/inventory/AbstractContainerMenu.java:83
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


    // ------------------------------------------------------------ 砥石の経験値

    public static boolean grindstoneExpListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BlockExpEvent.getHandlerList());
    }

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


    public static net.minecraft.world.effect.MobEffect effect(final org.bukkit.potion.PotionEffectType type) {
        return type == null ? null : net.minecraft.world.effect.MobEffect.byId(type.getId());
    }

    // ------------------------------------------------------------ エンチャント台


    private static ItemStack enchantReplacement;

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

    // ------------------------------------------------------------ 書見台


    // ------------------------------------------------------------ 機織り機

    /** 機織り機の選び直し。index が {@link #CANCELLED} なら取り消し。 */
    public record LoomChoice(int index, BannerPattern pattern) {
        public boolean cancelled() {
            return this.index == CANCELLED;
        }
    }


    // ------------------------------------------------------------ 石切台


    // ------------------------------------------------------------ BlockCanBuildEvent

    public static boolean canBuildListening() {
        return ShifuEvents.listening(org.bukkit.event.block.BlockCanBuildEvent.getHandlerList());
    }


    // ------------------------------------------------------------ ボート・トロッコ

    /** ボートを置くときの PlayerInteractEvent(RIGHT_CLICK_BLOCK)。Paper と同じくボートを作る前。 */
    public static boolean boatInteract(final Player player, final BlockHitResult hit, final ItemStack stack, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.player.PlayerInteractEvent.getHandlerList())) {
            return true;
        }

        return !CraftEventFactory.callPlayerInteractEvent(player, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK,
                hit.getBlockPos(), hit.getDirection(), stack, false, hand).isCancelled();
    }

    /** EntityPlaceEvent。世界に足す前。 */
    public static boolean entityPlace(final Level level, final BlockPos pos, final Direction face, final Player player,
                                      final Entity entity, final InteractionHand hand) {
        if (!ShifuEvents.listening(org.bukkit.event.entity.EntityPlaceEvent.getHandlerList())) {
            return true;
        }

        // 1.14.4 の CraftEventFactory.callEntityPlaceEvent は UseOnContext を取る。同じ形で組む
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


    // ------------------------------------------------------------ 染料


    // ------------------------------------------------------------ 投擲物(雪玉・卵・エンダーパール・経験値瓶・投げポーション)

    public static boolean launchListening() {
        return ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent.getHandlerList());
    }


    // ------------------------------------------------------------ 花火


    public static boolean elytraBoostListening() {
        return ShifuEvents.listening(com.destroystokyo.paper.event.player.PlayerElytraBoostEvent.getHandlerList());
    }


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
     * <p>読んだ位置: Paper-Server
     * src/main/java/net/minecraft/world/item/SnowballItem.java(PlayerLaunchProjectileEvent)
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

    /**
     * 投げポーションの PlayerLaunchProjectileEvent(1.14.4)。vanilla の SplashPotionItem / LingeringPotionItem は
     * 投げる前に手の物を 1 つ割る(split)。割った 1 つを手に戻してから {@link #launch} と同じ形で出す。
     * 消費するかは launch が決める(Paper 1.14.4 も手の物はイベントのあとで 1 つ減らす)。
     *
     * <p>読んだ位置: Paper-Server(HEAD)src/main/java/net/minecraft/world/item/SplashPotionItem.java(use)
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

    /**
     * PlayerFishEvent(FISHING)。釣り竿を投げるとき。
     *
     * <p>投げ入れの音も、登録があるときは item-menu.rules で飛ばしてあるので、
     * 取り消されなかったときにここで鳴らす。取り消されたら浮きは出さず、
     * {@code user.fishing} を戻す。
     *
     * <p>読んだ位置: Paper-Server
     * src/main/java/net/minecraft/world/item/FishingRodItem.java(PlayerFishEvent)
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


    // ------------------------------------------------------------ 釣り竿

    public static boolean fishListening() {
        return ShifuEvents.listening(org.bukkit.event.player.PlayerFishEvent.getHandlerList());
    }


    // ------------------------------------------------------------ 弓・クロスボウの発射

    public static boolean shootBowListening() {
        return ShifuEvents.listening(org.bukkit.event.entity.EntityShootBowEvent.getHandlerList());
    }


    // ------------------------------------------------------------ 壊れた入れ物の中身

    public static boolean containerDropListening() {
        return ShifuEvents.listening(org.bukkit.event.entity.EntityDropItemEvent.getHandlerList());
    }


    // ------------------------------------------------------------ リード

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



    // ------------------------------------------------------------ メイス



    // ------------------------------------------------------------ 名札


    // ------------------------------------------------------------ 道具の耐久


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
                // 1.18.2 の callPlayerItemMendEvent は枠も耐久 → 経験値の変換も取らない
                org.bukkit.craftbukkit.event.CraftEventFactory.callPlayerItemMendEvent(
                        player, orb, item, repair);

        return event.isCancelled() ? -1 : event.getRepairAmount();
    }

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



    /** TradeSelectEvent。取引を選んだ直前。 */
    public static boolean tradeSelect(final net.minecraft.server.level.ServerPlayer player, final int index,
                                      final net.minecraft.world.inventory.MerchantMenu menu) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.TradeSelectEvent.getHandlerList())) {
            return true;
        }

        return !org.bukkit.craftbukkit.event.CraftEventFactory.callTradeSelectEvent(player, index, menu)
                .isCancelled();
    }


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

    /** 作業台がレシピの assemble を呼んでいる間の容器(修理のレシピの PrepareItemCraftEvent に使う)。登録が無ければ null。 */
    private static net.minecraft.world.inventory.CraftingContainer repairGrid;

    /** その作業台を開いている人。 */
    private static Player repairPlayer;

    /** 作業台がレシピの assemble を呼ぶ直前(slotChangedCraftingGrid)。 */
    public static void repairBegin(final net.minecraft.world.inventory.CraftingContainer grid, final Player player) {
        repairGrid = ShifuEvents.listening(org.bukkit.event.inventory.PrepareItemCraftEvent.getHandlerList()) ? grid : null;
        repairPlayer = player;
    }

    /** 作業台がレシピの assemble を呼び終えた直後。 */
    public static void repairEnd() {
        repairGrid = null;
        repairPlayer = null;
    }

    /**
     * PrepareItemCraftEvent(isRepair=true)。修理のレシピが結果を作った直後。作業台が assemble を呼んでいる間
     * ({@link #repairBegin} から {@link #repairEnd})に、その作業台の容器で来たときだけ出す。
     * このあと作業台の側の {@link #prepareCraft}(isRepair=false)が、ここで決まった結果で続く(Paper と同じく 2 回)。
     *
     * <p>Paper は CraftBukkit が容器に足した欄(結果の容器と menu)で上の段を作り、出す前に修理の仮のレシピ
     * (minecraft:repairitem の ShapelessRecipe)を容器に置く。Shifu は {@link #prepareCraft} と同じく画面の上の段
     * (作業台の容器と結果の容器の CraftInventoryCrafting)を使い、容器にレシピは置かない。
     *
     * <p>読んだ位置(Paper 1.14.4): Paper-Server の HEAD:src/main/java/net/minecraft/world/item/crafting/RepairItemRecipe.java(assemble)、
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


    /**
     * EnchantItemEvent。エンチャントを付ける直前。
     *
     * <p>Paper はプラグインが差し替えた付与内容と経験値の量を使う。vanilla の
     * 行はその場で決めた並びをそのまま使うので、<b>渡しているのは取り消しだけ。</b>
     *
     * <p>1.19.4 の EnchantItemEvent は当たりの見せ札を持たないので、clueId と clueLevel は渡していない。
     *
     * <p>読んだ位置: Paper-Server@HEAD src/main/java/net/minecraft/world/inventory/EnchantmentMenu.java:243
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


    /**
     * PrepareItemEnchantEvent。3 つの候補が決まった直後。
     *
     * <p>プラグインが直した候補({@code EnchantmentOffer})の必要レベルは
     * {@code costs} に書き戻す。取り消されたら候補を全部消す。
     * 付ける中身({@code enchantClue} / {@code levelClue})は vanilla が
     * 付与のときに引き直すので、書き戻していない。
     *
     * <p>読んだ位置: Paper-Server@HEAD src/main/java/net/minecraft/world/inventory/EnchantmentMenu.java:178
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


    /** AnvilDamagedEvent に登録があるか。 */
    public static boolean anvilDamagedListening() {
        return ShifuEvents.listening(com.destroystokyo.paper.event.block.AnvilDamagedEvent.getHandlerList());
    }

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

    /** 1.18.2 の CraftEnchantment に nms から引く口は無い。CraftBukkit と同じく鍵で引く。 */
    private static org.bukkit.enchantments.Enchantment bukkitEnchantment(
            final net.minecraft.world.item.enchantment.Enchantment enchantment) {
        return org.bukkit.enchantments.Enchantment.getByKey(CraftNamespacedKey.fromMinecraft(
                net.minecraft.core.Registry.ENCHANTMENT.getKey(enchantment)));
    }

    /** 1.18.2 のビーコンは MobEffect を Optional で持つ。Bukkit の型へ。 */
    private static org.bukkit.potion.PotionEffectType convert(
            final java.util.Optional<net.minecraft.world.effect.MobEffect> effect) {
        return effect.map(one -> org.bukkit.potion.PotionEffectType.getById(net.minecraft.world.effect.MobEffect.getId(one)))
                .orElse(null);
    }

    /**
     * PrepareAnvilEvent。金床の結果の枠に置いた直後。イベントの結果を枠に置き直す(Paper の callPrepareAnvilEvent が置く)。
     *
     * <p>読んだ位置(Paper 1.15.2): Paper-Server の net/minecraft/world/inventory/AnvilMenu.java(createResult)、
     * org/bukkit/craftbukkit/event/CraftEventFactory.java(callPrepareAnvilEvent)
     */
    public static void prepareAnvil(final net.minecraft.world.inventory.AnvilMenu menu, final ItemStack result) {
        if (!ShifuEvents.listening(org.bukkit.event.inventory.PrepareAnvilEvent.getHandlerList())) {
            return;
        }

        org.bukkit.craftbukkit.event.CraftEventFactory.callPrepareAnvilEvent(menu.getBukkitView(), result);
    }

    // PrepareGrindstoneEvent は 1.15.1 の Paper に無い(1.15.2 から)
}
