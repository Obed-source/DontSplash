package io.github.obedsource.dontsplash.setup;

import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.creature.cascaron.Cascaron;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** One player building one arena. Levels are added one after another; the open one is {@link #current()}. */
public final class SetupSession {
    private final UUID editor;
    private final Arena arena;
    private final boolean editing;
    private Level current;
    /** Zone corners of the open level, kept as clicked (block positions) for the markers. */
    Location cornerA, cornerB;
    boolean nextIsA = true;
    final Map<Integer, Cascaron> previews = new ConcurrentHashMap<>();
    ScheduledTask markers;

    SetupSession(UUID editor, Arena arena, boolean editing) {
        this.editor = editor;
        this.arena = arena;
        this.editing = editing;
    }

    public UUID editor() {
        return editor;
    }

    public Arena arena() {
        return arena;
    }

    public boolean editing() {
        return editing;
    }

    /** The level being configured (not yet in the arena list), or null right after finishing. */
    public Level current() {
        return current;
    }

    void current(Level l) {
        this.current = l;
        cornerA = cornerB = null;
        nextIsA = true;
    }

    /** Number of the level being configured. */
    public int levelNumber() {
        return current == null ? arena.levelCount() : current.number();
    }

    /** What the open level still needs, in tutorial order. */
    Step next() {
        Level l = current;
        if (l == null) return Step.DONE;
        if (l.number() == 1 && l.start() == null) return Step.SPAWN;
        if (!l.hasZone()) return Step.ZONE;
        if (l.creatureSpawn() == null) return Step.CREATURE;
        if (l.goal() == null) return Step.GOAL;
        return Step.CLOSE;
    }

    enum Step { SPAWN, ZONE, CREATURE, GOAL, CLOSE, DONE }
}
