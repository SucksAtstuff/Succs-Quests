package net.succ.succsquests.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.succ.succsquests.SuccsQuests;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Quest progress for every team, saved with the world in data/succsquests.dat. */
public class ProgressData extends SavedData {
    private static final Factory<ProgressData> FACTORY = new Factory<>(ProgressData::new, ProgressData::load);

    private final Map<UUID, TeamProgress> teams = new HashMap<>();
    /** Players who were given a quest book on their first join. */
    private final Set<UUID> gotBook = new HashSet<>();
    /** Each player's pinned quests, in the order they were pinned. */
    private final Map<UUID, java.util.LinkedHashSet<String>> pinned = new HashMap<>();
    private final Set<UUID> autoPin = new HashSet<>();
    /** When each player last took the emergency items (ms). */
    private final Map<UUID, Long> emergencyTaken = new HashMap<>();

    public java.util.List<String> pinned(UUID player) {
        return java.util.List.copyOf(pinned.getOrDefault(player, new java.util.LinkedHashSet<>()));
    }

    public void setPinned(UUID player, String questId, boolean on) {
        var set = pinned.computeIfAbsent(player, k -> new java.util.LinkedHashSet<>());
        if (on ? set.add(questId) : set.remove(questId)) setDirty();
    }

    public boolean autoPin(UUID player) {
        return autoPin.contains(player);
    }

    public void setAutoPin(UUID player, boolean on) {
        if (on ? autoPin.add(player) : autoPin.remove(player)) setDirty();
    }

    public long emergencyTaken(UUID player) {
        return emergencyTaken.getOrDefault(player, 0L);
    }

    public void setEmergencyTaken(UUID player, long time) {
        emergencyTaken.put(player, time);
        setDirty();
    }

    /** @return true the first time it's called for a player */
    public boolean markGotBook(UUID player) {
        boolean first = gotBook.add(player);
        if (first) setDirty();
        return first;
    }

    /** Progress of one team. Claimed rewards are per player, since every member claims their own. */
    public static final class TeamProgress implements net.succ.succsquests.quest.QuestLogic.Progress {
        final Map<String, Long> tasks = new HashMap<>();
        final Map<String, Long> completed = new HashMap<>();
        final Map<UUID, Set<String>> claimed = new HashMap<>();
        /** Team rewards (given once per team) that someone in the team already got. */
        final Set<String> teamRewardsGiven = new HashSet<>();

        public long task(String taskId) { return tasks.getOrDefault(taskId, 0L); }
        public boolean isComplete(String questId) { return completed.containsKey(questId); }
        public boolean hasClaimed(UUID player, String questId) { return claimed.getOrDefault(player, Set.of()).contains(questId); }
        public Map<String, Long> taskMap() { return tasks; }
        public Set<String> completedQuests() { return completed.keySet(); }
        public Set<String> claimedBy(UUID player) { return claimed.getOrDefault(player, Set.of()); }
        public boolean teamRewardGiven(String rewardId) { return teamRewardsGiven.contains(rewardId); }
    }

