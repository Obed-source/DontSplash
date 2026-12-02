package io.github.obedsource.dontsplash.lobby;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.arena.ArenaManager;
import io.github.obedsource.dontsplash.config.YamlFile;
import io.github.obedsource.dontsplash.items.Actions;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holograms and NPCs of the lobby. None of them is saved with the world: they are created on
 * start, rebuilt if their chunk unloads, and shown only to players in the lobby, the waiting room
 * or setup.
 * <ul>
 *   <li>Holograms: one text display per viewer (so every player gets their own placeholders,
 *   their own position in a top and their own order), fixed in place, plus one invisible
 *   interaction box that takes the clicks.</li>
 *   <li>NPCs: the vanilla Mannequin (player model with a skin, Minecraft 1.21.9+); on older
 *   servers Citizens player NPCs when Citizens is installed.</li>
 * </ul>
 */
public final class LobbyDisplays implements Listener {
    public enum Backend { MANNEQUIN, CITIZENS, NONE }

    private final DontSplash plugin;
    private final NamespacedKey tag;
    private final Map<String, Holo> holos = new ConcurrentHashMap<>();
    private final Map<String, Npc> npcs = new ConcurrentHashMap<>();
    private final Map<UUID, Npc> npcByEntity = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();
    private final CitizensNpcs citizens;
    private EntityType mannequin;
    private Backend backend = Backend.NONE;
    private boolean timers;
    private long tick;

    private static final class Holo {
        final String id;
        Location at;
        List<String> lines = List.of();
        List<String> actions = List.of();
        StatType top;
        int size;
        String valueColor = "&f";
        Display.Billboard billboard = Display.Billboard.FIXED;
        Interaction hitbox;
        boolean hitboxSpawning;
        final Map<UUID, View> views = new ConcurrentHashMap<>();
        final Set<UUID> flipped = ConcurrentHashMap.newKeySet();

        Holo(String id) {
            this.id = id;
        }

        int maxLines() {
            int n = 0;
            for (String l : lines) n += l.contains("%top%") ? (top == null ? 1 : size + 2) : 1;
            return Math.max(1, n);
        }
    }

    /** One player's copy of a hologram. */
    private static final class View {
        volatile TextDisplay display;
        volatile String last;
        volatile boolean spawning, again;
    }

    private static final class Npc {
        final String id;
        Location at;
        List<String> title = List.of();
        List<String> actions = List.of();
        String skinName = "", skinValue = "", skinSignature = "";
        LivingEntity body;        // Mannequin
        Object citizen;           // Citizens NPC
        Entity citizenEntity;
        TextDisplay label;

        Npc(String id) {
            this.id = id;
        }
    }

    public LobbyDisplays(DontSplash plugin) {
        this.plugin = plugin;
        this.tag = new NamespacedKey(plugin, "lobby_display");
        this.citizens = new CitizensNpcs(plugin.getLogger());
    }

    // ================================================================== loading

