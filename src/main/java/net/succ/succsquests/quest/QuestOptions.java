package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A quest's FTB Quests-style options (all off by default). Per-task and per-reward options are kept
 * here by id so the task and reward records stay simple.
 *
 * @param optional                   not needed to finish the chapter (FTB: optional)
 * @param repeatable                 resets after its rewards are claimed, so it can be done again (FTB: can_repeat)
 * @param dependencyMode             how many dependencies must be done (FTB: dependency_requirement)
 * @param minRequiredDependencies    if above 0: at least this many dependencies must be complete (FTB: min_required_dependencies)
 * @param invisible                  hidden until it's completed (FTB: invisible)
 * @param hideUntilDepsVisible       hidden until all its dependencies can be seen (FTB: hide_until_deps_visible)
 * @param hideDetailsUntilStartable  tasks and description hidden until it's unlocked (FTB: hide_details_until_startable)
 * @param hideTextUntilComplete      description hidden until it's complete (FTB: hide_text_until_complete)
 * @param hideDependencyLines        no lines to its dependencies (FTB: hide_dependency_lines)
 * @param hideDependentLines         no lines from it to quests that need it (FTB: hide_dependent_lines)
 * @param disableToast               no "Quest complete!" popup (FTB: disable_toast)
 * @param optionalTasks              tasks not needed to complete the quest (FTB: optional_task on the task)
 * @param autoRewards                reward id -> how it's claimed (FTB: auto on the reward; "default" uses the book's setting)
 * @param teamRewards                rewards given once per team instead of once per player (FTB: team_reward)
 * @param progression                linear / flexible, or DEFAULT for the chapter's (FTB: progression_mode)
 * @param excludeFromClaimAll        rewards that keep the quest out of "Claim all" (FTB: exclude_from_claim_all on the reward)
 */
