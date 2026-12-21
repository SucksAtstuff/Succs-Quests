package net.succ.succsquests.client.edit;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.client.ClientUploads;
import net.succ.succsquests.client.ui.FlatButton;
import net.succ.succsquests.client.ui.FlatButton.Style;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestText;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A bigger description editor with formatting buttons and a live preview. Buttons wrap the
 * selected text (or insert at the cursor) with FTB Quests' & codes, so the files stay compatible.
 */
public class DescriptionEditScreen extends Screen {
    private static final String[] COLOR_NAMES = {"Black", "Dark blue", "Dark green", "Dark aqua", "Dark red", "Dark purple", "Gold", "Gray",
            "Dark gray", "Blue", "Green", "Aqua", "Red", "Light purple", "Yellow", "White"};
    private static final String CODES = "0123456789abcdef";

    private final Screen parent;
    private final Consumer<String> onDone;
    private String text;
    private int cursor;
    /** Text to insert at the cursor when coming back from a helper screen. */
    @Nullable
    private String pendingInsert;
    private MultiLineEditBox box;
    private int px, py, pw, ph, editW;

    public DescriptionEditScreen(Screen parent, String text, Consumer<String> onDone) {
        super(Component.literal("Description"));
        this.parent = parent;
        this.text = text;
        this.cursor = text.length();
        this.onDone = onDone;
    }

    private MultilineTextField field() {
        return ObfuscationReflectionHelper.getPrivateValue(MultiLineEditBox.class, box, "textField");
    }

    @Override
    protected void init() {
        pw = width - 20;
        ph = height - 20;
        px = 10;
        py = 10;
        editW = (pw - 30) / 2;
        int top = py + 28;

        // Row 1: styles and colours
        int x = px + 10;
        x = styleButton(x, top, "B", "l", "Bold");
        x = styleButton(x, top, "I", "o", "Italic");
        x = styleButton(x, top, "U", "n", "Underline");
        x = styleButton(x, top, "S", "m", "Strikethrough");
        x = styleButton(x, top, "?", "k", "Scrambled (obfuscated)");
        addRenderableWidget(new FlatButton(x, top, 36, 14, Component.literal("Reset"), Style.NORMAL, b -> insert("&r"))
                .tooltip("&r: back to normal text"));
        x += 40;
        for (int i = 0; i < 16; i++) {
            int index = i;
            int color = ChatFormatting.getByCode(CODES.charAt(i)).getColor();
            addRenderableWidget(new Swatch(x, top + 1, 12, 12, color, b -> wrap("&" + CODES.charAt(index), "&r"))
                    .tooltip(COLOR_NAMES[i] + " (&" + CODES.charAt(i) + ")"));
            x += 14;
            if (x > px + 10 + editW - 14) break;
        }

        // Row 2: inserts
        int y2 = top + 18;
        int bx = px + 10;
        bx = insertButton(bx, y2, "Hex colour", "&#RRGGBB: any colour", () -> wrap("&#FF8800", "&r"));
        bx = insertButton(bx, y2, "Quest link...", "Text that opens another quest when clicked", () -> openHelper(new QuestLinkForm(this)));
        bx = insertButton(bx, y2, "Web link...", "Text that opens a website when clicked", () -> openHelper(new WebLinkForm(this)));
        bx = insertButton(bx, y2, "Picture...", "A picture on its own line", () -> openHelper(new PictureForm(this)));
        insertButton(bx, y2, "Page break", "A divider line", () -> insertLine("{@pagebreak}"));

        int boxY = y2 + 20;
        box = new MultiLineEditBox(font, px + 10, boxY, editW, py + ph - 34 - boxY, Component.literal("Write the description..."), title);
        box.setCharacterLimit(8000);
        box.setValue(text);
        box.setValueListener(v -> text = v);
        addRenderableWidget(box);
        field().seekCursor(Whence.ABSOLUTE, Math.min(cursor, text.length()));
        setInitialFocus(box);
        if (pendingInsert != null) {
            String s = pendingInsert;
            pendingInsert = null;
            insertLine(s);
        }

        addRenderableWidget(new FlatButton(px + pw - 10 - 80, py + ph - 26, 80, 20, Component.literal("Done"), Style.PRIMARY, b -> {
            onDone.accept(text);
            minecraft.setScreen(parent);
        }));
        addRenderableWidget(new FlatButton(px + pw - 10 - 166, py + ph - 26, 80, 20, Component.literal("Cancel"), Style.NORMAL, b -> onClose()));
    }

