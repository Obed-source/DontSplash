package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Color;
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
    public record Spec(int fromLevel, int perLevel, double radius, long activeMillis, long idleMillis, long warnMillis,
                       Color color, double keepAway) {
    }

    private record Cloud(int level, Location at) {
    }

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
    private long round = -1;

    public ToxicClouds(Spec spec, Host host) {
        this.spec = spec;
        this.host = host;
    }

    /** Every 5 ticks while the match is playing. */
    public void tick(long elapsed) {
        long cycle = spec.activeMillis() + spec.idleMillis();
        long r = elapsed / cycle, in = elapsed % cycle;
        if (in >= spec.activeMillis()) {
            clouds.clear();
            return;
        }
        if (r != round) {
            round = r;
            clouds.clear();
            roll();
        }
        boolean live = in >= spec.warnMillis();
        draw(live);
        if (live) hurt();
    }

    public void clear() {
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
            for (int i = 0; i < spec.perLevel(); i++) {
                double x = r.nextDouble(lv.minX(), lv.maxX()), z = r.nextDouble(lv.minZ(), lv.maxZ());
                Location probe = new Location(w, x, baseY, z);
                if (nearCheckpoint(lv, probe)) continue;
                // the surface (water or floor) has to be read on the region that owns it
                Sched.at(probe, () -> {
                    Location at = surface(w, x, z, baseY);
                    if (at != null) clouds.add(new Cloud(number, at));
                });
            }
        }
    }

    private boolean nearCheckpoint(Level lv, Location l) {
        double k = spec.keepAway() + spec.radius();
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

    private void draw(boolean live) {
        if (clouds.isEmpty()) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Particle effect = Particle.ENTITY_EFFECT;
        boolean colored = effect.getDataType() == Color.class;
        Particle.DustOptions dust = new Particle.DustOptions(spec.color(), 1.6f);
        double rad = spec.radius();
        int amount = (int) Math.max(6, rad * rad * (live ? 4 : 1.5));
        for (Player p : host.audience()) {
            for (Cloud c : clouds) {
                if (c.at().getWorld() != p.getWorld() || c.at().distanceSquared(p.getLocation()) > 56 * 56) continue;
                Location l = c.at().clone();
                for (int i = 0; i < amount; i++) {
                    double a = r.nextDouble(Math.PI * 2), d = rad * Math.sqrt(r.nextDouble());
                    l.setX(c.at().getX() + Math.cos(a) * d);
                    l.setY(c.at().getY() + r.nextDouble(0.05, live ? 0.9 : 0.3));
                    l.setZ(c.at().getZ() + Math.sin(a) * d);
                    if (colored) p.spawnParticle(effect, l, 1, 0, 0, 0, 0, spec.color());
                    else p.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, dust);
                }
                if (live) {
                    // the rim, so the edge of the danger is readable
                    for (int i = 0; i < 10; i++) {
                        double a = r.nextDouble(Math.PI * 2);
                        l.setX(c.at().getX() + Math.cos(a) * rad);
                        l.setY(c.at().getY() + 0.1);
                        l.setZ(c.at().getZ() + Math.sin(a) * rad);
                        p.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, dust);
                    }
                    if (r.nextInt(6) == 0) p.playSound(c.at(), Sound.BLOCK_LAVA_POP, SoundCategory.AMBIENT, 0.5f, 0.5f);
                } else if (r.nextInt(3) == 0) {
                    p.playSound(c.at(), Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundCategory.AMBIENT, 0.6f, 0.6f);
                }
            }
        }
    }

    private void hurt() {
        long now = System.currentTimeMillis();
        double r2 = spec.radius() * spec.radius();
        for (Map.Entry<Player, Integer> e : host.runners().entrySet()) {
            Player p = e.getKey();
            Location pl = p.getLocation();
            for (Cloud c : clouds) {
                if (c.level() != e.getValue() || c.at().getWorld() != pl.getWorld()) continue;
                double dx = pl.getX() - c.at().getX(), dz = pl.getZ() - c.at().getZ(), dy = pl.getY() - c.at().getY();
                if (dx * dx + dz * dz > r2 || dy < -1.2 || dy > 2.0) continue;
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
