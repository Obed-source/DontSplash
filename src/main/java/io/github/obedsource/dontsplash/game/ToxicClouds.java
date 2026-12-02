package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lingering damage clouds of one match: every interval, new random spots on the level zones turn
 * into poison for active-seconds, then nothing for idle-seconds, then new spots elsewhere. The
 * first warn-seconds of each cloud only bubble (a chance to get away). Touching a live cloud is a
 * hit, like the creature's: totem back to the checkpoint, otherwise out. Only this match sees them
 * and only its players are hurt, so matches sharing an arena never meet each other's clouds.
 */
public final class ToxicClouds {
    /** game.yml hazards.toxic-clouds. */
    public record Spec(int fromLevel, int perLevel, int morePerLevel, double radius, double radiusPerLevel, long activeMillis, long idleMillis, long warnMillis,
                       Color color, double keepAway) {
    }

    /** One spot; {@code stain} is the red mark on the ground, once spawned on the spot's region. */
    private static final class Cloud {
        final int level;
        final Location at;
        /** Bigger the higher the level (radius + radius-per-level for every level after the first). */
        final double radius;
        volatile ItemDisplay stain;

        Cloud(int level, Location at, double radius) {
            this.level = level;
            this.at = at;
            this.radius = radius;
        }

        int level() {
            return level;
        }

        Location at() {
            return at;
        }
    }

    private static final NamespacedKey STAIN_MODEL = new NamespacedKey("nukyhorror", "toxic_stain");

    /** What the clouds need from their match. */
    public interface Host {
        Arena arena();

        /** Levels with at least one runner right now. */
        Set<Integer> busyLevels();

        /** Running players and the level they are on. */
        Map<Player, Integer> runners();

        /** Everyone watching the match (runners and spectators). */
        Collection<Player> audience();

        /** A cloud got this player (on the player's thread). */
        void hit(Player p);
    }

    private final Spec spec;
    private final Host host;
    private final List<Cloud> clouds = new CopyOnWriteArrayList<>();
    private final Map<UUID, Long> lastHit = new ConcurrentHashMap<>();
    private volatile long round = -1;
    private volatile boolean stopped;

    public ToxicClouds(Spec spec, Host host) {
        this.spec = spec;
        this.host = host;
    }

    /** Every 5 ticks while the match is playing. */
    public void tick(long elapsed) {
        long cycle = spec.activeMillis() + spec.idleMillis();
        long r = elapsed / cycle, in = elapsed % cycle;
        if (in >= spec.activeMillis()) {
            wipe();
            return;
        }
        if (r != round) {
            round = r;
            wipe();
            roll();
        }
        boolean live = in >= spec.warnMillis();
        draw(live);
        if (live) hurt();
    }

    /** Match over: the clouds and their stains go, and late spots are not placed any more. */
    public void clear() {
        stopped = true;
        wipe();
    }

    private void wipe() {
        for (Cloud c : clouds) {
            ItemDisplay d = c.stain;
            if (d != null) Sched.entity(d, d::remove);
        }
        clouds.clear();
    }

    // ------------------------------------------------------------------

