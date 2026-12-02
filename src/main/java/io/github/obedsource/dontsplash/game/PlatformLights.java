package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.arena.Platform;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The lights of the true platforms of one match, shown only to the runners on that level (see
 * {@link #tick} for the two timings: all together, or one after another).
 *
 * <p>Two things follow the sequence, both only for the players of this match:
 * <ul>
 *   <li>light blocks one above each platform block (fake blocks: the world never changes);</li>
 *   <li>a glowing outline: a copy of each platform block (block display, a hair bigger than the
 *       block so the faces never flicker) that this match's players see only while it is lit.</li>
 * </ul>
 * Several matches on the same map each see their own sequence. The sequence runs on the match
 * clock, so every player of the match sees the same platform lit at the same moment. After a crash
 * nothing is left: the fake blocks go with the client's next reload, the copies are never saved.
 */
public final class PlatformLights {
    private static final long RESEND_MILLIS = 2000;
    private static final float GROW = 0.004f;

    /** One light position: where, the real block there and the light that replaces it. */
    private record Spot(Location at, BlockData real, BlockData light) {
    }

    /** One platform block and its glowing copy (made on the region thread, may be re-made). */
    private static final class Glow {
        final Location at;
        final BlockData block;
        volatile BlockDisplay display;
        volatile boolean spawning;

        Glow(Location at, BlockData block) {
            this.at = at;
            this.block = block;
        }
    }

    private record Lit(List<Spot> lights, List<Glow> glows) {
    }

    /** The lights of one level: per true platform (in order). Filled on the region thread. */
    private static final class LevelLights {
        final int level;
        volatile List<Lit> platforms;
        int shown = -1;
        long sentAt;
        /** Players who were sent this level's state (to switch it off for them when they leave it). */
        final Set<UUID> viewers = ConcurrentHashMap.newKeySet();

        LevelLights(int level) {
            this.level = level;
        }
    }

    private final Settings.PlatformSettings spec;
    /** Runners and their level: each level's lights are only for the runners on it. */
    private final Supplier<Map<Player, Integer>> runners;
    private final List<LevelLights> levels = new ArrayList<>();
    private volatile boolean stopped;

    public PlatformLights(Settings.PlatformSettings spec, Arena arena, Supplier<Map<Player, Integer>> runners) {
        this.spec = spec;
        this.runners = runners;
        for (Level l : arena.levels()) {
            if (l.truePlatforms().isEmpty()) continue;
            LevelLights ll = new LevelLights(l.number());
            levels.add(ll);
            List<Platform> list = List.copyOf(l.truePlatforms());
            World w = list.get(0).bukkitWorld();
            if (w == null) continue;
            // the real blocks are read (and the copies made) on the region that owns them
            Sched.at(new Location(w, list.get(0).x(0), list.get(0).y(0), list.get(0).z(0)), () -> {
                if (!stopped) ll.platforms = read(w, list);
            });
        }
    }

    /** True when the arena has at least one level with true platforms. */
    public boolean any() {
        return !levels.isEmpty();
    }

    private List<Lit> read(World w, List<Platform> list) {
        List<Lit> out = new ArrayList<>();
        for (Platform p : list) {
            List<Spot> spots = new ArrayList<>();
            List<Glow> glows = new ArrayList<>();
            for (int i = 0; i < p.size(); i++) {
                Block self = w.getBlockAt(p.x(i), p.y(i), p.z(i));
                if (spec.glow()) {
                    Glow g = new Glow(self.getLocation(), self.getBlockData());
                    spawnGlow(g);
                    glows.add(g);
                }
                if (!spec.lights()) continue;
                Block above = self.getRelative(0, 1, 0);
                BlockData real = above.getBlockData();
                boolean water = above.getType() == Material.WATER;
                // light only where it fits: open air or a water source above the platform
                if (!above.getType().isAir() && !water) continue;
                if (water && real instanceof Levelled lv && lv.getLevel() != 0) continue;
                BlockData light = Material.LIGHT.createBlockData(d -> {
                    ((Levelled) d).setLevel(spec.lightLevel());
                    ((Waterlogged) d).setWaterlogged(water);
                });
                spots.add(new Spot(above.getLocation(), real, light));
            }
            out.add(new Lit(spots, glows));
        }
        return out;
    }

    /** The glowing copy: hidden from everyone until the sequence lights its platform. On its region. */
    private void spawnGlow(Glow g) {
        if (stopped || !g.at.isChunkLoaded()) {
            g.spawning = false;
            return;
        }
        g.display = g.at.getWorld().spawn(g.at, BlockDisplay.class, d -> {
            d.setBlock(g.block);
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setGlowing(true);
            d.setGlowColorOverride(spec.glowColor());
            d.setTransformation(new Transformation(new Vector3f(-GROW / 2, -GROW / 2, -GROW / 2), new AxisAngle4f(),
                    new Vector3f(1 + GROW, 1 + GROW, 1 + GROW), new AxisAngle4f()));
        });
        g.spawning = false;
    }

    /**
     * Every 5 ticks while the match is playing. {@code elapsed} = match clock, so everybody on a
     * level sees the same thing at the same moment. Together (default): all the true platforms of
     * the level light up at once for glow-seconds, then nothing for glow-off-seconds, again and
     * again. Sequence: one after another in their order, all lit for a step, then all-dark-seconds.
     */
    public void tick(long elapsed) {
        if (stopped) return;
        long now = System.currentTimeMillis();
        Map<Player, Integer> running = runners.get();
        for (LevelLights ll : levels) {
            List<Lit> pl = ll.platforms;
            if (pl == null || pl.isEmpty()) continue;
            int n = pl.size();
            int lit;
            if (spec.together()) {
                lit = elapsed % (spec.showMillis() + spec.hideMillis()) < spec.showMillis() ? n : 0;
            } else {
                long run = n * spec.stepMillis();
                long t = elapsed % (run + spec.darkMillis());
                lit = t < run ? (int) Math.min(n, t / spec.stepMillis() + 1) : 0;
            }
            // only the runners on this level; whoever left it (next level, out, spectating) gets it off
            List<Player> watchers = new ArrayList<>();
            Set<UUID> ids = new HashSet<>();
            for (Map.Entry<Player, Integer> e : running.entrySet()) {
                if (e.getValue() != ll.level) continue;
                watchers.add(e.getKey());
                ids.add(e.getKey().getUniqueId());
            }
            for (UUID gone : new ArrayList<>(ll.viewers)) {
                if (ids.contains(gone)) continue;
                ll.viewers.remove(gone);
                Player p = Bukkit.getPlayer(gone);
                if (p != null) send(List.of(p), pl, 0);
            }
            boolean fresh = !ll.viewers.containsAll(ids);
            ll.viewers.addAll(ids);
            boolean resend = now - ll.sentAt >= RESEND_MILLIS;
            if (resend) respawnLost(pl);
            if (lit != ll.shown || resend || fresh) {
                send(watchers, pl, lit);
                ll.shown = lit;
                ll.sentAt = now;
            }
        }
    }

    /** Copies dropped with an unloaded chunk come back once it is loaded again. */
    private void respawnLost(List<Lit> platforms) {
        for (Lit l : platforms) {
            for (Glow g : l.glows()) {
                BlockDisplay d = g.display;
                if ((d != null && d.isValid()) || g.spawning || !g.at.isChunkLoaded()) continue;
                g.spawning = true;
                Sched.at(g.at, () -> spawnGlow(g));
            }
        }
    }

    /** Match over: everyone sees the real blocks again, the copies go and the loop stops. */
    public void clear() {
        stopped = true;
        for (LevelLights ll : levels) {
            List<Lit> pl = ll.platforms;
            if (pl == null) continue;
            List<Player> watchers = new ArrayList<>();
            for (UUID id : ll.viewers) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) watchers.add(p);
            }
            ll.viewers.clear();
            send(watchers, pl, 0);
            for (Lit l : pl) {
                for (Glow g : l.glows()) {
                    BlockDisplay d = g.display;
                    if (d == null || !d.isValid()) continue;
                    // while the plugin shuts down no task runs any more: remove it right away
                    if (Sched.plugin().isEnabled()) Sched.entity(d, d::remove);
                    else d.remove();
                }
            }
        }
    }

    /** A player left the match: the lights and outlines go off for them. */
    public void forget(Player p) {
        for (LevelLights ll : levels) {
            ll.viewers.remove(p.getUniqueId());
            List<Lit> pl = ll.platforms;
            if (pl != null) send(List.of(p), pl, 0);
        }
    }

    private static void send(Collection<Player> watchers, List<Lit> platforms, int lit) {
        for (Player p : watchers) {
            if (!p.isOnline()) continue;
            for (int i = 0; i < platforms.size(); i++) {
                boolean on = i < lit;
                Lit l = platforms.get(i);
                for (Spot s : l.lights()) {
                    if (s.at().getWorld() != p.getWorld()) break;
                    p.sendBlockChange(s.at(), on ? s.light() : s.real());
                }
                for (Glow g : l.glows()) {
                    BlockDisplay d = g.display;
                    if (d == null || !d.isValid() || d.getWorld() != p.getWorld()) continue;
                    // shutting down: the copies are being removed, and Paper refuses show/hide from a disabled plugin
                    if (!Sched.plugin().isEnabled()) continue;
                    if (on && !p.canSee(d)) p.showEntity(Sched.plugin(), d);
                    else if (!on && p.canSee(d)) p.hideEntity(Sched.plugin(), d);
                }
            }
        }
    }
}
