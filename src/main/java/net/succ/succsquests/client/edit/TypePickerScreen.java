package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;

import java.util.List;
import java.util.function.Consumer;

/** "What kind of task/reward?" A button per type; picking one opens its editor. */
public class TypePickerScreen extends Screen {
    private final Screen parent;
    private final boolean tasks;
    private final Consumer<String> onPick;
    private int px, py, pw, ph;

    public TypePickerScreen(Screen parent, boolean tasks, Consumer<String> onPick) {
        super(Component.literal(tasks ? "Add a task" : "Add a reward"));
        this.parent = parent;
        this.tasks = tasks;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        List<String> types = tasks ? EntryEditScreen.TASK_TYPES : EntryEditScreen.REWARD_TYPES;
        int cols = 2, bw = 120, bh = 20, gap = 6;
        int rows = (types.size() + cols - 1) / cols;
        pw = cols * bw + (cols - 1) * gap + 24;
        ph = 34 + rows * (bh + gap) + 30;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        for (int i = 0; i < types.size(); i++) {
            String type = types.get(i);
            int x = px + 12 + (i % cols) * (bw + gap), y = py + 30 + (i / cols) * (bh + gap);
            addRenderableWidget(new FlatButton(x, y, bw, bh, Component.literal(EntryEditScreen.label(type)), Style.NORMAL, b -> {
                minecraft.setScreen(parent);
                onPick.accept(type);
            }));
        }
        addRenderableWidget(new FlatButton(px + pw - 12 - 70, py + ph - 26, 70, 18, Component.literal("Cancel"), Style.NORMAL, b -> onClose()));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(px, py, px + pw, py + ph, 0xF2141518);
        g.renderOutline(px, py, pw, ph, 0xFF2A2C31);
        g.fill(px, py, px + pw, py + 2, 0xFFE8C468);
        g.drawString(font, title, px + 12, py + 12, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
