package net.succ.succsquests.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.client.ClientHooks;
import net.succ.succsquests.logic.ImageStore;
import net.succ.succsquests.logic.QuestEditor;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.quest.QuestBook;
import net.succ.succsquests.SuccsQuests;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.io.IOException;
import java.util.function.UnaryOperator;

public final class Network {
    /** Whether a player's client has this mod (false for fake players, which have no real connection). */
    public static boolean canSend(net.minecraft.server.level.ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
        return !(player instanceof net.neoforged.neoforge.common.util.FakePlayer) && player.connection != null && player.connection.hasChannel(type);
    }

    private Network() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(Payloads.BookStart.TYPE, Payloads.BookStart.CODEC, (p, ctx) -> ClientQuests.startBook(p.title(), p.chapterIds(), p.settings(), p.groups(), p.tableCount()));
        registrar.playToClient(Payloads.BookTables.TYPE, Payloads.BookTables.CODEC, (p, ctx) -> ClientQuests.addTables(p.tables()));
        registrar.playToClient(Payloads.BookChapter.TYPE, Payloads.BookChapter.CODEC, (p, ctx) -> ClientQuests.addChapter(p.chapter()));
        registrar.playToClient(Payloads.Progress.TYPE, Payloads.Progress.CODEC, (p, ctx) -> ClientQuests.setProgress(p));
        registrar.playToClient(Payloads.QuestCompleted.TYPE, Payloads.QuestCompleted.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) ClientQuests.onQuestCompleted(p.questId());
        });
        registrar.playToServer(Payloads.Claim.TYPE, Payloads.Claim.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) QuestManager.claim(player, p.questId(), p.choices());
        });
        registrar.playToServer(Payloads.UploadChunk.TYPE, Payloads.UploadChunk.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) ImageStore.upload(player, p.name(), p.index(), p.total(), p.data());
        });
        registrar.playToServer(Payloads.RequestImage.TYPE, Payloads.RequestImage.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) ImageStore.send(player, p.name());
        });
        registrar.playToClient(Payloads.UploadResult.TYPE, Payloads.UploadResult.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) ClientHooks.uploadResult(p.name(), p.ok(), p.message());
        });
        registrar.playToClient(Payloads.ImageChunk.TYPE, Payloads.ImageChunk.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) ClientHooks.imageChunk(p.name(), p.index(), p.total(), p.data());
        });
        registrar.playToClient(Payloads.ImageList.TYPE, Payloads.ImageList.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) ClientHooks.imageList(p.names());
        });
        registrar.playToServer(Payloads.ClaimAll.TYPE, Payloads.ClaimAll.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) QuestManager.claimAll(player);
        });
        registrar.playToClient(Payloads.ShowToast.TYPE, Payloads.ShowToast.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) ClientQuests.onToast(p.title(), p.description(), p.icon());
        });
        registrar.playToServer(Payloads.TaskAction.TYPE, Payloads.TaskAction.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) QuestManager.taskAction(player, p.taskId());
        });

        registrar.playToClient(Payloads.OpenBlockConfig.TYPE, Payloads.OpenBlockConfig.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) ClientHooks.openBlockConfig(p.pos());
        });
        registrar.playToServer(Payloads.ConfigureBlock.TYPE, Payloads.ConfigureBlock.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) net.succ.succsquests.block.QuestBlocks.configure(player, p.pos(), p.target(), p.radius());
        });
        registrar.playToClient(Payloads.PlayerStages.TYPE, Payloads.PlayerStages.CODEC, (p, ctx) -> ClientQuests.setStages(p.stages()));

        // Editor: ops only. Each edit makes a new book, which is saved and sent to everyone.
        registrar.playToServer(Payloads.EditQuest.TYPE, Payloads.EditQuest.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.upsertQuest(book, p.chapterId(), p.quest())));
        registrar.playToServer(Payloads.DeleteQuest.TYPE, Payloads.DeleteQuest.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.deleteQuest(book, p.questId())));
        registrar.playToServer(Payloads.EditChapter.TYPE, Payloads.EditChapter.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.upsertChapter(book, p.chapterId(), p.title(), p.icon(), p.index(), p.group(),
                        net.succ.succsquests.quest.QuestOptions.Progression.byKey(p.progression()))));
        registrar.playToServer(Payloads.EditSettings.TYPE, Payloads.EditSettings.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.setTitle(book, p.title()).withSettings(p.settings())));
        registrar.playToServer(Payloads.GetEmergencyItems.TYPE, Payloads.GetEmergencyItems.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) QuestManager.giveEmergencyItems(player);
        });
        registrar.playToClient(Payloads.EmergencyCooldown.TYPE, Payloads.EmergencyCooldown.CODEC, (p, ctx) -> ClientQuests.onEmergencyCooldown(p.seconds()));
        registrar.playToServer(Payloads.SetPinned.TYPE, Payloads.SetPinned.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) QuestManager.setPinned(player, p.questId(), p.pinned());
        });
        registrar.playToServer(Payloads.SetAutoPin.TYPE, Payloads.SetAutoPin.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) QuestManager.setAutoPin(player, p.on());
        });
        registrar.playToClient(Payloads.Pinned.TYPE, Payloads.Pinned.CODEC, (p, ctx) -> ClientQuests.onPinned(p.quests(), p.autoPin()));
        registrar.playToServer(Payloads.EditChapterExtras.TYPE, Payloads.EditChapterExtras.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.setChapterExtras(book, p.chapterId(), p.images(), p.links())));
        registrar.playToServer(Payloads.EditTable.TYPE, Payloads.EditTable.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.upsertTable(book, p.table())));
        registrar.playToServer(Payloads.DeleteTable.TYPE, Payloads.DeleteTable.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.deleteTable(book, p.tableId())));
        registrar.playToServer(Payloads.DeleteChapter.TYPE, Payloads.DeleteChapter.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.deleteChapter(book, p.chapterId())));
        registrar.playToServer(Payloads.EditBookTitle.TYPE, Payloads.EditBookTitle.CODEC,
                (p, ctx) -> edit(ctx, book -> QuestEditor.setTitle(book, p.title())));
    }

    private static void edit(IPayloadContext ctx, UnaryOperator<QuestBook> change) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        if (!player.hasPermissions(2)) {
            player.sendSystemMessage(Component.literal("Only ops can edit quests.").withStyle(ChatFormatting.RED));
            return;
        }
        try {
            QuestManager.setBook(player.server, change.apply(QuestManager.book()));
        } catch (IllegalArgumentException e) {
            player.sendSystemMessage(Component.literal(e.getMessage()).withStyle(ChatFormatting.RED));
        } catch (IOException e) {
            SuccsQuests.LOGGER.error("Couldn't save the quest book", e);
            player.sendSystemMessage(Component.literal("Couldn't save the quest files: " + e.getMessage()).withStyle(ChatFormatting.RED));
        }
    }
}
