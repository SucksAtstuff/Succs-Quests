package net.succ.succsquests;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.fml.util.thread.EffectiveSide;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.logic.QuestManager;
import net.succ.succsquests.quest.LootCrate;
import net.succ.succsquests.quest.QuestBook;
import net.succ.succsquests.quest.QuestText;
import net.succ.succsquests.quest.RewardTable;

import java.util.List;
import java.util.Optional;

/** A loot crate (FTB Quests' lootcrate): right-click to get its reward table's loot. Sneak to open the whole stack. */
public class LootCrateItem extends Item {
    public LootCrateItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String crateId) {
        ItemStack stack = new ItemStack(ModItems.LOOT_CRATE.get());
        stack.set(ModItems.CRATE_ID.get(), crateId);
        return stack;
    }

    public static String crateId(ItemStack stack) {
        String id = stack.get(ModItems.CRATE_ID.get());
        return id == null ? "" : id;
    }

    private static QuestBook book() {
        return EffectiveSide.get().isClient() ? ClientQuests.book() : QuestManager.book();
    }

    /** The table whose crate this is. */
    public static Optional<RewardTable> table(QuestBook book, ItemStack stack) {
        String id = crateId(stack);
        return book.tables().stream().filter(t -> t.crate().map(c -> c.stringId().equals(id)).orElse(false)).findFirst();
    }

    private static Optional<LootCrate> crate(ItemStack stack) {
        return table(book(), stack).flatMap(RewardTable::crate);
    }

    @Override
    public Component getName(ItemStack stack) {
        return crate(stack).filter(c -> !c.name().isBlank()).map(c -> (Component) QuestText.of(c.name()))
                .orElseGet(() -> table(book(), stack).map(t -> (Component) QuestText.of(t.displayTitle() + " Crate")).orElse(super.getName(stack)));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return crate(stack).map(LootCrate::glow).orElse(false);
    }

    /** The crate's colour, for tinting its band. */
    public static int color(ItemStack stack) {
        return crate(stack).map(LootCrate::color).orElse(0xFFFFFF);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (table(book(), stack).isEmpty()) {
            tooltip.add(Component.literal("No reward table for this crate (" + crateId(stack) + ")").withStyle(ChatFormatting.RED));
            return;
        }
        tooltip.add(Component.literal("Right-click to open, sneak to open them all").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) QuestManager.openCrate(sp, stack, player.isShiftKeyDown());
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
