package io.github.obedsource.dontsplash.economy;

import io.github.obedsource.dontsplash.DontSplash;
import net.milkbowl.vault.economy.AbstractEconomy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.List;

/** DontSplash coins as a Vault economy (no banks). */
final class CoinsEconomy extends AbstractEconomy {
    private final DontSplash plugin;

    CoinsEconomy(DontSplash plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean isEnabled() {
        return plugin.isEnabled();
    }

    @Override
    public String getName() {
        return "DontSplash coins";
    }

    @Override
    public boolean hasBankSupport() {
        return false;
    }

    @Override
    public int fractionalDigits() {
        return 0;
    }

    @Override
    public String format(double amount) {
        return Wallet.formatCoins(plugin, amount);
    }

    @Override
    public String currencyNamePlural() {
        return plugin.settings().lang.format("economy.name-plural");
    }

    @Override
    public String currencyNameSingular() {
        return plugin.settings().lang.format("economy.name-singular");
    }

    // ---------------------------------------------------------------- by player (preferred)

    @Override
    public boolean hasAccount(OfflinePlayer p) {
        return true;
    }

    @Override
    public boolean hasAccount(OfflinePlayer p, String world) {
        return true;
    }

    @Override
    public double getBalance(OfflinePlayer p) {
        return plugin.stats().balance(p.getUniqueId());
    }

    @Override
    public double getBalance(OfflinePlayer p, String world) {
        return getBalance(p);
    }

    @Override
    public boolean has(OfflinePlayer p, double amount) {
        return getBalance(p) + 1e-9 >= amount;
    }

    @Override
    public boolean has(OfflinePlayer p, String world, double amount) {
        return has(p, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer p, double amount) {
        if (amount < 0) return fail(p, "negative amount");
        boolean ok = plugin.stats().change(p.getUniqueId(), -amount);
        return ok ? new EconomyResponse(amount, getBalance(p), EconomyResponse.ResponseType.SUCCESS, null) : fail(p, "insufficient funds");
    }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer p, String world, double amount) {
        return withdrawPlayer(p, amount);
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer p, double amount) {
        if (amount < 0) return fail(p, "negative amount");
        boolean ok = plugin.stats().change(p.getUniqueId(), amount);
        return ok ? new EconomyResponse(amount, getBalance(p), EconomyResponse.ResponseType.SUCCESS, null) : fail(p, "could not store");
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer p, String world, double amount) {
        return depositPlayer(p, amount);
    }

    @Override
    public boolean createPlayerAccount(OfflinePlayer p) {
        return true;
    }

    @Override
    public boolean createPlayerAccount(OfflinePlayer p, String world) {
        return true;
    }

    private EconomyResponse fail(OfflinePlayer p, String why) {
        return new EconomyResponse(0, getBalance(p), EconomyResponse.ResponseType.FAILURE, why);
    }

    // ---------------------------------------------------------------- by name (old Vault API)

    @SuppressWarnings("deprecation")
    private static OfflinePlayer byName(String name) {
        OfflinePlayer p = Bukkit.getPlayerExact(name);
        if (p != null) return p;
        p = Bukkit.getOfflinePlayerIfCached(name);
        return p != null ? p : Bukkit.getOfflinePlayer(name);
    }

    @Override
    @Deprecated
    public boolean hasAccount(String name) {
        return true;
    }

    @Override
    @Deprecated
    public boolean hasAccount(String name, String world) {
        return true;
    }

    @Override
    @Deprecated
    public double getBalance(String name) {
        return getBalance(byName(name));
    }

    @Override
    @Deprecated
    public double getBalance(String name, String world) {
        return getBalance(byName(name));
    }

    @Override
    @Deprecated
    public boolean has(String name, double amount) {
        return has(byName(name), amount);
    }

    @Override
    @Deprecated
    public boolean has(String name, String world, double amount) {
        return has(byName(name), amount);
    }

    @Override
    @Deprecated
    public EconomyResponse withdrawPlayer(String name, double amount) {
        return withdrawPlayer(byName(name), amount);
    }

    @Override
    @Deprecated
    public EconomyResponse withdrawPlayer(String name, String world, double amount) {
        return withdrawPlayer(byName(name), amount);
    }

    @Override
    @Deprecated
    public EconomyResponse depositPlayer(String name, double amount) {
        return depositPlayer(byName(name), amount);
    }

    @Override
    @Deprecated
    public EconomyResponse depositPlayer(String name, String world, double amount) {
        return depositPlayer(byName(name), amount);
    }

    @Override
    @Deprecated
    public boolean createPlayerAccount(String name) {
        return true;
    }

    @Override
    @Deprecated
    public boolean createPlayerAccount(String name, String world) {
        return true;
    }

    // ---------------------------------------------------------------- banks: not supported

    private static EconomyResponse noBanks() {
        return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, "DontSplash coins have no banks");
    }

    @Override
    public EconomyResponse createBank(String name, String player) {
        return noBanks();
    }

    @Override
    public EconomyResponse createBank(String name, OfflinePlayer player) {
        return noBanks();
    }

    @Override
    public EconomyResponse deleteBank(String name) {
        return noBanks();
    }

    @Override
    public EconomyResponse bankBalance(String name) {
        return noBanks();
    }

    @Override
    public EconomyResponse bankHas(String name, double amount) {
        return noBanks();
    }

    @Override
    public EconomyResponse bankWithdraw(String name, double amount) {
        return noBanks();
    }

    @Override
    public EconomyResponse bankDeposit(String name, double amount) {
        return noBanks();
    }

    @Override
    public EconomyResponse isBankOwner(String name, String player) {
        return noBanks();
    }

    @Override
    public EconomyResponse isBankOwner(String name, OfflinePlayer player) {
        return noBanks();
    }

    @Override
    public EconomyResponse isBankMember(String name, String player) {
        return noBanks();
    }

    @Override
    public EconomyResponse isBankMember(String name, OfflinePlayer player) {
        return noBanks();
    }

    @Override
    public List<String> getBanks() {
        return List.of();
    }
}
