package io.github.obedsource.dontsplash.creature.cascaron;

import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.creature.CreatureHost;
import io.github.obedsource.dontsplash.creature.CreatureType;
import org.bukkit.Location;
import org.bukkit.Material;

import java.util.Collection;
import java.util.UUID;
import java.util.function.Supplier;

/** El Cascaron as a level creature: the hunter of a match level, or the still preview in setup. */
public final class CascaronType implements CreatureType {
    private final Cascarones cascarones;
    private final Supplier<Settings> settings;
    private final ScreamerMask masks;

    public CascaronType(Cascarones cascarones, Supplier<Settings> settings, ScreamerMask masks) {
        this.cascarones = cascarones;
        this.settings = settings;
        this.masks = masks;
    }

    @Override
    public String id() {
        return "cascaron";
    }

    @Override
    public String displayName() {
        return "El Cascaron";
    }

    @Override
    public Material egg() {
        return Material.RAVAGER_SPAWN_EGG;
    }

    @Override
    public Cascaron spawnHunter(Location at, CreatureHost host, Collection<UUID> viewers) {
        return cascarones.spawn(flat(at), new CascaronBehavior(settings, host, masks), viewers, settings.get().creature);
    }

    /** Setup preview: no senses, no movement, no sounds, cannot be hurt. */
    @Override
    public Cascaron spawnPreview(Location at, Collection<UUID> viewers) {
        return cascarones.spawn(flat(at), null, viewers, settings.get().creature);
    }

    @Override
    public void hear(Cascaron creature, Location at) {
        CascaronBehavior brain = creature.brain();
        if (brain != null) brain.hear(creature, at.getBlock());
    }

    @Override
    public String describe(Cascaron creature) {
        CascaronBehavior brain = creature.brain();
        return brain != null ? brain.describe() : "preview";
    }

    private static Location flat(Location at) {
        Location l = at.clone();
        l.setPitch(0);
        return l;
    }
}