    public static ProgressData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SuccsQuests.MODID);
    }

    public TeamProgress team(UUID teamId) {
        return teams.computeIfAbsent(teamId, k -> new TeamProgress());
    }

    /** @return true if it changed */
    public boolean setTask(UUID team, String taskId, long value) {
        TeamProgress p = team(team);
        Long old = p.tasks.put(taskId, value);
        boolean changed = old == null || old != value;
        if (changed) setDirty();
        return changed;
    }

    public void complete(UUID team, String questId, long time) {
        team(team).completed.put(questId, time);
        setDirty();
    }

    public void claim(UUID team, UUID player, String questId) {
        team(team).claimed.computeIfAbsent(player, k -> new HashSet<>()).add(questId);
        setDirty();
    }

    public void giveTeamReward(UUID team, String rewardId) {
        team(team).teamRewardsGiven.add(rewardId);
        setDirty();
    }

    /** Forgets a quest's completion, task progress and claims for a team. */
    public void reset(UUID team, String questId, Iterable<String> taskIds, Iterable<String> rewardIds) {
        TeamProgress p = team(team);
        p.completed.remove(questId);
        for (String t : taskIds) p.tasks.remove(t);
        p.claimed.values().forEach(s -> {
            s.remove(questId);
            s.remove(questId + AUTO);
        });
        for (String r : rewardIds) p.teamRewardsGiven.remove(r);
        setDirty();
    }

    /** Marks in a player's claims that a quest's automatic rewards were given. */
    public static final String AUTO = "#auto";

    public void resetAll(UUID team) {
        teams.remove(team);
        setDirty();
    }

    private static ProgressData load(CompoundTag tag, HolderLookup.Provider registries) {
        ProgressData data = new ProgressData();
        for (Tag t : tag.getList("got_book", Tag.TAG_STRING)) data.gotBook.add(UUID.fromString(t.getAsString()));
        CompoundTag pins = tag.getCompound("pinned");
        for (String player : pins.getAllKeys()) {
            var set = new java.util.LinkedHashSet<String>();
            for (Tag q : pins.getList(player, Tag.TAG_STRING)) set.add(q.getAsString());
            data.pinned.put(UUID.fromString(player), set);
        }
        for (Tag t : tag.getList("auto_pin", Tag.TAG_STRING)) data.autoPin.add(UUID.fromString(t.getAsString()));
        CompoundTag emergency = tag.getCompound("emergency_taken");
        for (String player : emergency.getAllKeys()) data.emergencyTaken.put(UUID.fromString(player), emergency.getLong(player));
        CompoundTag teamsTag = tag.getCompound("teams");
        for (String key : teamsTag.getAllKeys()) {
            CompoundTag t = teamsTag.getCompound(key);
            TeamProgress p = new TeamProgress();
            CompoundTag tasks = t.getCompound("tasks");
            for (String task : tasks.getAllKeys()) p.tasks.put(task, tasks.getLong(task));
            CompoundTag completed = t.getCompound("completed");
            for (String quest : completed.getAllKeys()) p.completed.put(quest, completed.getLong(quest));
            CompoundTag claimed = t.getCompound("claimed");
            for (String player : claimed.getAllKeys()) {
                Set<String> set = new HashSet<>();
                for (Tag q : claimed.getList(player, Tag.TAG_STRING)) set.add(q.getAsString());
                p.claimed.put(UUID.fromString(player), set);
            }
            for (Tag r : t.getList("team_rewards", Tag.TAG_STRING)) p.teamRewardsGiven.add(r.getAsString());
            data.teams.put(UUID.fromString(key), p);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag teamsTag = new CompoundTag();
        teams.forEach((id, p) -> {
            CompoundTag t = new CompoundTag();
            CompoundTag tasks = new CompoundTag();
            p.tasks.forEach(tasks::putLong);
            t.put("tasks", tasks);
            CompoundTag completed = new CompoundTag();
            p.completed.forEach(completed::putLong);
            t.put("completed", completed);
            CompoundTag claimed = new CompoundTag();
            p.claimed.forEach((player, quests) -> {
                ListTag list = new ListTag();
                quests.forEach(q -> list.add(StringTag.valueOf(q)));
                claimed.put(player.toString(), list);
            });
            t.put("claimed", claimed);
            ListTag teamRewards = new ListTag();
            p.teamRewardsGiven.forEach(r -> teamRewards.add(StringTag.valueOf(r)));
            t.put("team_rewards", teamRewards);
            teamsTag.put(id.toString(), t);
        });
        tag.put("teams", teamsTag);
        ListTag books = new ListTag();
        gotBook.forEach(p -> books.add(StringTag.valueOf(p.toString())));
        tag.put("got_book", books);
        CompoundTag pins = new CompoundTag();
        pinned.forEach((player, quests) -> {
            ListTag list = new ListTag();
            quests.forEach(q -> list.add(StringTag.valueOf(q)));
            pins.put(player.toString(), list);
        });
        tag.put("pinned", pins);
        ListTag auto = new ListTag();
        autoPin.forEach(p -> auto.add(StringTag.valueOf(p.toString())));
        tag.put("auto_pin", auto);
        CompoundTag emergency = new CompoundTag();
        emergencyTaken.forEach((p, t) -> emergency.putLong(p.toString(), t));
        tag.put("emergency_taken", emergency);
        return tag;
    }
}