    public void load() {
        removeAll();
        holos.clear();
        npcs.clear();
        npcByEntity.clear();
        try {
            mannequin = Registry.ENTITY_TYPE.get(NamespacedKey.minecraft("mannequin"));
        } catch (RuntimeException ex) {
            mannequin = null;
        }
        YamlConfiguration hy = plugin.settings().holograms.get();
        Display.Billboard defBoard = billboard(hy.getString("billboard", "FIXED"), Display.Billboard.FIXED);
        ConfigurationSection hs = hy.getConfigurationSection("holograms");
        if (hs != null) {
            for (String id : hs.getKeys(false)) {
                ConfigurationSection s = hs.getConfigurationSection(id);
                if (s == null) continue;
                Holo h = new Holo(id);
                h.at = ArenaManager.full(s.getString("location", ""));
                h.lines = s.getStringList("lines");
                h.actions = s.getStringList("actions");
                h.top = StatType.of(s.getString("top", ""));
                h.size = Math.max(1, Math.min(50, s.getInt("size", 10)));
                h.valueColor = s.getString("value-color", "&f");
                h.billboard = billboard(s.getString("billboard", ""), defBoard);
                holos.put(id, h);
            }
        }
        ConfigurationSection ns = plugin.settings().npcs.get().getConfigurationSection("npcs");
        if (ns != null) {
            for (String id : ns.getKeys(false)) {
                ConfigurationSection s = ns.getConfigurationSection(id);
                if (s == null) continue;
                Npc n = new Npc(id);
                n.at = ArenaManager.full(s.getString("location", ""));
                n.title = s.getStringList("title");
                n.actions = s.getStringList("actions");
                n.skinName = s.getString("skin.name", "");
                n.skinValue = s.getString("skin.value", "");
                n.skinSignature = s.getString("skin.signature", "");
                npcs.put(id, n);
            }
        }
        backend = pickBackend();
        if (!npcs.isEmpty()) {
            switch (backend) {
                case MANNEQUIN -> plugin.getLogger().info("NPCs: vanilla Mannequin player models");
                case CITIZENS -> plugin.getLogger().warning("NPCs: this server has no Mannequin entity (needs Minecraft 1.21.9+), "
                        + "using Citizens player NPCs instead");
                case NONE -> plugin.getLogger().warning("NPCs are not spawned: they need Minecraft 1.21.9+ (Mannequin) or the "
                        + "Citizens plugin on older versions");
            }
        }
        if (!timers) {
            timers = true;
            Sched.globalTimer(t -> {
                if (!plugin.isEnabled()) {
                    t.cancel();
                    return;
                }
                tick++;
                ensureSpawned();
                lookAtPlayers();
                long every = Math.max(1, plugin.settings().holograms.get().getInt("update-seconds", 5)) * 20L / 4;
                refreshTexts(tick % every == 0);
            }, 4L, 4L);
        }
    }

    private Backend pickBackend() {
        String want = plugin.settings().npcs.get().getString("provider", "auto").toLowerCase(Locale.ROOT);
        boolean canMannequin = mannequin != null && !want.equals("citizens");
        if (canMannequin) return Backend.MANNEQUIN;
        boolean canCitizens = !want.equals("mannequin") && !Sched.folia() && CitizensNpcs.present() && citizens.init();
        return canCitizens ? Backend.CITIZENS : Backend.NONE;
    }

    public Backend backend() {
        return backend;
    }

    private static Display.Billboard billboard(String s, Display.Billboard def) {
        try {
            return s == null || s.isBlank() ? def : Display.Billboard.valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return def;
        }
    }

    // ================================================================== placing (commands)

    public List<String> hologramIds() {
        return new ArrayList<>(holos.keySet());
    }

    public List<String> npcIds() {
        return new ArrayList<>(npcs.keySet());
    }

    /** The hologram faces the way the player looks, upright. */
    public boolean placeHologram(String id, Location at) {
        Holo h = holos.get(id);
        if (h == null) return false;
        Location l = at.clone();
        l.setPitch(0);
        save(plugin.settings().holograms, "holograms." + id + ".location", ArenaManager.full(l));
        despawn(h);
        h.at = l;
        return true;
    }

    public boolean removeHologram(String id) {
        Holo h = holos.get(id);
        if (h == null) return false;
        save(plugin.settings().holograms, "holograms." + id + ".location", "");
        despawn(h);
        h.at = null;
        return true;
    }

    public boolean placeNpc(String id, Location at) {
        Npc n = npcs.get(id);
        if (n == null) return false;
        Location l = at.clone();
        l.setPitch(0);
        save(plugin.settings().npcs, "npcs." + id + ".location", ArenaManager.full(l));
        despawn(n);
        n.at = l;
        return true;
    }

    public boolean removeNpc(String id) {
        Npc n = npcs.get(id);
        if (n == null) return false;
        save(plugin.settings().npcs, "npcs." + id + ".location", "");
        despawn(n);
        n.at = null;
        return true;
    }

    public String describeHologram(String id) {
        Holo h = holos.get(id);
        return h == null || h.at == null ? "-" : ArenaManager.full(h.at);
    }

