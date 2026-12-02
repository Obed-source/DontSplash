package io.github.obedsource.dontsplash.setup;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.event.ArenaSaveEvent;
import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.arena.Platform;
import io.github.obedsource.dontsplash.config.Lang;
import io.github.obedsource.dontsplash.creature.CreatureType;
import io.github.obedsource.dontsplash.items.HotbarItems;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import io.github.obedsource.dontsplash.creature.cascaron.Cascaron;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Arena setup mode: creative, building allowed, and the tools. A level is: a creature hearing zone
 * (two clicks of the wand), a start (only level 1: every other level starts at the previous goal),
 * a creature (the egg) and a goal. A chat tutorial with clickable steps guides the whole way.
 */
public final class SetupManager implements Listener {
    private static final Particle.DustOptions ZONE = new Particle.DustOptions(Color.fromRGB(0x29, 0xd6, 0xff), 1.4f);
    private static final Particle.DustOptions CORNER = new Particle.DustOptions(Color.fromRGB(0xff, 0xd0, 0x29), 1.8f);
    private static final Particle.DustOptions OLD = new Particle.DustOptions(Color.fromRGB(0x60, 0x60, 0x80), 1.0f);
    private static final Particle.DustOptions GOAL = new Particle.DustOptions(Color.fromRGB(0x3c, 0xff, 0x6a), 1.6f);
    private static final Particle.DustOptions START = new Particle.DustOptions(Color.fromRGB(0xff, 0x55, 0xe0), 1.6f);
    private static final Particle.DustOptions TRUE_PLATFORM = new Particle.DustOptions(Color.fromRGB(0x3c, 0xff, 0x6a), 0.9f);
    private static final Particle.DustOptions FALSE_PLATFORM = new Particle.DustOptions(Color.fromRGB(0xff, 0x3a, 0x3a), 0.9f);
    private static final Particle.DustOptions TRUE_FLASH = new Particle.DustOptions(Color.fromRGB(0x3c, 0xff, 0x6a), 1.6f);
    private static final Particle.DustOptions FALSE_FLASH = new Particle.DustOptions(Color.fromRGB(0xff, 0x3a, 0x3a), 1.6f);
    private static final Particle.DustOptions REMOVED_FLASH = new Particle.DustOptions(Color.fromRGB(0x9a, 0x9a, 0x9a), 1.6f);
    private static final Particle.DustOptions ERROR_FLASH = new Particle.DustOptions(Color.fromRGB(0xff, 0xa0, 0x00), 1.6f);

    private final DontSplash plugin;
    private final Map<UUID, SetupSession> sessions = new ConcurrentHashMap<>();

    public SetupManager(DontSplash plugin) {
        this.plugin = plugin;
    }

    private Lang lang() {
        return plugin.settings().lang;
    }

    public SetupSession of(Player p) {
        return sessions.get(p.getUniqueId());
    }

    public boolean anyActive() {
        return !sessions.isEmpty();
    }

    /** Worlds somebody is building in right now (they are saved again while that lasts). */
    public Set<World> worldsInUse() {
        Set<World> out = ConcurrentHashMap.newKeySet();
        for (SetupSession s : sessions.values()) {
            Player p = Bukkit.getPlayer(s.editor());
            if (p != null) out.add(p.getWorld());
        }
        return out;
    }

    // ================================================================== start / end

