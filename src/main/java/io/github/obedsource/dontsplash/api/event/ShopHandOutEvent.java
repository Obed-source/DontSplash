package io.github.obedsource.dontsplash.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * A match starts and a player gets what was bought for it, one event per shop entry. The item
 * list can be changed freely (add, remove, replace); cancel it to give nothing for that entry
 * (no item, no effect, no action). Every item handed out is removed when the match ends.
 */
public final class ShopHandOutEvent extends DontSplashEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String offer;
    private final int purchases;
    private final List<ItemStack> items;
    private boolean cancelled;

    public ShopHandOutEvent(Player player, String offer, int purchases, List<ItemStack> items) {
        this.player = player;
        this.offer = offer;
        this.purchases = purchases;
        this.items = items;
    }

    public Player player() {
        return player;
    }

    public String offer() {
        return offer;
    }

    /** Times it was bought. */
    public int purchases() {
        return purchases;
    }

    /** Items about to be given, mutable. */
    public List<ItemStack> items() {
        return items;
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
