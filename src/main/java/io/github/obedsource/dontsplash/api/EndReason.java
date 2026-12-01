package io.github.obedsource.dontsplash.api;

public enum EndReason {
    /** The winners crossed the last goal. */
    FINISHED,
    /** Nobody is left running. */
    ALL_ELIMINATED,
    /** The match time limit ran out. */
    TIME_LIMIT,
    /** The owner, an admin or the API cancelled it. */
    CANCELLED,
    /** Everybody left. */
    EMPTY,
    /** Plugin disable or server stop. */
    SHUTDOWN
}
