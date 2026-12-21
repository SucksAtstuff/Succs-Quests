package net.succ.succsquests.compat.recipes;

import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * Opens an item's recipes or uses in EMI (preferred) or JEI, whichever is installed. Client only.
 * The EMI and JEI classes are only touched when that mod is loaded.
 */
public final class RecipeViewers {
    private RecipeViewers() {}

    public static boolean available() {
        return ModList.get().isLoaded("emi") || (ModList.get().isLoaded("jei") && JeiCompat.ready());
    }

    /** @return false if no recipe viewer is installed */
    public static boolean show(ItemStack stack, boolean uses) {
        if (stack.isEmpty()) return false;
        if (ModList.get().isLoaded("emi")) {
            EmiCompat.show(stack, uses);
            return true;
        }
        if (ModList.get().isLoaded("jei") && JeiCompat.ready()) {
            JeiCompat.show(stack, uses);
            return true;
        }
        return false;
    }
}
