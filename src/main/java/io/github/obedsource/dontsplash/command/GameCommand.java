package io.github.obedsource.dontsplash.command;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.CreateResult;
import io.github.obedsource.dontsplash.api.JoinResult;
import io.github.obedsource.dontsplash.api.LeaveReason;
import io.github.obedsource.dontsplash.api.MatchSettings;
import io.github.obedsource.dontsplash.api.MatchState;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.menu.CreateMenu;
import io.github.obedsource.dontsplash.menu.MatchListMenu;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Fx;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /game - everything a player does with matches. Lobby items run these same commands.
 * <pre>
 * /game create [map players difficulty public|private many|one]
 * /game list | join &lt;owner&gt; | random | leave | start | cancel | accept &lt;player&gt; | deny &lt;player&gt; | info
 * /game spectate next
 * /game checkpoint &lt;player&gt;   (console: the goal plates run it)
 * </pre>
 */
public final class GameCommand implements TabExecutor {
    private final DontSplash plugin;

    public GameCommand(DontSplash plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("checkpoint")) {
            checkpoint(sender, args);
            return true;
        }
        if (!(sender instanceof Player p)) {
            plugin.settings().lang.send(sender, "general.players-only");
            return true;
        }
        Session s = plugin.sessions().get(p);
        switch (sub) {
            case "create" -> create(p, s, args);
            case "list" -> new MatchListMenu(plugin, p).open();
            case "join" -> {
                if (args.length < 2) {
                    Fx.msg(p, "general.usage", "usage", "/" + label + " join <owner>");
                    return true;
                }
                Player o = Bukkit.getPlayerExact(args[1]);
                Match m = o == null ? null : plugin.matches().ownedBy(o.getUniqueId());
                result(p, plugin.matches().join(p, m), m);
            }
            case "random" -> random(p, s);
            case "leave" -> {
                if (!plugin.matches().leave(p, LeaveReason.COMMAND)) {
                    if (s.state() == PlayerState.SETUP) plugin.setup().cancel(p);
                    else Fx.msg(p, "match.not-in-match");
                }
            }
            case "start" -> {
                Match m = plugin.matches().ownedBy(p.getUniqueId());
                if (m == null || m.state() != MatchState.WAITING) {
                    Fx.msg(p, "match.not-owner");
                } else if (!plugin.settings().allowForceStart) {
                    Fx.msg(p, "match.force-start-off");
                } else if (m.startCountdown(true)) {
                    for (Player x : m.online()) Fx.msg(x, "match.force-started", "player", p.getName());
                }
            }
            case "cancel" -> {
                Match m = plugin.matches().ownedBy(p.getUniqueId());
                if (args.length > 1 && p.hasPermission("dontsplash.admin")) {
                    Player o = Bukkit.getPlayerExact(args[1]);
                    m = o == null ? null : plugin.matches().ownedBy(o.getUniqueId());
                }
                if (m == null) {
                    Fx.msg(p, "match.not-owner");
                } else {
                    for (Player x : m.online()) Fx.msg(x, "match.cancelled-by", "player", p.getName());
                    plugin.matches().cancel(m);
                }
            }
            case "accept", "deny" -> {
                Match m = plugin.matches().ownedBy(p.getUniqueId());
                Player r = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                if (m == null) Fx.msg(p, "match.not-owner");
                else if (r == null || !plugin.matches().answer(m, r.getUniqueId(), sub.equals("accept"))) Fx.msg(p, "match.request.none");
                else Fx.msg(p, sub.equals("accept") ? "match.request.accepted-owner" : "match.request.denied-owner", "player", r.getName());
            }
            case "spectate" -> {
                Match m = s.match();
                if (m == null || s.state() != PlayerState.SPECTATING) Fx.msg(p, "spectator.not-spectating");
                else m.spectateNext(p);
            }
            case "info" -> {
                Match m = s.match();
                if (m == null) Fx.msg(p, "match.not-in-match");
                else for (String line : plugin.settings().lang.formatList("match.info", "match", m.name(), "map", m.arena().displayName(),
                        "players", m.size(), "max", m.maxPlayers(), "difficulty", plugin.settings().lang.format("difficulty." + m.difficulty().id()),
                        "privacy", plugin.settings().lang.format(m.isPublic() ? "match.public" : "match.private"),
                        "state", m.state().name().toLowerCase(Locale.ROOT), "time", io.github.obedsource.dontsplash.util.Text.time(m.elapsedSeconds()))) {
                    p.sendMessage(io.github.obedsource.dontsplash.util.Text.parse(plugin.placeholders().apply(p, line)));
                }
            }
            default -> {
                for (String line : plugin.settings().lang.list("help.game")) p.sendMessage(io.github.obedsource.dontsplash.util.Text.parse(line));
            }
        }
        return true;
    }

    private void create(Player p, Session s, String[] args) {
        if (s.state() != PlayerState.LOBBY) {
            Fx.msg(p, "match.create-result.not_in_lobby");
            return;
        }
        if (plugin.matches().ownedBy(p.getUniqueId()) != null) {
            Fx.msg(p, "match.create-result.already_owner");
            return;
        }
        if (args.length < 2) {
            new CreateMenu(plugin, p).open();
            return;
        }
        String map = args[1];
        int players = args.length > 2 ? parse(args[2], plugin.settings().defaultMaxPlayers) : plugin.settings().defaultMaxPlayers;
        String diff = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : plugin.settings().defaultDifficulty;
        boolean open = args.length <= 4 || !args[4].equalsIgnoreCase("private");
        boolean many = args.length <= 5 || !args[5].equalsIgnoreCase("one");
        CreateResult r = plugin.matches().create(p, new MatchSettings(map.toLowerCase(Locale.ROOT), players, diff, open, many));
        if (r != CreateResult.CREATED) Fx.msg(p, "match.create-result." + r.name().toLowerCase(Locale.ROOT));
    }

    /** From the lobby: a random match. From the spectator paper: leave this match first, lobby when there is none. */
    private void random(Player p, Session s) {
        if (s.state() == PlayerState.SPECTATING && s.match() != null) {
            s.match().remove(p, LeaveReason.SWITCH, false);
            JoinResult r = plugin.matches().joinRandom(p);
            if (r != JoinResult.JOINED) {
                Fx.msg(p, "match.no-other-match");
                plugin.lobby().send(p, false);
            }
            return;
        }
        JoinResult r = plugin.matches().joinRandom(p);
        if (r != JoinResult.JOINED) Fx.msg(p, "match.join-result." + r.name().toLowerCase(Locale.ROOT), "match", "", "owner", "");
    }

    private void result(Player p, JoinResult r, Match m) {
        if (r == JoinResult.JOINED) return;
        Fx.msg(p, "match.join-result." + r.name().toLowerCase(Locale.ROOT), "match", m == null ? "" : m.name(), "owner", m == null ? "" : m.ownerName());
    }

    /** Run by the console when a player steps on a pressure plate. */
    private void checkpoint(CommandSender sender, String[] args) {
        if (sender instanceof Player p && !p.hasPermission("dontsplash.admin")) {
            plugin.settings().lang.send(sender, "general.no-permission");
            return;
        }
        if (args.length < 2) return;
        Player t = Bukkit.getPlayerExact(args[1]);
        if (t == null) return;
        Match m = plugin.matches().of(t);
        if (m != null) io.github.obedsource.dontsplash.util.Sched.entity(t, () -> m.reachGoal(t));
    }

    private static int parse(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("create", "list", "join", "random", "leave", "start", "cancel", "accept", "deny", "info", "spectate"));
            if (sender.hasPermission("dontsplash.admin")) subs.add("checkpoint");
            return filter(subs, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            switch (sub) {
                case "join" -> {
                    for (Match m : plugin.matches().all()) out.add(m.ownerName());
                }
                case "accept", "deny" -> {
                    if (sender instanceof Player p) {
                        Match m = plugin.matches().ownedBy(p.getUniqueId());
                        if (m != null) for (var u : m.pendingRequests()) {
                            Player r = Bukkit.getPlayer(u);
                            if (r != null) out.add(r.getName());
                        }
                    }
                }
                case "create" -> plugin.arenas().playable().forEach(a -> out.add(a.id()));
                case "spectate" -> out.add("next");
                case "checkpoint", "cancel" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                default -> {
                }
            }
            return filter(out, args[1]);
        }
        if (sub.equals("create")) {
            switch (args.length) {
                case 3 -> out.addAll(List.of("1", "2", "4", "8"));
                case 4 -> out.addAll(plugin.settings().difficulties.keySet());
                case 5 -> out.addAll(List.of("public", "private"));
                case 6 -> out.addAll(List.of("many", "one"));
                default -> {
                }
            }
            return filter(out, args[args.length - 1]);
        }
        return out;
    }

    static List<String> filter(List<String> in, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : in) if (s.toLowerCase(Locale.ROOT).startsWith(p)) out.add(s);
        return out;
    }
}
