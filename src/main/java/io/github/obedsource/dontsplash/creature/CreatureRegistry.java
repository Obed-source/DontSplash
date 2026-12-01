package io.github.obedsource.dontsplash.creature;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Every creature a level can use. Order = order of the eggs in setup. */
public final class CreatureRegistry {
    private final Map<String, CreatureType> types = new LinkedHashMap<>();

    public void register(CreatureType type) {
        types.put(type.id().toLowerCase(Locale.ROOT), type);
    }

    public CreatureType get(String id) {
        return id == null ? null : types.get(id.toLowerCase(Locale.ROOT));
    }

    /** The given type, or the first registered one when it is unknown. */
    public CreatureType getOrDefault(String id) {
        CreatureType t = get(id);
        return t != null ? t : types.values().stream().findFirst().orElse(null);
    }

    public Collection<CreatureType> all() {
        return Collections.unmodifiableCollection(types.values());
    }
}
