package io.github.obedsource.dontsplash.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * One scheduler for Paper, Purpur and Folia. It only uses the region-aware schedulers that Paper
 * also implements (on Paper they all run on the main thread), so the same code is correct on both.
 */
public final class Sched {
    private static Plugin plugin;
    private static boolean folia;

    private Sched() {
    }

    public static void init(Plugin p) {
        plugin = p;
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            folia = true;
        } catch (ClassNotFoundException ex) {
            folia = false;
        }
    }

    public static boolean folia() {
        return folia;
    }

    /** Game-wide work that touches no entity or block. */
    public static void global(Runnable r) {
        if (!folia && Bukkit.isPrimaryThread()) {
            r.run();
            return;
        }
        Bukkit.getGlobalRegionScheduler().execute(plugin, r);
    }

    public static ScheduledTask globalLater(Runnable r, long ticks) {
        return Bukkit.getGlobalRegionScheduler().runDelayed(plugin, t -> r.run(), Math.max(1, ticks));
    }

    public static ScheduledTask globalTimer(Consumer<ScheduledTask> r, long delay, long period) {
        return Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, r, Math.max(1, delay), Math.max(1, period));
    }

    /** Work on an entity (player): runs on the thread that owns it, right away when already there. */
    public static void entity(Entity e, Runnable r) {
        if (e == null) return;
        if (!folia ? Bukkit.isPrimaryThread() : Bukkit.isOwnedByCurrentRegion(e)) {
            r.run();
            return;
        }
        e.getScheduler().run(plugin, t -> r.run(), null);
    }

    public static void entityLater(Entity e, Runnable r, long ticks) {
        if (e == null) return;
        e.getScheduler().runDelayed(plugin, t -> r.run(), null, Math.max(1, ticks));
    }

    public static ScheduledTask entityTimer(Entity e, Consumer<ScheduledTask> r, long delay, long period) {
        return e.getScheduler().runAtFixedRate(plugin, r, null, Math.max(1, delay), Math.max(1, period));
    }

    /** Work on blocks or spawns at a location. */
    public static void at(Location l, Runnable r) {
        if (!folia ? Bukkit.isPrimaryThread() : Bukkit.isOwnedByCurrentRegion(l)) {
            r.run();
            return;
        }
        Bukkit.getRegionScheduler().execute(plugin, l, r);
    }

    public static void atLater(Location l, Runnable r, long ticks) {
        Bukkit.getRegionScheduler().runDelayed(plugin, l, t -> r.run(), Math.max(1, ticks));
    }

    public static void async(Runnable r) {
        Bukkit.getAsyncScheduler().runNow(plugin, t -> r.run());
    }

    public static void asyncLater(Runnable r, long millis) {
        Bukkit.getAsyncScheduler().runDelayed(plugin, t -> r.run(), millis, TimeUnit.MILLISECONDS);
    }

    /** Teleport that works on Folia (async) and Paper (async chunk load, then same tick). */
    public static CompletableFuture<Boolean> teleport(Player p, Location to) {
        if (to == null || to.getWorld() == null) return CompletableFuture.completedFuture(false);
        // a player with riders (spectators watching them) or on a vehicle can not be teleported
        if (!p.getPassengers().isEmpty()) p.eject();
        if (p.isInsideVehicle()) p.leaveVehicle();
        return p.teleportAsync(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    public static Plugin plugin() {
        return plugin;
    }
}
