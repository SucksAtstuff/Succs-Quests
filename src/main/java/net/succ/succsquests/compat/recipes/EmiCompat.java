package net.succ.succsquests.compat.recipes;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.world.item.ItemStack;

final class EmiCompat {
    private EmiCompat() {}

    static void show(ItemStack stack, boolean uses) {
        if (uses) EmiApi.displayUses(EmiStack.of(stack));
        else EmiApi.displayRecipes(EmiStack.of(stack));
    }
}
