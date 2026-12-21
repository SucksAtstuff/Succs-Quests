package net.succ.succsquests.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.succ.succsquests.block.TaskScreenBlock;
import net.succ.succsquests.block.TaskScreenBlockEntity;
import net.succ.succsquests.block.TaskScreenBlockEntity.Status;
import net.succ.succsquests.quest.Task;
import org.joml.Matrix4f;

import java.util.List;

/** Draws a task screen's task on its front: icon, name, a progress bar and the numbers. */
public class TaskScreenRenderer implements BlockEntityRenderer<TaskScreenBlockEntity> {
    /** Text units per block. */
    private static final float UNITS = 96;
    private static final int HALF = 40; // drawable area: -HALF..HALF

    private final Font font;
    private final ItemRenderer items;

    public TaskScreenRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
        this.items = context.getItemRenderer();
    }

    @Override
    public void render(TaskScreenBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = be.getBlockState().getValue(TaskScreenBlock.FACING);
        int bright = LightTexture.FULL_BRIGHT;
        Task task = be.target().isEmpty() ? null : ClientQuests.book().task(be.target()).orElse(null);

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0, 0, 0.5 + 0.004);

        if (task == null || be.status() == Status.NO_TASK) {
            pose.scale(1 / UNITS, -1 / UNITS, 1 / UNITS);
            centered(pose, buffers, Component.literal("No task").withStyle(ChatFormatting.GRAY), -10, bright);
            centered(pose, buffers, Component.literal("Right-click to pick one").withStyle(ChatFormatting.DARK_GRAY), 4, bright, 0.7F);
            pose.popPose();
            return;
        }

        // Icon (items render with y up, so before flipping for text)
        pose.pushPose();
        pose.translate(0, 0.17, 0);
        pose.scale(0.3F, 0.3F, 0.002F);
        items.renderStatic(task.icon(), ItemDisplayContext.GUI, bright, overlay, pose, buffers, be.getLevel(), 0);
        pose.popPose();

        pose.scale(1 / UNITS, -1 / UNITS, 1 / UNITS);
        // Name: up to two lines, smaller if long
        List<FormattedCharSequence> lines = font.split(task.title(), (int) (HALF * 2 / 0.75F));
        float y = 2;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            centered(pose, buffers, lines.get(i), y, bright, 0.75F);
            y += 8;
        }

        float barY = 22;
        switch (be.status()) {
            case COMPLETE -> centered(pose, buffers, Component.literal("Complete!").withStyle(ChatFormatting.GREEN), barY, bright);
            case LOCKED -> centered(pose, buffers, Component.literal("Locked").withStyle(ChatFormatting.GRAY), barY, bright);
            default -> {
                long target = task.target();
                float part = target <= 0 ? 0 : Math.min(1F, be.progress() / (float) target);
                Matrix4f m = pose.last().pose();
                VertexConsumer vc = buffers.getBuffer(RenderType.textBackground());
                int w = HALF * 2 - 12, x0 = -w / 2;
                quad(vc, m, x0 - 1, barY - 1, x0 + w + 1, barY + 6, 0.2F, 0xFF101418, bright);
                quad(vc, m, x0, barY, x0 + w * part, barY + 5, 0.4F, 0xFFE8C468, bright);
                String count = task instanceof Task.EnergyTask
                        ? Task.formatEnergy(be.progress()).replace(" FE", "") + " / " + Task.formatEnergy(target)
                        : be.progress() + " / " + target;
                centered(pose, buffers, Component.literal(count).withStyle(ChatFormatting.WHITE), barY + 9, bright, 0.7F);
            }
        }
        pose.popPose();
    }

    private void centered(PoseStack pose, MultiBufferSource buffers, Component text, float y, int light) {
        centered(pose, buffers, text.getVisualOrderText(), y, light, 1F);
    }

    private void centered(PoseStack pose, MultiBufferSource buffers, Component text, float y, int light, float scale) {
        centered(pose, buffers, text.getVisualOrderText(), y, light, scale);
    }

    private void centered(PoseStack pose, MultiBufferSource buffers, FormattedCharSequence text, float y, int light, float scale) {
        pose.pushPose();
        pose.translate(0, y, 0.5F);
        pose.scale(scale, scale, 1);
        font.drawInBatch(text, -font.width(text) / 2F, 0, 0xFFFFFFFF, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** A flat rectangle (text units, y down) facing the viewer. */
    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float z, int argb, int light) {
        vc.addVertex(m, x0, y0, z).setColor(argb).setLight(light);
        vc.addVertex(m, x0, y1, z).setColor(argb).setLight(light);
        vc.addVertex(m, x1, y1, z).setColor(argb).setLight(light);
        vc.addVertex(m, x1, y0, z).setColor(argb).setLight(light);
    }

    @Override
    public boolean shouldRender(TaskScreenBlockEntity be, Vec3 camera) {
        return Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, 32);
    }
}
