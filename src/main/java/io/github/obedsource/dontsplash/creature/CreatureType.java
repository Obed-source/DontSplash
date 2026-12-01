package io.github.obedsource.dontsplash.creature;

import io.github.obedsource.nukycore.engine.ModelEntity;
import org.bukkit.Location;
import org.bukkit.Material;

import java.util.Collection;
import java.util.UUID;

/**
 * A creature that can guard a level. Today there is one (El Cascaron); new ones only need to be
 * registered in {@link CreatureRegistry} and they get their own spawn egg in arena setup.
 */
public interface CreatureType {
    /** Stored in the arena file (levels.N.creature.type). */
    String id();

    /** Name shown on the setup egg. */
    String displayName();

    /** Item the setup egg is made of. */
    Material egg();

    /** A hunting creature for a match level, private to {@code viewers}. Call on the region that owns {@code at}. */
    ModelEntity spawnHunter(Location at, CreatureHost host, Collection<UUID> viewers);

    /** A still, senseless copy used in setup to show where the creature waits. */
    ModelEntity spawnPreview(Location at, Collection<UUID> viewers);

    /** Hears a noise at this place (the match decides who may hear it). */
    void hear(ModelEntity creature, Location at);

    /** Short state text for admin listings. */
    default String describe(ModelEntity creature) {
        return "";
    }
}
