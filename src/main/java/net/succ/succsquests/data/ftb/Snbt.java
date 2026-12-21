package net.succ.succsquests.data.ftb;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A forgiving SNBT reader for FTB Quests files, which put entries on separate lines without commas
 * and use unquoted keys like {@code quest.0A1B.title}. Produces plain Java values: Map, List,
 * String, Boolean, Long/Integer/Short/Byte/Double/Float.
 */
public final class Snbt {
    private final String s;
    private int i;

    private Snbt(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        Snbt p = new Snbt(text);
        p.skip();
        Object value = p.value();
        p.skip();
        return value;
    }

    // ---------------------------------------------------------------- parsing

    /** Skips whitespace, commas and // comments between values. */
    private void skip() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || c == ',') i++;
            else if (c == '/' && i + 1 < s.length() && s.charAt(i + 1) == '/') {
                while (i < s.length() && s.charAt(i) != '\n') i++;
            } else break;
        }
    }

    private IllegalArgumentException error(String what) {
        int line = 1;
        for (int k = 0; k < Math.min(i, s.length()); k++) if (s.charAt(k) == '\n') line++;
        return new IllegalArgumentException(what + " at line " + line);
    }

    private Object value() {
        if (i >= s.length()) throw error("Unexpected end of file");
        char c = s.charAt(i);
        if (c == '{') return compound();
        if (c == '[') return list();
        if (c == '"' || c == '\'') return quoted();
        return scalar(unquoted());
    }

    /** True if the text from start to here has no line break: the value was written on one line. */
    private boolean oneLine(int start) {
        int newline = s.indexOf('\n', start);
        return newline < 0 || newline >= i;
    }

    private Map<String, Object> compound() {
        int start = i;
        i++; // {
        Map<String, Object> map = new LinkedHashMap<>();
        while (true) {
            skip();
            if (i >= s.length()) throw error("Missing }");
            if (s.charAt(i) == '}') {
                i++;
                return !map.isEmpty() && oneLine(start) ? new Inline(map) : map;
            }
            String key = s.charAt(i) == '"' || s.charAt(i) == '\'' ? quoted() : unquoted();
            skip();
            if (i >= s.length() || s.charAt(i) != ':') throw error("Expected : after " + key);
            i++;
            skip();
            map.put(key, value());
        }
    }

    private Object list() {
        int start = i;
        i++; // [
        // Typed arrays: [I; 1, 2], [L; ...], [B; ...]
        char typed = 0;
        if (i + 1 < s.length() && "IBL".indexOf(s.charAt(i)) >= 0 && s.charAt(i + 1) == ';') {
            typed = s.charAt(i);
            i += 2;
        }
        List<Object> list = new ArrayList<>();
        while (true) {
            skip();
            if (i >= s.length()) throw error("Missing ]");
            if (s.charAt(i) == ']') {
                i++;
                if (typed != 0) return new TypedArray(typed, list, oneLine(start));
                return list.size() > 1 && oneLine(start) ? new InlineList(list) : list;
            }
            list.add(value());
        }
    }

    private String quoted() {
        char quote = s.charAt(i++);
        StringBuilder out = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '\\' && i < s.length()) {
                char e = s.charAt(i++);
                switch (e) {
                    case 'n' -> out.append('\n');
                    case 't' -> out.append('\t');
                    default -> out.append(e);
                }
            } else if (c == quote) {
                return out.toString();
            } else {
                out.append(c);
            }
        }
        throw error("Unclosed string");
    }

    private String unquoted() {
        int start = i;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || c == ',' || c == ':' || c == '}' || c == ']' || c == '{' || c == '[') break;
            i++;
        }
        if (start == i) throw error("Unexpected '" + s.charAt(i) + "'");
        return s.substring(start, i);
    }

    private static Object scalar(String token) {
        if (token.isEmpty()) return token;
        if (token.equals("true")) return true;
        if (token.equals("false")) return false;
        try {
            char last = Character.toLowerCase(token.charAt(token.length() - 1));
            String n = token.substring(0, token.length() - 1);
            switch (last) {
                case 'l': return Long.parseLong(n);
                case 'b': return Byte.parseByte(n);
                case 's': return Short.parseShort(n);
                case 'f': return Float.parseFloat(n);
                case 'd': return Double.parseDouble(n);
                default:
                    if (token.contains(".") || token.contains("e") || token.contains("E")) return Double.parseDouble(token);
                    long v = Long.parseLong(token);
                    return v >= Integer.MIN_VALUE && v <= Integer.MAX_VALUE ? (Object) (int) v : (Object) v;
            }
        } catch (NumberFormatException e) {
            return token;
        }
    }

    // ---------------------------------------------------------------- writing

    /** Writes values the way FTB Quests does: tabs, one entry per line, sorted keys, typed numbers (1.5d, 16L). */
    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(out, value, 0);
        out.append('\n');
        return out.toString();
    }

    /** A typed array like {@code [I; 1, 2, 3]} (UUIDs in item components), kept so it's written back the same way. */
    public record TypedArray(char type, List<Object> values, boolean oneLine) {
        public TypedArray(char type, List<Object> values) {
            this(type, values, false);
        }
    }

    /** A list that was written on one line in the file, so it's written back on one line. */
    public static final class InlineList extends ArrayList<Object> {
        public InlineList(List<?> values) {
            super(values);
        }
    }

    /** A compound written on one line, like FTB Quests writes task items: {@code { count: 1, id: "minecraft:stone" }}. */
    public static final class Inline extends LinkedHashMap<String, Object> {
        public Inline(Map<String, Object> m) {
            super(m);
        }
    }

    private static final java.util.regex.Pattern PLAIN_KEY = java.util.regex.Pattern.compile("[A-Za-z0-9._+\\-]+");

    @SuppressWarnings("unchecked")
    private static void write(StringBuilder out, Object value, int indent) {
        switch (value) {
            case TypedArray a when a.oneLine() -> {
                out.append('[').append(a.type()).append(';');
                for (int k = 0; k < a.values().size(); k++) {
                    if (k > 0) out.append(", ");
                    write(out, a.values().get(k), indent);
                }
                out.append(']');
            }
            case TypedArray a -> {
                out.append('[').append(a.type()).append(";\n");
                for (Object o : a.values()) {
                    tabs(out, indent + 1);
                    write(out, o, indent + 1);
                    out.append('\n');
                }
                tabs(out, indent);
                out.append(']');
            }
            case Inline m when m.isEmpty() -> out.append("{ }");
            case Inline m -> {
                List<String> keys = new ArrayList<>(m.keySet());
                keys.sort(null);
                out.append("{ ");
                for (int k = 0; k < keys.size(); k++) {
                    if (k > 0) out.append(", ");
                    String key = keys.get(k);
                    out.append(PLAIN_KEY.matcher(key).matches() ? key : quote(key)).append(": ");
                    writeInline(out, m.get(key), indent);
                }
                out.append(" }");
            }
            case Map<?, ?> m -> {
                if (m.isEmpty()) {
                    out.append("{ }");
                    return;
                }
                out.append("{\n");
                List<String> keys = new ArrayList<>((java.util.Set<String>) m.keySet());
                keys.sort(null);
                for (String key : keys) {
                    tabs(out, indent + 1);
                    out.append(PLAIN_KEY.matcher(key).matches() ? key : quote(key)).append(": ");
                    write(out, m.get(key), indent + 1);
                    out.append('\n');
                }
                tabs(out, indent);
                out.append('}');
            }
            case InlineList l -> writeInline(out, l, indent);
            case List<?> l -> {
                if (l.isEmpty()) {
                    out.append("[ ]");
                    return;
                }
                boolean simple = l.stream().allMatch(o -> !(o instanceof Map<?, ?>) && !(o instanceof List<?>));
                if (simple && l.size() == 1) {
                    out.append('[');
                    write(out, l.getFirst(), indent);
                    out.append(']');
                    return;
                }
                // A single compound: [{ ... }] like FTB Quests
                if (l.size() == 1 && l.getFirst() instanceof Map<?, ?> only && !(only instanceof Inline) && !only.isEmpty()) {
                    StringBuilder inner = new StringBuilder();
                    write(inner, only, indent);
                    out.append('[').append(inner).append(']');
                    return;
                }
                out.append("[\n");
                for (Object o : l) {
                    tabs(out, indent + 1);
                    write(out, o, indent + 1);
                    out.append('\n');
                }
                tabs(out, indent);
                out.append(']');
            }
            case String str -> out.append(quote(str));
            case Boolean b -> out.append(b);
            case Double d -> out.append(d).append('d');
            case Float f -> out.append(f).append('f');
            case Long n -> out.append(n).append('L');
            case Byte n -> out.append(n).append('b');
            case Short n -> out.append(n).append('s');
            case Integer n -> out.append(n);
            case null -> out.append("\"\"");
            default -> out.append(quote(String.valueOf(value)));
        }
    }

    /** Inside a one-line compound everything stays on the line: { a: 1, b: [ { c: 2 }, { c: 3 } ] } */
    @SuppressWarnings("unchecked")
    private static void writeInline(StringBuilder out, Object v, int indent) {
        if (v instanceof Map<?, ?> inner) {
            write(out, inner instanceof Inline ? inner : new Inline((Map<String, Object>) inner), indent);
        } else if (v instanceof List<?> l && l.size() == 1 && l.getFirst() instanceof Map<?, ?>) {
            // FTB writes a one-element list on a line without spaces: [{ a: 1 }]
            out.append('[');
            writeInline(out, l.getFirst(), indent);
            out.append(']');
        } else if (v instanceof List<?> l && !l.isEmpty() && !(v instanceof TypedArray)) {
            out.append("[ ");
            for (int k = 0; k < l.size(); k++) {
                if (k > 0) out.append(", ");
                writeInline(out, l.get(k), indent);
            }
            out.append(" ]");
        } else {
            write(out, v, indent);
        }
    }

    private static void tabs(StringBuilder out, int n) {
        for (int k = 0; k < n; k++) out.append('\t');
    }

    private static String quote(String s) {
        return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + '"';
    }

    /** NBT to plain values (the opposite of toTag), e.g. to write an encoded item stack. */
    public static Object fromTag(Tag tag) {
        return switch (tag) {
            case CompoundTag c -> {
                Map<String, Object> m = new LinkedHashMap<>();
                for (String k : c.getAllKeys()) m.put(k, fromTag(c.get(k)));
                yield m;
            }
            case net.minecraft.nbt.IntArrayTag a -> {
                List<Object> out = new ArrayList<>();
                for (int v : a.getAsIntArray()) out.add(v);
                yield new TypedArray('I', out);
            }
            case net.minecraft.nbt.CollectionTag<?> l -> {
                List<Object> out = new ArrayList<>();
                for (Object o : l) out.add(fromTag((Tag) o));
                yield out;
            }
            case ByteTag b -> b.getAsByte();
            case ShortTag sh -> sh.getAsShort();
            case IntTag n -> n.getAsInt();
            case LongTag n -> n.getAsLong();
            case FloatTag f -> f.getAsFloat();
            case DoubleTag d -> d.getAsDouble();
            default -> tag.getAsString();
        };
    }

    // ---------------------------------------------------------------- conversion

    /** Turns parsed values into NBT, e.g. to decode an item stack with Minecraft's codecs. */
    @SuppressWarnings("unchecked")
    public static Tag toTag(Object value) {
        return switch (value) {
            case Map<?, ?> m -> {
                CompoundTag tag = new CompoundTag();
                ((Map<String, Object>) m).forEach((k, v) -> tag.put(k, toTag(v)));
                yield tag;
            }
            case List<?> l -> {
                ListTag tag = new ListTag();
                for (Object o : l) tag.add(toTag(o));
                yield tag;
            }
            case TypedArray a when a.type() == 'I' -> new net.minecraft.nbt.IntArrayTag(a.values().stream().mapToInt(o -> ((Number) o).intValue()).toArray());
            case TypedArray a when a.type() == 'L' -> new net.minecraft.nbt.LongArrayTag(a.values().stream().mapToLong(o -> ((Number) o).longValue()).toArray());
            case TypedArray a -> {
                byte[] bytes = new byte[a.values().size()];
                for (int k = 0; k < bytes.length; k++) bytes[k] = ((Number) a.values().get(k)).byteValue();
                yield new net.minecraft.nbt.ByteArrayTag(bytes);
            }
            case Boolean b -> ByteTag.valueOf(b);
            case Byte b -> ByteTag.valueOf(b);
            case Short sh -> ShortTag.valueOf(sh);
            case Integer n -> IntTag.valueOf(n);
            case Long n -> LongTag.valueOf(n);
            case Float f -> FloatTag.valueOf(f);
            case Double d -> DoubleTag.valueOf(d);
            default -> StringTag.valueOf(String.valueOf(value));
        };
    }
}
