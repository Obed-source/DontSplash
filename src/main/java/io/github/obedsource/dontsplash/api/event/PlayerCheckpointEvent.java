package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.Match;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** A player reached the goal of a level. Cancel to ignore that goal. */
public final class PlayerCheckpointEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final Match match;
    private final int fromLevel;
    private final int toLevel;
    private boolean cancelled;

    public PlayerCheckpointEvent(Player player, Match match, int fromLevel, int toLevel) {
        this.player = player;
        this.match = match;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
    }

    public Player player() {
        return player;
    }

    public Match match() {
        return match;
    }

    public int fromLevel() {
        return fromLevel;
    }

    public int toLevel() {
        return toLevel;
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
