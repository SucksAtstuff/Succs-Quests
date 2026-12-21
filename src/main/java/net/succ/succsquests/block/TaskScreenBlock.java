package net.succ.succsquests.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.quest.Task;
import org.jetbrains.annotations.Nullable;

/**
 * Shows one task's progress on its front for the team that placed it. Right-click with what the
 * task needs to put it in (items, or a bucket/tank for fluid tasks); hoppers, pipes and energy
 * cables work too. Right-click with an empty hand to pick the task (the team that owns it, or ops).
 */
public class TaskScreenBlock extends BaseEntityBlock {
    public static final MapCodec<TaskScreenBlock> CODEC = simpleCodec(TaskScreenBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public TaskScreenBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TaskScreenBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlocks.TASK_SCREEN_BE.get(), TaskScreenBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof TaskScreenBlockEntity be) {
            be.setTeam(QuestManager.teamOf(player), QuestManager.teamName(player));
        }
    }

    /** Whether this player may change which task the screen shows. */
    public static boolean canConfigure(ServerPlayer player, TaskScreenBlockEntity be) {
        return player.hasPermissions(2) || be.team() == null || be.team().equals(QuestManager.teamOf(player));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof TaskScreenBlockEntity be)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Task task = level.isClientSide ? ClientQuests.book().task(be.target()).orElse(null) : be.task();
        boolean fluidContainer = task instanceof Task.FluidTask && stack.getCapability(Capabilities.FluidHandler.ITEM) != null;
        boolean item = task instanceof Task.ItemTask it && !it.onlyFromCrafting() && it.matches(stack);
        if (!fluidContainer && !item) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (fluidContainer) {
            FluidUtil.interactWithFluidHandler(player, hand, be.fluids());
            return ItemInteractionResult.CONSUME;
        }
        int taken = be.insertByHand(stack);
        if (taken > 0) {
            if (!player.getAbilities().instabuild) stack.shrink(taken);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1.2F);
        } else {
            player.displayClientMessage(Component.literal(be.status() == TaskScreenBlockEntity.Status.LOCKED
                    ? "This task's quest is still locked." : "This task doesn't need any more.").withStyle(ChatFormatting.GRAY), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !(level.getBlockEntity(pos) instanceof TaskScreenBlockEntity be)) return InteractionResult.PASS;
        if (canConfigure(sp, be)) {
            QuestBlocks.openConfig(sp, pos);
        } else {
            sp.displayClientMessage(Component.literal("This screen belongs to " + be.teamName() + ".").withStyle(ChatFormatting.GRAY), true);
        }
        return InteractionResult.CONSUME;
    }
}
