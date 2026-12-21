package net.succ.succsquests.client.edit;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.succ.succsquests.LootCrateItem;
import net.succ.succsquests.quest.LootCrate;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/** A reward table's loot crate: its item name, colour and glint, and how often mobs drop it. */
public class LootCrateEditScreen extends FormScreen {
    private final String tableId;
    private final String tableTitle;
    private final Optional<LootCrate> original;
    private final Consumer<Optional<LootCrate>> onDone;
    private ToggleField enabled, glow;
    private TextField stringId, name, color, passive, monster, boss;

    public LootCrateEditScreen(Screen parent, String tableId, String tableTitle, Optional<LootCrate> original, Consumer<Optional<LootCrate>> onDone) {
        super(parent, "Loot crate");
        this.tableId = tableId;
        this.tableTitle = tableTitle;
        this.original = original;
        this.onDone = onDone;
    }

    @Override
    protected void buildFields() {
        LootCrate c = original.orElse(null);
        enabled = toggle("Loot crate", c != null);
        enabled.hint("An item that gives this table's loot when opened");
        buttons("Crate item", List.of("Give me one"), List.of(() -> {
            String id = stringId.trimmed();
            if (!id.isEmpty()) minecraft.player.connection.sendCommand("give @s succsquests:loot_crate[succsquests:loot_crate=\"" + id + "\"]");
        })).hint("Save the table first so the crate has loot");
        name = text("Item name", c == null ? tableTitle + " Crate" : c.name());
        stringId = text("Crate id", c == null ? tableTitle.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "") : c.stringId());
        stringId.hint("Stored on the item; changing it breaks crates players already have");
        color = text("Colour", String.format("%06X", c == null ? 0x55AA55 : c.color()));
        color.hint("Hex colour of the strap, e.g. 00AA00");
        glow = toggle("Glint", c != null && c.glow());
        passive = text("Passive mobs", String.valueOf(c == null ? 0 : c.passive()));
        passive.hint("Drop weight when players kill animals (0 = never)");
        monster = text("Monsters", String.valueOf(c == null ? 0 : c.monster()));
        boss = text("Bosses", String.valueOf(c == null ? 0 : c.boss()));
        boss.hint("Mobs only drop crates if Settings > Mobs drop crates is on");
    }

    @Override
    protected ItemStack titleIcon() {
        return LootCrateItem.of(stringId == null ? "" : stringId.trimmed());
    }

    @Override
    protected boolean save() {
        if (!enabled.value) {
            onDone.accept(Optional.empty());
            return true;
        }
        String id = stringId.trimmed();
        if (id.isEmpty() || !id.matches("[a-z0-9_.\\-]+")) {
            error = "The crate id can only have a-z, 0-9, _ - and .";
            return false;
        }
        int rgb;
        try {
            rgb = Integer.parseInt(color.trimmed().replace("#", ""), 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            error = "Colour must be hex, like 00AA00";
            return false;
        }
        Long p = number(passive, 0L, 0), m = number(monster, 0L, 0), b = number(boss, 0L, 0);
        if (p == null || m == null || b == null) return false;
        onDone.accept(Optional.of(new LootCrate(id, name.trimmed(), rgb, glow.value, p.intValue(), m.intValue(), b.intValue())));
        return true;
    }
}
