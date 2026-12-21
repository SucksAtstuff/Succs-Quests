package net.succ.succsquests;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SuccsQuests.MODID);

    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, SuccsQuests.MODID);

    /** Which loot crate an item is (its table's crate string id). */
    public static final java.util.function.Supplier<net.minecraft.core.component.DataComponentType<String>> CRATE_ID =
            COMPONENTS.registerComponentType("loot_crate", b -> b.persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    public static final DeferredItem<LootCrateItem> LOOT_CRATE = ITEMS.register("loot_crate", () -> new LootCrateItem(new Item.Properties()));

    public static final DeferredItem<QuestBookItem> QUEST_BOOK = ITEMS.register("quest_book",
            () -> new QuestBookItem(new Item.Properties().stacksTo(1)));

    private ModItems() {}

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(QUEST_BOOK.get());
        });
    }
}
