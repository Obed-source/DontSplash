package io.github.obedsource.dontsplash.items;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.creature.CreatureType;
import io.github.obedsource.dontsplash.util.Items;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lobby, waiting room, match, spectator and setup items from items.yml. Every item is tagged
 * ({@code group:id}) so it is recognised whatever its name or material.
 */
public final class HotbarItems {
    public static final String LOBBY = "lobby", WAITING = "waiting", SPECTATOR = "spectator", GAME = "game", SETUP = "setup";

    private record Entry(String group, String id, int slot, ConfigurationSection section, List<String> actions,
                         boolean ownerOnly, boolean playerHead) {
    }

    private final DontSplash plugin;
    private final Map<String, Entry> byTag = new ConcurrentHashMap<>();
    private final List<Entry> lobby = new ArrayList<>(), waiting = new ArrayList<>(), spectator = new ArrayList<>();
    private boolean lobbyEnabled, waitingEnabled, spectatorEnabled, clearLobby;
    private int heldSlot;

    public HotbarItems(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void load() {
        byTag.clear();
        lobby.clear();
        waiting.clear();
        spectator.clear();
        YamlConfiguration y = plugin.settings().items.get();
        lobbyEnabled = y.getBoolean("lobby.enabled", true) && plugin.settings().joinItemsFeature;
        waitingEnabled = y.getBoolean("waiting.enabled", true) && plugin.settings().joinItemsFeature;
        spectatorEnabled = y.getBoolean("spectator.enabled", true);
        clearLobby = y.getBoolean("lobby.clear-inventory", true);
        heldSlot = Math.max(0, Math.min(8, y.getInt("lobby.held-slot", 0)));
        read(y.getConfigurationSection("lobby.items"), LOBBY, lobby);
        read(y.getConfigurationSection("waiting.items"), WAITING, waiting);
        read(y.getConfigurationSection("spectator.items"), SPECTATOR, spectator);
    }

    private void read(ConfigurationSection s, String group, List<Entry> out) {
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection i = s.getConfigurationSection(id);
            if (i == null) continue;
            Entry e = new Entry(group, id, i.getInt("slot", out.size()), i, i.getStringList("actions"),
                    i.getBoolean("owner-only", false), i.getBoolean("player-head", false));
            out.add(e);
            byTag.put(group + ":" + id, e);
        }
    }

    private ItemStack build(Entry e, Player p) {
        ItemStack it = Items.build(e.section(), s -> plugin.placeholders().apply(p, s));
        if (e.playerHead() && it.getType() == Material.PLAYER_HEAD && it.getItemMeta() instanceof SkullMeta sm) {
            sm.setOwningPlayer(p);
            it.setItemMeta(sm);
        }
        return Items.tag(it, e.group() + ":" + e.id());
    }

    private static void put(PlayerInventory inv, int slot, ItemStack it) {
        if (slot == 40) inv.setItemInOffHand(it);
        else if (slot >= 0 && slot < 36) inv.setItem(slot, it);
        else inv.addItem(it);
    }

    // ---------------------------------------------------------------- giving (player's thread)

    public void giveLobby(Player p) {
        if (!lobbyEnabled) return;
        if (clearLobby) p.getInventory().clear();
        for (Entry e : lobby) put(p.getInventory(), e.slot(), build(e, p));
        p.getInventory().setHeldItemSlot(heldSlot);
    }

    public void giveWaiting(Player p, boolean owner) {
        if (!waitingEnabled) return;
        boolean force = plugin.settings().allowForceStart;
        for (Entry e : waiting) {
            if (e.ownerOnly() && !owner) continue;
            if (e.id().equals("start") && !force) continue;
            put(p.getInventory(), e.slot(), build(e, p));
        }
    }

    public void giveSpectator(Player p) {
        if (!spectatorEnabled) return;
        for (Entry e : spectator) put(p.getInventory(), e.slot(), build(e, p));
    }

    /** Snowballs, feather and totems for the arena. */
    public void giveGame(Player p) {
        ConfigurationSection g = plugin.settings().items.get().getConfigurationSection("game");
        if (g == null) return;
        for (String id : g.getKeys(false)) {
            ConfigurationSection s = g.getConfigurationSection(id);
            if (s == null) continue;
            ItemStack it = Items.tag(Items.build(s, x -> plugin.placeholders().apply(p, x)), GAME + ":" + id);
            put(p.getInventory(), s.getInt("slot", -1), it);
        }
    }

    /** Setup tools plus one egg per registered creature. */
    public void giveSetup(Player p) {
        ConfigurationSection s = plugin.settings().items.get().getConfigurationSection("setup");
        if (s == null) return;
        for (String id : List.of("wand", "plates", "true-platforms", "false-platforms")) {
            ConfigurationSection i = s.getConfigurationSection(id);
            if (i == null) continue;
            put(p.getInventory(), i.getInt("slot", 0), Items.tag(Items.build(i, null), SETUP + ":" + id));
        }
        ConfigurationSection egg = s.getConfigurationSection("creature-egg");
        int slot = egg == null ? 4 : egg.getInt("slot", 4);
        for (CreatureType t : plugin.creatures().all()) {
            ItemStack it = Items.named(t.egg(), egg == null ? "&c" + t.displayName() : egg.getString("name", "").replace("%creature%", t.displayName()),
                    egg == null ? List.of() : egg.getStringList("lore"));
            put(p.getInventory(), slot++, Items.tag(it, SETUP + ":egg:" + t.id()));
        }
    }

    /** The game item id (projectile, feather, totem) of an item, or null. */
    public static String gameItem(ItemStack it) {
        String tag = Items.tagOf(it);
        return tag != null && tag.startsWith(GAME + ":") ? tag.substring(GAME.length() + 1) : null;
    }

    /** True for lobby, waiting and spectator items (clickable, never movable). */
    public static boolean isMenuItem(ItemStack it) {
        String tag = Items.tagOf(it);
        return tag != null && (tag.startsWith(LOBBY + ":") || tag.startsWith(WAITING + ":") || tag.startsWith(SPECTATOR + ":"));
    }

    /** Runs the actions of a lobby / waiting / spectator item. Returns true if it was one. */
    public boolean use(Player p, ItemStack it) {
        String tag = Items.tagOf(it);
        if (tag == null) return false;
        Entry e = byTag.get(tag);
        if (e == null) return false;
        Actions.run(plugin, p, e.actions());
        return true;
    }
}
