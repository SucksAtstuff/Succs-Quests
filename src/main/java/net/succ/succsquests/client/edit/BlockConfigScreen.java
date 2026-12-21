package net.succ.succsquests.client.edit;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.block.BarrierBlock;
import net.succ.succsquests.block.BarrierBlockEntity;
import net.succ.succsquests.block.DetectorBlockEntity;
import net.succ.succsquests.block.TaskScreenBlockEntity;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.network.Payloads;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestText;
import net.succ.succsquests.quest.Task;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings of a quest block: the quest (barrier), stage (stage barrier), quest or task and radius
 * (detector) or task (task screen). Quests and tasks are picked by typing part of their name.
 */
public class BlockConfigScreen extends FormScreen {
    public enum Kind { QUEST_BARRIER, STAGE_BARRIER, DETECTOR, TASK_SCREEN }

    private final BlockPos pos;
    private final Kind kind;
    private final String current;
    private final int currentRadius;
    private TextField target, radius;

    private BlockConfigScreen(BlockPos pos, Kind kind, String current, int currentRadius, ItemStack icon) {
        super(null, switch (kind) {
            case QUEST_BARRIER -> "Quest barrier";
            case STAGE_BARRIER -> "Stage barrier";
            case DETECTOR -> "Quest detector";
            case TASK_SCREEN -> "Task screen";
        });
        this.pos = pos;
        this.kind = kind;
        this.current = current;
        this.currentRadius = currentRadius;
        this.icon = icon;
    }

    private final ItemStack icon;

    @Nullable
    public static BlockConfigScreen of(Level level, BlockPos pos) {
        ItemStack icon = new ItemStack(level.getBlockState(pos).getBlock());
        return switch (level.getBlockEntity(pos)) {
            case BarrierBlockEntity be -> new BlockConfigScreen(pos,
                    level.getBlockState(pos).getBlock() instanceof BarrierBlock b && b.stage ? Kind.STAGE_BARRIER : Kind.QUEST_BARRIER, be.target(), 0, icon);
            case DetectorBlockEntity be -> new BlockConfigScreen(pos, Kind.DETECTOR, be.target(), be.radius(), icon);
            case TaskScreenBlockEntity be -> new BlockConfigScreen(pos, Kind.TASK_SCREEN, be.target(), 0, icon);
            case null, default -> null;
        };
    }

    @Override
    protected ItemStack titleIcon() {
        return icon;
    }

    // "Title [ID]" labels for the suggestions; the id in brackets is what's saved

    private static String label(Quest quest) {
        return QuestText.plain(quest.displayTitle()) + " [" + quest.id() + "]";
    }

    private static String label(Quest quest, Task task) {
        return QuestText.plain(quest.displayTitle()) + " > " + task.title().getString() + " [" + task.id() + "]";
    }

    private static List<String> quests() {
        List<String> out = new ArrayList<>();
        for (Quest q : ClientQuests.book().allQuests()) out.add(label(q));
        return out;
    }

    private static List<String> tasks() {
        List<String> out = new ArrayList<>();
        for (Quest q : ClientQuests.book().allQuests()) for (Task t : q.tasks()) out.add(label(q, t));
        return out;
    }

    private String currentLabel() {
        if (current.isEmpty() || kind == Kind.STAGE_BARRIER) return current;
        var book = ClientQuests.book();
        var quest = book.quest(current);
        if (quest.isPresent()) return label(quest.get());
        var task = book.task(current);
        if (task.isPresent()) return book.questOfTask(current).map(q -> label(q, task.get())).orElse(current);
        return current;
    }

    @Override
    protected void buildFields() {
        switch (kind) {
            case QUEST_BARRIER -> {
                target = text("Quest", currentLabel(), BlockConfigScreen::quests);
                target.hint("Type part of its name; its team can walk through once it's done");
            }
            case STAGE_BARRIER -> {
                target = text("Stage", currentLabel());
                target.hint("e.g. after_iron: players with this stage walk through");
            }
            case DETECTOR -> {
                target = text("Quest or task", currentLabel(), () -> {
                    List<String> all = new ArrayList<>(quests());
                    all.addAll(tasks());
                    return all;
                });
                target.hint("Type part of its name");
                radius = text("Radius", String.valueOf(currentRadius));
                radius.hint("Players this many blocks away count (when it gets redstone)");
            }
            case TASK_SCREEN -> {
                target = text("Task", currentLabel(), BlockConfigScreen::tasks);
                target.hint("Type part of the quest's name");
            }
        }
    }

    /** The id in a "Title [ID]" label, or the text itself. */
    private static String idOf(String value) {
        int open = value.lastIndexOf('['), close = value.lastIndexOf(']');
        if (open >= 0 && close > open) return value.substring(open + 1, close).trim();
        return value.trim();
    }

    @Override
    protected boolean save() {
        String value = target.trimmed();
        String id = kind == Kind.STAGE_BARRIER ? value : idOf(value);
        var book = ClientQuests.book();
        if (!id.isEmpty()) {
            switch (kind) {
                case STAGE_BARRIER -> {
                    if (id.contains(" ")) {
                        error = "Stage names have no spaces";
                        return false;
                    }
                }
                case QUEST_BARRIER -> {
                    if (book.quest(id).isEmpty()) {
                        error = "Pick a quest from the list";
                        return false;
                    }
                }
                case DETECTOR -> {
                    if (book.quest(id).isEmpty() && book.task(id).isEmpty()) {
                        error = "Pick a quest or task from the list";
                        return false;
                    }
                }
                case TASK_SCREEN -> {
                    if (book.task(id).isEmpty()) {
                        error = "Pick a task from the list";
                        return false;
                    }
                }
            }
        }
        int r = 0;
        if (radius != null) {
            Long n = number(radius, (long) DetectorBlockEntity.DEFAULT_RADIUS, 1);
            if (n == null) return false;
            r = (int) Math.min(64, n);
        }
        PacketDistributor.sendToServer(new Payloads.ConfigureBlock(pos, id, r));
        return true;
    }
}
