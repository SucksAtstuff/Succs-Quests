package net.succ.succsquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.Optional;

/**
 * Something a quest asks for. Progress is a number from 0 to {@link #target()}, stored per team
 * under the task's id. In the files a task looks like {@code {"type": "item", "item": "minecraft:iron_ingot", "count": 16}}.
 */
public sealed interface Task {
    String id();

    String type();

    /** The progress needed to complete the task. */
    long target();

    ItemStack icon();

    Component title();

    Map<String, MapCodec<? extends Task>> TYPES = Map.ofEntries(
            Map.entry("item", ItemTask.CODEC),
            Map.entry("kill", KillTask.CODEC),
            Map.entry("location", LocationTask.CODEC),
            Map.entry("advancement", AdvancementTask.CODEC),
            Map.entry("checkmark", CheckmarkTask.CODEC),
            Map.entry("xp", XpTask.CODEC),
            Map.entry("create_stress", StressTask.CODEC),
            Map.entry("create_speed", SpeedTask.CODEC),
            Map.entry("fluid", FluidTask.CODEC),
            Map.entry("stat", StatTask.CODEC),
            Map.entry("structure", StructureTask.CODEC),
            Map.entry("biome", BiomeTask.CODEC),
            Map.entry("observation", ObservationTask.CODEC),
            Map.entry("stage", StageTask.CODEC),
            Map.entry("energy", EnergyTask.CODEC),
            Map.entry("unknown", UnknownTask.CODEC));

    Codec<Task> CODEC = Codec.STRING.dispatch("type", Task::type, TYPES::get);

    private static <T> RecordCodecBuilder<T, String> idField(java.util.function.Function<T, String> getter) {
        return Codec.STRING.optionalFieldOf("id").xmap(o -> o.orElseGet(Ids::random), Optional::of).forGetter(getter);
    }

    /** "the_nether" -> "the Nether", "overworld" -> "the Overworld", "aether:the_aether" -> "the Aether". */
    static String dimensionName(ResourceKey<Level> dimension) {
        String path = dimension.location().getPath();
        if (path.startsWith("the_")) path = path.substring(4);
        return "the " + readable(path);
    }

    /** "iron_golem" -> "Iron Golem" */
    static String readable(String id) {
        StringBuilder out = new StringBuilder();
        for (String word : id.split("[_\\-]")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    // ---------------------------------------------------------------- task types

    /**
     * Have items in your inventory. Either an item id or a tag. With consume, the items are taken
     * when the player presses Submit; otherwise having them once is enough.
     */
    /**
     * components: if set, the item must match its components (FTB's match_components):
     * strict = exactly the same components, fuzzy = at least these (others are fine).
     */
    record ItemTask(String id, Optional<ResourceLocation> item, Optional<TagKey<Item>> tag, long count, boolean consume,
                    Optional<String> name, Optional<ItemStack> components, boolean fuzzy, boolean onlyFromCrafting) implements Task {
        public static final MapCodec<ItemTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(ItemTask::id),
                ResourceLocation.CODEC.optionalFieldOf("item").forGetter(ItemTask::item),
                TagKey.codec(Registries.ITEM).optionalFieldOf("tag").forGetter(ItemTask::tag),
                Codec.LONG.optionalFieldOf("count", 1L).forGetter(ItemTask::count),
                Codec.BOOL.optionalFieldOf("consume", false).forGetter(ItemTask::consume),
                Codec.STRING.optionalFieldOf("name").forGetter(ItemTask::name),
                ItemStack.CODEC.optionalFieldOf("match_components").forGetter(ItemTask::components),
                Codec.BOOL.optionalFieldOf("fuzzy", false).forGetter(ItemTask::fuzzy),
                Codec.BOOL.optionalFieldOf("only_from_crafting", false).forGetter(ItemTask::onlyFromCrafting)
        ).apply(i, ItemTask::new));

        public ItemTask(String id, Optional<ResourceLocation> item, Optional<TagKey<Item>> tag, long count, boolean consume, Optional<String> name) {
            this(id, item, tag, count, consume, name, Optional.empty(), false, false);
        }

        public ItemTask(String id, Optional<ResourceLocation> item, Optional<TagKey<Item>> tag, long count, boolean consume, Optional<String> name,
                        Optional<ItemStack> components) {
            this(id, item, tag, count, consume, name, components, false, false);
        }

        public ItemTask(String id, Optional<ResourceLocation> item, Optional<TagKey<Item>> tag, long count, boolean consume, Optional<String> name,
                        Optional<ItemStack> components, boolean fuzzy) {
            this(id, item, tag, count, consume, name, components, fuzzy, false);
        }

        public boolean matches(ItemStack stack) {
            if (stack.isEmpty()) return false;
            // FTB's match_components: same item with the same components (enchantments, names...)
            if (components.isPresent()) {
                if (!fuzzy) return ItemStack.isSameItemSameComponents(stack, components.get());
                if (!stack.is(components.get().getItem())) return false;
                // Fuzzy: every component the template sets must be the same on the stack
                for (var entry : components.get().getComponentsPatch().entrySet()) {
                    var want = entry.getValue();
                    var have = stack.get(entry.getKey());
                    if (want.isPresent() ? !want.get().equals(have) : have != null) return false;
                }
                return true;
            }
            if (item.isPresent()) return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(item.get());
            return tag.isPresent() && stack.is(tag.get());
        }

        @Override public String type() { return "item"; }
        @Override public long target() { return Math.max(1, count); }

        @Override
        public ItemStack icon() {
            if (components.isPresent()) return components.get().copyWithCount(1);
            if (item.isPresent()) return new ItemStack(BuiltInRegistries.ITEM.get(item.get()));
            if (tag.isPresent()) {
                return BuiltInRegistries.ITEM.getTag(tag.get()).flatMap(t -> t.stream().findFirst())
                        .map(h -> new ItemStack(h.value())).orElse(new ItemStack(Items.BARRIER));
            }
            return new ItemStack(Items.BARRIER);
        }

        @Override
        public Component title() {
            if (name.isPresent()) return QuestText.of(name.get());
            Component what = item.isPresent() ? icon().getHoverName() : Component.literal("#" + tag.map(t -> t.location().toString()).orElse("?"));
            return Component.literal((consume ? "Submit " : "Get ") + count + "x ").append(what);
        }
    }

