package io.github.obedsource.dontsplash.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text from the configuration. Both styles work and can be mixed in one file:
 * legacy codes ({@code &a}, {@code &l}, hex {@code &#ff8800}) and MiniMessage tags
 * ({@code <gradient:#00c6ff:#0072ff>}, {@code <click:...>}).
 */
public final class Text {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&').hexColors().build();
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern MM_TAG = Pattern.compile("<(/?[a-z_#!][^<>]*)>");
    private static final String[][] CODES = {
            {"&0", "<black>"}, {"&1", "<dark_blue>"}, {"&2", "<dark_green>"}, {"&3", "<dark_aqua>"},
            {"&4", "<dark_red>"}, {"&5", "<dark_purple>"}, {"&6", "<gold>"}, {"&7", "<gray>"},
            {"&8", "<dark_gray>"}, {"&9", "<blue>"}, {"&a", "<green>"}, {"&b", "<aqua>"},
            {"&c", "<red>"}, {"&d", "<light_purple>"}, {"&e", "<yellow>"}, {"&f", "<white>"},
            {"&k", "<obfuscated>"}, {"&l", "<bold>"}, {"&m", "<strikethrough>"}, {"&n", "<underlined>"},
            {"&o", "<italic>"}, {"&r", "<reset>"}};

    private Text() {
    }

    public static Component parse(String s) {
        if (s == null || s.isEmpty()) return Component.empty();
        if (MM_TAG.matcher(s).find()) {
            try {
                return MM.deserialize(legacyToMini(s));
            } catch (RuntimeException ignored) {
                // not valid MiniMessage: fall back to legacy
            }
        }
        return LEGACY.deserialize(s);
    }

    /** Item names and lore: no forced italics. */
    public static Component item(String s) {
        return parse(s).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static List<Component> lore(List<String> lines) {
        List<Component> out = new ArrayList<>(lines.size());
        for (String l : lines) out.add(item(l));
        return out;
    }

    public static String plain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    public static String legacy(Component c) {
        return LegacyComponentSerializer.legacySection().serialize(c);
    }

    /** Escapes what a player typed so it is shown as is. */
    public static String escape(String raw) {
        return MM.escapeTags(raw).replace("&", "&​");
    }

    private static String legacyToMini(String s) {
        Matcher m = HEX.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) m.appendReplacement(sb, "<#" + m.group(1) + ">");
        m.appendTail(sb);
        String out = sb.toString();
        for (String[] c : CODES) {
            out = out.replace(c[0], c[1]).replace(c[0].toUpperCase(), c[1]);
        }
        return out;
    }

    public static String time(long seconds) {
        seconds = Math.max(0, seconds);
        long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }

    public static String millis(long ms) {
        if (ms <= 0) return "-";
        long s = ms / 1000;
        return time(s) + "." + (ms % 1000) / 100;
    }
}
