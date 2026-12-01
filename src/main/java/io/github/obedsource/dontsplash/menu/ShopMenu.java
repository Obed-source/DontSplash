package io.github.obedsource.dontsplash.menu;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.shop.ShopService;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Items;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

/** The SHOP NPC: one-match extras with price, how many were bought and the balance. */
public final class ShopMenu extends Menu {

    public ShopMenu(DontSplash plugin, Player viewer) {
        super(plugin, viewer);
    }

    @Override
    protected Component title() {
        return text("menus.shop.title");
    }

    @Override
    protected int rows() {
        return plugin.shop().rows();
    }

    @Override
    protected void draw() {
        var wallet = plugin.wallet();
        for (ShopService.Offer o : plugin.shop().offers()) {
            if (!plugin.shop().canSee(viewer, o)) continue;
            int have = plugin.shop().bought(viewer.getUniqueId(), o.id());
            boolean full = have >= o.max();
            boolean afford = wallet.has(viewer, o.price());
            String state = lang().format(full ? "menus.shop.state.limit" : afford ? "menus.shop.state.buy" : "menus.shop.state.no-money");
            var iconSec = o.icon() != null ? o.icon() : o.item();
            Material icon = iconSec == null ? Material.CHEST : Items.material(iconSec.getString("material", "CHEST"));
            ItemStack it = item(icon, "menus.shop.entry.name", "menus.shop.entry.lore",
                    "item", plugin.shop().displayName(o), "amount", o.amount(), "price", wallet.format(o.price()),
                    "bought", have, "max", o.max(), "state", state);
            describe(it, o.description());
            if (iconSec != null && iconSec.contains("custom-model-data")) {
                var meta = it.getItemMeta();
                meta.setCustomModelData(iconSec.getInt("custom-model-data"));
                it.setItemMeta(meta);
            }
            it.setAmount(Math.max(1, Math.min(64, iconSec != null && iconSec.contains("amount") ? iconSec.getInt("amount") : o.amount())));
            if (have > 0) Items.glow(it, true);
            set(o.slot(), it, c -> buy(o));
        }
        int base = rows() * 9 - 9;
        set(base + 4, item(Material.SUNFLOWER, "menus.shop.balance.name", "menus.shop.balance.lore",
                "balance", wallet.format(wallet.balance(viewer))), null);
        set(base + 8, item(Material.BARRIER, "menus.close.name", null), c -> close());
    }

    /** The entry's description lines go first in the lore. */
    private static void describe(ItemStack it, java.util.List<String> lines) {
        if (lines == null || lines.isEmpty()) return;
        var meta = it.getItemMeta();
        java.util.List<Component> lore = new java.util.ArrayList<>();
        for (String l : lines) lore.add(io.github.obedsource.dontsplash.util.Text.parse(l)
                .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        if (meta.lore() != null) lore.addAll(meta.lore());
        meta.lore(lore);
        it.setItemMeta(meta);
    }

    private void buy(ShopService.Offer o) {
        ShopService.Purchase pu = plugin.shop().buy(viewer, o.id());
        ShopService.Result r = pu.result();
        if (r == ShopService.Result.TOO_FAST) return;
        if (r == ShopService.Result.BOUGHT) {
            Fx.sound(viewer, "checkpoint");
            Fx.msg(viewer, "shop.bought", "item", plugin.shop().displayName(o), "price", plugin.wallet().format(pu.price()),
                    "bought", plugin.shop().bought(viewer.getUniqueId(), o.id()), "max", o.max());
        } else if (r != ShopService.Result.CANCELLED) {
            deny();
            Fx.msg(viewer, "shop.result." + r.name().toLowerCase(Locale.ROOT), "price", plugin.wallet().format(pu.price()), "max", o.max());
        }
        redraw();
    }
}