    private void roll() {
        Arena arena = host.arena();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int number : host.busyLevels()) {
            if (number < spec.fromLevel()) continue;
            Level lv = arena.level(number);
            if (lv == null || !lv.hasZone() || lv.world() == null || lv.start() == null) continue;
            World w = lv.world();
            double baseY = lv.start().getY();
            // more blood the higher the level: per-level, plus more-per-level for every level after the first
            int count = Math.min(60, spec.perLevel() + spec.morePerLevel() * (number - 1));
            for (int i = 0; i < count; i++) {
                double x = r.nextDouble(lv.minX(), lv.maxX()), z = r.nextDouble(lv.minZ(), lv.maxZ());
                Location probe = new Location(w, x, baseY, z);
                if (nearCheckpoint(lv, probe)) continue;
                // the surface (water or floor) has to be read on the region that owns it
                long rolled = round;
                Sched.at(probe, () -> {
                    if (stopped || rolled != round) return;
                    Location at = surface(w, x, z, baseY);
                    if (at == null) return;
                    Cloud c = new Cloud(number, at, radiusOn(number));
                    c.stain = stain(at, c.radius);
                    clouds.add(c);
                });
            }
        }
    }

    private double radiusOn(int level) {
        return Math.min(8, spec.radius() + spec.radiusPerLevel() * Math.max(0, level - 1));
    }

    private boolean nearCheckpoint(Level lv, Location l) {
        double k = spec.keepAway() + radiusOn(lv.number());
        for (Location c : new Location[]{lv.start(), lv.goal()}) {
            if (c == null || c.getWorld() != l.getWorld()) continue;
            double dx = c.getX() - l.getX(), dz = c.getZ() - l.getZ();
            if (dx * dx + dz * dz < k * k) return true;
        }
        return false;
    }

    /** The first open cell above water or floor near the level's height, or null. */
    private static Location surface(World w, double x, double z, double baseY) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int y = (int) Math.floor(baseY) + 4; y >= (int) Math.floor(baseY) - 8; y--) {
            Block b = w.getBlockAt(bx, y, bz);
            Block below = b.getRelative(0, -1, 0);
            if (b.isPassable() && b.getType() != Material.WATER && (below.getType() == Material.WATER || below.getType().isSolid())) {
                return new Location(w, x, y, z);
            }
        }
        return null;
    }

    /**
     * The red mark of a cloud, flat on the water or the floor, seen only by the match. It grows
     * from small to the cloud's size during the warning, so the edge of the danger is clear.
     */
    private ItemDisplay stain(Location at, double radius) {
        boolean water = at.getBlock().getRelative(0, -1, 0).getType() == Material.WATER;
        Location l = at.clone();
        l.setY(at.getY() + (water ? -0.08 : 0.02));   // the water surface is a little below the block top
        l.setYaw(ThreadLocalRandom.current().nextFloat() * 360f);
        l.setPitch(0);
        float full = (float) (radius * 2);
        ItemDisplay d = at.getWorld().spawn(l, ItemDisplay.class, e -> {
            ItemStack item = new ItemStack(Material.PAPER);
            ItemMeta meta = item.getItemMeta();
            meta.setItemModel(STAIN_MODEL);
            item.setItemMeta(meta);
            e.setItemStack(item);
            e.setVisibleByDefault(false);
            e.setPersistent(false);
            e.setBrightness(new Display.Brightness(7, 7));
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(full * 0.3f, 1, full * 0.3f), new AxisAngle4f()));
        });
        for (Player p : host.audience()) if (p.getWorld() == at.getWorld()) p.showEntity(Sched.plugin(), d);
        int grow = (int) Math.max(1, spec.warnMillis() / 50);
        Sched.entityLater(d, () -> {
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(grow);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(full, 1, full), new AxisAngle4f()));
        }, 2L);
        return d;
    }

    private void draw(boolean live) {
        if (clouds.isEmpty()) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (Player p : host.audience()) {
            for (Cloud c : clouds) {
                double rad = c.radius;
                // red mist puffs (the cosy campfire smoke, retextured by the pack); they hang where they appear
                int puffs = (int) Math.max(1, rad * rad * (live ? 0.5 : 0.15));
                if (c.at().getWorld() != p.getWorld() || c.at().distanceSquared(p.getLocation()) > 56 * 56) continue;
                ItemDisplay st = c.stain;
                if (st != null && st.isValid() && !p.canSee(st)) p.showEntity(Sched.plugin(), st);   // late spectators
                Location l = c.at().clone();
                for (int i = 0; i < puffs; i++) {
                    double a = r.nextDouble(Math.PI * 2), d = rad * 0.8 * Math.sqrt(r.nextDouble());
                    l.setX(c.at().getX() + Math.cos(a) * d);
                    l.setY(c.at().getY() + r.nextDouble(0.1, live ? 1.4 : 0.5));
                    l.setZ(c.at().getZ() + Math.sin(a) * d);
                    // count 0: the offsets are the puff's velocity (a slow drift, barely rising)
                    p.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, l, 0, r.nextDouble(-0.004, 0.004), r.nextDouble(0, 0.004),
                            r.nextDouble(-0.004, 0.004), 1.0);
                }
                if (live) {
                    if (r.nextInt(6) == 0) p.playSound(c.at(), Sound.BLOCK_LAVA_POP, SoundCategory.AMBIENT, 0.5f, 0.5f);
                } else if (r.nextInt(3) == 0) {
                    p.playSound(c.at(), Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundCategory.AMBIENT, 0.6f, 0.6f);
                }
            }
        }
    }

    private void hurt() {
        long now = System.currentTimeMillis();
        for (Map.Entry<Player, Integer> e : host.runners().entrySet()) {
            Player p = e.getKey();
            Location pl = p.getLocation();
            for (Cloud c : clouds) {
                if (c.level() != e.getValue() || c.at().getWorld() != pl.getWorld()) continue;
                double dx = pl.getX() - c.at().getX(), dz = pl.getZ() - c.at().getZ(), dy = pl.getY() - c.at().getY();
                if (dx * dx + dz * dz > c.radius * c.radius || dy < -1.2 || dy > 2.0) continue;
                Long last = lastHit.get(p.getUniqueId());
                if (last != null && now - last < 3000) break;
                lastHit.put(p.getUniqueId(), now);
                Sched.entity(p, () -> host.hit(p));
                break;
            }
        }
    }

    /** For tests and the debug command: the current spots. */
    public List<Location> spots() {
        List<Location> out = new ArrayList<>();
        for (Cloud c : clouds) out.add(c.at().clone());
        return out;
    }
}
