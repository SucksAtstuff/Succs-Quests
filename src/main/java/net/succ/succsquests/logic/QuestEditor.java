package net.succ.succsquests.logic;

import net.minecraft.world.item.ItemStack;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.ChapterGroup;
import net.succ.succsquests.quest.ChapterImage;
import net.succ.succsquests.quest.Ids;
import net.succ.succsquests.quest.QuestLink;
import net.succ.succsquests.quest.RewardTable;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestBook;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Edits to the quest book from the in-game editor. Each returns a new book (books are immutable);
 * the caller saves and syncs it. Throws IllegalArgumentException with a message for the editor
 * when an edit isn't allowed.
 */
public final class QuestEditor {
    private QuestEditor() {}

    /** Adds the quest to the chapter, or replaces the quest with the same id (moving it if it was in another chapter). */
    public static QuestBook upsertQuest(QuestBook book, String chapterId, Quest quest) {
        if (book.chapter(chapterId).isEmpty()) throw new IllegalArgumentException("That chapter doesn't exist any more");
        // No depending on itself, on missing quests, or on anything that (indirectly) depends on it
        List<String> deps = new ArrayList<>();
        List<String> before = book.quest(quest.id()).map(Quest::dependencies).orElse(List.of());
        for (String dep : quest.dependencies()) {
            if (dep.equals(quest.id()) || deps.contains(dep)) continue;
            // A dependency can be a quest or a single task (FTB style); keep ids we don't know if they were already there
            Quest depQuest = book.quest(dep).or(() -> book.questOfTask(dep)).orElse(null);
            if (depQuest == null) {
                if (before.contains(dep)) deps.add(dep);
                continue;
            }
            if (depQuest.id().equals(quest.id())) continue;
            if (dependsOn(book, depQuest.id(), quest.id(), new HashSet<>())) {
                throw new IllegalArgumentException("That would make a loop: " + depQuest.displayTitle() + " already needs this quest");
            }
            deps.add(dep);
        }
        Quest fixed = quest.withDependencies(deps);

        List<Chapter> chapters = new ArrayList<>();
        for (Chapter c : book.chapters()) {
            List<Quest> quests = new ArrayList<>(c.quests());
            int index = indexOf(quests, quest.id());
            if (c.id().equals(chapterId)) {
                if (index >= 0) quests.set(index, fixed);
                else quests.add(fixed);
            } else if (index >= 0) {
                quests.remove(index);
            }
            chapters.add(c.withQuests(quests));
        }
        return book.withChapters(chapters);
    }

    /** Removes a quest, and removes it (and its tasks) from other quests' dependencies. */
    public static QuestBook deleteQuest(QuestBook book, String questId) {
        Set<String> gone = new HashSet<>();
        gone.add(questId);
        book.quest(questId).ifPresent(q -> q.tasks().forEach(t -> gone.add(t.id())));
        List<Chapter> chapters = new ArrayList<>();
        for (Chapter c : book.chapters()) {
            List<Quest> quests = new ArrayList<>();
            for (Quest q : c.quests()) {
                if (q.id().equals(questId)) continue;
                if (q.dependencies().stream().anyMatch(gone::contains)) {
                    List<String> deps = new ArrayList<>(q.dependencies());
                    deps.removeAll(gone);
                    q = q.withDependencies(deps);
                }
                quests.add(q);
            }
            chapters.add(c.withQuests(quests));
        }
        return book.withChapters(chapters);
    }

    /** Creates or updates a chapter's title and icon and puts it at index (clamped). Its quests are kept. */
    /**
     * Creates or updates a chapter's title, icon and group and puts it at index (clamped). Its quests,
     * pictures and links are kept. groupTitle picks the group with that title, creates it if there's
     * none, or (empty) takes the chapter out of its group.
     */
    public static QuestBook upsertChapter(QuestBook book, String id, String title, ItemStack icon, int index, String groupTitle) {
        Chapter existing = book.chapter(id).orElse(null);
        return upsertChapter(book, id, title, icon, index, groupTitle,
                existing == null ? net.succ.succsquests.quest.QuestOptions.Progression.DEFAULT : existing.progression());
    }

