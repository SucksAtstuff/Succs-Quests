package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.ChapterGroup;
import net.succ.succsquests.quest.Ids;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Creates a chapter or changes its title and icon. */
public class ChapterEditScreen extends FormScreen {
    private final String id;
    private final int index;
    @Nullable
    private final Chapter original;
    private TextField title, group;
    private ChoiceField progression;
    private static final List<String> MODES = List.of("Book's setting", "Linear", "Flexible");
    private ItemStack icon;

    /** @param original the chapter to edit, or null for a new one at index */
    public ChapterEditScreen(Screen parent, @Nullable Chapter original, int index) {
        super(parent, original == null ? "New chapter" : "Edit chapter");
        this.original = original;
        this.id = original != null ? original.id() : Ids.random();
        this.index = index;
        this.icon = original != null ? original.iconItem().map(ItemStack::copy).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
    }

    @Override
    protected void buildFields() {
        title = text("Title", original != null ? original.title() : "");
        title.hint("e.g. Getting Started");
        buttons("Icon", List.of("Use held item", "Auto"), List.of(() -> {
            ItemStack held = minecraft.player.getMainHandItem();
            if (!held.isEmpty()) icon = held.copyWithCount(1);
        }, () -> icon = ItemStack.EMPTY)).hint("Auto: first quest's icon");
        String currentGroup = original == null ? "" : ClientQuests.book().group(original.group()).map(ChapterGroup::title).orElse("");
        group = text("Group", currentGroup, () -> ClientQuests.book().groups().stream().map(ChapterGroup::title).toList());
        group.hint("Heading in the chapter list; new names make a new group");
        progression = choice("Progression", MODES, original == null ? 0 : original.progression().ordinal());
        progression.hint("Flexible: tasks can be done before the quests they need");
    }

    @Override
    protected ItemStack titleIcon() {
        if (!icon.isEmpty()) return icon;
        return original != null ? original.icon() : ItemStack.EMPTY;
    }

    @Override
    protected boolean save() {
        if (title.trimmed().isEmpty()) {
            error = "Give the chapter a title";
            return false;
        }
        PacketDistributor.sendToServer(new Payloads.EditChapter(id, title.trimmed(), icon, index, group.trimmed(),
                net.succ.succsquests.quest.QuestOptions.Progression.values()[progression.index].key()));
        return true;
    }
}
