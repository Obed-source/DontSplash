package io.github.obedsource.dontsplash.shop;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.event.ShopHandOutEvent;
import io.github.obedsource.dontsplash.api.event.ShopPurchaseEvent;
import io.github.obedsource.dontsplash.items.Actions;
import io.github.obedsource.dontsplash.items.HotbarItems;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Items;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-match extras. A purchase is: one lock per player, state and limit checked, the API event,
 * money taken (only if that succeeded the purchase counts), all inside that lock; a click arriving
 * while the previous one is still being handled is refused. What was bought waits for the next
 * match start, is handed out then (items, effects, actions) and disappears with the match.
 */
public final class ShopService {
    public enum Result { BOUGHT, NO_MONEY, LIMIT, WRONG_STATE, NO_ECONOMY, UNKNOWN, TOO_FAST, NO_PERMISSION, CANCELLED }

    /** Outcome and the price actually charged (API listeners may change it). */
    public record Purchase(Result result, double price) {
    }

    /**
     * An entry of shop.yml.
     *
     * @param addsTo key of items.yml "game" whose item gets extra units, or "none"
     * @param item   extra item for addsTo none (may be null: then only effects / actions)
     * @param icon   menu icon (falls back to item, then a chest)
     */
    public record Offer(String id, String name, List<String> description, double price, int max, int slot, String addsTo,
                        int amount, ConfigurationSection item, ConfigurationSection icon, String permission,
                        List<PotionEffect> effects, List<String> actions, List<String> buyActions) {
    }

    private final DontSplash plugin;
    private final Map<String, Offer> offers = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Integer>> pending = new ConcurrentHashMap<>();
    private final Map<UUID, Object> locks = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastBuy = new ConcurrentHashMap<>();
    private int rows = 3;

    public ShopService(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void load() {
        offers.clear();
        YamlConfiguration y = plugin.settings().shop.get();
        rows = Math.max(2, Math.min(6, y.getInt("rows", 3)));
        ConfigurationSection s = y.getConfigurationSection("items");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection o = s.getConfigurationSection(id);
            if (o == null) continue;
            String adds = o.getString("adds-to", "none").toLowerCase(Locale.ROOT);
            List<PotionEffect> effects = new ArrayList<>();
            for (String raw : o.getStringList("effects")) {
                PotionEffect pe = effect(raw);
                if (pe == null) plugin.getLogger().warning("shop.yml " + id + ": bad effect '" + raw + "' (TYPE:level:seconds)");
                else effects.add(pe);
            }
            offers.put(id, new Offer(id, o.getString("name", ""), o.getStringList("description"),
                    Math.max(0, o.getDouble("price", 0)), Math.max(1, o.getInt("max-per-match", 1)),
                    o.getInt("slot", offers.size()), adds, Math.max(1, o.getInt("amount", 1)),
                    o.getConfigurationSection("item"), o.getConfigurationSection("icon"), o.getString("permission", ""),
                    List.copyOf(effects), o.getStringList("actions"), o.getStringList("buy-actions")));
        }
    }

