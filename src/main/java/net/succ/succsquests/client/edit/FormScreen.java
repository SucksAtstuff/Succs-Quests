package net.succ.succsquests.client.edit;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * A simple form: labelled fields in a column, with Save and Cancel. Field values live in the
 * Field objects so they survive the widgets being rebuilt. Text fields can suggest values
 * (registry ids) as you type; click a suggestion or press Tab to take the first one.
 */
public abstract class FormScreen extends Screen {
    protected static final int TEXT = 0xFFFFFFFF;
    protected static final int MUTED = 0xFF9A9DA3;
    protected static final int FAINT = 0xFF6B6E73;
    protected static final int GOLD = 0xFFE8C468;
    private static final int ROW = 24;
    private static final int LABEL_W = 96;

    protected final Screen parent;
    protected final List<Field> fields = new ArrayList<>();
    @Nullable
    protected String error;
    private boolean built;
    private int px, py, pw, ph;
    /** Long forms scroll: the first row shown, and how many fit. */
    private int scroll, fitRows;
    @Nullable
    private TextField suggesting;
    private List<String> suggestions = List.of();

    protected FormScreen(Screen parent, String title) {
        super(Component.literal(title));
        this.parent = parent;
    }

    /** Adds the fields, once. */
    protected abstract void buildFields();

    /** Reads the fields and applies them. Returns false (after setting error) if something's wrong. */
    protected abstract boolean save();

    /** An icon shown next to the title, if any. */
    protected ItemStack titleIcon() {
        return ItemStack.EMPTY;
    }

    // ---------------------------------------------------------------- fields

    public abstract static class Field {
        final String label;
        @Nullable
        String hint;
        boolean visible = true;

        Field(String label) {
            this.label = label;
        }

        public Field hint(String hint) {
            this.hint = hint;
            return this;
        }
    }

    public static class TextField extends Field {
        public String value;
        @Nullable
        final Supplier<Collection<String>> suggestions;
        final int maxLength;
        EditBox box;

        TextField(String label, String value, @Nullable Supplier<Collection<String>> suggestions, int maxLength) {
            super(label);
            this.value = value;
            this.suggestions = suggestions;
            this.maxLength = maxLength;
        }

        public String trimmed() {
            return value.trim();
        }
    }

    public static class ToggleField extends Field {
        public boolean value;

        ToggleField(String label, boolean value) {
            super(label);
            this.value = value;
        }
    }

    /** One of several values; click to go to the next. */
    public static class ChoiceField extends Field {
        public int index;
        final List<String> labels;

        ChoiceField(String label, List<String> labels, int index) {
            super(label);
            this.labels = labels;
            this.index = index;
        }
    }

    /** A row of buttons, e.g. "Use held item". */
    public static class ButtonsField extends Field {
        final List<String> labels;
        final List<Runnable> actions;

        ButtonsField(String label, List<String> labels, List<Runnable> actions) {
            super(label);
            this.labels = labels;
            this.actions = actions;
        }
    }

    protected TextField text(String label, String value) {
        return add(new TextField(label, value, null, 256));
    }

    protected TextField text(String label, String value, Supplier<Collection<String>> suggestions) {
        return add(new TextField(label, value, suggestions, 256));
    }

    protected ToggleField toggle(String label, boolean value) {
        return add(new ToggleField(label, value));
    }

    protected ChoiceField choice(String label, List<String> labels, int index) {
        return add(new ChoiceField(label, labels, Math.max(0, index)));
    }

    protected ButtonsField buttons(String label, List<String> labels, List<Runnable> actions) {
        return add(new ButtonsField(label, labels, actions));
    }

    private <T extends Field> T add(T field) {
        fields.add(field);
        return field;
    }

