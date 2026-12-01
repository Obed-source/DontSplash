package io.github.obedsource.dontsplash.api;

public enum MatchState {
    /** In the waiting room, players can join. */
    WAITING,
    /** Full (or started by the owner): the countdown runs. */
    STARTING,
    /** On the arena. */
    PLAYING,
    /** Finished, players are being sent back. */
    ENDING
}
