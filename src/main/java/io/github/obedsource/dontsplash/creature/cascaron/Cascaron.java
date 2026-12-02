package io.github.obedsource.dontsplash.creature.cascaron;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Ravager;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * One live El Cascaron: an invisible ravager that holds the hitbox, with the body drawn by item
 * displays riding it. Each tick, on the carrier's own region thread, its brain decides where to
 * go and what to look at, the walker moves it, and a pose job is handed to a worker; the finished
 * pose comes back a tick later and only the bones that changed are sent.
 *
 * <p>A creature without a brain is the setup preview: it stands still and hears nothing.
 */
public final class Cascaron {
    static final double HEALTH = 1000;
    static final double HITBOX_WIDTH = 0.9, HITBOX_HEIGHT = 2.2;
    static final float EYE_HEIGHT = 1.22f;
    /** Height (blocks at size 1) the body pitch and roll pivot around. */
    static final float PIVOT_HEIGHT = 0.72f;
    private static final double LOD_FULL = 32, LOD_HALF = 56, LOD_MAX = 96;

    static final int IDLE = 0, RUNNING = 1, READY = 2;

    private final Cascarones manager;
    private final CascaronRig rig;
    private final CascaronBehavior brain;
    private final UUID id = UUID.randomUUID();

    // ---- pose pipeline
    final CascaronPose pose;
    private final CascaronDisplays displays;
    final AtomicInteger frame = new AtomicInteger(IDLE);
    private float[] front;
    private int lastEval = Integer.MIN_VALUE;
    private int interval = 1;
    private int age;
    // diagnostics
    final AtomicInteger evaluations = new AtomicInteger();
    private int applied, lastLod = -1;

    // ---- movement (read and written by the walker)
    private final CascaronWalker walker;
    double x, y, z, vx, vy, vz;
    float yaw, pitch, roll, yawVel;
    boolean moving, running;
    final double walkSpeed, acceleration, runThreshold;
    private double pvx, pvy, pvz;

    // ---- what it wants
    private Location goal;
    private double pace = 1.0, stopDistance = 0.35;
    private Entity lookEntity;
    private Location lookPoint;

    // ---- world
    private LivingEntity carrier;
    private Location home;
    private double attachY = Double.NaN;
    private int calibrateIn;
    private volatile boolean removed;
    /** null = everyone sees it; otherwise only these players. */
    private volatile Set<UUID> viewers;
    /** The carrier whose scheduler is ticking this creature. */
    LivingEntity scheduledFor;
    /** Wall time of the last tick (or spawn); the watchdog rebuilds creatures that stopped ticking. */
    volatile long lastTick = System.currentTimeMillis();
    volatile boolean respawnPending;

    Cascaron(Cascarones manager, CascaronRig rig, CascaronBehavior brain, Location at,
             double walkSpeed, double acceleration, boolean waterOnly) {
        this.manager = manager;
        this.rig = rig;
        this.brain = brain;
        this.pose = new CascaronPose(rig);
        this.front = new float[rig.bones * 16];
        this.displays = new CascaronDisplays(rig, this::prepare);
        this.walker = new CascaronWalker(waterOnly);
        this.walkSpeed = walkSpeed;
        this.acceleration = acceleration;
        this.runThreshold = (rig.walkRef + rig.runRef) * 0.5;
        this.home = at.clone();
        this.yaw = at.getYaw();
    }

    // ================================================================== state

    public LivingEntity carrier() {
        return carrier;
    }

    public boolean isSpawned() {
        return carrier != null && carrier.isValid();
    }

    public boolean isRemoved() {
        return removed;
    }

    public World world() {
        return isSpawned() ? carrier.getWorld() : home.getWorld();
    }

    public Location location() {
        return isSpawned() ? carrier.getLocation() : home.clone();
    }

    float yaw() {
        return yaw;
    }

    float size() {
        return rig.size;
    }

    CascaronBehavior brain() {
        return brain;
    }

    // ================================================================== what the brain asks for

    /** Walks to a point of its layer; {@code pace} 1 = wander speed, more runs. */
    void walkTo(Location to, double pace, double stopDistance) {
        this.goal = to.clone();
        this.pace = pace;
        this.stopDistance = stopDistance;
    }

    void stay() {
        goal = null;
    }

    boolean walking() {
        return goal != null;
    }

    /** The current walk is done: target reached, or as close as its pool allows. */
    boolean pathDone() {
        return walker.arrived();
    }

    void lookAt(Entity e) {
        lookEntity = e;
        lookPoint = null;
    }

    void lookAt(Location l) {
        lookPoint = l == null ? null : l.clone();
        lookEntity = null;
    }