    public String describeNpc(String id) {
        Npc n = npcs.get(id);
        if (n == null || n.at == null) return "-";
        String body = backend == Backend.MANNEQUIN ? (n.body != null && n.body.isValid() ? "body ok" : "NO body")
                : backend == Backend.CITIZENS ? "citizens" : "no backend";
        String label = n.title.isEmpty() ? "" : (n.label != null && n.label.isValid() ? ", label ok" : ", NO label");
        return ArenaManager.full(n.at) + " (" + body + label + (n.at.isChunkLoaded() ? "" : ", chunk not loaded") + ")";
    }

    private static void save(YamlFile f, String path, String value) {
        f.get().set(path, value == null ? "" : value);
        f.save();
    }

    // ================================================================== spawning

    private void ensureSpawned() {
        double range = plugin.settings().holograms.get().getDouble("view-range", 48.0);
        for (Holo h : holos.values()) ensure(h, range);
        for (Npc n : npcs.values()) {
            if (n.at == null || n.at.getWorld() == null || !n.at.isChunkLoaded()) continue;
            switch (backend) {
                case MANNEQUIN -> {
                    if (n.body == null || !n.body.isValid()) Sched.at(n.at, () -> spawnMannequin(n));
                }
                case CITIZENS -> Sched.at(n.at, () -> tickCitizen(n));
                default -> {
                }
            }
            if (backend != Backend.NONE && !n.title.isEmpty() && (n.label == null || !n.label.isValid())) {
                Sched.at(n.at, () -> spawnLabel(n));
            }
            // a show sent before the client had the entity (joined far away, chunk not loaded yet,
            // spawned while the player was elsewhere) is lost: show it again to whoever misses it
            reshow(n.body);
            reshow(n.label);
            reshow(n.citizenEntity);
        }
        for (Holo h : holos.values()) reshow(h.hitbox);
    }

