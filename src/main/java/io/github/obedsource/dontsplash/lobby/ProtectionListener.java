package io.github.obedsource.dontsplash.lobby;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.items.HotbarItems;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lobby and waiting room rules (lobby.yml), plus what nobody may do outside setup mode in a
 * match: break or place blocks, drop or pick up items, use containers. Decided by the player's
 * state, never by the world.
 */
public final class ProtectionListener implements Listener {
    private final DontSplash plugin;
    private final Map<UUID, Long> lastUse = new ConcurrentHashMap<>();

    public ProtectionListener(DontSplash plugin) {
        this.plugin = plugin;
    }

    private Session session(HumanEntity p) {
        return plugin.sessions().get(p.getUniqueId());
    }

    /** Lobby or waiting room, without bypass. */
    private boolean lobbyRules(Player p) {
        Session s = session(p);
        if (s == null || !s.lobbyRules()) return false;
        if (plugin.settings().opBypass && p.isOp()) return false;
        return !(s.bypass() && plugin.settings().allowBypass && p.hasPermission("dontsplash.bypass"));
    }

    /** Every state except setup (and bypass in the lobby). */
    private boolean protectedState(Player p) {
        Session s = session(p);
        if (s == null || s.state() == PlayerState.SETUP) return false;
        if (s.lobbyRules()) return lobbyRules(p);
        return true;
    }

    private Settings cfg() {
        return plugin.settings();
    }

