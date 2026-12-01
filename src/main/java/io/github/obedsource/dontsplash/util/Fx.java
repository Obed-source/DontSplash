package io.github.obedsource.dontsplash.util;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.config.Lang;
import io.github.obedsource.dontsplash.config.Settings;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.time.Duration;

/** Titles and sounds from effects.yml with texts from the language file. */
public final class Fx {
    private static DontSplash plugin;

    private Fx() {
    }

    public static void init(DontSplash p) {
        plugin = p;
    }

    /** Shows title {@code titles.<key>} if it is enabled in effects.yml. Placeholders: name/value pairs. */
    public static void title(Player p, String key, Object... kv) {
        Settings s = plugin.settings();
        int[] t = s.title(key);
        if (t == null) return;
        Lang lang = s.lang;
        String title = plugin.placeholders().apply(p, lang.format("titles." + key + ".title", kv));
        String sub = plugin.placeholders().apply(p, lang.format("titles." + key + ".subtitle", kv));
        if (title.isBlank() && sub.isBlank()) return;
        Title.Times times = Title.Times.times(Duration.ofMillis(t[0] * 50L), Duration.ofMillis(t[1] * 50L), Duration.ofMillis(t[2] * 50L));
        Component a = Text.parse(title), b = Text.parse(sub);
        Sched.entity(p, () -> p.showTitle(Title.title(a, b, times)));
    }

    public static void sound(Player p, String key) {
        SoundSpec s = plugin.settings().sound(key);
        if (s.none()) return;
        Sched.entity(p, () -> s.play(p));
    }

    public static void sound(Player p, String key, float pitch) {
        SoundSpec s = plugin.settings().sound(key);
        if (s.none()) return;
        SoundSpec q = s.withPitch(pitch);
        Sched.entity(p, () -> q.play(p));
    }

    /** Message from the language file, with this player's placeholders. Empty text = not sent. */
    public static void msg(Player p, String key, Object... kv) {
        String s = plugin.settings().lang.format(key, kv);
        if (s.isBlank()) return;
        p.sendMessage(Text.parse(plugin.placeholders().apply(p, s)));
    }

    public static void actionBar(Player p, String key, Object... kv) {
        String s = plugin.settings().lang.format(key, kv);
        if (s.isBlank()) return;
        Component c = Text.parse(plugin.placeholders().apply(p, s));
        Sched.entity(p, () -> p.sendActionBar(c));
    }
}
