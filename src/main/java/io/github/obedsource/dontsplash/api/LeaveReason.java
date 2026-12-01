package io.github.obedsource.dontsplash.api;

public enum LeaveReason {
    COMMAND,
    QUIT,
    /** Went to another match from the spectator items. */
    SWITCH,
    /** The match ended. */
    MATCH_END,
    KICKED
}
