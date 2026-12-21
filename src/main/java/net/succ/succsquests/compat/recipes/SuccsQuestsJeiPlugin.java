package net.succ.succsquests.compat.recipes;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.succ.succsquests.SuccsQuests;

/** Found by JEI through its annotation; only gives us the runtime so the quest book can open recipes. */
@JeiPlugin
public class SuccsQuestsJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return SuccsQuests.id("jei");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        JeiCompat.setRuntime(jeiRuntime);
    }

    @Override
    public void onRuntimeUnavailable() {
        JeiCompat.setRuntime(null);
    }
}
