package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;
import java.util.Optional;

/** What a player gets for claiming a completed quest. Every team member claims their own rewards. */
public sealed interface Reward {
    String id();

    String type();

    ItemStack icon();

    Component title();

    Map<String, MapCodec<? extends Reward>> TYPES = Map.of(
            "stage", StageReward.CODEC,
            "item", ItemReward.CODEC,
            "xp", XpReward.CODEC,
            "command", CommandReward.CODEC,
            "table", TableReward.CODEC,
            "toast", ToastReward.CODEC,
            "unknown", UnknownReward.CODEC);

    Codec<Reward> CODEC = Codec.STRING.dispatch("type", Reward::type, TYPES::get);

    private static <T> RecordCodecBuilder<T, String> idField(java.util.function.Function<T, String> getter) {
        return Codec.STRING.optionalFieldOf("id").xmap(o -> o.orElseGet(Ids::random), Optional::of).forGetter(getter);
    }

    /**
     * An item stack, with components (enchantments, names...) if you want: {@code "item": {"id": "minecraft:diamond", "count": 3}}.
     * For more than a stack can hold (99), add {@code "count": 500}; it's given out in full stacks.
     */
    record ItemReward(String id, ItemStack item, Optional<Integer> count) implements Reward {
        public static final MapCodec<ItemReward> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(ItemReward::id),
                ItemStack.CODEC.fieldOf("item").forGetter(ItemReward::item),
                Codec.INT.optionalFieldOf("count").forGetter(ItemReward::count)
        ).apply(i, ItemReward::new));

        public ItemReward(String id, ItemStack item) {
            this(id, item, Optional.empty());
        }

        /** An item reward of any amount: in the stack itself if it fits, otherwise in the count field. */
        public static ItemReward of(String id, ItemStack item, int amount) {
            if (amount <= 99) return new ItemReward(id, item.copyWithCount(Math.max(1, amount)));
            return new ItemReward(id, item.copyWithCount(1), Optional.of(amount));
        }

        public int amount() {
            return count.orElse(item.getCount());
        }

        @Override public String type() { return "item"; }
        @Override public ItemStack icon() { return item; }
        @Override public Component title() { return Component.literal(amount() + "x ").append(item.getHoverName()); }
    }

    /**
     * Rewards from a reward table (FTB's choice, random, loot and all_table rewards): the player
     * picks one (choice), one is picked by weight (random), the table's loot size is picked (loot),
     * or every entry is given (all).
     */
    record TableReward(String id, Kind kind, String table, Optional<String> name) implements Reward {
        public enum Kind {
            CHOICE, RANDOM, LOOT, ALL;

            /** FTB's reward type name. */
            public String ftbType() {
                return this == ALL ? "all_table" : name().toLowerCase(java.util.Locale.ROOT);
            }

            public static Kind byFtbType(String type) {
                return switch (type) {
                    case "choice" -> CHOICE;
                    case "loot" -> LOOT;
                    case "all_table" -> ALL;
                    default -> RANDOM;
                };
            }

            public static final Codec<Kind> CODEC = Codec.STRING.xmap(Kind::byFtbType, Kind::ftbType);
        }

        public static final MapCodec<TableReward> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(TableReward::id),
                Kind.CODEC.fieldOf("kind").forGetter(TableReward::kind),
                Codec.STRING.fieldOf("table").forGetter(TableReward::table),
                Codec.STRING.optionalFieldOf("name").forGetter(TableReward::name)
        ).apply(i, TableReward::new));

        @Override public String type() { return "table"; }
        @Override public ItemStack icon() { return new ItemStack(kind == Kind.CHOICE ? Items.CHEST : Items.BARREL); }

        @Override
        public Component title() {
            if (name.isPresent()) return QuestText.of(name.get());
            return Component.literal(switch (kind) {
                case CHOICE -> "Choose a reward";
                case RANDOM -> "A random reward";
                case LOOT -> "Loot";
                case ALL -> "A bundle of rewards";
            });
        }
    }

    /** Shows a popup to the player (FTB's toast reward). */
    record ToastReward(String id, String toastTitle, String description, Optional<ItemStack> iconItem) implements Reward {
        public static final MapCodec<ToastReward> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(ToastReward::id),
                Codec.STRING.optionalFieldOf("title", "").forGetter(ToastReward::toastTitle),
                Codec.STRING.optionalFieldOf("description", "").forGetter(ToastReward::description),
                ItemStack.CODEC.optionalFieldOf("icon").forGetter(ToastReward::iconItem)
        ).apply(i, ToastReward::new));

        @Override public String type() { return "toast"; }
        @Override public ItemStack icon() { return iconItem.orElse(new ItemStack(Items.BELL)); }
        @Override public Component title() { return toastTitle.isEmpty() ? Component.literal("A message") : QuestText.of(toastTitle); }
    }

    /** Gives (or with remove, takes away) a game stage (FTB's gamestage reward). */
    record StageReward(String id, String stage, boolean remove, Optional<String> name) implements Reward {
        public static final MapCodec<StageReward> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(StageReward::id),
                Codec.STRING.fieldOf("stage").forGetter(StageReward::stage),
                Codec.BOOL.optionalFieldOf("remove", false).forGetter(StageReward::remove),
                Codec.STRING.optionalFieldOf("name").forGetter(StageReward::name)
        ).apply(i, StageReward::new));

        @Override public String type() { return "stage"; }
        @Override public ItemStack icon() { return new ItemStack(Items.NAME_TAG); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal((remove ? "Lose stage: " : "Stage: ") + stage));
        }
    }

    /** A reward type from FTB Quests that Succs Quests doesn't have (loot, choice...). Kept in the files, gives nothing. */
    record UnknownReward(String id, String ftbType, Optional<String> name) implements Reward {
        public static final MapCodec<UnknownReward> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(UnknownReward::id),
                Codec.STRING.fieldOf("ftb_type").forGetter(UnknownReward::ftbType),
                Codec.STRING.optionalFieldOf("name").forGetter(UnknownReward::name)
        ).apply(i, UnknownReward::new));

        @Override public String type() { return "unknown"; }
        @Override public ItemStack icon() { return new ItemStack(Items.BARRIER); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal(ftbType + " reward (not supported)"));
        }
    }

    /** Experience: levels if levels is true, otherwise points. */
    record XpReward(String id, int amount, boolean levels) implements Reward {
        public static final MapCodec<XpReward> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(XpReward::id),
                Codec.INT.fieldOf("amount").forGetter(XpReward::amount),
                Codec.BOOL.optionalFieldOf("levels", false).forGetter(XpReward::levels)
        ).apply(i, XpReward::new));

        @Override public String type() { return "xp"; }
        @Override public ItemStack icon() { return new ItemStack(Items.EXPERIENCE_BOTTLE); }
        @Override public Component title() { return Component.literal(amount + (levels ? " levels" : " XP")); }
    }

    /** A command run by the server as the player, with op permissions. @p is the claiming player. */
    record CommandReward(String id, String command, Optional<String> name, Optional<ItemStack> iconItem) implements Reward {
        public static final MapCodec<CommandReward> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(CommandReward::id),
                Codec.STRING.fieldOf("command").forGetter(CommandReward::command),
                Codec.STRING.optionalFieldOf("name").forGetter(CommandReward::name),
                ItemStack.CODEC.optionalFieldOf("icon").forGetter(CommandReward::iconItem)
        ).apply(i, CommandReward::new));

        @Override public String type() { return "command"; }
        @Override public ItemStack icon() { return iconItem.orElse(new ItemStack(Items.COMMAND_BLOCK)); }
        @Override public Component title() { return name.map(QuestText::of).orElse(Component.literal("/" + command)); }
    }
}
