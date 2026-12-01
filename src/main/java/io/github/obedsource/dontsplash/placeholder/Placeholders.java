package io.github.obedsource.dontsplash.placeholder;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.MatchState;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.game.GamePlayer;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.player.Groups;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.setup.SetupSession;
import io.github.obedsource.dontsplash.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Every %placeholder% DontSplash understands (scoreboards, tab list, chat, items, messages).
 * Unknown placeholders are left untouched.
 * <pre>
 * general  %player% %online% %lobby_online% %server_ip% %date% %unique_joins% %prefix% %name_color% %suffix% %state%
 * stats    %stat_wins% ... (any StatType id) and %stat_best_time_formatted%, %stat_time_played_formatted%
 * tops     %top_wins_1_name% %top_wins_1_value% (any stat, any position up to storage.top-size)
 * match    %match_name% %match_owner% %match_map% %match_difficulty% %match_players% %match_max%
 *          %match_alive% %match_levels% %match_time% %match_time_left% %match_state% %match_privacy%
 * player   %player_level% %player_totems% %player_snowballs% %level%
 * setup    %setup_arena% %setup_level% %setup_zone% %setup_start% %setup_goal% %setup_creature%
 * </pre>
 */
public final class Placeholders {
    private static final Pattern TOKEN = Pattern.compile("%([a-zA-Z0-9_]+)%");
    private final DontSplash plugin;
    private final Map<String, BiFunction<Player, String, String>> custom = new ConcurrentHashMap<>();
    private final ThreadLocal<SimpleDateFormat> date = ThreadLocal.withInitial(() -> new SimpleDateFormat("dd/MM/yyyy"));