    public void start(Player p, String id, boolean edit) {
        Session ses = plugin.sessions().get(p);
        if (ses.state() != PlayerState.LOBBY) {
            Fx.msg(p, "setup.leave-match-first");
            return;
        }
        String key = id.toLowerCase(Locale.ROOT);
        if (!key.matches("[a-z0-9_-]{1,32}")) {
            Fx.msg(p, "setup.bad-name");
            return;
        }
        for (SetupSession s : sessions.values()) {
            if (s.arena().id().equals(key)) {
                Fx.msg(p, "setup.in-use");
                return;
            }
        }
        // editing puts the false platforms back as real blocks: never while a match uses the map
        for (io.github.obedsource.dontsplash.game.Match m : plugin.matches().all()) {
            if (m.arena().id().equalsIgnoreCase(key)) {
                Fx.msg(p, "setup.arena-busy", "arena", key);
                return;
            }
        }
        Arena existing = plugin.arenas().get(key);
        Arena arena;
        if (edit) {
            if (existing == null) {
                Fx.msg(p, "setup.unknown-arena", "arena", id);
                return;
            }
            arena = existing;
        } else {
            if (existing != null) {
                Fx.msg(p, "setup.exists", "arena", existing.id());
                return;
            }
            arena = new Arena(key);
        }
        SetupSession s = new SetupSession(p.getUniqueId(), arena, edit);
        sessions.put(p.getUniqueId(), s);
        arena.editing(true);
        // the false platforms become their real blocks again while the map is edited
        if (edit) plugin.falsePlatforms().restore(arena);
        ses.state(PlayerState.SETUP);
        ses.setup(s);
        s.current(newLevel(arena));
        Sched.entity(p, () -> {
            plugin.lobby().resetPlayer(p, GameMode.CREATIVE);
            plugin.items().giveSetup(p);
            plugin.visibility().refresh(p);
            // existing levels: show their creatures
            for (Level l : arena.levels()) showPreview(p, s, l);
            // editing: straight to the arena, at the start of its first level
            Location spawn = edit ? arena.spawn() : null;
            if (spawn != null && spawn.getWorld() != null) {
                Sched.teleport(p, spawn).thenRun(() -> plugin.worldRules().refreshSaving());
            }
        });
        plugin.worldRules().refreshSaving();
        s.markers = Sched.entityTimer(p, t -> markers(p, s), 10L, 10L);
        Fx.msg(p, edit ? "setup.started-edit" : "setup.started", "arena", arena.displayName(), "levels", arena.levelCount());
        tutorial(p, s);
    }

    private Level newLevel(Arena a) {
        Level l = new Level(a.levelCount() + 1);
        l.push(plugin.settings().pushFromLevel > 0 && l.number() >= plugin.settings().pushFromLevel);
        if (l.number() > 1) l.start(a.level(l.number() - 1).goal());
        CreatureType first = plugin.creatures().getOrDefault(null);
        if (first != null) l.creatureType(first.id());
        return l;
    }

    /** Leaves setup without saving the open level (levels already closed stay in memory only if saved). */
    public void cancel(Player p) {
        SetupSession s = sessions.remove(p.getUniqueId());
        if (s == null) return;
        close(p, s);
        discard(s);
        Fx.msg(p, "setup.cancelled");
        plugin.lobby().send(p, false);
    }

    /** The player left the server while building: same as cancelling. */
    public void quit(Player p) {
        SetupSession s = sessions.remove(p.getUniqueId());
        if (s == null) return;
        close(p, s);
        discard(s);
    }

    /**
     * Throws away the unsaved changes of an edited arena (it is read again from its file) and
     * processes its saved false platforms again. A new arena that was never saved just goes.
     */
    private void discard(SetupSession s) {
        s.arena().editing(false);
        if (!s.editing()) return;
        Arena saved = plugin.arenas().reload(s.arena().id());
        if (saved != null) plugin.falsePlatforms().apply(saved);
    }

    private void close(Player p, SetupSession s) {
        if (s.markers != null) s.markers.cancel();
        for (Cascaron e : s.previews.values()) removeModel(e);
        s.previews.clear();
        Session ses = plugin.sessions().get(p.getUniqueId());
        if (ses != null) ses.setup(null);
        plugin.worldRules().refreshSaving();
    }

    public void shutdown() {
        for (Map.Entry<UUID, SetupSession> e : sessions.entrySet()) {
            SetupSession s = e.getValue();
            if (s.markers != null) s.markers.cancel();
            for (Cascaron m : s.previews.values()) {
                try {
                    m.remove();
                } catch (RuntimeException ignored) {
                    // shutting down
                }
            }
        }
        sessions.clear();
    }

    // ================================================================== steps

    public void setSpawn(Player p) {
        SetupSession s = need(p);
        if (s == null) return;
        Level l = s.current();
        if (l.number() > 1) {
            Fx.msg(p, "setup.spawn-automatic", "level", l.number(), "previous", l.number() - 1);
            return;
        }
        l.start(p.getLocation());
        Fx.msg(p, "setup.spawn-set", "level", l.number());
        Fx.sound(p, "checkpoint");
        tutorial(p, s);
    }

    public void setGoal(Player p) {
        SetupSession s = need(p);
        if (s == null) return;
        Level l = s.current();
        if (l.start() != null && l.start().getWorld() != p.getWorld()) {
            Fx.msg(p, "setup.same-world");
            return;
        }
        l.goal(p.getLocation());
        Fx.msg(p, "setup.goal-set", "level", l.number());
        Fx.sound(p, "checkpoint");
        tutorial(p, s);
    }

