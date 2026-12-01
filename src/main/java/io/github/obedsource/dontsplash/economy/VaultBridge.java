package io.github.obedsource.dontsplash.economy;

import io.github.obedsource.dontsplash.DontSplash;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;

/** Everything that touches Vault classes (only loaded when Vault is installed). */
final class VaultBridge {
    private final Economy economy;

    private VaultBridge(Economy economy) {
        this.economy = economy;
    }

    static void register(DontSplash plugin, ServicePriority priority) {
        Bukkit.getServicesManager().register(Economy.class, new CoinsEconomy(plugin), plugin, priority);
    }

    static void unregister(DontSplash plugin) {
        Bukkit.getServicesManager().unregisterAll(plugin);
    }

    static VaultBridge create() {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        return rsp == null || rsp.getProvider() == null ? null : new VaultBridge(rsp.getProvider());
    }

    boolean isOurs() {
        return economy instanceof CoinsEconomy;
    }

    String name() {
        return economy.getName();
    }

    double balance(OfflinePlayer p) {
        return economy.getBalance(p);
    }

    boolean withdraw(OfflinePlayer p, double amount) {
        if (!economy.has(p, amount)) return false;
        return economy.withdrawPlayer(p, amount).transactionSuccess();
    }

    boolean deposit(OfflinePlayer p, double amount) {
        return economy.depositPlayer(p, amount).transactionSuccess();
    }

    String format(double amount) {
        return economy.format(amount);
    }
}
