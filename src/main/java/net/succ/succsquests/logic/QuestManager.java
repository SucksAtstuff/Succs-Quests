package net.succ.succsquests.logic;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsclaims.api.SuccsTeams;
import net.succ.succsquests.SuccsQuests;
import net.succ.succsquests.data.ProgressData;
import net.succ.succsquests.data.ProgressData.TeamProgress;
import net.succ.succsquests.data.QuestFiles;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestBook;
import net.succ.succsquests.quest.QuestLogic;
import net.succ.succsquests.quest.RewardTable;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.Task;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side quest logic: the loaded book, progress updates, completion and rewards. A task only
 * makes progress while its quest is unlocked (all dependencies complete) and not yet complete.
 * Clients are updated once per tick for every team that changed.
 */
public final class QuestManager {
    private static QuestBook book = QuestBook.EMPTY;
    private static final boolean CREATE = net.neoforged.fml.ModList.get().isLoaded("create");
    private static final Set<UUID> dirtyTeams = new HashSet<>();
    private static boolean bookDirty;

    private QuestManager() {}

    public static QuestBook book() {
        return book;
    }

    public static void load(MinecraftServer server) {
        book = QuestFiles.load(server.registryAccess());
        bookDirty = true;
        SuccsQuests.LOGGER.info("Loaded {} chapter(s) of quests", book.chapters().size());
    }

    /** Replaces the book (from the editor) and saves it to the files. */
    public static void setBook(MinecraftServer server, QuestBook newBook) throws IOException {
        QuestFiles.save(newBook, server.registryAccess());
        book = newBook;
        bookDirty = true;
        server.getPlayerList().getPlayers().forEach(p -> markDirty(teamOf(p)));
    }

    /** Replaces the book without saving it (GameTests use their own book and must not touch the files). */
    public static void setBookInMemory(QuestBook newBook) {
        book = newBook;
        bookDirty = true;
    }

    public static UUID teamOf(ServerPlayer player) {
        return SuccsTeams.teamId(player.server, player.getUUID());
    }

    /** See QuestLogic: all/one/N dependencies, completed or just started. */
    public static boolean isUnlocked(TeamProgress progress, Quest quest) {
        return QuestLogic.isUnlocked(book, progress, quest);
    }

    public static boolean isDone(TeamProgress progress, Task task) {
        return progress.task(task.id()) >= task.target();
    }

    public static void markDirty(UUID team) {
        dirtyTeams.add(team);
    }

    // ---------------------------------------------------------------- progress

