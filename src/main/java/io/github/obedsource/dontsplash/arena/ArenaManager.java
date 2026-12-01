package io.github.obedsource.dontsplash.arena;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.util.Items;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Arenas live in plugins/DontSplash/arenas/&lt;id&gt;.yml, one file per map. */
public final class ArenaManager {
    private final DontSplash plugin;
    private final File folder;
    private final Map<String, Arena> arenas = new ConcurrentHashMap<>();

    public ArenaManager(DontSplash plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "arenas");
    }

    public void load() {
        arenas.clear();
        folder.mkdirs();
        File[] files = folder.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null) return;
        for (File f : files) {
            YamlConfiguration y = new YamlConfiguration();
            try {
                y.load(f);
            } catch (IOException | InvalidConfigurationException ex) {
                plugin.getLogger().severe("Arena file " + f.getName() + " is broken and was skipped: " + ex.getMessage());
                continue;
            }
            String id = f.getName().substring(0, f.getName().length() - 4).toLowerCase(Locale.ROOT);
            Arena a = read(id, y);
            arenas.put(id, a);
            if (!a.playable()) plugin.getLogger().warning("Arena " + id + " is not playable (unfinished levels or its world is not loaded)");
        }
        plugin.getLogger().info("Loaded " + arenas.size() + " arena(s)");
    }

    private Arena read(String id, YamlConfiguration y) {
        Arena a = new Arena(id);
        a.displayName(y.getString("display-name", id));
        a.description(y.getString("description", ""));
        a.icon(Items.material(y.getString("icon", "PRISMARINE")));
        a.enabled(y.getBoolean("enabled", true));
        String worldName = y.getString("world", "world");
        World w = Bukkit.getWorld(worldName);
        ConfigurationSection levels = y.getConfigurationSection("levels");
        if (levels != null) {
            List<String> keys = new ArrayList<>(levels.getKeys(false));
            keys.sort((x, z) -> Integer.compare(num(x), num(z)));
            int n = 0;
            for (String k : keys) {
                ConfigurationSection s = levels.getConfigurationSection(k);
                if (s == null) continue;
                Level l = new Level(++n);
                if (s.contains("zone")) {
                    l.zone(s.getDouble("zone.x1"), s.getDouble("zone.z1"), s.getDouble("zone.x2"), s.getDouble("zone.z2"));
                }
                l.start(loc(w, s.getString("start")));
                l.goal(loc(w, s.getString("goal")));
                l.creatureSpawn(loc(w, s.getString("creature.location")));
                l.creatureType(s.getString("creature.type", "cascaron"));
                l.push(s.getBoolean("push", false));
                a.mutableLevels().add(l);
            }
        }
        return a;
    }

    public void save(Arena a) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("display-name", a.displayName());
        y.set("description", a.description());
        y.set("icon", a.icon().name());
        y.set("enabled", a.enabled());
        Location spawn = a.spawn();
        String world = spawn != null && spawn.getWorld() != null ? spawn.getWorld().getName()
                : !a.levels().isEmpty() && a.levels().get(0).world() != null ? a.levels().get(0).world().getName() : "world";
        y.set("world", world);
        for (Level l : a.levels()) {
            String p = "levels." + l.number();
            if (l.hasZone()) {
                y.set(p + ".zone.x1", l.minX());
                y.set(p + ".zone.z1", l.minZ());
                y.set(p + ".zone.x2", l.maxX() - 1);
                y.set(p + ".zone.z2", l.maxZ() - 1);
            }
            y.set(p + ".start", str(l.start()));
            y.set(p + ".goal", str(l.goal()));
            y.set(p + ".creature.type", l.creatureType());
            y.set(p + ".creature.location", str(l.creatureSpawn()));
            y.set(p + ".push", l.push());
        }
        try {
            folder.mkdirs();
            y.save(new File(folder, a.id() + ".yml"));
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save arena " + a.id() + ": " + ex.getMessage());
        }
        arenas.put(a.id(), a);
    }

    public boolean delete(String id) {
        Arena a = arenas.remove(id.toLowerCase(Locale.ROOT));
        if (a == null) return false;
        File f = new File(folder, a.id() + ".yml");
        File bak = new File(folder, a.id() + ".deleted");
        if (f.exists() && !f.renameTo(bak)) f.delete();
        return true;
    }

    public Arena get(String id) {
        return id == null ? null : arenas.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<Arena> all() {
        return Collections.unmodifiableCollection(arenas.values());
    }

    public List<Arena> playable() {
        List<Arena> out = new ArrayList<>();
        for (Arena a : arenas.values()) if (a.playable()) out.add(a);
        out.sort((x, z) -> x.displayName().compareToIgnoreCase(z.displayName()));
        return out;
    }

    // ---------------------------------------------------------------- locations as text

    public static String str(Location l) {
        if (l == null) return null;
        return String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.1f,%.1f", l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    public static Location loc(World w, String s) {
        if (s == null || s.isBlank()) return null;
        String[] p = s.split(",");
        if (p.length < 3) return null;
        try {
            Location l = new Location(w, Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
            if (p.length >= 5) {
                l.setYaw(Float.parseFloat(p[3]));
                l.setPitch(Float.parseFloat(p[4]));
            }
            return l;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** "world,x,y,z,yaw,pitch" for locations that carry their own world (lobby, waiting room). */
    public static String full(Location l) {
        return l == null || l.getWorld() == null ? null : l.getWorld().getName() + "," + str(l);
    }

    public static Location full(String s) {
        if (s == null || s.isBlank()) return null;
        int comma = s.indexOf(',');
        if (comma < 0) return null;
        World w = Bukkit.getWorld(s.substring(0, comma));
        if (w == null) return null;
        return loc(w, s.substring(comma + 1));
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return Integer.MAX_VALUE;
        }
    }
}
