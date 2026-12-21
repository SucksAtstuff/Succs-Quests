package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.Ids;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.RewardTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** One reward table: title, icon, loot size, and weighted entries (add the held item, XP, or any reward). */
public class RewardTableEditScreen extends Screen {
    private static final int ROW = 22;
    private final Screen parent;
    private final RewardTable original;
    private String title;
    private String lootSize;
    private Optional<ItemStack> icon;
    private Optional<net.succ.succsquests.quest.LootCrate> crate;
    private final List<RewardTable.Entry> entries;
    private final List<String> weights = new ArrayList<>();
    private int px, py, pw, ph, scroll;
    private String error;

    public RewardTableEditScreen(Screen parent, RewardTable table) {
        super(Component.literal("Edit reward table"));
        this.parent = parent;
        this.original = table;
        this.title = table.title();
        this.lootSize = String.valueOf(table.lootSize());
        this.icon = table.iconItem();
        this.crate = table.crate();
        this.entries = new ArrayList<>(table.entries());
        for (RewardTable.Entry e : entries) weights.add(fmt(e.weight()));
    }

    private static String fmt(float f) {
        return f == Math.floor(f) ? String.valueOf((long) f) : String.valueOf(f);
    }

    @Override
    protected void init() {
        pw = Math.min(420, width - 20);
        ph = Math.min(320, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        EditBox titleBox = new EditBox(font, px + 70, py + 28, pw - 82, 18, Component.literal("Title"));
        titleBox.setValue(title);
        titleBox.setResponder(v -> title = v);
        addRenderableWidget(titleBox);
        EditBox loot = new EditBox(font, px + 70, py + 52, 40, 18, Component.literal("Loot size"));
        loot.setValue(lootSize);
        loot.setResponder(v -> lootSize = v);
        addRenderableWidget(loot);
        addRenderableWidget(new FlatButton(px + 170, py + 52, 74, 18, Component.literal("Held = icon"), Style.NORMAL, b -> {
            ItemStack held = minecraft.player.getMainHandItem();
            icon = held.isEmpty() ? Optional.empty() : Optional.of(held.copyWithCount(1));
        }));
        addRenderableWidget(new FlatButton(px + 250, py + 52, 90, 18, Component.literal(crate.isPresent() ? "Loot crate: On" : "Loot crate..."),
                crate.isPresent() ? Style.PRIMARY : Style.NORMAL, b -> minecraft.setScreen(new LootCrateEditScreen(this, original.id(), title, crate, c -> crate = c)))
                .tooltip("Make this table a loot crate item that players open (and mobs can drop)"));

        int top = py + 80, rows = (ph - 80 - 56) / ROW;
        scroll = Mth.clamp(scroll, 0, Math.max(0, entries.size() - rows));
        for (int i = scroll; i < Math.min(entries.size(), scroll + rows); i++) {
            int index = i, y = top + (i - scroll) * ROW;
            EditBox w = new EditBox(font, px + pw - 12 - 22 - 48, y + 2, 44, 18, Component.literal("Weight"));
            w.setValue(weights.get(i));
            w.setResponder(v -> weights.set(index, v));
            addRenderableWidget(w);
            addRenderableWidget(new FlatButton(px + pw - 12 - 20, y + 2, 20, 18, Component.literal("✕"), Style.DANGER, b -> {
                entries.remove(index);
                weights.remove(index);
                rebuildWidgets();
            }));
        }
        int by = py + ph - 52;
        addRenderableWidget(new FlatButton(px + 12, by, 110, 18, Component.literal("+ Held item"), Style.NORMAL, b -> {
            ItemStack held = minecraft.player.getMainHandItem();
            if (held.isEmpty()) {
                error = "Hold the item to add";
                return;
            }
            add(Reward.ItemReward.of(Ids.random(), held.copyWithCount(1), held.getCount()));
        }));
        addRenderableWidget(new FlatButton(px + 126, by, 110, 18, Component.literal("+ Other reward..."), Style.NORMAL,
                b -> minecraft.setScreen(new TypePickerScreen(this, false, type -> minecraft.setScreen(new EntryEditScreen(this, false, type, null,
                        new EntryEditScreen.Flags(false, net.succ.succsquests.quest.QuestOptions.AutoClaim.DEFAULT, false, false),
                        (result, flags) -> add((Reward) result)))))));
        addRenderableWidget(new FlatButton(px + pw - 12 - 80, py + ph - 26, 80, 20, Component.literal("Save"), Style.PRIMARY, b -> save()));
        addRenderableWidget(new FlatButton(px + pw - 12 - 166, py + ph - 26, 80, 20, Component.literal("Cancel"), Style.NORMAL, b -> onClose()));
    }

    private void add(Reward reward) {
        entries.add(new RewardTable.Entry(reward, 10));
        weights.add("10");
        scroll = Integer.MAX_VALUE;
        rebuildWidgets();
    }

    private void save() {
        int loot;
        try {
            loot = Math.max(1, Integer.parseInt(lootSize.trim()));
        } catch (NumberFormatException e) {
            error = "Loot size must be a whole number";
            return;
        }
        List<RewardTable.Entry> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            try {
                out.add(new RewardTable.Entry(entries.get(i).reward(), Math.max(0, Float.parseFloat(weights.get(i).trim()))));
            } catch (NumberFormatException e) {
                error = "Weights must be numbers";
                return;
            }
        }
        PacketDistributor.sendToServer(new Payloads.EditTable(new RewardTable(original.id(), title.trim(), icon, loot, out, crate)));
        minecraft.setScreen(parent);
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
        icon.ifPresent(i -> g.renderFakeItem(i, px + 12, py + 7));
        g.drawString(font, title.isBlank() ? "Reward table" : title, px + 32, py + 12, 0xFFFFFFFF);
        g.drawString(font, "Title", px + 12, py + 33, 0xFF9A9DA3, false);
        g.drawString(font, "Loot size", px + 12, py + 57, 0xFF9A9DA3, false);
        g.drawString(font, "picks for loot rewards", px + 116, py + 57, 0xFF6B6E73, false);
        int top = py + 80, rows = (ph - 80 - 56) / ROW;
        float total = 0;
        for (String w : weights) {
            try {
                total += Math.max(0, Float.parseFloat(w.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        if (entries.isEmpty()) g.drawString(font, "No entries yet: add the held item or another reward.", px + 12, top + 6, 0xFF6B6E73, false);
        for (int i = scroll; i < Math.min(entries.size(), scroll + rows); i++) {
            int y = top + (i - scroll) * ROW;
            Reward r = entries.get(i).reward();
            if ((i - scroll) % 2 == 0) g.fill(px + 8, y, px + pw - 8, y + ROW - 1, 0x0FFFFFFF);
            g.renderFakeItem(r.icon(), px + 12, y + 3);
            var name = font.split(r.title(), pw - 150);
            if (!name.isEmpty()) g.drawString(font, name.getFirst(), px + 32, y + 7, 0xFFFFFFFF, false);
            try {
                float w = Math.max(0, Float.parseFloat(weights.get(i).trim()));
                String pct = total > 0 ? String.format("%.0f%%", 100 * w / total) : "";
                g.drawString(font, pct, px + pw - 12 - 22 - 48 - font.width(pct) - 6, y + 7, 0xFF6B6E73, false);
            } catch (NumberFormatException ignored) {
            }
        }
        if (error != null) g.drawString(font, error, px + 12, py + ph - 20, 0xFFE05555, false);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
