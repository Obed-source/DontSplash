package io.github.obedsource.dontsplash.economy;

import io.github.obedsource.dontsplash.DontSplash;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.ServicePriority;

import java.text.DecimalFormat;

/**
 * Every payment in DontSplash goes through here. With Vault installed it uses whatever economy
 * Vault serves (DontSplash coins themselves when internal coins are on and registered); without
 * Vault it uses DontSplash coins directly. Purchases call {@link #withdraw} once and only give
 * the item when it returned true, so a failed or double click never gives something for free.
 */
public final class Wallet {
    private final DontSplash plugin;
    private VaultBridge vault;
    private boolean internal;

    public Wallet(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void load() {
        internal = plugin.settings().economy.get().getBoolean("internal.enabled", true);
        vault = null;
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            if (!internal) plugin.getLogger().warning("economy.yml: internal coins are off but Vault is missing: nothing can be bought");
            return;
        }
        try {
            if (internal && plugin.settings().economy.get().getBoolean("internal.register-in-vault", true)) {
                VaultBridge.register(plugin, ServicePriority.Normal);
            }
            vault = VaultBridge.create();
        } catch (NoClassDefFoundError | RuntimeException ex) {
            plugin.getLogger().warning("Vault hook failed: " + ex);
            vault = null;
        }
        if (vault != null) plugin.getLogger().info("Payments go through Vault (" + vault.name() + ")");
        else if (!internal) plugin.getLogger().warning("Vault has no economy plugin and internal coins are off: nothing can be bought");
    }

    public void unload() {
        if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            try {
                VaultBridge.unregister(plugin);
            } catch (NoClassDefFoundError | RuntimeException ignored) {
                // Vault gone
            }
        }
    }

    /** Something can be paid with. */
    public boolean available() {
        return vault != null || internal;
    }

    public double balance(OfflinePlayer p) {
        if (vault != null) return vault.balance(p);
        return internal ? plugin.stats().balance(p.getUniqueId()) : 0;
    }

    public boolean has(OfflinePlayer p, double amount) {
        return amount <= 0 || balance(p) + 1e-9 >= amount;
    }

    /** Takes the money. True only when it was really taken. */
    public boolean withdraw(OfflinePlayer p, double amount) {
        if (amount <= 0) return true;
        if (vault != null) return vault.withdraw(p, amount);
        return internal && plugin.stats().change(p.getUniqueId(), -amount);
    }

    public boolean deposit(OfflinePlayer p, double amount) {
        if (amount <= 0) return true;
        if (vault != null) return vault.deposit(p, amount);
        return internal && plugin.stats().change(p.getUniqueId(), amount);
    }

    public String format(double amount) {
        if (vault != null && !(internal && vault.isOurs())) return vault.format(amount);
        return formatCoins(plugin, amount);
    }

    /** "1,250 coins" with the names from the language file. */
    public static String formatCoins(DontSplash plugin, double amount) {
        String n = new DecimalFormat("#,##0.##").format(amount);
        boolean one = Math.abs(amount - 1) < 1e-9;
        return plugin.settings().lang.format(one ? "economy.format-singular" : "economy.format-plural", "amount", n);
    }
}