    /** Parses a whole number, or returns null (and sets error) if it isn't one. Blank gives fallback. */
    @Nullable
    protected Long number(TextField field, @Nullable Long fallback, long min) {
        String s = field.trimmed();
        if (s.isEmpty()) {
            if (fallback == null) error = field.label + " is needed";
            return fallback;
        }
        try {
            long v = Long.parseLong(s);
            if (v < min) {
                error = field.label + " must be at least " + min;
                return null;
            }
            return v;
        } catch (NumberFormatException e) {
            error = field.label + " must be a whole number";
            return null;
        }
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        if (!built) {
            buildFields();
            built = true;
        }
        long rows = fields.stream().filter(f -> f.visible).count();
        pw = Math.min(380, width - 20);
        ph = (int) Math.min(height - 20, 56 + rows * ROW + 44);
        px = (width - pw) / 2;
        py = (height - ph) / 2;

        fitRows = Math.max(1, (ph - 34 - 44) / ROW);
        scroll = Math.max(0, Math.min(scroll, (int) rows - fitRows));
        int y = py + 34;
        int fx = px + 12 + LABEL_W, fw = pw - 24 - LABEL_W;
        int row = -1;
        for (Field f : fields) {
            if (!f.visible) continue;
            row++;
            if (row < scroll || row >= scroll + fitRows) continue;
            switch (f) {
                case TextField t -> {
                    EditBox box = new EditBox(font, fx, y + 2, fw, 18, Component.literal(t.label));
                    box.setMaxLength(t.maxLength);
                    box.setValue(t.value);
                    if (t.hint != null) box.setHint(Component.literal(t.hint).withStyle(ChatFormatting.DARK_GRAY));
                    box.setResponder(v -> {
                        t.value = v;
                        updateSuggestions(t);
                    });
                    t.box = box;
                    addRenderableWidget(box);
                }
                case ToggleField t -> addRenderableWidget(new FlatButton(fx, y + 2, 60, 18, Component.literal(t.value ? "Yes" : "No"),
                        Style.NORMAL, b -> {
                    t.value = !t.value;
                    b.setMessage(Component.literal(t.value ? "Yes" : "No"));
                }));
                case ChoiceField c -> {
                    int w = c.labels.stream().mapToInt(font::width).max().orElse(40) + 16;
                    addRenderableWidget(new FlatButton(fx, y + 2, w, 18, Component.literal(c.labels.get(c.index)), Style.NORMAL, b -> {
                        c.index = (c.index + 1) % c.labels.size();
                        b.setMessage(Component.literal(c.labels.get(c.index)));
                    }));
                }
                case ButtonsField b -> {
                    int bx = fx;
                    for (int i = 0; i < b.labels.size(); i++) {
                        String label = b.labels.get(i);
                        Runnable action = b.actions.get(i);
                        int bw = font.width(label) + 14;
                        addRenderableWidget(new FlatButton(bx, y + 2, bw, 18, Component.literal(label), Style.NORMAL, btn -> {
                            action.run();
                            rebuildWidgets();
                        }));
                        bx += bw + 4;
                    }
                }
                default -> {}
            }
            y += ROW;
        }
        addRenderableWidget(new FlatButton(px + pw - 12 - 80, py + ph - 30, 80, 20, Component.literal("Save"), Style.PRIMARY, b -> {
            error = null;
            if (save()) minecraft.setScreen(parent);
        }));
        addRenderableWidget(new FlatButton(px + pw - 12 - 166, py + ph - 30, 80, 20, Component.literal("Cancel"), Style.NORMAL,
                b -> onClose()));
        suggesting = null;
        suggestions = List.of();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    // ---------------------------------------------------------------- suggestions

    private void updateSuggestions(TextField field) {
        if (field.suggestions == null) return;
        suggesting = field;
        String q = field.value.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            suggestions = List.of();
            return;
        }
        List<String> starts = new ArrayList<>(), contains = new ArrayList<>();
        for (String s : field.suggestions.get()) {
            String lower = s.toLowerCase(Locale.ROOT);
            if (lower.equals(q)) continue;
            String path = lower.contains(":") ? lower.substring(lower.indexOf(':') + 1) : lower;
            if (lower.startsWith(q) || path.startsWith(q)) starts.add(s);
            else if (lower.contains(q)) contains.add(s);
            if (starts.size() >= 6) break;
        }
        starts.sort(String::compareTo);
        contains.sort(String::compareTo);
        List<String> all = new ArrayList<>(starts);
        all.addAll(contains);
        suggestions = all.subList(0, Math.min(6, all.size()));
    }

