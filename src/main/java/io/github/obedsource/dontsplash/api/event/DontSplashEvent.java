package io.github.obedsource.dontsplash.api.event;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;

/** Base of every DontSplash event. They fire on the thread that owns the player or match (main thread on Paper). */
public abstract class DontSplashEvent extends Event {
    protected DontSplashEvent() {
        super(false);
    }

    /** Fires it and returns true when nobody cancelled it. */
    public boolean call() {
        Bukkit.getPluginManager().callEvent(this);
        return !(this instanceof org.bukkit.event.Cancellable c) || !c.isCancelled();
    }
}
