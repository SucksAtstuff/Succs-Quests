package net.succ.succsquests.compat.recipes;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.ItemStack;

/** Holds the JEI runtime handed to our plugin (SuccsQuestsJeiPlugin). */
public final class JeiCompat {
    private static IJeiRuntime runtime;

    private JeiCompat() {}

    static void setRuntime(IJeiRuntime r) {
        runtime = r;
    }

    static boolean ready() {
        return runtime != null;
    }

    static void show(ItemStack stack, boolean uses) {
        var focus = runtime.getJeiHelpers().getFocusFactory()
                .createFocus(uses ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack);
        runtime.getRecipesGui().show(focus);
    }
}
