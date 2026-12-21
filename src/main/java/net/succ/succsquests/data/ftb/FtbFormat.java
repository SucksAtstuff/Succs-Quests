package net.succ.succsquests.data.ftb;

import com.mojang.serialization.DynamicOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.succ.succsquests.quest.BookSettings;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.LootCrate;
import net.succ.succsquests.quest.ChapterGroup;
import net.succ.succsquests.quest.ChapterImage;
import net.succ.succsquests.quest.QuestLink;
import net.succ.succsquests.quest.RewardTable;
import net.succ.succsquests.quest.Ids;
import net.succ.succsquests.quest.Quest;
import net.succ.succsquests.quest.QuestBook;
import net.succ.succsquests.quest.QuestOptions;
import net.succ.succsquests.quest.Reward;
import net.succ.succsquests.quest.Task;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads and writes quest books in FTB Quests' file format, so chapter files can be copied between
 * config/ftbquests/quests and config/succsquests:
 * <pre>
 * data.snbt             book settings
 * chapter_groups.snbt   chapter groups (kept as is)
 * chapters/&lt;name&gt;.snbt one chapter and its quests
 * lang/en_us.snbt       titles, subtitles, descriptions, task and reward names
 * </pre>
 * Nothing is lost: everything read is remembered in {@link Raw}, and saving starts from the
 * original data and only changes the fields Succs Quests understands. FTB-only things (images,
 * quest links, loot rewards, fluid tasks...) are written back exactly as they were.
 */
public final class FtbFormat {
    private static final Pattern TAG_FILTER = Pattern.compile("item_tag\\(([^)]+)\\)");
    private static final Pattern ITEM_FILTER = Pattern.compile("item\\(([^)]+)\\)");
    private static final String FILTER_ITEM = "ftbfiltersystem:smart_filter";
    private static final String FILTER_KEY = "ftbfiltersystem:filter";

    /** What a book was read from: the original data of every chapter, quest, task and reward, by id. */
    public static final class Raw {
        public final Map<String, Map<String, Object>> chapters = new HashMap<>();
        public final Map<String, Map<String, Object>> quests = new HashMap<>();
        public final Map<String, Map<String, Object>> tasks = new HashMap<>();
        public final Map<String, Map<String, Object>> rewards = new HashMap<>();
        public final Map<String, Map<String, Object>> images = new HashMap<>();
        public final Map<String, Map<String, Object>> links = new HashMap<>();
        public final Map<String, Map<String, Object>> tables = new HashMap<>();
        /** Reward table files that were read, so ones that are deleted can be removed. */
        public final Set<String> tableFiles = new HashSet<>();
        public final Map<String, String> tableFileOf = new HashMap<>();
        /** Table entries written without a "type" (FTB leaves it out for items). */
        public final Set<String> untypedEntries = new HashSet<>();
        /** Item tasks whose match_components couldn't be used here (item not installed): written back unchanged. */
        public final Set<String> keptMatch = new HashSet<>();
        /** Table entries by "tableId/entryId" (copied tables can reuse entry ids). */
        public final Map<String, Map<String, Object>> tableEntries = new HashMap<>();
        public Map<String, Object> data = new LinkedHashMap<>();
        public Map<String, Object> chapterGroups = new LinkedHashMap<>();
        public Map<String, Object> lang = new LinkedHashMap<>();

        /** Adds another book's raw data (an import); entries with the same id are replaced. */
        public void merge(Raw other) {
            chapters.putAll(other.chapters);
            quests.putAll(other.quests);
            tasks.putAll(other.tasks);
            rewards.putAll(other.rewards);
            images.putAll(other.images);
            links.putAll(other.links);
            tables.putAll(other.tables);
            untypedEntries.addAll(other.untypedEntries);
            keptMatch.addAll(other.keptMatch);
            tableEntries.putAll(other.tableEntries);
            other.lang.forEach(lang::putIfAbsent);
            // Chapter groups: add the other book's groups that we don't have yet
            List<Object> groups = new ArrayList<>(list(chapterGroups.get("chapter_groups")));
            Set<String> have = new HashSet<>();
            for (Object g : groups) have.add(str(map(g), "id", ""));
            for (Object g : list(other.chapterGroups.get("chapter_groups"))) if (have.add(str(map(g), "id", ""))) groups.add(g);
            if (!groups.isEmpty()) chapterGroups.put("chapter_groups", groups);
        }
    }

    public record Loaded(QuestBook book, Raw raw, int quests, int tasks, int rewards, Map<String, Integer> notes) {}

    private FtbFormat() {}

    // ================================================================ reading

    public static boolean exists(Path dir) {
        if (!Files.isDirectory(dir.resolve("chapters"))) return false;
        try (Stream<Path> files = Files.list(dir.resolve("chapters"))) {
            return files.anyMatch(p -> p.toString().endsWith(".snbt"));
        } catch (IOException e) {
            return false;
        }
    }

    public static Loaded read(Path dir, HolderLookup.Provider registries) throws IOException {
        if (!Files.isDirectory(dir.resolve("chapters"))) throw new IOException("No quest book in " + dir + " (no chapters folder)");
        return new Reader(registries).run(dir);
    }

    private static final class Reader {
        private final DynamicOps<Tag> ops;
        private final Raw raw = new Raw();
        private final Map<String, Integer> notes = new TreeMap<>();
        private boolean defaultConsume, defaultTeamReward;
        private int questCount, taskCount, rewardCount;

        Reader(HolderLookup.Provider registries) {
            this.ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        }

        void note(String what) {
            notes.merge(what, 1, Integer::sum);
        }

        Loaded run(Path dir) throws IOException {
            Path lang = dir.resolve("lang/en_us.snbt");
            if (Files.exists(lang)) raw.lang = new LinkedHashMap<>(readFile(lang));
            Path data = dir.resolve("data.snbt");
            if (Files.exists(data)) raw.data = new LinkedHashMap<>(readFile(data));
            defaultConsume = bool(raw.data, "default_consume_items", false);
            defaultTeamReward = bool(raw.data, "default_reward_team", false);
            Path groups = dir.resolve("chapter_groups.snbt");
            if (Files.exists(groups)) raw.chapterGroups = new LinkedHashMap<>(readFile(groups));

            // Chapter order: by group (ungrouped first), then order_index
            Map<String, Integer> groupOrder = new HashMap<>();
            List<Object> groupList = list(raw.chapterGroups.get("chapter_groups"));
            for (int i = 0; i < groupList.size(); i++) groupOrder.put(str(map(groupList.get(i)), "id", ""), i);
            List<Map<String, Object>> chapters = new ArrayList<>();
            try (Stream<Path> files = Files.list(dir.resolve("chapters"))) {
                for (Path file : files.filter(p -> p.toString().endsWith(".snbt")).sorted().toList()) {
                    Map<String, Object> m = new LinkedHashMap<>(readFile(file));
                    m.putIfAbsent("filename", file.getFileName().toString().replaceFirst("\\.snbt$", ""));
                    chapters.add(m);
                }
            }
            chapters.sort(Comparator.comparingInt((Map<String, Object> m) -> groupOrder.getOrDefault(str(m, "group", ""), -1))
                    .thenComparingDouble(m -> num(m, "order_index", 0)));

            List<Chapter> result = new ArrayList<>();
            for (Map<String, Object> c : chapters) result.add(chapter(c));
            String title = str(raw.data, "title", "Quests");
            List<ChapterGroup> bookGroups = new ArrayList<>();
            for (Object g : groupList) {
                String gid = str(map(g), "id", "");
                bookGroups.add(new ChapterGroup(gid, text("chapter_group." + gid + ".title", map(g), "title").orElse("")));
            }
            List<RewardTable> tables = new ArrayList<>();
            Path tableDir = dir.resolve("reward_tables");
            if (Files.isDirectory(tableDir)) {
                try (Stream<Path> files = Files.list(tableDir)) {
                    for (Path file : files.filter(p -> p.toString().endsWith(".snbt")).sorted().toList()) {
                        raw.tableFiles.add(file.getFileName().toString());
                        tables.add(table(new LinkedHashMap<>(readFile(file)), file.getFileName().toString()));
                    }
                }
            }
            tables.sort(Comparator.comparingDouble(t -> num(raw.tables.get(t.id()), "order_index", 0)));
            return new Loaded(new QuestBook(title, result, settings(raw.data), bookGroups, tables), raw, questCount, taskCount, rewardCount, notes);
        }

