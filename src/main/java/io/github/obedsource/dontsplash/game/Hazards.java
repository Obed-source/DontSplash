package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.util.Items;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;

/**
 * Hazards (game.yml "hazards"):
 * <ul>
 *   <li>fog: always there, on every level from its own from-level on;</li>
 *   <li>random hazards: from a given level on, each level of a match gets at least one of them
 *   (darkness, blindness, heavy...), possibly several at once ("chance" is the odds of each extra
 *   one stacking, capped by "max-combined"). Rolled when the match starts, so everybody in a match
 *   meets the same ones, and nobody picks them;</li>
 *   <li>toxic clouds: damage spots that pop up around the level zones (see {@link ToxicClouds}).</li>
 * </ul>
 */
public final class Hazards {
    /** Jump strength modifier of the "no-jump" hazards (heavy: you cannot jump). */
    static final NamespacedKey HEAVY = new NamespacedKey("dontsplash", "heavy");

    /** One hazard: potion effects, no jumping and/or particles around the player, seen only by them. */
    public record Hazard(String id, int weight, List<PotionEffectType> effects, List<Integer> amplifiers, boolean noJump,
                         Particle particle, Particle.DustOptions dust, int amount, double radius,
                         long darkMillis, long lightMillis) {

        /** Effects that come and go: on for darkMillis, then off for lightMillis, again and again. */
        boolean cycles() {
            return darkMillis > 0 && lightMillis > 0;
        }

        /**
         * Every few ticks while the player runs a level that has it.
         *
         * @param elapsed milliseconds since the match started (keeps cycles in step for the whole match)
         */
        void apply(Player p, boolean refreshEffects, long elapsed) {
            if (cycles()) {
                boolean on = elapsed % (darkMillis + lightMillis) < darkMillis;
                if (on) {
                    if (noJump) heavy(p, true);
                    for (int i = 0; i < effects.size(); i++) {
                        PotionEffectType t = effects.get(i);
                        PotionEffect cur = p.getPotionEffect(t);
                        if (cur == null || cur.getDuration() < 40) {
                            p.addPotionEffect(new PotionEffect(t, 100, amplifiers.get(i), false, false, false));
                        }
                    }
                } else {
                    clear(p);
                }
            } else if (refreshEffects) {
                if (noJump) heavy(p, true);
                for (int i = 0; i < effects.size(); i++) {
                    p.addPotionEffect(new PotionEffect(effects.get(i), 100, amplifiers.get(i), false, false, false));
                }
            }
            if (particle != null && amount > 0) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                Location c = p.getLocation();
                Location at = c.clone();
                for (int i = 0; i < amount; i++) {
                    at.setX(c.getX() + r.nextDouble(-radius, radius));
                    at.setY(c.getY() + r.nextDouble(-0.5, 3.0));
                    at.setZ(c.getZ() + r.nextDouble(-radius, radius));
                    p.spawnParticle(particle, at, 1, 0, 0, 0, 0, dust);
                }
            }
        }