public record QuestOptions(boolean optional, boolean repeatable, DependencyMode dependencyMode, int minRequiredDependencies,
                           boolean invisible, boolean hideUntilDepsVisible, boolean hideDetailsUntilStartable,
                           boolean hideTextUntilComplete, boolean hideDependencyLines, boolean hideDependentLines,
                           boolean disableToast, Set<String> optionalTasks, Map<String, AutoClaim> autoRewards,
                           Set<String> teamRewards, double iconScale, boolean hideLockIcon, Progression progression,
                           Set<String> excludeFromClaimAll) {

    public QuestOptions(boolean optional, boolean repeatable, DependencyMode dependencyMode, int minRequiredDependencies,
                        boolean invisible, boolean hideUntilDepsVisible, boolean hideDetailsUntilStartable,
                        boolean hideTextUntilComplete, boolean hideDependencyLines, boolean hideDependentLines,
                        boolean disableToast, Set<String> optionalTasks, Map<String, AutoClaim> autoRewards,
                        Set<String> teamRewards, double iconScale, boolean hideLockIcon, Progression progression) {
        this(optional, repeatable, dependencyMode, minRequiredDependencies, invisible, hideUntilDepsVisible, hideDetailsUntilStartable,
                hideTextUntilComplete, hideDependencyLines, hideDependentLines, disableToast, optionalTasks, autoRewards, teamRewards,
                iconScale, hideLockIcon, progression, Set.of());
    }

    public QuestOptions(boolean optional, boolean repeatable, DependencyMode dependencyMode, int minRequiredDependencies,
                        boolean invisible, boolean hideUntilDepsVisible, boolean hideDetailsUntilStartable,
                        boolean hideTextUntilComplete, boolean hideDependencyLines, boolean hideDependentLines,
                        boolean disableToast, Set<String> optionalTasks, Map<String, AutoClaim> autoRewards,
                        Set<String> teamRewards, double iconScale, boolean hideLockIcon) {
        this(optional, repeatable, dependencyMode, minRequiredDependencies, invisible, hideUntilDepsVisible, hideDetailsUntilStartable,
                hideTextUntilComplete, hideDependencyLines, hideDependentLines, disableToast, optionalTasks, autoRewards, teamRewards,
                iconScale, hideLockIcon, Progression.DEFAULT);
    }

    /**
     * FTB's progression_mode. LINEAR: a quest's tasks only progress once its dependencies are done.
     * FLEXIBLE: tasks can be done any time, but the quest only completes once its dependencies are.
     */
    public enum Progression {
        DEFAULT, LINEAR, FLEXIBLE;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Progression byKey(String key) {
            for (Progression m : values()) if (m.key().equals(key)) return m;
            return DEFAULT;
        }

        public static final Codec<Progression> CODEC = Codec.STRING.xmap(Progression::byKey, Progression::key);
    }

    private record Look(double iconScale, boolean hideLockIcon, Progression progression, Set<String> excludeFromClaimAll) {
        static final com.mojang.serialization.MapCodec<Look> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("icon_scale", 1.0).forGetter(Look::iconScale),
                Codec.BOOL.optionalFieldOf("hide_lock_icon", false).forGetter(Look::hideLockIcon),
                Progression.CODEC.optionalFieldOf("progression", Progression.DEFAULT).forGetter(Look::progression),
                Codec.STRING.listOf().xmap(l -> (Set<String>) new HashSet<>(l), s -> List.copyOf(s))
                        .optionalFieldOf("exclude_from_claim_all", Set.of()).forGetter(Look::excludeFromClaimAll)
        ).apply(i, Look::new));
    }

    /** Without icon scale and lock icon settings. */
    public QuestOptions(boolean optional, boolean repeatable, DependencyMode dependencyMode, int minRequiredDependencies,
                        boolean invisible, boolean hideUntilDepsVisible, boolean hideDetailsUntilStartable,
                        boolean hideTextUntilComplete, boolean hideDependencyLines, boolean hideDependentLines,
                        boolean disableToast, Set<String> optionalTasks, Map<String, AutoClaim> autoRewards, Set<String> teamRewards) {
        this(optional, repeatable, dependencyMode, minRequiredDependencies, invisible, hideUntilDepsVisible, hideDetailsUntilStartable,
                hideTextUntilComplete, hideDependencyLines, hideDependentLines, disableToast, optionalTasks, autoRewards, teamRewards, 1, false);
    }

    public static final QuestOptions DEFAULT = new QuestOptions(false, false, DependencyMode.ALL_COMPLETED, 0, false, false, false,
            false, false, false, false, Set.of(), Map.of(), Set.of(), 1, false, Progression.DEFAULT, Set.of());

    public enum DependencyMode {
        ALL_COMPLETED, ONE_COMPLETED, ALL_STARTED, ONE_STARTED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static DependencyMode byKey(String key) {
            for (DependencyMode m : values()) if (m.key().equals(key)) return m;
            return ALL_COMPLETED;
        }

        public static final Codec<DependencyMode> CODEC = Codec.STRING.xmap(DependencyMode::byKey, DependencyMode::key);
    }

    /** How a reward is claimed. ENABLED, NO_TOAST and INVISIBLE are given automatically when the quest completes. */
    public enum AutoClaim {
        DEFAULT, DISABLED, ENABLED, NO_TOAST, INVISIBLE;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static AutoClaim byKey(String key) {
            for (AutoClaim a : values()) if (a.key().equals(key)) return a;
            return DEFAULT;
        }

        public boolean automatic() {
            return this == ENABLED || this == NO_TOAST || this == INVISIBLE;
        }

        public static final Codec<AutoClaim> CODEC = Codec.STRING.xmap(AutoClaim::byKey, AutoClaim::key);
    }

    public static final Codec<QuestOptions> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("optional", false).forGetter(QuestOptions::optional),
            Codec.BOOL.optionalFieldOf("repeatable", false).forGetter(QuestOptions::repeatable),
            DependencyMode.CODEC.optionalFieldOf("dependency_mode", DependencyMode.ALL_COMPLETED).forGetter(QuestOptions::dependencyMode),
            Codec.INT.optionalFieldOf("min_required_dependencies", 0).forGetter(QuestOptions::minRequiredDependencies),
            Codec.BOOL.optionalFieldOf("invisible", false).forGetter(QuestOptions::invisible),
            Codec.BOOL.optionalFieldOf("hide_until_deps_visible", false).forGetter(QuestOptions::hideUntilDepsVisible),
            Codec.BOOL.optionalFieldOf("hide_details_until_startable", false).forGetter(QuestOptions::hideDetailsUntilStartable),
            Codec.BOOL.optionalFieldOf("hide_text_until_complete", false).forGetter(QuestOptions::hideTextUntilComplete),
            Codec.BOOL.optionalFieldOf("hide_dependency_lines", false).forGetter(QuestOptions::hideDependencyLines),
            Codec.BOOL.optionalFieldOf("hide_dependent_lines", false).forGetter(QuestOptions::hideDependentLines),
            Codec.BOOL.optionalFieldOf("disable_toast", false).forGetter(QuestOptions::disableToast),
            Codec.STRING.listOf().xmap(l -> (Set<String>) new HashSet<>(l), s -> List.copyOf(s)).optionalFieldOf("optional_tasks", Set.of())
                    .forGetter(QuestOptions::optionalTasks),
            Codec.unboundedMap(Codec.STRING, AutoClaim.CODEC).xmap(m -> (Map<String, AutoClaim>) new HashMap<>(m), m -> m)
                    .optionalFieldOf("auto_rewards", Map.of()).forGetter(QuestOptions::autoRewards),
            Codec.STRING.listOf().xmap(l -> (Set<String>) new HashSet<>(l), s -> List.copyOf(s)).optionalFieldOf("team_rewards", Set.of())
                    .forGetter(QuestOptions::teamRewards),
            Look.CODEC.forGetter(o -> new Look(o.iconScale, o.hideLockIcon, o.progression, o.excludeFromClaimAll))
    ).apply(i, (a, b, c, d, e, f, g, h, j, k, l, m, n, o, look) -> new QuestOptions(a, b, c, d, e, f, g, h, j, k, l, m, n, o,
            look.iconScale(), look.hideLockIcon(), look.progression(), look.excludeFromClaimAll())));

    public QuestOptions withProgression(Progression mode) {
        return new QuestOptions(optional, repeatable, dependencyMode, minRequiredDependencies, invisible, hideUntilDepsVisible,
                hideDetailsUntilStartable, hideTextUntilComplete, hideDependencyLines, hideDependentLines, disableToast, optionalTasks,
                autoRewards, teamRewards, iconScale, hideLockIcon, mode, excludeFromClaimAll);
    }

    public QuestOptions withTaskOptional(String taskId, boolean on) {
        Set<String> set = new HashSet<>(optionalTasks);
        if (on) set.add(taskId);
        else set.remove(taskId);
        return new QuestOptions(optional, repeatable, dependencyMode, minRequiredDependencies, invisible, hideUntilDepsVisible,
                hideDetailsUntilStartable, hideTextUntilComplete, hideDependencyLines, hideDependentLines, disableToast, set, autoRewards, teamRewards, iconScale, hideLockIcon, progression, excludeFromClaimAll);
    }

    public QuestOptions withReward(String rewardId, AutoClaim auto, boolean team, boolean excludeClaimAll) {
        Set<String> x = new HashSet<>(excludeFromClaimAll);
        if (excludeClaimAll) x.add(rewardId);
        else x.remove(rewardId);
        Map<String, AutoClaim> a = new HashMap<>(autoRewards);
        if (auto == AutoClaim.DEFAULT) a.remove(rewardId);
        else a.put(rewardId, auto);
        Set<String> t = new HashSet<>(teamRewards);
        if (team) t.add(rewardId);
        else t.remove(rewardId);
        return new QuestOptions(optional, repeatable, dependencyMode, minRequiredDependencies, invisible, hideUntilDepsVisible,
                hideDetailsUntilStartable, hideTextUntilComplete, hideDependencyLines, hideDependentLines, disableToast, optionalTasks, a, t, iconScale, hideLockIcon, progression, x);
    }

    /** Only keeps per-task/per-reward entries for ids that still exist. */
    public QuestOptions cleaned(java.util.Collection<String> taskIds, java.util.Collection<String> rewardIds) {
        Set<String> o = new HashSet<>(optionalTasks);
        o.retainAll(taskIds);
        Map<String, AutoClaim> a = new HashMap<>(autoRewards);
        a.keySet().retainAll(rewardIds);
        Set<String> t = new HashSet<>(teamRewards);
        t.retainAll(rewardIds);
        Set<String> x = new HashSet<>(excludeFromClaimAll);
        x.retainAll(rewardIds);
        return new QuestOptions(optional, repeatable, dependencyMode, minRequiredDependencies, invisible, hideUntilDepsVisible,
                hideDetailsUntilStartable, hideTextUntilComplete, hideDependencyLines, hideDependentLines, disableToast, o, a, t, iconScale, hideLockIcon, progression, x);
    }

    public AutoClaim autoClaim(String rewardId) {
        return autoRewards.getOrDefault(rewardId, AutoClaim.DEFAULT);
    }
}
