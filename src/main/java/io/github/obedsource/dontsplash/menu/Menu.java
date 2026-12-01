package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.config.Lang;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Base of every menu. The menu is the inventory's holder, so the guard recognises it with one
 * instanceof and cancels every click, drag, shift-click and number key: items can never leave it.
 */
public abstract class Menu implements InventoryHolder {
    protected final DontSplash plugin;
    protected final Player viewer;
    private Inventory inventory;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
    /** Clicks closer than this are ignored (double clicks, macro spam). */
    private long lastClick;

    protected Menu(DontSplash plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
    }

    protected abstract Component title();

    protected abstract int rows();

    protected abstract void draw();

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void open() {
        Sched.entity(viewer, () -> {
            inventory = Bukkit.createInventory(this, Math.max(1, Math.min(6, rows())) * 9, title());
            render();
            viewer.openInventory(inventory);
        });
    }

    public void redraw() {
        Sched.entity(viewer, () -> {
            if (inventory == null) return;
            render();
        });
    }

    private void render() {
        actions.clear();
        inventory.clear();
        draw();
        Material filler = Items.material(plugin.settings().menus.get().getString("filler", "BLACK_STAINED_GLASS_PANE"));
        if (!plugin.settings().menus.get().getString("filler", "").equalsIgnoreCase("AIR")) {
            ItemStack f = Items.named(filler, " ", null);
            for (int i = 0; i < inventory.getSize(); i++) if (inventory.getItem(i) == null) inventory.setItem(i, f);
        }
    }

    protected void set(int slot, ItemStack item, Consumer<ClickType> action) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action);
    }

    void click(int slot, ClickType type) {
        Consumer<ClickType> a = actions.get(slot);
        if (a == null) return;
        long now = System.currentTimeMillis();
        if (now - lastClick < 150) return;
        lastClick = now;
        plugin.settings().sound("menu-click").play(viewer);
        a.accept(type);
    }

    protected Lang lang() {
        return plugin.settings().lang;
    }

    /** Item with a name and lore from the language file (lore keys may hold \n-separated lines). */
    protected ItemStack item(Material m, String nameKey, String loreKey, Object... kv) {
        String name = plugin.placeholders().apply(viewer, lang().format(nameKey, kv));
        List<String> lore = loreKey == null ? List.of() : lang().formatList(loreKey, kv);
        lore = lore.stream().map(l -> plugin.placeholders().apply(viewer, l)).toList();
        return Items.named(m, name, lore);
    }

    protected int slot(String path, int def) {
        return plugin.settings().menus.get().getInt(path, def);
    }

    protected Material material(String path, String def) {
        return Items.material(plugin.settings().menus.get().getString(path, def));
    }

    protected Component text(String key, Object... kv) {
        return Text.parse(plugin.placeholders().apply(viewer, lang().format(key, kv)));
    }

    protected void deny() {
        plugin.settings().sound("menu-deny").play(viewer);
    }

    protected void close() {
        Sched.entity(viewer, viewer::closeInventory);
    }
}