    // ================================================================== blocks

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent ev) {
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null) return;
        if (s.lobbyRules() ? lobbyRules(p) && cfg().ruleNoBreak : protectedState(p)) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent ev) {
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null) return;
        if (s.lobbyRules() ? lobbyRules(p) && cfg().ruleNoPlace : protectedState(p)) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent ev) {
        if (protectedState(ev.getPlayer())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent ev) {
        if (protectedState(ev.getPlayer())) ev.setCancelled(true);
    }

    // ================================================================== clicks

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent ev) {
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null || s.state() == PlayerState.SETUP) return;
        ItemStack item = ev.getItem();
        Action a = ev.getAction();

        // hotbar items of the lobby, waiting room and spectators
        if (item != null && HotbarItems.isMenuItem(item)) {
            ev.setUseItemInHand(Event.Result.DENY);
            ev.setUseInteractedBlock(Event.Result.DENY);
            if (a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) {
                long now = System.currentTimeMillis();
                Long last = lastUse.put(p.getUniqueId(), now);
                if (last == null || now - last > 250) plugin.items().use(p, item);
            }
            return;
        }

        if (a == Action.PHYSICAL) {
            Material m = ev.getClickedBlock() == null ? Material.AIR : ev.getClickedBlock().getType();
            if (s.state() == PlayerState.PLAYING) {
                if (m.name().endsWith("_PRESSURE_PLATE")) {
                    // the goal plate: the console marks the checkpoint (works with any plugin that watches commands)
                    Match match = s.match();
                    if (match == null || !match.nearGoal(p)) return;
                    String name = p.getName();
                    Sched.global(() -> plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), "game checkpoint " + name));
                    return;
                }
                if (m == Material.FARMLAND || m == Material.TURTLE_EGG) ev.setCancelled(true);
                return;
            }
            if (s.state() == PlayerState.SPECTATING || (lobbyRules(p) && cfg().ruleNoPhysical)) ev.setCancelled(true);
            return;
        }
        if (a == Action.RIGHT_CLICK_BLOCK) {
            boolean deny = switch (s.state()) {
                case LOBBY, WAITING -> lobbyRules(p) && cfg().ruleNoBlockInteract;
                default -> true;   // nobody opens chests, beds, anvils... on an arena
            };
            if (deny) ev.setUseInteractedBlock(Event.Result.DENY);
        }
        if (s.state() == PlayerState.SPECTATING) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent ev) {
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null || s.state() == PlayerState.SETUP) return;
        if (s.state() == PlayerState.SPECTATING) {
            ev.setCancelled(true);
            Match m = s.match();
            if (m != null && ev.getRightClicked() instanceof Player t && m.has(t.getUniqueId())) m.spectate(p, t);
            return;
        }
        if (s.lobbyRules() ? lobbyRules(p) && cfg().ruleNoEntityInteract : protectedState(p)) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent ev) {
        if (protectedState(ev.getPlayer())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHanging(HangingBreakByEntityEvent ev) {
        if (ev.getRemover() instanceof Player p && protectedState(p)) ev.setCancelled(true);
    }

    // ================================================================== items

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent ev) {
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null) return;
        boolean ours = Items.tagged(ev.getItemDrop().getItemStack());
        if (s.state() == PlayerState.SETUP) {
            if (ours) ev.getItemDrop().remove();
            return;
        }
        if (ours || (s.lobbyRules() ? lobbyRules(p) && cfg().ruleNoDrop : true)) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent ev) {
        if (!(ev.getEntity() instanceof Player p)) return;
        Session s = session(p);
        if (s == null || s.state() == PlayerState.SETUP) return;
        if (s.lobbyRules() ? lobbyRules(p) && cfg().ruleNoPickup : true) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent ev) {
        if (!(ev.getWhoClicked() instanceof Player p)) return;
        Session s = session(p);
        if (s == null || s.state() == PlayerState.SETUP) return;
        if (plugin.menus().isMenu(ev.getView().getTopInventory())) return;   // menus guard themselves
        ItemStack cur = ev.getCurrentItem(), cursor = ev.getCursor();
        ItemStack hot = ev.getHotbarButton() >= 0 ? p.getInventory().getItem(ev.getHotbarButton()) : null;
        boolean menuItem = HotbarItems.isMenuItem(cur) || HotbarItems.isMenuItem(cursor) || HotbarItems.isMenuItem(hot);
        if (menuItem) {
            ev.setCancelled(true);
            return;
        }
        switch (s.state()) {
            case LOBBY, WAITING -> {
                if (lobbyRules(p) && cfg().ruleNoInventory) ev.setCancelled(true);
            }
            case SPECTATING -> ev.setCancelled(true);
            case PLAYING -> {
                // moving own items is fine (a totem to the off hand), anything leaving the inventory is not
                if (ev.getClickedInventory() != null && ev.getClickedInventory() != p.getInventory()
                        && ev.getView().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING) {
                    ev.setCancelled(true);
                }
                switch (ev.getAction()) {
                    case DROP_ALL_CURSOR, DROP_ALL_SLOT, DROP_ONE_CURSOR, DROP_ONE_SLOT, MOVE_TO_OTHER_INVENTORY -> {
                        if (ev.getView().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING
                                || ev.getAction().name().startsWith("DROP")) ev.setCancelled(true);
                    }
                    default -> {
                    }
                }
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrag(InventoryDragEvent ev) {
        if (!(ev.getWhoClicked() instanceof Player p)) return;
        Session s = session(p);
        if (s == null || s.state() == PlayerState.SETUP) return;
        if (HotbarItems.isMenuItem(ev.getOldCursor())) {
            ev.setCancelled(true);
            return;
        }
        if (s.state() == PlayerState.SPECTATING || (s.lobbyRules() && lobbyRules(p) && cfg().ruleNoInventory)) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent ev) {
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null || s.state() == PlayerState.SETUP) return;
        if (HotbarItems.isMenuItem(ev.getMainHandItem()) || HotbarItems.isMenuItem(ev.getOffHandItem())) {
            ev.setCancelled(true);
            return;
        }
        if (s.state() == PlayerState.SPECTATING || (s.lobbyRules() && lobbyRules(p) && cfg().ruleNoSwap)) ev.setCancelled(true);
    }

    // ================================================================== damage, hunger, death

    @EventHandler(priority = EventPriority.LOW)
    public void onDamage(EntityDamageEvent ev) {
        if (!(ev.getEntity() instanceof Player p)) {
            // lobby players do not hit mobs either
            if (ev instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player d && protectedLobbyHit(d)) ev.setCancelled(true);
            return;
        }
        Session s = session(p);
        if (s == null) return;
        if (s.lobbyRules() || s.state() == PlayerState.SETUP) {
            if (ev.getCause() == EntityDamageEvent.DamageCause.VOID && (s.state() == PlayerState.SETUP || cfg().ruleVoidRescue)) {
                ev.setCancelled(true);
                rescue(p, s);
                return;
            }
            // no damage applies to everybody, OPs included (the bypass is about building and items)
            if (s.state() == PlayerState.SETUP || cfg().ruleNoDamage) ev.setCancelled(true);
            else if (s.lobbyRules() && ev.getFinalDamage() >= p.getHealth() && cfg().ruleVoidRescue) {
                ev.setCancelled(true);
                rescue(p, s);
            }
        }
    }

    private boolean protectedLobbyHit(Player d) {
        Session s = session(d);
        return s != null && s.lobbyRules() && lobbyRules(d) && cfg().ruleNoDamage;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent ev) {
        if (!(ev.getEntity() instanceof Player p)) return;
        Session s = session(p);
        if (s == null) return;
        if (s.lobbyRules() ? cfg().ruleNoHunger : s.state() != PlayerState.SETUP) {
            ev.setCancelled(true);
            if (p.getFoodLevel() < 20) p.setFoodLevel(20);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onMove(PlayerMoveEvent ev) {
        if (ev.getTo().getBlockY() == ev.getFrom().getBlockY()) return;
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null || !s.lobbyRules() || !cfg().ruleVoidRescue) return;
        if (ev.getTo().getY() < cfg().lobbyVoidY) rescue(p, s);
    }

    private void rescue(Player p, Session s) {
        Location to = s.state() == PlayerState.WAITING ? cfg().waitingRoom() : cfg().lobbySpawn();
        if (to == null) to = p.getWorld().getSpawnLocation();
        p.setFallDistance(0);
        p.setVelocity(new org.bukkit.util.Vector());
        Sched.teleport(p, to);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent ev) {
        ev.deathMessage(null);
        Session s = session(ev.getEntity());
        if (s != null && s.state() != PlayerState.SETUP) {
            ev.getDrops().clear();
            ev.setDroppedExp(0);
            ev.setKeepInventory(true);
            ev.setKeepLevel(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent ev) {
        Player p = ev.getPlayer();
        Session s = session(p);
        if (s == null) return;
        Location to = switch (s.state()) {
            case WAITING -> cfg().waitingRoom();
            case PLAYING, SPECTATING -> {
                Match m = s.match();
                int lv = m == null ? 0 : Math.max(1, m.level(p.getUniqueId()));
                yield m == null ? null : m.arenaData().level(lv) != null ? m.arenaData().level(lv).start() : m.arenaData().spawn();
            }
            default -> cfg().lobbySpawn();
        };
        if (to != null) ev.setRespawnLocation(to);
    }

    public void forget(UUID id) {
        lastUse.remove(id);
    }
}
