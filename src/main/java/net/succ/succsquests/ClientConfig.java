package net.succ.succsquests;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client settings (config/succsquests-client.toml): the pinned quest tracker. */
public final class ClientConfig {
    public enum Position { TOP_LEFT, TOP_RIGHT, MIDDLE_LEFT, MIDDLE_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    public enum Visibility { QUESTS_AND_TASKS, QUESTS_ONLY, HIDDEN }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.EnumValue<Position> TRACKER_POSITION = B
            .comment("Where pinned quests are shown on screen.")
            .defineEnum("trackerPosition", Position.MIDDLE_RIGHT);
    public static final ModConfigSpec.EnumValue<Visibility> TRACKER_VISIBILITY = B
            .comment("What the tracker shows (the tracker key cycles this).")
            .defineEnum("trackerVisibility", Visibility.QUESTS_AND_TASKS);
    public static final ModConfigSpec.DoubleValue TRACKER_SCALE = B
            .comment("Size of the tracker.")
            .defineInRange("trackerScale", 1.0, 0.5, 2.0);
    public static final ModConfigSpec.IntValue TRACKER_MAX_QUESTS = B
            .comment("At most this many quests are listed.")
            .defineInRange("trackerMaxQuests", 6, 1, 30);

    public static final ModConfigSpec SPEC = B.build();

    private ClientConfig() {}
}
