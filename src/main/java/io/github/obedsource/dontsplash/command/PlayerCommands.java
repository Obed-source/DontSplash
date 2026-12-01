package io.github.obedsource.dontsplash.command;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.LeaveReason;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.menu.CosmeticsMenu;
import io.github.obedsource.dontsplash.menu.ProfileMenu;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Fx;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** /lobby, /profile [player], /cosmetics. */
public final class PlayerCommands implements TabExecutor {
    private final DontSplash plugin;

    public PlayerCommands(DontSplash plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.settings().lang.send(sender, "general.players-only");
            return true;
        }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "lobby" -> {
                Session s = plugin.sessions().get(p);
                if (s.state() == PlayerState.SETUP) plugin.setup().cancel(p);
                else if (!plugin.matches().leave(p, LeaveReason.COMMAND)) plugin.lobby().send(p, false);
            }
            case "profile" -> {
                OfflinePlayer target = p;
                if (args.length > 0) {
                    Player o = Bukkit.getPlayerExact(args[0]);
                    target = o != null ? o : Bukkit.getOfflinePlayerIfCached(args[0]);
                    if (target == null) {
                        Fx.msg(p, "general.unknown-player", "player", args[0]);
                        return true;
                    }
                }
                new ProfileMenu(plugin, p, target).open();
            }
            case "cosmetics" -> {
                if (!plugin.cosmetics().enabled()) Fx.msg(p, "cosmetics.disabled");
                else if (args.length > 0 && args[0].equalsIgnoreCase("shop")) new io.github.obedsource.dontsplash.menu.CosmeticShopMenu(plugin, p, null).open();
                else new CosmeticsMenu(plugin, p, null).open();
            }
            case "shop" -> {
                Session s = plugin.sessions().get(p);
                if (s.state() != PlayerState.LOBBY && s.state() != PlayerState.WAITING) Fx.msg(p, "shop.result.wrong_state");
                else new io.github.obedsource.dontsplash.menu.ShopMenu(plugin, p).open();
            }
            case "coins" -> {
                if (args.length > 0 && p.hasPermission("dontsplash.admin")) {
                    Player o = Bukkit.getPlayerExact(args[0]);
                    if (o == null) Fx.msg(p, "general.unknown-player", "player", args[0]);
                    else Fx.msg(p, "economy.balance-other", "player", o.getName(), "balance", plugin.wallet().format(plugin.wallet().balance(o)));
                } else {
                    Fx.msg(p, "economy.balance", "balance", plugin.wallet().format(plugin.wallet().balance(p)));
                }
            }
            default -> {
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("cosmetics") && args.length == 1) return GameCommand.filter(List.of("shop"), args[0]);
        if (command.getName().equalsIgnoreCase("profile") && args.length == 1) {
            return GameCommand.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]);
        }
        return List.of();
    }
}
