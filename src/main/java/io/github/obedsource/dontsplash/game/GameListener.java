package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.MatchState;
import io.github.obedsource.dontsplash.api.NoiseCause;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.items.HotbarItems;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.SoundSpec;
import io.github.obedsource.nukycore.NukyCore;
import io.github.obedsource.nukycore.engine.ModelEntity;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Everything on the arena: only the creature hurts (1 heart, totems), goal plates, snowballs that
 * only the match sees, the feather, pushing, the void, and the noises the creature hears.
 */
public final class GameListener implements Listener {
    private final DontSplash plugin;
    private final NamespacedKey ownKey;
    private final Map<UUID, Boolean> wasInWater = new ConcurrentHashMap<>();
    private final Map<UUID, Double> moved = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastSplash = new ConcurrentHashMap<>();

    public GameListener(DontSplash plugin) {
        this.plugin = plugin;
        this.ownKey = new NamespacedKey(plugin, "projectile");
    }

    private Session session(Player p) {
        return plugin.sessions().get(p.getUniqueId());
    }

    private Match running(Player p) {
        Session s = session(p);
        if (s == null || s.state() != PlayerState.PLAYING) return null;
        Match m = s.match();
        return m != null && m.state() == MatchState.PLAYING ? m : null;
    }

    // ================================================================== damage

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent ev) {
        if (!(ev.getEntity() instanceof Player p)) {
            onEntityHit(ev);
            return;
        }
        Session s = session(p);
        if (s == null || !s.inMatch() || s.state() == PlayerState.WAITING) return;
        Match m = s.match();
        if (s.state() == PlayerState.SPECTATING || m.state() != MatchState.PLAYING) {
            ev.setCancelled(true);
            if (ev.getCause() == EntityDamageEvent.DamageCause.VOID) m.toCheckpoint(p);
            return;
        }
        if (ev.getCause() == EntityDamageEvent.DamageCause.VOID) {
            ev.setCancelled(true);
            m.toCheckpoint(p);
            return;
        }
        Entity damager = ev instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        if (damager instanceof Player d) {
            ev.setCancelled(true);
            push(d, p, m);
            return;
        }
        if (damager != null && m.isCreature(damager)) {
            // the creature: a deadly hit never kills, the match decides (totem or out) and no totem animation plays
            if (ev.getFinalDamage() >= p.getHealth()) {
                ev.setCancelled(true);
                m.strike(p);
            }
            return;
        }
        ev.setCancelled(true);   // falls, projectiles, drowning, fire... nothing else hurts
    }

    /** Hits on non-players by match players: spectators click to watch, nobody hurts other matches' things. */
    private void onEntityHit(EntityDamageEvent ev) {
        if (!(ev instanceof EntityDamageByEntityEvent by) || !(by.getDamager() instanceof Player d)) return;
        Session s = session(d);
        if (s == null || !s.inMatch()) return;
        if (s.state() == PlayerState.SPECTATING) ev.setCancelled(true);
    }

    /** Pushing: no damage, only a shove, on levels that allow it. */
    private void push(Player from, Player to, Match m) {
        Session sf = session(from);
        if (sf == null || sf.state() != PlayerState.PLAYING || sf.match() != m) {
            if (sf != null && sf.state() == PlayerState.SPECTATING && sf.match() == m) m.spectate(from, to);
            return;
        }
        int lf = m.level(from.getUniqueId()), lt = m.level(to.getUniqueId());
        Level lv = m.arenaData().level(lf);
        if (lf != lt || lv == null || !lv.push()) return;
        Settings cfg = plugin.settings();
        long now = System.currentTimeMillis();
        if (now - sf.lastPush < cfg.pushCooldown * 50L) return;
        sf.lastPush = now;
        Vector dir = to.getLocation().toVector().subtract(from.getLocation().toVector()).setY(0);
        if (dir.lengthSquared() < 1e-4) dir = from.getLocation().getDirection().setY(0);
        dir.normalize().multiply(cfg.pushStrength).setY(cfg.pushUpward);
        Vector v = dir;
        Sched.entity(to, () -> to.setVelocity(to.getVelocity().add(v)));
        for (Player a : m.online()) playAt(a, "push", to.getLocation());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onResurrect(EntityResurrectEvent ev) {
        if (ev.getEntity() instanceof Player p && session(p) != null && session(p).inMatch()) ev.setCancelled(true);
    }

    // ================================================================== items

    @EventHandler(priority = EventPriority.NORMAL)
    public void onUse(PlayerInteractEvent ev) {
        if (ev.getAction() != Action.RIGHT_CLICK_AIR && ev.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = ev.getPlayer();
        ItemStack it = ev.getItem();
        String id = HotbarItems.gameItem(it);
        // only our own uses are replaced; the rest (spyglass...) works like vanilla
        if (id == null || (!id.equals("projectile") && !id.equals("feather"))) return;
        Match m = running(p);
        ev.setUseItemInHand(Event.Result.DENY);
        ev.setUseInteractedBlock(Event.Result.DENY);
        if (m == null) return;
        EquipmentSlot hand = ev.getHand() == null ? EquipmentSlot.HAND : ev.getHand();
        switch (id) {
            case "projectile" -> throwProjectile(p, m, hand);
            case "feather" -> feather(p, m, hand);
            default -> {
                // totems do nothing on click
            }
        }
    }

    private void throwProjectile(Player p, Match m, EquipmentSlot hand) {
        ItemStack it = p.getInventory().getItem(hand);
        if (it.getType() == Material.AIR || it.getAmount() <= 0) return;
        Settings cfg = plugin.settings();
        Vector vel = p.getEyeLocation().getDirection().multiply(cfg.projectileSpeed);
        // hidden from the start: only this match ever receives it (no throw sound or particles for others)
        Snowball ball = p.launchProjectile(Snowball.class, vel, s -> {
            s.setVisibleByDefault(false);
            s.getPersistentDataContainer().set(ownKey, PersistentDataType.STRING, m.id().toString());
        });
        m.track(ball);
        for (Player a : m.online()) {
            // the thrower sees it a moment later, once it left their face
            if (a == p) Sched.entityLater(a, () -> {
                if (ball.isValid()) a.showEntity(plugin, ball);
            }, 3L);
            else Sched.entity(a, () -> a.showEntity(plugin, ball));
            playAt(a, "throw", p.getLocation());
        }
        it.setAmount(it.getAmount() - 1);
        p.getInventory().setItem(hand, it.getAmount() <= 0 ? null : it);
        p.swingHand(hand);
        plugin.cosmetics().projectileTrail(p, ball, m);
    }

    private void feather(Player p, Match m, EquipmentSlot hand) {
        Session s = session(p);
        Settings cfg = plugin.settings();
        long now = System.currentTimeMillis();
        if (now - s.lastFeather < cfg.featherCooldown * 50L) return;
        s.lastFeather = now;
        ItemStack it = p.getInventory().getItem(hand);
        if (it.getType() == Material.AIR) return;
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 0);
        else dir.normalize();
        p.setVelocity(dir.multiply(cfg.featherForward).setY(cfg.featherUpward));
        p.setFallDistance(0);
        it.setAmount(it.getAmount() - 1);
        p.getInventory().setItem(hand, it.getAmount() <= 0 ? null : it);
        for (Player a : m.online()) playAt(a, "feather", p.getLocation());
    }

    private void playAt(Player listener, String key, Location at) {
        SoundSpec s = plugin.settings().sound(key);
        if (s.none() || listener.getWorld() != at.getWorld() || listener.getLocation().distanceSquared(at) > 48 * 48) return;
        Sched.entity(listener, () -> s.play(listener, at));
    }

    /** Projectiles nobody launched through us (other plugins, vanilla items) are not allowed in a match. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent ev) {
        if (!(ev.getEntity().getShooter() instanceof Player p)) return;
        Session s = session(p);
        if (s == null || !s.inMatch()) return;
        if (!ev.getEntity().getPersistentDataContainer().has(ownKey, PersistentDataType.STRING)) ev.setCancelled(true);
    }

    // ================================================================== noise

    /** A match snowball flies through anything that is not its match's (other players, other creatures). */
    @EventHandler(priority = EventPriority.LOW)
    public void onHitFilter(ProjectileHitEvent ev) {
        Entity hit = ev.getHitEntity();
        if (hit == null) return;
        String matchId = ev.getEntity().getPersistentDataContainer().get(ownKey, PersistentDataType.STRING);
        if (matchId == null) return;
        Match m;
        try {
            m = plugin.matches().get(UUID.fromString(matchId));
        } catch (IllegalArgumentException ex) {
            return;
        }
        if (m == null) {
            ev.setCancelled(true);
            return;
        }
        if (hit instanceof Player hp) {
            if (!m.has(hp.getUniqueId()) || m.player(hp.getUniqueId()) == null || !m.player(hp.getUniqueId()).alive()) ev.setCancelled(true);
            return;
        }
        NukyCore core = NukyCore.get();
        if (core != null && core.entities().isPart(hit) && !m.isCreature(hit)) {
            ModelEntity owner = core.entities().byEntity(hit.getVehicle() != null ? hit.getVehicle() : hit);
            if (owner == null || !m.isCreature(owner.carrier())) ev.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(ProjectileHitEvent ev) {
        Projectile pr = ev.getEntity();
        String matchId = pr.getPersistentDataContainer().get(ownKey, PersistentDataType.STRING);
        if (matchId == null) return;
        Match m;
        try {
            m = plugin.matches().get(UUID.fromString(matchId));
        } catch (IllegalArgumentException ex) {
            return;
        }
        if (m == null) return;
        NukyCore core = NukyCore.get();
        if (ev.getHitEntity() != null && core != null && core.entities().isPart(ev.getHitEntity())) return;
        Block cell = null;
        if (ev.getHitBlock() != null) {
            Block hit = ev.getHitBlock();
            Block front = ev.getHitBlockFace() != null ? hit.getRelative(ev.getHitBlockFace()) : null;
            Block above = hit.getRelative(BlockFace.UP);
            if (front != null && water(front)) cell = front;
            else if (water(above)) cell = above;
        } else if (ev.getHitEntity() != null) {
            Block b = ev.getHitEntity().getLocation().getBlock();
            if (water(b)) cell = b;
        } else {
            Block b = pr.getLocation().getBlock();
            if (water(b)) cell = b;
        }
        Player shooter = pr.getShooter() instanceof Player sp ? sp : null;
        if (cell != null) m.noise(cell.getLocation().add(0.5, 0.5, 0.5), NoiseCause.PROJECTILE, shooter, true);
    }

    /** Getting into the water is a big splash; moving in it ripples every few blocks. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent ev) {
        Player p = ev.getPlayer();
        Location to = ev.getTo();
        Session s = session(p);
        if (s == null || s.state() != PlayerState.PLAYING) {
            wasInWater.remove(p.getUniqueId());
            return;
        }
        Match m = s.match();
        if (m == null || m.state() != MatchState.PLAYING) return;
        if (to.getY() < plugin.settings().gameVoidY) {
            m.toCheckpoint(p);
            return;
        }
        UUID id = p.getUniqueId();
        if (p.getGameMode() == GameMode.SPECTATOR || p.isFlying() || p.isInsideVehicle()) {
            wasInWater.remove(id);
            return;
        }
        boolean now = water(to.getBlock());
        boolean before = Boolean.TRUE.equals(wasInWater.put(id, now));
        if (!now) {
            moved.remove(id);
            return;
        }
        // real time: the world clock is frozen in managed worlds (doDaylightCycle off), so it can not be used
        long t = System.currentTimeMillis();
        if (!before) {
            Long last = lastSplash.get(id);
            if (last == null || t - last >= 300) {
                lastSplash.put(id, t);
                moved.put(id, 0.0);
                m.noise(to.getBlock().getLocation().add(0.5, 0.5, 0.5), NoiseCause.SPLASH, p, true);
            }
            return;
        }
        Settings.CreatureSettings cs = plugin.settings().creature;
        if (cs.sneakingSilent() && p.isSneaking()) return;
        double dx = to.getX() - ev.getFrom().getX(), dy = to.getY() - ev.getFrom().getY(), dz = to.getZ() - ev.getFrom().getZ();
        double d = Math.sqrt(dx * dx + dz * dz) + Math.abs(dy) * 0.5;
        if (d < 1e-4) return;
        double acc = moved.getOrDefault(id, 0.0) + d;
        if (acc >= cs.moveNoiseDistance()) {
            Long last = lastSplash.get(id);
            if (last != null && t - last < 400) {
                moved.put(id, acc);
                return;
            }
            lastSplash.put(id, t);
            acc = 0;
            m.noise(to.getBlock().getLocation().add(0.5, 0.5, 0.5), NoiseCause.SWIM, p, false);
        }
        moved.put(id, acc);
    }

    private static boolean water(Block b) {
        Material m = b.getType();
        return m == Material.WATER || m == Material.BUBBLE_COLUMN;
    }

    /** Teleports (checkpoint, totem, grab) do not fire move events: forget the water state. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent ev) {
        UUID id = ev.getPlayer().getUniqueId();
        wasInWater.put(id, water(ev.getTo().getBlock()));
        moved.remove(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent ev) {
        UUID id = ev.getPlayer().getUniqueId();
        wasInWater.remove(id);
        moved.remove(id);
        lastSplash.remove(id);
    }
}
