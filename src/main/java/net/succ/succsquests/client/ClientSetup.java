package net.succ.succsquests.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Client-only setup, only called on the client (see SuccsQuests). */
public final class ClientSetup {
    public static final KeyMapping OPEN_BOOK = new KeyMapping("key.succsquests.open",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.succsquests"); // the inventory button opens it too
    public static final KeyMapping TRACKER = new KeyMapping("key.succsquests.tracker",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.succsquests");

    private ClientSetup() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> {
            e.register(OPEN_BOOK);
            e.register(TRACKER);
        });
        modBus.addListener(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent.class, e -> e.registerItem(
                new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
                    private CrateItemRenderer renderer;

                    @Override
                    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        if (renderer == null) renderer = new CrateItemRenderer();
                        return renderer;
                    }
                }, net.succ.succsquests.ModItems.LOOT_CRATE.get()));
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent.class, e -> e.registerBelow(
                net.neoforged.neoforge.client.gui.VanillaGuiLayers.CHAT, net.succ.succsquests.SuccsQuests.id("pinned_quests"), PinnedTracker::render));
        modBus.addListener(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class,
                e -> e.registerBlockEntityRenderer(net.succ.succsquests.block.ModBlocks.TASK_SCREEN_BE.get(), TaskScreenRenderer::new));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> onTick());
        // Quest book button in the inventory's top-left corner
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post.class, e -> InventoryButton.add(e,
                new net.minecraft.world.item.ItemStack(net.succ.succsquests.ModItems.QUEST_BOOK.get()), Component.literal("Quests"), ClientHooks::openBook));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            ClientQuests.clear();
            ClientUploads.clear();
            ClientImages.clear();
        });
    }

    private static void onTick() {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN_BOOK.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            ClientHooks.openBook();
        }
        while (TRACKER.consumeClick()) {
            var values = net.succ.succsquests.ClientConfig.Visibility.values();
            var next = values[(net.succ.succsquests.ClientConfig.TRACKER_VISIBILITY.get().ordinal() + 1) % values.length];
            net.succ.succsquests.ClientConfig.TRACKER_VISIBILITY.set(next);
            net.succ.succsquests.ClientConfig.SPEC.save();
            if (mc.player != null) mc.player.displayClientMessage(Component.literal("Quest tracker: " + switch (next) {
                case QUESTS_AND_TASKS -> "quests and tasks";
                case QUESTS_ONLY -> "quests only";
                case HIDDEN -> "hidden";
            }).withStyle(ChatFormatting.GOLD), true);
        }
    }
}