    public void push(Player p, Boolean on) {
        SetupSession s = need(p);
        if (s == null) return;
        boolean v = on == null ? !s.current().push() : on;
        s.current().push(v);
        Fx.msg(p, v ? "setup.push-on" : "setup.push-off", "level", s.current().number());
    }

    /** Closes the open level and starts the next one at its goal. */
    public void nextLevel(Player p) {
        SetupSession s = need(p);
        if (s == null) return;
        Level l = s.current();
        if (!l.complete()) {
            Fx.msg(p, "setup.level-incomplete", "level", l.number());
            tutorial(p, s);
            return;
        }
        s.arena().mutableLevels().add(l);
        Fx.msg(p, "setup.level-closed", "level", l.number());
        Fx.sound(p, "match-create");
        s.current(newLevel(s.arena()));
        tutorial(p, s);
    }

    /** Removes the last closed level (and its creature) and reopens nothing: the open level is renumbered. */
    public void undoLevel(Player p) {
        SetupSession s = need(p);
        if (s == null) return;
        List<Level> levels = s.arena().mutableLevels();
        if (levels.isEmpty()) {
            Fx.msg(p, "setup.nothing-to-undo");
            return;
        }
        Level removed = levels.remove(levels.size() - 1);
        Cascaron prev = s.previews.remove(removed.number());
        if (prev != null) removeModel(prev);
        Cascaron open = s.previews.remove(s.current().number());
        if (open != null) removeModel(open);
        s.current(newLevel(s.arena()));
        Fx.msg(p, "setup.level-removed", "level", removed.number());
        tutorial(p, s);
    }

    /** Saves the arena. The open level is added when complete, dropped when empty, refused when half done. */
    public void finish(Player p) {
        SetupSession s = need(p);
        if (s == null) return;
        Level l = s.current();
        boolean empty = !l.hasZone() && l.goal() == null && l.creatureSpawn() == null && (l.number() > 1 || l.start() == null);
        if (!empty && !l.complete()) {
            Fx.msg(p, "setup.finish-incomplete", "level", l.number());
            tutorial(p, s);
            return;
        }
        if (!empty) s.arena().mutableLevels().add(l);
        if (s.arena().levels().isEmpty()) {
            Fx.msg(p, "setup.finish-empty");
            if (!empty) s.arena().mutableLevels().remove(l);
            return;
        }
        s.arena().editing(false);
        plugin.arenas().save(s.arena());
        // the false platforms lose their blocks and keep their look
        plugin.falsePlatforms().apply(s.arena());
        plugin.worldRules().apply();
        World w = s.arena().spawn() == null ? null : s.arena().spawn().getWorld();
        if (w != null) Sched.global(w::save);
        sessions.remove(p.getUniqueId());
        close(p, s);
        new ArenaSaveEvent(p, s.arena()).call();
        Fx.msg(p, "setup.saved", "arena", s.arena().displayName(), "levels", s.arena().levelCount());
        plugin.lobby().send(p, false);
    }

    private SetupSession need(Player p) {
        SetupSession s = sessions.get(p.getUniqueId());
        if (s == null) Fx.msg(p, "setup.not-in-setup");
        return s;
    }

