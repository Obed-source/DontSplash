package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.LeaveReason;
import io.github.obedsource.dontsplash.api.Match;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** A player left a match (already removed from it). */
public final class MatchLeaveEvent extends DontSplashEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final Match match;
    private final LeaveReason reason;

    public MatchLeaveEvent(Player player, Match match, LeaveReason reason) {
        this.player = player;
        this.match = match;
        this.reason = reason;
    }

    public Player player() {
        return player;
    }

    public Match match() {
        return match;
    }

    public LeaveReason reason() {
        return reason;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
