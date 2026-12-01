package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.EndReason;
import io.github.obedsource.dontsplash.api.Match;
import org.bukkit.event.HandlerList;

/** A match ended; players are sent back right after. */
public final class MatchEndEvent extends DontSplashEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Match match;
    private final EndReason reason;
    private final java.util.Set<java.util.UUID> winners;

    public MatchEndEvent(Match match, EndReason reason, java.util.Set<java.util.UUID> winners) {
        this.match = match;
        this.reason = reason;
        this.winners = winners;
    }

    public Match match() {
        return match;
    }

    public EndReason reason() {
        return reason;
    }

    public java.util.Set<java.util.UUID> winners() {
        return winners;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