    public static QuestBook upsertChapter(QuestBook book, String id, String title, ItemStack icon, int index, String groupTitle,
                                          net.succ.succsquests.quest.QuestOptions.Progression progression) {
        List<ChapterGroup> groups = new ArrayList<>(book.groups());
        String groupId = "";
        if (!groupTitle.isBlank()) {
            groupId = groups.stream().filter(g -> g.title().equalsIgnoreCase(groupTitle.trim())).map(ChapterGroup::id).findFirst().orElse("");
            if (groupId.isEmpty()) {
                groupId = Ids.random();
                groups.add(new ChapterGroup(groupId, groupTitle.trim()));
            }
        }
        List<Chapter> chapters = new ArrayList<>(book.chapters());
        int current = -1;
        for (int i = 0; i < chapters.size(); i++) if (chapters.get(i).id().equals(id)) current = i;
        Chapter old = current >= 0 ? chapters.remove(current) : new Chapter(id, title, Optional.empty(), List.of());
        Chapter updated = old.withMeta(title.isBlank() ? "Chapter" : title, icon.isEmpty() ? Optional.empty() : Optional.of(icon), groupId)
                .withProgression(progression);
        chapters.add(Math.max(0, Math.min(chapters.size(), index)), updated);
        // Groups nobody uses any more go away
        java.util.Set<String> used = new HashSet<>();
        chapters.forEach(c -> used.add(c.group()));
        groups.removeIf(g -> !used.contains(g.id()));
        return book.withChapters(chapters).withGroups(groups);
    }

    /** Replaces a chapter's pictures and quest links. */
    public static QuestBook setChapterExtras(QuestBook book, String chapterId, List<ChapterImage> images, List<QuestLink> links) {
        if (book.chapter(chapterId).isEmpty()) throw new IllegalArgumentException("That chapter doesn't exist any more");
        List<Chapter> chapters = new ArrayList<>();
        for (Chapter c : book.chapters()) chapters.add(c.id().equals(chapterId) ? c.withExtras(images, links) : c);
        return book.withChapters(chapters);
    }

    /** Adds or replaces a reward table. */
    public static QuestBook upsertTable(QuestBook book, RewardTable table) {
        List<RewardTable> tables = new ArrayList<>(book.tables());
        boolean replaced = false;
        for (int i = 0; i < tables.size(); i++) {
            if (tables.get(i).id().equals(table.id())) {
                tables.set(i, table);
                replaced = true;
            }
        }
        if (!replaced) tables.add(table);
        return book.withTables(tables);
    }

    public static QuestBook deleteTable(QuestBook book, String id) {
        List<RewardTable> tables = new ArrayList<>(book.tables());
        tables.removeIf(t -> t.id().equals(id));
        return book.withTables(tables);
    }

    /** Removes a chapter and all its quests. */
    public static QuestBook deleteChapter(QuestBook book, String id) {
        Chapter chapter = book.chapter(id).orElseThrow(() -> new IllegalArgumentException("That chapter doesn't exist any more"));
        QuestBook result = book;
        for (Quest q : chapter.quests()) result = deleteQuest(result, q.id());
        List<Chapter> chapters = new ArrayList<>(result.chapters());
        chapters.removeIf(c -> c.id().equals(id));
        return book.withChapters(chapters);
    }

    public static QuestBook setTitle(QuestBook book, String title) {
        return book.withTitle(title.isBlank() ? "Quests" : title);
    }

    /** True if quest "from" needs quest "target", directly or through other quests. */
    private static boolean dependsOn(QuestBook book, String from, String target, Set<String> seen) {
        if (!seen.add(from)) return false;
        Quest q = book.quest(from).orElse(null);
        if (q == null) return false;
        for (String dep : q.dependencies()) {
            String depQuest = book.quest(dep).isPresent() ? dep : book.questOfTask(dep).map(Quest::id).orElse(dep);
            if (depQuest.equals(target) || dependsOn(book, depQuest, target, seen)) return true;
        }
        return false;
    }

    private static int indexOf(List<Quest> quests, String id) {
        for (int i = 0; i < quests.size(); i++) if (quests.get(i).id().equals(id)) return i;
        return -1;
    }
}
