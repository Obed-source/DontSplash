package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.JoinResult;
import io.github.obedsource.dontsplash.api.MatchState;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.Sched;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * Every match, named after its owner ("Obed's Party"): players, map, difficulty, state. A click
 * joins a public match or asks the owner of a private one. Refreshes itself every two seconds.
 */
public final class MatchListMenu extends Menu {
    private int page;
    private boolean ticking;

    public MatchListMenu(DontSplash plugin, Player viewer) {
        super(plugin, viewer);
    }

    @Override
    public void open() {
        super.open();
        if (ticking) return;
        ticking = true;
        Sched.entityTimer(viewer, t -> {
            if (!viewer.isOnline() || viewer.getOpenInventory().getTopInventory().getHolder(false) != this) {
                t.cancel();
                ticking = false;
                return;
            }
            redraw();
        }, 40L, 40L);
    }

    private int perPage() {
        return (rows() - 1) * 9;
    }

    @Override
    protected Component title() {
        int pages = Math.max(1, (plugin.matches().listed().size() + perPage() - 1) / perPage());
        return text("menus.list.title", "page", page + 1, "pages", pages);
    }

    @Override
    protected int rows() {
        return Math.max(2, Math.min(6, plugin.settings().menus.get().getInt("list.rows", 6)));
    }

    @Override
    protected void draw() {
        List<Match> all = plugin.matches().listed();
        int per = perPage();
        int pages = Math.max(1, (all.size() + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));
        if (all.isEmpty()) {
            set(per / 2 - 5 + 9, item(material("list.materials.empty", "STRUCTURE_VOID"), "menus.list.empty.name", "menus.list.empty.lore"), null);
        }
        for (int i = 0; i < per && page * per + i < all.size(); i++) {
            Match m = all.get(page * per + i);
            set(i, entry(m), c -> join(m));
        }
        int base = rows() * 9 - 9;
        if (page > 0) set(slot("list.previous", base), item(material("list.materials.previous", "ARROW"), "menus.list.previous.name", null), c -> {
            page--;
            redraw();
        });
        if (page < pages - 1) set(slot("list.next", base + 8), item(material("list.materials.next", "ARROW"), "menus.list.next.name", null), c -> {
            page++;
            redraw();
        });
        set(slot("list.refresh", base + 4), item(material("list.materials.refresh", "SUNFLOWER"), "menus.list.refresh.name", null), c -> redraw());
        set(slot("list.create", base + 2), item(material("list.materials.create", "NETHER_STAR"), "menus.list.create.name", "menus.list.create.lore"),
                c -> new CreateMenu(plugin, viewer).open());
        set(slot("list.random", base + 6), item(material("list.materials.random", "ENDER_PEARL"), "menus.list.random.name", "menus.list.random.lore"), c -> {
            close();
            JoinResult r = plugin.matches().joinRandom(viewer);
            if (r != JoinResult.JOINED) Fx.msg(viewer, "match.join-result." + r.name().toLowerCase(Locale.ROOT), "match", "");
        });
    }

    private ItemStack entry(Match m) {
        String state = m.state() == MatchState.WAITING
                ? lang().format("match-state.waiting", "current", m.size(), "max", m.maxPlayers())
                : lang().format("match-state." + m.state().name().toLowerCase(Locale.ROOT), "seconds", Math.max(0, m.countdown() + 1));
        String action;
        if (m.has(viewer.getUniqueId())) action = lang().format("menus.list.action.yours");
        else if (m.state() != MatchState.WAITING) action = lang().format("menus.list.action.started");
        else if (m.size() >= m.maxPlayers()) action = lang().format("menus.list.action.full");
        else if (!m.isPublic()) action = lang().format("menus.list.action.request");
        else action = lang().format("menus.list.action.join");
        Object[] kv = {"match", m.name(), "owner", m.ownerName(), "players", m.size(), "max", m.maxPlayers(),
                "map", m.arena().displayName(), "description", m.arena().description(), "levels", m.arena().levelCount(),
                "difficulty", lang().format("difficulty." + m.difficulty().id()),
                "privacy", lang().format(m.isPublic() ? "match.public" : "match.private"), "state", state, "action", action};
        ItemStack it = Items.head(Bukkit.getOfflinePlayer(m.owner()), lang().format("menus.list.entry.name", kv), lang().formatList("menus.list.entry.lore", kv));
        it.setAmount(Math.max(1, Math.min(64, m.size())));
        if (m.has(viewer.getUniqueId())) Items.glow(it, true);
        return it;
    }

    private void join(Match m) {
        if (m.has(viewer.getUniqueId())) return;
        JoinResult r = plugin.matches().join(viewer, m);
        if (r == JoinResult.JOINED) {
            close();
            return;
        }
        deny();
        if (r == JoinResult.REQUESTED) close();
        Fx.msg(viewer, "match.join-result." + r.name().toLowerCase(Locale.ROOT), "match", m.name(), "owner", m.ownerName());
    }
}
