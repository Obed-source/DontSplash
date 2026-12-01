package io.github.obedsource.dontsplash.util;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/** Builds items from configuration sections and tags plugin items so they can always be recognised. */
public final class Items {
    private static NamespacedKey tagKey;

    private Items() {
    }

    public static void init(org.bukkit.plugin.Plugin plugin) {
        tagKey = new NamespacedKey(plugin, "item");
    }

    /**
     * Item options (all optional except material):
     * <pre>
     * material: COMPASS
     * amount: 1
     * name: "&aCreate a match"
     * lore: ["&7line"]
     * glow: true
     * custom-model-data: 0
     * item-model: "namespace:key"       # 1.21.4+ item model
     * color: "#ff0000"                 # leather armour / potions
     * hide-flags: true
     * unbreakable: true
     * </pre>
     * Text goes through {@code fill} first (placeholders), then colours.
     */
    public static ItemStack build(ConfigurationSection s, UnaryOperator<String> fill) {
        if (s == null) return new ItemStack(Material.STONE);
        UnaryOperator<String> f = fill == null ? UnaryOperator.identity() : fill;
        Material mat = material(s.getString("material", "STONE"));
        ItemStack it = new ItemStack(mat, Math.max(1, Math.min(99, s.getInt("amount", 1))));
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        if (s.contains("name")) meta.displayName(Text.item(f.apply(s.getString("name", ""))));
        List<String> lore = new ArrayList<>();
        for (String l : s.getStringList("lore")) {
            String filled = f.apply(l);
            for (String part : filled.split("\n", -1)) lore.add(part);
        }
        if (!lore.isEmpty()) meta.lore(Text.lore(lore));
        if (s.getBoolean("glow", false)) {
            meta.setEnchantmentGlintOverride(true);
        }
        int cmd = s.getInt("custom-model-data", 0);
        if (cmd != 0) meta.setCustomModelData(cmd);
        String model = s.getString("item-model", "");
        if (model != null && !model.isBlank()) {
            NamespacedKey k = NamespacedKey.fromString(model.toLowerCase(Locale.ROOT));
            if (k != null) meta.setItemModel(k);
        }
        if (s.getBoolean("unbreakable", false)) meta.setUnbreakable(true);
        if (s.getBoolean("hide-flags", true)) meta.addItemFlags(ItemFlag.values());
        String color = s.getString("color", "");
        if (color != null && !color.isBlank() && meta instanceof LeatherArmorMeta lm) {
            lm.setColor(color(color));
        }
        it.setItemMeta(meta);
        return it;
    }

    public static Material material(String name) {
        Material m = name == null ? null : Material.matchMaterial(name.trim());
        return m == null || !m.isItem() ? Material.STONE : m;
    }

    public static Color color(String hex) {
        try {
            String h = hex.startsWith("#") ? hex.substring(1) : hex;
            return Color.fromRGB(Integer.parseInt(h, 16));
        } catch (RuntimeException ex) {
            return Color.WHITE;
        }
    }

    /** Marks an item as ours with an id (join item, game item...). */
    public static ItemStack tag(ItemStack it, String id) {
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    /** The id an item was tagged with, or null. */
    public static String tagOf(ItemStack it) {
        if (it == null || it.getType() == Material.AIR || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
    }

    public static boolean tagged(ItemStack it) {
        return tagOf(it) != null;
    }

    public static ItemStack named(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.item(name));
        if (lore != null && !lore.isEmpty()) meta.lore(Text.lore(lore));
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    public static ItemStack head(OfflinePlayer owner, String name, List<String> lore) {
        ItemStack it = named(Material.PLAYER_HEAD, name, lore);
        if (it.getItemMeta() instanceof SkullMeta sm) {
            sm.setOwningPlayer(owner);
            it.setItemMeta(sm);
        }
        return it;
    }

    public static ItemStack glow(ItemStack it, boolean on) {
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.setEnchantmentGlintOverride(on ? Boolean.TRUE : null);
        it.setItemMeta(meta);
        return it;
    }
}
