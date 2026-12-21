package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A list of weighted rewards that table rewards pick from (FTB Quests' reward tables, saved in
 * reward_tables/). lootSize is how many picks a "loot" reward makes.
 */
public record RewardTable(String id, String title, Optional<ItemStack> iconItem, int lootSize, List<Entry> entries, Optional<LootCrate> crate) {
    public RewardTable(String id, String title, Optional<ItemStack> iconItem, int lootSize, List<Entry> entries) {
        this(id, title, iconItem, lootSize, entries, Optional.empty());
    }

    public record Entry(Reward reward, float weight) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Reward.CODEC.fieldOf("reward").forGetter(Entry::reward),
                Codec.FLOAT.optionalFieldOf("weight", 1F).forGetter(Entry::weight)
        ).apply(i, Entry::new));
    }

    public static final Codec<RewardTable> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(RewardTable::id),
            Codec.STRING.optionalFieldOf("title", "").forGetter(RewardTable::title),
            ItemStack.CODEC.optionalFieldOf("icon").forGetter(RewardTable::iconItem),
            Codec.INT.optionalFieldOf("loot_size", 1).forGetter(RewardTable::lootSize),
            Entry.CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(RewardTable::entries),
            LootCrate.CODEC.optionalFieldOf("crate").forGetter(RewardTable::crate)
    ).apply(i, RewardTable::new));

    public String displayTitle() {
        return title.isBlank() ? "Reward table" : title;
    }

    /** One entry picked by weight, or null if the table is empty. */
    public Entry pick(RandomSource random) {
        float total = 0;
        for (Entry e : entries) total += Math.max(0, e.weight());
        if (total <= 0) return entries.isEmpty() ? null : entries.get(random.nextInt(entries.size()));
        float r = random.nextFloat() * total;
        for (Entry e : entries) {
            r -= Math.max(0, e.weight());
            if (r <= 0) return e;
        }
        return entries.getLast();
    }

    public List<Entry> pick(RandomSource random, int count) {
        List<Entry> out = new ArrayList<>();
        for (int k = 0; k < count; k++) {
            Entry e = pick(random);
            if (e != null) out.add(e);
        }
        return out;
    }
}
