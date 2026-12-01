package io.github.obedsource.dontsplash.api;

public enum NoiseCause {
    /** A player got into the water. */
    SPLASH,
    /** A player moved through the water. */
    SWIM,
    /** A projectile landed in the water. */
    PROJECTILE,
    /** Somebody hit the creature. */
    HIT,
    /** Made through the API. */
    CUSTOM
}
