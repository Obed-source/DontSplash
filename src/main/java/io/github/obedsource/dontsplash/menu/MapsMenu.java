package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.util.Items;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Map choice for the creation menu. */
public final class MapsMenu extends Menu {
    private final CreateMenu parent;

    MapsMenu(DontSplash plugin, Player viewer, CreateMenu parent) {
        super(plugin, viewer);
        this.parent = parent;
    }

    @Override
    protected Component title() {
        return text("menus.maps.title");
    }

    @Override
    protected int rows() {
        int n = plugin.arenas().playable().size();
        return Math.max(plugin.settings().menus.get().getInt("maps.rows", 4), Math.min(6, (n + 8) / 9 + 1));
    }

    @Override
    protected void draw() {
        List<Arena> maps = plugin.arenas().playable();
        int max = rows() * 9 - 9;
        for (int i = 0; i < maps.size() && i < max; i++) {
            Arena a = maps.get(i);
            ItemStack it = item(a.icon(), "menus.maps.entry.name", "menus.maps.entry.lore",
                    "map", a.displayName(), "description", a.description(), "levels", a.levelCount());
            if (a.id().equals(parent.arena)) Items.glow(it, true);
            set(i, it, c -> {
                parent.arena = a.id();
                parent.open();
            });
        }
        set(rows() * 9 - 5, item(Material.ARROW, "menus.back.name", null), c -> parent.open());
    }
}
