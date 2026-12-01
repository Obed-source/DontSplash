package io.github.obedsource.dontsplash.api;

import java.util.Set;
import java.util.UUID;

/** A match, from its creation in the waiting room until everybody is back in the lobby. */
public interface Match {
    UUID id();

    UUID owner();

    String ownerName();

    /** Shown name, for example "Obed's Party" (lang key match.name). */
    String name();

    ArenaInfo arena();

    MatchSettings settings();

    MatchState state();

    /** Everybody in the match: running, spectating and finished. */
    Set<UUID> players();

    /** Still running the levels. */
    Set<UUID> alive();

    Set<UUID> winners();

    int maxPlayers();

    /** Level the player is on (1-based), 0 when not running. */
    int level(UUID player);

    int totems(UUID player);

    /** Seconds since the match started on the arena (0 while waiting). */
    long elapsedSeconds();

    boolean isPublic();
}
