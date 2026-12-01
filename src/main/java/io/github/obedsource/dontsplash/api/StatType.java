package io.github.obedsource.dontsplash.api;

import java.util.Locale;

/** Every tracked statistic. Placeholder names use the lower-case id (wins, best_time...). */
public enum StatType {
    GAMES_PLAYED,
    WINS,
    LOSSES,
    /** Caught by the creature with no totem in hand. */
    ELIMINATIONS,
    TOTEMS_USED,
    LEVELS_COMPLETED,
    MATCHES_CREATED,
    /** Seconds spent on arenas. */
    TIME_PLAYED,
    /** Fastest full run in milliseconds (lower is better, 0 = never finished). */
    BEST_TIME,
    /** Most recent full run in milliseconds. */
    LAST_TIME,
    WIN_STREAK,
    BEST_WIN_STREAK;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** True when a smaller value ranks higher. */
    public boolean ascending() {
        return this == BEST_TIME || this == LAST_TIME;
    }

    public static StatType of(String id) {
        try {
            return valueOf(id.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
