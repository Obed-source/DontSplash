package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.api.StatType;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** One player's run in a match. */
public final class GamePlayer {
    final UUID id;
    final String name;
    /** 1-based level the player is running; 0 before the start. */
    volatile int level;
    volatile boolean alive = true;
    volatile boolean finished;
    volatile long finishMillis;
    volatile long playingSince;
    final Map<StatType, Long> stats = new EnumMap<>(StatType.class);

    GamePlayer(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    synchronized void add(StatType t, long v) {
        stats.merge(t, v, Long::sum);
    }

    synchronized void set(StatType t, long v) {
        stats.put(t, v);
    }

    /** Takes the collected stats (they are saved once). */
    synchronized Map<StatType, Long> drain() {
        Map<StatType, Long> out = new EnumMap<>(stats);
        stats.clear();
        return out;
    }

    public int level() {
        return level;
    }

    public boolean alive() {
        return alive;
    }

    public boolean finished() {
        return finished;
    }
}
