package io.github.obedsource.dontsplash.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/**
 * A player is about to buy a cosmetic for good. Fires before any money is taken: cancel it to
 * refuse, or change the price.
 */
public final class CosmeticPurchaseEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String category, cosmetic;
    private double price;
    private boolean cancelled;

    public CosmeticPurchaseEvent(Player player, String category, String cosmetic, double price) {
        this.player = player;
        this.category = category;
        this.cosmetic = cosmetic;
        this.price = price;
    }

    public Player player() {
        return player;
    }

    /** trails, projectiles or glows. */
    public String category() {
        return category;
    }

    /** Id in cosmetics.yml. */
    public String cosmetic() {
        return cosmetic;
    }

    public double price() {
        return price;
    }

    public void price(double price) {
        this.price = Math.max(0, price);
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
