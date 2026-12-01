package io.github.obedsource.dontsplash.cosmetics;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.Sched;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Walking trails, projectile trails and glow colours. Each needs its permission, and only players
 * who can see the wearer (same lobby or same match) see them.
 */
public final class CosmeticService implements Listener {
    public enum Category {
        TRAILS(0), PROJECTILES(1), GLOWS(2);

        public final int slot;

        Category(int slot) {
            this.slot = slot;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** How trail particles move. */
    public enum Style { TRAIL, HELIX, HALO, ORBIT, CLOUD, RING, SPIRAL }

    public record Cosmetic(Category category, String id, String name, Material icon, Particle particle,
                           Particle.DustOptions dust, int amount, double spread, String permission, NamedTextColor glow,
                           double price, Style style) {
        /** Stored in the database when bought. */
        public String key() {
            return category.id() + ":" + id;
        }
    }

    public enum BuyResult { BOUGHT, OWNED, NOT_FOR_SALE, NO_MONEY, NO_ECONOMY, TOO_FAST, CANCELLED }

    /** Outcome of a purchase and the price actually charged (API listeners may change it). */
    public record Purchase(BuyResult result, double price) {
    }

    /** Ticks before a projectile trail shows, and blocks around the thrower's eyes kept clear. */
    private static final long TRAIL_DELAY = 4L;
    private static final double TRAIL_CLEAR = 3.0;

    private final DontSplash plugin;
    private final Map<Category, Map<String, Cosmetic>> all = new ConcurrentHashMap<>();
    private final Map<UUID, Double> walked = new ConcurrentHashMap<>();
    private final Map<UUID, NamedTextColor> glowing = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastBuy = new ConcurrentHashMap<>();
    private boolean enabled, inGame, styleTimer;
    private long styleTick;

    public CosmeticService(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void load() {
        all.clear();
        YamlConfiguration y = plugin.settings().cosmetics.get();
        enabled = plugin.settings().cosmeticsFeature && y.getBoolean("enabled", true);
        inGame = y.getBoolean("in-game", true);
        for (Category c : Category.values()) {
            Map<String, Cosmetic> map = new LinkedHashMap<>();
            ConfigurationSection s = y.getConfigurationSection(c.id());
            if (s != null) {
                for (String id : s.getKeys(false)) {
                    ConfigurationSection e = s.getConfigurationSection(id);
                    if (e == null) continue;
                    Particle particle = null;
                    Particle.DustOptions dust = null;
                    if (c != Category.GLOWS) {
                        particle = particle(e.getString("particle", "HEART"));
                        if (particle == null) {
                            plugin.getLogger().warning("cosmetics.yml: unknown particle " + e.getString("particle") + " (" + id + ")");
                            continue;
                        }
                        if (particle.getDataType() == Particle.DustOptions.class) {
                            dust = new Particle.DustOptions(Items.color(e.getString("color", "#ffffff")), 1.2f);
                        } else if (particle.getDataType() != Void.class) {
                            plugin.getLogger().warning("cosmetics.yml: particle " + particle + " needs extra data and is not supported (" + id + ")");
                            continue;
                        }
                    }
                    NamedTextColor glow = c == Category.GLOWS ? NamedTextColor.NAMES.value(e.getString("color", "white").toLowerCase(Locale.ROOT)) : null;
                    if (c == Category.GLOWS && glow == null) glow = NamedTextColor.WHITE;
                    Style style = Style.TRAIL;
                    try {
                        style = Style.valueOf(e.getString("style", "trail").toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException ex) {
                        plugin.getLogger().warning("cosmetics.yml: unknown style " + e.getString("style") + " (" + id + "), using trail");
                    }
                    map.put(id, new Cosmetic(c, id, e.getString("name", id), Items.material(e.getString("icon", "STONE")), particle, dust,
                            Math.max(1, e.getInt("amount", 1)), e.getDouble("spread", 0.2),
                            e.getString("permission", "dontsplash.cosmetic." + c.id() + "." + id), glow,
                            Math.max(0, e.getDouble("price", 0)), style));
                }
            }
            all.put(c, map);
        }
        if (!styleTimer) {
            styleTimer = true;
            Sched.globalTimer(t -> {
                if (!plugin.isEnabled()) {
                    t.cancel();
                    return;
                }
                styles();
            }, 2L, 2L);
        }
    }

    /** By constant name; works whether Particle is an enum or a registry-backed type. */
    private static Particle particle(String name) {
        try {
            Object o = Particle.class.getField(name.trim().toUpperCase(Locale.ROOT)).get(null);
            return o instanceof Particle pt ? pt : null;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public List<Cosmetic> list(Category c) {
        return new ArrayList<>(all.getOrDefault(c, Collections.emptyMap()).values());
    }

    public Cosmetic selected(Player p, Category c) {
        String id = plugin.stats().cosmetics(p.getUniqueId())[c.slot];
        if (id == null) return null;
        Cosmetic cos = all.getOrDefault(c, Collections.emptyMap()).get(id);
        return cos != null && owns(p, cos) ? cos : null;
    }

    /** Bought it, or has its permission (ranks); free cosmetics without permission belong to everybody. */
    public boolean owns(Player p, Cosmetic c) {
        boolean hasPerm = c.permission() != null && !c.permission().isBlank();
        if (hasPerm && p.hasPermission(c.permission())) return true;
        if (plugin.stats().owns(p.getUniqueId(), c.key())) return true;
        return !hasPerm && c.price() <= 0;
    }

    /** Kept for older callers: same as {@link #owns}. */
    public boolean allowed(Player p, Cosmetic c) {
        return owns(p, c);
    }

    /** Only what the player owns (the lobby cosmetics menu). */
    public List<Cosmetic> owned(Player p, Category c) {
        List<Cosmetic> out = new ArrayList<>();
        for (Cosmetic cos : list(c)) if (owns(p, cos)) out.add(cos);
        return out;
    }

    /** Buys a cosmetic: money first, ownership only when the money was taken. */
    public synchronized Purchase buy(Player p, Cosmetic c) {
        long now = System.currentTimeMillis();
        Long last = lastBuy.put(p.getUniqueId(), now);
        if (last != null && now - last < 300) return new Purchase(BuyResult.TOO_FAST, c.price());
        if (owns(p, c)) return new Purchase(BuyResult.OWNED, c.price());
        if (c.price() <= 0) return new Purchase(BuyResult.NOT_FOR_SALE, c.price());
        var ev = new io.github.obedsource.dontsplash.api.event.CosmeticPurchaseEvent(p, c.category().id(), c.id(), c.price());
        if (!ev.call()) return new Purchase(BuyResult.CANCELLED, ev.price());
        double price = ev.price();
        if (price > 0 && !plugin.wallet().available()) return new Purchase(BuyResult.NO_ECONOMY, price);
        if (price > 0 && (!plugin.wallet().has(p, price) || !plugin.wallet().withdraw(p, price))) return new Purchase(BuyResult.NO_MONEY, price);
        plugin.stats().addOwned(p.getUniqueId(), c.key());
        return new Purchase(BuyResult.BOUGHT, price);
    }

    public Cosmetic get(Category c, String id) {
        return all.getOrDefault(c, Collections.emptyMap()).get(id);
    }

    /** Picks (or with null clears) a cosmetic. Returns false without permission. */
    public boolean select(Player p, Category c, String id) {
        if (id != null) {
            Cosmetic cos = all.getOrDefault(c, Collections.emptyMap()).get(id);
            if (cos == null || !owns(p, cos)) return false;
        }
        if (!new io.github.obedsource.dontsplash.api.event.CosmeticSelectEvent(p, c.id(), id).call()) return false;
        plugin.stats().setCosmetic(p.getUniqueId(), c.slot, id);
        apply(p);
        return true;
    }

    private boolean showsNow(Session s) {
        if (!enabled || s == null) return false;
        return switch (s.state()) {
            case LOBBY, WAITING -> true;
            case PLAYING -> inGame;
            default -> false;
        };
    }

    /** Applies the glow for the player's current state (state changes call this). */
    public void apply(Player p) {
        Session s = plugin.sessions().get(p.getUniqueId());
        Cosmetic g = showsNow(s) ? selected(p, Category.GLOWS) : null;
        NamedTextColor color = g == null ? null : g.glow();
        if (color == null) glowing.remove(p.getUniqueId());
        else glowing.put(p.getUniqueId(), color);
        Sched.entity(p, () -> p.setGlowing(color != null));
        plugin.sidebar().glowTeam(p.getName(), color);
    }

    /** A new board was created: it needs every current glow colour. */
    public void refreshGlowTeams() {
        for (Map.Entry<UUID, NamedTextColor> e : glowing.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) plugin.sidebar().glowTeam(p.getName(), e.getValue());
        }
    }

    // ---------------------------------------------------------------- moving styles

    /** Every 2 ticks: helix, halo, orbit, cloud, ring and spiral trails, drawn for whoever can see the wearer. */
    private void styles() {
        if (!enabled) return;
        long t = styleTick++;
        for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) {
            Session s = plugin.sessions().get(p.getUniqueId());
            if (!showsNow(s)) continue;
            Cosmetic c = selected(p, Category.TRAILS);
            if (c == null || c.style() == Style.TRAIL) continue;
            Sched.entity(p, () -> draw(p, c, t));
        }
    }

    private void draw(Player p, Cosmetic c, long t) {
        Location base = p.getLocation();
        List<Location> pts = new ArrayList<>(8);
        double a = t * 0.35;
        switch (c.style()) {
            case HELIX -> {
                double y = (t % 20) / 10.0;
                for (int i = 0; i < 2; i++) {
                    double ang = a + Math.PI * i;
                    pts.add(base.clone().add(Math.cos(ang) * 0.8, y, Math.sin(ang) * 0.8));
                }
            }
            case SPIRAL -> {
                double y = (t % 24) / 12.0;
                pts.add(base.clone().add(Math.cos(a) * 0.7, y, Math.sin(a) * 0.7));
            }
            case HALO -> {
                for (int i = 0; i < 3; i++) {
                    double ang = a * 0.6 + i * Math.PI * 2 / 3;
                    pts.add(base.clone().add(Math.cos(ang) * 0.4, 2.15, Math.sin(ang) * 0.4));
                }
            }
            case ORBIT -> {
                for (int i = 0; i < 3; i++) {
                    double ang = a * 0.8 + i * Math.PI * 2 / 3;
                    pts.add(base.clone().add(Math.cos(ang) * 1.0, 1.0, Math.sin(ang) * 1.0));
                }
            }
            case CLOUD -> {
                if (t % 2 == 0) pts.add(base.clone().add(0, 2.6, 0));
            }
            case RING -> {
                if (t % 3 != 0) break;
                double r = 0.3 + ((t / 3) % 8) / 8.0;
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4;
                    pts.add(base.clone().add(Math.cos(ang) * r, 0.1, Math.sin(ang) * r));
                }
            }
            default -> {
            }
        }
        if (pts.isEmpty()) return;
        double spread = c.style() == Style.CLOUD ? Math.max(0.3, c.spread()) : c.spread();
        for (Player o : p.getWorld().getPlayers()) {
            if (o.getLocation().distanceSquared(base) > 48 * 48 || !plugin.visibility().canSee(o, p)) continue;
            for (Location at : pts) o.spawnParticle(c.particle(), at, c.amount(), spread, spread * 0.3, spread, 0, c.dust());
        }
    }

    public void forget(Player p) {
        lastBuy.remove(p.getUniqueId());
        walked.remove(p.getUniqueId());
        glowing.remove(p.getUniqueId());
    }

    // ---------------------------------------------------------------- trails

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent ev) {
        if (!enabled) return;
        Location from = ev.getFrom(), to = ev.getTo();
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        double d = dx * dx + dz * dz;
        if (d < 1e-4) return;
        Player p = ev.getPlayer();
        double acc = walked.merge(p.getUniqueId(), Math.sqrt(d), Double::sum);
        if (acc < 0.6) return;
        walked.put(p.getUniqueId(), 0.0);
        Session s = plugin.sessions().get(p.getUniqueId());
        if (!showsNow(s)) return;
        Cosmetic c = selected(p, Category.TRAILS);
        if (c == null || c.style() != Style.TRAIL) return;
        Location at = to.clone().add(0, 0.15, 0);
        for (Player o : p.getWorld().getPlayers()) {
            if (o.getLocation().distanceSquared(at) > 48 * 48 || !plugin.visibility().canSee(o, p)) continue;
            o.spawnParticle(c.particle(), at, c.amount(), c.spread(), 0.05, c.spread(), 0, c.dust());
        }
    }

    /** Particles behind a thrown snowball, for the match only. */
    public void projectileTrail(Player p, Entity ball, Match m) {
        if (!enabled || !inGame) return;
        Cosmetic c = selected(p, Category.PROJECTILES);
        if (c == null) return;
        // starts a few ticks late and never right in front of the thrower's eyes
        Sched.entityTimer(ball, t -> {
            if (!ball.isValid() || ball.getTicksLived() > 200) {
                t.cancel();
                return;
            }
            Location at = ball.getLocation();
            for (Player o : m.online()) {
                if (o.getWorld() != at.getWorld() || o.getLocation().distanceSquared(at) > 64 * 64) continue;
                if (o == p && o.getEyeLocation().distanceSquared(at) < TRAIL_CLEAR * TRAIL_CLEAR) continue;
                o.spawnParticle(c.particle(), at, c.amount(), 0.05, 0.05, 0.05, 0, c.dust());
            }
        }, TRAIL_DELAY, 1L);
    }

    /** Unused helper kept for API symmetry: whether a player is in a state where cosmetics show. */
    public boolean visible(Player p) {
        Session s = plugin.sessions().get(p.getUniqueId());
        return s != null && s.state() != PlayerState.SPECTATING && showsNow(s);
    }
}
