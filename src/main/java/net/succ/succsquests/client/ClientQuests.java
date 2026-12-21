package net.succ.succsquests.client;

import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.QuestBook;
import net.succ.succsquests.quest.Task;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * What the server last sent: the book and the player's team progress. Plain data with no
 * client-only classes, because the packet handlers reference it on both sides.
 */
public final class ClientQuests {
    public enum State {
        /** Dependencies not complete yet. */
        LOCKED,
        /** Unlocked, nothing done yet. */
        AVAILABLE,
        /** Unlocked, some tasks done. */
        IN_PROGRESS,
        /** Complete, rewards waiting to be claimed. */
        CLAIMABLE,
        /** Complete and claimed (or no rewards). */
        DONE
    }

    private static QuestBook book = QuestBook.EMPTY;
    private static Payloads.Progress progress = new Payloads.Progress("", Map.of(), Set.of(), Set.of(), false);
    private static boolean synced;
    /** Edit mode, toggled in the quest book. Only has an effect for ops (canEdit). */
    private static boolean editMode;
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private ClientQuests() {}

    public static void addListener(Runnable r) { if (!LISTENERS.contains(r)) LISTENERS.add(r); }
    public static void removeListener(Runnable r) { LISTENERS.remove(r); }

    // A book being received: title, chapter order, and the chapters that arrived so far
    private static String pendingTitle;
    private static List<String> pendingOrder;
    private static final Map<String, Chapter> pendingChapters = new HashMap<>();

    private static net.succ.succsquests.quest.BookSettings pendingSettings = net.succ.succsquests.quest.BookSettings.DEFAULT;
    private static List<net.succ.succsquests.quest.ChapterGroup> pendingGroups = List.of();
    private static final List<net.succ.succsquests.quest.RewardTable> pendingTables = new ArrayList<>();
    private static int pendingTableCount;

    public static void startBook(String title, List<String> chapterIds, net.succ.succsquests.quest.BookSettings settings,
                                 List<net.succ.succsquests.quest.ChapterGroup> groups, int tableCount) {
        pendingSettings = settings;
        pendingGroups = List.copyOf(groups);
        pendingTableCount = tableCount;
        pendingTables.clear();
        pendingTitle = title;
        pendingOrder = List.copyOf(chapterIds);
        pendingChapters.clear();
        finishBook();
    }

    public static void addTables(List<net.succ.succsquests.quest.RewardTable> tables) {
        if (pendingOrder == null) return;
        pendingTables.addAll(tables);
        finishBook();
    }

    public static void addChapter(Chapter chapter) {
        if (pendingOrder == null || !pendingOrder.contains(chapter.id())) return;
        pendingChapters.put(chapter.id(), chapter);
        finishBook();
    }

    /** Once every chapter and table has arrived, the new book replaces the old one. */
    private static void finishBook() {
        if (pendingOrder == null || pendingChapters.size() < pendingOrder.size() || pendingTables.size() < pendingTableCount) return;
        List<Chapter> chapters = new ArrayList<>();
        for (String id : pendingOrder) chapters.add(pendingChapters.get(id));
        String title = pendingTitle;
        pendingOrder = null;
        pendingChapters.clear();
        setBook(new QuestBook(title, chapters, pendingSettings, pendingGroups, List.copyOf(pendingTables)));
        pendingTables.clear();
    }

    // ---------------------------------------------------------------- pins and emergency items

    private static List<String> pinned = List.of();
    private static boolean autoPin;
    /** When (System.currentTimeMillis) the emergency items can be taken again. */
    private static long emergencyReady;

    public static List<String> pinned() { return pinned; }
    public static boolean isPinned(Quest quest) { return pinned.contains(quest.id()); }
    public static boolean autoPin() { return autoPin; }

    public static void onPinned(List<String> quests, boolean auto) {
        pinned = List.copyOf(quests);
        autoPin = auto;
        LISTENERS.forEach(Runnable::run);
    }

    public static void onEmergencyCooldown(int seconds) {
        emergencyReady = System.currentTimeMillis() + seconds * 1000L;
        LISTENERS.forEach(Runnable::run);
    }

    /** Seconds until the emergency items can be taken again; 0 = now. */
    public static int emergencySecondsLeft() {
        return (int) Math.max(0, (emergencyReady - System.currentTimeMillis() + 999) / 1000);
    }

    /** Linear or flexible for this quest; flexible quests' tasks can be done before it unlocks. */
    public static boolean canProgress(Quest quest) {
        return net.succ.succsquests.quest.QuestLogic.canProgress(book, VIEW, quest);
    }

