package io.github.obedsource.dontsplash.api;

public enum CreateResult {
    CREATED,
    /** The player already owns a match. */
    ALREADY_OWNER,
    ALREADY_IN_MATCH,
    NOT_IN_LOBBY,
    NO_ARENA,
    INVALID_SETTINGS,
    /** No waiting room was set. */
    NO_WAITING_ROOM,
    CANCELLED
}
