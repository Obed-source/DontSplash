package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.util.Sched;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Bat;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Bats of one match: now and then a small flock bursts out around a runner, inside the zone of
 * their level, flutters around for a while and is gone. Every so often (on any level) they all
 * attack at once: a terrifying screech and every bat dives at the runners, shoving them a little
 * (no damage), for a few seconds; then they scatter and leave. Only the match sees and hears it,
 * so matches sharing an arena never meet each other's bats.
 */
public final class Bats {
    /** game.yml ambience.bats. */
    public record Spec(int fromLevel, long everyMillis, double chance, int min, int max, int maxAlive, long lifetimeMillis) {
    }

    private static final double DIVE_SPEED = 0.6, HIT_RANGE = 1.4;
    private static final long HIT_COOLDOWN = 600;

    private final Spec spec;
    private final Settings.BatAttackSettings attack;
    private final Arena arena;
    private final Supplier<Map<Player, Integer>> runners;
    private final Supplier<Collection<Player>> audience;
    /** Live bats and the time they go away. */
    private final Map<Bat, Long> alive = new ConcurrentHashMap<>();
    private long nextTry;

    // ---- attack
    private long nextAttack = -1;
    private volatile ScheduledTask attackTask;
    private final Map<UUID, Long> lastHit = new ConcurrentHashMap<>();

    public Bats(Spec spec, Settings.BatAttackSettings attack, Arena arena, Supplier<Map<Player, Integer>> runners,
                Supplier<Collection<Player>> audience) {
        this.spec = spec;
        this.attack = attack;
        this.arena = arena;
        this.runners = runners;
        this.audience = audience;
    }

