package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.screens.Screen;
import net.succ.succsquests.quest.QuestOptions;
import net.succ.succsquests.quest.QuestOptions.DependencyMode;

import java.util.List;
import java.util.function.Consumer;

/** A quest's FTB-style options: optional, repeatable, dependency rules, hiding. */
public class QuestOptionsScreen extends FormScreen {
    private static final List<String> MODES = List.of("All completed", "Any one completed", "All started", "Any one started");

    private final QuestOptions original;
    private final boolean hiddenUntilUnlocked;
    private final Consumer<Result> onSave;
    private ToggleField optional, repeatable, hidden, invisible, hideUntilDepsVisible, hideDetails, hideText, hideLines, hideDependentLines, noToast;
    private ChoiceField mode, progression;
    private TextField minRequired, iconScale;
    private ToggleField hideLock;

    /** The options plus the quest's own "hidden until unlocked" flag. */
    public record Result(QuestOptions options, boolean hiddenUntilUnlocked) {}

    public QuestOptionsScreen(Screen parent, QuestOptions original, boolean hiddenUntilUnlocked, Consumer<Result> onSave) {
        super(parent, "Quest options");
        this.original = original;
        this.hiddenUntilUnlocked = hiddenUntilUnlocked;
        this.onSave = onSave;
    }

    @Override
    protected void buildFields() {
        optional = toggle("Optional", original.optional());
        optional.hint("Not needed to finish the chapter");
        repeatable = toggle("Repeatable", original.repeatable());
        repeatable.hint("Starts over after its rewards are claimed");
        mode = choice("Needs", MODES, original.dependencyMode().ordinal());
        progression = choice("Progression", List.of("Chapter's setting", "Linear", "Flexible"), original.progression().ordinal());
        progression.hint("Flexible: its tasks can be done before it unlocks");
        mode.hint("of the quests before it");
        minRequired = text("Or at least", original.minRequiredDependencies() > 0 ? String.valueOf(original.minRequiredDependencies()) : "");
        minRequired.hint("e.g. 2: any 2 of them (empty: use Needs)");
        hidden = toggle("Hidden", hiddenUntilUnlocked);
        hidden.hint("Until the quests before it are done");
        invisible = toggle("Invisible", original.invisible());
        invisible.hint("Hidden until it's completed");
        hideUntilDepsVisible = toggle("Hidden (deps)", original.hideUntilDepsVisible());
        hideUntilDepsVisible.hint("Until the quests before it can be seen");
        hideDetails = toggle("Secret details", original.hideDetailsUntilStartable());
        hideDetails.hint("Tasks and text hidden until it can be started");
        hideText = toggle("Secret text", original.hideTextUntilComplete());
        hideText.hint("Description hidden until it's completed");
        hideLines = toggle("No lines in", original.hideDependencyLines());
        hideLines.hint("Hide the lines to the quests before it");
        hideDependentLines = toggle("No lines out", original.hideDependentLines());
        hideDependentLines.hint("Hide the lines to quests that need it");
        noToast = toggle("No popup", original.disableToast());
        hideLock = toggle("No lock icon", original.hideLockIcon());
        hideLock.hint("Don't show a padlock while it's locked");
        iconScale = text("Icon size", String.valueOf(original.iconScale()));
        iconScale.hint("1 = normal, 1.5 = bigger");
        noToast.hint("No \"Quest complete!\" popup");
    }

    @Override
    protected boolean save() {
        Long min = number(minRequired, 0L, 0);
        if (min == null) return false;
        double scale;
        try {
            scale = Math.max(0.1, Math.min(4, Double.parseDouble(iconScale.trimmed())));
        } catch (NumberFormatException e) {
            error = "Icon size must be a number";
            return false;
        }
        QuestOptions o = new QuestOptions(optional.value, repeatable.value, DependencyMode.values()[mode.index], min.intValue(),
                invisible.value, hideUntilDepsVisible.value, hideDetails.value, hideText.value, hideLines.value, hideDependentLines.value,
                noToast.value, original.optionalTasks(), original.autoRewards(), original.teamRewards(), scale, hideLock.value,
                net.succ.succsquests.quest.QuestOptions.Progression.values()[progression.index], original.excludeFromClaimAll());
        onSave.accept(new Result(o, hidden.value));
        return true;
    }
}
