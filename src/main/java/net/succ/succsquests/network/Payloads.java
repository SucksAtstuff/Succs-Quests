package net.succ.succsquests.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.succ.succsquests.SuccsQuests;
import net.succ.succsquests.quest.BookSettings;
import net.minecraft.world.item.ItemStack;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.ChapterImage;
import net.succ.succsquests.quest.QuestLink;
import net.succ.succsquests.quest.RewardTable;

import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** All packets. S2C ones are sent by QuestSync; C2S ones are handled by Network. */
public final class Payloads {
    private Payloads() {}

    /**
     * S2C: a new version of the book is coming: its title and chapter order. The chapters follow
     * one packet each ({@link BookChapter}), so big books don't hit the packet size limit.
     */
    public record BookStart(String title, List<String> chapterIds, BookSettings settings, List<net.succ.succsquests.quest.ChapterGroup> groups,
                            int tableCount) implements CustomPacketPayload {
        public static final Type<BookStart> TYPE = new Type<>(SuccsQuests.id("book_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BookStart> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, BookStart::title,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), BookStart::chapterIds,
                ByteBufCodecs.fromCodecWithRegistries(BookSettings.CODEC), BookStart::settings,
                ByteBufCodecs.fromCodec(net.succ.succsquests.quest.ChapterGroup.CODEC.listOf()), BookStart::groups,
                ByteBufCodecs.VAR_INT, BookStart::tableCount,
                BookStart::new);
        @Override public Type<BookStart> type() { return TYPE; }
    }

    /** S2C: some of the book's reward tables (sent in small groups after {@link BookStart}). */
    public record BookTables(List<net.succ.succsquests.quest.RewardTable> tables) implements CustomPacketPayload {
        public static final Type<BookTables> TYPE = new Type<>(SuccsQuests.id("book_tables"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BookTables> CODEC =
                ByteBufCodecs.fromCodecWithRegistries(net.succ.succsquests.quest.RewardTable.CODEC.listOf()).map(BookTables::new, BookTables::tables);
        @Override public Type<BookTables> type() { return TYPE; }
    }

    /** S2C: one chapter of the book announced by the last {@link BookStart}. */
    public record BookChapter(Chapter chapter) implements CustomPacketPayload {
        public static final Type<BookChapter> TYPE = new Type<>(SuccsQuests.id("book_chapter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BookChapter> CODEC =
                ByteBufCodecs.fromCodecWithRegistries(Chapter.CODEC).map(BookChapter::new, BookChapter::chapter);
        @Override public Type<BookChapter> type() { return TYPE; }
    }

    /** S2C: the player's team progress, and which quests this player has claimed. */
    public record Progress(String teamName, Map<String, Long> tasks, Set<String> completed, Set<String> claimed, boolean canEdit)
            implements CustomPacketPayload {
        public static final Type<Progress> TYPE = new Type<>(SuccsQuests.id("progress"));
        public static final StreamCodec<FriendlyByteBuf, Progress> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUtf(p.teamName);
            buf.writeMap(p.tasks, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeVarLong);
            buf.writeCollection(p.completed, FriendlyByteBuf::writeUtf);
            buf.writeCollection(p.claimed, FriendlyByteBuf::writeUtf);
            buf.writeBoolean(p.canEdit);
        }, buf -> new Progress(buf.readUtf(), buf.readMap(HashMap::new, FriendlyByteBuf::readUtf, FriendlyByteBuf::readVarLong),
                buf.readCollection(HashSet::new, FriendlyByteBuf::readUtf), buf.readCollection(HashSet::new, FriendlyByteBuf::readUtf),
                buf.readBoolean()));
        @Override public Type<Progress> type() { return TYPE; }
    }

    /** S2C: a quest was just completed by the player's team (for the toast). */
    public record QuestCompleted(String questId) implements CustomPacketPayload {
        public static final Type<QuestCompleted> TYPE = new Type<>(SuccsQuests.id("quest_completed"));
        public static final StreamCodec<FriendlyByteBuf, QuestCompleted> CODEC =
                ByteBufCodecs.STRING_UTF8.map(QuestCompleted::new, QuestCompleted::questId).cast();
        @Override public Type<QuestCompleted> type() { return TYPE; }
    }

    // ---------------------------------------------------------------- editor (C2S, ops only)

    /** Add or replace a quest in a chapter. */
    public record EditQuest(String chapterId, Quest quest) implements CustomPacketPayload {
        public static final Type<EditQuest> TYPE = new Type<>(SuccsQuests.id("edit_quest"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EditQuest> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, EditQuest::chapterId,
                ByteBufCodecs.fromCodecWithRegistries(Quest.CODEC), EditQuest::quest,
                EditQuest::new);
        @Override public Type<EditQuest> type() { return TYPE; }
    }

    public record DeleteQuest(String questId) implements CustomPacketPayload {
        public static final Type<DeleteQuest> TYPE = new Type<>(SuccsQuests.id("delete_quest"));
        public static final StreamCodec<FriendlyByteBuf, DeleteQuest> CODEC =
                ByteBufCodecs.STRING_UTF8.map(DeleteQuest::new, DeleteQuest::questId).cast();
        @Override public Type<DeleteQuest> type() { return TYPE; }
    }

    /** Create or update a chapter (title, icon, position in the list). An empty icon means "use the first quest's". */
    public record EditChapter(String chapterId, String title, ItemStack icon, int index, String group, String progression) implements CustomPacketPayload {
        public static final Type<EditChapter> TYPE = new Type<>(SuccsQuests.id("edit_chapter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EditChapter> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, EditChapter::chapterId,
                ByteBufCodecs.STRING_UTF8, EditChapter::title,
                ItemStack.OPTIONAL_STREAM_CODEC, EditChapter::icon,
                ByteBufCodecs.VAR_INT, EditChapter::index,
                ByteBufCodecs.STRING_UTF8, EditChapter::group,
                ByteBufCodecs.STRING_UTF8, EditChapter::progression,
                EditChapter::new);
        @Override public Type<EditChapter> type() { return TYPE; }
    }

    /** A chapter's pictures and quest links. */
    public record EditChapterExtras(String chapterId, List<ChapterImage> images, List<QuestLink> links) implements CustomPacketPayload {
        public static final Type<EditChapterExtras> TYPE = new Type<>(SuccsQuests.id("edit_chapter_extras"));
        public static final StreamCodec<FriendlyByteBuf, EditChapterExtras> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, EditChapterExtras::chapterId,
                ByteBufCodecs.fromCodec(ChapterImage.CODEC.listOf()), EditChapterExtras::images,
                ByteBufCodecs.fromCodec(QuestLink.CODEC.listOf()), EditChapterExtras::links,
                EditChapterExtras::new);
        @Override public Type<EditChapterExtras> type() { return TYPE; }
    }

    /** Add or replace a reward table. */
    public record EditTable(RewardTable table) implements CustomPacketPayload {
        public static final Type<EditTable> TYPE = new Type<>(SuccsQuests.id("edit_table"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EditTable> CODEC =
                ByteBufCodecs.fromCodecWithRegistries(RewardTable.CODEC).map(EditTable::new, EditTable::table);
        @Override public Type<EditTable> type() { return TYPE; }
    }

    public record DeleteTable(String tableId) implements CustomPacketPayload {
        public static final Type<DeleteTable> TYPE = new Type<>(SuccsQuests.id("delete_table"));
        public static final StreamCodec<FriendlyByteBuf, DeleteTable> CODEC =
                ByteBufCodecs.STRING_UTF8.map(DeleteTable::new, DeleteTable::tableId).cast();
        @Override public Type<DeleteTable> type() { return TYPE; }
    }

    public record DeleteChapter(String chapterId) implements CustomPacketPayload {
        public static final Type<DeleteChapter> TYPE = new Type<>(SuccsQuests.id("delete_chapter"));
        public static final StreamCodec<FriendlyByteBuf, DeleteChapter> CODEC =
                ByteBufCodecs.STRING_UTF8.map(DeleteChapter::new, DeleteChapter::chapterId).cast();
        @Override public Type<DeleteChapter> type() { return TYPE; }
    }

    public record EditBookTitle(String title) implements CustomPacketPayload {
        public static final Type<EditBookTitle> TYPE = new Type<>(SuccsQuests.id("edit_book_title"));
        public static final StreamCodec<FriendlyByteBuf, EditBookTitle> CODEC =
                ByteBufCodecs.STRING_UTF8.map(EditBookTitle::new, EditBookTitle::title).cast();
        @Override public Type<EditBookTitle> type() { return TYPE; }
    }

    // ---------------------------------------------------------------- uploaded pictures

    /** C2S: a piece of a .png being uploaded (ops only). */
    public record UploadChunk(String name, int index, int total, byte[] data) implements CustomPacketPayload {
        public static final Type<UploadChunk> TYPE = new Type<>(SuccsQuests.id("upload_chunk"));
        public static final StreamCodec<FriendlyByteBuf, UploadChunk> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, UploadChunk::name, ByteBufCodecs.VAR_INT, UploadChunk::index,
                ByteBufCodecs.VAR_INT, UploadChunk::total, ByteBufCodecs.BYTE_ARRAY, UploadChunk::data, UploadChunk::new);
        @Override public Type<UploadChunk> type() { return TYPE; }
    }

    /** S2C: how an upload went; name is the name it was stored under. */
    public record UploadResult(String name, boolean ok, String message) implements CustomPacketPayload {
        public static final Type<UploadResult> TYPE = new Type<>(SuccsQuests.id("upload_result"));
        public static final StreamCodec<FriendlyByteBuf, UploadResult> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, UploadResult::name, ByteBufCodecs.BOOL, UploadResult::ok,
                ByteBufCodecs.STRING_UTF8, UploadResult::message, UploadResult::new);
        @Override public Type<UploadResult> type() { return TYPE; }
    }

    /** C2S: send me this uploaded picture. */
    public record RequestImage(String name) implements CustomPacketPayload {
        public static final Type<RequestImage> TYPE = new Type<>(SuccsQuests.id("request_image"));
        public static final StreamCodec<FriendlyByteBuf, RequestImage> CODEC =
                ByteBufCodecs.STRING_UTF8.map(RequestImage::new, RequestImage::name).cast();
        @Override public Type<RequestImage> type() { return TYPE; }
    }

    /** S2C: a piece of an uploaded picture; total 0 means it doesn't exist. */
    public record ImageChunk(String name, int index, int total, byte[] data) implements CustomPacketPayload {
        public static final Type<ImageChunk> TYPE = new Type<>(SuccsQuests.id("image_chunk"));
        public static final StreamCodec<FriendlyByteBuf, ImageChunk> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, ImageChunk::name, ByteBufCodecs.VAR_INT, ImageChunk::index,
                ByteBufCodecs.VAR_INT, ImageChunk::total, ByteBufCodecs.byteArray(600_000), ImageChunk::data, ImageChunk::new);
        @Override public Type<ImageChunk> type() { return TYPE; }
    }

    /** S2C: the names of all uploaded pictures (for suggestions). */
    public record ImageList(List<String> names) implements CustomPacketPayload {
        public static final Type<ImageList> TYPE = new Type<>(SuccsQuests.id("image_list"));
        public static final StreamCodec<FriendlyByteBuf, ImageList> CODEC =
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).map(ImageList::new, ImageList::names).cast();
        @Override public Type<ImageList> type() { return TYPE; }
    }

    // ---------------------------------------------------------------- book settings, emergency items, pins

    /** C2S (ops): the book's title and settings. */
    public record EditSettings(String title, BookSettings settings) implements CustomPacketPayload {
        public static final Type<EditSettings> TYPE = new Type<>(SuccsQuests.id("edit_settings"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EditSettings> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, EditSettings::title, ByteBufCodecs.fromCodecWithRegistries(BookSettings.CODEC), EditSettings::settings,
                EditSettings::new);
        @Override public Type<EditSettings> type() { return TYPE; }
    }

    /** C2S: give me the emergency items. */
    public record GetEmergencyItems() implements CustomPacketPayload {
        public static final Type<GetEmergencyItems> TYPE = new Type<>(SuccsQuests.id("emergency_items"));
        public static final StreamCodec<FriendlyByteBuf, GetEmergencyItems> CODEC = StreamCodec.unit(new GetEmergencyItems());
        @Override public Type<GetEmergencyItems> type() { return TYPE; }
    }

    /** S2C: seconds until the emergency items can be taken again (0 = now). */
    public record EmergencyCooldown(int seconds) implements CustomPacketPayload {
        public static final Type<EmergencyCooldown> TYPE = new Type<>(SuccsQuests.id("emergency_cooldown"));
        public static final StreamCodec<FriendlyByteBuf, EmergencyCooldown> CODEC =
                ByteBufCodecs.VAR_INT.map(EmergencyCooldown::new, EmergencyCooldown::seconds).cast();
        @Override public Type<EmergencyCooldown> type() { return TYPE; }
    }

    /** C2S: pin or unpin a quest (shown on screen while playing). */
    public record SetPinned(String questId, boolean pinned) implements CustomPacketPayload {
        public static final Type<SetPinned> TYPE = new Type<>(SuccsQuests.id("set_pinned"));
        public static final StreamCodec<FriendlyByteBuf, SetPinned> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, SetPinned::questId, ByteBufCodecs.BOOL, SetPinned::pinned, SetPinned::new);
        @Override public Type<SetPinned> type() { return TYPE; }
    }

    /** C2S: auto-pin (show every quest that can be worked on) on or off. */
    public record SetAutoPin(boolean on) implements CustomPacketPayload {
        public static final Type<SetAutoPin> TYPE = new Type<>(SuccsQuests.id("set_auto_pin"));
        public static final StreamCodec<FriendlyByteBuf, SetAutoPin> CODEC = ByteBufCodecs.BOOL.map(SetAutoPin::new, SetAutoPin::on).cast();
        @Override public Type<SetAutoPin> type() { return TYPE; }
    }

    /** S2C: the player's pinned quests, in pin order, and auto-pin. */
    public record Pinned(List<String> quests, boolean autoPin) implements CustomPacketPayload {
        public static final Type<Pinned> TYPE = new Type<>(SuccsQuests.id("pinned"));
        public static final StreamCodec<FriendlyByteBuf, Pinned> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Pinned::quests, ByteBufCodecs.BOOL, Pinned::autoPin, Pinned::new);
        @Override public Type<Pinned> type() { return TYPE; }
    }

    /** C2S: claim a completed quest's rewards. choices: for "choice" rewards, reward id -> picked table entry. */
    public record Claim(String questId, Map<String, Integer> choices) implements CustomPacketPayload {
        public Claim(String questId) {
            this(questId, Map.of());
        }

        public static final Type<Claim> TYPE = new Type<>(SuccsQuests.id("claim"));
        public static final StreamCodec<FriendlyByteBuf, Claim> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUtf(p.questId);
            buf.writeMap(p.choices, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeVarInt);
        }, buf -> new Claim(buf.readUtf(), buf.readMap(HashMap::new, FriendlyByteBuf::readUtf, FriendlyByteBuf::readVarInt)));
        @Override public Type<Claim> type() { return TYPE; }
    }

    /** C2S: claim every quest with rewards waiting (except ones with a choice). */
    public record ClaimAll() implements CustomPacketPayload {
        public static final Type<ClaimAll> TYPE = new Type<>(SuccsQuests.id("claim_all"));
        public static final StreamCodec<FriendlyByteBuf, ClaimAll> CODEC = StreamCodec.unit(new ClaimAll());
        @Override public Type<ClaimAll> type() { return TYPE; }
    }

    /** S2C: a toast reward's popup. */
    public record ShowToast(String title, String description, ItemStack icon) implements CustomPacketPayload {
        public static final Type<ShowToast> TYPE = new Type<>(SuccsQuests.id("show_toast"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShowToast> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, ShowToast::title,
                ByteBufCodecs.STRING_UTF8, ShowToast::description,
                ItemStack.OPTIONAL_STREAM_CODEC, ShowToast::icon,
                ShowToast::new);
        @Override public Type<ShowToast> type() { return TYPE; }
    }

    /** C2S: tick a checkmark task, or hand in the items for a consume item task. */
    public record TaskAction(String taskId) implements CustomPacketPayload {
        public static final Type<TaskAction> TYPE = new Type<>(SuccsQuests.id("task_action"));
        public static final StreamCodec<FriendlyByteBuf, TaskAction> CODEC =
                ByteBufCodecs.STRING_UTF8.map(TaskAction::new, TaskAction::taskId).cast();
        @Override public Type<TaskAction> type() { return TYPE; }
    }
    /** S2C: open the settings screen of the quest block at pos (barrier, detector or task screen). */
    public record OpenBlockConfig(net.minecraft.core.BlockPos pos) implements CustomPacketPayload {
        public static final Type<OpenBlockConfig> TYPE = new Type<>(SuccsQuests.id("open_block_config"));
        public static final StreamCodec<FriendlyByteBuf, OpenBlockConfig> CODEC =
                net.minecraft.core.BlockPos.STREAM_CODEC.map(OpenBlockConfig::new, OpenBlockConfig::pos).cast();
        @Override public Type<OpenBlockConfig> type() { return TYPE; }
    }

    /** C2S: new settings for a quest block: its quest/task id or stage, and a detector's radius. */
    public record ConfigureBlock(net.minecraft.core.BlockPos pos, String target, int radius) implements CustomPacketPayload {
        public static final Type<ConfigureBlock> TYPE = new Type<>(SuccsQuests.id("configure_block"));
        public static final StreamCodec<FriendlyByteBuf, ConfigureBlock> CODEC = StreamCodec.composite(
                net.minecraft.core.BlockPos.STREAM_CODEC, ConfigureBlock::pos,
                ByteBufCodecs.STRING_UTF8, ConfigureBlock::target,
                ByteBufCodecs.VAR_INT, ConfigureBlock::radius,
                ConfigureBlock::new);
        @Override public Type<ConfigureBlock> type() { return TYPE; }
    }

    /** S2C: the player's game stages (for stage barriers, which the client also checks to move smoothly). */
    public record PlayerStages(List<String> stages) implements CustomPacketPayload {
        public static final Type<PlayerStages> TYPE = new Type<>(SuccsQuests.id("player_stages"));
        public static final StreamCodec<FriendlyByteBuf, PlayerStages> CODEC =
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).map(PlayerStages::new, PlayerStages::stages).cast();
        @Override public Type<PlayerStages> type() { return TYPE; }
    }
}
