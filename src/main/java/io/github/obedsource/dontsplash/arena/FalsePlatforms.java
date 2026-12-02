package io.github.obedsource.dontsplash.arena;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The false platforms of every arena, in the world: their blocks are water (platforms at water
 * level, so a player who steps on one falls into the pool) or air, and a block display per block
 * keeps the exact look of the original block. The displays have no collision and everybody sees
 * them (matches sharing an arena all see the same map), so nothing has to be sent per player.
 *
 * <p>The displays are never saved with the world: they are made whenever a chunk with false
 * platform blocks loads and dropped when it unloads, so a restart or a crash can never duplicate
 * them. The original block data lives in the arena file; editing an arena puts the original
 * blocks back, finishing the edit processes them again. Both are idempotent.
 */
public final class FalsePlatforms implements Listener {
    private record Spot(Platform platform, int index) {
    }

    private final DontSplash plugin;
    private final NamespacedKey tag;
    /** world name -> chunk key -> the false platform blocks in that chunk (arenas not being edited). */
    private final Map<String, Map<Long, List<Spot>>> index = new ConcurrentHashMap<>();
    /** "world:x:y:z" -> its display. */
    private final Map<String, BlockDisplay> displays = new ConcurrentHashMap<>();

    public FalsePlatforms(DontSplash plugin) {
        this.plugin = plugin;
        this.tag = new NamespacedKey(plugin, "false_platform");
    }

    /** Every arena that is not being edited: blocks emptied, displays in the loaded chunks. */
    public void applyAll() {
        index.clear();   // arenas may have been read again (new objects)
        for (Arena a : plugin.arenas().all()) if (!a.editing()) apply(a);
    }

    /** Processes the false platforms of one arena (after setup, on start). Safe to call again. */
    public void apply(Arena a) {
        unindex(a);
        for (Level l : a.levels()) {
            for (Platform p : l.falsePlatforms()) {
                for (int i = 0; i < p.size(); i++) {
                    Spot s = new Spot(p, i);
                    index.computeIfAbsent(p.world(), k -> new ConcurrentHashMap<>())
                            .computeIfAbsent(chunkKey(p.x(i) >> 4, p.z(i) >> 4), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                            .add(s);
                    World w = p.bukkitWorld();
                    if (w == null || !w.isChunkLoaded(p.x(i) >> 4, p.z(i) >> 4)) continue;
                    Sched.at(new Location(w, p.x(i), p.y(i), p.z(i)), () -> process(w, s));
                }
            }
        }
    }

    /** Puts the original blocks of one arena back (entering its setup): solid again, displays gone. */
    public void restore(Arena a) {
        unindex(a);
        for (Level l : a.levels()) {
            for (Platform p : l.falsePlatforms()) {
                World w = p.bukkitWorld();
                for (int i = 0; i < p.size(); i++) {
                    if (w == null) continue;
                    final int n = i;
                    Location at = new Location(w, p.x(n), p.y(n), p.z(n));
                    Sched.at(at, () -> {
                        BlockDisplay d = displays.remove(key(p.world(), p.x(n), p.y(n), p.z(n)));
                        if (d != null && d.isValid()) d.remove();
                        BlockData original = p.originalData(n, Bukkit.getServer());
                        if (original != null) w.getBlockAt(p.x(n), p.y(n), p.z(n)).setBlockData(original, false);
                    });
                }
            }
        }
    }

    /** Plugin disable: the displays go (they are not saved anyway); the world keeps the emptied blocks. */
    public void shutdown() {
        for (BlockDisplay d : displays.values()) {
            if (d.isValid()) d.remove();
        }
        displays.clear();
    }

    /** Forgets the arena's blocks (they are put back by apply, or restored). */
    private void unindex(Arena a) {
        java.util.Set<Platform> mine = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Level l : a.levels()) mine.addAll(l.falsePlatforms());
        if (mine.isEmpty()) return;
        for (Map<Long, List<Spot>> chunks : index.values()) {
            for (List<Spot> list : chunks.values()) list.removeIf(s -> mine.contains(s.platform()));
        }
    }

    // ================================================================== chunks

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent ev) {
        List<Spot> spots = spotsIn(ev.getChunk());
        if (spots == null || spots.isEmpty()) return;
        World w = ev.getWorld();
        for (Spot s : spots) process(w, s);
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent ev) {
        for (Entity en : ev.getChunk().getEntities()) {
            if (!(en instanceof BlockDisplay d) || !d.getPersistentDataContainer().has(tag)) continue;
            String k = d.getPersistentDataContainer().get(tag, PersistentDataType.STRING);
            if (k != null) displays.remove(k, d);
            d.remove();
        }
    }

    private List<Spot> spotsIn(Chunk c) {
        Map<Long, List<Spot>> chunks = index.get(c.getWorld().getName());
        return chunks == null ? null : chunks.get(chunkKey(c.getX(), c.getZ()));
    }

    /** One block of a false platform: empty in the world, drawn by its display. Safe to call again. */
    private void process(World w, Spot s) {
        Platform p = s.platform();
        int i = s.index(), x = p.x(i), y = p.y(i), z = p.z(i);
        BlockData original = p.originalData(i, Bukkit.getServer());
        if (original == null) return;
        Block b = w.getBlockAt(x, y, z);
        Material fill = p.water() ? Material.WATER : Material.AIR;
        if (b.getType() != fill) b.setType(fill, false);
        String k = key(p.world(), x, y, z);
        BlockDisplay old = displays.get(k);
        if (old != null && old.isValid()) return;
        BlockDisplay d = w.spawn(new Location(w, x, y, z), BlockDisplay.class, e -> {
            e.setBlock(original);
            e.setPersistent(false);
            e.getPersistentDataContainer().set(tag, PersistentDataType.STRING, k);
        });
        displays.put(k, d);
    }

    // ================================================================== keys

    private static long chunkKey(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    private static String key(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }

    /** For the admin command: how many displays are alive. */
    public int liveDisplays() {
        List<BlockDisplay> dead = new ArrayList<>();
        for (BlockDisplay d : displays.values()) if (!d.isValid()) dead.add(d);
        displays.values().removeAll(dead);
        return displays.size();
    }
}