    void clearLook() {
        lookEntity = null;
        lookPoint = null;
    }

    // fades are whole ticks: attack 2, grab 1, roar 5, end 10
    void playAttack() {
        pose.staged.queue(rig.attack, 0.1f, 1.15f);
    }

    void playGrab() {
        pose.staged.queue(rig.grab, 0.05f, 1f);
    }

    void playRoar() {
        pose.staged.queue(rig.roar, 0.25f, 1f);
    }

    /** Fades the current move (attack, grab, roar) out. */
    void endMove() {
        pose.staged.queue(null, 0.5f, 1f);
    }

    /** A point in front of the eye (1/16 block), where it would see from. */
    Location eyePoint(float forward) {
        return bonePoint(rig.eye, 0, 0, forward);
    }

    /** Tip of the right claw, where the swipe lands. */
    Location clawPoint() {
        return bonePoint(rig.handR, 0, 0, 2);
    }

    private Location bonePoint(int bone, float px, float py, float pz) {
        float[] out = new float[3];
        CascaronPose.transformPoint(front, bone, px / 16f, py / 16f, pz / 16f, out);
        return location().add(out[0], out[1] + attach(), out[2]);
    }

    // ================================================================== for the walker

    Location goal() {
        return goal;
    }

    double pace() {
        return pace;
    }

    double stopDistance() {
        return stopDistance;
    }

    /** Where it is looking, or null. */
    Location lookTarget() {
        Entity le = lookEntity != null && lookEntity.isValid() ? lookEntity : null;
        if (le != null) return le instanceof LivingEntity l ? l.getEyeLocation() : le.getLocation();
        return lookPoint;
    }

    /**
     * Reads where vanilla actually put the carrier: velocity becomes the real displacement.
     * @return squared distance moved since the last tick
     */
    double readCarrier() {
        Location l = carrier.getLocation();
        double mx = l.getX() - x, my = l.getY() - y, mz = l.getZ() - z;
        if (mx * mx + my * my + mz * mz < 4.0) {   // ignore jumps from outside teleports
            vx = mx;
            vy = my;
            vz = mz;
        }
        x = l.getX();
        y = l.getY();
        z = l.getZ();
        return mx * mx + my * my + mz * mz;
    }

    /** Hands the velocity to vanilla, which moves and collides the carrier during its own tick. */
    void driveCarrier() {
        if (isSpawned()) carrier.setVelocity(new Vector(vx, vy, vz));
    }

    // ================================================================== audience

    /** Only these players ever receive it (null = everyone). */
    void setViewers(Collection<UUID> ids) {
        Set<UUID> old = viewers;
        if (ids == null) {
            viewers = null;
            forEachEntity(en -> en.setVisibleByDefault(true));
            return;
        }
        Set<UUID> next = ConcurrentHashMap.newKeySet();
        next.addAll(ids);
        viewers = next;
        forEachEntity(en -> en.setVisibleByDefault(false));
        if (old != null) {
            for (UUID gone : old) {
                if (next.contains(gone)) continue;
                Player p = Bukkit.getPlayer(gone);
                if (p != null) forEachEntity(en -> p.hideEntity(manager.plugin, en));
            }
        }
        showToViewers();
    }

    public void addViewer(Player p) {
        Set<UUID> v = viewers;
        if (v == null) {
            setViewers(Set.of(p.getUniqueId()));
            return;
        }
        v.add(p.getUniqueId());
        forEachEntity(en -> p.showEntity(manager.plugin, en));
    }

    public void removeViewer(Player p) {
        Set<UUID> v = viewers;
        if (v == null) return;
        v.remove(p.getUniqueId());
        forEachEntity(en -> p.hideEntity(manager.plugin, en));
    }

    public boolean canSee(Player p) {
        Set<UUID> v = viewers;
        return v == null || v.contains(p.getUniqueId());
    }

    /** Whether this entity is its carrier or one of its body parts. */
    public boolean owns(Entity e) {
        if (e == null) return false;
        return e.equals(carrier) || displays.owns(e);
    }

    /** Live body parts (0 = the body never rendered). For diagnostics. */
    public int displayCount() {
        return displays.count();
    }

    /** One line with the state of the pipeline, for /ds creatures and /ds spawncreature. */
    public String debug(Player viewer) {
        int[] seen = {0, 0};
        if (viewer != null) displays.forEach(en -> {
            seen[1]++;
            if (viewer.canSee(en)) seen[0]++;
        });
        return "age=" + age + " frame=" + frame.get() + " lod=" + lastLod + " evals=" + evaluations.get() + " applied=" + applied
                + " parts=" + displays.count() + "/" + rig.parts() + " attach=" + String.format("%.2f", attach())
                + " " + displays.sample() + (viewer != null ? " youSee=" + seen[0] + "/" + seen[1] : "")
                + " carrierSeen=" + (viewer != null && carrier != null && viewer.canSee(carrier));
    }