    private int styleButton(int x, int y, String label, String code, String name) {
        addRenderableWidget(new FlatButton(x, y, 16, 14, Component.literal(label).withStyle(ChatFormatting.getByCode(code.charAt(0))), Style.NORMAL,
                b -> wrap("&" + code, "&r")).tooltip(name + " (&" + code + ")"));
        return x + 18;
    }

    private int insertButton(int x, int y, String label, String tip, Runnable action) {
        int w = font.width(label) + 12;
        addRenderableWidget(new FlatButton(x, y, w, 14, Component.literal(label), Style.NORMAL, b -> action.run()).tooltip(tip));
        return x + w + 4;
    }

    /** Wraps the selection in before/after codes, or inserts the opening code at the cursor. */
    private void wrap(String before, String after) {
        MultilineTextField f = field();
        if (f.hasSelection()) f.insertText(before + f.getSelectedText() + after);
        else f.insertText(before);
        setFocused(box);
    }

    private void insert(String s) {
        field().insertText(s);
        setFocused(box);
    }

    /** Inserts text on a line of its own (pictures, page breaks and JSON lines must be whole lines). */
    private void insertLine(String s) {
        MultilineTextField f = field();
        int at = f.cursor();
        String v = f.value();
        boolean lineStart = at == 0 || v.charAt(at - 1) == '\n';
        boolean lineEnd = at >= v.length() || v.charAt(at) == '\n';
        f.insertText((lineStart ? "" : "\n") + s + (lineEnd ? "" : "\n"));
        setFocused(box);
    }

    private void openHelper(Screen helper) {
        cursor = field().cursor();
        minecraft.setScreen(helper);
    }

    void insertWhenBack(String line) {
        pendingInsert = line;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(px, py, px + pw, py + ph, 0xF2141518);
        g.renderOutline(px, py, pw, ph, 0xFF2A2C31);
        g.fill(px, py, px + pw, py + 2, 0xFFE8C468);
        g.drawString(font, "Description", px + 10, py + 10, 0xFFFFFFFF);
        g.drawString(font, "Select text, then click a style or colour", px + 90, py + 10, 0xFF6B6E73, false);
        // Preview
        int vx = px + 20 + editW, vy = py + 28, vw = pw - 30 - editW;
        g.fill(vx, vy, vx + vw, py + ph - 34, 0xFF0E0F11);
        g.drawString(font, "Preview", vx + 6, vy + 5, 0xFF9A9DA3, false);
        int y = vy + 18;
        for (FormattedCharSequence line : preview(vw - 12)) {
            if (y > py + ph - 44) break;
            if (line == null) {
                g.fill(vx + 6, y + 4, vx + vw - 6, y + 5, 0xFF3A3C42);
                y += 10;
                continue;
            }
            g.drawString(font, line, vx + 6, y, 0xFFDDDDDD, false);
            y += 10;
        }
    }