    private int suggestionX() {
        return suggesting.box.getX();
    }

    private int suggestionY(int i) {
        return suggesting.box.getY() + 19 + i * 11;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (suggesting != null && suggesting.box.isFocused() && !suggestions.isEmpty()) {
            for (int i = 0; i < suggestions.size(); i++) {
                int x = suggestionX(), y = suggestionY(i);
                if (mx >= x && mx < x + suggesting.box.getWidth() && my >= y && my < y + 11) {
                    pick(suggestions.get(i));
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        long total = fields.stream().filter(f -> f.visible).count();
        if (total > fitRows) {
            int next = Math.max(0, Math.min((int) total - fitRows, scroll - (int) Math.signum(sy)));
            if (next != scroll) {
                scroll = next;
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 258 && suggesting != null && suggesting.box.isFocused() && !suggestions.isEmpty()) { // Tab
            pick(suggestions.getFirst());
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private void pick(String value) {
        TextField field = suggesting;
        field.box.setValue(value);
        field.box.moveCursorToEnd(false);
        suggestions = List.of();
        setFocused(field.box);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(px, py, px + pw, py + ph, 0xF2141518);
        g.renderOutline(px, py, pw, ph, 0xFF2A2C31);
        g.fill(px, py, px + pw, py + 2, 0xFFE8C468);
        int tx = px + 12;
        ItemStack icon = titleIcon();
        if (!icon.isEmpty()) {
            g.renderFakeItem(icon, tx, py + 8);
            tx += 20;
        }
        g.drawString(font, title, tx, py + 12, TEXT);
        int y = py + 34;
        int row = -1;
        long total = fields.stream().filter(f -> f.visible).count();
        if (total > fitRows) {
            int trackH = fitRows * ROW, barH = Math.max(10, (int) (trackH * fitRows / total));
            int barY = py + 34 + (int) ((trackH - barH) * scroll / Math.max(1, total - fitRows));
            g.fill(px + pw - 5, py + 34, px + pw - 3, py + 34 + trackH, 0x22FFFFFF);
            g.fill(px + pw - 5, barY, px + pw - 3, barY + barH, 0x88FFFFFF);
        }
        for (Field f : fields) {
            if (!f.visible) continue;
            row++;
            if (row < scroll || row >= scroll + fitRows) continue;
            g.drawString(font, f.label, px + 12, y + 7, MUTED, false);
            if (f.hint != null && !(f instanceof TextField)) {
                int hx = px + 12 + LABEL_W + (f instanceof ToggleField ? 66 : 0)
                        + (f instanceof ChoiceField c ? c.labels.stream().mapToInt(font::width).max().orElse(40) + 22 : 0);
                if (f instanceof ButtonsField b) {
                    for (String l : b.labels) hx += font.width(l) + 18;
                }
                g.drawString(font, font.plainSubstrByWidth(f.hint, px + pw - 12 - hx), hx, y + 7, FAINT, false);
            }
            y += ROW;
        }
        if (scroll + fitRows < total) {
            g.drawString(font, "▼ scroll for more", px + 12, py + ph - 38, GOLD, false);
        }
        if (error != null) g.drawString(font, font.plainSubstrByWidth(error, pw - 200), px + 12, py + ph - 24, 0xFFE05555, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (suggesting != null && suggesting.box.isFocused() && !suggestions.isEmpty()) {
            int x = suggestionX(), w = suggesting.box.getWidth();
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.fill(x, suggestionY(0) - 1, x + w, suggestionY(suggestions.size()) + 1, 0xF0202226);
            for (int i = 0; i < suggestions.size(); i++) {
                int y = suggestionY(i);
                boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 11;
                if (hover) g.fill(x, y, x + w, y + 11, 0x33FFFFFF);
                g.drawString(font, font.plainSubstrByWidth(suggestions.get(i), w - 6), x + 3, y + 2, i == 0 ? GOLD : TEXT, false);
            }
            g.pose().popPose();
        }
    }
}
