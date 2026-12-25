// CommandBoxes.java @26.4.1..
// SPDX-License-Identifier: GPL-3.0-only
package dev.shifu.command;

import com.google.common.collect.MapMaker;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.RootCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStackSuggestionContext;
import io.papermc.paper.command.brigadier.PaperCommandSourceStack;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.commands.CommandBox;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * 26.4.1 の vanilla が構文の解析用({@code ParseBox})と補完用({@code SuggestionBox})に分けたコマンドツリーに、
 * プラグインのコマンドを後から足せるようにする。
 *
 * <p>分けたツリーの述語と補完は {@code CommandSourceStack} を受け取らない。vanilla は {@code PermissionProviderCheck} と
 * {@code CustomSuggestion} のほかを例外にする。Paper は解析の文脈に {@code CommandSourceStack} を持たせて渡す。
 * 文脈は record なので、Shifu はフィールドを足さずに、文脈ごとの送り手をここで持つ。プラグインの述語を 1 つも
 * 変換していなければ何も持たない。
 *
 * <p>読んだ位置(Paper 26.4.1): paper-server patches/sources/net/minecraft/commands/CommandBox.java.patch、
 * ParseContext.java.patch、suggestions/CustomSuggestion.java.patch
 */
public final class CommandBoxes {
    /** 変換したばかりのツリーの根と変換器。{@code CommandBox} のコンストラクタが取り出す。 */
    private record Converted(RootCommandNode<?> root, CommandBox.NodeConverter<?, ?> converter) {
    }

    /** API の述語。{@code CommandBox} の述語の検査を通すための印を兼ねる。 */
    public record Requirement<T extends PermissionSetSupplier>(Predicate<Object> original) implements Predicate<T> {
        @Override
        public boolean test(final T context) {
            return this.original.test(stackOf(context));
        }
    }

    private static final ThreadLocal<Converted> CONVERTED = new ThreadLocal<>();
    private static final ThreadLocal<CommandSourceStack> SENDER = new ThreadLocal<>();
    private static final Map<ParseContext, CommandSourceStack> SENDERS = new MapMaker().weakKeys().makeMap();
    private static volatile boolean needed;

    private CommandBoxes() {
    }

    /** {@code CommandBox.NodeConverter.convert} の末尾から。 */
    public static void converted(final RootCommandNode<?> root, final CommandBox.NodeConverter<?, ?> converter) {
        CONVERTED.set(new Converted(root, converter));
    }

    /** {@code CommandBox} のコンストラクタから。その根を作った変換器。packet から作ったツリーなら null。 */
    @SuppressWarnings("unchecked")
    public static <I extends PermissionSetSupplier, O extends PermissionSetSupplier> CommandBox.NodeConverter<I, O> converterOf(final RootCommandNode<O> root) {
        final Converted last = CONVERTED.get();
        CONVERTED.remove();

        return last != null && last.root() == root ? (CommandBox.NodeConverter<I, O>) last.converter() : null;
    }

    /** {@code CommandBox.convertNodePermissionCheck} から。vanilla の知らない述語を包む。 */
    @SuppressWarnings("unchecked")
    public static <T extends PermissionSetSupplier> Predicate<T> requirement(final Predicate<?> original) {
        needed = true;

        return new Requirement<>((Predicate<Object>) original);
    }

    /** {@code CustomSuggestion.castOrThrow} から。vanilla の知らない補完を、サーバーに聞く補完として包む。 */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static <T> CustomSuggestion.BrigadierWrapper<T> suggestion(final SuggestionProvider<T> original) {
        return new CustomSuggestion.BrigadierWrapper<>((ServerOnlyCustomSuggestion) (server, context, builder) ->
                original.getSuggestions(((CommandContext) context).copyFor(stackOf(context.getSource())), builder));
    }

    /** {@code ParseContext.of} から。次に作る文脈の送り手を置く。 */
    public static void sender(final CommandSourceStack sender) {
        if (needed) {
            SENDER.set(sender);
        }
    }

    /** {@code ParseContext.of} から。 */
    public static void sender(final ServerPlayer sender) {
        if (needed) {
            SENDER.set(sender.createCommandSourceStack());
        }
    }

    /** {@code ParseContext.Simple} のコンストラクタから。 */
    public static void bind(final ParseContext context) {
        final CommandSourceStack sender = SENDER.get();

        if (sender != null) {
            SENDER.remove();
            SENDERS.put(context, sender);
        }
    }

    /** vanilla の引数の型の解析に渡す source。包んだものだけを解析の文脈に直す。 */
    public static Object parseSource(final Object source) {
        return source instanceof PaperCommandSourceStack api ? ParseContext.of(api.getHandle()) : source;
    }

    /** vanilla の引数の型の補完に渡す文脈。包んだものだけを補完の文脈に直す。 */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static CommandContext<?> suggestContext(final CommandContext<?> context) {
        return context.getSource() instanceof PaperCommandSourceStack api
                ? ((CommandContext) context).copyFor(CommandSourceStackSuggestionContext.from(api.getSender(), api.getHandle()))
                : context;
    }

    /** 文脈の送り手。分からなければ、Paper と同じく権限の無い送り手。 */
    public static CommandSourceStack stackOf(final PermissionSetSupplier context) {
        if (context instanceof CommandSourceStack stack) {
            return stack;
        }

        CommandSourceStack stack = context.legacyCommandSourceStack();

        if (stack == null && context instanceof ParseContext parse) {
            stack = SENDERS.get(parse);
        }

        if (stack != null) {
            return stack;
        }

        final MinecraftServer server = MinecraftServer.getServer();

        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, server.findRespawnDimension(),
                PermissionSet.NO_PERMISSIONS, server, null);
    }
}
