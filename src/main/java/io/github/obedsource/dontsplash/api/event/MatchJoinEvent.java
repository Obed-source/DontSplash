package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.Match;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** A player is about to join a match (also after an accepted request). Cancel to stop it. */
public final class MatchJoinEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final Match match;
    private boolean cancelled;

    public MatchJoinEvent(Player player, Match match) {
        this.player = player;
        this.match = match;
    }

    public Player player() {
        return player;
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
