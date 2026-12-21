package net.succ.succsquests.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.succ.succsquests.ClientConfig;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestLogic;
import net.succ.succsquests.quest.QuestText;
import net.succ.succsquests.quest.Task;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The pinned quests on screen while playing: each quest with its tasks still to do. */
public final class PinnedTracker {
    private static final int WIDTH = 150;

    private PinnedTracker() {}

    /** Pinned quests that still matter, then (with auto-pin) every quest that can be worked on. */
    static List<Quest> shown() {
        var book = ClientQuests.book();
        Set<Quest> quests = new LinkedHashSet<>();
        for (String id : ClientQuests.pinned()) book.quest(id).filter(PinnedTracker::worthShowing).ifPresent(quests::add);
        if (ClientQuests.autoPin()) {
            for (Quest q : book.allQuests()) {
                if (!ClientQuests.isComplete(q) && ClientQuests.isVisible(q) && ClientQuests.isUnlocked(q) && !q.tasks().isEmpty()) quests.add(q);
            }
        }
        return new ArrayList<>(quests);
    }

    private static boolean worthShowing(Quest q) {
        if (!ClientQuests.isVisible(q)) return false;
        return !ClientQuests.isComplete(q) || ClientQuests.state(q) == ClientQuests.State.CLAIMABLE;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var visibility = ClientConfig.TRACKER_VISIBILITY.get();
        if (mc.player == null || mc.options.hideGui || visibility == ClientConfig.Visibility.HIDDEN || mc.getDebugOverlay().showDebugScreen()) return;
        if (mc.screen != null && !(mc.screen instanceof ChatScreen)) return;
        List<Quest> quests = shown();
        if (quests.isEmpty()) return;
        Font font = mc.font;
        int max = ClientConfig.TRACKER_MAX_QUESTS.get();

        // Lines first, to know the size
        record Line(FormattedCharSequence text, int color, boolean heading, String right) {}
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < Math.min(max, quests.size()); i++) {
            Quest q = quests.get(i);
            for (FormattedCharSequence t : font.split(QuestText.of(q.displayTitle()), WIDTH - 8)) lines.add(new Line(t, 0xFFE8C468, true, ""));
            if (ClientQuests.isComplete(q)) {
                lines.add(new Line(Component.literal("Rewards waiting!").withStyle(ChatFormatting.GREEN).getVisualOrderText(), 0xFF55FF55, false, ""));
                continue;
            }
            var tasks = q.tasks().stream().filter(t -> !ClientQuests.detailsHidden(q)).toList();
            if (visibility == ClientConfig.Visibility.QUESTS_ONLY) {
                long done = tasks.stream().filter(t -> QuestLogic.isTaskDone(taskView(), t)).count();
                lines.add(new Line(Component.literal(done + "/" + tasks.size() + " tasks").getVisualOrderText(), 0xFFAAAAAA, false, ""));
                continue;
            }
            for (Task t : tasks) {
                long have = ClientQuests.progress(t);
                if (have >= t.target()) continue;
                String right = t.target() > 1 ? have + "/" + t.target() : "";
                int room = WIDTH - 14 - (right.isEmpty() ? 0 : font.width(right) + 4);
                var text = font.split(Component.literal("• ").append(t.title()), room);
                if (!text.isEmpty()) lines.add(new Line(text.getFirst(), 0xFFCCCCCC, false, right));
            }
        }
        if (quests.size() > max) {
            lines.add(new Line(Component.literal("+" + (quests.size() - max) + " more").withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText(), 0xFF777777, false, ""));
        }

        float scale = ClientConfig.TRACKER_SCALE.get().floatValue();
        int h = lines.size() * 10 + 6, w = WIDTH;
        int sw = (int) (g.guiWidth() / scale), sh = (int) (g.guiHeight() / scale);
        var pos = ClientConfig.TRACKER_POSITION.get();
        int x = switch (pos) {
            case TOP_LEFT, MIDDLE_LEFT, BOTTOM_LEFT -> 4;
            default -> sw - w - 4;
        };
        int y = switch (pos) {
            case TOP_LEFT, TOP_RIGHT -> 4;
            case MIDDLE_LEFT, MIDDLE_RIGHT -> (sh - h) / 2;
            default -> sh - h - 40;
        };
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        g.fill(x, y, x + w, y + h, 0x88000000);
        int ly = y + 4;
        for (Line line : lines) {
            g.drawString(font, line.text(), x + (line.heading() ? 4 : 8), ly, line.color(), true);
            if (!line.right().isEmpty()) g.drawString(font, line.right(), x + w - 4 - font.width(line.right()), ly, 0xFFFFFFFF, true);
            ly += 10;
        }
        g.pose().popPose();
    }

    private static QuestLogic.Progress taskView() {
        return new QuestLogic.Progress() {
            @Override public boolean isComplete(String questId) { return ClientQuests.progress().completed().contains(questId); }
            @Override public long task(String taskId) { return ClientQuests.progress().tasks().getOrDefault(taskId, 0L); }
        };
    }
}
