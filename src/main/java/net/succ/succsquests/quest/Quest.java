package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Optional;

/**
 * One quest: a node on its chapter's map at (x, y) in grid units. It unlocks when all quests in
 * dependencies are complete, and completes when all its tasks are done.
 */
public record Quest(String id, String title, List<String> description, Optional<ItemStack> iconItem, double x, double y,
                    double size, Shape shape, List<String> dependencies, boolean hiddenUntilUnlocked,
                    List<Task> tasks, List<Reward> rewards, String subtitle, QuestOptions options) {

    /** With default options. */
    public Quest(String id, String title, List<String> description, Optional<ItemStack> iconItem, double x, double y,
                 double size, Shape shape, List<String> dependencies, boolean hiddenUntilUnlocked,
                 List<Task> tasks, List<Reward> rewards, String subtitle) {
        this(id, title, description, iconItem, x, y, size, shape, dependencies, hiddenUntilUnlocked, tasks, rewards, subtitle, QuestOptions.DEFAULT);
    }

    /** Without a subtitle. */
    public Quest(String id, String title, List<String> description, Optional<ItemStack> iconItem, double x, double y,
                 double size, Shape shape, List<String> dependencies, boolean hiddenUntilUnlocked,
                 List<Task> tasks, List<Reward> rewards) {
        this(id, title, description, iconItem, x, y, size, shape, dependencies, hiddenUntilUnlocked, tasks, rewards, "");
    }

    public Quest withPosition(double newX, double newY) {
        return new Quest(id, title, description, iconItem, newX, newY, size, shape, dependencies, hiddenUntilUnlocked, tasks, rewards, subtitle, options);
    }

    public Quest withDependencies(List<String> deps) {
        return new Quest(id, title, description, iconItem, x, y, size, shape, List.copyOf(deps), hiddenUntilUnlocked, tasks, rewards, subtitle, options);
    }

    public Quest withId(String newId) {
        return new Quest(newId, title, description, iconItem, x, y, size, shape, dependencies, hiddenUntilUnlocked, tasks, rewards, subtitle, options);
    }

    public Quest withOptions(QuestOptions newOptions) {
        return new Quest(id, title, description, iconItem, x, y, size, shape, dependencies, hiddenUntilUnlocked, tasks, rewards, subtitle, newOptions);
    }

    /** FTB Quests' quest shapes; NONE draws only the icon. */
    public enum Shape {
        CIRCLE, SQUARE, RSQUARE, DIAMOND, PENTAGON, HEXAGON, OCTAGON, HEART, GEAR, NONE;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Shape byKey(String key) {
            for (Shape s : values()) if (s.key().equals(key)) return s;
            return CIRCLE;
        }

        public static final Codec<Shape> CODEC = Codec.STRING.xmap(Shape::byKey, Shape::key);
    }

    public static final Codec<Quest> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("id").xmap(o -> o.orElseGet(Ids::random), Optional::of).forGetter(Quest::id),
            Codec.STRING.optionalFieldOf("title", "").forGetter(Quest::title),
            Codec.STRING.listOf().optionalFieldOf("description", List.of()).forGetter(Quest::description),
            ItemStack.CODEC.optionalFieldOf("icon").forGetter(Quest::iconItem),
            Codec.DOUBLE.optionalFieldOf("x", 0.0).forGetter(Quest::x),
            Codec.DOUBLE.optionalFieldOf("y", 0.0).forGetter(Quest::y),
            Codec.DOUBLE.optionalFieldOf("size", 1.0).forGetter(Quest::size),
            Shape.CODEC.optionalFieldOf("shape", Shape.CIRCLE).forGetter(Quest::shape),
            Codec.STRING.listOf().optionalFieldOf("dependencies", List.of()).forGetter(Quest::dependencies),
            Codec.BOOL.optionalFieldOf("hidden_until_unlocked", false).forGetter(Quest::hiddenUntilUnlocked),
            Task.CODEC.listOf().optionalFieldOf("tasks", List.of()).forGetter(Quest::tasks),
            Reward.CODEC.listOf().optionalFieldOf("rewards", List.of()).forGetter(Quest::rewards),
            Codec.STRING.optionalFieldOf("subtitle", "").forGetter(Quest::subtitle),
            QuestOptions.CODEC.optionalFieldOf("options", QuestOptions.DEFAULT).forGetter(Quest::options)
    ).apply(i, Quest::new));

    /** The icon shown on the map: the quest's own, or its first task's. */
    public ItemStack icon() {
        if (iconItem.isPresent() && !iconItem.get().isEmpty()) return iconItem.get();
        return tasks.isEmpty() ? new ItemStack(Items.BOOK) : tasks.getFirst().icon();
    }

    /** The title, or the first task's title if none was set. */
    public String displayTitle() {
        if (!title.isEmpty()) return title;
        return tasks.isEmpty() ? "Quest" : tasks.getFirst().title().getString();
    }
}
