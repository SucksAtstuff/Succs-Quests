package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Optional;

/**
 * A page of the quest book, with its own map of quests (saved as chapters/<id>.snbt).
 *
 * @param group          the chapter group it's listed under ("" for none)
 * @param images         pictures on the map
 * @param links          quests from other chapters shown here too
 * @param alwaysInvisible only shown while editing (FTB: always_invisible)
 * @param autofocus      quest to center on when the chapter opens ("" for the middle)
 */
public record Chapter(String id, String title, Optional<ItemStack> iconItem, List<Quest> quests, String group,
                      List<ChapterImage> images, List<QuestLink> links, boolean alwaysInvisible, String autofocus,
                      QuestOptions.Progression progression) {
    public static final Codec<Chapter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("id").xmap(o -> o.orElseGet(Ids::random), Optional::of).forGetter(Chapter::id),
            Codec.STRING.optionalFieldOf("title", "Chapter").forGetter(Chapter::title),
            ItemStack.CODEC.optionalFieldOf("icon").forGetter(Chapter::iconItem),
            Quest.CODEC.listOf().optionalFieldOf("quests", List.of()).forGetter(Chapter::quests),
            Codec.STRING.optionalFieldOf("group", "").forGetter(Chapter::group),
            ChapterImage.CODEC.listOf().optionalFieldOf("images", List.of()).forGetter(Chapter::images),
            QuestLink.CODEC.listOf().optionalFieldOf("links", List.of()).forGetter(Chapter::links),
            Codec.BOOL.optionalFieldOf("always_invisible", false).forGetter(Chapter::alwaysInvisible),
            Codec.STRING.optionalFieldOf("autofocus", "").forGetter(Chapter::autofocus),
            QuestOptions.Progression.CODEC.optionalFieldOf("progression", QuestOptions.Progression.DEFAULT).forGetter(Chapter::progression)
    ).apply(i, Chapter::new));

    public Chapter(String id, String title, Optional<ItemStack> iconItem, List<Quest> quests, String group,
                   List<ChapterImage> images, List<QuestLink> links, boolean alwaysInvisible, String autofocus) {
        this(id, title, iconItem, quests, group, images, links, alwaysInvisible, autofocus, QuestOptions.Progression.DEFAULT);
    }

    public Chapter withProgression(QuestOptions.Progression mode) {
        return new Chapter(id, title, iconItem, quests, group, images, links, alwaysInvisible, autofocus, mode);
    }

    public Chapter(String id, String title, Optional<ItemStack> iconItem, List<Quest> quests) {
        this(id, title, iconItem, quests, "", List.of(), List.of(), false, "");
    }

    public Chapter withQuests(List<Quest> newQuests) {
        return new Chapter(id, title, iconItem, newQuests, group, images, links, alwaysInvisible, autofocus, progression);
    }

    public Chapter withMeta(String newTitle, Optional<ItemStack> newIcon, String newGroup) {
        return new Chapter(id, newTitle, newIcon, quests, newGroup, images, links, alwaysInvisible, autofocus, progression);
    }

    public Chapter withExtras(List<ChapterImage> newImages, List<QuestLink> newLinks) {
        return new Chapter(id, title, iconItem, quests, group, List.copyOf(newImages), List.copyOf(newLinks), alwaysInvisible, autofocus, progression);
    }

    public ItemStack icon() {
        if (iconItem.isPresent() && !iconItem.get().isEmpty()) return iconItem.get();
        return quests.isEmpty() ? new ItemStack(Items.BOOK) : quests.getFirst().icon();
    }
}
