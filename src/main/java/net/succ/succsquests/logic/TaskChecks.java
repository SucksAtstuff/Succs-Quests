package net.succ.succsquests.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.succ.succsquests.quest.Task;
import org.jetbrains.annotations.Nullable;

/** World checks for tasks that look at the player's surroundings or stats. Server side. */
public final class TaskChecks {
    private TaskChecks() {}

    /** mB of a fluid in fluid containers (buckets, tanks...) in the inventory. */
    public static long fluidAmount(ServerPlayer player, ResourceLocation fluid) {
        long total = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            var handler = stack.getCapability(Capabilities.FluidHandler.ITEM);
            if (handler == null) continue;
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                var contents = handler.getFluidInTank(tank);
                if (!contents.isEmpty() && BuiltInRegistries.FLUID.getKey(contents.getFluid()).equals(fluid)) total += (long) contents.getAmount() * stack.getCount();
            }
        }
        return total;
    }

    public static long stat(ServerPlayer player, ResourceLocation stat) {
        if (!BuiltInRegistries.CUSTOM_STAT.containsKey(stat)) return 0;
        return player.getStats().getValue(Stats.CUSTOM.get(BuiltInRegistries.CUSTOM_STAT.get(stat)));
    }

    /** structure: an id, or #tag. */
    public static boolean inStructure(ServerPlayer player, String structure) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        if (structure.startsWith("#")) {
            ResourceLocation rl = ResourceLocation.tryParse(structure.substring(1));
            return rl != null && level.structureManager().getStructureWithPieceAt(pos, TagKey.create(Registries.STRUCTURE, rl)).isValid();
        }
        ResourceLocation rl = ResourceLocation.tryParse(structure);
        if (rl == null) return false;
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(rl);
        return s != null && level.structureManager().getStructureWithPieceAt(pos, s).isValid();
    }

    /** biome: an id, or #tag. */
    public static boolean inBiome(ServerPlayer player, String biome) {
        var holder = player.serverLevel().getBiome(player.blockPosition());
        if (biome.startsWith("#")) {
            ResourceLocation rl = ResourceLocation.tryParse(biome.substring(1));
            return rl != null && holder.is(TagKey.create(Registries.BIOME, rl));
        }
        ResourceLocation rl = ResourceLocation.tryParse(biome);
        return rl != null && holder.is(ResourceKey.create(Registries.BIOME, rl));
    }

    /** Whether the player is looking at what an observation task wants, right now. */
    public static boolean observes(ServerPlayer player, Task.ObservationTask task) {
        double range = player.blockInteractionRange() + 3;
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1F).scale(range));
        String kind = task.kind();
        if (kind.startsWith("entity")) {
            AABB box = player.getBoundingBox().expandTowards(player.getViewVector(1F).scale(range)).inflate(1);
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box, e -> !e.isSpectator() && e.isPickable(), range * range);
            return hit != null && entityMatches(hit.getEntity(), task);
        }
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        return blockMatches(player.level().getBlockState(hit.getBlockPos()), task);
    }

    private static boolean blockMatches(BlockState state, Task.ObservationTask task) {
        String target = task.observed();
        if (task.kind().equals("block_tag")) {
            ResourceLocation rl = ResourceLocation.tryParse(target.replace("#", ""));
            return rl != null && state.is(TagKey.create(Registries.BLOCK, rl));
        }
        // block, block_state ("minecraft:furnace[lit=true]": the block is enough here), block entity kinds
        String id = target.contains("[") ? target.substring(0, target.indexOf('[')) : target;
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(id);
    }

    private static boolean entityMatches(@Nullable Entity entity, Task.ObservationTask task) {
        if (entity == null) return false;
        String target = task.observed();
        if (task.kind().equals("entity_type_tag")) {
            ResourceLocation rl = ResourceLocation.tryParse(target.replace("#", ""));
            return rl != null && entity.getType().is(TagKey.create(Registries.ENTITY_TYPE, rl));
        }
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().equals(target);
    }
}
