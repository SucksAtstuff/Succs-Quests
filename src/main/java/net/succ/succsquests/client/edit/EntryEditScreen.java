package net.succ.succsquests.client.edit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.succ.succsquests.quest.Ids;
import net.succ.succsquests.client.ClientQuests;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.RewardTable;
import net.succ.succsquests.quest.Task;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Edits one task or reward. The result goes back to the quest editor; nothing is sent until the quest is saved. */
public class EntryEditScreen extends FormScreen {
    /** The task and reward types the editor offers, with the labels shown on the add buttons. */
    public static final List<String> TASK_TYPES = net.neoforged.fml.ModList.get().isLoaded("create")
            ? List.of("item", "kill", "location", "advancement", "checkmark", "xp", "fluid", "stat", "structure", "biome", "observation",
            "stage", "energy", "create_stress", "create_speed")
            : List.of("item", "kill", "location", "advancement", "checkmark", "xp", "fluid", "stat", "structure", "biome", "observation", "stage",
            "energy");
    public static final List<String> REWARD_TYPES = List.of("item", "xp", "command", "table", "toast", "stage");

    private final boolean isTask;
    private final String type;
    private final String id;
    @Nullable
    private final Object original;
    private final java.util.function.BiConsumer<Object, Flags> onSave;
    private final Flags flags;
    private ToggleField optionalTask, teamReward, excludeClaimAll;
    private ChoiceField claim;

    /** Per-task/reward options kept in the quest: optional task; how a reward is claimed; team reward; left out of claim all. */
    public record Flags(boolean optional, net.succ.succsquests.quest.QuestOptions.AutoClaim auto, boolean team, boolean excludeClaimAll) {}

    private static final List<net.succ.succsquests.quest.QuestOptions.AutoClaim> CLAIMS = List.of(
            net.succ.succsquests.quest.QuestOptions.AutoClaim.DEFAULT, net.succ.succsquests.quest.QuestOptions.AutoClaim.DISABLED,
            net.succ.succsquests.quest.QuestOptions.AutoClaim.ENABLED, net.succ.succsquests.quest.QuestOptions.AutoClaim.INVISIBLE);
    private static final List<String> CLAIM_LABELS = List.of("Book default", "By button", "Automatically", "Automatically, hidden");

    // Fields (which ones are used depends on the type)
    private TextField item, tag, count, entity, dimension, x, y, z, radius, advancement, levels, amount, command, name, kinetic;
    private TextField criterion, fluid, stat, place, observed, seconds, table, toastTitle, description;
    private ToggleField matchComponents, onlyCrafted, stageFlag;
    private TextField stage, energy, maxInput;
    private ChoiceField observeKind, tableKind;
    private static final List<String> OBSERVE_KINDS = List.of("block", "block_tag", "entity_type", "entity_type_tag");
    private static final List<String> OBSERVE_LABELS = List.of("Block", "Block tag", "Mob", "Mob tag");
    private static final List<String> TABLE_LABELS = List.of("Player chooses one", "One at random", "Loot (table's loot size)", "Everything");
    private ToggleField consume, asLevels;
    /** The exact held stack (with enchantments, names...) for item rewards and command icons. */
    private ItemStack heldStack = ItemStack.EMPTY;

    public EntryEditScreen(Screen parent, boolean isTask, String type, @Nullable Object original, Flags flags,
                           java.util.function.BiConsumer<Object, Flags> onSave) {
        super(parent, (original == null ? "New " : "Edit ") + label(type) + (isTask ? " task" : " reward"));
        this.isTask = isTask;
        this.type = type;
        this.original = original;
        this.onSave = onSave;
        this.flags = flags;
        this.id = original instanceof Task t ? t.id() : original instanceof Reward r ? r.id() : Ids.random();
    }

    public static String label(String type) {
        return switch (type) {
            case "item" -> "Item";
            case "kill" -> "Kill";
            case "location" -> "Location";
            case "advancement" -> "Advancement";
            case "checkmark" -> "Checkmark";
            case "xp" -> "XP";
            case "command" -> "Command";
            case "create_stress" -> "Stress (Create)";
            case "create_speed" -> "Speed (Create)";
            case "fluid" -> "Fluid";
            case "stat" -> "Statistic";
            case "structure" -> "Structure";
            case "biome" -> "Biome";
            case "observation" -> "Look at";
            case "table" -> "From a table";
            case "toast" -> "Popup message";
            case "stage" -> "Game stage";
            case "energy" -> "Energy (FE)";
            default -> type;
        };
    }

