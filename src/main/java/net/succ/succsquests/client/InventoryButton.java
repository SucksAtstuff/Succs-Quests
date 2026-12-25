package net.succ.succsquests.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * The quest book button in the top-left corner of the inventory screen (survival and creative), like
 * FTB Quests'. Buttons from other mods in that corner (Succs Claims' team button) are left alone:
 * each takes the next free spot in the row.
 */
public class InventoryButton extends AbstractButton {
    public static final int SIZE = 20, GAP = 2, MARGIN = 4;

    private final ItemStack icon;
    private final Runnable action;

    public InventoryButton(int x, int y, ItemStack icon, Component tooltip, Runnable action) {
        super(x, y, SIZE, SIZE, tooltip);
        this.icon = icon;
        this.action = action;
        setTooltip(Tooltip.create(tooltip));
    }

    /** Adds a button at the next free spot in the top-left row of an inventory screen. */
    public static void add(ScreenEvent.Init.Post event, ItemStack icon, Component tooltip, Runnable action) {
        if (!(event.getScreen() instanceof EffectRenderingInventoryScreen<?>)) return;
        event.addListener(new InventoryButton(nextFreeX(event.getScreen()), MARGIN, icon, tooltip, action));
    }

    private static int nextFreeX(Screen screen) {
        int x = MARGIN;
        boolean moved = true;
        while (moved) {
            moved = false;
            for (var child : screen.children()) {
                if (child instanceof AbstractWidget w && w.getY() < MARGIN + SIZE && w.getY() + w.getHeight() > MARGIN
                        && w.getX() < x + SIZE && w.getX() + w.getWidth() > x) {
                    x = w.getX() + w.getWidth() + GAP;
                    moved = true;
                }
            }
        }
        return x;
    }

    /** The area the corner buttons take up (for EMI, so its panel stays clear of them). */
    public static int[] cornerBounds(Screen screen) {
        int right = 0;
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget w && w.getY() == MARGIN && w.getHeight() == SIZE && w.getWidth() == SIZE && w.getX() >= MARGIN
                    && w.getX() < 400 && w.getClass().getSimpleName().equals("InventoryButton")) {
                right = Math.max(right, w.getX() + SIZE);
            }
        }
        return right == 0 ? null : new int[]{0, 0, right + GAP, MARGIN + SIZE + GAP};
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY();
        boolean hover = isHoveredOrFocused();
        g.fill(x, y, x + width, y + height, hover ? 0xE0303438 : 0xC0181A1D);
        g.renderOutline(x, y, width, height, hover ? 0xFFE8C468 : 0xFF3A3D42);
        g.renderFakeItem(icon, x + 2, y + 2);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
