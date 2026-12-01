package io.github.obedsource.dontsplash.lobby;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.LeaveReason;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.concurrent.TimeUnit;

/**
 * Join: vanilla message removed, player reset and sent to the lobby, custom message shown only to
 * lobby players. Quit: out of any match or setup, custom message to lobby players only.
 */
public final class ConnectionListener implements Listener {
    private final DontSplash plugin;

    public ConnectionListener(DontSplash plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent ev) {
        ev.joinMessage(null);
        Player p = ev.getPlayer();
        Session s = plugin.sessions().get(p);
        s.state(PlayerState.LOBBY);
        // NukyCore sends a resource pack shortly after joining: greet once it is loaded
        io.github.obedsource.nukycore.NukyCore core = io.github.obedsource.nukycore.NukyCore.get();
        s.awaitingPack = core != null && core.packs().current() != null;
        if (s.awaitingPack) Sched.entityLater(p, () -> plugin.lobby().greet(p), 20L * 45);   // never stuck without a welcome
        plugin.lobby().send(p, true);
        plugin.tab().update(p);
        plugin.sidebar().create(p);
        plugin.stats().load(p.getUniqueId(), p.getName())
                .completeOnTimeout(false, 5, TimeUnit.SECONDS)
                .thenAccept(first -> Sched.global(() -> {
                    if (!p.isOnline()) return;
                    announce(p, Boolean.TRUE.equals(first) ? "join.first-join-format" : "join.format", "join.enabled");
                    plugin.cosmetics().apply(p);
                }));
    }

    /** The pack loaded, was declined or failed: the loading screen is gone, now the welcome can be seen. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPack(org.bukkit.event.player.PlayerResourcePackStatusEvent ev) {
        switch (ev.getStatus()) {
            case ACCEPTED, DOWNLOADED -> {
            }
            default -> {
                Player p = ev.getPlayer();
                Sched.entityLater(p, () -> plugin.lobby().greet(p), 10L);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent ev) {
        ev.quitMessage(null);
        Player p = ev.getPlayer();
        Session s = plugin.sessions().get(p);
        boolean wasLobby = s.state() == PlayerState.LOBBY;
        if (wasLobby) announce(p, "leave.format", "leave.enabled");
        leaveEverything(p, s);
        plugin.sidebar().remove(p);
        plugin.cosmetics().forget(p);
        plugin.protection().forget(p.getUniqueId());
        plugin.stats().unload(p.getUniqueId());
        plugin.rewards().forget(p.getUniqueId());
        plugin.shop().forget(p.getUniqueId());
        plugin.displays().forget(p.getUniqueId());
        plugin.sessions().remove(p.getUniqueId());
        // the player file is not worth anything: leave it clean (no items saved even if the server writes it)
        p.getInventory().clear();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent ev) {
        // quit follows and does the work
    }

    private void leaveEverything(Player p, Session s) {
        Match m = s.match();
        if (m != null) m.remove(p, LeaveReason.QUIT, false);
        if (s.state() == PlayerState.SETUP) plugin.setup().quit(p);
    }

    /** Join / leave line to the players in the lobby (never to players in a match). */
    private void announce(Player p, String formatKey, String enabledKey) {
        if (!plugin.settings().joinMessages || !plugin.settings().chat.get().getBoolean(enabledKey, true)) return;
        String raw = plugin.settings().chat.get().getString(formatKey, "");
        if (raw == null || raw.isBlank()) return;
        Component line = Text.parse(plugin.placeholders().apply(p, raw));
        for (Player o : Bukkit.getOnlinePlayers()) {
            Session os = plugin.sessions().get(o.getUniqueId());
            if (os == null || os.state() != PlayerState.LOBBY) continue;
            if (o == p && formatKey.startsWith("join")) {
                // still behind the pack loading screen: shown with the welcome
                if (!os.greeted()) {
                    os.pendingJoinLine = line;
                    continue;
                }
            }
            Sched.entity(o, () -> o.sendMessage(line));
        }
        Bukkit.getConsoleSender().sendMessage(line);
    }
}
