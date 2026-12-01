package io.github.obedsource.dontsplash.config;

import io.github.obedsource.dontsplash.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Messages from lang/&lt;language&gt;.yml. English and Spanish ship with the plugin; any other file
 * dropped in the lang folder can be selected. Keys missing in the chosen file fall back to English.
 */
public final class Lang {
    private final YamlFile file;
    private final YamlFile english;

    public Lang(JavaPlugin plugin, String language) {
        // both bundled files are always written (and updated) so the owner can edit either
        this.english = new YamlFile(plugin, "lang/en.yml", true).load();
        YamlFile es = new YamlFile(plugin, "lang/es.yml", true).load();
        String lang = language == null ? "en" : language.toLowerCase();
        if (lang.equals("en")) file = english;
        else if (lang.equals("es")) file = es;
        else {
            YamlFile custom = new YamlFile(plugin, "lang/" + lang + ".yml", false).load();
            if (custom.get().getKeys(false).isEmpty()) {
                plugin.getLogger().warning("lang/" + lang + ".yml not found or empty, using English");
                file = english;
            } else {
                file = custom;
            }
        }
    }

    public String raw(String key) {
        YamlConfiguration y = file.get();
        String s = y.getString(key);
        if (s == null) s = english.get().getString(key);
        if (s == null && english.defaults() != null) s = english.defaults().getString(key);
        return s == null ? key : s.replace("%prefix%", prefix());
    }

    private String prefix() {
        String p = file.get().getString("prefix");
        if (p == null) p = english.get().getString("prefix", "");
        return p;
    }

    public List<String> list(String key) {
        List<String> l = file.get().getStringList(key);
        if (l.isEmpty() && !file.get().contains(key)) l = english.get().getStringList(key);
        if (l.isEmpty() && english.defaults() != null && !english.get().contains(key)) l = english.defaults().getStringList(key);
        List<String> out = new ArrayList<>(l.size());
        for (String s : l) out.add(s.replace("%prefix%", prefix()));
        return out;
    }

    public boolean has(String key) {
        return file.get().contains(key) || english.get().contains(key);
    }

    /** Text with %name% replacements: pairs of name, value. */
    public String format(String key, Object... kv) {
        return fill(raw(key), kv);
    }

    public List<String> formatList(String key, Object... kv) {
        List<String> l = list(key);
        List<String> out = new ArrayList<>(l.size());
        for (String s : l) out.add(fill(s, kv));
        return out;
    }

    public Component get(String key, Object... kv) {
        return Text.parse(format(key, kv));
    }

    /** Sends the message unless it was left empty in the file (empty = disabled). */
    public void send(CommandSender to, String key, Object... kv) {
        String s = format(key, kv);
        if (s.isBlank()) return;
        to.sendMessage(Text.parse(s));
    }

    public static String fill(String s, Object... kv) {
        if (s == null) return "";
        for (int i = 0; i + 1 < kv.length; i += 2) {
            s = s.replace("%" + kv[i] + "%", String.valueOf(kv[i + 1]));
        }
        return s;
    }
}