    /** Kill entities of a type. */
    record KillTask(String id, ResourceLocation entity, long count, Optional<String> name) implements Task {
        public static final MapCodec<KillTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(KillTask::id),
                ResourceLocation.CODEC.fieldOf("entity").forGetter(KillTask::entity),
                Codec.LONG.optionalFieldOf("count", 1L).forGetter(KillTask::count),
                Codec.STRING.optionalFieldOf("name").forGetter(KillTask::name)
        ).apply(i, KillTask::new));

        public boolean matches(EntityType<?> type) {
            return BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(entity);
        }

        @Override public String type() { return "kill"; }
        @Override public long target() { return Math.max(1, count); }

        @Override
        public ItemStack icon() {
            var egg = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(entity.getNamespace(), entity.getPath() + "_spawn_egg"));
            return egg.map(ItemStack::new).orElse(new ItemStack(Items.IRON_SWORD));
        }

        @Override
        public Component title() {
            if (name.isPresent()) return QuestText.of(name.get());
            Component what = BuiltInRegistries.ENTITY_TYPE.getOptional(entity).map(EntityType::getDescription)
                    .orElse(Component.literal(entity.toString()));
            return Component.literal("Kill " + count + "x ").append(what);
        }
    }

    /** Be in a dimension, optionally within a radius of a position. */
    record LocationTask(String id, ResourceKey<Level> dimension, Optional<Integer> x, Optional<Integer> y, Optional<Integer> z,
                        int radius, Optional<String> name) implements Task {
        public static final MapCodec<LocationTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(LocationTask::id),
                ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(LocationTask::dimension),
                Codec.INT.optionalFieldOf("x").forGetter(LocationTask::x),
                Codec.INT.optionalFieldOf("y").forGetter(LocationTask::y),
                Codec.INT.optionalFieldOf("z").forGetter(LocationTask::z),
                Codec.INT.optionalFieldOf("radius", 16).forGetter(LocationTask::radius),
                Codec.STRING.optionalFieldOf("name").forGetter(LocationTask::name)
        ).apply(i, LocationTask::new));

        public boolean matches(ResourceKey<Level> dim, double px, double py, double pz) {
            if (!dim.equals(dimension)) return false;
            if (x.isEmpty() || z.isEmpty()) return true;
            double dx = px - x.get(), dz = pz - z.get(), dy = y.isPresent() ? py - y.get() : 0;
            return dx * dx + dy * dy + dz * dz <= (double) radius * radius;
        }

        @Override public String type() { return "location"; }
        @Override public long target() { return 1; }

        @Override
        public ItemStack icon() {
            if (dimension.equals(Level.NETHER)) return new ItemStack(Items.NETHERRACK);
            if (dimension.equals(Level.END)) return new ItemStack(Items.END_STONE);
            return new ItemStack(Items.COMPASS);
        }

        @Override
        public Component title() {
            if (name.isPresent()) return QuestText.of(name.get());
            String where = dimensionName(dimension);
            if (x.isPresent() && z.isPresent()) {
                return Component.literal("Go to " + x.get() + (y.map(v -> ", " + v).orElse("")) + ", " + z.get() + " in " + where);
            }
            return Component.literal("Visit " + where);
        }
    }

    /** Earn an advancement. */
    /** criterion: if set, only that criterion of the advancement is needed. */
    record AdvancementTask(String id, ResourceLocation advancement, Optional<String> name, String criterion) implements Task {
        public static final MapCodec<AdvancementTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(AdvancementTask::id),
                ResourceLocation.CODEC.fieldOf("advancement").forGetter(AdvancementTask::advancement),
                Codec.STRING.optionalFieldOf("name").forGetter(AdvancementTask::name),
                Codec.STRING.optionalFieldOf("criterion", "").forGetter(AdvancementTask::criterion)
        ).apply(i, AdvancementTask::new));

        public AdvancementTask(String id, ResourceLocation advancement, Optional<String> name) {
            this(id, advancement, name, "");
        }

        @Override public String type() { return "advancement"; }
        @Override public long target() { return 1; }
        @Override public ItemStack icon() { return new ItemStack(Items.KNOWLEDGE_BOOK); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Earn " + readable(advancement.getPath().replaceAll(".*/", ""))));
        }
    }

    /** Just click the checkmark. Good for "read this" quests. */
    record CheckmarkTask(String id, Optional<String> name) implements Task {
        public static final MapCodec<CheckmarkTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(CheckmarkTask::id),
                Codec.STRING.optionalFieldOf("name").forGetter(CheckmarkTask::name)
        ).apply(i, CheckmarkTask::new));

        @Override public String type() { return "checkmark"; }
        @Override public long target() { return 1; }
        @Override public ItemStack icon() { return new ItemStack(Items.PAPER); }
        @Override public Component title() { return name.map(QuestText::of).orElse(Component.literal("Mark as done")); }
    }

    /** An item from another mod, for icons; a fallback if that mod isn't installed. */
    private static ItemStack modIcon(String id, net.minecraft.world.item.Item fallback) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).map(ItemStack::new).orElse(new ItemStack(fallback));
    }

    /** Create: a kinetic network within radius blocks of the player with at least su stress capacity. */
    record StressTask(String id, long su, int radius, Optional<String> name) implements Task {
        public static final MapCodec<StressTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(StressTask::id),
                Codec.LONG.fieldOf("su").forGetter(StressTask::su),
                Codec.INT.optionalFieldOf("radius", 16).forGetter(StressTask::radius),
                Codec.STRING.optionalFieldOf("name").forGetter(StressTask::name)
        ).apply(i, StressTask::new));

        @Override public String type() { return "create_stress"; }
        @Override public long target() { return Math.max(1, su); }
        @Override public ItemStack icon() { return modIcon("create:stressometer", Items.REDSTONE); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Power a Create network with " + su + " SU"));
        }
    }

    /** Create: something kinetic within radius blocks of the player turning at least rpm. */
    record SpeedTask(String id, int rpm, int radius, Optional<String> name) implements Task {
        public static final MapCodec<SpeedTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(SpeedTask::id),
                Codec.INT.fieldOf("rpm").forGetter(SpeedTask::rpm),
                Codec.INT.optionalFieldOf("radius", 16).forGetter(SpeedTask::radius),
                Codec.STRING.optionalFieldOf("name").forGetter(SpeedTask::name)
        ).apply(i, SpeedTask::new));

        @Override public String type() { return "create_speed"; }
        @Override public long target() { return Math.max(1, rpm); }
        @Override public ItemStack icon() { return modIcon("create:speedometer", Items.CLOCK); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Spin something at " + rpm + " RPM"));
        }
    }

    /** Have an amount of a fluid in containers (buckets, tanks...) in your inventory. amount is in mB. */
    record FluidTask(String id, ResourceLocation fluid, long amount, Optional<String> name) implements Task {
        public static final MapCodec<FluidTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(FluidTask::id),
                ResourceLocation.CODEC.fieldOf("fluid").forGetter(FluidTask::fluid),
                Codec.LONG.optionalFieldOf("amount", 1000L).forGetter(FluidTask::amount),
                Codec.STRING.optionalFieldOf("name").forGetter(FluidTask::name)
        ).apply(i, FluidTask::new));

        @Override public String type() { return "fluid"; }
        @Override public long target() { return Math.max(1, amount); }

        @Override
        public ItemStack icon() {
            var f = BuiltInRegistries.FLUID.getOptional(fluid);
            return f.map(x -> new ItemStack(x.getBucket())).filter(s -> !s.isEmpty()).orElse(new ItemStack(Items.BUCKET));
        }

        @Override
        public Component title() {
            if (name.isPresent()) return QuestText.of(name.get());
            String what = BuiltInRegistries.FLUID.getOptional(fluid).map(f -> f.getFluidType().getDescription().getString())
                    .orElse(readable(fluid.getPath()));
            return Component.literal("Have " + (amount >= 1000 && amount % 1000 == 0 ? amount / 1000 + " buckets of " : amount + " mB of ") + what);
        }
    }

    /** Reach a value in a statistic (minecraft:play_time, minecraft:jump...). */
    record StatTask(String id, ResourceLocation stat, long value, Optional<String> name) implements Task {
        public static final MapCodec<StatTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(StatTask::id),
                ResourceLocation.CODEC.fieldOf("stat").forGetter(StatTask::stat),
                Codec.LONG.optionalFieldOf("value", 1L).forGetter(StatTask::value),
                Codec.STRING.optionalFieldOf("name").forGetter(StatTask::name)
        ).apply(i, StatTask::new));

        @Override public String type() { return "stat"; }
        @Override public long target() { return Math.max(1, value); }
        @Override public ItemStack icon() { return new ItemStack(Items.PAPER); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal(readable(stat.getPath()) + ": " + value));
        }
    }

    /** Stand inside a structure. structure is an id, or #tag. */
    record StructureTask(String id, String structure, Optional<String> name) implements Task {
        public static final MapCodec<StructureTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(StructureTask::id),
                Codec.STRING.fieldOf("structure").forGetter(StructureTask::structure),
                Codec.STRING.optionalFieldOf("name").forGetter(StructureTask::name)
        ).apply(i, StructureTask::new));

        @Override public String type() { return "structure"; }
        @Override public long target() { return 1; }
        @Override public ItemStack icon() { return new ItemStack(Items.FILLED_MAP); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Find " + readable(structure.replaceAll(".*[:/]", ""))));
        }
    }

    /** Be in a biome. biome is an id, or #tag. */
    record BiomeTask(String id, String biome, Optional<String> name) implements Task {
        public static final MapCodec<BiomeTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(BiomeTask::id),
                Codec.STRING.fieldOf("biome").forGetter(BiomeTask::biome),
                Codec.STRING.optionalFieldOf("name").forGetter(BiomeTask::name)
        ).apply(i, BiomeTask::new));

        @Override public String type() { return "biome"; }
        @Override public long target() { return 1; }
        @Override public ItemStack icon() { return new ItemStack(Items.GRASS_BLOCK); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Visit a " + readable(biome.replaceAll(".*[:/]", "")) + " biome"));
        }
    }

    /**
     * Have a game stage (FTB's gamestage task): KubeJS stages if KubeJS is installed, else the
     * player's tags (/tag). teamStage: any team member having it counts.
     */
    record StageTask(String id, String stage, boolean teamStage, Optional<String> name) implements Task {
        public static final MapCodec<StageTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(StageTask::id),
                Codec.STRING.fieldOf("stage").forGetter(StageTask::stage),
                Codec.BOOL.optionalFieldOf("team_stage", false).forGetter(StageTask::teamStage),
                Codec.STRING.optionalFieldOf("name").forGetter(StageTask::name)
        ).apply(i, StageTask::new));

        @Override public String type() { return "stage"; }
        @Override public long target() { return 1; }
        @Override public ItemStack icon() { return new ItemStack(Items.NAME_TAG); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Reach stage: " + stage));
        }
    }

    /**
     * Put energy (FE) into a Task Screen showing this task (FTB's forge_energy task). maxInput, if
     * above 0, is the most it takes per tick.
     */
    record EnergyTask(String id, long energy, long maxInput, Optional<String> name) implements Task {
        public static final MapCodec<EnergyTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(EnergyTask::id),
                Codec.LONG.optionalFieldOf("energy", 1000L).forGetter(EnergyTask::energy),
                Codec.LONG.optionalFieldOf("max_input", 0L).forGetter(EnergyTask::maxInput),
                Codec.STRING.optionalFieldOf("name").forGetter(EnergyTask::name)
        ).apply(i, EnergyTask::new));

        @Override public String type() { return "energy"; }
        @Override public long target() { return Math.max(1, energy); }
        @Override public ItemStack icon() { return new ItemStack(Items.REDSTONE_BLOCK); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Put " + formatEnergy(energy) + " in a Task Screen"));
        }
    }

    /** 1500 -> "1.5k FE", 2000000 -> "2M FE" */
    static String formatEnergy(long fe) {
        if (fe >= 1_000_000_000L) return trim(fe / 1e9) + "G FE";
        if (fe >= 1_000_000L) return trim(fe / 1e6) + "M FE";
        if (fe >= 1_000L) return trim(fe / 1e3) + "k FE";
        return fe + " FE";
    }

    private static String trim(double v) {
        String s = String.format(java.util.Locale.ROOT, "%.2f", v);
        return s.replaceAll("\\.?0+$", "");
    }

    /**
     * Look at something for a while (FTB's observation task). kind: block, block_tag, entity_type
     * or entity_type_tag; observed is its id; ticks how long (20 = one second).
     */
    record ObservationTask(String id, String kind, String observed, long ticks, Optional<String> name) implements Task {
        public static final MapCodec<ObservationTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(ObservationTask::id),
                Codec.STRING.optionalFieldOf("kind", "block").forGetter(ObservationTask::kind),
                Codec.STRING.fieldOf("observed").forGetter(ObservationTask::observed),
                Codec.LONG.optionalFieldOf("ticks", 0L).forGetter(ObservationTask::ticks),
                Codec.STRING.optionalFieldOf("name").forGetter(ObservationTask::name)
        ).apply(i, ObservationTask::new));

        @Override public String type() { return "observation"; }
        @Override public long target() { return 1; }
        @Override public ItemStack icon() { return new ItemStack(Items.SPYGLASS); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal("Look at " + readable(observed.replaceAll(".*[:/]", ""))));
        }
    }

    /**
     * A task type from FTB Quests that Succs Quests can't check (fluid, structure, observation...).
     * Its original data is kept in the files; in game it's ticked by hand like a checkmark.
     */
    record UnknownTask(String id, String ftbType, Optional<String> name) implements Task {
        public static final MapCodec<UnknownTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(UnknownTask::id),
                Codec.STRING.fieldOf("ftb_type").forGetter(UnknownTask::ftbType),
                Codec.STRING.optionalFieldOf("name").forGetter(UnknownTask::name)
        ).apply(i, UnknownTask::new));

        @Override public String type() { return "unknown"; }
        @Override public long target() { return 1; }
        @Override public ItemStack icon() { return new ItemStack(Items.WRITABLE_BOOK); }

        @Override
        public Component title() {
            return name.map(QuestText::of).orElse(Component.literal(readable(ftbType.replaceAll(".*:", "")) + " (tick when done)"));
        }
    }

    /** Reach an experience level. */
    record XpTask(String id, int levels, Optional<String> name) implements Task {
        public static final MapCodec<XpTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                idField(XpTask::id),
                Codec.INT.fieldOf("levels").forGetter(XpTask::levels),
                Codec.STRING.optionalFieldOf("name").forGetter(XpTask::name)
        ).apply(i, XpTask::new));

        @Override public String type() { return "xp"; }
        @Override public long target() { return Math.max(1, levels); }
        @Override public ItemStack icon() { return new ItemStack(Items.EXPERIENCE_BOTTLE); }
        @Override public Component title() { return name.map(QuestText::of).orElse(Component.literal("Reach level " + levels)); }
    }
}
