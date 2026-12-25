package net.succ.succsquests.compat.recipes;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.widget.Bounds;
import net.succ.succsquests.client.InventoryButton;

/** Keeps EMI's side panels clear of the inventory corner buttons (quests, and Succs Claims' team button). */
@EmiEntrypoint
public class SuccsQuestsEmiPlugin implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        registry.addGenericExclusionArea((screen, out) -> {
            int[] b = InventoryButton.cornerBounds(screen);
            if (b != null) out.accept(new Bounds(b[0], b[1], b[2], b[3]));
        });
    }
}
