package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.Match;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** The countdown ended and the players are about to go to the arena. Cancel to keep waiting. */
public final class MatchStartEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Match match;
    private boolean cancelled;

    public MatchStartEvent(Match match) {
        this.match = match;
    }

    public Match match() {
        return match;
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