    public static void setBook(QuestBook newBook) {
        book = newBook;
        synced = true;
        LISTENERS.forEach(Runnable::run);
    }

    public static void setProgress(Payloads.Progress p) {
        progress = p;
        LISTENERS.forEach(Runnable::run);
    }

    public static void clear() {
        book = QuestBook.EMPTY;
        progress = new Payloads.Progress("", Map.of(), Set.of(), Set.of(), false);
        synced = false;
        pinned = List.of();
        autoPin = false;
        emergencyReady = 0;
        stages = Set.of();
        LISTENERS.forEach(Runnable::run);
    }

    /** A toast reward's popup. Called from the packet handler, only on the client. */
    public static void onToast(String title, String description, net.minecraft.world.item.ItemStack icon) {
        ClientHooks.showToast(title, description, icon);
    }

    /** Called from the packet handler, only on the client. */
    public static void onQuestCompleted(String questId) {
        book.quest(questId).ifPresent(ClientHooks::showCompletedToast);
    }

    private static java.util.Set<String> stages = java.util.Set.of();

    public static void setStages(java.util.List<String> list) { stages = java.util.Set.copyOf(list); }
    /** The player's game stages, as the server last sent them. */
    public static boolean hasStage(String stage) { return stages.contains(stage); }

    public static boolean isSynced() { return synced; }
    public static QuestBook book() { return book; }
    public static Payloads.Progress progress() { return progress; }
    public static boolean canEdit() { return progress.canEdit(); }
    public static boolean editing() { return editMode && canEdit(); }
    public static void setEditMode(boolean on) { editMode = on; }

    public static long progress(Task task) {
        return Math.min(task.target(), progress.tasks().getOrDefault(task.id(), 0L));
    }

    public static boolean isComplete(Quest quest) { return progress.completed().contains(quest.id()); }

    /** The synced progress, in the form the shared rules (QuestLogic) need. */
    private static final net.succ.succsquests.quest.QuestLogic.Progress VIEW = new net.succ.succsquests.quest.QuestLogic.Progress() {
        @Override public boolean isComplete(String questId) { return progress.completed().contains(questId); }
        @Override public long task(String taskId) { return progress.tasks().getOrDefault(taskId, 0L); }
    };

    public static boolean isUnlocked(Quest quest) {
        return net.succ.succsquests.quest.QuestLogic.isUnlocked(book, VIEW, quest);
    }

    /** A dependency is a quest (completed) or, as in FTB Quests, a single task (done). Unknown ids don't block. */
    public static boolean isDependencyMet(String dep) {
        if (book.quest(dep).isPresent()) return progress.completed().contains(dep);
        var task = book.task(dep);
        if (task.isPresent()) return progress(task.get()) >= task.get().target();
        return true;
    }

    public static boolean isVisible(Quest quest) {
        return editing() || net.succ.succsquests.quest.QuestLogic.isVisible(book, VIEW, quest);
    }

    /** "Hide details until startable": tasks and description stay hidden while it's locked. */
    public static boolean detailsHidden(Quest quest) {
        return !editing() && quest.options().hideDetailsUntilStartable() && !isUnlocked(quest);
    }

    /** "Hide text until complete": the description stays hidden until it's done. */
    public static boolean textHidden(Quest quest) {
        return !editing() && (detailsHidden(quest) || (quest.options().hideTextUntilComplete() && !isComplete(quest)));
    }

    /** Rewards shown in the book: invisible automatic ones aren't (FTB auto: invisible). */
    public static java.util.List<net.succ.succsquests.quest.Reward> shownRewards(Quest quest) {
        return quest.rewards().stream()
                .filter(r -> editing() || book.autoClaim(quest, r.id()) != net.succ.succsquests.quest.QuestOptions.AutoClaim.INVISIBLE).toList();
    }

    public static boolean isAutomatic(Quest quest, net.succ.succsquests.quest.Reward reward) {
        return book.autoClaim(quest, reward.id()).automatic();
    }

    public static State state(Quest quest) {
        if (isComplete(quest)) {
            boolean claimable = !net.succ.succsquests.quest.QuestLogic.manualRewards(book, quest).isEmpty()
                    && !progress.claimed().contains(quest.id());
            return claimable ? State.CLAIMABLE : State.DONE;
        }
        if (!isUnlocked(quest)) return State.LOCKED;
        boolean any = quest.tasks().stream().anyMatch(t -> progress(t) > 0);
        return any ? State.IN_PROGRESS : State.AVAILABLE;
    }
}
