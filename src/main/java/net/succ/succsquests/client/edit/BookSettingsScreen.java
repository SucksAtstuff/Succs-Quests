package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.BookSettings;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestOptions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The whole book's settings (FTB Quests' data.snbt). */
public class BookSettingsScreen extends FormScreen {
    private static final List<QuestOptions.AutoClaim> CLAIMS = List.of(QuestOptions.AutoClaim.DISABLED, QuestOptions.AutoClaim.ENABLED,
            QuestOptions.AutoClaim.NO_TOAST, QuestOptions.AutoClaim.INVISIBLE);
    private final BookSettings original;
    private final List<ItemStack> emergency;
    private TextField title, cooldown, lockMessage, delay, grid;
    private ChoiceField progression, claim, shape;
    private ToggleField disableGui, pause, lockIcons, dropBook, dropCrates;
    private TextField noPassive, noMonster, noBoss;
    private ButtonsField emergencyField;

    public BookSettingsScreen(Screen parent) {
        super(parent, "Book settings");
        this.original = ClientQuests.book().settings();
        this.emergency = new ArrayList<>(original.emergencyItems().stream().map(ItemStack::copy).toList());
    }

    @Override
    protected void buildFields() {
        title = text("Title", ClientQuests.book().title());
        progression = choice("Progression", List.of("Linear", "Flexible"), original.progression() == QuestOptions.Progression.FLEXIBLE ? 1 : 0);
        progression.hint("Flexible: tasks can be done before the quests they need");
        claim = choice("Rewards", List.of("Claimed by button", "Given automatically", "Automatic, no popup", "Automatic, not listed"),
                CLAIMS.indexOf(original.autoClaim()));
        claim.hint("For rewards set to the book's default");
        shape = choice("Quest shape", Arrays.stream(Quest.Shape.values()).map(Quest.Shape::key).toList(), original.defaultShape().ordinal());
        shape.hint("For new quests");
        emergencyField = buttons("Emergency items", List.of("Use my hotbar", "Clear"), List.of(() -> {
            emergency.clear();
            var inv = minecraft.player.getInventory();
            for (int i = 0; i < 9; i++) if (!inv.getItem(i).isEmpty()) emergency.add(inv.getItem(i).copy());
            updateEmergencyHint();
        }, () -> {
            emergency.clear();
            updateEmergencyHint();
        }));
        updateEmergencyHint();
        cooldown = text("Cooldown (seconds)", String.valueOf(original.emergencyCooldown()));
        cooldown.hint("Time between getting the emergency items");
        disableGui = toggle("Lock the book", original.disableGui());
        disableGui.hint("Only ops can open it");
        lockMessage = text("Lock message", original.lockMessage());
        lockMessage.hint("Shown when it's locked; & colour codes work");
        pause = toggle("Pause game", original.pauseGame());
        pause.hint("The book pauses singleplayer");
        lockIcons = toggle("Lock icons", original.showLockIcons());
        lockIcons.hint("Padlocks on locked quests");
        dropBook = toggle("Drop on death", original.dropBookOnDeath());
        dropBook.hint("No: the quest book stays with the player");
        delay = text("Check every (ticks)", String.valueOf(original.detectionDelay()));
        delay.hint("How often inventories and positions are checked (20 = 1 s)");
        grid = text("Grid snap", String.valueOf(original.gridScale()));
        grid.hint("Moving quests snaps to this, in grid squares (e.g. 0.5)");
        dropCrates = toggle("Mobs drop crates", original.dropLootCrates());
        dropCrates.hint("Loot crates drop from mobs killed by players");
        noPassive = text("No crate: passive", String.valueOf(original.noDrop().passive()));
        noPassive.hint("Weight of dropping nothing, against the crates' weights");
        noMonster = text("No crate: monsters", String.valueOf(original.noDrop().monster()));
        noBoss = text("No crate: bosses", String.valueOf(original.noDrop().boss()));
    }

    private void updateEmergencyHint() {
        emergencyField.hint(emergency.isEmpty() ? "None" : emergency.size() + ": " + String.join(", ",
                emergency.stream().map(s -> s.getCount() + "x " + s.getHoverName().getString()).toList()));
    }

    @Override
    protected boolean save() {
        Long cd = number(cooldown, 300L, 0);
        Long d = number(delay, 20L, 1);
        if (cd == null || d == null) return false;
        double g;
        try {
            g = Double.parseDouble(grid.trimmed());
        } catch (NumberFormatException e) {
            error = "Grid snap must be a number";
            return false;
        }
        if (g <= 0 || g > 16) {
            error = "Grid snap must be above 0";
            return false;
        }
        Long np = number(noPassive, 0L, 0), nm = number(noMonster, 0L, 0), nb = number(noBoss, 0L, 0);
        if (np == null || nm == null || nb == null) return false;
        var settings = new BookSettings(progression.index == 1 ? QuestOptions.Progression.FLEXIBLE : QuestOptions.Progression.LINEAR,
                CLAIMS.get(Math.max(0, claim.index)), Quest.Shape.values()[shape.index], emergency, cd.intValue(), disableGui.value,
                lockMessage.trimmed(), pause.value, lockIcons.value, dropBook.value, d.intValue(), g,
                dropCrates.value, new BookSettings.NoDrop(np.intValue(), nm.intValue(), nb.intValue()));
        PacketDistributor.sendToServer(new Payloads.EditSettings(title.trimmed().isEmpty() ? "Quests" : title.trimmed(), settings));
        return true;
    }
}
