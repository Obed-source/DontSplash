package io.github.obedsource.dontsplash.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/**
 * A player is about to buy a one-match extra in the shop (shop.yml). Fires before any money is
 * taken: cancel it to refuse the purchase, or change the price (a discount, a rank price...).
 */
public final class ShopPurchaseEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String offer;
    private final int alreadyBought;
    private double price;
    private boolean cancelled;

    public ShopPurchaseEvent(Player player, String offer, double price, int alreadyBought) {
        this.player = player;
        this.offer = offer;
        this.price = price;
        this.alreadyBought = alreadyBought;
    }

    public Player player() {
        return player;
    }

    /** Id of the entry in shop.yml. */
    public String offer() {
        return offer;
    }

    /** How many times the player already bought it for the next match. */
    public int alreadyBought() {
        return alreadyBought;
    }

    public double price() {
        return price;
    }

    /** Negative values count as 0. */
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
