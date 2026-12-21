package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.screens.Screen;
import net.succ.succsquests.client.ClientUploads;
import net.succ.succsquests.quest.ChapterImage;

import java.util.function.Consumer;

/** A picture on a chapter map: which image, size, rotation, transparency, tint and click action. */
public class ImageEditScreen extends FormScreen {
    private final ChapterImage original;
    private final Consumer<ChapterImage> onSave;
    private TextField image, width, height, rotation, alpha, color, click;
    private ToggleField dev, behind;

    public ImageEditScreen(Screen parent, ChapterImage original, Consumer<ChapterImage> onSave) {
        super(parent, original.image().isEmpty() ? "Add a picture" : "Edit picture");
        this.original = original;
        this.onSave = onSave;
    }

    @Override
    protected void buildFields() {
        image = text("Image", original.image(), ClientUploads::knownImages);
        image.hint("e.g. minecraft:item/diamond, or drop a .png on the map");
        width = text("Width", fmt(original.width()));
        width.hint("In grid squares");
        height = text("Height", fmt(original.height()));
        rotation = text("Rotation", fmt(original.rotation()));
        rotation.hint("Degrees");
        alpha = text("Opacity", String.valueOf(original.alpha()));
        alpha.hint("0 to 255");
        color = text("Tint", String.format("%06X", original.color() & 0xFFFFFF));
        color.hint("Hex color, FFFFFF for none");
        click = text("On click", original.click());
        click.hint("A quest id or a link (https://...)");
        behind = toggle("Behind lines", original.order() < 0);
        dev = toggle("Editors only", original.dev());
        dev.hint("Only shown in edit mode");
    }

    private static String fmt(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    private Double decimal(TextField f) {
        try {
            return Double.parseDouble(f.trimmed());
        } catch (NumberFormatException e) {
            error = f.label + " must be a number";
            return null;
        }
    }

    @Override
    protected boolean save() {
        if (image.trimmed().isEmpty()) {
            error = "Choose an image";
            return false;
        }
        Double w = decimal(width), h = decimal(height), r = decimal(rotation);
        Long a = number(alpha, 255L, 0);
        if (w == null || h == null || r == null || a == null) return false;
        int tint;
        try {
            tint = Integer.parseInt(color.trimmed().replace("#", ""), 16);
        } catch (NumberFormatException e) {
            error = "Tint must be a hex color like FFFFFF";
            return false;
        }
        int order = behind.value ? Math.min(-1, original.order()) : Math.max(0, original.order());
        onSave.accept(new ChapterImage(original.id(), image.trimmed(), original.x(), original.y(), Math.max(0.1, w), Math.max(0.1, h), r,
                order, (int) Math.min(255, a), tint & 0xFFFFFF, click.trimmed(), dev.value));
        return true;
    }
}
