package io.github.obedsource.dontsplash.creature.cascaron;

import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.creature.CreatureHost;
import io.github.obedsource.nukycore.anim.Animator;
import io.github.obedsource.nukycore.engine.EntityBehavior;
import io.github.obedsource.nukycore.engine.ModelEntity;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * El Cascaron hunting one level of one match. It is blind and cannot be hurt: it drifts around
 * until it hears a noise in its zone, screeches and runs there. A running player of its level in
 * the water near that spot gets snatched (the screamer) and {@link CreatureHost#strike} decides
 * whether a totem saves them. Everything it makes (sounds, particles, darkness) reaches only the
 * players of its match.
 */
final class CascaronBehavior implements EntityBehavior {
    private enum Mode { SPAWNING, WANDER, INVESTIGATE, SEARCH, ATTACK, GRAB, ROAR }

    private static final String S = "nukyhorror:cascaron.";
    private static final int ROAR_TICKS = 52;
    private static final int ATTACK_TICKS = 18;
    private static final int ATTACK_HIT_TICK = 7;
    private static final int GRAB_BURST_TICK = 18;
    private static final int GRAB_KILL_TICK = 50;
    private static final double HOLD_FORWARD = 1.5, HOLD_FEET = 0.48;

    private final Supplier<Settings> settings;
    private final CreatureHost host;
    private final ScreamerMask masks;
    private Mode mode = Mode.SPAWNING;
    private Mode afterRoar = Mode.WANDER;
    private int modeTicks;
    private int ambientIn = 80;
    private int wanderIn;
    private Location home;

    private Block noise;
    private Player victim;
    private Location grabFrom;
    private double walked;
    private double lastX, lastZ;
    private boolean hasLast;

    CascaronBehavior(Supplier<Settings> settings, CreatureHost host, ScreamerMask masks) {
        this.settings = settings;
        this.host = host;
        this.masks = masks;
    }

    String describe() {
        return mode.name().toLowerCase() + (noise != null ? " -> " + noise.getX() + " " + noise.getY() + " " + noise.getZ() : "");
    }

    private Settings.CreatureSettings cs() {
        return settings.get().creature;
    }

    // ================================================================== hearing

    boolean hear(ModelEntity e, Block at) {
        if (mode == Mode.SPAWNING || mode == Mode.ATTACK || mode == Mode.GRAB || e.isDying()) return false;
        boolean fresh = noise == null || mode == Mode.WANDER || mode == Mode.SEARCH;
        noise = at;
        Location here = e.location();
        e.lookAt(at.getLocation().add(0.5, 0.5, 0.5));
        if (mode == Mode.ROAR) {
            afterRoar = Mode.INVESTIGATE;
            return true;
        }
        if (fresh) sound(here, "screech", 1.6f, 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f);
        set(Mode.INVESTIGATE);
        return true;
    }

    // ================================================================== lifecycle

    @Override
    public void onSpawn(ModelEntity e) {
        Location l = e.location();
        home = l.clone();
        set(Mode.SPAWNING);
        e.motion().stay();
        sound(l, "roar", 1.6f, 0.62f);
        sound(l, "click", 1.0f, 0.8f);
        Block feet = l.getBlock();
        if (feet.getType() == Material.WATER) {
            host.particle(Particle.SPLASH, l.clone().add(0, 1, 0), 200, 2.0, 0.5, 2.0, 0.2);
            host.particle(Particle.BUBBLE_COLUMN_UP, l.clone().add(0, 0.5, 0), 80, 1.8, 0.6, 1.8, 0.1);
        } else {
            Block below = l.clone().subtract(0, 0.5, 0).getBlock();
            host.particle(Particle.BLOCK, l.clone().add(0, 0.3, 0), 140, 2.0, 0.3, 2.0, 0.1, below.getBlockData());
        }
    }

    @Override
    public void onTick(ModelEntity e) {
        Settings.CreatureSettings s = cs();
        Location here = e.location();
        modeTicks++;
        trackSteps(here);
        switch (mode) {
            case SPAWNING -> {
                e.motion().stay();
                if (modeTicks >= 48) set(Mode.WANDER);
            }
            case WANDER -> wander(e, here);
            case INVESTIGATE -> investigate(e, s, here);
            case SEARCH -> search(e, s, here);
            case ATTACK -> attacking(e, here);
            case GRAB -> grabbing(e, here);
            case ROAR -> roaring(e, s, here);
        }
        ambience(here);
    }

    // ================================================================== modes

    private void wander(ModelEntity e, Location here) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        boolean moving = e.motion().active();
        if (--wanderIn > 0 && !(moving && e.pathDone() && wanderIn > 8)) return;
        if (moving && r.nextDouble() < 0.1) {
            wanderIn = 25 + r.nextInt(35);
            e.motion().stay();
            e.lookAt(here.clone().add(r.nextDouble(-6, 6), 1, r.nextDouble(-6, 6)));
            return;
        }
        wanderIn = 90 + r.nextInt(90);
        Location base = home != null && home.getWorld() == here.getWorld() && home.distanceSquared(here) < 36 * 36 ? home : here;
        double a = r.nextDouble(Math.PI * 2), d = 6 + r.nextDouble(12);
        Location to = new Location(here.getWorld(), base.getX() - Math.sin(a) * d, here.getY(), base.getZ() + Math.cos(a) * d);
        e.motion().pace(1.0);
        e.motion().moveTo(to);
        e.motion().stopDistance(1.2);
        e.clearLook();
    }

    private void investigate(ModelEntity e, Settings.CreatureSettings s, Location here) {
        if (noise == null) {
            set(Mode.WANDER);
            return;
        }
        Location goal = noise.getLocation().add(0.5, 0, 0.5);
        goal.setY(here.getY());
        e.motion().pace(Math.max(1.0, s.runSpeed() * host.speedMultiplier() / s.wanderSpeed()));
        e.motion().moveTo(goal);
        e.motion().stopDistance(0.6);
        e.lookAt(noise.getLocation().add(0.5, 0.5, 0.5));

        if (flat(here, goal) <= host.killRadius() + s.attackRange()) {
            Player p = victimNear(here, s);
            if (p != null) {
                victim = p;
                set(Mode.ATTACK);
                e.motion().stay();
                e.play("attack", Animator.ACTION, 0.08f, 1.15f);
                sound(here, "screech", 1.2f, 1.3f);
                return;
            }
        }
        if ((e.pathDone() && modeTicks > 6) || modeTicks > 20 * 25) {
            set(Mode.SEARCH);
            e.motion().stay();
            sound(here, "click", 1.0f, 0.8f);
        }
    }

    private void search(ModelEntity e, Settings.CreatureSettings s, Location here) {
        e.motion().stay();
        if (modeTicks % 18 == 1 && noise != null) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            e.lookAt(noise.getLocation().add(0.5 + r.nextDouble(-3, 3), 0.3, 0.5 + r.nextDouble(-3, 3)));
            if (r.nextBoolean()) sound(here, "breath", 1.0f, 0.9f + r.nextFloat() * 0.2f);
        }
        if (noise != null) {
            Player p = victimNear(here, s);
            if (p != null) {
                victim = p;
                set(Mode.ATTACK);
                e.play("attack", Animator.ACTION, 0.08f, 1.15f);
                return;
            }
        }
        if (modeTicks >= s.searchTicks()) {
            noise = null;
            e.clearLook();
            set(Mode.WANDER);
            wanderIn = 10;
        }
    }

    private void attacking(ModelEntity e, Location here) {
        e.motion().stay();
        if (victim != null) e.lookAt(victim);
        if (modeTicks == 2) sound(here, "swipe", 1.3f, 0.75f);
        if (modeTicks == ATTACK_HIT_TICK) {
            if (victim != null && victim.isValid() && noise != null && isVictim(victim, here, cs(), 1.5)) {
                startGrab(e, here);
                return;
            }
            Location claw = e.bonePoint("hand_r", 0, 0, 2);
            if (claw.getBlock().getType() == Material.WATER) {
                host.particle(Particle.SPLASH, claw.clone().add(0, 0.8, 0), 120, 0.8, 0.3, 0.8, 0.3);
                host.sound(claw, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.HOSTILE, 1.4f, 0.6f);
            } else {
                Block b = claw.clone().subtract(0, 0.4, 0).getBlock();
                if (!b.isPassable()) host.particle(Particle.BLOCK, claw, 40, 0.8, 0.2, 0.8, 0.1, b.getBlockData());
            }
            host.particle(Particle.SWEEP_ATTACK, claw.clone().add(0, 1, 0), 2, 0.5, 0.3, 0.5, 0);
        }
        if (modeTicks >= ATTACK_TICKS) {
            victim = null;
            set(Mode.SEARCH);
        }
    }

    // ================================================================== the screamer

    private void startGrab(ModelEntity e, Location here) {
        set(Mode.GRAB);
        e.motion().stay();
        e.play("grab", Animator.ACTION, 0.06f, 1f);
        grabFrom = victim.getLocation();
        if (!victim.getPassengers().isEmpty()) victim.eject();   // spectators riding them
        victim.removePotionEffect(PotionEffectType.DARKNESS);
        victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, GRAB_KILL_TICK + 12, 10, false, false, false));
        victim.playSound(victim.getLocation(), S + "click", SoundCategory.HOSTILE, 1.6f, 0.6f);
        victim.playSound(victim.getLocation(), Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.HOSTILE, 1.2f, 0.5f);
        sound(here, "breath", 1.4f, 0.7f);
        if (grabFrom.getBlock().getType() == Material.WATER) {
            host.particle(Particle.SPLASH, grabFrom.clone().add(0, 1, 0), 120, 0.6, 0.4, 0.6, 0.3);
        }
    }

    private void grabbing(ModelEntity e, Location here) {
        e.motion().stay();
        Player v = victim;
        if (v == null || !v.isOnline() || v.isDead() || !host.isTarget(v) || v.getWorld() != here.getWorld()) {
            e.stop(Animator.ACTION, 0.5f);
            release(v);
            victim = null;
            set(Mode.SEARCH);
            return;
        }
        double yr = Math.toRadians(e.yaw());
        double fx = -Math.sin(yr), fz = Math.cos(yr);
        float k = e.type.size;
        Location hold = new Location(here.getWorld(), here.getX() + fx * HOLD_FORWARD * k, here.getY() + HOLD_FEET * k,
                here.getZ() + fz * HOLD_FORWARD * k);
        double ease = Math.min(1.0, modeTicks / 5.0);
        Location at = grabFrom.clone();
        at.setX(grabFrom.getX() + (hold.getX() - grabFrom.getX()) * ease);
        at.setY(grabFrom.getY() + (hold.getY() - grabFrom.getY()) * ease);
        at.setZ(grabFrom.getZ() + (hold.getZ() - grabFrom.getZ()) * ease);
        Location eye = e.bonePoint("eye", 0, 0, 0.6f);
        Location cam = at.clone().add(0, v.getEyeHeight(), 0);
        double dx = eye.getX() - cam.getX(), dy = eye.getY() - cam.getY(), dz = eye.getZ() - cam.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (modeTicks >= GRAB_BURST_TICK) {
            float amp = modeTicks < GRAB_BURST_TICK + 6 ? 6f : 3f;
            yaw += (float) r.nextDouble(-amp, amp);
            pitch += (float) r.nextDouble(-amp, amp);
        } else if (modeTicks > 6) {
            yaw += (float) r.nextDouble(-0.4, 0.4);
            pitch += (float) r.nextDouble(-0.4, 0.4);
        }
        at.setYaw(yaw);
        at.setPitch(pitch);
        v.teleport(at);
        v.setVelocity(new Vector());
        v.setFallDistance(0);

        if (modeTicks == 8) v.playSound(v.getLocation(), S + "growl", SoundCategory.HOSTILE, 1.4f, 0.75f);
        if (modeTicks == GRAB_BURST_TICK) {
            if (host.screamer() && masks != null) masks.put(v);
            v.playSound(v.getLocation(), S + "roar", SoundCategory.HOSTILE, 2.0f, 1.18f);
            v.playSound(v.getLocation(), S + "screech", SoundCategory.HOSTILE, 2.0f, 1.0f);
            v.playSound(v.getLocation(), Sound.ENTITY_GHAST_SCREAM, SoundCategory.HOSTILE, 1.0f, 0.5f);
            sound(here, "roar", 2.2f, 1.0f);
            host.particle(Particle.LARGE_SMOKE, eye, 20, 0.4, 0.4, 0.4, 0.05);
            host.particle(Particle.DUST, eye, 30, 0.6, 0.6, 0.6, 0, new Particle.DustOptions(Color.fromRGB(0x5a, 0x04, 0x06), 1.8f));
        }
        if (modeTicks == GRAB_KILL_TICK) {
            release(v);
            e.stop(Animator.ACTION, 0.5f);
            boolean out = host.strike(v, e);
            if (out) {
                host.particle(Particle.BLOCK, at.clone().add(0, 1, 0), 40, 0.3, 0.5, 0.3, 0.1, Material.REDSTONE_BLOCK.createBlockData());
            }
            victim = null;
            noise = null;
            if (out) startRoar(e, Mode.WANDER);
            else {
                set(Mode.SEARCH);
                modeTicks = Math.max(0, cs().searchTicks() - 30);
            }
        }
    }

    private void release(Player v) {
        if (v == null) return;
        if (masks != null) masks.take(v);
        v.removePotionEffect(PotionEffectType.SLOWNESS);
    }

    /** The match ended or the victim left while being held. */
    void releaseAll() {
        release(victim);
        victim = null;
    }

    private void startRoar(ModelEntity e, Mode then) {
        afterRoar = then;
        set(Mode.ROAR);
        e.motion().stay();
        e.play("roar", Animator.ACTION, 0.25f, 1f);
    }

    private void roaring(ModelEntity e, Settings.CreatureSettings s, Location here) {
        e.motion().stay();
        if (modeTicks == 8) {
            sound(here, "roar", 2.2f, 0.9f + ThreadLocalRandom.current().nextFloat() * 0.15f);
            Location mouth = e.bonePoint("eye", 0, 0, 2f);
            host.particle(Particle.LARGE_SMOKE, mouth, 30, 0.8, 0.6, 0.8, 0.04);
            if (s.darknessRadius() > 0) {
                double r2 = s.darknessRadius() * s.darknessRadius();
                for (Player p : host.audience()) {
                    if (p.getWorld() != here.getWorld() || p.getLocation().distanceSquared(here) > r2 || !host.isTarget(p)) continue;
                    p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 120, 0, false, false, true));
                }
            }
        }
        if (modeTicks >= 12 && modeTicks <= 40 && modeTicks % 6 == 0) splashAround(here, 2.5, 30);
        if (modeTicks >= ROAR_TICKS) {
            Mode next = afterRoar == Mode.INVESTIGATE && noise != null ? Mode.INVESTIGATE : Mode.WANDER;
            if (next == Mode.INVESTIGATE) sound(here, "screech", 1.5f, 0.9f);
            set(next);
        }
    }

    // ================================================================== reactions

    @Override
    public boolean onDamage(ModelEntity e, EntityDamageEvent ev, Entity attacker) {
        Entity src = attacker instanceof Projectile pr && pr.getShooter() instanceof Entity sh ? sh : attacker;
        if (src instanceof Player p && !e.isDying()) {
            if (host.isTarget(p)) {
                if (ThreadLocalRandom.current().nextInt(3) == 0) sound(e.location(), "hurt", 1.2f, 1.3f);
                hear(e, p.getLocation().getBlock());
            } else if (e.canSee(p)) {
                host.spectate(p, e);
            }
        }
        return false;
    }

    @Override
    public void onInteract(ModelEntity e, Player player) {
        if (!host.isTarget(player) && e.canSee(player)) host.spectate(player, e);
    }

    @Override
    public Location respawnLocation(ModelEntity e, Location lastKnown) {
        return lastKnown;
    }

    @Override
    public void onRemove(ModelEntity e) {
        releaseAll();
    }

    // ================================================================== ambience, steps

    private void trackSteps(Location here) {
        if (hasLast) {
            double dx = here.getX() - lastX, dz = here.getZ() - lastZ;
            double v = Math.sqrt(dx * dx + dz * dz);
            if (v < 3) walked += v;
        }
        lastX = here.getX();
        lastZ = here.getZ();
        hasLast = true;
    }

    private void ambience(Location here) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        boolean run = mode == Mode.INVESTIGATE;
        double stride = run ? 1.8 : 1.0;
        if (walked >= stride) {
            walked = 0;
            boolean water = here.getBlock().getType() == Material.WATER;
            if (water) {
                host.sound(here, run ? Sound.ENTITY_PLAYER_SPLASH : Sound.ENTITY_GENERIC_SWIM, SoundCategory.HOSTILE,
                        run ? 0.9f : 0.5f, 0.55f + r.nextFloat() * 0.2f);
                splashAround(here, 3.2, run ? 26 : 8);
            } else {
                Block b = here.clone().subtract(0, 0.4, 0).getBlock();
                if (!b.isPassable()) {
                    double a = r.nextDouble(Math.PI * 2);
                    Location at = here.clone().add(Math.cos(a) * 3, 0.15, Math.sin(a) * 3);
                    host.particle(Particle.BLOCK, at, run ? 14 : 6, 0.4, 0.05, 0.4, 0.05, b.getBlockData());
                }
            }
            sound(here, "step", run ? 1.0f : 0.6f, (run ? 0.9f : 0.75f) + r.nextFloat() * 0.2f);
        }
        if (--ambientIn > 0) return;
        switch (mode) {
            case WANDER -> {
                ambientIn = 90 + r.nextInt(160);
                double roll = r.nextDouble();
                if (roll < 0.4) sound(here, "growl", 1.0f, 0.8f + r.nextFloat() * 0.25f);
                else if (roll < 0.75) sound(here, "click", 0.9f, 0.8f + r.nextFloat() * 0.4f);
                else sound(here, "breath", 0.9f, 0.85f + r.nextFloat() * 0.2f);
            }
            case INVESTIGATE -> {
                ambientIn = 30 + r.nextInt(40);
                sound(here, r.nextDouble() < 0.5 ? "growl" : "click", 1.2f, 0.95f + r.nextFloat() * 0.25f);
            }
            case SEARCH -> {
                ambientIn = 25 + r.nextInt(30);
                sound(here, "click", 1.0f, 0.7f + r.nextFloat() * 0.4f);
            }
            default -> ambientIn = 20;
        }
    }

    // ================================================================== helpers

    private void set(Mode m) {
        mode = m;
        modeTicks = 0;
    }

    private Player victimNear(Location here, Settings.CreatureSettings s) {
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : host.audience()) {
            if (!isVictim(p, here, s, 0)) continue;
            double d = flat(here, p.getLocation());
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    private boolean isVictim(Player p, Location here, Settings.CreatureSettings s, double slack) {
        if (!host.isTarget(p) || p.isDead() || noise == null || p.getWorld() != here.getWorld()) return false;
        if (!inWater(p)) return false;
        Location pl = p.getLocation();
        Location n = noise.getLocation().add(0.5, 0, 0.5);
        if (flat(pl, n) > host.killRadius() + slack || Math.abs(pl.getY() - n.getY()) > 4) return false;
        return flat(pl, here) <= s.attackRange() + slack && Math.abs(pl.getY() - here.getY()) < 5;
    }

    static boolean inWater(Player p) {
        return isWater(p.getLocation().getBlock());
    }

    static boolean isWater(Block b) {
        Material m = b.getType();
        return m == Material.WATER || m == Material.BUBBLE_COLUMN;
    }

    private static double flat(Location a, Location b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void splashAround(Location at, double radius, int count) {
        Block feet = at.getBlock();
        if (feet.getType() == Material.WATER || feet.getRelative(0, 1, 0).getType() == Material.WATER) {
            Location top = at.clone();
            Block b = feet;
            while (b.getRelative(0, 1, 0).getType() == Material.WATER && b.getY() - feet.getY() < 6) b = b.getRelative(0, 1, 0);
            top.setY(b.getY() + 1.0);
            host.particle(Particle.SPLASH, top, count * 3, radius * 0.6, 0.1, radius * 0.6, 0.2);
            host.particle(Particle.BUBBLE, at.clone().add(0, 0.5, 0), count, radius * 0.5, 0.4, radius * 0.5, 0.05);
        } else {
            Block below = at.clone().subtract(0, 0.5, 0).getBlock();
            if (!below.isPassable()) host.particle(Particle.BLOCK, at.clone().add(0, 0.2, 0), count, radius * 0.6, 0.1, radius * 0.6, 0.05,
                    below.getBlockData());
        }
    }

    private void sound(Location l, String name, float volume, float pitch) {
        host.sound(l, S + name, SoundCategory.HOSTILE, volume, pitch);
    }
}