        /** data.snbt's book settings. */
        BookSettings settings(Map<String, Object> d) {
            List<ItemStack> emergency = new ArrayList<>();
            for (Object o : list(d.get("emergency_items"))) stack(o).ifPresent(emergency::add);
            return new BookSettings(QuestOptions.Progression.byKey(str(d, "progression_mode", "linear")),
                    QuestOptions.AutoClaim.byKey(str(d, "default_autoclaim_rewards", "disabled")),
                    shape(str(d, "default_quest_shape", "circle")), emergency, (int) num(d, "emergency_items_cooldown", 300),
                    bool(d, "disable_gui", false), str(d, "lock_message", ""), bool(d, "pause_game", false),
                    bool(d, "show_lock_icons", true), bool(d, "drop_book_on_death", false), (int) num(d, "detection_delay", 20),
                    num(d, "grid_scale", 0.5), bool(d, "drop_loot_crates", false),
                    new BookSettings.NoDrop((int) num(map(d.get("loot_crate_no_drop")), "passive", 0),
                            (int) num(map(d.get("loot_crate_no_drop")), "monster", 0), (int) num(map(d.get("loot_crate_no_drop")), "boss", 0)));
        }

        RewardTable table(Map<String, Object> t, String file) {
            String id = str(t, "id", file.replaceFirst("\\.snbt$", "").toUpperCase(java.util.Locale.ROOT));
            t.put("id", id);
            raw.tables.put(id, t);
            raw.tableFileOf.put(id, file);
            String title = text("reward_table." + id + ".title", t, "title").orElse(str(map(t.get("loot_crate")), "item_name", ""));
            List<RewardTable.Entry> entries = new ArrayList<>();
            List<Object> rawEntries = list(t.get("rewards"));
            for (int index = 0; index < rawEntries.size(); index++) {
                int at = index;
                Map<String, Object> em = map(rawEntries.get(index));
                boolean untyped = !em.containsKey("type");
                Map<String, Object> typed = em instanceof Snbt.Inline ? new Snbt.Inline(em) : new LinkedHashMap<>(em);
                if (untyped) typed.put("type", "item");
                Map<String, Object> before = raw.rewards.get(str(em, "id", ""));
                reward(typed).ifPresent(r -> {
                    Map<String, Object> mine = raw.rewards.get(r.id());
                    if (mine != null) {
                        raw.tableEntries.putIfAbsent(id + "/" + r.id(), mine);
                        raw.tableEntries.put(id + "#" + at, mine);
                    }
                    if (before != null) raw.rewards.put(r.id(), before);
                    else raw.rewards.remove(r.id());
                    entries.add(new RewardTable.Entry(r, (float) num(em, "weight", 1)));
                    if (untyped) raw.untypedEntries.add(r.id());
                });
            }
            Optional<LootCrate> crate = Optional.empty();
            if (t.get("loot_crate") != null) {
                Map<String, Object> lc = map(t.get("loot_crate"));
                Map<String, Object> drops = map(lc.get("drops"));
                crate = Optional.of(new LootCrate(str(lc, "string_id", id.toLowerCase(java.util.Locale.ROOT)), str(lc, "item_name", ""),
                        (int) num(lc, "color", 0xFFFFFF), bool(lc, "glow", false), (int) num(drops, "passive", 0), (int) num(drops, "monster", 0),
                        (int) num(drops, "boss", 0)));
            }
            return new RewardTable(id, title, stack(t.get("icon")), (int) num(t, "loot_size", 1), entries, crate);
        }

        Chapter chapter(Map<String, Object> c) {
            String ftbId = str(c, "id", Ids.random());
            c.put("id", ftbId);
            String id = str(c, "filename", ftbId);
            raw.chapters.put(id, c);
            String title = text("chapter." + ftbId + ".title", c, "title").orElse(id);

            List<Quest> quests = new ArrayList<>();
            for (Object q : list(c.get("quests"))) quests.add(quest(map(q)));
            List<ChapterImage> images = new ArrayList<>();
            for (Object o : list(c.get("images"))) {
                Map<String, Object> im = map(o);
                String iid = str(im, "id", Ids.random());
                raw.images.put(iid, im);
                images.add(new ChapterImage(iid, str(im, "image", ""), num(im, "x", 0), num(im, "y", 0), num(im, "width", 1),
                        num(im, "height", 1), num(im, "rotation", 0), (int) num(im, "order", 0), (int) num(im, "alpha", 255),
                        (int) num(im, "color", 0xFFFFFF), str(im, "click_action", ""), bool(im, "dev", false)));
            }
            List<QuestLink> links = new ArrayList<>();
            for (Object o : list(c.get("quest_links"))) {
                Map<String, Object> lm = map(o);
                String lid = str(lm, "id", Ids.random());
                raw.links.put(lid, lm);
                links.add(new QuestLink(lid, str(lm, "linked_quest", ""), num(lm, "x", 0), num(lm, "y", 0), num(lm, "size", 1),
                        lm.containsKey("shape") ? Optional.of(Quest.Shape.byKey(str(lm, "shape", "circle"))) : Optional.empty()));
            }
            return new Chapter(id, title, stack(c.get("icon")), quests, str(c, "group", ""), images, links,
                    bool(c, "always_invisible", false), str(c, "autofocus_id", ""), QuestOptions.Progression.byKey(str(c, "progression_mode", "default")));
        }

