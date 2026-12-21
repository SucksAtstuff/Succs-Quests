package net.succ.succsquests.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** A flat, dark button. Same style as the Succs Claims team screen. */
public class FlatButton extends Button {
    public enum Style {
        NORMAL(0xFF34363B, 0xFF44474D),
        PRIMARY(0xFF2F6B3A, 0xFF3B8549),
        DANGER(0xFF7A2A2A, 0xFF9A3636),
        /** A tab or a segment of a switch: flat, with an accent bar when selected. */
        TAB(0x00000000, 0x22FFFFFF);

        final int background, hover;

        Style(int background, int hover) {
            this.background = background;
            this.hover = hover;
        }
    }

    private final Style style;
    private boolean selected;
    private int accent = 0xFFFFFFFF;

    public FlatButton(int x, int y, int width, int height, Component message, Style style, OnPress onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.style = style;
    }

    public FlatButton selected(boolean selected) {
        this.selected = selected;
        return this;
    }

    /** RGB color for the selected state. */
    public FlatButton accent(int rgb) {
        this.accent = 0xFF000000 | rgb;
        return this;
    }

    public FlatButton tooltip(String text) {
        setTooltip(Tooltip.create(Component.literal(text)));
        return this;
    }

    public FlatButton enabled(boolean enabled) {
        this.active = enabled;
        return this;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY(), x2 = x + width, y2 = y + height;
        boolean hovered = isHoveredOrFocused() && active;

        if (style == Style.TAB) {
            if (selected) g.fill(x, y, x2, y2, 0x18FFFFFF);
            else if (hovered) g.fill(x, y, x2, y2, style.hover);
            if (selected) g.fill(x, y2 - 2, x2, y2, accent);
        } else if (selected) {
            // A selected switch segment: filled with the accent color
            g.fill(x, y, x2, y2, (accent & 0x00FFFFFF) | 0x99000000);
            g.renderOutline(x, y, width, height, accent);
        } else {
            g.fill(x, y, x2, y2, active ? (hovered ? style.hover : style.background) : 0xFF26282C);
            g.renderOutline(x, y, width, height, hovered ? 0xFF8A8D93 : 0xFF1A1B1E);
        }

        int color;
        if (!active && !selected) color = 0xFF6B6E73;
        else if (style == Style.TAB && !selected) color = hovered ? 0xFFFFFFFF : 0xFFB0B3B8;
        else color = 0xFFFFFFFF;
        var font = Minecraft.getInstance().font;
        g.drawCenteredString(font, getMessage(), x + width / 2, y + (height - 8) / 2, color);
    }
}
