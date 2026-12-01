package io.github.obedsource.dontsplash.player;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Prefix, name colour and suffix groups from tablist.yml (first permission match from the top wins). */
public final class Groups {
    public record Group(String id, String permission, String prefix, String nameColor, String suffix) {
    }

    private static final Group NONE = new Group("none", "", "", "&7", "");
    private final List<Group> groups = new ArrayList<>();

    public Groups(ConfigurationSection s) {
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection g = s.getConfigurationSection(id);
            if (g == null) continue;
            groups.add(new Group(id, g.getString("permission", ""), g.getString("prefix", ""),
                    g.getString("name-color", "&7"), g.getString("suffix", "")));
        }
    }

    public Group of(Player p) {
        if (p == null) return NONE;
        for (Group g : groups) {
            if (g.permission() == null || g.permission().isBlank() || p.hasPermission(g.permission())) return g;
        }
        return NONE;
    }
}
