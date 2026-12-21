package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Book-wide settings, FTB Quests' data.snbt (FTB names in brackets).
 *
 * @param progression       linear or flexible, for quests and chapters set to "default" (progression_mode)
 * @param autoClaim         how rewards set to "default" are claimed (default_autoclaim_rewards)
 * @param defaultShape      shape of quests that don't set one (default_quest_shape)
 * @param emergencyItems    items players can get from the book when stuck (emergency_items)
 * @param emergencyCooldown seconds between getting them (emergency_items_cooldown)
 * @param disableGui        players can't open the book (disable_gui); ops still can
 * @param lockMessage       shown instead when it's disabled (lock_message)
 * @param pauseGame         the book pauses singleplayer (pause_game)
 * @param showLockIcons     padlocks on locked quests (show_lock_icons)
 * @param dropBookOnDeath   the quest book drops on death instead of staying with the player (drop_book_on_death)
 * @param detectionDelay    ticks between checking inventories, positions... (detection_delay)
 * @param gridScale         snapping when moving quests in the editor, in grid squares (grid_scale)
 * @param dropLootCrates    mobs killed by players can drop loot crates (drop_loot_crates)
 * @param noDrop            weight of "no crate" per kind of mob (loot_crate_no_drop): passive, monster, boss
 */
public record BookSettings(QuestOptions.Progression progression, QuestOptions.AutoClaim autoClaim, Quest.Shape defaultShape,
                           List<ItemStack> emergencyItems, int emergencyCooldown, boolean disableGui, String lockMessage,
                           boolean pauseGame, boolean showLockIcons, boolean dropBookOnDeath, int detectionDelay, double gridScale,
                           boolean dropLootCrates, NoDrop noDrop) {
    public static final BookSettings DEFAULT = new BookSettings(QuestOptions.Progression.LINEAR, QuestOptions.AutoClaim.DISABLED,
            Quest.Shape.CIRCLE, List.of(), 300, false, "", false, true, false, 20, 0.5, false, NoDrop.NONE);

    public BookSettings(QuestOptions.Progression progression, QuestOptions.AutoClaim autoClaim, Quest.Shape defaultShape,
                        List<ItemStack> emergencyItems, int emergencyCooldown, boolean disableGui, String lockMessage,
                        boolean pauseGame, boolean showLockIcons, boolean dropBookOnDeath, int detectionDelay, double gridScale) {
        this(progression, autoClaim, defaultShape, emergencyItems, emergencyCooldown, disableGui, lockMessage, pauseGame, showLockIcons,
                dropBookOnDeath, detectionDelay, gridScale, false, NoDrop.NONE);
    }

    /** Weights of dropping nothing, per kind of mob. */
    public record NoDrop(int passive, int monster, int boss) {
        public static final NoDrop NONE = new NoDrop(0, 0, 0);
        public static final Codec<NoDrop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("passive", 0).forGetter(NoDrop::passive),
                Codec.INT.optionalFieldOf("monster", 0).forGetter(NoDrop::monster),
                Codec.INT.optionalFieldOf("boss", 0).forGetter(NoDrop::boss)
        ).apply(i, NoDrop::new));

        public int weight(LootCrate.MobKind kind) {
            return switch (kind) {
                case PASSIVE -> passive;
                case MONSTER -> monster;
                case BOSS -> boss;
            };
        }
    }

    public BookSettings {
        if (progression == QuestOptions.Progression.DEFAULT) progression = QuestOptions.Progression.LINEAR;
        if (autoClaim == QuestOptions.AutoClaim.DEFAULT) autoClaim = QuestOptions.AutoClaim.DISABLED;
        emergencyItems = List.copyOf(emergencyItems);
        emergencyCooldown = Math.max(0, emergencyCooldown);
        detectionDelay = Math.max(1, detectionDelay);
        if (!(gridScale > 0)) gridScale = 0.5;
    }

    public static final Codec<BookSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            QuestOptions.Progression.CODEC.optionalFieldOf("progression", QuestOptions.Progression.LINEAR).forGetter(BookSettings::progression),
            QuestOptions.AutoClaim.CODEC.optionalFieldOf("auto_claim", QuestOptions.AutoClaim.DISABLED).forGetter(BookSettings::autoClaim),
            Codec.STRING.xmap(Quest.Shape::byKey, Quest.Shape::key).optionalFieldOf("default_shape", Quest.Shape.CIRCLE).forGetter(BookSettings::defaultShape),
            ItemStack.CODEC.listOf().optionalFieldOf("emergency_items", List.of()).forGetter(BookSettings::emergencyItems),
            Codec.INT.optionalFieldOf("emergency_cooldown", 300).forGetter(BookSettings::emergencyCooldown),
            Codec.BOOL.optionalFieldOf("disable_gui", false).forGetter(BookSettings::disableGui),
            Codec.STRING.optionalFieldOf("lock_message", "").forGetter(BookSettings::lockMessage),
            Codec.BOOL.optionalFieldOf("pause_game", false).forGetter(BookSettings::pauseGame),
            Codec.BOOL.optionalFieldOf("show_lock_icons", true).forGetter(BookSettings::showLockIcons),
            Codec.BOOL.optionalFieldOf("drop_book_on_death", false).forGetter(BookSettings::dropBookOnDeath),
            Codec.INT.optionalFieldOf("detection_delay", 20).forGetter(BookSettings::detectionDelay),
            Codec.DOUBLE.optionalFieldOf("grid_scale", 0.5).forGetter(BookSettings::gridScale),
            Codec.BOOL.optionalFieldOf("drop_loot_crates", false).forGetter(BookSettings::dropLootCrates),
            NoDrop.CODEC.optionalFieldOf("no_drop", NoDrop.NONE).forGetter(BookSettings::noDrop)
    ).apply(i, BookSettings::new));

    public BookSettings withAutoClaim(QuestOptions.AutoClaim a) {
        return new BookSettings(progression, a, defaultShape, emergencyItems, emergencyCooldown, disableGui, lockMessage, pauseGame,
                showLockIcons, dropBookOnDeath, detectionDelay, gridScale, dropLootCrates, noDrop);
    }
}
