package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.cosmetics.CosmeticService;
import io.github.obedsource.dontsplash.cosmetics.CosmeticService.Category;
import io.github.obedsource.dontsplash.cosmetics.CosmeticService.Cosmetic;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Items;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;

/** The COSMETICS NPC: every cosmetic with its price; buying one adds it to your collection for good. */
public final class CosmeticShopMenu extends Menu {
    private final Category category;

    public CosmeticShopMenu(DontSplash plugin, Player viewer, Category category) {
        super(plugin, viewer);
        this.category = category;
    }

    @Override
    protected Component title() {
        return category == null ? text("menus.cosmetic-shop.title")
                : text("menus.cosmetic-shop.category-title", "category", lang().format("menus.cosmetics." + category.id() + ".name"));
    }

    @Override
    protected int rows() {
        if (category == null) return 3;
        int n = plugin.cosmetics().list(category).size();
        return Math.max(3, Math.min(6, (n + 8) / 9 + 1));
    }

    @Override
    protected void draw() {
        CosmeticService cs = plugin.cosmetics();
        var wallet = plugin.wallet();
        int base = rows() * 9 - 9;
        set(base + 4, item(Material.SUNFLOWER, "menus.shop.balance.name", "menus.shop.balance.lore",
                "balance", wallet.format(wallet.balance(viewer))), null);
        if (category == null) {
            for (Category c : Category.values()) {
                List<Cosmetic> all = cs.list(c);
                set(11 + c.ordinal() * 2, item(material("cosmetics.materials." + c.id(), "CHEST"), "menus.cosmetics." + c.id() + ".name",
                        "menus.cosmetic-shop.category-lore", "owned", cs.owned(viewer, c).size(), "count", all.size()),
                        click -> new CosmeticShopMenu(plugin, viewer, c).open());
            }
            set(base + 8, item(Material.BARRIER, "menus.close.name", null), c -> close());
            return;
        }
        List<Cosmetic> list = cs.list(category);
        for (int i = 0; i < list.size() && i < base; i++) {
            Cosmetic c = list.get(i);
            boolean owned = cs.owns(viewer, c);
            String state;
            if (owned) state = lang().format("menus.cosmetic-shop.state.owned");
            else if (c.price() <= 0) state = lang().format("menus.cosmetic-shop.state.not-for-sale");
            else if (wallet.has(viewer, c.price())) state = lang().format("menus.cosmetic-shop.state.buy");
            else state = lang().format("menus.cosmetic-shop.state.no-money");
            String style = category == Category.TRAILS ? lang().format("menus.cosmetic-shop.style." + c.style().name().toLowerCase(Locale.ROOT)) : "";
            ItemStack it = Items.named(c.icon(), c.name(), lang().formatList("menus.cosmetic-shop.entry-lore",
                    "price", c.price() > 0 ? wallet.format(c.price()) : "-", "style", style, "state", state));
            if (owned) Items.glow(it, true);
            set(i, it, click -> buy(c));
        }
        set(base, item(Material.ARROW, "menus.back.name", null), click -> new CosmeticShopMenu(plugin, viewer, null).open());
        set(base + 8, item(Material.BARRIER, "menus.close.name", null), click -> close());
    }

    private void buy(Cosmetic c) {
        CosmeticService.Purchase pu = plugin.cosmetics().buy(viewer, c);
        CosmeticService.BuyResult r = pu.result();
        if (r == CosmeticService.BuyResult.TOO_FAST || r == CosmeticService.BuyResult.CANCELLED) {
            redraw();
            return;
        }
        if (r == CosmeticService.BuyResult.BOUGHT) {
            Fx.sound(viewer, "checkpoint");
            Fx.msg(viewer, "cosmetics.bought", "cosmetic", c.name(), "price", plugin.wallet().format(pu.price()));
            plugin.cosmetics().select(viewer, c.category(), c.id());   // wear it right away
        } else if (r != CosmeticService.BuyResult.OWNED) {
            deny();
            Fx.msg(viewer, "cosmetics.result." + r.name().toLowerCase(Locale.ROOT), "price", plugin.wallet().format(pu.price()));
        }
        redraw();
    }
}
