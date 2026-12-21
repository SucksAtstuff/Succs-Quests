package net.succ.succsquests.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A quest or stage barrier's quest id / stage name. */
public class BarrierBlockEntity extends QuestBlockEntity {
    public BarrierBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.BARRIER_BE.get(), pos, state);
    }
}