    // ---------------------------------------------------------------- suggestion sources

    private static Collection<String> items() {
        return BuiltInRegistries.ITEM.keySet().stream().map(ResourceLocation::toString).toList();
    }

    private static Collection<String> itemTags() {
        return BuiltInRegistries.ITEM.getTagNames().map(t -> t.location().toString()).toList();
    }

    private static Collection<String> fluids() {
        return BuiltInRegistries.FLUID.keySet().stream().map(ResourceLocation::toString).toList();
    }

    private static Collection<String> stats() {
        return BuiltInRegistries.CUSTOM_STAT.keySet().stream().map(ResourceLocation::toString).toList();
    }

    private static Collection<String> biomes() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return List.of();
        return connection.registryAccess().registry(Registries.BIOME).map(r -> r.keySet().stream().map(ResourceLocation::toString).toList())
                .orElse(List.of());
    }

    private static Collection<String> structures() {
        // Structures aren't sent to clients; offer the vanilla ones
        return List.of("minecraft:village_plains", "minecraft:village_desert", "minecraft:village_savanna", "minecraft:village_snowy",
                "minecraft:village_taiga", "#minecraft:village", "minecraft:desert_pyramid", "minecraft:jungle_pyramid", "minecraft:igloo",
                "minecraft:mansion", "minecraft:monument", "minecraft:pillager_outpost", "minecraft:stronghold", "minecraft:fortress",
                "minecraft:bastion_remnant", "minecraft:end_city", "minecraft:ancient_city", "minecraft:trail_ruins", "minecraft:trial_chambers",
                "minecraft:mineshaft", "minecraft:ruined_portal", "minecraft:shipwreck", "minecraft:swamp_hut", "minecraft:ocean_ruin_warm");
    }

    private static Collection<String> entities() {
        return BuiltInRegistries.ENTITY_TYPE.keySet().stream().map(ResourceLocation::toString).toList();
    }

    private static Collection<String> dimensions() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return List.of();
        return connection.levels().stream().map(k -> k.location().toString()).toList();
    }

    private static Collection<String> advancements() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return List.of();
        return connection.getAdvancements().getTree().nodes().stream().map(n -> n.holder().id().toString()).toList();
    }

    private static String str(Optional<?> o) {
        return o.map(Object::toString).orElse("");
    }

    private static Player player() {
        return Minecraft.getInstance().player;
    }

    // ---------------------------------------------------------------- fields

    @Override
    protected void buildFields() {
        if (isTask) {
            buildTaskFields();
            optionalTask = toggle("Optional", flags.optional());
            optionalTask.hint("Not needed to complete the quest");
        } else {
            buildRewardFields();
            int index = CLAIMS.indexOf(flags.auto() == net.succ.succsquests.quest.QuestOptions.AutoClaim.NO_TOAST
                    ? net.succ.succsquests.quest.QuestOptions.AutoClaim.ENABLED : flags.auto());
            claim = choice("Claim", CLAIM_LABELS, index);
            claim.hint("Automatic: given when the quest completes (commands run then)");
            teamReward = toggle("Once per team", flags.team());
            teamReward.hint("Only the first teammate to claim gets it");
            excludeClaimAll = toggle("Skip claim all", flags.excludeClaimAll());
            excludeClaimAll.hint("\"Claim all\" leaves this quest to be claimed by hand");
        }
    }

    private void buildTaskFields() {
        switch (type) {
            case "item" -> {
                Task.ItemTask t = original instanceof Task.ItemTask it ? it : null;
                item = text("Item", t == null ? "" : str(t.item()), EntryEditScreen::items);
                item.hint("e.g. minecraft:iron_ingot");
                buttons("", List.of("Use held item"), List.of(() -> {
                    ItemStack held = player().getMainHandItem();
                    if (!held.isEmpty()) {
                        item.value = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
                        tag.value = "";
                        heldStack = held.copyWithCount(1);
                    }
                }));
                if (t != null) heldStack = t.components().map(ItemStack::copy).orElse(ItemStack.EMPTY);
                tag = text("Or item tag", t == null ? "" : t.tag().map(k -> k.location().toString()).orElse(""), EntryEditScreen::itemTags);
                tag.hint("e.g. minecraft:logs (any of them counts)");
                count = text("Count", t == null ? "1" : String.valueOf(t.count()));
                consume = toggle("Hand in", t != null && t.consume());
                consume.hint("Taken with a Submit button");
                matchComponents = toggle("Exact item", t != null && t.components().isPresent());
                matchComponents.hint("Same enchantments/name as the held item (Use held item)");
                onlyCrafted = toggle("Only crafted", t != null && t.onlyFromCrafting());
                onlyCrafted.hint("Counts items as they're crafted, not what's in the inventory");
            }
            case "kill" -> {
                Task.KillTask t = original instanceof Task.KillTask k ? k : null;
                entity = text("Mob", t == null ? "minecraft:zombie" : t.entity().toString(), EntryEditScreen::entities);
                count = text("Count", t == null ? "1" : String.valueOf(t.count()));
            }
            case "location" -> {
                Task.LocationTask t = original instanceof Task.LocationTask l ? l : null;
                dimension = text("Dimension", t == null ? player().level().dimension().location().toString() : t.dimension().location().toString(),
                        EntryEditScreen::dimensions);
                x = text("X", t == null ? "" : str(t.x()));
                y = text("Y", t == null ? "" : str(t.y()));
                z = text("Z", t == null ? "" : str(t.z()));
                x.hint("Leave X and Z empty: anywhere in the dimension");
                y.hint("Optional");
                radius = text("Radius", t == null ? "16" : String.valueOf(t.radius()));
                buttons("", List.of("Use my position", "Whole dimension"), List.of(() -> {
                    Player p = player();
                    dimension.value = p.level().dimension().location().toString();
                    x.value = String.valueOf(p.getBlockX());
                    y.value = String.valueOf(p.getBlockY());
                    z.value = String.valueOf(p.getBlockZ());
                }, () -> {
                    x.value = "";
                    y.value = "";
                    z.value = "";
                }));
            }
            case "advancement" -> {
                Task.AdvancementTask t = original instanceof Task.AdvancementTask a ? a : null;
                advancement = text("Advancement", t == null ? "" : t.advancement().toString(), EntryEditScreen::advancements);
                advancement.hint("e.g. minecraft:story/mine_diamond");
                criterion = text("Criterion", t == null ? "" : t.criterion());
                criterion.hint("Optional: just one criterion of it");
            }
            case "xp" -> {
                Task.XpTask t = original instanceof Task.XpTask xp ? xp : null;
                levels = text("Levels", t == null ? "10" : String.valueOf(t.levels()));
            }
            case "fluid" -> {
                Task.FluidTask t = original instanceof Task.FluidTask f ? f : null;
                fluid = text("Fluid", t == null ? "minecraft:water" : t.fluid().toString(), EntryEditScreen::fluids);
                amount = text("Amount (mB)", t == null ? "1000" : String.valueOf(t.amount()));
                amount.hint("1000 = one bucket; in buckets or tanks in the inventory");
            }
            case "stat" -> {
                Task.StatTask t = original instanceof Task.StatTask st ? st : null;
                stat = text("Statistic", t == null ? "minecraft:jump" : t.stat().toString(), EntryEditScreen::stats);
                amount = text("Value", t == null ? "100" : String.valueOf(t.value()));
                amount.hint("Times, or ticks/cm for time and distance stats");
            }
            case "structure" -> {
                Task.StructureTask t = original instanceof Task.StructureTask st ? st : null;
                place = text("Structure", t == null ? "minecraft:village_plains" : t.structure(), EntryEditScreen::structures);
                place.hint("An id, or #tag like #minecraft:village");
            }
            case "biome" -> {
                Task.BiomeTask t = original instanceof Task.BiomeTask b ? b : null;
                place = text("Biome", t == null ? "minecraft:plains" : t.biome(), EntryEditScreen::biomes);
                place.hint("An id, or #tag like #minecraft:is_forest");
            }
            case "stage" -> {
                Task.StageTask t = original instanceof Task.StageTask st ? st : null;
                stage = text("Stage", t == null ? "" : t.stage());
                stage.hint("e.g. after_iron (KubeJS stage, or a /tag player tag)");
                stageFlag = toggle("Team stage", t != null && t.teamStage());
                stageFlag.hint("Anyone in the team having it counts");
            }
            case "energy" -> {
                Task.EnergyTask t = original instanceof Task.EnergyTask e ? e : null;
                energy = text("Energy (FE)", t == null ? "100000" : String.valueOf(t.energy()));
                energy.hint("Put into a Task Screen set to this task");
                maxInput = text("Max per tick", t == null ? "0" : String.valueOf(t.maxInput()));
                maxInput.hint("0 = no limit");
            }
            case "observation" -> {
                Task.ObservationTask t = original instanceof Task.ObservationTask o ? o : null;
                observeKind = choice("Look at a", OBSERVE_LABELS, t == null ? 0 : Math.max(0, OBSERVE_KINDS.indexOf(t.kind())));
                observed = text("What", t == null ? "" : t.observed(), () -> {
                    String k = OBSERVE_KINDS.get(observeKind.index);
                    return k.startsWith("entity") ? entities() : BuiltInRegistries.BLOCK.keySet().stream().map(ResourceLocation::toString).toList();
                });
                observed.hint("Block or mob id (or tag)");
                seconds = text("Seconds", t == null ? "1" : String.valueOf(t.ticks() / 20.0));
                seconds.hint("How long to keep looking at it");
            }
            case "create_stress" -> {
                Task.StressTask t = original instanceof Task.StressTask st ? st : null;
                kinetic = text("Stress (SU)", t == null ? "1024" : String.valueOf(t.su()));
                kinetic.hint("Capacity of one network");
                radius = text("Radius", t == null ? "16" : String.valueOf(t.radius()));
                radius.hint("Blocks around the player that count");
            }
            case "create_speed" -> {
                Task.SpeedTask t = original instanceof Task.SpeedTask sp ? sp : null;
                kinetic = text("Speed (RPM)", t == null ? "128" : String.valueOf(t.rpm()));
                radius = text("Radius", t == null ? "16" : String.valueOf(t.radius()));
                radius.hint("Blocks around the player that count");
            }
            default -> {}
        }
        Optional<String> oldName = switch (original) {
            case Task.ItemTask t -> t.name();
            case Task.KillTask t -> t.name();
            case Task.LocationTask t -> t.name();
            case Task.AdvancementTask t -> t.name();
            case Task.CheckmarkTask t -> t.name();
            case Task.XpTask t -> t.name();
            case Task.StressTask t -> t.name();
            case Task.SpeedTask t -> t.name();
            case Task.FluidTask t -> t.name();
            case Task.StatTask t -> t.name();
            case Task.StructureTask t -> t.name();
            case Task.BiomeTask t -> t.name();
            case Task.ObservationTask t -> t.name();
            case Task.StageTask t -> t.name();
            case Task.EnergyTask t -> t.name();
            case null, default -> Optional.empty();
        };
        name = text("Name", oldName.orElse(""));
        name.hint(type.equals("checkmark") ? "e.g. Read this" : "Optional: shown instead of the default");
    }

    private void buildRewardFields() {
        switch (type) {
            case "item" -> {
                Reward.ItemReward r = original instanceof Reward.ItemReward ir ? ir : null;
                if (r != null) heldStack = r.item().copyWithCount(1);
                item = text("Item", r == null ? "" : BuiltInRegistries.ITEM.getKey(r.item().getItem()).toString(), EntryEditScreen::items);
                buttons("", List.of("Use held item"), List.of(() -> {
                    ItemStack held = player().getMainHandItem();
                    if (held.isEmpty()) return;
                    heldStack = held.copy();
                    item.value = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
                    count.value = String.valueOf(held.getCount());
                })).hint("Keeps enchantments and names");
                count = text("Count", r == null ? "1" : String.valueOf(r.amount()));
            }
            case "xp" -> {
                Reward.XpReward r = original instanceof Reward.XpReward xr ? xr : null;
                amount = text("Amount", r == null ? "5" : String.valueOf(r.amount()));
                asLevels = toggle("Levels", r == null || r.levels());
                asLevels.hint("No: experience points");
            }
            case "table" -> {
                Reward.TableReward r = original instanceof Reward.TableReward tr ? tr : null;
                tableKind = choice("Gives", TABLE_LABELS, r == null ? 0 : r.kind().ordinal());
                String current = r == null ? "" : ClientQuests.book().table(r.table()).map(RewardTable::displayTitle).orElse(r.table());
                table = text("Table", current, () -> ClientQuests.book().tables().stream().map(RewardTable::displayTitle).toList());
                table.hint("A reward table's name (Tables button in edit mode)");
                name = text("Name", r == null ? "" : r.name().orElse(""));
                name.hint("Optional: shown instead of \"Choose a reward\"...");
            }
            case "stage" -> {
                Reward.StageReward r = original instanceof Reward.StageReward sr ? sr : null;
                stage = text("Stage", r == null ? "" : r.stage());
                stage.hint("e.g. after_iron (KubeJS stage, or a /tag player tag)");
                stageFlag = toggle("Remove it", r != null && r.remove());
                stageFlag.hint("Takes the stage away instead of giving it");
                name = text("Name", r == null ? "" : r.name().orElse(""));
                name.hint("Optional: shown instead of \"Stage: ...\"");
            }
            case "toast" -> {
                Reward.ToastReward r = original instanceof Reward.ToastReward tr ? tr : null;
                if (r != null) heldStack = r.iconItem().map(ItemStack::copy).orElse(ItemStack.EMPTY);
                toastTitle = text("Title", r == null ? "" : r.toastTitle());
                description = text("Text", r == null ? "" : r.description());
                buttons("Icon", List.of("Use held item", "Default"), List.of(() -> {
                    ItemStack held = player().getMainHandItem();
                    if (!held.isEmpty()) heldStack = held.copyWithCount(1);
                }, () -> heldStack = ItemStack.EMPTY));
            }
            case "command" -> {
                Reward.CommandReward r = original instanceof Reward.CommandReward cr ? cr : null;
                if (r != null) heldStack = r.iconItem().map(ItemStack::copy).orElse(ItemStack.EMPTY);
                command = text("Command", r == null ? "" : r.command());
                command.hint("Without /. @p is the player, e.g. effect give @p speed 60");
                name = text("Name", r == null ? "" : r.name().orElse(""));
                name.hint("Shown instead of the command");
                buttons("Icon", List.of("Use held item", "Default"), List.of(() -> {
                    ItemStack held = player().getMainHandItem();
                    if (!held.isEmpty()) heldStack = held.copyWithCount(1);
                }, () -> heldStack = ItemStack.EMPTY));
            }
            default -> {}
        }
    }

    @Override
    protected ItemStack titleIcon() {
        if (!heldStack.isEmpty()) return heldStack;
        if (item != null) {
            ResourceLocation rl = ResourceLocation.tryParse(item.trimmed());
            if (rl != null) {
                var it = BuiltInRegistries.ITEM.getOptional(rl);
                if (it.isPresent()) return new ItemStack(it.get());
            }
        }
        return ItemStack.EMPTY;
    }

    // ---------------------------------------------------------------- saving

    @Nullable
    private ResourceLocation id(TextField field, boolean required) {
        String s = field.trimmed();
        if (s.isEmpty()) {
            if (required) error = field.label + " is needed";
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(s.contains(":") ? s : "minecraft:" + s);
        if (rl == null) error = field.label + " isn't a valid id: " + s;
        return rl;
    }

    private Optional<String> nameValue() {
        return name == null || name.trimmed().isEmpty() ? Optional.empty() : Optional.of(name.trimmed());
    }

    @Override
    protected boolean save() {
        Object result = isTask ? buildTask() : buildReward();
        if (result == null) {
            if (error == null) error = "Something's missing";
            return false;
        }
        Flags newFlags = isTask ? new Flags(optionalTask.value, flags.auto(), false, false)
                : new Flags(false, CLAIMS.get(claim.index), teamReward.value, excludeClaimAll.value);
        onSave.accept(result, newFlags);
        return true;
    }

    @Nullable
    private Task buildTask() {
        switch (type) {
            case "item" -> {
                ResourceLocation itemId = item.trimmed().isEmpty() ? null : id(item, false);
                ResourceLocation tagId = tag.trimmed().isEmpty() ? null : id(tag, false);
                if (error != null) return null;
                if (itemId == null && tagId == null) {
                    error = "Set an item or a tag";
                    return null;
                }
                if (itemId != null && BuiltInRegistries.ITEM.getOptional(itemId).isEmpty()) {
                    error = "There's no item " + itemId;
                    return null;
                }
                Long c = number(count, 1L, 1);
                if (c == null) return null;
                Optional<ItemStack> exact = Optional.empty();
                if (matchComponents.value) {
                    if (heldStack.isEmpty() || itemId == null || !BuiltInRegistries.ITEM.getKey(heldStack.getItem()).equals(itemId)) {
                        error = "For an exact item, hold it and press Use held item";
                        return null;
                    }
                    exact = Optional.of(heldStack.copyWithCount(1));
                }
                return new Task.ItemTask(id, Optional.ofNullable(itemId),
                        itemId == null ? Optional.of(TagKey.create(Registries.ITEM, tagId)) : Optional.empty(), c, consume.value, nameValue(), exact,
                        exact.isPresent() && original instanceof Task.ItemTask old && old.fuzzy(), onlyCrafted.value);
            }
            case "kill" -> {
                ResourceLocation e = id(entity, true);
                if (e == null) return null;
                if (BuiltInRegistries.ENTITY_TYPE.getOptional(e).isEmpty()) {
                    error = "There's no mob " + e;
                    return null;
                }
                Long c = number(count, 1L, 1);
                return c == null ? null : new Task.KillTask(id, e, c, nameValue());
            }
            case "location" -> {
                ResourceLocation dim = id(dimension, true);
                if (dim == null) return null;
                Long px = number(x, -1L << 40, Long.MIN_VALUE), py = number(y, -1L << 40, Long.MIN_VALUE), pz = number(z, -1L << 40, Long.MIN_VALUE);
                Long r = number(radius, 16L, 1);
                if (error != null || px == null || py == null || pz == null || r == null) return null;
                boolean hasX = px != -1L << 40, hasZ = pz != -1L << 40;
                if (hasX != hasZ) {
                    error = "Set both X and Z, or neither";
                    return null;
                }
                return new Task.LocationTask(id, ResourceKey.create(Registries.DIMENSION, dim),
                        hasX ? Optional.of(px.intValue()) : Optional.empty(),
                        py != -1L << 40 ? Optional.of(py.intValue()) : Optional.empty(),
                        hasZ ? Optional.of(pz.intValue()) : Optional.empty(), r.intValue(), nameValue());
            }
            case "advancement" -> {
                ResourceLocation a = id(advancement, true);
                return a == null ? null : new Task.AdvancementTask(id, a, nameValue(), criterion.trimmed());
            }
            case "checkmark" -> {
                return new Task.CheckmarkTask(id, nameValue());
            }
            case "xp" -> {
                Long l = number(levels, null, 1);
                return l == null ? null : new Task.XpTask(id, l.intValue(), nameValue());
            }
            case "fluid" -> {
                ResourceLocation f = id(fluid, true);
                Long a = number(amount, 1000L, 1);
                if (f == null || a == null) return null;
                if (BuiltInRegistries.FLUID.getOptional(f).isEmpty()) {
                    error = "There's no fluid " + f;
                    return null;
                }
                return new Task.FluidTask(id, f, a, nameValue());
            }
            case "stat" -> {
                ResourceLocation st = id(stat, true);
                Long v = number(amount, 1L, 1);
                if (st == null || v == null) return null;
                if (!BuiltInRegistries.CUSTOM_STAT.containsKey(st)) {
                    error = "There's no statistic " + st;
                    return null;
                }
                return new Task.StatTask(id, st, v, nameValue());
            }
            case "structure", "biome" -> {
                String p = place.trimmed();
                if (p.isEmpty() || ResourceLocation.tryParse(p.replace("#", "")) == null) {
                    error = "Set a valid " + (type.equals("biome") ? "biome" : "structure") + " id or #tag";
                    return null;
                }
                return type.equals("biome") ? new Task.BiomeTask(id, p, nameValue()) : new Task.StructureTask(id, p, nameValue());
            }
            case "stage" -> {
                if (stage.trimmed().isEmpty() || stage.trimmed().contains(" ")) {
                    error = "Set a stage name (no spaces)";
                    return null;
                }
                return new Task.StageTask(id, stage.trimmed(), stageFlag.value, nameValue());
            }
            case "observation" -> {
                String o = observed.trimmed();
                if (o.isEmpty()) {
                    error = "Set what to look at";
                    return null;
                }
                double sec;
                try {
                    sec = Double.parseDouble(seconds.trimmed());
                } catch (NumberFormatException e) {
                    error = "Seconds must be a number";
                    return null;
                }
                return new Task.ObservationTask(id, OBSERVE_KINDS.get(observeKind.index), o, Math.max(0, Math.round(sec * 20)), nameValue());
            }
            case "energy" -> {
                Long fe = number(energy, null, 1);
                Long max = number(maxInput, 0L, 0);
                if (fe == null || max == null) return null;
                return new Task.EnergyTask(id, fe, max, nameValue());
            }
            case "create_stress", "create_speed" -> {
                Long amount = number(kinetic, null, 1);
                Long r = number(radius, 16L, 1);
                if (amount == null || r == null) return null;
                return type.equals("create_stress") ? new Task.StressTask(id, amount, r.intValue(), nameValue())
                        : new Task.SpeedTask(id, amount.intValue(), r.intValue(), nameValue());
            }
            default -> {
                return null;
            }
        }
    }

    @Nullable
    private Reward buildReward() {
        switch (type) {
            case "item" -> {
                ResourceLocation itemId = id(item, true);
                if (itemId == null) return null;
                var it = BuiltInRegistries.ITEM.getOptional(itemId);
                if (it.isEmpty()) {
                    error = "There's no item " + itemId;
                    return null;
                }
                Long c = number(count, 1L, 1);
                if (c == null) return null;
                // Keep the held stack's components when it's still the same item
                ItemStack stack = !heldStack.isEmpty() && heldStack.is(it.get()) ? heldStack.copyWithCount(1) : new ItemStack(it.get());
                return Reward.ItemReward.of(id, stack, (int) Math.min(Integer.MAX_VALUE, c));
            }
            case "xp" -> {
                Long a = number(amount, null, 1);
                return a == null ? null : new Reward.XpReward(id, a.intValue(), asLevels.value);
            }
            case "table" -> {
                String t = table.trimmed();
                RewardTable found = ClientQuests.book().tables().stream()
                        .filter(tb -> tb.id().equalsIgnoreCase(t) || tb.displayTitle().equalsIgnoreCase(t)).findFirst().orElse(null);
                if (found == null) {
                    error = "There's no reward table called " + t;
                    return null;
                }
                return new Reward.TableReward(id, Reward.TableReward.Kind.values()[tableKind.index], found.id(), nameValue());
            }
            case "stage" -> {
                if (stage.trimmed().isEmpty() || stage.trimmed().contains(" ")) {
                    error = "Set a stage name (no spaces)";
                    return null;
                }
                return new Reward.StageReward(id, stage.trimmed(), stageFlag.value, nameValue());
            }
            case "toast" -> {
                if (toastTitle.trimmed().isEmpty() && description.trimmed().isEmpty()) {
                    error = "Give the popup a title or text";
                    return null;
                }
                return new Reward.ToastReward(id, toastTitle.trimmed(), description.trimmed(), heldStack.isEmpty() ? Optional.empty() : Optional.of(heldStack));
            }
            case "command" -> {
                String cmd = command.trimmed();
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                if (cmd.isEmpty()) {
                    error = "Command is needed";
                    return null;
                }
                return new Reward.CommandReward(id, cmd, nameValue(), heldStack.isEmpty() ? Optional.empty() : Optional.of(heldStack));
            }
            default -> {
                return null;
            }
        }
    }
}
