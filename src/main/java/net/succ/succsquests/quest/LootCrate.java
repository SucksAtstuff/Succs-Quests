package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A reward table as an item (FTB Quests' loot_crate): opening one gives the table's loot.
 *
 * @param stringId the crate's id, stored on the item (FTB: string_id)
 * @param name     the item's name (FTB: item_name)
 * @param color    tint of the crate (RGB)
 * @param glow     enchantment glint
 * @param passive  drop weight from passive mobs killed by players (FTB: drops.passive)
 * @param monster  drop weight from monsters
 * @param boss     drop weight from bosses
 */
public record LootCrate(String stringId, String name, int color, boolean glow, int passive, int monster, int boss) {
    public static final Codec<LootCrate> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("string_id").forGetter(LootCrate::stringId),
            Codec.STRING.optionalFieldOf("name", "").forGetter(LootCrate::name),
            Codec.INT.optionalFieldOf("color", 0xFFFFFF).forGetter(LootCrate::color),
            Codec.BOOL.optionalFieldOf("glow", false).forGetter(LootCrate::glow),
            Codec.INT.optionalFieldOf("passive", 0).forGetter(LootCrate::passive),
            Codec.INT.optionalFieldOf("monster", 0).forGetter(LootCrate::monster),
            Codec.INT.optionalFieldOf("boss", 0).forGetter(LootCrate::boss)
    ).apply(i, LootCrate::new));

    public int weight(MobKind kind) {
        return switch (kind) {
            case PASSIVE -> passive;
            case MONSTER -> monster;
            case BOSS -> boss;
        };
    }

    public enum MobKind { PASSIVE, MONSTER, BOSS }
}
