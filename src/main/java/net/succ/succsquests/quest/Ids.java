package net.succ.succsquests.quest;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Random ids for quests, tasks and rewards, in FTB Quests' style (16 hex digits) so the files stay
 * compatible. Progress is saved by id, so ids never change.
 */
public final class Ids {
    private Ids() {}

    public static String random() {
        return String.format("%016X", ThreadLocalRandom.current().nextLong());
    }
}
