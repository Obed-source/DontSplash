package io.github.obedsource.dontsplash.api;

public enum JoinResult {
    JOINED,
    /** Private match: the owner was asked. */
    REQUESTED,
    ALREADY_REQUESTED,
    FULL,
    STARTED,
    ALREADY_IN_MATCH,
    NO_MATCH,
    NOT_IN_LOBBY,
    /** A listener cancelled it. */
    CANCELLED
}
