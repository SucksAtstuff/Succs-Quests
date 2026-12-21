package net.succ.succsquests.quest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The rules for unlocking, completing and showing quests, shared by the server (which decides) and
 * the client (which shows the same thing). Works on any {@link Progress}.
 */
public final class QuestLogic {
    private QuestLogic() {}

    /** A team's progress as the rules need it. */
    public interface Progress {
        boolean isComplete(String questId);

        long task(String taskId);
    }

    public static boolean isTaskDone(Progress p, Task task) {
        return p.task(task.id()) >= task.target();
    }

    /** Complete, or at least one task has some progress. */
    public static boolean isStarted(Progress p, Quest quest) {
        return p.isComplete(quest.id()) || quest.tasks().stream().anyMatch(t -> p.task(t.id()) > 0);
    }

    /** Whether one dependency counts as met. It can be a quest or (FTB style) a single task. */
    private static boolean dependencyMet(QuestBook book, Progress p, String dep, boolean startedIsEnough) {
        var quest = book.quest(dep);
        if (quest.isPresent()) return startedIsEnough ? isStarted(p, quest.get()) : p.isComplete(dep);
        var task = book.task(dep);
        if (task.isPresent()) return startedIsEnough ? p.task(dep) > 0 : isTaskDone(p, task.get());
        return true;
    }

    /**
     * Unlocked = its dependencies allow starting it: all of them (default), any one of them, or at
     * least min_required_dependencies; "started" modes only need the dependencies to be started.
     */
    public static boolean isUnlocked(QuestBook book, Progress p, Quest quest) {
        List<String> deps = quest.dependencies().stream().filter(d -> book.quest(d).isPresent() || book.task(d).isPresent()).toList();
        if (deps.isEmpty()) return true;
        QuestOptions o = quest.options();
        boolean started = o.dependencyMode() == QuestOptions.DependencyMode.ALL_STARTED || o.dependencyMode() == QuestOptions.DependencyMode.ONE_STARTED;
        long met = deps.stream().filter(d -> dependencyMet(book, p, d, started)).count();
        if (o.minRequiredDependencies() > 0) return met >= Math.min(o.minRequiredDependencies(), deps.size());
        boolean one = o.dependencyMode() == QuestOptions.DependencyMode.ONE_COMPLETED || o.dependencyMode() == QuestOptions.DependencyMode.ONE_STARTED;
        return one ? met >= 1 : met == deps.size();
    }

    /**
     * Whether the quest's tasks can progress: it's unlocked, or it's in flexible mode (then it only
     * completes once it's unlocked).
     */
    public static boolean canProgress(QuestBook book, Progress p, Quest quest) {
        return book.progression(quest) == QuestOptions.Progression.FLEXIBLE || isUnlocked(book, p, quest);
    }

    /** All required tasks are done. If every task is optional, any one of them is enough. */
    public static boolean tasksComplete(Progress p, Quest quest) {
        List<Task> required = quest.tasks().stream().filter(t -> !quest.options().optionalTasks().contains(t.id())).toList();
        if (required.isEmpty()) return quest.tasks().isEmpty() || quest.tasks().stream().anyMatch(t -> isTaskDone(p, t));
        return required.stream().allMatch(t -> isTaskDone(p, t));
    }

    /**
     * Whether a player sees the quest on the map. Completed quests always show. Otherwise:
     * invisible ones don't, "hidden until unlocked" ones need their dependencies done, and "hidden
     * until dependencies are visible" ones need every dependency to be visible.
     */
    public static boolean isVisible(QuestBook book, Progress p, Quest quest) {
        return isVisible(book, p, quest, new HashSet<>());
    }

    private static boolean isVisible(QuestBook book, Progress p, Quest quest, Set<String> seen) {
        if (p.isComplete(quest.id())) return true;
        if (!seen.add(quest.id())) return true; // dependency loop: don't hide because of it
        QuestOptions o = quest.options();
        if (o.invisible()) return false;
        if (quest.hiddenUntilUnlocked() && !isUnlocked(book, p, quest)) return false;
        if (o.hideUntilDepsVisible()) {
            for (String dep : quest.dependencies()) {
                Quest d = book.quest(dep).or(() -> book.questOfTask(dep)).orElse(null);
                if (d != null && !isVisible(book, p, d, seen)) return false;
            }
        }
        return true;
    }

    /** Rewards the player claims with the button (not the automatic ones). */
    public static List<Reward> manualRewards(QuestBook book, Quest quest) {
        return quest.rewards().stream().filter(r -> !book.autoClaim(quest, r.id()).automatic()).toList();
    }

    /**
     * Whether "Claim all" takes this quest: it has rewards to claim by hand, none where the player
     * picks one, and none set to be left out of claim all.
     */
    public static boolean inClaimAll(QuestBook book, Quest quest) {
        List<Reward> manual = manualRewards(book, quest);
        if (manual.isEmpty()) return false;
        for (Reward r : manual) {
            if (r instanceof Reward.TableReward t && t.kind() == Reward.TableReward.Kind.CHOICE) return false;
            if (quest.options().excludeFromClaimAll().contains(r.id())) return false;
        }
        return true;
    }

    public static List<Reward> automaticRewards(QuestBook book, Quest quest) {
        return quest.rewards().stream().filter(r -> book.autoClaim(quest, r.id()).automatic()).toList();
    }
}
