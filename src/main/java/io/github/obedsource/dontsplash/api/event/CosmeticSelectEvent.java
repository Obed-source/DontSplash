package io.github.obedsource.dontsplash.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** A player puts on (or with a null cosmetic takes off) a cosmetic. Cancel to keep the current one. */
public final class CosmeticSelectEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String category, cosmetic;
    private boolean cancelled;

    public CosmeticSelectEvent(Player player, String category, String cosmetic) {
        this.player = player;
        this.category = category;
        this.cosmetic = cosmetic;
    }

    public Player player() {
        return player;
    }

    public String category() {
        return category;
    }

    /** Id in cosmetics.yml, or null when the player takes it off. */
    public String cosmetic() {
        return cosmetic;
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
