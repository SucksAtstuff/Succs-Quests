package net.succ.succsquests;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.succ.succsclaims.api.TeamChangeEvent;
import net.succ.succsquests.command.QuestCommand;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.data.ProgressData;
import net.minecraft.world.item.ItemStack;

@EventBusSubscriber(modid = SuccsQuests.MODID)
public final class ServerEvents {
    private ServerEvents() {}

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent e) {
        QuestManager.load(e.getServer());
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent e) {
        QuestCommand.register(e.getDispatcher());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        QuestManager.sendBook(player);
        QuestManager.sendProgress(player);
        QuestManager.giveMissedAutomaticRewards(player);
        net.succ.succsquests.logic.ImageStore.sendList(java.util.List.of(player));
        QuestManager.sendPinned(player);
        QuestManager.sendEmergencyCooldown(player);
        if (Config.GIVE_BOOK_ON_FIRST_JOIN.get() && ProgressData.get(player.server).markGotBook(player.getUUID())) {
            ItemStack book = new ItemStack(ModItems.QUEST_BOOK.get());
            if (!player.getInventory().add(book)) player.drop(book, false);
        }
    }

    /** Item, location, advancement and XP tasks are checked once a second. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        if (player.tickCount % QuestManager.book().settings().detectionDelay() == 0) QuestManager.poll(player);
        if (player.tickCount % 4 == 0) QuestManager.observe(player, 4);
        if (player.tickCount % 10 == 0) QuestManager.syncStages(player);
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent e) {
        if (e.getEntity() instanceof ServerPlayer player) QuestManager.poll(player);
    }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            QuestManager.onKill(player, e.getEntity().getType());
        }
    }

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent e) {
        if (e.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) QuestManager.onCrafted(player, e.getCrafting());
    }

    /** Mobs killed by players may drop loot crates (book setting). */
    @SubscribeEvent
    public static void onMobDrops(net.neoforged.neoforge.event.entity.living.LivingDropsEvent e) {
        if (e.getEntity() instanceof ServerPlayer || !(e.getSource().getEntity() instanceof ServerPlayer killer) || killer instanceof FakePlayer) return;
        ItemStack crate = QuestManager.crateDrop(e.getEntity(), e.getEntity().getRandom());
        if (crate != null) {
            var entity = e.getEntity();
            e.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(entity.level(), entity.getX(), entity.getY(), entity.getZ(), crate));
        }
    }

    /** Unless the book says it drops (drop_book_on_death), quest books stay with the player when they die. */
    @SubscribeEvent
    public static void onDrops(net.neoforged.neoforge.event.entity.living.LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || QuestManager.book().settings().dropBookOnDeath()) return;
        int kept = 0;
        for (var it = e.getDrops().iterator(); it.hasNext(); ) {
            var drop = it.next();
            if (drop.getItem().is(ModItems.QUEST_BOOK.get())) {
                kept += drop.getItem().getCount();
                it.remove();
            }
        }
        if (kept > 0) KEPT_BOOKS.merge(player.getUUID(), kept, Integer::sum);
    }

    private static final java.util.Map<java.util.UUID, Integer> KEPT_BOOKS = new java.util.HashMap<>();

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.Clone e) {
        if (!e.isWasDeath()) return;
        Integer kept = KEPT_BOOKS.remove(e.getOriginal().getUUID());
        if (kept != null && e.getEntity().getInventory().countItem(ModItems.QUEST_BOOK.get()) == 0) {
            e.getEntity().getInventory().add(new ItemStack(ModItems.QUEST_BOOK.get(), kept));
        }
    }

    /** Joining or leaving a team switches which progress the player sees. */
    @SubscribeEvent
    public static void onTeamChange(TeamChangeEvent e) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(e.getPlayer());
        if (player != null) {
            QuestManager.markDirty(e.getNewTeam());
            QuestManager.sendProgress(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        QuestManager.forgetPlayer(e.getEntity().getUUID());
        net.succ.succsquests.logic.ImageStore.forget(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post e) {
        QuestManager.flush(e.getServer());
    }
}
