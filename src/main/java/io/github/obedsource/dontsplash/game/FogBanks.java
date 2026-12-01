package io.github.obedsource.dontsplash.game;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/**
 * The fog: soft mist puffs around the player, only they see them. The puffs are the campfire
 * signal smoke particle, retextured by the resource pack (particles/campfire_signal_smoke.json ->
 * nukyhorror:fog0-3): it lives ~15 s, barely rises and fades out by itself. Particles are drawn
 * after water and glass, so unlike entities they never cut holes in the water behind them.
 * New puffs lean to where the player looks, so they always walk into the mist.
 */
public final class FogBanks {
    /** How the fog looks (game.yml hazards.fog). The colour is in the texture; kept for the config. */
    public record Spec(int puffsPerSecond, double radius, Color color, double drift) {
    }

    /** Every 5 ticks while the player runs a foggy level. */
    public void update(Player p, Spec spec) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        // puffs per call = per second / 4, with the remainder rolled
        double want = spec.puffsPerSecond() / 4.0;
        int n = (int) want + (r.nextDouble() < want - (int) want ? 1 : 0);
        Location at = p.getLocation();
        double facing = Math.toRadians(at.getYaw() + 90);
        Location l = at.clone();
        for (int i = 0; i < n; i++) {
            double angle, dist;
            if (r.nextDouble() < 0.65) {
                angle = facing + r.nextDouble(-1.6, 1.6);
                dist = spec.radius() * r.nextDouble(0.35, 1.0);
            } else {
                angle = r.nextDouble(Math.PI * 2);
                dist = spec.radius() * Math.sqrt(r.nextDouble(0.05, 1.0));
            }
            l.setX(at.getX() + Math.cos(angle) * dist);
            l.setY(at.getY() + r.nextDouble(-0.6, 2.6));
            l.setZ(at.getZ() + Math.sin(angle) * dist);
            double d = spec.drift();
            // count 0: the offsets are the puff's velocity
            p.spawnParticle(Particle.CAMPFIRE_SIGNAL_SMOKE, l, 0, r.nextDouble(-d, d), r.nextDouble(-0.002, 0.0005), r.nextDouble(-d, d), 1.0);
        }
    }

    /** Nothing to take away: the puffs fade out by themselves. */
    public void remove(Player p) {
    }

    public void removeAll() {
    }
}
