package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.MatchSettings;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** A player is about to create a match. Cancel to stop it. */
public final class MatchCreateEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player owner;
    private final MatchSettings settings;
    private boolean cancelled;

    public MatchCreateEvent(Player owner, MatchSettings settings) {
        this.owner = owner;
        this.settings = settings;
    }

    public Player owner() {
        return owner;
    }

    public MatchSettings settings() {
        return settings;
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