    /** The description as the book shows it (pictures as a note, page breaks as a line = null). */
    private List<FormattedCharSequence> preview(int w) {
        List<FormattedCharSequence> out = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            String t = line.trim();
            if (t.equals("{@pagebreak}")) {
                out.add(null);
            } else if (t.startsWith("{image:")) {
                out.add(Component.literal("[picture: " + t.substring(7).split("[ }]")[0] + "]").withStyle(ChatFormatting.DARK_AQUA).getVisualOrderText());
            } else if (t.isEmpty()) {
                out.add(FormattedCharSequence.EMPTY);
            } else {
                out.addAll(font.split(QuestText.of(line), w));
            }
        }
        return out;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                default -> b.append(c);
            }
        }
        return b.append('"').toString();
    }

    /** A colour square. */
    private static class Swatch extends FlatButton {
        private final int color;

        Swatch(int x, int y, int w, int h, int color, OnPress onPress) {
            super(x, y, w, h, Component.empty(), Style.NORMAL, onPress);
            this.color = color;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            g.fill(getX(), getY(), getX() + width, getY() + height, isHovered() ? 0xFFFFFFFF : 0xFF000000);
            g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0xFF000000 | color);
        }
    }

    // ---------------------------------------------------------------- helpers that insert a line

    private static class QuestLinkForm extends FormScreen {
        private final DescriptionEditScreen editor;
        private TextField linkText, quest;

        QuestLinkForm(DescriptionEditScreen editor) {
            super(editor, "Link to a quest");
            this.editor = editor;
        }

        @Override
        protected void buildFields() {
            linkText = text("Text", "");
            linkText.hint("What to click, e.g. See the next step");
            quest = text("Quest", "", () -> ClientQuests.book().allQuests().stream().map(q -> QuestText.plain(q.displayTitle())).toList());
            quest.hint("Its title (suggested as you type)");
        }

        @Override
        protected boolean save() {
            String name = quest.trimmed();
            Quest target = ClientQuests.book().allQuests().stream()
                    .filter(q -> q.id().equalsIgnoreCase(name) || QuestText.plain(q.displayTitle()).equalsIgnoreCase(name)).findFirst().orElse(null);
            if (target == null) {
                error = "There's no quest called " + name;
                return false;
            }
            String shown = linkText.trimmed().isEmpty() ? QuestText.plain(target.displayTitle()) : linkText.trimmed();
            editor.insertWhenBack("[\"\", {\"text\": " + json(shown) + ", \"color\": \"aqua\", \"underlined\": true, "
                    + "\"clickEvent\": {\"action\": \"change_page\", \"value\": \"" + target.id() + "\"}, "
                    + "\"hoverEvent\": {\"action\": \"show_text\", \"contents\": " + json("Open " + QuestText.plain(target.displayTitle())) + "}}]");
            return true;
        }
    }

    private static class WebLinkForm extends FormScreen {
        private final DescriptionEditScreen editor;
        private TextField linkText, url;

        WebLinkForm(DescriptionEditScreen editor) {
            super(editor, "Link to a website");
            this.editor = editor;
        }

        @Override
        protected void buildFields() {
            linkText = text("Text", "");
            linkText.hint("What to click, e.g. The wiki");
            url = text("Address", "https://");
        }

        @Override
        protected boolean save() {
            String u = url.trimmed();
            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                error = "The address must start with https://";
                return false;
            }
            String shown = linkText.trimmed().isEmpty() ? u : linkText.trimmed();
            editor.insertWhenBack("[\"\", {\"text\": " + json(shown) + ", \"color\": \"aqua\", \"underlined\": true, "
                    + "\"clickEvent\": {\"action\": \"open_url\", \"value\": " + json(u) + "}, "
                    + "\"hoverEvent\": {\"action\": \"show_text\", \"contents\": " + json(u) + "}}]");
            return true;
        }
    }

    private static class PictureForm extends FormScreen {
        private final DescriptionEditScreen editor;
        private TextField image, width, height;
        private ChoiceField align;

        PictureForm(DescriptionEditScreen editor) {
            super(editor, "Add a picture");
            this.editor = editor;
        }

        @Override
        protected void buildFields() {
            image = text("Picture", "", ClientUploads::knownImages);
            image.hint("Uploaded (drop a PNG on the map) or a texture id");
            width = text("Width", "100");
            height = text("Height", "100");
            align = choice("Align", List.of("center", "left", "right"), 0);
        }

        @Override
        protected boolean save() {
            if (image.trimmed().isEmpty()) {
                error = "Choose a picture";
                return false;
            }
            Long w = number(width, 100L, 1), h = number(height, 100L, 1);
            if (w == null || h == null) return false;
            editor.insertWhenBack("{image:" + image.trimmed() + " width:" + w + " height:" + h + " align:" + List.of("center", "left", "right").get(align.index) + "}");
            return true;
        }
    }
}
