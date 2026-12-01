package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.CreateResult;
import io.github.obedsource.dontsplash.api.MatchSettings;
import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Items;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Creating a match: map, player count (at least one), difficulty, public or private, and whether
 * only the first finisher or everybody who finishes wins. The time limit is the server's and is
 * not shown here.
 */
public final class CreateMenu extends Menu {
    String arena;
    int players;
    String difficulty;
    boolean open = true;
    boolean many = true;

    public CreateMenu(DontSplash plugin, Player viewer) {
        super(plugin, viewer);
        Settings s = plugin.settings();
        List<Arena> maps = plugin.arenas().playable();
        arena = maps.isEmpty() ? null : maps.get(0).id();
        players = s.defaultMaxPlayers;
        difficulty = s.defaultDifficulty;
    }

    @Override
    protected Component title() {
        return text("menus.create.title");
    }

    @Override
    protected int rows() {
        return plugin.settings().menus.get().getInt("create.rows", 3);
    }

    @Override
    protected void draw() {
        Settings s = plugin.settings();
        Arena a = plugin.arenas().get(arena);
        if (a == null || !a.playable()) {
            List<Arena> maps = plugin.arenas().playable();
            a = maps.isEmpty() ? null : maps.get(0);
            arena = a == null ? null : a.id();
        }
        String p = "create.slots.";
        if (a == null) {
            set(slot(p + "map", 10), item(org.bukkit.Material.BARRIER, "menus.create.no-map.name", "menus.create.no-map.lore"), null);
        } else {
            set(slot(p + "map", 10), item(a.icon(), "menus.create.map.name", "menus.create.map.lore",
                    "map", a.displayName(), "description", a.description(), "levels", a.levelCount()), c -> new MapsMenu(plugin, viewer, this).open());
        }
        ItemStack head = item(material("create.materials.players", "PLAYER_HEAD"), "menus.create.players.name", "menus.create.players.lore",
                "players", players, "limit", s.maxPlayersLimit);
        head.setAmount(Math.max(1, Math.min(64, players)));
        set(slot(p + "players", 11), head, this::changePlayers);
        Settings.Difficulty d = s.difficulty(difficulty);
        List<String> names = new ArrayList<>();
        for (String id : s.difficulties.keySet()) {
            String n = lang().format("difficulty." + id);
            names.add(id.equals(difficulty) ? "&f» " + n : "&8" + Text_strip(n));
        }
        set(slot(p + "difficulty", 12), item(d.icon(), "menus.create.difficulty.name", "menus.create.difficulty.lore",
                "difficulty", lang().format("difficulty." + d.id()), "list", String.join("&7, ", names)), c -> cycleDifficulty(c));
        set(slot(p + "privacy", 14), item(material(open ? "create.materials.public" : "create.materials.private", open ? "LIME_DYE" : "GRAY_DYE"),
                open ? "menus.create.public.name" : "menus.create.private.name", open ? "menus.create.public.lore" : "menus.create.private.lore"), c -> {
            open = !open;
            redraw();
        });
        set(slot(p + "winners", 15), item(material(many ? "create.materials.winners-many" : "create.materials.winners-one", many ? "GOLD_BLOCK" : "GOLD_INGOT"),
                many ? "menus.create.winners-many.name" : "menus.create.winners-one.name",
                many ? "menus.create.winners-many.lore" : "menus.create.winners-one.lore"), c -> {
            many = !many;
            redraw();
        });
        if (a != null) {
            set(slot(p + "confirm", 16), Items.glow(item(material("create.materials.confirm", "LIME_CONCRETE"), "menus.create.confirm.name", "menus.create.confirm.lore",
                    "map", a.displayName(), "players", players, "difficulty", lang().format("difficulty." + d.id()),
                    "privacy", lang().format(open ? "match.public" : "match.private")), true), c -> confirm());
        }
        set(slot(p + "close", 22), item(material("create.materials.close", "BARRIER"), "menus.close.name", null), c -> close());
    }

    private static String Text_strip(String s) {
        return s.replaceAll("&[0-9a-fk-orA-FK-OR]", "").replaceAll("&#[0-9a-fA-F]{6}", "").replaceAll("<[^>]+>", "");
    }

    private void changePlayers(ClickType c) {
        int step = c.isShiftClick() ? 5 : 1;
        int limit = plugin.settings().maxPlayersLimit;
        players += c.isRightClick() ? -step : step;
        players = Math.max(1, Math.min(limit, players));
        redraw();
    }

    private void cycleDifficulty(ClickType c) {
        List<String> ids = new ArrayList<>(plugin.settings().difficulties.keySet());
        int i = ids.indexOf(difficulty);
        i = Math.floorMod(i + (c.isRightClick() ? -1 : 1), ids.size());
        difficulty = ids.get(i);
        redraw();
    }

    private void confirm() {
        close();
        CreateResult r = plugin.matches().create(viewer, new MatchSettings(arena, players, difficulty, open, many));
        if (r != CreateResult.CREATED) {
            deny();
            Fx.msg(viewer, "match.create-result." + r.name().toLowerCase());
        }
    }
}
