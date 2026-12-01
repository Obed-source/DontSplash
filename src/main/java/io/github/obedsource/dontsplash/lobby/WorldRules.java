package io.github.obedsource.dontsplash.lobby;

import com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent;
import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.WorldLoadEvent;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/**
 * Lobby, waiting room and arena worlds: frozen time and weather, no natural mobs, no advancement
 * or death messages, no saving. Game rules are set by name with fallbacks, so renamed rules in
 * newer versions are still found.
 */
public final class WorldRules implements Listener {
    private final DontSplash plugin;
    private volatile Set<String> managed = Set.of();

    public WorldRules(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void apply() {
        Settings s = plugin.settings();
        Set<String> names = new HashSet<>(s.extraWorlds);
        add(names, s.lobbySpawn());
        add(names, s.waitingRoom());
        for (Arena a : plugin.arenas().all()) for (Level l : a.levels()) add(names, l.start());
        managed = Set.copyOf(names);
        for (String n : names) {
            World w = Bukkit.getWorld(n);
            if (w != null) Sched.global(() -> lock(w));
        }
        refreshSaving();
        if (s.disablePlayerData) disablePlayerFiles();
    }

    private static void add(Set<String> names, Location l) {
        if (l != null && l.getWorld() != null) names.add(l.getWorld().getName());
    }

    public boolean managed(World w) {
        return w != null && managed.contains(w.getName());
    }

    private void lock(World w) {
        if (!plugin.settings().lockWorldRules) return;
        rule(w, false, "doDaylightCycle", "advance_time");
        rule(w, false, "doWeatherCycle", "advance_weather");
        rule(w, false, "doMobSpawning", "spawn_mobs");
        rule(w, false, "doPatrolSpawning", "spawn_patrols");
        rule(w, false, "doTraderSpawning", "spawn_wandering_traders");
        rule(w, false, "doInsomnia", "spawn_phantoms");
        rule(w, false, "announceAdvancements", "show_advancement_messages");
        rule(w, false, "showDeathMessages", "show_death_messages");
        rule(w, false, "doFireTick", "fire_spread_radius_around_player");
        rule(w, false, "mobGriefing", "mob_griefing");
        rule(w, true, "keepInventory", "keep_inventory");
        rule(w, true, "doImmediateRespawn", "immediate_respawn");
        w.setStorm(false);
        w.setThundering(false);
        w.setClearWeatherDuration(Integer.MAX_VALUE / 2);
        // Creatures ride an invisible monster carrier (a Ravager). On PEACEFUL the server discards
        // every monster each tick, so the creature would spawn and vanish forever. Natural mobs are
        // already blocked by doMobSpawning=false above, so peaceful adds nothing here: bump it to
        // EASY. Hunger and damage are handled by the plugin's own rules, so difficulty is harmless.
        if (w.getDifficulty() == Difficulty.PEACEFUL) {
            w.setDifficulty(Difficulty.EASY);
            plugin.getLogger().info("World '" + w.getName() + "' was PEACEFUL; set to EASY so the "
                    + "creatures survive (natural mobs stay off via the spawn game rules).");
        }
    }

    @SuppressWarnings({"unchecked", "deprecation"})
    private void rule(World w, boolean value, String... names) {
        for (String n : names) {
            GameRule<?> r;
            try {
                r = GameRule.getByName(n);
            } catch (RuntimeException ex) {
                r = null;
            }
            if (r != null && r.getType() == Boolean.class) {
                try {
                    w.setGameRule((GameRule<Boolean>) r, value);
                    return;
                } catch (RuntimeException ignored) {
                    // try the next name
                }
            }
        }
    }

    /** Saving off in managed worlds, except where somebody is building an arena. */
    public void refreshSaving() {
        boolean off = plugin.settings().disableWorldSaving;
        Set<World> building = plugin.setup() == null ? Set.of() : plugin.setup().worldsInUse();
        for (String n : managed) {
            World w = Bukkit.getWorld(n);
            if (w == null) continue;
            boolean save = !off || building.contains(w);
            Sched.global(() -> w.setAutoSave(save));
        }
    }

    /** Spigot's players.disable-saving, set at runtime: no player files are written. */
    private void disablePlayerFiles() {
        try {
            Class<?> c = Class.forName("org.spigotmc.SpigotConfig");
            Field f = c.getDeclaredField("disablePlayerDataSaving");
            f.setAccessible(true);
            f.setBoolean(null, true);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().warning("Could not turn off player data saving on this server version ("
                    + ex.getClass().getSimpleName() + "). Set players.disable-saving: true in spigot.yml instead.");
        }
    }

    // ---------------------------------------------------------------- events

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent ev) {
        if (!plugin.settings().lockWorldRules || !managed(ev.getLocation().getWorld())) return;
        switch (ev.getSpawnReason()) {
            case CUSTOM, COMMAND, SPAWNER_EGG, DEFAULT -> {
            }
            default -> ev.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onWeather(WeatherChangeEvent ev) {
        if (plugin.settings().lockWorldRules && managed(ev.getWorld()) && ev.toWeatherState()) ev.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onThunder(ThunderChangeEvent ev) {
        if (plugin.settings().lockWorldRules && managed(ev.getWorld()) && ev.toThunderState()) ev.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCriterion(PlayerAdvancementCriterionGrantEvent ev) {
        if (plugin.settings().blockAdvancements) ev.setCancelled(true);
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent ev) {
        if (plugin.settings().blockAdvancements || plugin.settings().lockWorldRules) ev.message(null);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent ev) {
        if (managed(ev.getWorld())) Sched.global(() -> lock(ev.getWorld()));
        else Sched.globalLater(this::apply, 1L);
    }
}
