package net.succ.succsquests.client.edit;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.Task;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Edits a quest: title, description, icon, shape, size, visibility, and its tasks and rewards.
 * Works on a copy; Save sends the whole quest to the server.
 */
public class QuestEditScreen extends Screen {
    private static final int TEXT = 0xFFFFFFFF;
    private static final int MUTED = 0xFF9A9DA3;
    private static final int FAINT = 0xFF6B6E73;
    private static final int GOLD = 0xFFE8C468;
    private static final int ROW = 22;

    private final Screen parent;
    private final String chapterId;
    private final Quest original;

    // The quest being edited
    private String title;
    private String subtitle;
    private String description;
    private Optional<ItemStack> icon;
    private Quest.Shape shape;
    private double size;
    private boolean hidden;
    private net.succ.succsquests.quest.QuestOptions options;
    private final List<Task> tasks;
    private final List<Reward> rewards;

    private EditBox titleBox;
    private MultiLineEditBox descriptionBox;
    private int px, py, pw, ph, colW, rightX;
    private int taskScroll, rewardScroll;

    public QuestEditScreen(Screen parent, String chapterId, Quest quest) {
        super(Component.literal("Edit quest"));
        this.parent = parent;
        this.chapterId = chapterId;
        this.original = quest;
        this.title = quest.title();
        this.subtitle = quest.subtitle();
        this.description = String.join("\n", quest.description());
        this.icon = quest.iconItem();
        this.shape = quest.shape();
        this.size = quest.size();
        this.hidden = quest.hiddenUntilUnlocked();
        this.options = quest.options();
        this.tasks = new ArrayList<>(quest.tasks());
        this.rewards = new ArrayList<>(quest.rewards());
    }

    private static String shapeLabel(Quest.Shape s) {
        String k = s == Quest.Shape.RSQUARE ? "rounded square" : s == Quest.Shape.NONE ? "none (icon only)" : s.key();
        return Character.toUpperCase(k.charAt(0)) + k.substring(1);
    }

