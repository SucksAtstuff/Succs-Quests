package net.succ.succsquests.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.succ.succsquests.logic.QuestManager;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A detector's quest or task id, and how far around it players count. */
public class DetectorBlockEntity extends QuestBlockEntity {
    public static final int DEFAULT_RADIUS = 8;
    private int radius = DEFAULT_RADIUS;

    public DetectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DETECTOR_BE.get(), pos, state);
    }

    public int radius() {
        return radius;
    }

    public void setRadius(int radius) {
        this.radius = Math.max(1, Math.min(64, radius));
        changed();
    }

    /** Redstone turned on: completes the quest (or task) for the teams of players in range. */
    public int trigger(ServerLevel level) {
        if (target.isEmpty()) return 0;
        AABB box = new AABB(worldPosition).inflate(radius);
        Set<UUID> teams = new HashSet<>();
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, box, p -> !(p instanceof FakePlayer) && !p.isSpectator())) {
            if (teams.add(QuestManager.teamOf(p))) QuestManager.detect(level.getServer(), QuestManager.teamOf(p), target);
        }
        return teams.size();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("radius", radius);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        radius = tag.contains("radius") ? tag.getInt("radius") : DEFAULT_RADIUS;
    }
}
