package net.succ.succsquests.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.Task;

import java.util.List;
import java.util.UUID;

/**
 * Events on the NeoForge event bus, for other mods and KubeJS scripts, e.g.
 * <pre>NativeEvents.onEvent('net.succ.succsquests.api.SuccsQuestsEvent$QuestCompleted', event => {
 *     event.players.forEach(p => p.tell('Done: ' + event.questId))
 * })</pre>
 */
public abstract class SuccsQuestsEvent extends Event {
    private final MinecraftServer server;
    private final UUID team;

    protected SuccsQuestsEvent(MinecraftServer server, UUID team) {
        this.server = server;
        this.team = team;
    }

    public MinecraftServer getServer() { return server; }
    /** The team (Succs Claims team id, or the player's id when solo). */
    public UUID getTeam() { return team; }

    /** The team's members that are online. */
    public List<ServerPlayer> getPlayers() {
        return SuccsQuestsApi.onlineMembers(server, team);
    }

    /** A quest was completed by a team. */
    public static class QuestCompleted extends SuccsQuestsEvent {
        private final Quest quest;

        public QuestCompleted(MinecraftServer server, UUID team, Quest quest) {
            super(server, team);
            this.quest = quest;
        }

        public Quest getQuest() { return quest; }
        public String getQuestId() { return quest.id(); }
    }

    /** A team made its first progress on a quest. */
    public static class QuestStarted extends SuccsQuestsEvent {
        private final Quest quest;

        public QuestStarted(MinecraftServer server, UUID team, Quest quest) {
            super(server, team);
            this.quest = quest;
        }

        public Quest getQuest() { return quest; }
        public String getQuestId() { return quest.id(); }
    }

    /** A task was finished. */
    public static class TaskCompleted extends SuccsQuestsEvent {
        private final Quest quest;
        private final Task task;

        public TaskCompleted(MinecraftServer server, UUID team, Quest quest, Task task) {
            super(server, team);
            this.quest = quest;
            this.task = task;
        }

        public Quest getQuest() { return quest; }
        public Task getTask() { return task; }
        public String getTaskId() { return task.id(); }
    }

    /** A "custom" reward (FTB's custom reward type) is being given: the script decides what it does. */
    public static class CustomReward extends SuccsQuestsEvent {
        private final ServerPlayer player;
        private final Quest quest;
        private final Reward reward;

        public CustomReward(ServerPlayer player, UUID team, Quest quest, Reward reward) {
            super(player.server, team);
            this.player = player;
            this.quest = quest;
            this.reward = reward;
        }

        public ServerPlayer getPlayer() { return player; }
        public Quest getQuest() { return quest; }
        public Reward getReward() { return reward; }
        public String getRewardId() { return reward.id(); }
    }
}
