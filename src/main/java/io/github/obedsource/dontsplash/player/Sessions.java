package io.github.obedsource.dontsplash.player;

import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The session of every online player. */
public final class Sessions {
    private final Map<UUID, Session> map = new ConcurrentHashMap<>();

    public Session get(Player p) {
        return map.computeIfAbsent(p.getUniqueId(), Session::new);
    }

    public Session get(UUID id) {
        return map.get(id);
    }

    public Session remove(UUID id) {
        return map.remove(id);
    }

    public Collection<Session> all() {
        return map.values();
    }
}
