package io.github.obedsource.dontsplash.social;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab list names (prefix, name colour, suffix) and the plain header and footer. Who appears in
 * whose list is decided by {@link io.github.obedsource.dontsplash.player.Visibility}.
 */
public final class TabService {
    private final DontSplash plugin;
    private Component header = Component.empty(), footer = Component.empty();
    private String nameFormat;
    private boolean timer;
    private boolean enabled;

    public TabService(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void load() {
        YamlConfiguration y = plugin.settings().tablist.get();
        enabled = plugin.settings().tablistFeature && y.getBoolean("enabled", true);
        nameFormat = y.getString("name-format", "%prefix%%name_color%%player%%suffix%");
        header = join(y.getStringList("header"));
        footer = join(y.getStringList("footer"));
        if (timer) return;
        timer = true;
        Sched.globalTimer(t -> {
            if (!plugin.isEnabled()) {
                t.cancel();
                return;
            }
            for (Player p : Bukkit.getOnlinePlayers()) update(p);
        }, 40L, 40L);
    }

    private static Component join(List<String> lines) {
        Component c = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) c = c.append(Component.newline());
            c = c.append(Text.parse(lines.get(i)));
        }
        return c;
    }

    public void update(Player p) {
        if (!enabled) return;
        Component name = Text.parse(plugin.placeholders().apply(p, nameFormat));
        Sched.entity(p, () -> {
            p.playerListName(name);
            p.sendPlayerListHeaderAndFooter(header, footer);
        });
    }

    public void reset(Player p) {
        p.playerListName(null);
        p.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
    }
}