        Quest quest(Map<String, Object> q) {
            questCount++;
            String id = str(q, "id", Ids.random());
            raw.quests.put(id, q);
            String title = text("quest." + id + ".title", q, "title").orElse("");
            String subtitle = text("quest." + id + ".quest_subtitle", q, "subtitle").orElse("");
            List<String> description = lines("quest." + id + ".quest_desc", q, "description");
            List<String> deps = new ArrayList<>();
            for (Object d : list(q.get("dependencies"))) deps.add(String.valueOf(d));
            boolean hidden = bool(q, "hide_until_deps_complete", false);
            List<Task> tasks = new ArrayList<>();
            Set<String> optionalTasks = new HashSet<>();
            for (Object t : list(q.get("tasks"))) {
                Task task = task(map(t));
                tasks.add(task);
                if (bool(map(t), "optional_task", false)) optionalTasks.add(task.id());
            }
            List<Reward> rewards = new ArrayList<>();
            Map<String, QuestOptions.AutoClaim> auto = new HashMap<>();
            Set<String> teamRewards = new HashSet<>();
            Set<String> excludeClaimAll = new HashSet<>();
            for (Object r : list(q.get("rewards"))) {
                Map<String, Object> rm = map(r);
                reward(rm).ifPresent(reward -> {
                    rewards.add(reward);
                    if (rm.containsKey("auto")) auto.put(reward.id(), QuestOptions.AutoClaim.byKey(str(rm, "auto", "default")));
                    if (bool(rm, "team_reward", defaultTeamReward)) teamRewards.add(reward.id());
                    if (bool(rm, "exclude_from_claim_all", false)) excludeClaimAll.add(reward.id());
                });
            }
            QuestOptions options = new QuestOptions(bool(q, "optional", false), bool(q, "can_repeat", false),
                    QuestOptions.DependencyMode.byKey(str(q, "dependency_requirement", "all_completed")),
                    (int) num(q, "min_required_dependencies", 0), bool(q, "invisible", false), bool(q, "hide_until_deps_visible", false),
                    bool(q, "hide_details_until_startable", false), bool(q, "hide_text_until_complete", false),
                    bool(q, "hide_dependency_lines", false), bool(q, "hide_dependent_lines", false), bool(q, "disable_toast", false),
                    optionalTasks, auto, teamRewards, num(q, "icon_scale", 1), bool(q, "hide_lock_icon", false),
                    QuestOptions.Progression.byKey(str(q, "progression_mode", "default")), excludeClaimAll);
            return new Quest(id, title, description, stack(q.get("icon")), num(q, "x", 0), num(q, "y", 0),
                    Math.max(0.5, num(q, "size", 1)), shape(str(q, "shape", str(raw.data, "default_quest_shape", "circle"))), deps, hidden, tasks, rewards, subtitle, options);
        }

