package net.succ.succsquests.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestText;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.RewardTable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** "Choose a reward": one pick for each choice reward of a quest, then the claim is sent. */
public class ChooseRewardScreen extends Screen {
    private final Screen parent;
    private final List<Reward.TableReward> choices;
    private final Consumer<Map<String, Integer>> onDone;
    private final Map<String, Integer> picked = new HashMap<>();
    private int step;
    private int px, py, pw, ph;

    public ChooseRewardScreen(Screen parent, Quest quest, List<Reward.TableReward> choices, Consumer<Map<String, Integer>> onDone) {
        super(Component.literal("Choose a reward"));
        this.parent = parent;
        this.choices = choices;
        this.onDone = onDone;
    }

    private RewardTable table() {
        return ClientQuests.book().table(choices.get(step).table()).orElse(new RewardTable("", "", java.util.Optional.empty(), 1, List.of()));
    }

    @Override
    protected void init() {
        RewardTable table = table();
        int cols = Math.max(1, Math.min(3, table.entries().size()));
        int bw = 150, bh = 22;
        int rows = (table.entries().size() + cols - 1) / cols;
        pw = cols * (bw + 4) + 20;
        ph = Math.min(height - 20, 40 + rows * (bh + 4) + 30);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        for (int i = 0; i < table.entries().size(); i++) {
            int index = i;
            Reward r = table.entries().get(i).reward();
            int x = px + 10 + (i % cols) * (bw + 4), y = py + 32 + (i / cols) * (bh + 4);
            if (y + bh > py + ph - 28) break;
            addRenderableWidget(new EntryButton(x, y, bw, bh, r, b -> pick(index)));
        }
        addRenderableWidget(new FlatButton(px + pw - 80, py + ph - 24, 70, 18, Component.literal("Cancel"), Style.NORMAL, b -> onClose()));
    }

    private void pick(int index) {
        picked.put(choices.get(step).id(), index);
        if (++step >= choices.size()) {
            minecraft.setScreen(parent);
            onDone.accept(picked);
        } else {
            rebuildWidgets();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(px, py, px + pw, py + ph, 0xF2141518);
        g.renderOutline(px, py, pw, ph, 0xFF2A2C31);
        g.fill(px, py, px + pw, py + 2, 0xFFE8C468);
        String head = choices.size() > 1 ? "Choose a reward (" + (step + 1) + "/" + choices.size() + ")" : "Choose a reward";
        g.drawString(font, head, px + 10, py + 10, 0xFFFFFFFF);
        g.drawString(font, QuestText.of(table().displayTitle()), px + 10, py + 20, 0xFF9A9DA3, false);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    /** A reward to pick: its icon and name. */
    private static class EntryButton extends FlatButton {
        private final Reward reward;

        EntryButton(int x, int y, int w, int h, Reward reward, OnPress onPress) {
            super(x, y, w, h, Component.empty(), Style.NORMAL, onPress);
            this.reward = reward;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(g, mouseX, mouseY, partialTick);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.renderFakeItem(reward.icon(), getX() + 3, getY() + 3);
            g.renderItemDecorations(font, reward.icon(), getX() + 3, getY() + 3);
            var lines = font.split(reward.title(), width - 26);
            if (!lines.isEmpty()) g.drawString(font, lines.getFirst(), getX() + 22, getY() + 7, 0xFFFFFFFF, false);
        }
    }
}