    /** Every 5 ticks while the match is playing. */
    public void tick(long elapsed) {
        long now = System.currentTimeMillis();
        Collection<Player> watchers = audience.get();
        for (Map.Entry<Bat, Long> e : alive.entrySet()) {
            Bat b = e.getKey();
            if (!b.isValid() || now >= e.getValue()) {
                alive.remove(b);
                Sched.entity(b, b::remove);
                continue;
            }
            // spectators who joined later
            for (Player p : watchers) if (p.getWorld() == b.getWorld() && !p.canSee(b)) p.showEntity(Sched.plugin(), b);
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (attack.enabled()) {
            if (nextAttack < 0) nextAttack = elapsed + r.nextLong(attack.minMillis(), attack.maxMillis() + 1);
            if (attackTask == null && elapsed >= nextAttack) {
                startAttack(watchers, now);
                nextAttack = elapsed + attack.durationMillis() + r.nextLong(attack.minMillis(), attack.maxMillis() + 1);
            }
        }
        if (elapsed < nextTry) return;
        nextTry = elapsed + spec.everyMillis();
        for (Map.Entry<Player, Integer> e : runners.get().entrySet()) {
            if (e.getValue() < spec.fromLevel() || r.nextDouble() >= spec.chance()) continue;
            if (alive.size() >= spec.maxAlive()) return;
            Level lv = arena.level(e.getValue());
            if (lv == null || !lv.hasZone()) continue;
            int flock = spec.min() + (spec.max() > spec.min() ? r.nextInt(spec.max() - spec.min() + 1) : 0);
            flock = Math.min(flock, spec.maxAlive() - alive.size());
            Location at = around(e.getKey().getLocation(), 4, 10);
            if (!lv.inZone(at)) continue;
            int count = flock;
            Sched.at(at, () -> spawnFlock(at, count, watchers, now + spec.lifetimeMillis()));
        }
    }

    /** Match over: every bat goes, an attack in progress stops. */
    public void clear() {
        ScheduledTask t = attackTask;
        if (t != null) t.cancel();
        attackTask = null;
        for (Bat b : alive.keySet()) if (b.isValid()) Sched.entity(b, b::remove);
        alive.clear();
    }

    // ================================================================== attack

    /** The bats of the match (and a few more around every runner) dive at the runners. */
    private void startAttack(Collection<Player> watchers, long now) {
        Map<Player, Integer> targets = runners.get();
        if (targets.isEmpty()) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        long until = now + attack.durationMillis();
        for (Player p : targets.keySet()) {
            Location at = around(p.getLocation(), 3, 6);
            Sched.at(at, () -> spawnFlock(at, attack.extraPerRunner(), watchers, until + 3000));
        }
        // the screech: only this match hears it
        for (Player p : watchers) {
            Sched.entity(p, () -> {
                p.playSound(p, Sound.ENTITY_GHAST_SCREAM, SoundCategory.HOSTILE, 0.8f, 0.5f);
                p.playSound(p, Sound.ENTITY_PHANTOM_SWOOP, SoundCategory.HOSTILE, 1.0f, 0.6f);
                p.playSound(p, Sound.ENTITY_BAT_TAKEOFF, SoundCategory.HOSTILE, 1.0f, 0.5f);
            });
        }
        int[] ticks = {0};
        int total = (int) (attack.durationMillis() / 50);
        attackTask = Sched.globalTimer(t -> {
            if (++ticks[0] > total) {
                t.cancel();
                attackTask = null;
                scatter();
                return;
            }
            dive(runners.get(), ticks[0]);
            if (ticks[0] % 8 == 0) {
                for (Player p : audience.get()) {
                    float pitch = 0.5f + r.nextFloat() * 0.6f;
                    Sched.entity(p, () -> p.playSound(p, r.nextBoolean() ? Sound.ENTITY_BAT_HURT : Sound.ENTITY_BAT_AMBIENT,
                            SoundCategory.HOSTILE, 1.0f, pitch));
                }
            }
        }, 1L, 1L);
    }

    /** One tick of the attack: every bat flies at the closest runner and shoves them on contact. */
    private void dive(Map<Player, Integer> targets, int tick) {
        long now = System.currentTimeMillis();
        for (Bat b : alive.keySet()) {
            if (!b.isValid()) continue;
            Location bl = b.getLocation();
            Player best = null;
            double bestD = 24 * 24;
            for (Player p : targets.keySet()) {
                if (p.getWorld() != bl.getWorld()) continue;
                double d = p.getEyeLocation().distanceSquared(bl);
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
            if (best == null) continue;
            Player target = best;
            Vector to = target.getEyeLocation().toVector().subtract(bl.toVector());
            if (to.lengthSquared() < 1e-4) continue;
            // a little wobble so the swarm does not fly in one line
            Vector v = to.normalize().multiply(DIVE_SPEED).add(new Vector(Math.sin(tick * 0.7 + b.getEntityId()) * 0.15, 0,
                    Math.cos(tick * 0.6 + b.getEntityId()) * 0.15));
            Sched.entity(b, () -> b.setVelocity(v));
            if (bestD > HIT_RANGE * HIT_RANGE) continue;
            Long last = lastHit.get(target.getUniqueId());
            if (last != null && now - last < HIT_COOLDOWN) continue;
            lastHit.put(target.getUniqueId(), now);
            Vector push = to.clone().setY(0);
            push = push.lengthSquared() < 1e-4 ? new Vector(0, 0, 0) : push.normalize().multiply(attack.push());
            Vector shove = push.setY(0.18);
            float yaw = bl.getYaw();
            Sched.entity(target, () -> {
                if (!target.isOnline() || target.isDead()) return;
                target.setVelocity(target.getVelocity().add(shove));
                target.playSound(target, Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, SoundCategory.HOSTILE, 0.7f, 1.4f);
                try {
                    target.playHurtAnimation(yaw);
                } catch (NoSuchMethodError ignored) {
                    // older API: no hurt tilt, the shove is enough
                }
            });
        }
    }

    /** Attack over: the bats fly up and away and are gone a moment later. */
    private void scatter() {
        long gone = System.currentTimeMillis() + 1500;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (Map.Entry<Bat, Long> e : alive.entrySet()) {
            Bat b = e.getKey();
            if (!b.isValid()) continue;
            e.setValue(Math.min(e.getValue(), gone));
            Vector up = new Vector(r.nextDouble(-0.4, 0.4), 0.7, r.nextDouble(-0.4, 0.4));
            Sched.entity(b, () -> b.setVelocity(up));
        }
    }

    // ================================================================== spawning

    private static Location around(Location center, double min, double max) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double a = r.nextDouble(Math.PI * 2), d = r.nextDouble(min, max);
        return center.clone().add(Math.cos(a) * d, r.nextDouble(2, 4.5), Math.sin(a) * d);
    }

    private void spawnFlock(Location at, int count, Collection<Player> watchers, long goneAt) {
        World w = at.getWorld();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            Location l = at.clone().add(r.nextDouble(-1.2, 1.2), r.nextDouble(-0.6, 0.6), r.nextDouble(-1.2, 1.2));
            if (!open(l.getBlock())) continue;
            Bat bat = w.spawn(l, Bat.class, b -> {
                b.setVisibleByDefault(false);
                b.setPersistent(false);
                b.setRemoveWhenFarAway(false);
                b.setAwake(true);
            });
            for (Player p : watchers) if (p.getWorld() == w) p.showEntity(Sched.plugin(), bat);
            alive.put(bat, goneAt + r.nextLong(0, 5000));
        }
    }

    private static boolean open(Block b) {
        return b.isPassable() && b.getType() != Material.WATER && b.getType() != Material.LAVA
                && b.getRelative(0, 1, 0).isPassable();
    }
}
