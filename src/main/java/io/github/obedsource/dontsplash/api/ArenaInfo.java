package io.github.obedsource.dontsplash.api;

import org.bukkit.Material;

/** A map that matches are played on. */
public interface ArenaInfo {
    String id();

    String displayName();

    String description();

    Material icon();

    boolean enabled();

    int levelCount();

    /** Every level has its zone, start, goal and creature, and the world is loaded. */
    boolean playable();
}