    /** Body parts the model has. For diagnostics. */
    public int partCount() {
        return rig.parts();
    }

    /** Item model of the main body part. For diagnostics. */
    public NamespacedKey bodyModel() {
        return rig.itemModel[rig.body];
    }

    private void prepare(Entity en) {
        if (viewers != null) en.setVisibleByDefault(false);
    }

    private void forEachEntity(Consumer<Entity> c) {
        if (carrier != null && carrier.isValid()) c.accept(carrier);
        displays.forEach(c);
    }

    /**
     * Measures how high the displays ride above the carrier feet. A reading of 0 comes from a
     * carrier spawned in a chunk nobody had loaded yet (riders not placed): ignored, tried later.
     */
    private boolean calibrate() {
        double m = displays.measureAttach(carrier);
        if (Double.isNaN(m) || m < 0.05) return false;
        if (Double.isNaN(attachY) || Math.abs(m - attachY) > 0.02) {
            attachY = m;
            pose.staged.forceFull = true;
        }
        return true;
    }

    /**
     * Paper ignores showEntity for an entity that is not valid yet, which is the case when a level
     * creature spawns in a chunk no player has loaded (everyone still in the waiting room). So the
     * players of its match who still cannot see it are shown it again once it is in the world.
     */
    private void showToMissingViewers() {
        Set<UUID> v = viewers;
        if (v == null || !isSpawned()) return;
        for (UUID u : v) {
            Player p = Bukkit.getPlayer(u);
            if (p == null || p.getWorld() != carrier.getWorld() || p.canSee(carrier)) continue;
            forEachEntity(en -> p.showEntity(manager.plugin, en));
        }
    }