    private Quest build() {
        List<String> lines = Arrays.asList(description.split("\n", -1));
        // Drop trailing empty lines
        int end = lines.size();
        while (end > 0 && lines.get(end - 1).isBlank()) end--;
        return new Quest(original.id(), title.trim(), List.copyOf(lines.subList(0, end)), icon, original.x(), original.y(), size, shape,
                original.dependencies(), hidden, List.copyOf(tasks), List.copyOf(rewards), subtitle.trim(),
                options.cleaned(tasks.stream().map(Task::id).toList(), rewards.stream().map(Reward::id).toList()));
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        pw = Math.min(520, width - 16);
        ph = Math.min(330, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        colW = (pw - 36) / 2;
        int lx = px + 12;
        rightX = px + 24 + colW;
        int y = py + 34;

        titleBox = new EditBox(font, lx, y + 10, colW, 18, Component.literal("Title"));
        titleBox.setMaxLength(100);
        titleBox.setValue(title);
        titleBox.setHint(Component.literal(build().displayTitle()).withStyle(ChatFormatting.DARK_GRAY));
        titleBox.setResponder(v -> title = v);
        addRenderableWidget(titleBox);
        y += 34;

        EditBox subtitleBox = new EditBox(font, lx, y + 10, colW, 18, Component.literal("Subtitle"));
        subtitleBox.setMaxLength(200);
        subtitleBox.setValue(subtitle);
        subtitleBox.setHint(Component.literal("Optional short line under the title").withStyle(ChatFormatting.DARK_GRAY));
        subtitleBox.setResponder(v -> subtitle = v);
        addRenderableWidget(subtitleBox);
        y += 34;

        int descH = Math.max(36, ph - 34 - 34 - 34 - 14 - 26 * 3 - 40);
        descriptionBox = new MultiLineEditBox(font, lx, y + 10, colW, descH, Component.literal("Description..."), Component.literal("Description"));
        descriptionBox.setCharacterLimit(2000);
        descriptionBox.setValue(description);
        descriptionBox.setValueListener(v -> description = v);
        addRenderableWidget(descriptionBox);
        addRenderableWidget(new FlatButton(lx + colW - 96, y - 2, 96, 12, Component.literal("Formatting..."), Style.NORMAL,
                b -> minecraft.setScreen(new DescriptionEditScreen(this, description, v -> description = v)))
                .tooltip("A bigger editor with buttons for colours, bold, links and pictures, and a preview"));
        y += 14 + descH + 6;

        // Icon
        addRenderableWidget(new FlatButton(lx + 52, y, 74, 18, Component.literal("Held item"), Style.NORMAL, b -> {
            ItemStack held = minecraft.player.getMainHandItem();
            if (!held.isEmpty()) icon = Optional.of(held.copyWithCount(1));
        }).tooltip("Use the item in your hand as the icon"));
        addRenderableWidget(new FlatButton(lx + 130, y, 50, 18, Component.literal("Auto"), Style.NORMAL, b -> icon = Optional.empty())
                .tooltip("Use the first task's icon"));
        y += 24;

        // Shape: click to go through FTB's shapes
        addRenderableWidget(new FlatButton(lx + 52, y, 90, 18, Component.literal(shapeLabel(shape)), Style.NORMAL, b -> {
            shape = Quest.Shape.values()[(shape.ordinal() + 1) % Quest.Shape.values().length];
            b.setMessage(Component.literal(shapeLabel(shape)));
        }).tooltip("Click for the next shape"));
        y += 24;

        // Size and hidden
        addRenderableWidget(new FlatButton(lx + 52, y, 18, 18, Component.literal("-"), Style.NORMAL, b -> size = Math.max(0.5, size - 0.25)));
        addRenderableWidget(new FlatButton(lx + 106, y, 18, 18, Component.literal("+"), Style.NORMAL, b -> size = Math.min(3, size + 0.25)));
        addRenderableWidget(new FlatButton(lx + colW - 70, y, 70, 18, Component.literal("Options..."), Style.NORMAL,
                b -> minecraft.setScreen(new QuestOptionsScreen(this, options, hidden, result -> {
                    options = result.options();
                    hidden = result.hiddenUntilUnlocked();
                }))).tooltip("Optional, repeatable, dependency rules, hiding..."));

        // Tasks and rewards
        int listTop = py + 34, half = (ph - 34 - 40) / 2;
        initList(true, listTop, half);
        initList(false, listTop + half, half);

        addRenderableWidget(new FlatButton(px + pw - 12 - 80, py + ph - 30, 80, 20, Component.literal("Save"), Style.PRIMARY, b -> {
            if (tasks.isEmpty()) {
                // A quest with no tasks completes as soon as it unlocks; that's allowed, but say so
                minecraft.player.displayClientMessage(Component.literal("Saved. This quest has no tasks, so it completes as soon as it unlocks.")
                        .withStyle(ChatFormatting.YELLOW), false);
            }
            PacketDistributor.sendToServer(new Payloads.EditQuest(chapterId, build()));
            minecraft.setScreen(parent);
        }));
        addRenderableWidget(new FlatButton(px + pw - 12 - 166, py + ph - 30, 80, 20, Component.literal("Cancel"), Style.NORMAL, b -> onClose()));
    }

    /** One of the two lists on the right: a header, rows with buttons, and an add row. */
    private void initList(boolean isTasks, int top, int height) {
        List<?> list = isTasks ? tasks : rewards;
        int rows = Math.max(1, (height - 14 - ROW - 4) / ROW);
        int scroll = Mth.clamp(isTasks ? taskScroll : rewardScroll, 0, Math.max(0, list.size() - rows));
        if (isTasks) taskScroll = scroll;
        else rewardScroll = scroll;
        int y = top + 14;
        for (int i = scroll; i < Math.min(list.size(), scroll + rows); i++) {
            int index = i;
            Object entry = list.get(i);
            int bx = rightX + colW;
            bx -= 18;
            addRenderableWidget(new FlatButton(bx, y + 2, 18, 18, Component.literal("✕"), Style.DANGER, b -> {
                list.remove(index);
                rebuildWidgets();
            }).tooltip("Remove"));
            if (index > 0) {
                bx -= 20;
                addRenderableWidget(new FlatButton(bx, y + 2, 18, 18, Component.literal("↑"), Style.NORMAL, b -> {
                    swap(list, index, index - 1);
                    rebuildWidgets();
                }).tooltip("Move up"));
            }
            bx -= 38;
            addRenderableWidget(new FlatButton(bx, y + 2, 36, 18, Component.literal("Edit"), Style.NORMAL, b -> openEntry(isTasks, entry, index)));
            y += ROW;
        }
        if (list.size() > rows) {
            addRenderableWidget(new FlatButton(rightX + colW - 40, top, 18, 12, Component.literal("▲"), Style.TAB, b -> scrollList(isTasks, -1)));
            addRenderableWidget(new FlatButton(rightX + colW - 20, top, 18, 12, Component.literal("▼"), Style.TAB, b -> scrollList(isTasks, 1)));
        }
        // Add row: a button, or the type buttons once it's clicked
        int addY = top + 14 + Math.min(rows, list.size()) * ROW + 2;
        addRenderableWidget(new FlatButton(rightX, addY, 90, 18, Component.literal(isTasks ? "+ Add task" : "+ Add reward"), Style.NORMAL,
                b -> minecraft.setScreen(new TypePickerScreen(this, isTasks, type -> openEntry(isTasks, null, -1, type)))));
    }

    private void scrollList(boolean isTasks, int by) {
        if (isTasks) taskScroll += by;
        else rewardScroll += by;
        rebuildWidgets();
    }

    private static <T> void swap(List<T> list, int a, int b) {
        T t = list.get(a);
        list.set(a, list.get(b));
        list.set(b, t);
    }

    private void openEntry(boolean isTask, Object entry, int index) {
        String type = entry instanceof Task t ? t.type() : ((Reward) entry).type();
        openEntry(isTask, entry, index, type);
    }

    @SuppressWarnings("unchecked")
    private void openEntry(boolean isTask, Object entry, int index, String type) {
        String entryId = entry instanceof Task t ? t.id() : entry instanceof Reward r ? r.id() : null;
        var flags = new EntryEditScreen.Flags(entryId != null && options.optionalTasks().contains(entryId),
                entryId == null ? net.succ.succsquests.quest.QuestOptions.AutoClaim.DEFAULT : options.autoClaim(entryId),
                entryId != null && options.teamRewards().contains(entryId), entryId != null && options.excludeFromClaimAll().contains(entryId));
        minecraft.setScreen(new EntryEditScreen(this, isTask, type, entry, flags, (result, newFlags) -> {
            List<Object> list = (List<Object>) (List<?>) (isTask ? tasks : rewards);
            if (index >= 0) list.set(index, result);
            else list.add(result);
            if (result instanceof Task t) options = options.withTaskOptional(t.id(), newFlags.optional());
            if (result instanceof Reward r) options = options.withReward(r.id(), newFlags.auto(), newFlags.team(), newFlags.excludeClaimAll());
        }));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(px, py, px + pw, py + ph, 0xF2141518);
        g.renderOutline(px, py, pw, ph, 0xFF2A2C31);
        g.fill(px, py, px + pw, py + 2, GOLD);
        Quest preview = build();
        g.renderFakeItem(preview.icon(), px + 12, py + 8);
        g.drawString(font, "Edit quest", px + 32, py + 12, TEXT);
        g.drawString(font, "id: " + original.id(), px + pw - 12 - font.width("id: " + original.id()), py + 12, FAINT, false);

        int lx = px + 12;
        int y = py + 34;
        g.drawString(font, "Title", lx, y, MUTED, false);
        y += 34;
        g.drawString(font, "Subtitle", lx, y, MUTED, false);
        y += 34;
        g.drawString(font, "Description", lx, y, MUTED, false);
        int descH = Math.max(36, ph - 34 - 34 - 34 - 14 - 26 * 3 - 40);
        y += 14 + descH + 6;
        g.drawString(font, "Icon", lx, y + 5, MUTED, false);
        g.renderFakeItem(preview.icon(), lx + 30, y + 1);
        y += 24;
        g.drawString(font, "Shape", lx, y + 5, MUTED, false);
        y += 24;
        g.drawString(font, "Size", lx, y + 5, MUTED, false);
        String sizeText = String.valueOf(size);
        g.drawCenteredString(font, sizeText, lx + 88, y + 5, TEXT);

        int listTop = py + 34, half = (ph - 34 - 40) / 2;
        renderList(g, true, listTop, half);
        renderList(g, false, listTop + half, half);
        g.fill(rightX - 7, py + 30, rightX - 6, py + ph - 36, 0x22FFFFFF);
    }

    private void renderList(GuiGraphics g, boolean isTasks, int top, int height) {
        List<?> list = isTasks ? tasks : rewards;
        g.drawString(font, (isTasks ? "Tasks" : "Rewards") + " (" + list.size() + ")", rightX, top + 2, GOLD, false);
        int rows = Math.max(1, (height - 14 - ROW - 4) / ROW);
        int scroll = isTasks ? taskScroll : rewardScroll;
        int y = top + 14;
        if (list.isEmpty()) {
            g.drawString(font, isTasks ? "No tasks: completes when unlocked" : "No rewards", rightX, y + 6, FAINT, false);
        }
        for (int i = scroll; i < Math.min(list.size(), scroll + rows); i++) {
            Object entry = list.get(i);
            if ((i - scroll) % 2 == 0) g.fill(rightX - 2, y, rightX + colW, y + ROW - 1, 0x0FFFFFFF);
            ItemStack icon = entry instanceof Task t ? t.icon() : ((Reward) entry).icon();
            Component text = entry instanceof Task t ? t.title() : ((Reward) entry).title();
            g.renderFakeItem(icon, rightX, y + 2);
            int textW = colW - 18 - 100;
            g.drawString(font, font.plainSubstrByWidth(text.getString(), textW), rightX + 18, y + 7, TEXT, false);
            y += ROW;
        }
    }
}
