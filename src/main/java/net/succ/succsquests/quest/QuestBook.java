package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The whole quest book: its title and chapters in order. Lookups by id are indexed when it's built. */
public final class QuestBook {
    public static final QuestBook EMPTY = new QuestBook("Quests", List.of());

    /** For syncing to clients in one piece. On disk, chapters are separate files (see QuestFiles). */
    public static final Codec<QuestBook> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("title", "Quests").forGetter(QuestBook::title),
            Chapter.CODEC.listOf().fieldOf("chapters").forGetter(QuestBook::chapters),
            BookSettings.CODEC.optionalFieldOf("settings", BookSettings.DEFAULT).forGetter(QuestBook::settings),
            ChapterGroup.CODEC.listOf().optionalFieldOf("groups", List.of()).forGetter(QuestBook::groups),
            RewardTable.CODEC.listOf().optionalFieldOf("tables", List.of()).forGetter(QuestBook::tables)
    ).apply(i, QuestBook::new));

    private final List<ChapterGroup> groups;
    private final List<RewardTable> tables;
    private final Map<String, RewardTable> tablesById = new HashMap<>();

    private final String title;
    private final BookSettings settings;
    private final List<Chapter> chapters;
    private final Map<String, Quest> quests = new HashMap<>();
    private final List<Quest> ordered = new java.util.ArrayList<>();
    private final Map<String, Chapter> chapterOfQuest = new HashMap<>();
    private final Map<String, Quest> questOfTask = new HashMap<>();
    private final Map<String, Task> tasks = new HashMap<>();

    public QuestBook(String title, List<Chapter> chapters) {
        this(title, chapters, QuestOptions.AutoClaim.DISABLED);
    }

    public QuestBook(String title, List<Chapter> chapters, QuestOptions.AutoClaim defaultAutoClaim) {
        this(title, chapters, defaultAutoClaim, List.of(), List.of());
    }

    public QuestBook(String title, List<Chapter> chapters, QuestOptions.AutoClaim defaultAutoClaim, List<ChapterGroup> groups,
                     List<RewardTable> tables) {
        this(title, chapters, BookSettings.DEFAULT.withAutoClaim(defaultAutoClaim), groups, tables);
    }

    public QuestBook(String title, List<Chapter> chapters, BookSettings settings, List<ChapterGroup> groups, List<RewardTable> tables) {
        this.groups = List.copyOf(groups);
        this.tables = List.copyOf(tables);
        for (RewardTable t : this.tables) tablesById.put(t.id(), t);
        this.title = title;
        this.settings = settings;
        this.chapters = List.copyOf(chapters);
        for (Chapter chapter : this.chapters) {
            for (Quest quest : chapter.quests()) {
                if (quests.put(quest.id(), quest) == null) ordered.add(quest);
                chapterOfQuest.put(quest.id(), chapter);
                for (Task task : quest.tasks()) {
                    tasks.put(task.id(), task);
                    questOfTask.put(task.id(), quest);
                }
            }
        }
    }

    public String title() { return title; }
    public QuestOptions.AutoClaim defaultAutoClaim() { return settings.autoClaim(); }
    public BookSettings settings() { return settings; }

    public QuestBook withSettings(BookSettings newSettings) {
        return new QuestBook(title, chapters, newSettings, groups, tables);
    }

    /** Linear or flexible: the quest's own setting, else its chapter's, else the book's. */
    public QuestOptions.Progression progression(Quest quest) {
        if (quest.options().progression() != QuestOptions.Progression.DEFAULT) return quest.options().progression();
        Chapter chapter = chapterOfQuest.get(quest.id());
        if (chapter != null && chapter.progression() != QuestOptions.Progression.DEFAULT) return chapter.progression();
        return settings.progression();
    }

    /** How a reward is actually claimed: its own setting, or the book's default. */
    public QuestOptions.AutoClaim autoClaim(Quest quest, String rewardId) {
        QuestOptions.AutoClaim a = quest.options().autoClaim(rewardId);
        return a == QuestOptions.AutoClaim.DEFAULT ? settings.autoClaim() : a;
    }

    /** A copy with other chapters, keeping the book's settings. */
    public QuestBook withChapters(List<Chapter> newChapters) {
        return new QuestBook(title, newChapters, settings, groups, tables);
    }

    public QuestBook withTitle(String newTitle) {
        return new QuestBook(newTitle, chapters, settings, groups, tables);
    }

    public QuestBook withGroups(List<ChapterGroup> newGroups) {
        return new QuestBook(title, chapters, settings, newGroups, tables);
    }

    public QuestBook withTables(List<RewardTable> newTables) {
        return new QuestBook(title, chapters, settings, groups, newTables);
    }

    public List<ChapterGroup> groups() { return groups; }
    public List<RewardTable> tables() { return tables; }
    public Optional<RewardTable> table(String id) { return Optional.ofNullable(tablesById.get(id)); }

    public Optional<ChapterGroup> group(String id) {
        return groups.stream().filter(g -> g.id().equals(id)).findFirst();
    }
    public List<Chapter> chapters() { return chapters; }
    /** Every quest, in book order (chapter by chapter). */
    public List<Quest> allQuests() { return ordered; }
    public Optional<Quest> quest(String id) { return Optional.ofNullable(quests.get(id)); }
    public Optional<Task> task(String id) { return Optional.ofNullable(tasks.get(id)); }
    public Optional<Quest> questOfTask(String taskId) { return Optional.ofNullable(questOfTask.get(taskId)); }
    public Optional<Chapter> chapterOf(String questId) { return Optional.ofNullable(chapterOfQuest.get(questId)); }

    public Optional<Chapter> chapter(String id) {
        return chapters.stream().filter(c -> c.id().equals(id)).findFirst();
    }
}
