package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.creature.cascaron.Cascaron;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntFunction;

/**
 * Fear of one match. The closer a runner's level creature is (or for a few seconds after it heard
 * them), the stronger it gets, and only that runner feels it:
 * <ul>
 *   <li>the screen goes red at the edges (a world border warning only they get; their real border
 *       is untouched), deeper red the closer it is;</li>
 *   <li>a loud heartbeat (several heartbeats layered, master volume), faster and faster;</li>
 *   <li>heavy breathing once it is fairly close;</li>
 *   <li>the screen shakes (the hit tilt, no damage) when it is right there.</li>
 * </ul>
 */
public final class Fear {
    /** Seconds the heart keeps racing after the creature heard you. */
    private static final long RACING_MILLIS = 4000;
    private static final double BORDER_HALF = 1000;

    private static final class State {
        long nextBeat, nextBreath, nextShake, racingUntil;
        boolean red;
    }

    private final Settings.FearSettings spec;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();
    /** The black gloom overlay sits on top of the red: it comes off while afraid and back after. */
    private final java.util.function.Consumer<Player> gloomOn, gloomOff;

    public Fear(Settings.FearSettings spec, java.util.function.Consumer<Player> gloomOn, java.util.function.Consumer<Player> gloomOff) {
        this.spec = spec;
        this.gloomOn = gloomOn;
        this.gloomOff = gloomOff;
    }

    /** Every 5 ticks: each runner against the creature of their own level. */
    public void tick(Map<Player, Integer> runners, IntFunction<Cascaron> creatureOf) {
        if (!spec.enabled()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<Player, Integer> e : runners.entrySet()) {
            Player p = e.getKey();
            State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
            double c = closeness(p, creatureOf.apply(e.getValue()));
            if (st.racingUntil > now) c = Math.max(c, 0.85);
            if (c <= 0) {
                calm(p, st);
                continue;
            }
            feel(p, st, c, now);
        }
        // runners that are gone (next level of nothing, out, left): calm them down
        for (Map.Entry<UUID, State> e : states.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
                states.remove(e.getKey());
            } else if (!runners.containsKey(p)) {
                calm(p, e.getValue());
            }
        }
    }

    /** The creature heard a noise this player made: their heart races, a jolt shakes the screen. */
    public void alert(Player p) {
        if (!spec.enabled()) return;
        long now = System.currentTimeMillis();
        State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        boolean fresh = st.racingUntil < now;
        st.racingUntil = now + RACING_MILLIS;
        if (!fresh) return;
        st.nextBeat = 0;
        Sched.entity(p, () -> {
            if (!p.isOnline()) return;
            p.playSound(p, Sound.ENTITY_WARDEN_LISTENING_ANGRY, SoundCategory.MASTER, 1f, 0.6f);
            if (spec.shake()) {
                p.playHurtAnimation(ThreadLocalRandom.current().nextFloat() * 360f);
                Sched.entityLater(p, () -> {
                    if (p.isOnline()) p.playHurtAnimation(ThreadLocalRandom.current().nextFloat() * 360f);
                }, 4L);
            }
        });
    }

    /** The player leaves the match: everything off. */
    public void reset(Player p) {
        State st = states.remove(p.getUniqueId());
        if (st != null && st.red) Sched.entity(p, () -> p.setWorldBorder(null));
    }

    /** Match over. */
    public void clear() {
        for (UUID id : states.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) reset(p);
        }
        states.clear();
    }

    // ==================================================================

    /** 0 = no creature near, 1 = on top of you. */
    private double closeness(Player p, Cascaron c) {
        if (c == null || !c.isSpawned() || c.world() != p.getWorld()) return 0;
        double d = c.location().distance(p.getLocation());
        return d < spec.radius() ? 1 - d / spec.radius() : 0;
    }

    private void calm(Player p, State st) {
        if (!st.red) return;
        st.red = false;
        Sched.entity(p, () -> {
            if (!p.isOnline()) return;
            p.setWorldBorder(null);
            gloomOn.accept(p);
        });
    }

    private void feel(Player p, State st, double c, long now) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        boolean beat = now >= st.nextBeat;
        if (beat) st.nextBeat = now + (long) (1100 - 800 * c);          // 1.1 s .. 0.3 s
        boolean breath = spec.breathing() && c >= 0.35 && now >= st.nextBreath;
        if (breath) st.nextBreath = now + (long) (2600 - 1500 * c);     // 2.1 s .. 1.1 s
        boolean shake = spec.shake() && c >= 0.65 && now >= st.nextShake;
        if (shake) st.nextShake = now + (long) (1000 - 1200 * (c - 0.65));
        st.red = spec.redScreen();
        float beatPitch = (float) (0.75 + 0.4 * c), breathPitch = (float) (0.75 + 0.3 * c);
        float breathVolume = (float) Math.min(1, 0.5 + 0.6 * c);
        int layers = spec.heartbeatLayers();
        float tilt = r.nextFloat() * 360f;
        double redness = Math.min(0.92, 0.3 + 0.62 * c);
        Sched.entity(p, () -> {
            if (!p.isOnline()) return;
            if (spec.redScreen()) {
                gloomOff.accept(p);
                p.setWorldBorder(redBorder(p.getLocation(), redness));
            }
            if (beat) for (int i = 0; i < layers; i++) p.playSound(p, Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.MASTER, 1f, beatPitch);
            if (breath) p.playSound(p, Sound.ENTITY_PLAYER_BREATH, SoundCategory.MASTER, breathVolume, breathPitch);
            if (shake) p.playHurtAnimation(tilt);
        });
    }

    /**
     * A border far away around the player whose warning zone reaches them: the client tints the
     * screen edges red, {@code redness} (0..1) = how deep. Only this player gets it.
     */
    private static WorldBorder redBorder(Location at, double redness) {
        WorldBorder b = Bukkit.createWorldBorder();
        b.setCenter(at.getX(), at.getZ());
        b.setSize(BORDER_HALF * 2);
        b.setWarningTime(0);
        // the client's red = 1 - distanceToBorder / warningDistance
        b.setWarningDistance((int) Math.min(Integer.MAX_VALUE / 2.0, BORDER_HALF / (1 - redness)));
        return b;
    }
}
