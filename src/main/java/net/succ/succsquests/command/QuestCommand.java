package net.succ.succsquests.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.neoforged.fml.loading.FMLPaths;
import net.succ.succsquests.data.QuestFiles;
import net.succ.succsquests.data.ftb.FtbFormat;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.QuestBook;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import net.succ.succsquests.quest.Quest;

import java.util.Collection;
import java.util.List;
import java.util.stream.StreamSupport;

import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.greedyString;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /quests reload | complete | reset | reset_all. All need op (permission level 2). */
public final class QuestCommand {
    private static final SuggestionProvider<CommandSourceStack> QUESTS = (ctx, b) -> SharedSuggestionProvider.suggest(
            StreamSupport.stream(QuestManager.book().allQuests().spliterator(), false).map(Quest::id), b);

    private QuestCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("quests").requires(s -> s.hasPermission(2))
                .then(literal("reload").executes(ctx -> {
                    QuestManager.load(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Component.literal("Reloaded the quest book."), true);
                    return 1;
                }))
                .then(literal("complete").then(argument("quest", word()).suggests(QUESTS)
                        .executes(ctx -> forQuest(ctx, List.of(ctx.getSource().getPlayerOrException()), true))
                        .then(argument("players", EntityArgument.players())
                                .executes(ctx -> forQuest(ctx, EntityArgument.getPlayers(ctx, "players"), true)))))
                .then(literal("reset").then(argument("quest", word()).suggests(QUESTS)
                        .executes(ctx -> forQuest(ctx, List.of(ctx.getSource().getPlayerOrException()), false))
                        .then(argument("players", EntityArgument.players())
                                .executes(ctx -> forQuest(ctx, EntityArgument.getPlayers(ctx, "players"), false)))))
                .then(literal("import_ftb")
                        .executes(ctx -> importFtb(ctx, FMLPaths.GAMEDIR.get().resolve("config/ftbquests/quests").toString()))
                        .then(argument("folder", greedyString()).executes(ctx -> importFtb(ctx, getString(ctx, "folder")))))
                .then(literal("reset_all")
                        .executes(ctx -> resetAll(ctx, List.of(ctx.getSource().getPlayerOrException())))
                        .then(argument("players", EntityArgument.players())
                                .executes(ctx -> resetAll(ctx, EntityArgument.getPlayers(ctx, "players"))))));
    }

    private static int forQuest(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, boolean complete)
            throws CommandSyntaxException {
        String id = getString(ctx, "quest");
        Quest quest = QuestManager.book().quest(id).orElse(null);
        if (quest == null) {
            ctx.getSource().sendFailure(Component.literal("No quest with id " + id));
            return 0;
        }
        for (ServerPlayer player : players) {
            if (complete) QuestManager.forceComplete(player.server, QuestManager.teamOf(player), quest);
            else QuestManager.reset(player.server, QuestManager.teamOf(player), quest);
        }
        ctx.getSource().sendSuccess(() -> Component.literal((complete ? "Completed " : "Reset ") + quest.displayTitle()
                + " for " + players.size() + " player(s)' team(s)."), true);
        return players.size();
    }

    /**
     * Reads an FTB Quests book (same file format as ours) and adds its chapters, replacing chapters
     * with the same name. Quest ids are kept, so importing again updates the same quests.
     */
    private static int importFtb(CommandContext<CommandSourceStack> ctx, String folder) {
        CommandSourceStack src = ctx.getSource();
        Path dir = Path.of(folder);
        if (!dir.isAbsolute()) dir = FMLPaths.GAMEDIR.get().resolve(folder);
        try {
            FtbFormat.Loaded loaded = FtbFormat.read(dir, src.getServer().registryAccess());
            QuestBook book = QuestManager.book();
            List<Chapter> chapters = new ArrayList<>(book.chapters());
            for (Chapter imported : loaded.book().chapters()) {
                chapters.removeIf(c -> c.id().equals(imported.id()));
                chapters.add(imported);
            }
            QuestFiles.mergeRaw(loaded.raw());
            QuestManager.setBook(src.getServer(), book.withChapters(chapters));
            src.sendSuccess(() -> Component.literal("Imported " + loaded.book().chapters().size() + " chapters, " + loaded.quests() + " quests, "
                    + loaded.tasks() + " tasks and " + loaded.rewards() + " rewards from " + folder + "."), true);
            if (!loaded.notes().isEmpty()) {
                src.sendSuccess(() -> Component.literal("Kept in the files but not fully used here:").withStyle(ChatFormatting.YELLOW), false);
                loaded.notes().forEach((what, n) -> src.sendSuccess(() -> Component.literal("  " + n + "x " + what).withStyle(ChatFormatting.GRAY), false));
            }
            return loaded.quests();
        } catch (IOException | RuntimeException e) {
            src.sendFailure(Component.literal("Import failed: " + e.getMessage()));
            return 0;
        }
    }

    private static int resetAll(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) QuestManager.resetAll(player.server, QuestManager.teamOf(player));
        ctx.getSource().sendSuccess(() -> Component.literal("Reset all quest progress for " + players.size() + " player(s)' team(s)."), true);
        return players.size();
    }
}
