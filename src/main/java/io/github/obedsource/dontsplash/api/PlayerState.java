package io.github.obedsource.dontsplash.api;

public enum PlayerState {
    LOBBY,
    /** In a match that has not started (waiting room). */
    WAITING,
    /** Alive on the arena. */
    PLAYING,
    /** Eliminated or finished, watching the rest of the match. */
    SPECTATING,
    /** Building an arena. */
    SETUP
}
