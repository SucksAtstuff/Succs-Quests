package net.succ.succsquests;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server config: <world>/serverconfig or config/succsquests-server.toml. */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue GIVE_BOOK_ON_FIRST_JOIN = B
            .comment("Give every player a quest book the first time they join.")
            .define("giveBookOnFirstJoin", true);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
