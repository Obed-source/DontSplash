package io.github.obedsource.dontsplash.creature.cascaron;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The jumpscare is a camera overlay (like the carved pumpkin blur) on an invisible item worn on
 * the head for the length of the scream. The real helmet is kept and given back; the mask can
 * never be moved or kept.
 */
public final class ScreamerMask implements Listener {
    private final NamespacedKey tag;
    private final NamespacedKey overlay = new NamespacedKey("nukyhorror", "misc/screamer");
    private final NamespacedKey model = new NamespacedKey("nukyhorror", "empty");
    private final Map<UUID, ItemStack> helmets = new ConcurrentHashMap<>();

    public ScreamerMask(Plugin plugin) {
        this.tag = new NamespacedKey(plugin, "screamer_mask");
    }

    void put(Player p) {
        if (helmets.containsKey(p.getUniqueId())) return;
        ItemStack old = p.getInventory().getHelmet();
        helmets.put(p.getUniqueId(), old == null ? new ItemStack(Material.AIR) : old.clone());
        p.getInventory().setHelmet(mask());
    }

    public void take(Player p) {
        ItemStack old = helmets.remove(p.getUniqueId());
        if (old == null) {
            if (isMask(p.getInventory().getHelmet())) p.getInventory().setHelmet(null);
            return;
        }
        p.getInventory().setHelmet(old.getType() == Material.AIR ? null : old);
    }

    public void takeAll() {
        for (UUID id : helmets.keySet().toArray(new UUID[0])) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) take(p);
        }
        helmets.clear();
    }

    private ItemStack mask() {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(model);
        meta.setHideTooltip(true);
        EquippableComponent eq = meta.getEquippable();
        eq.setSlot(EquipmentSlot.HEAD);
        eq.setCameraOverlay(overlay);
        eq.setSwappable(false);
        eq.setDispensable(false);
        meta.setEquippable(eq);
        meta.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    boolean isMask(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(tag, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent ev) {
        take(ev.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent ev) {
        if (isMask(ev.getPlayer().getInventory().getHelmet())) ev.getPlayer().getInventory().setHelmet(null);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent ev) {
        if (isMask(ev.getCurrentItem()) || isMask(ev.getCursor())) ev.setCancelled(true);
    }
}
