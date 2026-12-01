package io.github.obedsource.dontsplash.api.event;

import io.github.obedsource.dontsplash.api.Match;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** A player crossed the last goal of the arena. */
public final class PlayerFinishEvent extends DontSplashEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final Match match;
    private final long timeMillis;

    public PlayerFinishEvent(Player player, Match match, long timeMillis) {
        this.player = player;
        this.match = match;
        this.timeMillis = timeMillis;
    }

    public Player player() {
        return player;
    }

    public Match match() {
        return match;
    }

    public long timeMillis() {
        return timeMillis;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
