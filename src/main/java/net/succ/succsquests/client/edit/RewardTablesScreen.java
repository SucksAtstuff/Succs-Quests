package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.Ids;
import net.succ.succsquests.quest.QuestText;
import net.succ.succsquests.quest.RewardTable;

import java.util.List;
import java.util.Optional;

/** All reward tables: edit, delete or make a new one. Tables are what "from a table" rewards pick from. */
public class RewardTablesScreen extends Screen {
    private static final int ROW = 22;
    private final Screen parent;
    private final Runnable listener = () -> minecraft.execute(this::rebuildWidgets);
    private int px, py, pw, ph, scroll;

    public RewardTablesScreen(Screen parent) {
        super(Component.literal("Reward tables"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        ClientQuests.addListener(listener);
        pw = Math.min(360, width - 20);
        ph = Math.min(300, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        List<RewardTable> tables = ClientQuests.book().tables();
        int rows = (ph - 70) / ROW;
        scroll = Mth.clamp(scroll, 0, Math.max(0, tables.size() - rows));
        for (int i = scroll; i < Math.min(tables.size(), scroll + rows); i++) {
            RewardTable t = tables.get(i);
            int y = py + 30 + (i - scroll) * ROW;
            addRenderableWidget(new FlatButton(px + pw - 12 - 48, y + 2, 48, 18, Component.literal("Delete"), Style.DANGER, b ->
                    minecraft.setScreen(new ConfirmScreen(yes -> {
                        if (yes) PacketDistributor.sendToServer(new Payloads.DeleteTable(t.id()));
                        minecraft.setScreen(this);
                    }, Component.literal("Delete the table \"" + QuestText.plain(t.displayTitle()) + "\"?"),
                            Component.literal("Rewards that use it will give nothing.")))));
            addRenderableWidget(new FlatButton(px + pw - 12 - 100, y + 2, 48, 18, Component.literal("Edit"), Style.NORMAL,
                    b -> minecraft.setScreen(new RewardTableEditScreen(this, t))));
        }
        addRenderableWidget(new FlatButton(px + 12, py + ph - 28, 90, 20, Component.literal("+ New table"), Style.PRIMARY,
                b -> minecraft.setScreen(new RewardTableEditScreen(this, new RewardTable(Ids.random(), "New table", Optional.empty(), 1, List.of())))));
        addRenderableWidget(new FlatButton(px + pw - 12 - 70, py + ph - 28, 70, 20, Component.literal("Done"), Style.NORMAL, b -> onClose()));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, scroll - (int) Math.signum(sy));
        rebuildWidgets();
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(px, py, px + pw, py + ph, 0xF2141518);
        g.renderOutline(px, py, pw, ph, 0xFF2A2C31);
        g.fill(px, py, px + pw, py + 2, 0xFFE8C468);
        g.drawString(font, title, px + 12, py + 12, 0xFFFFFFFF);
        List<RewardTable> tables = ClientQuests.book().tables();
        if (tables.isEmpty()) g.drawString(font, "No tables yet.", px + 12, py + 36, 0xFF6B6E73, false);
        int rows = (ph - 70) / ROW;
        for (int i = scroll; i < Math.min(tables.size(), scroll + rows); i++) {
            RewardTable t = tables.get(i);
            int y = py + 30 + (i - scroll) * ROW;
            if ((i - scroll) % 2 == 0) g.fill(px + 8, y, px + pw - 8, y + ROW - 1, 0x0FFFFFFF);
            t.iconItem().ifPresent(icon -> g.renderFakeItem(icon, px + 12, y + 3));
            var name = font.split(QuestText.of(t.displayTitle()), pw - 150);
            if (!name.isEmpty()) g.drawString(font, name.getFirst(), px + 32, y + 4, 0xFFFFFFFF, false);
            g.drawString(font, t.entries().size() + " entries", px + 32, y + 13, 0xFF6B6E73, false);
        }
    }

    @Override
    public void removed() {
        ClientQuests.removeListener(listener);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
