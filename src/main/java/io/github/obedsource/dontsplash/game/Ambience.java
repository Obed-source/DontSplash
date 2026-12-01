package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Arena mood that comes from the resource pack:
 * <ul>
 *   <li>gloom: a dark vignette camera overlay (like the carved pumpkin blur) on an invisible item
 *   worn on the head while inside an arena;</li>
 *   <li>sewer water: the pack retextures water as murky sludge, and the level zones get a biome
 *   (swamp by default) whose water tint turns it brown-green and whose underwater haze is thick.</li>
 * </ul>
 */
public final class Ambience implements Listener {
    /** game.yml "ambience". */
    public record Spec(boolean gloom, String waterBiome) {
    }

    private final Supplier<Spec> spec;
    private final Logger log;
    private final NamespacedKey tag;
    private final NamespacedKey overlay = new NamespacedKey("nukyhorror", "misc/gloom");
    private final NamespacedKey model = new NamespacedKey("nukyhorror", "empty");
    /** Arenas already painted with the water biome since the server started. */
    private final Set<String> painted = ConcurrentHashMap.newKeySet();

    public Ambience(Plugin plugin, Supplier<Spec> spec) {
        this.spec = spec;
        this.log = plugin.getLogger();
        this.tag = new NamespacedKey(plugin, "gloom_mask");
    }

    // ================================================================== gloom

    /** Puts the gloom on (empty head slot only). On the player's thread. */
    public void gloom(Player p) {
        if (!spec.get().gloom()) return;
        ItemStack head = p.getInventory().getHelmet();
        if (head != null && head.getType() != Material.AIR) return;
        p.getInventory().setHelmet(mask());
    }

    /** Takes the gloom off. On the player's thread. */
    public void clear(Player p) {
        if (isMask(p.getInventory().getHelmet())) p.getInventory().setHelmet(null);
    }

    private ItemStack mask() {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(model);
        meta.setHideTooltip(true);
        EquippableComponent eq = meta.getEquippable();
        eq.setSlot(EquipmentSlot.HEAD);
        eq.setCameraOverlay(overlay);
        eq.setSwappable(false);
        eq.setDispensable(false);
        meta.setEquippable(eq);
        meta.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    private boolean isMask(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(tag, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent ev) {
        clear(ev.getPlayer());
        Hazards.heavy(ev.getPlayer(), false);   // left mid-match while heavy
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent ev) {
        if (isMask(ev.getCurrentItem()) || isMask(ev.getCursor())) ev.setCancelled(true);
    }

    // ================================================================== sewer water

    /**
     * Paints the water biome over every level zone of the arena, once per server run. Chunks
     * players already have are resent so the new tint shows at once.
     */
    public void paint(Arena arena) {
        String name = spec.get().waterBiome();
        if (name == null || name.isBlank() || name.equalsIgnoreCase("none")) return;
        Biome biome = biome(name);
        if (biome == null) {
            log.warning("game.yml ambience.water-biome: unknown biome " + name);
            return;
        }
        if (!painted.add(arena.id() + "|" + name.toLowerCase(Locale.ROOT))) return;
        // chunk key -> work for that chunk, so each runs on the region that owns it (Folia)
        Map<Long, int[]> chunks = new HashMap<>();
        World world = null;
        int lowY = Integer.MAX_VALUE, highY = Integer.MIN_VALUE;
        for (Level lv : arena.levels()) {
            if (!lv.hasZone() || lv.world() == null) continue;
            world = lv.world();
            for (Location l : new Location[]{lv.start(), lv.goal(), lv.creatureSpawn()}) {
                if (l == null) continue;
                lowY = Math.min(lowY, l.getBlockY());
                highY = Math.max(highY, l.getBlockY());
            }
            for (int cx = (int) Math.floor(lv.minX()) >> 4; cx <= ((int) Math.ceil(lv.maxX()) - 1) >> 4; cx++) {
                for (int cz = (int) Math.floor(lv.minZ()) >> 4; cz <= ((int) Math.ceil(lv.maxZ()) - 1) >> 4; cz++) {
                    chunks.put(((long) cx << 32) ^ (cz & 0xffffffffL), new int[]{cx, cz});
                }
            }
        }
        if (world == null || chunks.isEmpty()) return;
        World w = world;
        int y0 = Math.max(w.getMinHeight(), lowY - 24), y1 = Math.min(w.getMaxHeight() - 1, highY + 32);
        for (int[] c : chunks.values()) {
            int cx = c[0], cz = c[1];
            Sched.at(new Location(w, (cx << 4) + 8, y0, (cz << 4) + 8), () -> {
                boolean changed = false;
                for (int x = cx << 4; x < (cx << 4) + 16; x += 4) {
                    for (int z = cz << 4; z < (cz << 4) + 16; z += 4) {
                        if (!inside(arena, x + 2, z + 2)) continue;
                        for (int y = y0; y <= y1; y += 4) {
                            if (!biome.equals(w.getBiome(x, y, z))) {
                                w.setBiome(x, y, z, biome);
                                changed = true;
                            }
                        }
                    }
                }
                if (changed) {
                    try {
                        w.refreshChunk(cx, cz);
                    } catch (RuntimeException ignored) {
                        // players get it on their next chunk load
                    }
                }
            });
        }
    }

    private static boolean inside(Arena arena, double x, double z) {
        for (Level lv : arena.levels()) {
            // a 4-block cell touching the zone counts: the tint blends across cell edges anyway
            if (lv.hasZone() && x >= lv.minX() - 4 && x <= lv.maxX() + 4 && z >= lv.minZ() - 4 && z <= lv.maxZ() + 4) return true;
        }
        return false;
    }

    @SuppressWarnings({"deprecation", "removal"})
    private static Biome biome(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT);
        NamespacedKey key = n.contains(":") ? NamespacedKey.fromString(n) : NamespacedKey.minecraft(n);
        if (key == null) return null;
        try {
            return Registry.BIOME.get(key);
        } catch (RuntimeException | NoSuchFieldError ex) {
            return null;
        }
    }
}
