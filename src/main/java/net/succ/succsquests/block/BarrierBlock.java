package net.succ.succsquests.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.data.ProgressData;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.logic.Stages;
import net.succ.succsquests.quest.QuestText;
import org.jetbrains.annotations.Nullable;

/**
 * A see-through wall that players can walk through once their team has completed a quest (quest
 * barrier) or once they have a game stage (stage barrier). Solid for everything else. Ops in
 * creative right-click it to set the quest or stage.
 */
public class BarrierBlock extends BaseEntityBlock {
    public static final MapCodec<BarrierBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            propertiesCodec(),
            Codec.BOOL.fieldOf("stage").forGetter(b -> b.stage)
    ).apply(i, BarrierBlock::new));

    /** true: opens with a stage; false: with a completed quest. */
    public final boolean stage;

    public BarrierBlock(Properties properties, boolean stage) {
        super(properties);
        this.stage = stage;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BarrierBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** Whether this player can walk through the barrier at pos (works on both sides). */
    public static boolean isOpenFor(BlockGetter level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof BarrierBlockEntity be) || be.target().isEmpty()) return false;
        if (!(level.getBlockState(pos).getBlock() instanceof BarrierBlock block)) return false;
        String target = be.target();
        if (player.level().isClientSide) {
            return block.stage ? ClientQuests.hasStage(target) : ClientQuests.progress().completed().contains(target);
        }
        if (!(player instanceof ServerPlayer sp)) return false;
        if (block.stage) return Stages.has(sp, target);
        return ProgressData.get(sp.server).team(QuestManager.teamOf(sp)).isComplete(target);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext ec && ec.getEntity() instanceof Player player && isOpenFor(level, pos, player)) {
            return Shapes.empty();
        }
        return Shapes.block();
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
        return adjacent.is(this) || super.skipRendering(state, adjacent, direction);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !(level.getBlockEntity(pos) instanceof BarrierBlockEntity be)) return InteractionResult.PASS;
        if (sp.hasPermissions(2) && sp.isCreative()) {
            QuestBlocks.openConfig(sp, pos);
            return InteractionResult.CONSUME;
        }
        sp.displayClientMessage(describe(be.target()), true);
        return InteractionResult.CONSUME;
    }

    /** What a player needs to pass, for the action bar. */
    private Component describe(String target) {
        if (target.isEmpty()) return Component.literal("This barrier isn't set up yet.").withStyle(ChatFormatting.GRAY);
        if (stage) return Component.literal("Needs the stage " + target + " to pass.").withStyle(ChatFormatting.GRAY);
        var quest = QuestManager.book().quest(target);
        Component name = quest.map(q -> QuestText.of(q.displayTitle())).orElse(Component.literal(target));
        return Component.literal("Complete ").withStyle(ChatFormatting.GRAY).append(name.copy().withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" to pass.").withStyle(ChatFormatting.GRAY));
    }
}
