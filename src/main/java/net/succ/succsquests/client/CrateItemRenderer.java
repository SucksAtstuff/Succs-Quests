package net.succ.succsquests.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.succ.succsquests.LootCrateItem;

import java.util.Arrays;

/** Loot crates look like a shulker box, in the dye colour closest to the crate's colour. */
public class CrateItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ShulkerBoxBlockEntity[] BOXES = Arrays.stream(DyeColor.values())
            .map(c -> new ShulkerBoxBlockEntity(c, BlockPos.ZERO, Blocks.SHULKER_BOX.defaultBlockState()))
            .toArray(ShulkerBoxBlockEntity[]::new);

    public CrateItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    static DyeColor nearest(int rgb) {
        DyeColor best = DyeColor.WHITE;
        long bestDist = Long.MAX_VALUE;
        for (DyeColor c : DyeColor.values()) {
            int d = c.getTextureDiffuseColor();
            long dr = ((rgb >> 16) & 255) - ((d >> 16) & 255), dg = ((rgb >> 8) & 255) - ((d >> 8) & 255), db = (rgb & 255) - (d & 255);
            long dist = 3 * dr * dr + 4 * dg * dg + 2 * db * db;
            if (dist < bestDist) {
                bestDist = dist;
                best = c;
            }
        }
        return best;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ShulkerBoxBlockEntity box = BOXES[nearest(LootCrateItem.color(stack)).getId()];
        // Block entity items get no enchantment glint by themselves: add the entity glint, like tridents do
        boolean glint = stack.hasFoil();
        MultiBufferSource withGlint = glint ? type -> net.minecraft.client.renderer.entity.ItemRenderer.getFoilBufferDirect(buffers, type, false, true) : buffers;
        Minecraft.getInstance().getBlockEntityRenderDispatcher().renderItem(box, pose, withGlint, light, overlay);
    }
}