    public Placeholders(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void register(String prefix, BiFunction<Player, String, String> resolver) {
        custom.put(prefix.toLowerCase(Locale.ROOT), resolver);
    }

    public String apply(Player p, String text) {
        if (text == null || text.indexOf('%') < 0) return text == null ? "" : text;
        String out = applyOwn(p, text);
        if (plugin.papi() && out.indexOf('%') >= 0) {
            try {
                out = io.github.obedsource.dontsplash.hook.PapiHook.apply(p, out);
            } catch (RuntimeException | NoClassDefFoundError ignored) {
                // a broken expansion never breaks our texts
            }
        }
        return out;
    }

    private String applyOwn(Player p, String text) {
        Matcher m = TOKEN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = resolve(p, m.group(1).toLowerCase(Locale.ROOT));
            m.appendReplacement(sb, Matcher.quoteReplacement(v != null ? v : m.group()));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public String resolve(Player p, String key) {
        switch (key) {
            case "server_ip":
                return plugin.settings().serverIp;
            case "online":
                return String.valueOf(Bukkit.getOnlinePlayers().size());
            case "lobby_online": {
                int n = 0;
                for (Session s : plugin.sessions().all()) if (s.state() == PlayerState.LOBBY) n++;
                return String.valueOf(n);
            }
            case "matches":
                return String.valueOf(plugin.matches().all().size());
            case "date":
                return date.get().format(new Date());
            case "unique_joins":
                return String.valueOf(plugin.stats().uniquePlayers());
            default:
                break;
        }
        if (key.startsWith("top_")) return top(key.substring(4));
        if (p == null) return customOrNull(null, key);
        Session s = plugin.sessions().get(p);
        switch (key) {
            case "player":
                return p.getName();
            case "prefix":
                return group(p).prefix();
            case "name_color":
                return group(p).nameColor();
            case "suffix":
                return group(p).suffix();
            case "coins", "balance":
                return plugin.wallet().format(plugin.wallet().balance(p));
            case "coins_raw":
                return String.valueOf((long) Math.floor(plugin.wallet().balance(p)));
            case "state":
                return plugin.settings().lang.format("state." + s.state().name().toLowerCase(Locale.ROOT));
            default:
                break;
        }
        if (key.startsWith("stat_")) return stat(p, key.substring(5));
        if (key.startsWith("match_") || key.startsWith("player_") || key.equals("level")) return match(p, s, key);
        if (key.startsWith("setup_")) return setup(s, key.substring(6));
        return customOrNull(p, key);
    }

    private String customOrNull(Player p, String key) {
        int us = key.indexOf('_');
        if (us > 0) {
            BiFunction<Player, String, String> f = custom.get(key.substring(0, us));
            if (f != null) return f.apply(p, key.substring(us + 1));
        }
        BiFunction<Player, String, String> f = custom.get(key);
        return f == null ? null : f.apply(p, "");
    }

    private Groups.Group group(Player p) {
        return plugin.groups().of(p);
    }

    private String stat(Player p, String id) {
        boolean formatted = id.endsWith("_formatted");
        if (formatted) id = id.substring(0, id.length() - "_formatted".length());
        StatType t = StatType.of(id);
        if (t == null) return null;
        long v = plugin.stats().get(p.getUniqueId(), t);
        return formatted ? format(t, v) : String.valueOf(v);
    }

    public String format(StatType t, long v) {
        return switch (t) {
            case BEST_TIME, LAST_TIME -> v <= 0 ? "-" : Text.millis(v);
            case TIME_PLAYED -> Text.time(v);
            default -> String.valueOf(v);
        };
    }

    /** stat_position_name / stat_position_value, stats may contain underscores. */
    private String top(String rest) {
        int last = rest.lastIndexOf('_');
        if (last < 0) return null;
        String what = rest.substring(last + 1);
        String head = rest.substring(0, last);
        int mid = head.lastIndexOf('_');
        if (mid < 0) return null;
        StatType t = StatType.of(head.substring(0, mid));
        int pos;
        try {
            pos = Integer.parseInt(head.substring(mid + 1));
        } catch (NumberFormatException ex) {
            return null;
        }
        if (t == null) return null;
        Map.Entry<String, Long> e = plugin.stats().topAt(t, pos);
        if (what.equals("name")) return e == null ? plugin.settings().lang.format("top.empty-name") : e.getKey();
        if (what.equals("value")) return e == null ? plugin.settings().lang.format("top.empty-value") : format(t, e.getValue());
        return null;
    }

    private String match(Player p, Session s, String key) {
        Match m = s.match();
        if (m == null) return key.startsWith("player_") || key.equals("level") ? "0" : "-";
        GamePlayer gp = m.player(p.getUniqueId());
        var lang = plugin.settings().lang;
        return switch (key) {
            case "match_name" -> m.name();
            case "match_owner" -> m.ownerName();
            case "match_map" -> m.arena().displayName();
            case "match_difficulty" -> lang.format("difficulty." + m.difficulty().id());
            case "match_players" -> String.valueOf(m.size());
            case "match_max" -> String.valueOf(m.maxPlayers());
            case "match_alive" -> String.valueOf(m.alive().size());
            case "match_levels" -> String.valueOf(m.arena().levelCount());
            case "match_time" -> Text.time(m.elapsedSeconds());
            case "match_time_left" -> Text.time(m.timeLeftSeconds());
            case "match_privacy" -> lang.format(m.isPublic() ? "match.public" : "match.private");
            case "match_state" -> m.state() == MatchState.STARTING
                    ? lang.format("match-state.starting", "seconds", Math.max(0, m.countdown() + 1))
                    : lang.format("match-state." + m.state().name().toLowerCase(Locale.ROOT), "current", m.size(), "max", m.maxPlayers());
            case "player_level", "level" -> String.valueOf(gp == null ? 0 : gp.level());
            case "player_totems" -> String.valueOf(m.totems(p.getUniqueId()));
            case "player_snowballs" -> String.valueOf(count(p, Material.SNOWBALL));
            case "player_hazards" -> {
                String h = gp == null ? "" : m.hazardNames(gp.level());
                yield h.isEmpty() ? lang.format("hazards.none") : h;
            }
            default -> null;
        };
    }

    private static int count(Player p, Material m) {
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == m) n += it.getAmount();
        return n;
    }

    private String setup(Session s, String key) {
        SetupSession set = s.setup();
        if (set == null) return "-";
        Level lv = set.current();
        String yes = plugin.settings().lang.format("setup.board.done"), no = plugin.settings().lang.format("setup.board.missing");
        return switch (key) {
            case "arena" -> set.arena().displayName();
            case "level" -> String.valueOf(set.levelNumber());
            case "zone" -> lv != null && lv.hasZone() ? yes : no;
            case "start" -> lv != null && lv.start() != null ? yes : no;
            case "goal" -> lv != null && lv.goal() != null ? yes : no;
            case "creature" -> lv != null && lv.creatureSpawn() != null ? yes : no;
            default -> null;
        };
    }
}
