package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.cosmetics.CosmeticService;
import io.github.obedsource.dontsplash.cosmetics.CosmeticService.Category;
import io.github.obedsource.dontsplash.cosmetics.CosmeticService.Cosmetic;
import io.github.obedsource.dontsplash.util.Items;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Categories first, then the cosmetics of one category (locked ones show their permission state). */
public final class CosmeticsMenu extends Menu {
    private final Category category;

    public CosmeticsMenu(DontSplash plugin, Player viewer, Category category) {
        super(plugin, viewer);
        this.category = category;
    }

    @Override
    protected Component title() {
        return category == null ? text("menus.cosmetics.title") : text("menus.cosmetics.category-title", "category", lang().format("menus.cosmetics." + category.id() + ".name"));
    }

    @Override
    protected int rows() {
        if (category == null) return Math.max(3, Math.min(6, plugin.settings().menus.get().getInt("cosmetics.rows", 5)));
        int n = plugin.cosmetics().owned(viewer, category).size() + 1;
        return Math.max(3, Math.min(6, (n + 8) / 9 + 1));
    }

    @Override
    protected void draw() {
        CosmeticService cs = plugin.cosmetics();
        if (category == null) {
            for (Category c : Category.values()) {
                Cosmetic sel = cs.selected(viewer, c);
                set(slot("cosmetics.categories." + c.id(), 11 + c.ordinal() * 2),
                        item(material("cosmetics.materials." + c.id(), "CHEST"), "menus.cosmetics." + c.id() + ".name", "menus.cosmetics.category-lore",
                                "selected", sel == null ? lang().format("menus.cosmetics.none-selected") : sel.name(),
                                "count", cs.owned(viewer, c).size()), click -> new CosmeticsMenu(plugin, viewer, c).open());
            }
            set(slot("cosmetics.close", rows() * 9 - 5), item(Material.BARRIER, "menus.close.name", null), c -> close());
            return;
        }
        // only what the player owns; the rest is bought at the COSMETICS NPC
        List<Cosmetic> list = cs.owned(viewer, category);
        if (list.isEmpty()) {
            set(4, item(Material.GRAY_DYE, "menus.cosmetics.empty.name", "menus.cosmetics.empty.lore"), null);
        }
        Cosmetic sel = cs.selected(viewer, category);
        int max = rows() * 9 - 9;
        for (int i = 0; i < list.size() && i < max - 1; i++) {
            Cosmetic c = list.get(i);
            boolean has = cs.owns(viewer, c), on = sel != null && sel.id().equals(c.id());
            String state = lang().format(on ? "menus.cosmetics.state.selected" : has ? "menus.cosmetics.state.click" : "menus.cosmetics.state.locked");
            ItemStack it = Items.named(has ? c.icon() : Material.GRAY_DYE, c.name(), lang().formatList("menus.cosmetics.entry-lore", "state", state));
            if (on) Items.glow(it, true);
            set(i, it, click -> {
                if (!has) {
                    deny();
                    return;
                }
                cs.select(viewer, category, on ? null : c.id());
                redraw();
            });
        }
        set(list.size() < max ? list.size() : max - 1, item(material("cosmetics.materials.none", "BARRIER"), "menus.cosmetics.remove.name", null), click -> {
            cs.select(viewer, category, null);
            redraw();
        });
        set(rows() * 9 - 5, item(Material.ARROW, "menus.back.name", null), click -> new CosmeticsMenu(plugin, viewer, null).open());
    }
}
