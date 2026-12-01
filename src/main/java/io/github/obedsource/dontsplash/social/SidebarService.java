package io.github.obedsource.dontsplash.social;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One scoreboard per player: the sidebar of their state (lobby, waiting, playing, spectating,
 * setup) and the glow colour teams for the cosmetics. Lines are score display names with the
 * numbers hidden, so only the lines that changed are sent. Folia has no scoreboard API: there
 * the sidebar is off and glows are white.
 */
public final class SidebarService {
    private static final String[] ENTRIES = new String[15];

    static {
        for (int i = 0; i < 15; i++) ENTRIES[i] = "§" + Integer.toHexString(i) + "§r";
    }

    private final DontSplash plugin;
    private final Map<UUID, Board> boards = new ConcurrentHashMap<>();
    private boolean timer;
    private boolean enabled, available;

    private static final class Board {
        final Scoreboard sb;
        final Objective obj;
        final String[] shown = new String[15];
        String title = "";
        int lines;

        Board(Scoreboard sb, Objective obj) {
            this.sb = sb;
            this.obj = obj;
        }
    }

    public SidebarService(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void load() {
        available = !Sched.folia();
        YamlConfiguration y = plugin.settings().scoreboards.get();
        enabled = available && plugin.settings().scoreboardFeature && y.getBoolean("enabled", true);
        if (!available && plugin.settings().scoreboardFeature) {
            plugin.getLogger().info("Folia has no scoreboard API: sidebars and glow colours are off");
        }
        if (!available) return;
        if (timer) return;
        timer = true;
        long every = Math.max(2, y.getInt("update-ticks", 10));
        Sched.globalTimer(t -> {
            if (!plugin.isEnabled()) {
                t.cancel();
                return;
            }
            for (Player p : Bukkit.getOnlinePlayers()) update(p);
        }, every, every);
    }

    public boolean available() {
        return available;
    }

    public void create(Player p) {
        if (!available) return;
        Sched.entity(p, () -> {
            Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = sb.registerNewObjective("ds_side", Criteria.DUMMY, Component.empty());
            try {
                o.numberFormat(NumberFormat.blank());
            } catch (NoSuchMethodError | UnsupportedOperationException ignored) {
                // very old builds: numbers stay visible
            }
            if (enabled) o.setDisplaySlot(DisplaySlot.SIDEBAR);
            p.setScoreboard(sb);
            boards.put(p.getUniqueId(), new Board(sb, o));
            plugin.cosmetics().refreshGlowTeams();
            update(p);
        });
    }

    public void remove(Player p) {
        boards.remove(p.getUniqueId());
        if (available && p.isOnline()) {
            try {
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            } catch (RuntimeException ignored) {
                // leaving
            }
        }
    }

    public void update(Player p) {
        if (!enabled) return;
        Board b = boards.get(p.getUniqueId());
        Session s = plugin.sessions().get(p.getUniqueId());
        if (b == null || s == null) return;
        ConfigurationSection sec = plugin.settings().scoreboards.get().getConfigurationSection(s.state().name().toLowerCase(Locale.ROOT));
        String title = sec == null ? "" : plugin.placeholders().apply(p, sec.getString("title", ""));
        List<String> raw = sec == null ? List.of() : sec.getStringList("lines");
        List<String> lines = new ArrayList<>(Math.min(15, raw.size()));
        for (int i = 0; i < raw.size() && i < 15; i++) lines.add(plugin.placeholders().apply(p, raw.get(i)));
        Sched.entity(p, () -> render(b, title, lines));
    }

    private static void render(Board b, String title, List<String> lines) {
        if (!title.equals(b.title)) {
            b.title = title;
            b.obj.displayName(Text.parse(title));
        }
        int n = lines.size();
        for (int i = 0; i < 15; i++) {
            if (i >= n) {
                if (b.shown[i] != null) {
                    b.sb.resetScores(ENTRIES[i]);
                    b.shown[i] = null;
                }
                continue;
            }
            String text = lines.get(i);
            Score sc = b.obj.getScore(ENTRIES[i]);
            if (b.shown[i] == null || b.lines != n) sc.setScore(n - i);
            if (!text.equals(b.shown[i])) {
                sc.customName(text.isEmpty() ? Component.text(" ") : Text.parse(text));
                b.shown[i] = text;
            }
        }
        b.lines = n;
    }

    /** Puts a player in a glow colour team on every board (so every viewer sees that colour). */
    public void glowTeam(String entry, NamedTextColor color) {
        if (!available) return;
        for (Map.Entry<UUID, Board> e : boards.entrySet()) {
            Player viewer = Bukkit.getPlayer(e.getKey());
            if (viewer == null) continue;
            Board b = e.getValue();
            Sched.entity(viewer, () -> {
                for (Team t : b.sb.getTeams()) if (t.getName().startsWith("ds_glow_") && t.hasEntry(entry)) t.removeEntry(entry);
                if (color == null) return;
                String name = "ds_glow_" + color.toString();
                Team t = b.sb.getTeam(name);
                if (t == null) {
                    t = b.sb.registerNewTeam(name);
                    t.color(color);
                    t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
                    t.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
                }
                t.addEntry(entry);
            });
        }
    }
}