    private void showToViewers() {
        Set<UUID> v = viewers;
        if (v == null) return;
        for (UUID u : v) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) forEachEntity(en -> p.showEntity(manager.plugin, en));
        }
    }

    // ================================================================== lifecycle

    public void remove() {
        if (removed) return;
        removed = true;
        if (brain != null) brain.onRemove(this);
        despawn();
        manager.unregister(this);
    }

    void spawn() {
        World w = home.getWorld();
        Location at = home.clone();
        at.setPitch(0);
        NamespacedKey tag = manager.tag;
        carrier = w.spawn(at, Ravager.class, c -> {
            c.setInvisible(true);
            c.setSilent(true);
            c.setPersistent(false);
            c.setRemoveWhenFarAway(false);
            c.setCollidable(false);
            c.setCanPickupItems(false);
            // AI stays on so vanilla physics moves it from the velocity set each tick (the client
            // interpolates it like any mob); unaware = no brain, no goals.
            c.setGravity(false);
            c.setAware(false);
            attr(c, Attribute.MAX_HEALTH, HEALTH);
            double base = c.getHeight(), baseW = c.getWidth();
            if (base > 0) {
                double sc = HITBOX_HEIGHT * rig.size / base;
                if (baseW > 0) sc = Math.min(sc, HITBOX_WIDTH * rig.size / baseW);
                attr(c, Attribute.SCALE, sc);
            }
            attr(c, Attribute.KNOCKBACK_RESISTANCE, 1.0);
            attr(c, Attribute.STEP_HEIGHT, 0);           // vanilla would step it onto ledges: it never climbs
            attr(c, Attribute.SAFE_FALL_DISTANCE, 64);
            c.setHealth(HEALTH);
            c.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id.toString());
            prepare(c);
        });
        x = at.getX();
        y = at.getY();
        z = at.getZ();
        vx = vy = vz = 0;
        lastTick = System.currentTimeMillis();
        displays.spawn(carrier, tag, id.toString());
        manager.index(this, carrier);
        showToViewers();
        manager.schedule(this);
        attachY = Double.NaN;
        calibrateIn = 2;
        pose.staged.forceFull = true;
        if (age == 0) {
            pose.staged.queue(rig.spawn, 0f, 1f);
            if (brain != null) brain.onSpawn(this);
        }
    }

    /** Rebuilds it where it was once that chunk is loaded. */
    boolean respawn() {
        if (removed) return true;
        if (isSpawned()) {
            lastTick = System.currentTimeMillis();
            manager.schedule(this);
            return true;
        }
        if (carrier != null) despawn();
        World w = home.getWorld();
        if (w == null) {
            remove();
            return true;
        }
        if (!w.isChunkLoaded(home.getBlockX() >> 4, home.getBlockZ() >> 4)) return false;
        spawn();
        return true;
    }

    Location home() {
        return home;
    }

    private void despawn() {
        displays.remove();
        if (carrier != null) {
            if (carrier.isValid()) home = carrier.getLocation();
            manager.unindex(carrier);
            carrier.remove();
        }
        carrier = null;
    }

    /** One tick on the carrier's region thread: brain, walk, pose. */
    void tick() {
        if (removed || !isSpawned()) return;
        lastTick = System.currentTimeMillis();
        age++;
        if (age % 20 == 0 && !displays.valid()) {
            displays.remove();
            displays.spawn(carrier, manager.tag, id.toString());
            showToViewers();
            pose.staged.forceFull = true;
        } else if (age % 40 == 0) {
            displays.remount(carrier);
            calibrate();
        }
        if ((age & 7) == 0) displays.resetRotation();
        if (calibrateIn > 0 && --calibrateIn == 0 && !calibrate()) calibrateIn = 5;
        if (age % 20 == 1) showToMissingViewers();

        if (brain != null) brain.onTick(this);
        else stay();
        if (removed || !isSpawned()) return;
        walker.tick(this);
        if (removed || !isSpawned()) return;
        stage();

        if (frame.get() == READY) applyFrame();
        if (frame.get() != IDLE) return;
        int every = lodInterval();
        lastLod = every;
        if (every <= 0) return;
        if (lastEval != Integer.MIN_VALUE && age - lastEval < every) return;
        interval = every;
        pose.staged.interval = lastEval == Integer.MIN_VALUE ? 1 : Math.min(8, age - lastEval);
        lastEval = age;
        pose.in.copyFrom(pose.staged);
        pose.staged.clearMoves();
        pose.staged.forceFull = false;
        frame.set(RUNNING);
        manager.evaluate(this);
    }

    /** Frames between pose updates from the closest player who sees it (0 = nobody near: frozen). */
    private int lodInterval() {
        Location at = location();
        double best = Double.MAX_VALUE;
        for (Player p : at.getNearbyPlayers(LOD_MAX)) {
            if (canSee(p)) best = Math.min(best, p.getLocation().distanceSquared(at));
        }
        if (best == Double.MAX_VALUE) return 0;
        if (best <= LOD_FULL * LOD_FULL) return 1;
        if (best <= LOD_HALF * LOD_HALF) return 2;
        return 4;
    }

    private void stage() {
        CascaronPose.Input s = pose.staged;
        double yr = Math.toRadians(yaw);
        double cos = Math.cos(yr), sin = Math.sin(yr);
        double ax = vx - pvx, ay = vy - pvy, az = vz - pvz;
        pvx = vx;
        pvy = vy;
        pvz = vz;
        s.yaw = yaw;
        s.pitch = pitch;
        s.roll = roll;
        s.yawVel = yawVel;
        s.velX = (float) (vx * cos + vz * sin);
        s.velZ = (float) (-vx * sin + vz * cos);
        s.velY = (float) vy;
        s.accX = (float) (ax * cos + az * sin);
        s.accZ = (float) (-ax * sin + az * cos);
        s.accY = (float) ay;
        s.speed = (float) Math.sqrt(vx * vx + vz * vz);
        s.attachY = (float) attach();
        s.moving = moving;
        s.running = running;

        Location lp = lookTarget();
        if (lp != null && lp.getWorld() == world()) {
            double ex = x, ey = y + EYE_HEIGHT * rig.size, ez = z;
            double dx = lp.getX() - ex, dy = lp.getY() - ey, dz = lp.getZ() - ez;
            float worldYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            s.lookYaw = CascaronWalker.wrapDeg(worldYaw - yaw);
            s.lookPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            s.looking = true;
        } else {
            s.looking = false;
        }
    }

    /** Swaps in the finished pose and sends the changed bones. */
    private void applyFrame() {
        float[] done = pose.back;
        pose.back = front;
        front = done;
        if (isSpawned()) displays.apply(front, pose.dirty, interval + 1);
        applied++;
        frame.set(IDLE);
    }

    private double attach() {
        if (!Double.isNaN(attachY)) return attachY;
        return isSpawned() ? carrier.getHeight() : HITBOX_HEIGHT;
    }

    // ================================================================== events (from Cascarones)


    void clicked(Player p) {
        if (brain != null) brain.onClick(this, p);
    }

    private static void attr(LivingEntity e, Attribute a, double v) {
        AttributeInstance inst = e.getAttribute(a);
        if (inst != null) inst.setBaseValue(v);
    }
}
