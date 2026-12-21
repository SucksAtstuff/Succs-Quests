package net.succ.succsquests.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.neoforged.fml.loading.FMLPaths;
import net.succ.succsquests.SuccsQuests;
import net.succ.succsquests.data.ftb.FtbFormat;
import net.succ.succsquests.quest.Chapter;
import net.succ.succsquests.quest.QuestBook;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The quest book on disk, in config/succsquests, in FTB Quests' file format (see {@link FtbFormat}),
 * so chapter files can be copied to and from config/ftbquests/quests.
 * <p>
 * Older versions of Succs Quests saved JSON (book.json + chapters/*.json); such a book is read once
 * and converted, and the JSON files are moved to old_json/.
 */
public final class QuestFiles {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private QuestFiles() {}

    public static Path dir() {
        return FMLPaths.CONFIGDIR.get().resolve(SuccsQuests.MODID);
    }

    private static Path chaptersDir() {
        return dir().resolve("chapters");
    }

    /** What the current book was read from, so saving keeps everything Succs Quests doesn't use. */
    private static FtbFormat.Raw raw = new FtbFormat.Raw();

    public static FtbFormat.Raw raw() {
        return raw;
    }

    public static QuestBook load(HolderLookup.Provider registries) {
        try {
            if (FtbFormat.exists(dir())) {
                FtbFormat.Loaded loaded = FtbFormat.read(dir(), registries);
                raw = loaded.raw();
                return loaded.book();
            }
            raw = new FtbFormat.Raw();
            if (Files.exists(dir().resolve("book.json"))) {
                QuestBook old = loadJson(registries);
                save(old, registries);
                moveOldJson();
                SuccsQuests.LOGGER.info("Converted the quest book in {} to the FTB Quests file format (old files in old_json/)", dir());
                return old;
            }
            QuestBook example = ExampleBook.create();
            save(example, registries);
            SuccsQuests.LOGGER.info("Created an example quest book in {}", dir());
            return example;
        } catch (IOException | RuntimeException e) {
            SuccsQuests.LOGGER.error("Couldn't load the quest book from {}", dir(), e);
            return QuestBook.EMPTY;
        }
    }

    /** Writes the book in FTB Quests' format, keeping everything it was read with. */
    public static void save(QuestBook book, HolderLookup.Provider registries) throws IOException {
        FtbFormat.write(book, raw, dir(), registries);
    }

    /** Adds another book's raw data (after an import), so it's kept when saving. */
    public static void mergeRaw(FtbFormat.Raw other) {
        raw.merge(other);
    }

    private static void moveOldJson() throws IOException {
        Path old = dir().resolve("old_json");
        Files.createDirectories(old.resolve("chapters"));
        Files.move(dir().resolve("book.json"), old.resolve("book.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        try (Stream<Path> files = Files.list(chaptersDir())) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                Files.move(file, old.resolve("chapters").resolve(file.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /** Reads the old JSON format. */
    private static QuestBook loadJson(HolderLookup.Provider registries) throws IOException {
        DynamicOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        Path bookFile = dir().resolve("book.json");
        {
            if (!Files.exists(bookFile)) {
                QuestBook example = ExampleBook.create();
                save(example, registries);
                SuccsQuests.LOGGER.info("Created an example quest book in {}", dir());
                return example;
            }
            JsonObject book = read(bookFile).getAsJsonObject();
            String title = book.has("title") ? book.get("title").getAsString() : "Quests";
            List<String> order = new ArrayList<>();
            if (book.has("chapters")) book.getAsJsonArray("chapters").forEach(e -> order.add(e.getAsString()));

            // Load every chapter file; ones not in book.json go at the end
            Map<String, Chapter> byFileId = new LinkedHashMap<>();
            Set<String> needsSave = new HashSet<>();
            if (Files.isDirectory(chaptersDir())) {
                try (Stream<Path> files = Files.list(chaptersDir())) {
                    for (Path file : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                        JsonElement json = read(file);
                        Chapter chapter = Chapter.CODEC.parse(ops, json)
                                .resultOrPartial(err -> SuccsQuests.LOGGER.error("Problem in {}: {}", file, err)).orElse(null);
                        if (chapter == null) continue;
                        String fileId = file.getFileName().toString().replaceFirst("\\.json$", "");
                        if (hasMissingIds(json)) needsSave.add(chapter.id());
                        byFileId.put(fileId, chapter);
                    }
                }
            }
            List<Chapter> chapters = new ArrayList<>();
            for (String id : order) {
                Chapter c = byFileId.remove(id);
                if (c != null) chapters.add(c);
            }
            chapters.addAll(byFileId.values());
            return new QuestBook(title, chapters);
        }
    }

    /** Writes the whole book as JSON (the old format; only kept for reference). */
    static void saveJson(QuestBook book, HolderLookup.Provider registries) throws IOException {
        DynamicOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        Files.createDirectories(chaptersDir());
        JsonObject bookJson = new JsonObject();
        bookJson.addProperty("title", book.title());
        JsonArray order = new JsonArray();
        Set<String> written = new HashSet<>();
        for (Chapter chapter : book.chapters()) {
            order.add(chapter.id());
            JsonElement json = Chapter.CODEC.encodeStart(ops, chapter).getOrThrow();
            write(chaptersDir().resolve(chapter.id() + ".json"), json);
            written.add(chapter.id() + ".json");
        }
        bookJson.add("chapters", order);
        write(dir().resolve("book.json"), bookJson);
        try (Stream<Path> files = Files.list(chaptersDir())) {
            for (Path file : files.toList()) {
                if (file.toString().endsWith(".json") && !written.contains(file.getFileName().toString())) Files.delete(file);
            }
        }
    }

    /** True if the chapter, or one of its quests, tasks or rewards, has no "id". */
    private static boolean hasMissingIds(JsonElement chapter) {
        if (!chapter.isJsonObject()) return false;
        JsonObject c = chapter.getAsJsonObject();
        if (!c.has("id")) return true;
        if (!c.has("quests")) return false;
        for (JsonElement q : c.getAsJsonArray("quests")) {
            JsonObject quest = q.getAsJsonObject();
            if (!quest.has("id")) return true;
            for (String list : new String[]{"tasks", "rewards"}) {
                if (quest.has(list)) for (JsonElement e : quest.getAsJsonArray(list)) if (!e.getAsJsonObject().has("id")) return true;
            }
        }
        return false;
    }

    private static JsonElement read(Path file) throws IOException {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r);
        }
    }

    /** Keys that read best first when editing a file by hand; the rest keep their order. */
    private static final List<String> KEY_ORDER = List.of("id", "type", "title", "description", "x", "y", "icon", "dependencies",
            "tasks", "rewards", "quests");

    private static JsonElement ordered(JsonElement json) {
        if (json.isJsonArray()) {
            JsonArray out = new JsonArray();
            json.getAsJsonArray().forEach(e -> out.add(ordered(e)));
            return out;
        }
        if (!json.isJsonObject()) return json;
        JsonObject in = json.getAsJsonObject(), out = new JsonObject();
        for (String key : KEY_ORDER) if (in.has(key)) out.add(key, ordered(in.get(key)));
        for (var e : in.entrySet()) if (!out.has(e.getKey())) out.add(e.getKey(), ordered(e.getValue()));
        return out;
    }

    private static void write(Path file, JsonElement json) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
            GSON.toJson(ordered(json), w);
        }
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }
}