        /** Takes the effects off (the off half of a cycle, level change, leaving). */
        void clear(Player p) {
            for (PotionEffectType t : effects) p.removePotionEffect(t);
            if (noJump) heavy(p, false);
        }
    }

    /** Can't jump while on (jump strength x0). Cheap to call again and again. On the player's thread. */
    public static void heavy(Player p, boolean on) {
        AttributeInstance a = p.getAttribute(Attribute.JUMP_STRENGTH);
        if (a == null) return;
        boolean has = false;
        for (AttributeModifier m : a.getModifiers()) {
            if (HEAVY.equals(m.getKey())) {
                has = true;
                break;
            }
        }
        if (on && !has) {
            a.addTransientModifier(new AttributeModifier(HEAVY, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1,
                    EquipmentSlotGroup.ANY));
        } else if (!on && has) {
            a.removeModifier(HEAVY);
        }
    }

    private final boolean enabled;
    private final int fromLevel, maxCombined;
    private final double chance;
    private final List<Hazard> list = new ArrayList<>();
    /** The fog is always there (from its own from-level on); the random hazards come on top. */
    public final FogBanks.Spec fog;
    public final int fogFromLevel;
    /** Damage clouds that pop up around the level zones (null = off). */
    public final ToxicClouds.Spec toxic;

    public Hazards(ConfigurationSection s, Logger log) {
        enabled = s != null && s.getBoolean("enabled", true);
        fromLevel = s == null ? 2 : Math.max(1, s.getInt("from-level", 2));
        chance = s == null ? 0 : Math.max(0, Math.min(1, s.getDouble("chance", 0.75)));
        maxCombined = s == null ? 1 : Math.max(1, s.getInt("max-combined", 2));

        ConfigurationSection f = s == null ? null : s.getConfigurationSection("fog");
        if (enabled && f != null && f.getBoolean("enabled", true)) {
            fog = new FogBanks.Spec(Math.max(1, Math.min(80, f.getInt("puffs-per-second", 24))),
                    Math.max(3, f.getDouble("radius", 12)), Items.color(f.getString("color", "#a9b2a4")),
                    Math.max(0, f.getDouble("drift", 0.01)));
            fogFromLevel = Math.max(1, f.getInt("from-level", 1));
        } else {
            fog = null;
            fogFromLevel = Integer.MAX_VALUE;
        }

        ConfigurationSection t = s == null ? null : s.getConfigurationSection("toxic-clouds");
        if (enabled && t != null && t.getBoolean("enabled", true)) {
            toxic = new ToxicClouds.Spec(Math.max(1, t.getInt("from-level", 1)), Math.max(0, Math.min(30, t.getInt("per-level", 8))),
                    Math.max(0, Math.min(10, t.getInt("more-per-level", 4))),
                    Math.max(1, t.getDouble("radius", 2.5)),
                    Math.max(0, Math.min(2, t.getDouble("radius-per-level", 0.4))),
                    Math.round(Math.max(1, t.getDouble("active-seconds", 5)) * 1000),
                    Math.round(Math.max(0, t.getDouble("idle-seconds", 5)) * 1000),
                    Math.round(Math.max(0, t.getDouble("warn-seconds", 1)) * 1000),
                    Items.color(t.getString("color", "#7d1f2c")),
                    Math.max(0, t.getDouble("keep-away-from-checkpoints", 4)));
        } else {
            toxic = null;
        }

        ConfigurationSection l = s == null ? null : s.getConfigurationSection("list");
        if (l == null) return;
        for (String id : l.getKeys(false)) {
            ConfigurationSection h = l.getConfigurationSection(id);
            if (h == null) continue;
            int weight = Math.max(0, h.getInt("weight", 1));
            if (weight == 0) continue;
            List<PotionEffectType> types = new ArrayList<>();
            List<Integer> amps = new ArrayList<>();
            for (String e : h.getStringList("effects")) {
                String[] parts = e.split(":");
                PotionEffectType pt = effect(parts[0]);
                if (pt != null && pt.equals(PotionEffectType.NAUSEA)) continue;   // never again: it made people sick, not scared
                if (pt == null) {
                    log.warning("game.yml hazards." + id + ": unknown effect " + parts[0]);
                    continue;
                }
                types.add(pt);
                amps.add(parts.length > 1 ? parse(parts[1]) : 0);
            }
            Particle particle = null;
            Particle.DustOptions dust = null;
            if (h.contains("particle")) {
                particle = particle(h.getString("particle", ""));
                if (particle == null) log.warning("game.yml hazards." + id + ": unknown particle " + h.getString("particle"));
                else if (particle.getDataType() == Particle.DustOptions.class) {
                    Color c = Items.color(h.getString("color", "#c9d3d6"));
                    dust = new Particle.DustOptions(c, (float) Math.max(0.5, Math.min(4.0, h.getDouble("size", 3.0))));
                } else if (particle.getDataType() != Void.class) {
                    log.warning("game.yml hazards." + id + ": particle " + particle + " needs data, use DUST or a simple one");
                    particle = null;
                }
            }
            boolean noJump = h.getBoolean("no-jump", false);
            if (types.isEmpty() && particle == null && !noJump) {
                log.warning("game.yml hazards." + id + ": nothing to apply (no effects, no-jump or particle), skipped");
                continue;
            }
            // effects come and go by default (5 s on, 5 s off); dark-seconds: 0 keeps them on
            boolean timed = !types.isEmpty() || noJump;
            double dark = h.getDouble("dark-seconds", timed ? 5 : 0);
            double light = h.getDouble("light-seconds", timed ? 5 : 0);
            list.add(new Hazard(id, weight, types, amps, noJump, particle, dust, Math.max(0, h.getInt("amount", 25)),
                    Math.max(1, h.getDouble("radius", 7)),
                    Math.round(Math.max(0, dark) * 1000), Math.round(Math.max(0, light) * 1000)));
        }
    }

    /** Hazards per level for a new match: every level from {@code from-level} on gets at least one. */
    public Map<Integer, List<Hazard>> roll(int levels) {
        Map<Integer, List<Hazard>> out = new HashMap<>();
        if (!enabled || list.isEmpty()) return out;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int lv = fromLevel; lv <= levels; lv++) {
            // Always at least one hazard; `chance` is the odds of stacking each additional one,
            // up to max-combined. So 100% of these levels get an effect, and chance only decides
            // how many pile up together.
            int cap = Math.min(maxCombined, list.size());
            int count = 1;
            while (count < cap && r.nextDouble() < chance) count++;
            List<Hazard> pool = new ArrayList<>(list);
            List<Hazard> picked = new ArrayList<>();
            for (int i = 0; i < count && !pool.isEmpty(); i++) {
                int total = 0;
                for (Hazard h : pool) total += h.weight();
                int x = r.nextInt(total);
                for (Hazard h : pool) {
                    x -= h.weight();
                    if (x < 0) {
                        picked.add(h);
                        pool.remove(h);
                        break;
                    }
                }
            }
            out.put(lv, Collections.unmodifiableList(picked));
        }
        return out;
    }

    private static int parse(String s) {
        try {
            return Math.max(0, Integer.parseInt(s.trim()));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    @SuppressWarnings("deprecation")
    static PotionEffectType effect(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT);
        try {
            PotionEffectType t = Registry.EFFECT.get(NamespacedKey.minecraft(n));
            if (t != null) return t;
        } catch (RuntimeException | NoSuchFieldError ignored) {
            // older registry layout
        }
        return PotionEffectType.getByName(n.toUpperCase(Locale.ROOT));
    }

    static Particle particle(String name) {
        try {
            Object o = Particle.class.getField(name.trim().toUpperCase(Locale.ROOT)).get(null);
            return o instanceof Particle pt ? pt : null;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }
}