    // ================================================================== tools

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent ev) {
        Player p = ev.getPlayer();
        SetupSession s = sessions.get(p.getUniqueId());
        if (s == null || ev.getHand() != EquipmentSlot.HAND) return;
        ItemStack hand = ev.getItem();
        String tag = Items.tagOf(hand);
        if (tag == null || !tag.startsWith(HotbarItems.SETUP + ":")) return;
        String tool = tag.substring(HotbarItems.SETUP.length() + 1);
        Block b = ev.getClickedBlock();
        if (tool.equals("wand")) {
            ev.setCancelled(true);
            if (b == null || (ev.getAction() != Action.LEFT_CLICK_BLOCK && ev.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
            corner(p, s, b, ev.getAction() == Action.LEFT_CLICK_BLOCK ? null : Boolean.FALSE);
        } else if (tool.startsWith("egg:")) {
            ev.setCancelled(true);
            if (b == null || ev.getAction() != Action.RIGHT_CLICK_BLOCK) return;
            placeCreature(p, s, tool.substring(4), b);
        } else if (tool.equals(TRUE_TOOL) || tool.equals(FALSE_TOOL)) {
            ev.setCancelled(true);
            if (b == null || ev.getAction() != Action.RIGHT_CLICK_BLOCK) return;
            platform(p, s, b, tool.equals(TRUE_TOOL) ? Platform.Kind.TRUE : Platform.Kind.FALSE);
        }
    }

    /** Creative players break blocks with left clicks: the setup tools must not. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent ev) {
        SetupSession s = sessions.get(ev.getPlayer().getUniqueId());
        if (s == null) return;
        String tag = Items.tagOf(ev.getPlayer().getInventory().getItemInMainHand());
        if (tag == null) return;
        if (tag.equals(HotbarItems.SETUP + ":wand") || tag.equals(HotbarItems.SETUP + ":" + TRUE_TOOL)
                || tag.equals(HotbarItems.SETUP + ":" + FALSE_TOOL)) {
            ev.setCancelled(true);
        }
    }

    // ================================================================== platforms

    /** Item ids (items.yml setup.*) of the stick (true platforms) and the feather (false ones). */
    public static final String TRUE_TOOL = "true-platforms", FALSE_TOOL = "false-platforms";

    /**
     * One right click: the whole platform under the click is found and registered (true ones get
     * the next lighting number), or, when it is already registered with this same tool, removed
     * (true ones after it move up a number). Every outcome gets a message and a short flash.
     */
    private void platform(Player p, SetupSession s, Block b, Platform.Kind kind) {
        Level l = levelAt(s, b);
        if (l == null) {
            fail(p, "setup.platform-no-zone");
            return;
        }
        Location arenaSpawn = s.arena().spawn();
        if (arenaSpawn != null && arenaSpawn.getWorld() != null && arenaSpawn.getWorld() != b.getWorld()) {
            fail(p, "setup.platform-wrong-world", "world", arenaSpawn.getWorld().getName());
            return;
        }
        String world = b.getWorld().getName();
        Platform existing = platformAt(s, world, b.getX(), b.getY(), b.getZ());
        if (existing != null) {
            Level owner = levelOf(s, existing);
            if (existing.kind() != kind) {
                fail(p, existing.kind() == Platform.Kind.TRUE ? "setup.platform-is-true" : "setup.platform-is-false",
                        "number", owner == null ? "?" : owner.order(existing));
                flash(p, existing, ERROR_FLASH);
                return;
            }
            int number = owner == null ? 0 : owner.order(existing);
            if (owner != null) owner.removePlatform(existing);
            flash(p, existing, REMOVED_FLASH);
            p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.7f);
            if (kind == Platform.Kind.TRUE) {
                Fx.msg(p, "setup.platform-true-removed", "number", number, "level", owner == null ? "?" : owner.number(),
                        "count", owner == null ? 0 : owner.truePlatforms().size());
            } else {
                Fx.msg(p, "setup.platform-false-removed", "level", owner == null ? "?" : owner.number());
            }
            return;
        }

        var cfg = plugin.settings().platforms;
        PlatformScanner.Result r = PlatformScanner.scan(b, l, cfg.maxRadius(), cfg.maxBlocks());
        switch (r.status()) {
            case INVALID_START -> {
                fail(p, "setup.platform-invalid", "block", b.getType().name().toLowerCase(Locale.ROOT));
                return;
            }
            case OUT_OF_ZONE -> {
                fail(p, "setup.platform-no-zone");
                return;
            }
            case TOO_WIDE -> {
                fail(p, "setup.platform-too-wide", "radius", cfg.maxRadius());
                return;
            }
            case TOO_MANY -> {
                fail(p, "setup.platform-too-many", "max", cfg.maxBlocks());
                return;
            }
            default -> {
            }
        }
        // no block may belong to another platform (of any level)
        for (int i = 0; i < r.size(); i++) {
            Platform other = platformAt(s, world, r.x()[i], r.y()[i], r.z()[i]);
            if (other != null) {
                fail(p, "setup.platform-overlap");
                flash(p, other, ERROR_FLASH);
                return;
            }
        }
        String[] original = null;
        boolean water = false;
        if (kind == Platform.Kind.FALSE) {
            original = new String[r.size()];
            for (int i = 0; i < r.size(); i++) {
                original[i] = b.getWorld().getBlockAt(r.x()[i], r.y()[i], r.z()[i]).getBlockData().getAsString();
            }
            water = besideWater(b.getWorld(), r);
        }
        Platform pl = new Platform(l.nextPlatformId(), kind, world, r.x(), r.y(), r.z(), original, water);
        l.addPlatform(pl);
        if (kind == Platform.Kind.TRUE) {
            flash(p, pl, TRUE_FLASH);
            p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.5f + 0.1f * Math.min(15, l.order(pl)));
            Fx.msg(p, "setup.platform-true-added", "number", l.order(pl), "blocks", r.size(), "level", l.number());
        } else {
            flash(p, pl, FALSE_FLASH);
            p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.8f);
            Fx.msg(p, "setup.platform-false-added", "blocks", r.size(), "level", l.number(),
                    "fill", lang().format(water ? "setup.platform-fill-water" : "setup.platform-fill-air"));
        }
    }

    /** The level whose zone holds the block: the open one first, then the finished ones. */
    private static Level levelAt(SetupSession s, Block b) {
        Location c = b.getLocation().add(0.5, 0, 0.5);
        Level cur = s.current();
        if (cur != null && cur.inZone(c)) return cur;
        for (Level l : s.arena().levels()) if (l.inZone(c)) return l;
        return null;
    }

    private static Platform platformAt(SetupSession s, String world, int x, int y, int z) {
        Level cur = s.current();
        if (cur != null) {
            Platform p = cur.platformAt(world, x, y, z);
            if (p != null) return p;
        }
        for (Level l : s.arena().levels()) {
            Platform p = l.platformAt(world, x, y, z);
            if (p != null) return p;
        }
        return null;
    }

    private static Level levelOf(SetupSession s, Platform p) {
        Level cur = s.current();
        if (cur != null && (cur.truePlatforms().contains(p) || cur.falsePlatforms().contains(p))) return cur;
        for (Level l : s.arena().levels()) if (l.truePlatforms().contains(p) || l.falsePlatforms().contains(p)) return l;
        return null;
    }

    /** A platform at the pool's surface: its blocks become water, so whoever steps on it falls into the pool. */
    private static boolean besideWater(World w, PlatformScanner.Result r) {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int i = 0; i < r.size(); i++) {
            for (int[] d : dirs) {
                Block n = w.getBlockAt(r.x()[i] + d[0], r.y()[i], r.z()[i] + d[1]);
                if (n.getType() == Material.WATER
                        || (n.getBlockData() instanceof org.bukkit.block.data.Waterlogged wl && wl.isWaterlogged())) {
                    return true;
                }
            }
        }
        return false;
    }

    private void fail(Player p, String key, Object... args) {
        Fx.msg(p, key, args);
        p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.8f, 0.6f);
    }

    /** Outlines every block of a platform for about 3 seconds (only the editor sees it). */
    private void flash(Player p, Platform pl, Particle.DustOptions dust) {
        int[] left = {6};
        Sched.entityTimer(p, t -> {
            if (!p.isOnline() || left[0]-- <= 0) {
                t.cancel();
                return;
            }
            Location at = new Location(p.getWorld(), 0, 0, 0);
            for (int i = 0; i < pl.size(); i++) {
                at.set(pl.x(i) + 0.5, pl.y(i) + 1.1, pl.z(i) + 0.5);
                p.spawnParticle(Particle.DUST, at, 2, 0.25, 0.02, 0.25, 0, dust);
            }
        }, 1L, 10L);
    }

    /** @param forceB null = alternate A/B with each left click; FALSE = right click always sets B */
    private void corner(Player p, SetupSession s, Block b, Boolean forceB) {
        Level l = s.current();
        boolean isA = forceB == null ? s.nextIsA : false;
        if (isA) {
            s.cornerA = b.getLocation();
            s.cornerB = null;
            s.nextIsA = false;
            Fx.msg(p, "setup.corner-a", "x", b.getX(), "z", b.getZ());
        } else {
            if (s.cornerA == null) {
                Fx.msg(p, "setup.corner-a-first");
                return;
            }
            s.cornerB = b.getLocation();
            s.nextIsA = true;
            l.zone(s.cornerA.getBlockX(), s.cornerA.getBlockZ(), b.getX(), b.getZ());
            int w = (int) (l.maxX() - l.minX()), d = (int) (l.maxZ() - l.minZ());
            Fx.msg(p, "setup.corner-b", "x", b.getX(), "z", b.getZ(), "width", w, "depth", d, "level", l.number());
            tutorial(p, s);
        }
        Fx.sound(p, "menu-click");
    }

    private void placeCreature(Player p, SetupSession s, String typeId, Block b) {
        CreatureType type = plugin.creatures().get(typeId);
        if (type == null) return;
        Level l = s.current();
        Location at = placeOn(b);
        at.setYaw(p.getLocation().getYaw() + 180);
        l.creatureSpawn(at);
        l.creatureType(type.id());
        showPreview(p, s, l);
        Fx.msg(p, "setup.creature-set", "creature", type.displayName(), "level", l.number());
        tutorial(p, s);
    }

    private void showPreview(Player p, SetupSession s, Level l) {
        Cascaron old = s.previews.remove(l.number());
        if (old != null) removeModel(old);
        Location at = l.creatureSpawn();
        CreatureType type = plugin.creatures().getOrDefault(l.creatureType());
        if (at == null || type == null) return;
        Sched.at(at, () -> {
            Cascaron e = type.spawnPreview(at, List.of(p.getUniqueId()));
            Cascaron prev = s.previews.put(l.number(), e);
            if (prev != null) removeModel(prev);
            if (!sessions.containsKey(p.getUniqueId())) removeModel(e);
        });
    }

    private static void removeModel(Cascaron e) {
        if (e.carrier() != null && e.carrier().isValid()) Sched.entity(e.carrier(), e::remove);
        else Sched.global(e::remove);
    }

    /** Feet position for a creature on this block: the pool floor under water, else on top of it. */
    private static Location placeOn(Block hit) {
        Block b = hit;
        if (b.getType() == Material.WATER) {
            int guard = 0;
            while (b.getRelative(0, -1, 0).getType() == Material.WATER && guard++ < 64) b = b.getRelative(0, -1, 0);
            return b.getLocation().add(0.5, 0, 0.5);
        }
        return b.getRelative(0, 1, 0).getLocation().add(0.5, 0, 0.5);
    }

    // ================================================================== markers (only the editor sees them)

    private void markers(Player p, SetupSession s) {
        if (!p.isOnline() || sessions.get(p.getUniqueId()) != s) return;
        World w = p.getWorld();
        Level cur = s.current();
        for (Level l : s.arena().levels()) {
            if (l.world() == w) outline(p, l, OLD, l.start() != null ? l.start().getY() : p.getLocation().getY(), 2.0);
            marker(p, l.goal(), GOAL);
            platformMarks(p, l);
        }
        if (cur == null) return;
        platformMarks(p, cur);
        double y = s.cornerA != null ? s.cornerA.getY() + 1.1 : p.getLocation().getY();
        if (cur.hasZone()) outline(p, cur, ZONE, y, 0.7);
        if (s.cornerA != null && s.cornerA.getWorld() == w) column(p, s.cornerA, CORNER);
        if (s.cornerB != null && s.cornerB.getWorld() == w) column(p, s.cornerB, CORNER);
        marker(p, cur.start(), START);
        marker(p, cur.goal(), GOAL);
    }

    /** Registered platforms near the editor: a green dot per block on true ones, red on false ones. */
    private static void platformMarks(Player p, Level l) {
        if (!l.hasPlatforms()) return;
        String world = p.getWorld().getName();
        Location me = p.getLocation(), at = new Location(p.getWorld(), 0, 0, 0);
        for (Platform pl : l.truePlatforms()) platformDots(p, pl, world, me, at, TRUE_PLATFORM);
        for (Platform pl : l.falsePlatforms()) platformDots(p, pl, world, me, at, FALSE_PLATFORM);
    }

    private static void platformDots(Player p, Platform pl, String world, Location me, Location at, Particle.DustOptions dust) {
        if (!pl.world().equals(world)) return;
        for (int i = 0; i < pl.size(); i++) {
            double dx = pl.x(i) + 0.5 - me.getX(), dz = pl.z(i) + 0.5 - me.getZ();
            if (dx * dx + dz * dz > 40 * 40) return;      // the whole platform is far: skip it
            at.set(pl.x(i) + 0.5, pl.y(i) + 1.05, pl.z(i) + 0.5);
            p.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
        }
    }

    private void outline(Player p, Level l, Particle.DustOptions dust, double y, double step) {
        Location at = new Location(p.getWorld(), 0, y, 0);
        double x0 = l.minX(), x1 = l.maxX(), z0 = l.minZ(), z1 = l.maxZ();
        double px = p.getLocation().getX(), pz = p.getLocation().getZ();
        for (double x = x0; x <= x1; x += step) {
            edge(p, at, x, z0, dust, px, pz);
            edge(p, at, x, z1, dust, px, pz);
        }
        for (double z = z0; z <= z1; z += step) {
            edge(p, at, x0, z, dust, px, pz);
            edge(p, at, x1, z, dust, px, pz);
        }
    }

    private static void edge(Player p, Location at, double x, double z, Particle.DustOptions dust, double px, double pz) {
        double dx = x - px, dz = z - pz;
        if (dx * dx + dz * dz > 80 * 80) return;
        at.setX(x);
        at.setZ(z);
        p.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
    }

    private static void column(Player p, Location block, Particle.DustOptions dust) {
        Location at = block.clone().add(0.5, 1, 0.5);
        for (int i = 0; i < 8; i++) {
            p.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
            at.add(0, 0.5, 0);
        }
    }

    private static void marker(Player p, Location l, Particle.DustOptions dust) {
        if (l == null || l.getWorld() != p.getWorld()) return;
        Location at = l.clone().add(0, 0.2, 0);
        for (int i = 0; i < 6; i++) {
            p.spawnParticle(Particle.DUST, at, 2, 0.15, 0, 0.15, 0, dust);
            at.add(0, 0.35, 0);
        }
    }

    // ================================================================== tutorial

    /** Tells the editor what comes next, with buttons for the commands. */
    public void tutorial(Player p, SetupSession s) {
        Lang lang = lang();
        Level l = s.current();
        SetupSession.Step step = s.next();
        p.sendMessage(Text.parse(lang.format("setup.tutorial.header", "arena", s.arena().displayName(),
                "level", l == null ? s.arena().levelCount() : l.number(), "closed", s.arena().levelCount())));
        if (l != null && l.number() > 1 && step != SetupSession.Step.CLOSE) {
            p.sendMessage(Text.parse(lang.format("setup.tutorial.start-is-previous-goal", "level", l.number(), "previous", l.number() - 1)));
        }
        switch (step) {
            case SPAWN -> p.sendMessage(line(lang.format("setup.tutorial.spawn"), "setup.tutorial.button-spawn", "/arena setspawn"));
            case ZONE -> p.sendMessage(Text.parse(lang.format("setup.tutorial.zone")));
            case CREATURE -> p.sendMessage(Text.parse(lang.format("setup.tutorial.creature")));
            case GOAL -> p.sendMessage(line(lang.format("setup.tutorial.goal"), "setup.tutorial.button-goal", "/arena setgoal"));
            case CLOSE -> {
                p.sendMessage(Text.parse(lang.format("setup.tutorial.complete", "level", l.number())));
                p.sendMessage(line(lang.format("setup.tutorial.plate"), null, null));
                Component next = button("setup.tutorial.button-next", "/arena nextlevel");
                Component fin = button("setup.tutorial.button-finish", "/arena finish");
                p.sendMessage(Component.text("  ").append(next).append(Component.text("  ")).append(fin));
                p.sendMessage(Text.parse(lang.format("setup.tutorial.push-state", "state",
                        lang.format(l.push() ? "setup.tutorial.on" : "setup.tutorial.off"))).append(Component.space())
                        .append(button("setup.tutorial.button-push", "/arena push")));
            }
            case DONE -> {
            }
        }
        if (step != SetupSession.Step.CLOSE && s.arena().levelCount() > 0 && (l == null || isEmpty(l))) {
            p.sendMessage(Component.text("  ").append(button("setup.tutorial.button-finish", "/arena finish")));
        }
    }

    private static boolean isEmpty(Level l) {
        return !l.hasZone() && l.goal() == null && l.creatureSpawn() == null;
    }

    private Component line(String text, String buttonKey, String command) {
        Component c = Text.parse(text);
        if (buttonKey != null) c = c.append(Component.space()).append(button(buttonKey, command));
        return c;
    }

    private Component button(String key, String command) {
        return Text.parse(lang().format(key)).clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Text.parse(lang().format("setup.tutorial.click-hover", "command", command))));
    }

    public Collection<SetupSession> all() {
        return sessions.values();
    }
}