        Task task(Map<String, Object> t) {
            taskCount++;
            String id = str(t, "id", Ids.random());
            t.put("id", id);
            raw.tasks.put(id, t);
            String type = str(t, "type", "");
            Optional<String> name = text("task." + id + ".title", t, "title");
            switch (type) {
                case "item" -> {
                    Map<String, Object> item = t.get("item") instanceof String s ? Map.of("id", s) : map(t.get("item"));
                    String itemId = str(item, "id", "minecraft:air");
                    long count = t.get("count") instanceof Number n ? n.longValue() : (long) num(item, "count", 1);
                    boolean consume = bool(t, "consume_items", defaultConsume);
                    if (itemId.equals(FILTER_ITEM)) {
                        String filter = str(map(item.get("components")), FILTER_KEY, "");
                        Matcher tag = TAG_FILTER.matcher(filter);
                        if (tag.find() && ResourceLocation.tryParse(tag.group(1)) != null) {
                            return new Task.ItemTask(id, Optional.empty(), Optional.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(tag.group(1)))),
                                    count, consume, name);
                        }
                        Matcher first = ITEM_FILTER.matcher(filter);
                        if (first.find() && ResourceLocation.tryParse(first.group(1)) != null) {
                            note("item filters with several items (only the first item counts here; the filter is kept)");
                            return new Task.ItemTask(id, Optional.of(ResourceLocation.parse(first.group(1))), Optional.empty(), count, consume, name);
                        }
                        note("item filters that can't be checked (tick by hand)");
                        return new Task.UnknownTask(id, "item_filter", Optional.of(name.orElse("Item filter: " + filter)));
                    }
                    ResourceLocation rl = ResourceLocation.tryParse(itemId);
                    if (rl == null) return new Task.UnknownTask(id, "item", name);
                    if (BuiltInRegistries.ITEM.getOptional(rl).isEmpty()) note("item tasks for items that aren't installed");
                    // match_components: the item must have the same components (enchantments, names...)
                    // FTB: "strict", "fuzzy" or "ignore" (older versions: true/false)
                    String match = t.get("match_components") instanceof Boolean b ? (b ? "strict" : "ignore") : str(t, "match_components", "ignore");
                    Optional<ItemStack> components = match.equals("strict") || match.equals("fuzzy") ? stack(item) : Optional.empty();
                    if (!match.equals("ignore") && components.isEmpty()) raw.keptMatch.add(id);
                    return new Task.ItemTask(id, Optional.of(rl), Optional.empty(), count, consume, name, components, match.equals("fuzzy"),
                            bool(t, "only_from_crafting", false));
                }
                case "kill" -> {
                    ResourceLocation entity = ResourceLocation.tryParse(str(t, "entity", "minecraft:zombie"));
                    if (entity != null) return new Task.KillTask(id, entity, (long) num(t, "value", 1), name);
                }
                case "checkmark" -> {
                    return new Task.CheckmarkTask(id, name);
                }
                case "advancement" -> {
                    ResourceLocation adv = ResourceLocation.tryParse(str(t, "advancement", ""));
                    if (adv != null) return new Task.AdvancementTask(id, adv, name, str(t, "criterion", ""));
                }
                case "dimension", "succsquests:location" -> {
                    ResourceLocation dim = ResourceLocation.tryParse(str(t, "dimension", "minecraft:overworld"));
                    if (dim != null) {
                        return new Task.LocationTask(id, ResourceKey.create(Registries.DIMENSION, dim), optInt(t, "x"), optInt(t, "y"),
                                optInt(t, "z"), (int) num(t, "radius", 16), name);
                    }
                }
                case "xp" -> {
                    if (!bool(t, "points", false)) return new Task.XpTask(id, (int) num(t, "value", 1), name);
                }
                case "fluid" -> {
                    Map<String, Object> fluid = t.get("fluid") instanceof String f ? Map.of("id", f) : map(t.get("fluid"));
                    ResourceLocation rl = ResourceLocation.tryParse(str(fluid, "id", ""));
                    if (rl != null) return new Task.FluidTask(id, rl, (long) num(fluid, "amount", num(t, "amount", 1000)), name);
                }
                case "stat" -> {
                    ResourceLocation rl = ResourceLocation.tryParse(str(t, "stat", ""));
                    if (rl != null) return new Task.StatTask(id, rl, (long) num(t, "value", 1), name);
                }
                case "structure" -> {
                    return new Task.StructureTask(id, str(t, "structure", "minecraft:village"), name);
                }
                case "biome" -> {
                    return new Task.BiomeTask(id, str(t, "biome", "minecraft:plains"), name);
                }
                case "gamestage" -> {
                    return new Task.StageTask(id, str(t, "stage", ""), bool(t, "team_stage", false), name);
                }
                case "observation" -> {
                    return new Task.ObservationTask(id, str(t, "observation_type", "block"), str(t, "to_observe", ""), (long) num(t, "timer", 0), name);
                }
                case "forge_energy" -> {
                    long value = t.get("value") instanceof Number n ? n.longValue() : 1000;
                    long max = t.get("max_input") instanceof Number n ? n.longValue() : 0;
                    return new Task.EnergyTask(id, value, max, name);
                }
                case "succsquests:create_stress" -> {
                    return new Task.StressTask(id, (long) num(t, "su", 256), (int) num(t, "radius", 16), name);
                }
                case "succsquests:create_speed" -> {
                    return new Task.SpeedTask(id, (int) num(t, "rpm", 64), (int) num(t, "radius", 16), name);
                }
                default -> {}
            }
            note("'" + type + "' tasks (kept in the file, ticked by hand)");
            return new Task.UnknownTask(id, type, name);
        }

        Optional<Reward> reward(Map<String, Object> r) {
            rewardCount++;
            String id = str(r, "id", Ids.random());
            r.put("id", id);
            raw.rewards.put(id, r);
            String type = str(r, "type", "");
            Optional<String> name = text("reward." + id + ".title", r, "title");
            switch (type) {
                case "item" -> {
                    Optional<ItemStack> stack = stack(r.get("item"));
                    if (stack.isPresent()) {
                        ItemStack s = stack.get();
                        int amount = r.get("count") instanceof Number n && n.intValue() > 1 ? n.intValue() : (int) num(map(r.get("item")), "count", 1);
                        return Optional.of(Reward.ItemReward.of(id, s, amount));
                    }
                    note("item rewards for items that aren't installed (kept in the file)");
                }
                case "xp" -> {
                    return Optional.of(new Reward.XpReward(id, (int) num(r, "xp", 100), false));
                }
                case "xp_levels" -> {
                    return Optional.of(new Reward.XpReward(id, (int) num(r, "xp_levels", 5), true));
                }
                case "choice", "random", "loot", "all_table" -> {
                    Object tid = r.get("table_id");
                    String table = tid instanceof Number n ? String.format("%016X", n.longValue()) : str(r, "table_id", "");
                    return Optional.of(new Reward.TableReward(id, Reward.TableReward.Kind.byFtbType(type), table, name));
                }
                case "toast" -> {
                    return Optional.of(new Reward.ToastReward(id, name.orElse(""), str(r, "description", ""), stack(r.get("icon"))));
                }
                case "gamestage" -> {
                    return Optional.of(new Reward.StageReward(id, str(r, "stage", ""), bool(r, "remove", false), name));
                }
                case "command" -> {
                    String command = str(r, "command", "").replace("{p}", "@p");
                    if (command.startsWith("/")) command = command.substring(1);
                    if (!command.isBlank()) return Optional.of(new Reward.CommandReward(id, command, name, stack(r.get("icon"))));
                }
                default -> note("'" + type + "' rewards (kept in the file, give nothing here)");
            }
            return Optional.of(new Reward.UnknownReward(id, type, name));
        }

        /** Text from the lang file, or from the object itself (older FTB versions). */
        Optional<String> text(String langKey, Map<String, Object> obj, String field) {
            Object o = raw.lang.containsKey(langKey) ? raw.lang.get(langKey) : obj.get(field);
            if (o == null) return Optional.empty();
            if (o instanceof List<?> l) return l.isEmpty() ? Optional.empty() : Optional.of(String.valueOf(l.getFirst()));
            String s = String.valueOf(o);
            return s.isBlank() ? Optional.empty() : Optional.of(s);
        }

        List<String> lines(String langKey, Map<String, Object> obj, String field) {
            Object o = raw.lang.containsKey(langKey) ? raw.lang.get(langKey) : obj.get(field);
            List<String> out = new ArrayList<>();
            for (Object line : list(o)) out.add(String.valueOf(line));
            if (out.stream().anyMatch(l -> l.startsWith("{image:"))) note("images in descriptions (kept, shown as text)");
            return out;
        }

        Optional<ItemStack> stack(Object o) {
            if (o == null) return Optional.empty();
            Map<String, Object> m = new HashMap<>(o instanceof String s ? Map.of("id", s) : map(o));
            if (FTB_CRATE.equals(str(m, "id", ""))) {
                ItemStack crate = net.succ.succsquests.LootCrateItem.of(str(map(m.get("components")), FTB_CRATE_KEY, ""));
                crate.setCount((int) Math.max(1, Math.min(99, num(m, "count", 1))));
                return Optional.of(crate);
            }
            m.put("count", (int) Math.max(1, Math.min(99, num(m, "count", 1))));
            ResourceLocation rl = ResourceLocation.tryParse(str(m, "id", ""));
            if (rl == null || BuiltInRegistries.ITEM.getOptional(rl).isEmpty()) return Optional.empty();
            Optional<ItemStack> parsed = ItemStack.CODEC.parse(ops, Snbt.toTag(m)).result();
            if (parsed.isPresent()) return parsed;
            note("item components that couldn't be read (used the plain item)");
            return Optional.of(new ItemStack(BuiltInRegistries.ITEM.get(rl), (int) num(m, "count", 1)));
        }
    }

    // ================================================================ writing

    /**
     * Writes the book to dir. Every chapter, quest, task and reward starts from its original data
     * in raw (if it has any), so fields Succs Quests doesn't use survive. Chapter files of chapters
     * that are gone are deleted; other files in the folder (other languages, reward tables) are left alone.
     */
    public static void write(QuestBook book, Raw raw, Path dir, HolderLookup.Provider registries) throws IOException {
        DynamicOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        Files.createDirectories(dir.resolve("chapters"));
        Files.createDirectories(dir.resolve("lang"));
        Map<String, Object> data = writeSettings(book, raw, ops, registries);
        raw.data = data;
        Map<String, Object> lang = new LinkedHashMap<>(raw.lang);
        lang.keySet().removeIf(k -> k.matches("(chapter\\.[^.]+\\.title|chapter_group\\.[^.]+\\.title|reward_table\\.[^.]+\\.title|quest\\.[^.]+\\.(title|quest_subtitle|quest_desc)|task\\.[^.]+\\.title|reward\\.[^.]+\\.title)"));

        // Chapter order: order_index counts within each group
        Map<String, Integer> nextIndex = new HashMap<>();
        Set<String> written = new HashSet<>();
        for (Chapter chapter : book.chapters()) {
            Map<String, Object> c = copy(raw.chapters.get(chapter.id()));
            String ftbId = str(c, "id", Ids.random());
            String group = str(c, "group", "");
            c.put("id", ftbId);
            c.put("filename", chapter.id());
            c.put("group", group);
            c.put("order_index", nextIndex.merge(group, 1, Integer::sum) - 1);
            c.remove("title");
            putIcon(c, chapter.iconItem(), ops);
            lang.put("chapter." + ftbId + ".title", chapter.title());
            List<Object> quests = new ArrayList<>();
            for (Quest q : chapter.quests()) quests.add(quest(q, raw, lang, ops));
            c.put("quests", quests);
            c.put("quest_links", writeLinks(chapter, raw));
            if (!chapter.images().isEmpty() || c.containsKey("images")) c.put("images", writeImages(chapter, raw));
            c.put("group", chapter.group());
            flag(c, "always_invisible", chapter.alwaysInvisible());
            if (chapter.progression() != QuestOptions.Progression.byKey(str(c, "progression_mode", "default"))) c.put("progression_mode", chapter.progression().key());
            if (!chapter.autofocus().isEmpty() || c.containsKey("autofocus_id")) c.put("autofocus_id", chapter.autofocus());
            String file = safeFileName(chapter.id()) + ".snbt";
            writeFile(dir.resolve("chapters").resolve(file), c);
            written.add(file);
        }
        try (Stream<Path> files = Files.list(dir.resolve("chapters"))) {
            for (Path file : files.toList()) {
                if (file.toString().endsWith(".snbt") && !written.contains(file.getFileName().toString())) Files.delete(file);
            }
        }

        writeFile(dir.resolve("data.snbt"), data);
        // Chapter groups, keeping each group's original data
        if (!book.groups().isEmpty() || !raw.chapterGroups.isEmpty()) {
            Map<String, Map<String, Object>> rawGroups = new HashMap<>();
            for (Object g : list(raw.chapterGroups.get("chapter_groups"))) rawGroups.put(str(map(g), "id", ""), map(g));
            List<Object> groups = new ArrayList<>();
            for (ChapterGroup group : book.groups()) {
                Map<String, Object> gm = rawGroups.containsKey(group.id()) ? copy(rawGroups.get(group.id())) : new Snbt.Inline(new LinkedHashMap<>());
                gm.put("id", group.id());
                gm.remove("title");
                groups.add(gm);
                if (!group.title().isEmpty()) lang.put("chapter_group." + group.id() + ".title", group.title());
            }
            Map<String, Object> groupFile = new LinkedHashMap<>(raw.chapterGroups);
            groupFile.put("chapter_groups", groups);
            writeFile(dir.resolve("chapter_groups.snbt"), groupFile);
        }
        writeTables(book, raw, dir, lang, ops);
        writeFile(dir.resolve("lang/en_us.snbt"), lang);
    }

    private static List<Object> writeImages(Chapter chapter, Raw raw) {
        List<Object> out = new ArrayList<>();
        for (ChapterImage img : chapter.images()) {
            Map<String, Object> m = copy(raw.images.get(img.id()));
            m.put("id", img.id());
            m.put("image", img.image());
            m.put("x", img.x());
            m.put("y", img.y());
            m.put("width", img.width());
            m.put("height", img.height());
            m.put("rotation", img.rotation());
            if (img.order() != 0 || m.containsKey("order")) m.put("order", img.order());
            if (img.alpha() != 255 || m.containsKey("alpha")) m.put("alpha", img.alpha());
            if (img.color() != 0xFFFFFF || m.containsKey("color")) m.put("color", img.color());
            if (!img.click().isEmpty() || m.containsKey("click_action")) m.put("click_action", img.click());
            flag(m, "dev", img.dev());
            out.add(m);
        }
        return out;
    }

    private static List<Object> writeLinks(Chapter chapter, Raw raw) {
        List<Object> out = new ArrayList<>();
        for (QuestLink link : chapter.links()) {
            Map<String, Object> m = copy(raw.links.get(link.id()));
            m.put("id", link.id());
            m.put("linked_quest", link.quest());
            m.put("x", link.x());
            m.put("y", link.y());
            if (link.size() != 1 || m.containsKey("size")) m.put("size", link.size());
            link.shape().ifPresentOrElse(sh -> {
                if (shape(str(m, "shape", "")) != sh || !m.containsKey("shape")) m.put("shape", sh.key());
            }, () -> m.remove("shape"));
            out.add(m);
        }
        return out;
    }

    /** reward_tables/<id>.snbt for every table; files of tables that were deleted are removed. */
    /** data.snbt: only the settings that changed are written, so the rest stays as it was. */
    private static Map<String, Object> writeSettings(QuestBook book, Raw raw, DynamicOps<Tag> ops, HolderLookup.Provider registries) {
        Map<String, Object> data = new LinkedHashMap<>(raw.data);
        BookSettings now = book.settings();
        BookSettings was = new Reader(registries).settings(raw.data);
        if (!book.title().equals("Quests") || data.containsKey("title")) data.put("title", book.title());
        if (now.autoClaim() != was.autoClaim()) data.put("default_autoclaim_rewards", now.autoClaim().key());
        if (now.progression() != was.progression()) data.put("progression_mode", now.progression().key());
        if (now.defaultShape() != was.defaultShape()) data.put("default_quest_shape", now.defaultShape().key());
        if (!sameStacks(now.emergencyItems(), was.emergencyItems())) {
            List<Object> items = new ArrayList<>();
            for (ItemStack stack : now.emergencyItems()) items.add(itemMap(null, stack, stack.getCount(), ops));
            data.put("emergency_items", items);
        }
        if (now.emergencyCooldown() != was.emergencyCooldown()) data.put("emergency_items_cooldown", now.emergencyCooldown());
        if (now.disableGui() != was.disableGui()) data.put("disable_gui", now.disableGui());
        if (!now.lockMessage().equals(was.lockMessage())) data.put("lock_message", now.lockMessage());
        if (now.pauseGame() != was.pauseGame()) data.put("pause_game", now.pauseGame());
        if (now.showLockIcons() != was.showLockIcons()) data.put("show_lock_icons", now.showLockIcons());
        if (now.dropBookOnDeath() != was.dropBookOnDeath()) data.put("drop_book_on_death", now.dropBookOnDeath());
        if (now.detectionDelay() != was.detectionDelay()) data.put("detection_delay", now.detectionDelay());
        if (now.gridScale() != was.gridScale()) data.put("grid_scale", now.gridScale());
        if (now.dropLootCrates() != was.dropLootCrates()) data.put("drop_loot_crates", now.dropLootCrates());
        if (!now.noDrop().equals(was.noDrop())) {
            Map<String, Object> nd = copy(map(data.get("loot_crate_no_drop")));
            nd.put("boss", now.noDrop().boss());
            nd.put("monster", now.noDrop().monster());
            nd.put("passive", now.noDrop().passive());
            data.put("loot_crate_no_drop", nd);
        }
        data.putIfAbsent("version", 13);
        return data;
    }

    static final String FTB_CRATE = "ftbquests:lootcrate", FTB_CRATE_KEY = "ftbquests:loot_crate";

    private static boolean sameStacks(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    private static void writeTables(QuestBook book, Raw raw, Path dir, Map<String, Object> lang, DynamicOps<Tag> ops) throws IOException {
        if (book.tables().isEmpty() && raw.tableFiles.isEmpty()) return;
        Path tableDir = dir.resolve("reward_tables");
        Files.createDirectories(tableDir);
        Set<String> written = new HashSet<>();
        for (int index = 0; index < book.tables().size(); index++) {
            RewardTable table = book.tables().get(index);
            Map<String, Object> t = copy(raw.tables.get(table.id()));
            String file = raw.tableFileOf.getOrDefault(table.id(), table.id().toLowerCase(java.util.Locale.ROOT) + ".snbt");
            t.put("id", table.id());
            t.put("loot_size", table.lootSize());
            if (t.containsKey("order_index") || index > 0) t.put("order_index", index);
            putIcon(t, table.iconItem(), ops);
            if (table.crate().isPresent()) {
                LootCrate crate = table.crate().get();
                Map<String, Object> lc = copy(map(t.get("loot_crate")));
                Map<String, Object> drops = copy(map(lc.get("drops")));
                drops.put("boss", crate.boss());
                drops.put("monster", crate.monster());
                drops.put("passive", crate.passive());
                if (crate.color() != 0xFFFFFF || lc.containsKey("color")) lc.put("color", crate.color());
                lc.put("drops", drops);
                if (crate.glow() != bool(lc, "glow", false)) lc.put("glow", crate.glow());
                if (!crate.name().isEmpty() || lc.containsKey("item_name")) lc.put("item_name", crate.name());
                lc.put("string_id", crate.stringId());
                t.put("loot_crate", lc);
            } else {
                t.remove("loot_crate");
            }
            if (!table.title().isEmpty() && !table.title().equals(str(map(t.get("loot_crate")), "item_name", ""))) {
                lang.put("reward_table." + table.id() + ".title", table.title());
            }
            List<Object> entries = new ArrayList<>();
            for (int at = 0; at < table.entries().size(); at++) {
                RewardTable.Entry e = table.entries().get(at);
                Map<String, Object> rawEntry = raw.tableEntries.get(table.id() + "#" + at);
                if (rawEntry == null || !e.reward().id().equals(rawEntry.get("id"))) rawEntry = raw.tableEntries.get(table.id() + "/" + e.reward().id());
                Map<String, Object> questRaw = raw.rewards.get(e.reward().id());
                if (rawEntry != null) raw.rewards.put(e.reward().id(), rawEntry);
                Map<String, Object> em = reward(e.reward(), raw, lang, ops);
                if (questRaw != null) raw.rewards.put(e.reward().id(), questRaw);
                else if (rawEntry != null) raw.rewards.remove(e.reward().id());
                if (raw.untypedEntries.contains(e.reward().id()) || (rawEntry == null && "item".equals(em.get("type")))) {
                    em.remove("type");
                }
                if (e.weight() != 1 || (rawEntry != null && rawEntry.containsKey("weight"))) em.put("weight", e.weight());
                if (rawEntry instanceof Snbt.Inline && !(em instanceof Snbt.Inline)) em = new Snbt.Inline(em);
                entries.add(em);
            }
            t.put("rewards", entries);
            writeFile(tableDir.resolve(file), t);
            written.add(file);
        }
        for (String file : raw.tableFiles) if (!written.contains(file)) Files.deleteIfExists(tableDir.resolve(file));
    }

    private static Map<String, Object> quest(Quest q, Raw raw, Map<String, Object> lang, DynamicOps<Tag> ops) {
        Map<String, Object> m = copy(raw.quests.get(q.id()));
        m.put("id", q.id());
        m.put("x", q.x());
        m.put("y", q.y());
        if (q.size() != 1 || m.containsKey("size")) m.put("size", q.size());
        // Keep FTB's exact shape (hexagon, rsquare...) while it still means the same shape here
        String rawShape = str(m, "shape", "");
        if (rawShape.isEmpty() || shape(rawShape) != q.shape()) {
            if (q.shape() == shape(str(raw.data, "default_quest_shape", "circle")) && rawShape.isEmpty()) m.remove("shape");
            else m.put("shape", q.shape().key());
        }
        if (q.dependencies().isEmpty()) m.remove("dependencies");
        else m.put("dependencies", new ArrayList<Object>(q.dependencies()));
        QuestOptions o = q.options();
        flag(m, "hide_until_deps_complete", q.hiddenUntilUnlocked());
        flag(m, "hide_until_deps_visible", o.hideUntilDepsVisible());
        flag(m, "invisible", o.invisible());
        flag(m, "optional", o.optional());
        flag(m, "can_repeat", o.repeatable());
        flag(m, "hide_details_until_startable", o.hideDetailsUntilStartable());
        flag(m, "hide_text_until_complete", o.hideTextUntilComplete());
        flag(m, "hide_dependency_lines", o.hideDependencyLines());
        flag(m, "hide_dependent_lines", o.hideDependentLines());
        flag(m, "disable_toast", o.disableToast());
        if (o.dependencyMode() != QuestOptions.DependencyMode.ALL_COMPLETED || m.containsKey("dependency_requirement")) {
            m.put("dependency_requirement", o.dependencyMode().key());
        }
        if (o.minRequiredDependencies() > 0 || m.containsKey("min_required_dependencies")) m.put("min_required_dependencies", o.minRequiredDependencies());
        if (o.iconScale() != 1 || m.containsKey("icon_scale")) m.put("icon_scale", o.iconScale());
        flag(m, "hide_lock_icon", o.hideLockIcon());
        if (o.progression() != QuestOptions.Progression.byKey(str(m, "progression_mode", "default"))) m.put("progression_mode", o.progression().key());
        putIcon(m, q.iconItem(), ops);
        for (String key : new String[]{"title", "subtitle", "description"}) m.remove(key);
        if (!q.title().isEmpty()) lang.put("quest." + q.id() + ".title", q.title());
        if (!q.subtitle().isEmpty()) lang.put("quest." + q.id() + ".quest_subtitle", q.subtitle());
        if (!q.description().isEmpty()) lang.put("quest." + q.id() + ".quest_desc", new ArrayList<Object>(q.description()));

        List<Object> tasks = new ArrayList<>();
        for (Task t : q.tasks()) {
            Map<String, Object> tm = task(t, raw, lang, ops);
            if (!(t instanceof Task.UnknownTask)) flag(tm, "optional_task", o.optionalTasks().contains(t.id()));
            tasks.add(tm);
        }
        m.put("tasks", tasks);
        boolean defaultTeam = bool(raw.data, "default_reward_team", false);
        List<Object> rewards = new ArrayList<>();
        for (Reward r : q.rewards()) {
            Map<String, Object> rm = reward(r, raw, lang, ops);
            if (!(r instanceof Reward.UnknownReward)) {
                QuestOptions.AutoClaim auto = o.autoClaim(r.id());
                if (o.autoRewards().containsKey(r.id())) rm.put("auto", auto.key());
                else rm.remove("auto");
                boolean team = o.teamRewards().contains(r.id());
                if (team != defaultTeam || rm.containsKey("team_reward")) rm.put("team_reward", team);
                flag(rm, "exclude_from_claim_all", o.excludeFromClaimAll().contains(r.id()));
            }
            rewards.add(rm);
        }
        if (rewards.isEmpty()) m.remove("rewards");
        else m.put("rewards", rewards);
        return m;
    }

    private static Map<String, Object> task(Task t, Raw raw, Map<String, Object> lang, DynamicOps<Tag> ops) {
        Map<String, Object> original = raw.tasks.get(t.id());
        Optional<String> name = switch (t) {
            case Task.ItemTask x -> x.name();
            case Task.KillTask x -> x.name();
            case Task.LocationTask x -> x.name();
            case Task.AdvancementTask x -> x.name();
            case Task.CheckmarkTask x -> x.name();
            case Task.XpTask x -> x.name();
            case Task.StressTask x -> x.name();
            case Task.SpeedTask x -> x.name();
            case Task.FluidTask x -> x.name();
            case Task.StatTask x -> x.name();
            case Task.StructureTask x -> x.name();
            case Task.BiomeTask x -> x.name();
            case Task.ObservationTask x -> x.name();
            case Task.StageTask x -> x.name();
            case Task.EnergyTask x -> x.name();
            case Task.UnknownTask x -> x.name();
        };
        name.ifPresent(n -> lang.put("task." + t.id() + ".title", n));
        // Unknown FTB tasks are written back exactly as they were read
        if (t instanceof Task.UnknownTask && original != null) return copy(original);

        String type = switch (t) {
            case Task.LocationTask l -> l.x().isPresent() ? "succsquests:location" : "dimension";
            case Task.StressTask s -> "succsquests:create_stress";
            case Task.SpeedTask s -> "succsquests:create_speed";
            case Task.UnknownTask u -> u.ftbType();
            case Task.StageTask st -> "gamestage";
            case Task.EnergyTask e -> "forge_energy";
            default -> t.type();
        };
        // Start from the original only if it's still the same kind of task
        Map<String, Object> m = original != null && type.equals(str(original, "type", "")) ? copy(original) : new LinkedHashMap<>();
        m.put("id", t.id());
        m.put("type", type);
        m.remove("title");
        switch (t) {
            case Task.ItemTask item -> {
                Map<String, Object> rawItem = map(m.get("item"));
                if (item.tag().isPresent()) {
                    String filter = "ftbfiltersystem:item_tag(" + item.tag().get().location() + ")";
                    // Keep the original filter (it may have extra conditions) while it's still for the same tag
                    Matcher rawTag = TAG_FILTER.matcher(str(map(rawItem.get("components")), FILTER_KEY, ""));
                    boolean sameTag = rawTag.find() && rawTag.group(1).equals(item.tag().get().location().toString());
                    if (!sameTag) {
                        Map<String, Object> f = new LinkedHashMap<>();
                        f.put("components", new LinkedHashMap<>(Map.of(FILTER_KEY, filter)));
                        f.put("count", 1);
                        f.put("id", FILTER_ITEM);
                        m.put("item", f);
                    }
                } else if (item.item().isPresent()) {
                    String id = item.item().get().toString();
                    boolean oldBool = m.get("match_components") instanceof Boolean;
                    if (item.components().isPresent()) {
                        m.put("item", itemMap(rawItem, item.components().get(), 1, ops));
                        m.put("match_components", oldBool && !item.fuzzy() ? (Object) true : item.fuzzy() ? "fuzzy" : "strict");
                        rawItem = map(m.get("item"));
                    } else if (raw.keptMatch.contains(t.id())) {
                        // leave it as it was
                    } else if (m.containsKey("match_components")) {
                        m.put("match_components", oldBool ? (Object) false : "ignore");
                    }
                    boolean sameItem = id.equals(str(rawItem, "id", ""));
                    Matcher first = ITEM_FILTER.matcher(str(map(rawItem.get("components")), FILTER_KEY, ""));
                    boolean sameFilter = FILTER_ITEM.equals(str(rawItem, "id", "")) && first.find() && first.group(1).equals(id);
                    // Keep the original item (with components) or several-item filter while it's still the same item
                    if (!sameItem && !sameFilter) m.put("item", new LinkedHashMap<>(Map.of("count", 1, "id", id)));
                }
                if (m.get("item") instanceof Map<?, ?> written) m.put("item", new Snbt.Inline(map(written))); // FTB writes these on one line
                if (item.count() > 1) m.put("count", item.count());
                else m.remove("count");
                if (item.consume()) m.put("consume_items", true);
                else if (m.containsKey("consume_items")) m.put("consume_items", false);
                flag(m, "only_from_crafting", item.onlyFromCrafting());
            }
            case Task.KillTask kill -> {
                m.remove("item");
                m.put("entity", kill.entity().toString());
                m.put("value", kill.count());
            }
            case Task.LocationTask loc -> {
                m.put("dimension", loc.dimension().location().toString());
                if (loc.x().isPresent()) {
                    m.put("x", loc.x().get());
                    loc.y().ifPresentOrElse(y -> m.put("y", y), () -> m.remove("y"));
                    m.put("z", loc.z().orElse(0));
                    m.put("radius", loc.radius());
                }
            }
            case Task.AdvancementTask adv -> {
                m.put("advancement", adv.advancement().toString());
                if (!adv.criterion().isEmpty() || m.containsKey("criterion")) m.put("criterion", adv.criterion());
            }
            case Task.FluidTask fluid -> {
                Map<String, Object> f = copy(map(m.get("fluid")));
                f.put("id", fluid.fluid().toString());
                f.put("amount", fluid.amount() <= Integer.MAX_VALUE ? (Object) (int) fluid.amount() : (Object) fluid.amount());
                m.put("fluid", f);
            }
            case Task.StatTask stat -> {
                m.put("stat", stat.stat().toString());
                m.put("value", stat.value() <= Integer.MAX_VALUE ? (Object) (int) stat.value() : (Object) stat.value());
            }
            case Task.StructureTask st -> m.put("structure", st.structure());
            case Task.BiomeTask b -> m.put("biome", b.biome());
            case Task.StageTask st -> {
                m.put("stage", st.stage());
                flag(m, "team_stage", st.teamStage());
            }
            case Task.EnergyTask e -> {
                // FTB writes longs; keep ints where a file had them
                m.put("value", m.get("value") instanceof Integer && e.energy() <= Integer.MAX_VALUE ? (Object) (int) e.energy() : (Object) e.energy());
                if (e.maxInput() > 0 || m.containsKey("max_input")) {
                    m.put("max_input", m.get("max_input") instanceof Integer && e.maxInput() <= Integer.MAX_VALUE ? (Object) (int) e.maxInput() : (Object) e.maxInput());
                }
            }
            case Task.ObservationTask ob -> {
                m.put("observation_type", ob.kind());
                m.put("observe_type", List.of("block", "block_tag", "block_state", "block_entity_class", "block_entity", "entity_type",
                        "entity_type_tag").indexOf(ob.kind()));
                m.put("to_observe", ob.observed());
                m.put("timer", ob.ticks());
            }
            case Task.XpTask xp -> {
                m.put("value", (long) xp.levels());
                m.put("points", false);
            }
            case Task.StressTask s -> {
                m.put("su", s.su());
                m.put("radius", s.radius());
            }
            case Task.SpeedTask s -> {
                m.put("rpm", s.rpm());
                m.put("radius", s.radius());
            }
            default -> {}
        }
        return m;
    }

    private static Map<String, Object> reward(Reward r, Raw raw, Map<String, Object> lang, DynamicOps<Tag> ops) {
        Map<String, Object> original = raw.rewards.get(r.id());
        switch (r) {
            case Reward.CommandReward c -> c.name().ifPresent(n -> lang.put("reward." + r.id() + ".title", n));
            case Reward.UnknownReward u -> u.name().ifPresent(n -> lang.put("reward." + r.id() + ".title", n));
            case Reward.TableReward t -> t.name().ifPresent(n -> lang.put("reward." + r.id() + ".title", n));
            case Reward.StageReward t -> t.name().ifPresent(n -> lang.put("reward." + r.id() + ".title", n));
            case Reward.ToastReward t -> {
                if (!t.toastTitle().isEmpty()) lang.put("reward." + r.id() + ".title", t.toastTitle());
            }
            default -> {}
        }
        if (r instanceof Reward.UnknownReward && original != null) return copy(original);
        String type = switch (r) {
            case Reward.XpReward xp when xp.levels() -> "xp_levels";
            case Reward.UnknownReward u -> u.ftbType();
            case Reward.TableReward t -> t.kind().ftbType();
            case Reward.StageReward st -> "gamestage";
            default -> r.type();
        };
        Map<String, Object> m = original != null && type.equals(str(original, "type", "")) ? copy(original) : new LinkedHashMap<>();
        m.put("id", r.id());
        m.put("type", type);
        m.remove("title");
        switch (r) {
            case Reward.ItemReward item -> {
                // FTB sometimes puts the amount on the reward ("count: 4") with a stack of 1; keep whichever form the file used
                boolean countField = item.amount() > 99 || (m.containsKey("count") && item.amount() > 1);
                m.put("item", itemMap(m.get("item"), item.item(), countField ? 1 : item.amount(), ops));
                if (countField) m.put("count", item.amount());
                else m.remove("count");
            }
            case Reward.XpReward xp -> {
                if (xp.levels()) m.put("xp_levels", xp.amount());
                else m.put("xp", xp.amount());
            }
            case Reward.TableReward t -> {
                // FTB stores the table's hex id as a number
                Object old = m.get("table_id");
                if (old instanceof String) m.put("table_id", t.table());
                else {
                    try {
                        m.put("table_id", Long.parseUnsignedLong(t.table(), 16));
                    } catch (NumberFormatException e) {
                        m.put("table_id", t.table());
                    }
                }
            }
            case Reward.ToastReward t -> {
                if (!t.description().isEmpty() || m.containsKey("description")) m.put("description", t.description());
                putIcon(m, t.iconItem(), ops);
            }
            case Reward.StageReward st -> {
                m.put("stage", st.stage());
                flag(m, "remove", st.remove());
            }
            case Reward.CommandReward c -> {
                // Keep the original's slash (or none), and {p} if it used that
                String old = str(m, "command", "/");
                String cmd = old.contains("{p}") && old.replace("{p}", "@p").replaceFirst("^/", "").equals(c.command()) ? old.replaceFirst("^/", "") : c.command();
                m.put("command", (old.startsWith("/") ? "/" : "") + cmd);
                putIcon(m, c.iconItem(), ops);
            }
            default -> {}
        }
        return m;
    }

    // ================================================================ helpers

    /** Writes a true flag, or false only if the file already had it (FTB leaves defaults out). */
    private static void flag(Map<String, Object> m, String key, boolean value) {
        if (value == bool(m, key, false) && m.containsKey(key)) return; // same value: keep how it was written
        if (value) m.put(key, true);
        else if (m.containsKey(key)) m.put(key, false);
    }

    /**
     * The item data to write. While it's still the same item without new components, the original
     * data is kept (it may have components that can't be read here, or no count), with the count updated.
     */
    private static Object itemMap(Object original, ItemStack stack, int count, DynamicOps<Tag> ops) {
        Map<String, Object> orig = map(original);
        if (stack.is(net.succ.succsquests.ModItems.LOOT_CRATE.get())) {
            // Written as FTB's crate item, so FTB Quests reads it too
            String crateId = net.succ.succsquests.LootCrateItem.crateId(stack);
            if (FTB_CRATE.equals(str(orig, "id", "")) && crateId.equals(str(map(orig.get("components")), FTB_CRATE_KEY, ""))) {
                Map<String, Object> kept = copy(orig);
                if (count != 1 || kept.containsKey("count")) kept.put("count", count);
                return kept;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            Map<String, Object> components = new LinkedHashMap<>();
            components.put(FTB_CRATE_KEY, crateId);
            m.put("components", components);
            m.put("count", count);
            m.put("id", FTB_CRATE);
            return m;
        }
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        boolean same = id.equals(str(orig, "id", "")) && (stack.getComponentsPatch().isEmpty() || sameStack(orig, stack, ops));
        if (same) {
            Map<String, Object> kept = copy(orig);
            if (count != 1 || kept.containsKey("count")) kept.put("count", count);
            return kept;
        }
        return Snbt.fromTag(ItemStack.CODEC.encodeStart(ops, stack.copyWithCount(count)).getOrThrow());
    }

    /** True if the original item data reads as the same item with the same components. */
    private static boolean sameStack(Map<String, Object> orig, ItemStack stack, DynamicOps<Tag> ops) {
        Map<String, Object> m = new HashMap<>(orig);
        m.put("count", 1);
        return ItemStack.CODEC.parse(ops, Snbt.toTag(m)).result().map(o -> ItemStack.isSameItemSameComponents(o, stack)).orElse(false);
    }

    private static void putIcon(Map<String, Object> m, Optional<ItemStack> icon, DynamicOps<Tag> ops) {
        if (icon.isPresent() && !icon.get().isEmpty()) {
            m.put("icon", itemMap(m.get("icon"), icon.get(), 1, ops));
        } else if (map(m.get("icon")).isEmpty() || ResourceLocation.tryParse(str(map(m.get("icon")), "id", "")) == null
                || BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(str(map(m.get("icon")), "id", ""))).isPresent()) {
            // No icon set: drop it, unless it's an item from a mod that isn't installed (then keep it for FTB)
            m.remove("icon");
        }
    }

    static Quest.Shape shape(String ftb) {
        return Quest.Shape.byKey(ftb);
    }

    private static String safeFileName(String id) {
        return id.replaceAll("[^A-Za-z0-9_\\-]", "_");
    }

    private static Map<String, Object> readFile(Path file) throws IOException {
        return map(Snbt.parse(Files.readString(file, StandardCharsets.UTF_8)));
    }

    private static void writeFile(Path file, Map<String, Object> value) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, Snbt.write(value), StandardCharsets.UTF_8);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** A deep copy, so saving never changes the remembered originals. */
    @SuppressWarnings("unchecked")
    private static <T> T deepCopy(T value) {
        // Keeps the one-line markers (Inline, InlineList) so formatting survives
        if (value instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            ((Map<String, Object>) m).forEach((k, v) -> out.put(k, deepCopy(v)));
            return (T) (m instanceof Snbt.Inline ? new Snbt.Inline(out) : out);
        }
        if (value instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            for (Object o : l) out.add(deepCopy(o));
            return (T) (l instanceof Snbt.InlineList ? new Snbt.InlineList(out) : out);
        }
        return value;
    }

    private static Map<String, Object> copy(Map<String, Object> m) {
        return m == null ? new LinkedHashMap<>() : deepCopy(m);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> map(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    static List<Object> list(Object o) {
        if (o instanceof List<?> l) return new ArrayList<>(l);
        return o == null ? List.of() : List.of(o);
    }

    static String str(Map<String, Object> m, String key, String fallback) {
        Object o = m.get(key);
        return o == null ? fallback : String.valueOf(o);
    }

    static double num(Map<String, Object> m, String key, double fallback) {
        return m.get(key) instanceof Number n ? n.doubleValue() : fallback;
    }

    static boolean bool(Map<String, Object> m, String key, boolean fallback) {
        Object v = m.get(key);
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0; // 1b / 0b
        return fallback;
    }

    static Optional<Integer> optInt(Map<String, Object> m, String key) {
        return m.get(key) instanceof Number n ? Optional.of(n.intValue()) : Optional.empty();
    }
}
