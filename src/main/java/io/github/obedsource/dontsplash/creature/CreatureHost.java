package io.github.obedsource.dontsplash.creature;

import io.github.obedsource.dontsplash.creature.cascaron.Cascaron;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.Collection;

/**
 * What a hunting creature knows about the match it belongs to. Every sound and particle it makes
 * goes only to {@link #audience()}, so creatures of different matches on the same arena never
 * hear or see each other's effects.
 */
public interface CreatureHost {

    /** Players of the match (running and spectating): the only ones who see and hear it. */
    Collection<Player> audience();

    /** True for a running player on exactly this creature's level: the only ones it can catch. */
    boolean isTarget(Player p);

    /** Run speed multiplier (difficulty and level). */
    double speedMultiplier();

    /** Players in the water this close to the noise get caught. */
    double killRadius();

    /** The creature caught this player. Returns true when the player is out of the match (no totem). */
    boolean strike(Player victim, Cascaron creature);

    /** A spectator clicked the creature: watch from it. */
    void spectate(Player spectator, Cascaron creature);

    boolean screamer();

    // ---------------------------------------------------------------- effects for the audience only

    default void sound(Location at, String key, SoundCategory cat, float volume, float pitch) {
        double range = Math.max(16, volume * 16);
        for (Player p : audience()) {
            if (p.getWorld() != at.getWorld() || p.getLocation().distanceSquared(at) > range * range) continue;
            p.playSound(at, key, cat, volume, pitch);
        }
    }

    default void sound(Location at, Sound s, SoundCategory cat, float volume, float pitch) {
        double range = Math.max(16, volume * 16);
        for (Player p : audience()) {
            if (p.getWorld() != at.getWorld() || p.getLocation().distanceSquared(at) > range * range) continue;
            p.playSound(at, s, cat, volume, pitch);
        }
    }

    default <T> void particle(Particle type, Location at, int count, double ox, double oy, double oz, double speed, T data) {
        for (Player p : audience()) {
            if (p.getWorld() != at.getWorld() || p.getLocation().distanceSquared(at) > 96 * 96) continue;
            p.spawnParticle(type, at, count, ox, oy, oz, speed, data);
        }
    }

    default void particle(Particle type, Location at, int count, double ox, double oy, double oz, double speed) {
        particle(type, at, count, ox, oy, oz, speed, null);
    }
}
