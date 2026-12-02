package io.github.obedsource.dontsplash.creature.cascaron;

import io.github.obedsource.dontsplash.config.Settings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Every live Cascaron of the server. Each one ticks on its carrier's own scheduler (the same code
 * on Paper and on Folia, where every region has its own thread), and poses are built by a small
 * pool of low-priority worker threads so they never cost TPS.
 */
public final class Cascarones implements Listener {
    final JavaPlugin plugin;
    final NamespacedKey tag;
    private final CascaronRig rig;
    private final ExecutorService workers;
    private final AtomicInteger errors = new AtomicInteger();
    private final List<Cascaron> live = new CopyOnWriteArrayList<>();
    private final Map<UUID, Cascaron> byCarrier = new ConcurrentHashMap<>();

    /** Reads {@code models/cascaron.model.json} from the jar and starts the pose workers. */
    public Cascarones(JavaPlugin plugin) throws IOException {
        this.plugin = plugin;
        this.tag = new NamespacedKey(plugin, "cascaron");
        try (InputStream in = plugin.getResource("models/cascaron.model.json")) {
            if (in == null) throw new IOException("models/cascaron.model.json missing from the jar");
            this.rig = CascaronRig.load(in.readAllBytes());
        }
        int threads = Math.max(1, Math.min(2, Runtime.getRuntime().availableProcessors() / 4));
        AtomicInteger n = new AtomicInteger();
        this.workers = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "DontSplash-Cascaron-" + n.incrementAndGet());
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        });
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> watch(), 20L, 20L);
    }

    /**
     * Spawns a Cascaron seen only by {@code viewers} (null = everyone). Its entities are hidden
     * inside their spawn consumers, so nobody else gets a single packet of it. A null brain makes
     * the still setup preview. Call on the region thread that owns {@code at}.
     */
    Cascaron spawn(Location at, CascaronBehavior brain, Collection<UUID> viewers, Settings.CreatureSettings s) {
        Cascaron e = new Cascaron(this, rig, brain, at, s.wanderSpeed(), s.acceleration(), s.waterOnly());
        if (viewers != null) e.setViewers(viewers);
        live.add(e);
        e.spawn();
        return e;
    }

    /** The Cascaron a carrier belongs to, or null. */
    public Cascaron byEntity(Entity e) {
        return e == null ? null : byCarrier.get(e.getUniqueId());
    }

    /** True for carriers and body parts of any Cascaron (also leftovers nobody owns). */
    public boolean isPart(Entity e) {
        return e != null && e.getPersistentDataContainer().has(tag);
    }

    public int count() {
        return live.size();
    }

    /** Plugin disable: removes every Cascaron and stops the workers. */
    public void shutdown() {
        for (Cascaron e : new ArrayList<>(live)) {
            LivingEntity c = e.carrier();
            if (c == null || !c.isValid() || !c.getScheduler().execute(plugin, e::remove, e::remove, 0L)) e.remove();
        }
        workers.shutdown();
        try {
            workers.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    // ================================================================== internals

    void index(Cascaron e, Entity carrier) {
        byCarrier.put(carrier.getUniqueId(), e);
    }

    void unindex(Entity carrier) {
        byCarrier.remove(carrier.getUniqueId());
    }

    void unregister(Cascaron e) {
        live.remove(e);
    }

    /** Starts the creature's tick on its carrier's scheduler. */
    void schedule(Cascaron e) {
        LivingEntity c = e.carrier();
        if (c == null || e.scheduledFor == c) return;
        e.scheduledFor = c;
        c.getScheduler().runAtFixedRate(plugin, t -> {
            if (e.isRemoved() || e.carrier() != c) {
                t.cancel();
                return;
            }
            e.tick();
        }, () -> retired(e, c), 1L, 1L);
    }

    /** The carrier was removed (killed by something else, a plugin): rebuild it at its last place. */
    private void retired(Cascaron e, LivingEntity c) {
        if (e.isRemoved() || e.carrier() != c) return;
        requestRespawn(e);
    }

    /**
     * Every second: a creature that stopped ticking lost its carrier. That happens when its chunk
     * unloads (a level creature spawned while every player was still in the waiting room), and the
     * carrier's scheduler is not retired for an unload, so nothing else would notice.
     */
    private void watch() {
        long now = System.currentTimeMillis();
        for (Cascaron e : live) {
            if (!e.isRemoved() && now - e.lastTick > 3000L) requestRespawn(e);
        }
    }

    private void requestRespawn(Cascaron e) {
        if (e.respawnPending) return;
        e.respawnPending = true;
        respawnLater(e);
    }

    /** Tries on the region of its last place every second until that chunk is loaded again. */
    private void respawnLater(Cascaron e) {
        Location home = e.home();
        if (home == null || home.getWorld() == null || !plugin.isEnabled()) {
            e.respawnPending = false;
            return;
        }
        Bukkit.getRegionScheduler().runDelayed(plugin, home, t -> {
            if (e.respawn()) e.respawnPending = false;
            else respawnLater(e);
        }, 20L);
    }

    /** Hands a staged pose to a worker; the creature picks it up on a later tick. */
    void evaluate(Cascaron e) {
        try {
            workers.execute(() -> {
                try {
                    e.pose.evaluate();
                    e.evaluations.incrementAndGet();
                    e.frame.set(Cascaron.READY);
                } catch (Throwable t) {
                    e.frame.set(Cascaron.IDLE);
                    if (errors.incrementAndGet() <= 5) plugin.getLogger().severe("Cascaron pose failed: " + t);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException ex) {
            e.frame.set(Cascaron.IDLE);   // shutting down
        }
    }

    // ================================================================== vanilla events on carriers and parts

    /** It cannot be hurt. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent ev) {
        Cascaron e = byEntity(ev.getEntity());
        if (e == null) {
            if (isPart(ev.getEntity())) ev.setCancelled(true);
            return;
        }
        ev.setCancelled(true);
        if (!e.isRemoved() && ev.getCause() == EntityDamageEvent.DamageCause.VOID) e.remove();
    }

    /**
     * It cannot be hit at all: the attack never happens (no hurt sound, nothing for it to hear,
     * so a player swinging at it never pulls it away from the noises of the others). A spectator's
     * swing still means "watch from it".
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onAttack(io.papermc.paper.event.player.PrePlayerAttackEntityEvent ev) {
        Entity hit = ev.getAttacked();
        Cascaron e = byEntity(hit);
        if (e == null && hit.getVehicle() != null) e = byEntity(hit.getVehicle());
        if (e == null && !isPart(hit)) return;
        ev.setCancelled(true);
        if (e != null) e.clicked(ev.getPlayer());
    }

    /** Projectiles fly through it and land behind, where they make their noise. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onProjectile(org.bukkit.event.entity.ProjectileHitEvent ev) {
        if (ev.getHitEntity() != null && isPart(ev.getHitEntity())) ev.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(EntityDeathEvent ev) {
        Cascaron e = byEntity(ev.getEntity());
        if (e == null) return;
        ev.getDrops().clear();
        ev.setDroppedExp(0);
        e.remove();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent ev) {
        Entity clicked = ev.getRightClicked();
        Cascaron e = byEntity(clicked);
        if (e == null && !isPart(clicked)) return;
        ev.setCancelled(true);
        if (e != null && ev.getHand() == EquipmentSlot.HAND && !(ev instanceof PlayerInteractAtEntityEvent)) {
            e.clicked(ev.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteractAt(PlayerInteractAtEntityEvent ev) {
        if (byEntity(ev.getRightClicked()) != null || isPart(ev.getRightClicked())) ev.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent ev) {
        Cascaron owner = byEntity(ev.getDismounted());
        if (isPart(ev.getEntity()) && owner != null && !owner.isRemoved()) ev.setCancelled(true);
    }

    /** Carriers never change blocks (ravagers break leaves). */
    @EventHandler(ignoreCancelled = true)
    public void onChangeBlock(EntityChangeBlockEvent ev) {
        if (byEntity(ev.getEntity()) != null) ev.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(EntityPortalEvent ev) {
        if (isPart(ev.getEntity())) ev.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent ev) {
        if (isPart(ev.getEntity()) && byEntity(ev.getEntity()) == null) ev.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent ev) {
        if (byEntity(ev.getEntity()) != null) ev.setCancelled(true);
    }

    /** Leftovers from a crash: tagged entities that no live Cascaron owns. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent ev) {
        for (Entity en : ev.getEntities()) {
            if (!isPart(en) || byEntity(en) != null) continue;
            Entity v = en.getVehicle();
            if (v != null && byEntity(v) != null) continue;
            en.remove();
        }
    }
}
