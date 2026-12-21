package net.succ.succsquests.compat.create;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** Measures Create machines near a player for the create_stress and create_speed tasks. Only loaded when Create is. */
public final class CreateTasks {
    private CreateTasks() {}

    /** The biggest stress capacity (SU) of any kinetic network with a part within radius blocks. */
    public static float capacityNear(ServerPlayer player, int radius) {
        float[] best = {0};
        Set<Long> seen = new HashSet<>();
        forKineticNear(player, radius, k -> {
            if (k.hasNetwork() && seen.add(k.network)) best[0] = Math.max(best[0], k.getOrCreateNetwork().calculateCapacity());
        });
        return best[0];
    }

    /** The fastest speed (RPM, either direction) of anything kinetic within radius blocks. */
    public static float speedNear(ServerPlayer player, int radius) {
        float[] best = {0};
        forKineticNear(player, radius, k -> best[0] = Math.max(best[0], Math.abs(k.getSpeed())));
        return best[0];
    }

    private static void forKineticNear(ServerPlayer player, int radius, Consumer<KineticBlockEntity> action) {
        ServerLevel level = player.serverLevel();
        BlockPos center = player.blockPosition();
        double r2 = (double) radius * radius;
        for (int cx = (center.getX() - radius) >> 4; cx <= (center.getX() + radius) >> 4; cx++) {
            for (int cz = (center.getZ() - radius) >> 4; cz <= (center.getZ() + radius) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof KineticBlockEntity k && be.getBlockPos().distSqr(center) <= r2) action.accept(k);
                }
            }
        }
    }
}
