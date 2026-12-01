package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.Match;
import io.github.obedsource.dontsplash.api.NoiseCause;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** A noise is about to reach a match creature. Cancel and it hears nothing. */
public final class CreatureAlertEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Match match;
    private final int level;
    private final Location location;
    private final NoiseCause cause;
    private final Player source;
    private boolean cancelled;

    public CreatureAlertEvent(Match match, int level, Location location, NoiseCause cause, Player source) {
        this.match = match;
        this.level = level;
        this.location = location;
        this.cause = cause;
        this.source = source;
    }

    public Match match() {
        return match;
    }

    public int level() {
        return level;
    }

    public Location location() {
        return location;
    }

    public NoiseCause cause() {
        return cause;
    }

    public Player source() {
        return source;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
