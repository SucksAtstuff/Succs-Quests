package net.succ.succsquests.data;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestBook;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.Task;

import java.util.List;
import java.util.Optional;

/** The book written on first start, so there's something to look at and an example of the file format. */
final class ExampleBook {
    private ExampleBook() {}

    static QuestBook create() {
        Quest welcome = quest("C0B137FE2D792459" /* welcome */, "Welcome!", List.of("This is your quest book.", "Click a quest to see what it needs, then claim its rewards."),
                0, 0, 1.5, Quest.Shape.SQUARE, List.of(),
                List.of(new Task.CheckmarkTask("2C7A60D63D878929" /* welcome_check */, Optional.of("Read this"))),
                List.of(new Reward.XpReward("87F8CE7F14BD347B" /* welcome_xp */, 50, false)));
        Quest wood = quest("E8002C169040AF08" /* wood */, "Punch a Tree", List.of("Every journey starts with some logs."), 2, 0, 1, Quest.Shape.CIRCLE, List.of("C0B137FE2D792459" /* welcome */),
                List.of(new Task.ItemTask("7E6C9B9C36D40375" /* wood_logs */, Optional.empty(), Optional.of(net.minecraft.tags.ItemTags.LOGS), 16, false, Optional.empty())),
                List.of(new Reward.ItemReward("3590A607A0E282E1" /* wood_apples */, new ItemStack(Items.APPLE, 4))));
        Quest table = quest("C3EE137D4F22EB06" /* table */, "", List.of(), 4, -1, 1, Quest.Shape.CIRCLE, List.of("E8002C169040AF08" /* wood */),
                List.of(item("72A7BC615757E025" /* table_item */, Items.CRAFTING_TABLE, 1, false)), List.of(new Reward.XpReward("4FDBB8ED40DA2039" /* table_xp */, 2, true)));
        Quest iron = quest("B6A8F89581549D66" /* iron */, "Iron Age", List.of("Smelt some iron. You'll need it for nearly everything."), 4, 1, 1, Quest.Shape.CIRCLE, List.of("E8002C169040AF08" /* wood */),
                List.of(item("AAC3D13F055A43B0" /* iron_ingots */, Items.IRON_INGOT, 8, true)),
                List.of(new Reward.ItemReward("728AD8FF5A6D391F" /* iron_bucket */, new ItemStack(Items.BUCKET))));
        Quest zombies = quest("E3792CDDED60D85F" /* zombies */, "Night Shift", List.of("Defend yourself."), 6, 1, 1, Quest.Shape.CIRCLE, List.of("B6A8F89581549D66" /* iron */),
                List.of(new Task.KillTask("A8C8D092E69FD318" /* zombies_kill */, ResourceLocation.withDefaultNamespace("zombie"), 5, Optional.empty())),
                List.of(new Reward.ItemReward("5A5D635DE9E5F259" /* zombies_bread */, new ItemStack(Items.BREAD, 8))));
        Quest nether = quest("BF42128670E8E7CE" /* nether */, "Into the Nether", List.of("Build a portal and step through."), 8, 0, 1.25, Quest.Shape.DIAMOND, List.of("E3792CDDED60D85F" /* zombies */, "C3EE137D4F22EB06" /* table */),
                List.of(new Task.LocationTask("4B8DA4C6C2765FC9" /* nether_visit */, Level.NETHER, Optional.empty(), Optional.empty(), Optional.empty(), 16,
                        Optional.of("Step through a Nether portal"))),
                List.of(new Reward.ItemReward("7385A9CD772D5018" /* nether_gold */, new ItemStack(Items.GOLD_INGOT, 6)), new Reward.XpReward("07B2CDEB4F701F79" /* nether_xp */, 5, true)));
        Chapter chapter = new Chapter("getting_started", "Getting Started", Optional.of(new ItemStack(Items.OAK_SAPLING)),
                List.of(welcome, wood, table, iron, zombies, nether));
        return new QuestBook("Quests", List.of(chapter));
    }

    private static Task item(String id, net.minecraft.world.item.Item item, long count, boolean consume) {
        return new Task.ItemTask(id, Optional.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)), Optional.empty(), count, consume, Optional.empty());
    }

    private static Quest quest(String id, String title, List<String> description, double x, double y, double size, Quest.Shape shape,
                               List<String> deps, List<Task> tasks, List<Reward> rewards) {
        return new Quest(id, title, description, Optional.empty(), x, y, size, shape, deps, false, tasks, rewards);
    }
}
