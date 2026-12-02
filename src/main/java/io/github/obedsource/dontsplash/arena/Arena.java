package io.github.obedsource.dontsplash.arena;

import io.github.obedsource.dontsplash.api.ArenaInfo;
import org.bukkit.Location;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A map. Arenas are references: every match played on it uses the same world and coordinates,
 * and each match only ever sees its own players, creatures and effects there.
 */
public final class Arena implements ArenaInfo {
    private final String id;
    private String displayName;
    private String description = "";
    private Material icon = Material.PRISMARINE;
    private boolean enabled = true;
    private final List<Level> levels = new ArrayList<>();

    public Arena(String id) {
        this.id = id;
        this.displayName = id;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    public void displayName(String s) {
        this.displayName = s;
    }

    @Override
    public String description() {
        return description;
    }

    public void description(String s) {
        this.description = s == null ? "" : s;
    }

    @Override
    public Material icon() {
        return icon;
    }

    public void icon(Material m) {
        this.icon = m == null ? Material.PRISMARINE : m;
    }

    @Override
    public boolean enabled() {
        return enabled;
    }

    public void enabled(boolean on) {
        this.enabled = on;
    }

    public List<Level> levels() {
        return Collections.unmodifiableList(levels);
    }

    public List<Level> mutableLevels() {
        return levels;
    }

    @Override
    public int levelCount() {
        return levels.size();
    }

    public Level level(int number) {
        return number >= 1 && number <= levels.size() ? levels.get(number - 1) : null;
    }

    /** Where every match starts: the first level's start. */
    public Location spawn() {
        return levels.isEmpty() ? null : levels.get(0).start();
    }

    /** True while somebody edits it in setup: no match may be created on it meanwhile. */
    private volatile boolean editing;

    public boolean editing() {
        return editing;
    }

    public void editing(boolean on) {
        this.editing = on;
    }

    /** Playable: at least one level and every level complete, all in a loaded world, nobody editing it. */
    @Override
    public boolean playable() {
        if (!enabled || editing || levels.isEmpty()) return false;
        for (Level l : levels) if (!l.complete() || l.world() == null) return false;
        return true;
    }

    public String worldName() {
        Location s = spawn();
        return s == null || s.getWorld() == null ? "?" : s.getWorld().getName();
    }
}
