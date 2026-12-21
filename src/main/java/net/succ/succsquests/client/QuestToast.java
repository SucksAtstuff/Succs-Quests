package net.succ.succsquests.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.succ.succsquests.quest.Quest;

/** "Quest complete!" popup in the corner, like an advancement toast. */
public class QuestToast implements Toast {
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("toast/advancement");
    private static final long DURATION = 5000;

    private final net.minecraft.network.chat.Component heading;
    private final net.minecraft.network.chat.Component title;
    private final ItemStack icon;

    public QuestToast(Quest quest) {
        this.heading = net.minecraft.network.chat.Component.literal("Quest complete!");
        this.title = net.succ.succsquests.quest.QuestText.of(quest.displayTitle());
        this.icon = quest.icon();
    }

    /** A toast reward: its title and description. */
    public QuestToast(String title, String description, ItemStack icon) {
        this.heading = net.succ.succsquests.quest.QuestText.of(title);
        this.title = net.succ.succsquests.quest.QuestText.of(description);
        this.icon = icon;
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        g.blitSprite(BACKGROUND, 0, 0, width(), height());
        var font = toasts.getMinecraft().font;
        var head = font.split(heading, width() - 36);
        if (!head.isEmpty()) g.drawString(font, head.getFirst(), 30, 7, 0xFFE8C468, false);
        var line = font.split(title, width() - 36);
        if (!line.isEmpty()) g.drawString(font, line.getFirst(), 30, 18, 0xFFFFFFFF, false);
        g.renderFakeItem(icon, 8, 8);
        return timeSinceLastVisible >= DURATION * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
