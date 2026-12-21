package net.succ.succsquests.client;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.succ.succsquests.quest.Quest;

/** Client-only reactions to server events. Only referenced from code that checks it's on the client. */
public final class ClientHooks {
    private ClientHooks() {}

    public static void uploadResult(String name, boolean ok, String message) {
        ClientUploads.onResult(name, ok, message);
    }

    public static void imageChunk(String name, int index, int total, byte[] data) {
        ClientUploads.onChunk(name, index, total, data);
    }

    public static void imageList(java.util.List<String> names) {
        ClientUploads.onList(names);
    }

    public static void openBlockConfig(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var screen = net.succ.succsquests.client.edit.BlockConfigScreen.of(mc.level, pos);
        if (screen != null) mc.setScreen(screen);
    }

    public static void openBook() {
        Minecraft mc = Minecraft.getInstance();
        var settings = ClientQuests.book().settings();
        if (ClientQuests.isSynced() && settings.disableGui() && !ClientQuests.canEdit()) {
            if (mc.player != null) mc.player.displayClientMessage(net.succ.succsquests.quest.QuestText.of(
                    settings.lockMessage().isBlank() ? "&cThe quest book is locked right now." : settings.lockMessage()), true);
        } else if (ClientQuests.isSynced()) mc.setScreen(new QuestBookScreen(null));
        else if (mc.player != null) mc.player.displayClientMessage(
                net.minecraft.network.chat.Component.literal("This server doesn't have Succs Quests."), true);
    }

    public static void showToast(String title, String description, net.minecraft.world.item.ItemStack icon) {
        Minecraft.getInstance().getToasts().addToast(new QuestToast(title, description, icon));
    }

    public static void showCompletedToast(Quest quest) {
        Minecraft mc = Minecraft.getInstance();
        mc.getToasts().addToast(new QuestToast(quest));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.4F, 0.6F));
    }
}
