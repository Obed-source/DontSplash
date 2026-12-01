package io.github.obedsource.dontsplash.player;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Who sees whom. Players only see (in the world and in the tab list) the players of their own
 * context: the lobby, their match, or setup. Inside a match the runners never see the
 * eliminated players, while those see everybody. Hiding goes through the server's entity
 * tracker, so a hidden player sends nothing to the others: no body, no sounds, no splashes.
 */
public final class Visibility {
    private final DontSplash plugin;

    public Visibility(DontSplash plugin) {
        this.plugin = plugin;
    }

    public boolean canSee(Player viewer, Player target) {
        if (viewer == target) return true;
        Session sv = plugin.sessions().get(viewer.getUniqueId()), st = plugin.sessions().get(target.getUniqueId());
        if (sv == null || st == null) return true;
        if (!sv.context().equals(st.context())) return false;
        return st.state() != PlayerState.SPECTATING || sv.state() == PlayerState.SPECTATING;
    }

    /** Recomputes everything about this player, both ways. */
    public void refresh(Player p) {
        if (plugin.displays() != null) plugin.displays().refresh(p);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p) continue;
            apply(o, p, canSee(o, p));
            apply(p, o, canSee(p, o));
        }
    }

    public void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }

    private void apply(Player viewer, Player target, boolean show) {
        if (show == viewer.canSee(target)) return;
        Sched.entity(viewer, () -> {
            if (!viewer.isOnline() || !target.isOnline()) return;
            if (show) viewer.showPlayer(plugin, target);
            else viewer.hidePlayer(plugin, target);
        });
    }

    /** Shows everybody to everybody (plugin disable). */
    public void showAll() {
        for (Player a : Bukkit.getOnlinePlayers()) {
            for (Player b : Bukkit.getOnlinePlayers()) {
                if (a != b && !a.canSee(b)) {
                    try {
                        a.showPlayer(plugin, b);
                    } catch (RuntimeException ignored) {
                        // shutting down
                    }
                }
            }
        }
    }
}
