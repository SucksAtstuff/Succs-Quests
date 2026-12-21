package net.succ.succsquests.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.succ.succsclaims.api.SuccsTeams;
import net.succ.succsquests.data.ProgressData;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.logic.Stages;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.Task;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * For other mods and KubeJS scripts (server side), e.g.
 * <pre>const Quests = Java.loadClass('net.succ.succsquests.api.SuccsQuestsApi')
 * Quests.addTaskProgress(player, '1A2B3C4D5E6F7A8B', 1)   // progress a "custom" task
 * if (Quests.isComplete(player, '0F2A5C1B7D3E9A40')) { ... }</pre>
 * Quest and task ids are the 16 hex digit ids from the quest files.
 */
public final class SuccsQuestsApi {
    private SuccsQuestsApi() {}

    public static boolean isComplete(ServerPlayer player, String questId) {
        return ProgressData.get(player.server).team(QuestManager.teamOf(player)).isComplete(questId);
    }

    public static boolean isStarted(ServerPlayer player, String questId) {
        var progress = ProgressData.get(player.server).team(QuestManager.teamOf(player));
        return QuestManager.book().quest(questId).map(q -> net.succ.succsquests.quest.QuestLogic.isStarted(progress, q)).orElse(false);
    }

    public static long getTaskProgress(ServerPlayer player, String taskId) {
        return ProgressData.get(player.server).team(QuestManager.teamOf(player)).task(taskId);
    }

    /** Sets a task's progress for the player's team (only goes up; the quest completes when its tasks are done). */
    public static void setTaskProgress(ServerPlayer player, String taskId, long value) {
        QuestManager.book().task(taskId).ifPresent(t -> QuestManager.setProgress(player.server, QuestManager.teamOf(player), t, value));
    }

    public static void addTaskProgress(ServerPlayer player, String taskId, long amount) {
        QuestManager.book().task(taskId).ifPresent(t -> QuestManager.addProgress(player.server, QuestManager.teamOf(player), t, amount));
    }

    /** Completes every task of a quest for the player's team. */
    public static void completeQuest(ServerPlayer player, String questId) {
        QuestManager.book().quest(questId).ifPresent(q -> {
            for (Task t : q.tasks()) QuestManager.setProgress(player.server, QuestManager.teamOf(player), t, t.target());
        });
    }

    public static void resetQuest(ServerPlayer player, String questId) {
        QuestManager.book().quest(questId).ifPresent(q -> QuestManager.reset(player.server, QuestManager.teamOf(player), q));
    }

    public static boolean hasStage(ServerPlayer player, String stage) {
        return Stages.has(player, stage);
    }

    public static void addStage(ServerPlayer player, String stage) {
        Stages.set(player, stage, true);
    }

    public static void removeStage(ServerPlayer player, String stage) {
        Stages.set(player, stage, false);
    }

    /** All quests, in book order. */
    public static List<Quest> quests() {
        return QuestManager.book().allQuests();
    }

    static List<ServerPlayer> onlineMembers(MinecraftServer server, UUID team) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID member : SuccsTeams.team(server, team).map(SuccsTeams.TeamInfo::members).orElse(Set.of(team))) {
            ServerPlayer p = server.getPlayerList().getPlayer(member);
            if (p != null) out.add(p);
        }
        return out;
    }
}
