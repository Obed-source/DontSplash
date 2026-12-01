package io.github.obedsource.dontsplash.lobby;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.PortalCreateEvent;

/** Turns the Nether and the End off (config.yml server.disable-nether / disable-end). */
public final class DimensionBlocker implements Listener {
    private final DontSplash plugin;

    public DimensionBlocker(DontSplash plugin) {
        this.plugin = plugin;
    }

    private boolean blocked(World.Environment env) {
        return (env == World.Environment.NETHER && plugin.settings().disableNether)
                || (env == World.Environment.THE_END && plugin.settings().disableEnd);
    }

    private boolean blocked(Location l) {
        return l != null && l.getWorld() != null && blocked(l.getWorld().getEnvironment());
    }

    /** Server start: unload the disabled worlds (nobody can be in them yet). */
    public void unloadWorlds() {
        if (!plugin.settings().unloadDisabledWorlds || Sched.folia()) return;
        for (World w : Bukkit.getWorlds()) {
            if (!blocked(w.getEnvironment()) || w.equals(Bukkit.getWorlds().get(0))) continue;
            Location out = plugin.settings().lobbySpawn() != null ? plugin.settings().lobbySpawn() : Bukkit.getWorlds().get(0).getSpawnLocation();
            for (Player p : w.getPlayers()) p.teleport(out);
            String name = w.getName();
            if (Bukkit.unloadWorld(w, false)) plugin.getLogger().info("World " + name + " unloaded (disabled in config.yml)");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent ev) {
        if (blocked(ev.getTo()) || portalCause(ev.getCause())) ev.setCancelled(true);
    }

    private boolean portalCause(PlayerTeleportEvent.TeleportCause c) {
        return (c == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL && plugin.settings().disableNether)
                || ((c == PlayerTeleportEvent.TeleportCause.END_PORTAL || c == PlayerTeleportEvent.TeleportCause.END_GATEWAY)
                && plugin.settings().disableEnd);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent ev) {
        if (blocked(ev.getTo()) || blocked(ev.getFrom())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent ev) {
        if (blocked(ev.getTo()) && !blocked(ev.getFrom())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPortalCreate(PortalCreateEvent ev) {
        if (ev.getReason() == PortalCreateEvent.CreateReason.END_PLATFORM ? plugin.settings().disableEnd : plugin.settings().disableNether) {
            ev.setCancelled(true);
        }
    }

    /** Somebody still ends up there (old position, other plugin): back to the lobby. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent ev) {
        if (blocked(ev.getPlayer().getLocation())) plugin.lobby().send(ev.getPlayer(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent ev) {
        // the join listener already sends everybody to the lobby; this only covers a missing lobby spawn
        Player p = ev.getPlayer();
        if (blocked(p.getLocation()) && plugin.settings().lobbySpawn() == null) {
            Sched.teleport(p, Bukkit.getWorlds().get(0).getSpawnLocation());
        }
    }
}
