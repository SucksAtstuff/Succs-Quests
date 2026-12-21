package net.succ.succsquests.quest;

import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;


/**
 * Text written by quest makers, as FTB Quests reads it: plain text with {@code &} codes
 * ({@code &a} green, {@code &l} bold, {@code &r} reset..., {@code &#FF8800} for any color), or a
 * JSON text component like {@code [{"text": "Hi", "color": "#55FFFF"}]}, which can also have hover
 * text and click actions. Write {@code \&} for a plain ampersand.
 */
public final class QuestText {
    private QuestText() {}

    public static Component of(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        String t = text.trim();
        if ((t.startsWith("[") && t.endsWith("]")) || (t.startsWith("{") && t.endsWith("}") && t.contains("\"text\""))) {
            try {
                Component json = Component.Serializer.fromJson(t, RegistryAccess.EMPTY);
                if (json != null) return json;
            } catch (RuntimeException ignored) {
                // Not JSON after all: show it as written
            }
        }
        return codes(text);
    }

    /** Builds a component from & (or §) codes, one styled piece per run of text. */
    private static Component codes(String text) {
        MutableComponent out = Component.empty();
        Style style = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length() && text.charAt(i + 1) == '&') {
                run.append('&');
                i++;
                continue;
            }
            if ((c == '&' || c == '§') && i + 1 < text.length()) {
                char code = text.charAt(i + 1);
                // &#RRGGBB: any color
                if (code == '#' && i + 8 <= text.length() && text.substring(i + 2, i + 8).matches("[0-9A-Fa-f]{6}")) {
                    flush(out, run, style);
                    style = Style.EMPTY.withColor(TextColor.fromRgb(Integer.parseInt(text.substring(i + 2, i + 8), 16)));
                    i += 7;
                    continue;
                }
                ChatFormatting f = ChatFormatting.getByCode(Character.toLowerCase(code));
                if (f != null) {
                    flush(out, run, style);
                    // Like Minecraft: a color resets the formatting, &r resets everything
                    style = f == ChatFormatting.RESET ? Style.EMPTY : f.isColor() ? Style.EMPTY.withColor(f) : style.applyFormat(f);
                    i++;
                    continue;
                }
            }
            run.append(c);
        }
        flush(out, run, style);
        return out;
    }

    private static void flush(MutableComponent out, StringBuilder run, Style style) {
        if (run.isEmpty()) return;
        out.append(Component.literal(run.toString()).setStyle(style));
        run.setLength(0);
    }

    /** Without any formatting, e.g. for menus and narrow places. */
    public static String plain(String text) {
        return ChatFormatting.stripFormatting(of(text).getString());
    }
}
