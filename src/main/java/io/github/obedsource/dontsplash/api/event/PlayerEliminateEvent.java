package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.Match;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** A player is about to be eliminated. Cancel and they go back to their checkpoint instead. */
public final class PlayerEliminateEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final Match match;
    private final int level;
    private boolean cancelled;

    public PlayerEliminateEvent(Player player, Match match, int level) {
        this.player = player;
        this.match = match;
        this.level = level;
    }

    public Player player() {
        return player;
    }

    public Match match() {
        return match;
    }

    public int level() {
        return level;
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
