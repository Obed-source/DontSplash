package io.github.obedsource.dontsplash.lobby;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

/** Sends players to the lobby and gives them a clean lobby state. */
public final class LobbyService {
    private final DontSplash plugin;

    public LobbyService(DontSplash plugin) {
        this.plugin = plugin;
    }

    /**
     * Lobby state, items, scoreboard and visibility.
     *
     * @param arriving true when joining the server: title and sound; false when coming back from a match (sound only)
     */
    public void send(Player p, boolean arriving) {
        Session s = plugin.sessions().get(p);
        s.state(PlayerState.LOBBY);
        s.match(null);
        Location spawn = plugin.settings().lobbySpawn();
        Sched.entity(p, () -> {
            if (p.getVehicle() != null) p.leaveVehicle();
            resetPlayer(p, plugin.settings().lobbyMode(p));
            applyFlight(p);
            plugin.items().giveLobby(p);
            plugin.cosmetics().apply(p);
            Runnable after = () -> {
                applyFlight(p);
                plugin.visibility().refresh(p);
                if (arriving && !s.greeted()) {
                    if (!s.awaitingPack) greet(p);
                } else if (!arriving) {
                    Fx.sound(p, "back-to-lobby");
                }
            };
            if (spawn != null) Sched.teleport(p, spawn).thenRun(after);
            else after.run();
        });
        plugin.visibility().refresh(p);
    }

    /**
     * The welcome (title, sound and the player's own join line), once: right away, or when the
     * resource pack finished loading (the loading screen would hide it).
     */
    public void greet(Player p) {
        Session s = plugin.sessions().get(p.getUniqueId());
        if (s == null || s.greeted() || !p.isOnline()) return;
        s.greeted(true);
        s.awaitingPack = false;
        if (s.state() == PlayerState.LOBBY) {
            Fx.title(p, "lobby-join");
            Fx.sound(p, "lobby-join");
        }
        net.kyori.adventure.text.Component line = s.pendingJoinLine;
        s.pendingJoinLine = null;
        if (line != null) Sched.entity(p, () -> p.sendMessage(line));
    }

    /** Same, synchronously (plugin disable: nothing can be scheduled any more). */
    public void sendNow(Player p) {
        Session s = plugin.sessions().get(p);
        s.state(PlayerState.LOBBY);
        s.match(null);
        try {
            if (p.getVehicle() != null) p.leaveVehicle();
            resetPlayer(p, plugin.settings().lobbyMode(p));
            restoreMaxHealth(p);
            Location spawn = plugin.settings().lobbySpawn();
            if (spawn != null) p.teleportAsync(spawn);
        } catch (RuntimeException ignored) {
            // shutting down
        }
    }

    /**
     * dontsplash.fly: the player may fly, only in the lobby and the waiting room. Just the ability
     * (double jump to take off): no item, no command, no menu. Anywhere else resetPlayer takes it away.
     * On the player's thread.
     */
    public void applyFlight(Player p) {
        Session s = plugin.sessions().get(p.getUniqueId());
        if (s == null || (s.state() != PlayerState.LOBBY && s.state() != PlayerState.WAITING)) return;
        GameMode m = p.getGameMode();
        if (m == GameMode.CREATIVE || m == GameMode.SPECTATOR) return;
        boolean can = p.hasPermission("dontsplash.fly");
        if (p.getAllowFlight() == can) return;
        if (!can) p.setFlying(false);
        p.setAllowFlight(can);
    }

    /** Empty inventory, full health and food, no effects, no flight, normal size; on the player's thread. */
    public void resetPlayer(Player p, GameMode mode) {
        p.getInventory().clear();
        p.getInventory().setArmorContents(null);
        p.setItemOnCursor(null);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        restoreMaxHealth(p);
        p.setHealth(Math.max(1, p.getAttribute(Attribute.MAX_HEALTH) == null ? 20 : p.getAttribute(Attribute.MAX_HEALTH).getValue()));
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setExhaustion(0f);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setLevel(0);
        p.setExp(0f);
        p.setGameMode(mode);
        p.setFlying(false);
        p.setAllowFlight(mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR);
        p.setFlySpeed(0.1f);
        p.setWalkSpeed(0.2f);
        p.setCollidable(false);
        p.setCanPickupItems(true);
        p.setInvisible(false);
        p.setGlowing(false);
    }

    private static void restoreMaxHealth(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) max.setBaseValue(max.getDefaultValue());
    }
}