    private void reshow(Entity e) {
        if (e == null || !e.isValid()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getWorld() != e.getWorld() || !allowed(p) || p.canSee(e)) continue;
            Sched.entity(p, () -> {
                if (e.isValid() && allowed(p) && !p.canSee(e)) p.showEntity(plugin, e);
            });
        }
    }

    private void ensure(Holo h, double range) {
        // views of players that left, changed context or walked away
        for (Map.Entry<UUID, View> e : h.views.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !eligible(p, h, range)) dropView(h, e.getKey());
        }
        if (h.at == null || h.at.getWorld() == null || !h.at.isChunkLoaded()) return;
        if ((h.hitbox == null || !h.hitbox.isValid()) && !h.hitboxSpawning) {
            h.hitboxSpawning = true;
            Sched.at(h.at, () -> spawnHitbox(h));
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!eligible(p, h, range)) continue;
            View v = h.views.computeIfAbsent(p.getUniqueId(), k -> new View());
            if (v.spawning || (v.display != null && v.display.isValid())) continue;
            v.spawning = true;
            String text = build(h, p, v);
            Sched.at(h.at, () -> spawnView(h, p, v, text));
        }
    }

    private boolean eligible(Player p, Holo h, double range) {
        if (h.at == null || h.at.getWorld() == null || !p.isOnline() || !allowed(p)) return false;
        Location l = p.getLocation();
        return l.getWorld() == h.at.getWorld() && l.distanceSquared(h.at) <= range * range;
    }

    private void prepare(Entity e, String id) {
        e.setPersistent(false);
        e.setVisibleByDefault(false);
        e.setSilent(true);
        e.setInvulnerable(true);
        e.getPersistentDataContainer().set(tag, PersistentDataType.STRING, id);
    }

    private void spawnView(Holo h, Player p, View v, String text) {
        try {
            if (h.at == null || !p.isOnline() || h.views.get(p.getUniqueId()) != v) return;
            Location at = h.at.clone();
            at.setPitch(0);
            TextDisplay t = at.getWorld().spawn(at, TextDisplay.class, d -> {
                prepare(d, "holo:" + h.id);
                d.setBillboard(h.billboard);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setLineWidth(400);
                d.setShadowed(true);
                d.setDefaultBackground(false);
                d.setBackgroundColor(Color.fromARGB(70, 0, 0, 0));
                d.setViewRange(1.0f);
                d.text(Text.parse(text));
            });
            v.display = t;
            v.last = text;
            Sched.entity(p, () -> {
                if (p.isOnline() && t.isValid()) p.showEntity(plugin, t);
            });
        } finally {
            v.spawning = false;
        }
    }

    private void spawnHitbox(Holo h) {
        try {
            if (h.at == null || (h.hitbox != null && h.hitbox.isValid())) return;
            double width = plugin.settings().holograms.get().getDouble("click-width", 3.0);
            float height = (float) (h.maxLines() * 0.27 + 0.1);
            h.hitbox = h.at.getWorld().spawn(h.at.clone(), Interaction.class, i -> {
                prepare(i, "holo:" + h.id);
                i.setInteractionWidth((float) width);
                i.setInteractionHeight(height);
                i.setResponsive(true);
            });
            showToAllowed(h.hitbox);
        } finally {
            h.hitboxSpawning = false;
        }
    }

    private void spawnMannequin(Npc n) {
        if (n.at == null || (n.body != null && n.body.isValid())) return;
        if (n.body != null) remove(n.body);
        Location at = n.at.clone();
        Entity e = at.getWorld().spawnEntity(at, mannequin, CreatureSpawnEvent.SpawnReason.CUSTOM, en -> {
            prepare(en, "npc:" + n.id);
            en.setGravity(false);
            if (en instanceof LivingEntity le) {
                le.setCollidable(false);
                le.setRemoveWhenFarAway(false);
                le.setCanPickupItems(false);
            }
            call(en, "setImmovable", new Class<?>[]{boolean.class}, true);
            call(en, "setDescription", new Class<?>[]{Component.class}, (Object) null);
            ResolvableProfile profile = profile(n);
            if (profile != null) call(en, "setProfile", new Class<?>[]{ResolvableProfile.class}, profile);
        });
        if (!(e instanceof LivingEntity body)) {
            e.remove();
            return;
        }
        n.body = body;
        npcByEntity.put(body.getUniqueId(), n);
        showToAllowed(body);
    }

    /** Citizens keeps its NPC across chunk loads with a new entity each time: hide and tag every new one. */
    private void tickCitizen(Npc n) {
        if (n.at == null) return;
        if (n.citizen == null) {
            n.citizen = citizens.create(n.id, n.skinName, n.skinValue, n.skinSignature,
                    plugin.settings().npcs.get().getDouble("look-range", 8.0));
            if (n.citizen == null) return;
        }
        if (!citizens.spawned(n.citizen)) citizens.spawn(n.citizen, n.at.clone());
        Entity e = citizens.entity(n.citizen);
        if (e == null || e == n.citizenEntity) return;
        if (n.citizenEntity != null) npcByEntity.remove(n.citizenEntity.getUniqueId());
        n.citizenEntity = e;
        npcByEntity.put(e.getUniqueId(), n);
        e.getPersistentDataContainer().set(tag, PersistentDataType.STRING, "npc:" + n.id);
        e.setVisibleByDefault(false);
        showToAllowed(e);
    }

    private void spawnLabel(Npc n) {
        if (n.at == null || (n.label != null && n.label.isValid())) return;
        Location la = n.at.clone().add(0, 1.95 + 0.27 * n.title.size(), 0);
        la.setYaw(0);
        la.setPitch(0);
        n.label = la.getWorld().spawn(la, TextDisplay.class, t -> {
            prepare(t, "npc:" + n.id);
            t.setBillboard(Display.Billboard.CENTER);
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setShadowed(true);
            t.setDefaultBackground(false);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.text(lines(null, n.title));
        });
        showToAllowed(n.label);
    }

    private ResolvableProfile profile(Npc n) {
        try {
            var b = ResolvableProfile.resolvableProfile();
            if (n.skinValue != null && !n.skinValue.isBlank()) {
                b.name(n.id.length() > 16 ? n.id.substring(0, 16) : n.id);
                b.addProperty(new ProfileProperty("textures", n.skinValue, n.skinSignature == null || n.skinSignature.isBlank() ? null : n.skinSignature));
            } else if (n.skinName != null && !n.skinName.isBlank()) {
                b.name(n.skinName);
            } else {
                return null;
            }
            return b.build();
        } catch (RuntimeException | NoClassDefFoundError ex) {
            plugin.getLogger().warning("NPC " + n.id + ": bad skin (" + ex.getMessage() + ")");
            return null;
        }
    }

    /** Mannequin methods are called by name: the plugin is compiled against 1.21.4, which has no Mannequin. */
    private void call(Object target, String name, Class<?>[] types, Object... args) {
        try {
            Method m = target.getClass().getMethod(name, types);
            m.invoke(target, args);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            if (name.equals("setProfile")) plugin.getLogger().warning("Could not set the NPC skin: " + ex);
        }
    }

    private Component lines(Player p, List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(plugin.placeholders().apply(p, lines.get(i)));
        }
        return Text.parse(sb.toString());
    }

    // ================================================================== hologram text

    /** The text one player sees: placeholders filled for them, the top in their order, their own row. */
    private String build(Holo h, Player p, View v) {
        ConfigurationSection f = plugin.settings().holograms.get().getConfigurationSection("top-format");
        StringBuilder sb = new StringBuilder();
        for (String line : h.lines) {
            if (line.contains("%top%")) {
                for (String row : topRows(h, p, v, f)) append(sb, row);
                continue;
            }
            String l = line;
            if (l.contains("%order%")) {
                String key = h.flipped.contains(p.getUniqueId()) ? "order.ascending" : "order.descending";
                l = l.replace("%order%", f == null ? "" : f.getString(key, ""));
            }
            append(sb, plugin.placeholders().apply(p, l));
        }
        return sb.toString();
    }

    private static void append(StringBuilder sb, String line) {
        if (!sb.isEmpty()) sb.append('\n');
        sb.append(line);
    }

    private List<String> topRows(Holo h, Player p, View v, ConfigurationSection f) {
        List<String> rows = new ArrayList<>();
        if (h.top == null) return rows;
        String entry = f == null ? "%pos_color%%position%. &f%name% &8- %value_color%%value%" : f.getString("entry", "");
        String you = f == null ? entry : f.getString("you-entry", entry);
        List<String> colors = f == null ? List.of() : f.getStringList("position-colors");
        String other = f == null ? "&7" : f.getString("other-color", "&7");
        var top = plugin.stats().top(h.top, h.size);
        if (top.isEmpty()) {
            rows.add(f == null ? "&7-" : f.getString("empty", "&7-"));
        } else {
            boolean flip = h.flipped.contains(p.getUniqueId());
            for (int k = 0; k < top.size(); k++) {
                int i = flip ? top.size() - 1 - k : k;
                var e = top.get(i);
                boolean me = e.getKey() != null && e.getKey().equalsIgnoreCase(p.getName());
                rows.add(row(me ? you : entry, i + 1, e.getKey(), plugin.placeholders().format(h.top, e.getValue()), colors, other, h.valueColor));
            }
        }
        boolean shown = false;
        for (var e : top) if (e.getKey() != null && e.getKey().equalsIgnoreCase(p.getName())) shown = true;
        if (!shown && f != null) {
            long value = plugin.stats().get(p.getUniqueId(), h.top);
            int rank = value > 0 ? plugin.stats().rank(h.top, p.getUniqueId()) : 0;
            String sep = f.getString("separator", "");
            if (!sep.isEmpty()) rows.add(sep);
            if (value <= 0) {
                rows.add(f.getString("you-unranked", "").replace("%name%", p.getName()));
            } else if (rank <= 0) {
                v.again = true;   // the database answer comes in a moment
                rows.add(row(f.getString("you-below", ""), 0, p.getName(), plugin.placeholders().format(h.top, value), colors, other, h.valueColor));
            } else {
                rows.add(row(f.getString("you-below", ""), rank, p.getName(), plugin.placeholders().format(h.top, value), colors, other, h.valueColor));
            }
        }
        return rows;
    }

    private static String row(String format, int position, String name, String value, List<String> colors, String other, String valueColor) {
        String pc = position >= 1 && position <= colors.size() ? colors.get(position - 1) : other;
        return format.replace("%pos_color%", pc).replace("%position%", position <= 0 ? "?" : String.valueOf(position))
                .replace("%name%", name == null ? "?" : name).replace("%value_color%", valueColor).replace("%value%", value);
    }

    /** Rebuilds texts: all of them on the update interval, otherwise only those waiting for a rank. */
    private void refreshTexts(boolean all) {
        for (Holo h : holos.values()) {
            for (Map.Entry<UUID, View> e : h.views.entrySet()) {
                View v = e.getValue();
                if (!all && !v.again) continue;
                update(h, e.getKey(), v);
            }
        }
    }

    private void update(Holo h, UUID id, View v) {
        TextDisplay d = v.display;
        Player p = Bukkit.getPlayer(id);
        if (d == null || !d.isValid() || p == null) return;
        v.again = false;
        String text = build(h, p, v);
        if (text.equals(v.last)) return;
        v.last = text;
        Sched.entity(d, () -> d.text(Text.parse(text)));
    }

    /** Each Mannequin turns its head to the closest player who can see it; with nobody around it faces its spot again. */
    private void lookAtPlayers() {
        if (backend != Backend.MANNEQUIN) return;   // Citizens turns its own NPCs (LookClose)
        double range = plugin.settings().npcs.get().getDouble("look-range", 8.0);
        if (range <= 0) return;
        for (Npc n : npcs.values()) {
            LivingEntity b = n.body;
            if (b == null || !b.isValid() || n.at == null) continue;
            Sched.entity(b, () -> {
                Location eye = b.getLocation().add(0, 1.62, 0);
                Player best = null;
                double bestD = range * range;
                for (Player p : b.getLocation().getNearbyPlayers(range)) {
                    if (!p.canSee(b)) continue;
                    double d = p.getEyeLocation().distanceSquared(eye);
                    if (d < bestD) {
                        bestD = d;
                        best = p;
                    }
                }
                float yaw, pitch;
                if (best == null) {
                    yaw = n.at.getYaw();
                    pitch = 0;
                } else {
                    Location t = best.getEyeLocation();
                    double dx = t.getX() - eye.getX(), dy = t.getY() - eye.getY(), dz = t.getZ() - eye.getZ();
                    yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                }
                if (Math.abs(b.getLocation().getYaw() - yaw) > 0.5 || Math.abs(b.getLocation().getPitch() - pitch) > 0.5) {
                    b.setRotation(yaw, pitch);
                }
            });
        }
    }

    // ================================================================== visibility

    private boolean allowed(Player p) {
        Session s = plugin.sessions().get(p.getUniqueId());
        if (s == null) return false;
        return s.state() == PlayerState.LOBBY || s.state() == PlayerState.WAITING || s.state() == PlayerState.SETUP;
    }

    private void showToAllowed(Entity e) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (allowed(p)) Sched.entity(p, () -> {
                if (e.isValid()) p.showEntity(plugin, e);
            });
        }
    }

    /** A player's state changed: show or hide every shared hologram box and NPC; their own texts follow. */
    public void refresh(Player p) {
        boolean show = allowed(p);
        if (!show) {
            for (Holo h : holos.values()) dropView(h, p.getUniqueId());
        }
        List<Entity> all = new ArrayList<>();
        for (Holo h : holos.values()) {
            if (h.hitbox != null && h.hitbox.isValid()) all.add(h.hitbox);
        }
        for (Npc n : npcs.values()) {
            if (n.body != null && n.body.isValid()) all.add(n.body);
            if (n.citizenEntity != null && n.citizenEntity.isValid()) all.add(n.citizenEntity);
            if (n.label != null && n.label.isValid()) all.add(n.label);
        }
        if (all.isEmpty()) return;
        Sched.entity(p, () -> {
            for (Entity e : all) {
                if (show) p.showEntity(plugin, e);
                else p.hideEntity(plugin, e);
            }
        });
    }

    private void dropView(Holo h, UUID id) {
        View v = h.views.remove(id);
        if (v != null && v.display != null) remove(v.display);
    }

    // ================================================================== clicks

    /** "npc:id" / "holo:id" of one of our entities, or null. */
    private String idOf(Entity e) {
        Npc n = npcByEntity.get(e.getUniqueId());
        if (n != null) return "npc:" + n.id;
        return e.getPersistentDataContainer().get(tag, PersistentDataType.STRING);
    }

    /** Debounced: on some versions one click fires two events. */
    private boolean debounce(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastClick.get(p.getUniqueId());
        if (last != null && now - last < 400) return false;
        lastClick.put(p.getUniqueId(), now);
        return true;
    }

    private void clicked(Player p, String id) {
        if (!allowed(p) || !debounce(p)) return;
        if (id.startsWith("npc:")) {
            Npc n = npcs.get(id.substring(4));
            if (n != null) Actions.run(plugin, p, n.actions);
        } else if (id.startsWith("holo:")) {
            Holo h = holos.get(id.substring(5));
            if (h == null) return;
            if (h.top != null) {
                if (!h.flipped.remove(p.getUniqueId())) h.flipped.add(p.getUniqueId());
                View v = h.views.get(p.getUniqueId());
                if (v != null) update(h, p.getUniqueId(), v);
                Sched.entity(p, () -> p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.4f));
            }
            if (!h.actions.isEmpty()) Actions.run(plugin, p, h.actions);
        }
    }

    /** Right click. Paper 26+ only fires the "at" event for any entity; older versions fire both. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEntityEvent ev) {
        String id = idOf(ev.getRightClicked());
        if (id == null) return;
        ev.setCancelled(true);
        if (ev.getHand() == EquipmentSlot.HAND) clicked(ev.getPlayer(), id);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractAt(PlayerInteractAtEntityEvent ev) {
        String id = idOf(ev.getRightClicked());
        if (id == null) return;
        ev.setCancelled(true);
        if (ev.getHand() == EquipmentSlot.HAND) clicked(ev.getPlayer(), id);
    }

    /** Left click: fires even on invulnerable entities and interaction boxes. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onAttack(PrePlayerAttackEntityEvent ev) {
        String id = idOf(ev.getAttacked());
        if (id == null) return;
        ev.setCancelled(true);
        clicked(ev.getPlayer(), id);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent ev) {
        if (idOf(ev.getEntity()) != null) ev.setCancelled(true);
    }

    public void forget(UUID id) {
        lastClick.remove(id);
        for (Holo h : holos.values()) {
            dropView(h, id);
            h.flipped.remove(id);
        }
    }

    // ================================================================== cleanup

    private void despawn(Holo h) {
        for (UUID id : new ArrayList<>(h.views.keySet())) dropView(h, id);
        if (h.hitbox != null) remove(h.hitbox);
        h.hitbox = null;
    }

    private void despawn(Npc n) {
        if (n.body != null) {
            npcByEntity.remove(n.body.getUniqueId());
            remove(n.body);
        }
        if (n.citizen != null) {
            if (n.citizenEntity != null) npcByEntity.remove(n.citizenEntity.getUniqueId());
            Object c = n.citizen;
            Sched.global(() -> citizens.destroy(c));
        }
        if (n.label != null) remove(n.label);
        n.body = null;
        n.citizen = null;
        n.citizenEntity = null;
        n.label = null;
    }

    private static void remove(Entity e) {
        if (!e.isValid()) return;
        Sched.entity(e, e::remove);
    }

    public void removeAll() {
        for (Holo h : holos.values()) despawn(h);
        for (Npc n : npcs.values()) despawn(n);
    }

    /** Disable: synchronous removal. */
    public void shutdown() {
        for (Holo h : holos.values()) {
            for (View v : h.views.values()) if (v.display != null) v.display.remove();
            h.views.clear();
            if (h.hitbox != null) h.hitbox.remove();
        }
        for (Npc n : npcs.values()) {
            if (n.body != null) n.body.remove();
            if (n.citizen != null) citizens.destroy(n.citizen);
            if (n.label != null) n.label.remove();
        }
    }
}