    /** Sets a task's progress (clamped to its target) if its quest is active, and completes the quest when all tasks are done. */
    public static void setProgress(MinecraftServer server, UUID team, Task task, long value) {
        Quest quest = book.questOfTask(task.id()).orElse(null);
        if (quest == null) return;
        ProgressData data = ProgressData.get(server);
        TeamProgress progress = data.team(team);
        if (progress.isComplete(quest.id()) || !QuestLogic.canProgress(book, progress, quest)) return;
        long clamped = Math.max(0, Math.min(task.target(), value));
        if (clamped <= progress.task(task.id())) return; // progress only goes up
        boolean wasStarted = QuestLogic.isStarted(progress, quest);
        data.setTask(team, task.id(), clamped);
        markDirty(team);
        if (!wasStarted) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.succ.succsquests.api.SuccsQuestsEvent.QuestStarted(server, team, quest));
        if (clamped >= task.target()) {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.succ.succsquests.api.SuccsQuestsEvent.TaskCompleted(server, team, quest, task));
        }
        checkComplete(server, team, quest);
        // Quests that need just this task (FTB task dependencies) may be able to complete now
        if (clamped >= task.target()) {
            for (Quest other : book.allQuests()) if (other.dependencies().contains(task.id())) checkComplete(server, team, other);
        }
    }

    public static void addProgress(MinecraftServer server, UUID team, Task task, long amount) {
        setProgress(server, team, task, ProgressData.get(server).team(team).task(task.id()) + amount);
    }

    private static void checkComplete(MinecraftServer server, UUID team, Quest quest) {
        TeamProgress progress = ProgressData.get(server).team(team);
        if (progress.isComplete(quest.id()) || !isUnlocked(progress, quest)) return;
        if (!QuestLogic.tasksComplete(progress, quest)) return;
        completeQuest(server, team, quest);
    }

    private static void completeQuest(MinecraftServer server, UUID team, Quest quest) {
        ProgressData.get(server).complete(team, quest.id(), System.currentTimeMillis());
        markDirty(team);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.succ.succsquests.api.SuccsQuestsEvent.QuestCompleted(server, team, quest));
        for (UUID member : SuccsTeams.team(server, team).map(SuccsTeams.TeamInfo::members).orElse(Set.of(team))) {
            ServerPlayer player = server.getPlayerList().getPlayer(member);
            if (player == null) continue; // offline members get automatic rewards when they log in
            if (!quest.options().disableToast() && net.succ.succsquests.network.Network.canSend(player, Payloads.QuestCompleted.TYPE)) {
                PacketDistributor.sendToPlayer(player, new Payloads.QuestCompleted(quest.id()));
            }
            giveAutomaticRewards(player, quest);
        }
        // A repeatable quest with only automatic rewards starts over right away
        if (quest.options().repeatable() && QuestLogic.manualRewards(book, quest).isEmpty()) reset(server, team, quest);
        // Quests that were only waiting for this one (no tasks, or flexible ones with their tasks done) complete now
        for (Quest other : book.allQuests()) {
            if (other.dependencies().contains(quest.id()) || quest.tasks().stream().anyMatch(t -> other.dependencies().contains(t.id()))) {
                checkComplete(server, team, other);
            }
        }
    }

    /**
     * Checks the tasks that are about the player's current state: items they hold, where they are,
     * advancements and XP level. Called every second for online players.
     */
    public static void poll(ServerPlayer player) {
        MinecraftServer server = player.server;
        UUID team = teamOf(player);
        TeamProgress progress = ProgressData.get(server).team(team);
        for (Quest quest : book.allQuests()) {
            if (progress.isComplete(quest.id()) || !QuestLogic.canProgress(book, progress, quest)) continue;
            if (quest.tasks().isEmpty()) {
                checkComplete(server, team, quest);
                continue;
            }
            for (Task task : quest.tasks()) {
                if (isDone(progress, task)) continue;
                switch (task) {
                    case Task.ItemTask item when !item.consume() && !item.onlyFromCrafting() -> setProgress(server, team, task, countItems(player, item));
                    case Task.StageTask stage -> {
                        boolean has = stage.teamStage()
                                ? onlineMembers(server, team).stream().anyMatch(m -> Stages.has(m, stage.stage()))
                                : Stages.has(player, stage.stage());
                        if (has) setProgress(server, team, task, 1);
                    }
                    case Task.LocationTask loc -> {
                        if (loc.matches(player.level().dimension(), player.getX(), player.getY(), player.getZ())) setProgress(server, team, task, 1);
                    }
                    case Task.AdvancementTask adv -> {
                        AdvancementHolder holder = server.getAdvancements().get(adv.advancement());
                        if (holder != null) {
                            var p = player.getAdvancements().getOrStartProgress(holder);
                            var criterion = adv.criterion().isEmpty() ? null : p.getCriterion(adv.criterion());
                            if (criterion != null ? criterion.isDone() : p.isDone()) setProgress(server, team, task, 1);
                        }
                    }
                    case Task.XpTask xp -> setProgress(server, team, task, player.experienceLevel);
                    case Task.FluidTask fluid -> setProgress(server, team, task, TaskChecks.fluidAmount(player, fluid.fluid()));
                    case Task.StatTask stat -> setProgress(server, team, task, TaskChecks.stat(player, stat.stat()));
                    case Task.StructureTask st -> {
                        if (TaskChecks.inStructure(player, st.structure())) setProgress(server, team, task, 1);
                    }
                    case Task.BiomeTask biome -> {
                        if (TaskChecks.inBiome(player, biome.biome())) setProgress(server, team, task, 1);
                    }
                    case Task.StressTask stress when CREATE ->
                            setProgress(server, team, task, (long) net.succ.succsquests.compat.create.CreateTasks.capacityNear(player, stress.radius()));
                    case Task.SpeedTask speed when CREATE ->
                            setProgress(server, team, task, (long) net.succ.succsquests.compat.create.CreateTasks.speedNear(player, speed.radius()));
                    default -> {}
                }
            }
        }
    }

    /** How long each player has been looking at each observation task's target (ticks). */
    private static final Map<UUID, Map<String, Long>> observing = new java.util.HashMap<>();

    /** Called every few ticks: observation tasks count while the player keeps looking at the target. */
    public static void observe(ServerPlayer player, int ticks) {
        UUID team = teamOf(player);
        TeamProgress progress = ProgressData.get(player.server).team(team);
        Map<String, Long> mine = observing.computeIfAbsent(player.getUUID(), k -> new java.util.HashMap<>());
        for (Quest quest : book.allQuests()) {
            if (progress.isComplete(quest.id()) || !QuestLogic.canProgress(book, progress, quest)) continue;
            for (Task task : quest.tasks()) {
                if (!(task instanceof Task.ObservationTask ob) || isDone(progress, task)) continue;
                if (TaskChecks.observes(player, ob)) {
                    long t = mine.merge(ob.id(), (long) ticks, Long::sum);
                    if (t >= ob.ticks()) setProgress(player.server, team, task, 1);
                } else {
                    mine.remove(ob.id());
                }
            }
        }
    }

    public static void forgetPlayer(UUID player) {
        observing.remove(player);
        sentStages.remove(player);
    }

    public static void onKill(ServerPlayer player, EntityType<?> type) {
        UUID team = teamOf(player);
        for (Quest quest : book.allQuests()) {
            for (Task task : quest.tasks()) {
                if (task instanceof Task.KillTask kill && kill.matches(type)) addProgress(player.server, team, task, 1);
            }
        }
    }

    /** The player pressed the button on a task: tick a checkmark, or hand in items. */
    public static void taskAction(ServerPlayer player, String taskId) {
        Task task = book.task(taskId).orElse(null);
        if (task == null) return;
        UUID team = teamOf(player);
        switch (task) {
            case Task.CheckmarkTask check -> setProgress(player.server, team, check, 1);
            case Task.UnknownTask unknown -> setProgress(player.server, team, unknown, 1);
            case Task.ItemTask item when item.consume() && !item.onlyFromCrafting() -> submit(player, team, item);
            default -> {}
        }
    }

    private static void submit(ServerPlayer player, UUID team, Task.ItemTask task) {
        TeamProgress progress = ProgressData.get(player.server).team(team);
        Quest quest = book.questOfTask(task.id()).orElse(null);
        if (quest == null || progress.isComplete(quest.id()) || !QuestLogic.canProgress(book, progress, quest)) return;
        long needed = task.target() - progress.task(task.id());
        long taken = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && taken < needed; i++) {
            ItemStack stack = inv.getItem(i);
            if (!task.matches(stack)) continue;
            int take = (int) Math.min(stack.getCount(), needed - taken);
            stack.shrink(take);
            taken += take;
        }
        if (taken > 0) {
            inv.setChanged();
            addProgress(player.server, team, task, taken);
        }
    }

    public static long countItems(ServerPlayer player, Task.ItemTask task) {
        long count = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (task.matches(stack)) count += stack.getCount();
        }
        return count;
    }

    // ---------------------------------------------------------------- rewards

    public static void claim(ServerPlayer player, String questId) {
        claim(player, questId, Map.of());
    }

    /** @param choices for "choice" table rewards: reward id -> index of the picked table entry */
    public static void claim(ServerPlayer player, String questId, Map<String, Integer> choices) {
        Quest quest = book.quest(questId).orElse(null);
        if (quest == null) return;
        for (Reward r : QuestLogic.manualRewards(book, quest)) {
            if (r instanceof Reward.TableReward t && t.kind() == Reward.TableReward.Kind.CHOICE) {
                int size = book.table(t.table()).map(table -> table.entries().size()).orElse(0);
                Integer pick = choices.get(r.id());
                if (size > 0 && (pick == null || pick < 0 || pick >= size)) return; // the client asks the player first
            }
        }
        currentChoices = choices;
        UUID team = teamOf(player);
        ProgressData data = ProgressData.get(player.server);
        TeamProgress progress = data.team(team);
        if (!progress.isComplete(questId) || progress.hasClaimed(player.getUUID(), questId)) return;
        data.claim(team, player.getUUID(), questId);
        for (Reward reward : QuestLogic.manualRewards(book, quest)) giveOnce(player, team, quest, reward);
        currentChoices = Map.of();
        markDirty(team);
        // Repeatable quests start over once their rewards are claimed
        if (quest.options().repeatable()) reset(player.server, team, quest);
    }

    /**
     * Rewards set to be claimed automatically (FTB "auto"), e.g. commands that run when a quest is
     * completed. Given once per player (or once per team for team rewards).
     */
    public static void giveAutomaticRewards(ServerPlayer player, Quest quest) {
        UUID team = teamOf(player);
        ProgressData data = ProgressData.get(player.server);
        TeamProgress progress = data.team(team);
        List<Reward> auto = QuestLogic.automaticRewards(book, quest);
        if (auto.isEmpty() || !progress.isComplete(quest.id()) || progress.hasClaimed(player.getUUID(), quest.id() + ProgressData.AUTO)) return;
        data.claim(team, player.getUUID(), quest.id() + ProgressData.AUTO);
        for (Reward reward : auto) giveOnce(player, team, quest, reward);
        // Nothing left to claim by hand: count the quest as claimed
        if (QuestLogic.manualRewards(book, quest).isEmpty()) data.claim(team, player.getUUID(), quest.id());
        markDirty(team);
    }

    /** Claims every quest with rewards waiting, except ones where the player has to choose a reward or that are left out of it. */
    public static int claimAll(ServerPlayer player) {
        TeamProgress progress = ProgressData.get(player.server).team(teamOf(player));
        int claimed = 0;
        for (Quest quest : book.allQuests()) {
            if (!progress.isComplete(quest.id()) || progress.hasClaimed(player.getUUID(), quest.id())) continue;
            if (!QuestLogic.inClaimAll(book, quest)) continue;
            claim(player, quest.id());
            claimed++;
        }
        return claimed;
    }

    /** Choices for the claim being handled right now (choice rewards read them in give). */
    private static Map<String, Integer> currentChoices = Map.of();

    /** Automatic rewards for quests completed while the player was offline. */
    public static void giveMissedAutomaticRewards(ServerPlayer player) {
        TeamProgress progress = ProgressData.get(player.server).team(teamOf(player));
        for (Quest quest : book.allQuests()) {
            if (progress.isComplete(quest.id())) giveAutomaticRewards(player, quest);
        }
    }

    /** Gives a reward, unless it's a team reward a teammate already got. */
    private static void giveOnce(ServerPlayer player, UUID team, Quest quest, Reward reward) {
        if (quest.options().teamRewards().contains(reward.id())) {
            ProgressData data = ProgressData.get(player.server);
            if (data.team(team).teamRewardGiven(reward.id())) return;
            data.giveTeamReward(team, reward.id());
        }
        give(player, reward);
    }

    private static void give(ServerPlayer player, Reward reward) {
        give(player, reward, 0);
    }

    private static void give(ServerPlayer player, Reward reward, int depth) {
        if (depth > 4) return; // tables that contain table rewards: stop runaway loops
        switch (reward) {
            case Reward.TableReward t -> {
                RewardTable table = book.table(t.table()).orElse(null);
                if (table == null || table.entries().isEmpty()) return;
                var random = player.getRandom();
                switch (t.kind()) {
                    case CHOICE -> {
                        Integer pick = currentChoices.get(t.id());
                        // Automatic choice rewards can't ask, so they pick at random
                        var entry = pick != null && pick >= 0 && pick < table.entries().size() ? table.entries().get(pick) : table.pick(random);
                        if (entry != null) give(player, entry.reward(), depth + 1);
                    }
                    case RANDOM -> {
                        var entry = table.pick(random);
                        if (entry != null) give(player, entry.reward(), depth + 1);
                    }
                    case LOOT -> table.pick(random, Math.max(1, table.lootSize())).forEach(e -> give(player, e.reward(), depth + 1));
                    case ALL -> table.entries().forEach(e -> give(player, e.reward(), depth + 1));
                }
            }
            case Reward.ToastReward toast -> {
                if (net.succ.succsquests.network.Network.canSend(player, Payloads.ShowToast.TYPE)) {
                    PacketDistributor.sendToPlayer(player, new Payloads.ShowToast(toast.toastTitle(), toast.description(), toast.icon()));
                }
            }
            case Reward.ItemReward item -> {
                // In full stacks, so big counts work
                int left = item.amount();
                int max = Math.max(1, item.item().getMaxStackSize());
                while (left > 0) {
                    ItemStack stack = item.item().copyWithCount(Math.min(left, max));
                    left -= stack.getCount();
                    if (!player.getInventory().add(stack)) player.drop(stack, false);
                }
            }
            case Reward.XpReward xp -> {
                if (xp.levels()) player.giveExperienceLevels(xp.amount());
                else player.giveExperiencePoints(xp.amount());
            }
            case Reward.UnknownReward unknown -> {
                // FTB's "custom" rewards are for scripts (KubeJS); other unknown types give nothing
                if (unknown.ftbType().equals("custom")) {
                    Quest quest = book.allQuests().stream().filter(q -> q.rewards().contains(reward)).findFirst().orElse(null);
                    if (quest != null) {
                        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                                new net.succ.succsquests.api.SuccsQuestsEvent.CustomReward(player, teamOf(player), quest, reward));
                    }
                }
            }
            case Reward.StageReward stage -> Stages.set(player, stage.stage(), !stage.remove());
            case Reward.CommandReward cmd -> {
                String command = cmd.command().replace("@p", player.getGameProfile().getName());
                player.server.getCommands().performPrefixedCommand(
                        player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
            }
        }
    }

    // ---------------------------------------------------------------- admin

    public static void forceComplete(MinecraftServer server, UUID team, Quest quest) {
        ProgressData data = ProgressData.get(server);
        for (Task task : quest.tasks()) data.setTask(team, task.id(), task.target());
        if (!data.team(team).isComplete(quest.id())) completeQuest(server, team, quest);
        markDirty(team);
    }

    public static void reset(MinecraftServer server, UUID team, Quest quest) {
        ProgressData.get(server).reset(team, quest.id(), quest.tasks().stream().map(Task::id).toList(),
                quest.rewards().stream().map(Reward::id).toList());
        markDirty(team);
    }

    public static void resetAll(MinecraftServer server, UUID team) {
        ProgressData.get(server).resetAll(team);
        markDirty(team);
    }

    // ---------------------------------------------------------------- syncing

    /** Called at the end of every server tick. */
    public static void flush(MinecraftServer server) {
        if (bookDirty) {
            bookDirty = false;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) sendBook(p);
        }
        if (dirtyTeams.isEmpty()) return;
        Set<UUID> teams = Set.copyOf(dirtyTeams);
        dirtyTeams.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (teams.contains(teamOf(p))) sendProgress(p);
        }
    }

    public static void sendBook(ServerPlayer player) {
        if (!net.succ.succsquests.network.Network.canSend(player, Payloads.BookStart.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new Payloads.BookStart(book.title(),
                book.chapters().stream().map(net.succ.succsquests.quest.Chapter::id).toList(), book.settings(), book.groups(), book.tables().size()));
        var tables = book.tables();
        for (int i = 0; i < tables.size(); i += 16) {
            PacketDistributor.sendToPlayer(player, new Payloads.BookTables(List.copyOf(tables.subList(i, Math.min(tables.size(), i + 16)))));
        }
        for (var chapter : book.chapters()) PacketDistributor.sendToPlayer(player, new Payloads.BookChapter(chapter));
    }

    public static void sendProgress(ServerPlayer player) {
        if (!net.succ.succsquests.network.Network.canSend(player, Payloads.Progress.TYPE)) return;
        UUID team = teamOf(player);
        TeamProgress p = ProgressData.get(player.server).team(team);
        String teamName = SuccsTeams.team(player.server, team).map(SuccsTeams.TeamInfo::name).orElse(player.getGameProfile().getName());
        PacketDistributor.sendToPlayer(player, new Payloads.Progress(teamName, Map.copyOf(p.taskMap()), Set.copyOf(p.completedQuests()),
                Set.copyOf(p.claimedBy(player.getUUID())), player.hasPermissions(2)));
    }

    // ---------------------------------------------------------------- crafting, loot crates

    static List<ServerPlayer> onlineMembers(MinecraftServer server, UUID team) {
        List<ServerPlayer> out = new java.util.ArrayList<>();
        for (UUID member : SuccsTeams.team(server, team).map(SuccsTeams.TeamInfo::members).orElse(Set.of(team))) {
            ServerPlayer p = server.getPlayerList().getPlayer(member);
            if (p != null) out.add(p);
        }
        return out;
    }

    /** "Only from crafting" item tasks count items as they're crafted. */
    public static void onCrafted(ServerPlayer player, ItemStack crafted) {
        if (crafted.isEmpty()) return;
        UUID team = teamOf(player);
        TeamProgress progress = ProgressData.get(player.server).team(team);
        for (Quest quest : book.allQuests()) {
            if (progress.isComplete(quest.id()) || !QuestLogic.canProgress(book, progress, quest)) continue;
            for (Task task : quest.tasks()) {
                if (task instanceof Task.ItemTask item && item.onlyFromCrafting() && item.matches(crafted) && !isDone(progress, task)) {
                    addProgress(player.server, team, task, crafted.getCount());
                }
            }
        }
    }

    /** Opens a loot crate (or the whole stack): its table's loot, loot-size picks per crate. */
    public static void openCrate(ServerPlayer player, ItemStack stack, boolean all) {
        RewardTable table = net.succ.succsquests.LootCrateItem.table(book, stack).orElse(null);
        if (table == null || table.entries().isEmpty()) {
            player.sendSystemMessage(prefix().copy().append(Component.literal("This crate's reward table doesn't exist any more.").withStyle(ChatFormatting.RED)));
            return;
        }
        int count = all ? stack.getCount() : 1;
        for (int i = 0; i < count; i++) {
            for (var entry : table.pick(player.getRandom(), Math.max(1, table.lootSize()))) give(player, entry.reward(), 1);
        }
        if (!player.getAbilities().instabuild) stack.shrink(count);
        player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.BARREL_OPEN, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.1F);
    }

    /**
     * A mob killed by a player may drop a loot crate (drop_loot_crates): each crate's weight for that
     * kind of mob, against the book's "no crate" weight.
     */
    @org.jetbrains.annotations.Nullable
    public static ItemStack crateDrop(net.minecraft.world.entity.LivingEntity killed, net.minecraft.util.RandomSource random) {
        var settings = book.settings();
        if (!settings.dropLootCrates()) return null;
        var kind = killed.getType().is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES) ? net.succ.succsquests.quest.LootCrate.MobKind.BOSS
                : killed instanceof net.minecraft.world.entity.monster.Enemy ? net.succ.succsquests.quest.LootCrate.MobKind.MONSTER
                : net.succ.succsquests.quest.LootCrate.MobKind.PASSIVE;
        int total = Math.max(0, settings.noDrop().weight(kind));
        for (RewardTable t : book.tables()) total += t.crate().map(c -> Math.max(0, c.weight(kind))).orElse(0);
        if (total <= 0) return null;
        int roll = random.nextInt(total) - Math.max(0, settings.noDrop().weight(kind));
        if (roll < 0) return null;
        for (RewardTable t : book.tables()) {
            if (t.crate().isEmpty()) continue;
            roll -= Math.max(0, t.crate().get().weight(kind));
            if (roll < 0) return net.succ.succsquests.LootCrateItem.of(t.crate().get().stringId());
        }
        return null;
    }

    // ---------------------------------------------------------------- emergency items and pins

    /** Gives the book's emergency items, at most once per cooldown. */
    public static void giveEmergencyItems(ServerPlayer player) {
        var settings = book.settings();
        if (settings.emergencyItems().isEmpty()) return;
        ProgressData data = ProgressData.get(player.server);
        long now = System.currentTimeMillis();
        long left = data.emergencyTaken(player.getUUID()) + settings.emergencyCooldown() * 1000L - now;
        if (left > 0) {
            player.sendSystemMessage(prefix().copy().append(Component.literal("You can get the emergency items again in " + formatTime((int) (left / 1000) + 1) + ".")
                    .withStyle(ChatFormatting.GRAY)));
            sendEmergencyCooldown(player);
            return;
        }
        data.setEmergencyTaken(player.getUUID(), now);
        for (var stack : settings.emergencyItems()) {
            var copy = stack.copy();
            if (!player.getInventory().add(copy)) player.drop(copy, false);
        }
        sendEmergencyCooldown(player);
    }

    public static void sendEmergencyCooldown(ServerPlayer player) {
        if (!net.succ.succsquests.network.Network.canSend(player, Payloads.EmergencyCooldown.TYPE)) return;
        long left = ProgressData.get(player.server).emergencyTaken(player.getUUID()) + book.settings().emergencyCooldown() * 1000L - System.currentTimeMillis();
        PacketDistributor.sendToPlayer(player, new Payloads.EmergencyCooldown((int) Math.max(0, (left + 999) / 1000)));
    }

    static String formatTime(int seconds) {
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) return seconds / 60 + "m " + seconds % 60 + "s";
        return seconds / 3600 + "h " + seconds / 60 % 60 + "m";
    }

    public static void setPinned(ServerPlayer player, String questId, boolean on) {
        if (on && book.quest(questId).isEmpty()) return;
        ProgressData.get(player.server).setPinned(player.getUUID(), questId, on);
        sendPinned(player);
    }

    public static void setAutoPin(ServerPlayer player, boolean on) {
        ProgressData.get(player.server).setAutoPin(player.getUUID(), on);
        sendPinned(player);
    }

    public static void sendPinned(ServerPlayer player) {
        if (!net.succ.succsquests.network.Network.canSend(player, Payloads.Pinned.TYPE)) return;
        ProgressData data = ProgressData.get(player.server);
        PacketDistributor.sendToPlayer(player, new Payloads.Pinned(data.pinned(player.getUUID()), data.autoPin(player.getUUID())));
    }

    // ---------------------------------------------------------------- quest blocks

    public static String teamName(ServerPlayer player) {
        return SuccsTeams.team(player.server, teamOf(player)).map(SuccsTeams.TeamInfo::name).orElse(player.getGameProfile().getName());
    }

    /** How much more progress a task can take for a team right now: 0 if its quest is locked or done. */
    public static long room(MinecraftServer server, UUID team, Task task) {
        Quest quest = book.questOfTask(task.id()).orElse(null);
        if (quest == null) return 0;
        TeamProgress progress = ProgressData.get(server).team(team);
        if (progress.isComplete(quest.id()) || !QuestLogic.canProgress(book, progress, quest)) return 0;
        return Math.max(0, task.target() - progress.task(task.id()));
    }

    /** A detector fired: does a quest's tasks (or one task) for a team, if they can make progress on it. */
    public static void detect(MinecraftServer server, UUID team, String id) {
        Quest quest = book.quest(id).orElse(null);
        if (quest != null) {
            for (Task task : quest.tasks()) setProgress(server, team, task, task.target());
            if (quest.tasks().isEmpty()) checkComplete(server, team, quest);
            return;
        }
        book.task(id).ifPresent(task -> setProgress(server, team, task, task.target()));
    }

    /** Stages last sent to each player. */
    private static final Map<UUID, Set<String>> sentStages = new java.util.HashMap<>();

    /** Sends the player's stages if they changed (stage barriers check them on the client too). */
    public static void syncStages(ServerPlayer player) {
        if (!net.succ.succsquests.network.Network.canSend(player, Payloads.PlayerStages.TYPE)) return;
        Set<String> now = Stages.all(player);
        if (now.equals(sentStages.get(player.getUUID()))) return;
        sentStages.put(player.getUUID(), now);
        PacketDistributor.sendToPlayer(player, new Payloads.PlayerStages(List.copyOf(now)));
    }

    public static Component prefix() {
        return Component.literal("[Quests] ").withStyle(ChatFormatting.GOLD);
    }
}