    /** "SPEED:2:30" = Speed II for 30 s; seconds -1 = the whole match. */
    private static PotionEffect effect(String raw) {
        String[] p = raw.trim().split(":");
        if (p.length == 0 || p[0].isBlank()) return null;
        PotionEffectType t = Registry.EFFECT.get(NamespacedKey.minecraft(p[0].trim().toLowerCase(Locale.ROOT)));
        if (t == null) return null;
        try {
            int level = p.length > 1 ? Math.max(1, Integer.parseInt(p[1].trim())) : 1;
            int seconds = p.length > 2 ? Integer.parseInt(p[2].trim()) : -1;
            return new PotionEffect(t, seconds < 0 ? PotionEffect.INFINITE_DURATION : seconds * 20, level - 1, false, false, true);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public int rows() {
        return rows;
    }

    public List<Offer> offers() {
        return new ArrayList<>(offers.values());
    }

    public Offer offer(String id) {
        return offers.get(id);
    }

    /** Display name: the entry's own name, else lang shop.names.&lt;id&gt;, else the id. */
    public String displayName(Offer o) {
        if (o.name() != null && !o.name().isBlank()) return o.name();
        String key = "shop.names." + o.id();
        return plugin.settings().lang.has(key) ? plugin.settings().lang.format(key) : o.id();
    }

    public boolean canSee(Player p, Offer o) {
        return o.permission() == null || o.permission().isBlank() || p.hasPermission(o.permission());
    }

    public int bought(UUID id, String offer) {
        Map<String, Integer> m = pending.get(id);
        return m == null ? 0 : m.getOrDefault(offer, 0);
    }

    public Map<String, Integer> pending(UUID id) {
        Map<String, Integer> m = pending.get(id);
        return m == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(m));
    }

    public Purchase buy(Player p, String offerId) {
        Offer o = offers.get(offerId);
        if (o == null) return new Purchase(Result.UNKNOWN, 0);
        UUID id = p.getUniqueId();
        synchronized (locks.computeIfAbsent(id, k -> new Object())) {
            long now = System.currentTimeMillis();
            Long last = lastBuy.get(id);
            if (last != null && now - last < 250) return new Purchase(Result.TOO_FAST, o.price());
            lastBuy.put(id, now);
            Session s = plugin.sessions().get(id);
            if (s == null || (s.state() != PlayerState.LOBBY && s.state() != PlayerState.WAITING)) {
                return new Purchase(Result.WRONG_STATE, o.price());
            }
            if (!canSee(p, o)) return new Purchase(Result.NO_PERMISSION, o.price());
            Map<String, Integer> m = pending.computeIfAbsent(id, k -> new ConcurrentHashMap<>());
            int have = m.getOrDefault(o.id(), 0);
            if (have >= o.max()) return new Purchase(Result.LIMIT, o.price());
            ShopPurchaseEvent ev = new ShopPurchaseEvent(p, o.id(), o.price(), have);
            if (!ev.call()) return new Purchase(Result.CANCELLED, ev.price());
            double price = ev.price();
            if (price > 0) {
                if (!plugin.wallet().available()) return new Purchase(Result.NO_ECONOMY, price);
                if (!plugin.wallet().has(p, price) || !plugin.wallet().withdraw(p, price)) return new Purchase(Result.NO_MONEY, price);
            }
            m.put(o.id(), have + 1);
            if (!o.buyActions().isEmpty()) Actions.run(plugin, p, o.buyActions());
            return new Purchase(Result.BOUGHT, price);
        }
    }

    /** Match start (player's thread): hands out what was bought and forgets it. */
    public void handOut(Player p) {
        Map<String, Integer> m = pending.remove(p.getUniqueId());
        if (m == null || m.isEmpty()) return;
        ConfigurationSection game = plugin.settings().items.get().getConfigurationSection("game");
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            Offer o = offers.get(e.getKey());
            if (o == null || e.getValue() <= 0) continue;
            int times = e.getValue();
            List<ItemStack> items = new ArrayList<>();
            ItemStack it = null;
            if (!o.addsTo().equals("none") && game != null && game.isConfigurationSection(o.addsTo())) {
                // same item and tag as the normal one, so it stacks with it
                it = Items.tag(Items.build(game.getConfigurationSection(o.addsTo()), x -> plugin.placeholders().apply(p, x)),
                        HotbarItems.GAME + ":" + o.addsTo());
            } else if (o.item() != null) {
                it = Items.tag(Items.build(o.item(), x -> plugin.placeholders().apply(p, x)), HotbarItems.GAME + ":shop_" + o.id());
            }
            if (it != null) {
                int units = o.amount() * times;
                int max = Math.max(1, it.getMaxStackSize());
                while (units > 0) {
                    ItemStack part = it.clone();
                    part.setAmount(Math.min(max, units));
                    units -= part.getAmount();
                    items.add(part);
                }
            }
            ShopHandOutEvent ev = new ShopHandOutEvent(p, o.id(), times, items);
            if (!ev.call()) continue;
            for (ItemStack part : ev.items()) {
                if (part == null || part.getType().isAir()) continue;
                // items added through the API get the match tag too, so they go away with the match
                ItemStack give = Items.tagged(part) ? part : Items.tag(part.clone(), HotbarItems.GAME + ":shop_" + o.id());
                p.getInventory().addItem(give);
            }
            for (PotionEffect pe : o.effects()) p.addPotionEffect(pe);
            for (int i = 0; i < times && !o.actions().isEmpty(); i++) Actions.run(plugin, p, o.actions());
        }
    }

    public void forget(UUID id) {
        locks.remove(id);
        lastBuy.remove(id);
    }
}
