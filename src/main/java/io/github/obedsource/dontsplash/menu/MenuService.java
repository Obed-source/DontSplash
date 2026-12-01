package io.github.obedsource.dontsplash.menu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;

/** Guards every menu: nothing is taken, moved, swapped or dropped; clicks go to the buttons. */
public final class MenuService implements Listener {

    public boolean isMenu(Inventory inv) {
        return inv != null && inv.getHolder(false) instanceof Menu;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent ev) {
        Inventory top = ev.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof Menu menu)) return;
        ev.setCancelled(true);
        if (!(ev.getWhoClicked() instanceof Player)) return;
        if (ev.getClickedInventory() == null || ev.getClickedInventory() != top) return;
        switch (ev.getClick()) {
            case LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT, MIDDLE -> menu.click(ev.getRawSlot(), ev.getClick());
            default -> {
                // number keys, double clicks, drops, swaps: ignored
            }
        }
    }

    /** Cancelled again at the end, in case another plugin un-cancelled it. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClickGuard(InventoryClickEvent ev) {
        if (isMenu(ev.getView().getTopInventory())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent ev) {
        if (isMenu(ev.getView().getTopInventory())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDragGuard(InventoryDragEvent ev) {
        if (isMenu(ev.getView().getTopInventory())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onMove(InventoryMoveItemEvent ev) {
        if (isMenu(ev.getSource()) || isMenu(ev.getDestination())) ev.setCancelled(true);
    }

    /** Closes open menus (reload / disable). */
    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isMenu(p.getOpenInventory().getTopInventory())) {
                try {
                    p.closeInventory();
                } catch (RuntimeException ignored) {
                    // shutting down
                }
            }
        }
    }
}
