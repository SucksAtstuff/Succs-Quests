package net.succ.succsquests.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.network.Network;
import net.succ.succsquests.network.Payloads;

/** Setting up quest blocks: the server opens the client's settings screen and checks what comes back. */
public final class QuestBlocks {
    private QuestBlocks() {}

    public static void openConfig(ServerPlayer player, BlockPos pos) {
        if (Network.canSend(player, Payloads.OpenBlockConfig.TYPE)) PacketDistributor.sendToPlayer(player, new Payloads.OpenBlockConfig(pos));
    }

    /** The client saved a block's settings. */
    public static void configure(ServerPlayer player, BlockPos pos, String target, int radius) {
        if (!player.level().isLoaded(pos) || player.distanceToSqr(Vec3.atCenterOf(pos)) > 12 * 12) return;
        var book = QuestManager.book();
        target = target.trim();
        switch (player.level().getBlockEntity(pos)) {
            case BarrierBlockEntity be -> {
                if (!player.hasPermissions(2)) return;
                boolean stage = player.level().getBlockState(pos).getBlock() instanceof BarrierBlock b && b.stage;
                if (!stage && !target.isEmpty() && book.quest(target).isEmpty()) {
                    error(player, "There's no quest with the id " + target);
                    return;
                }
                be.setTarget(target);
            }
            case DetectorBlockEntity be -> {
                if (!player.hasPermissions(2)) return;
                if (!target.isEmpty() && book.quest(target).isEmpty() && book.task(target).isEmpty()) {
                    error(player, "There's no quest or task with the id " + target);
                    return;
                }
                be.setTarget(target);
                be.setRadius(radius);
            }
            case TaskScreenBlockEntity be -> {
                if (!TaskScreenBlock.canConfigure(player, be)) return;
                if (!target.isEmpty() && book.task(target).isEmpty()) {
                    error(player, "There's no task with the id " + target);
                    return;
                }
                if (be.team() == null) be.setTeam(QuestManager.teamOf(player), QuestManager.teamName(player));
                be.setTarget(target);
            }
            case null, default -> {}
        }
    }

    private static void error(ServerPlayer player, String message) {
        player.sendSystemMessage(QuestManager.prefix().copy().append(Component.literal(message).withStyle(ChatFormatting.RED)));
    }
}
