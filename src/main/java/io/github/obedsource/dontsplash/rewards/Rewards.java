package io.github.obedsource.dontsplash.rewards;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.items.Actions;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Money (Vault) and commands for wins, played matches, play time and milestones (rewards.yml). */
public final class Rewards {
    private final DontSplash plugin;
    private final Map<UUID, Integer> playSeconds = new ConcurrentHashMap<>();
    private boolean timer;

    public Rewards(DontSplash plugin) {
        this.plugin = plugin;
    }

    public void load() {
        if (timer) return;
        timer = true;
        Sched.globalTimer(t -> {
            if (!plugin.isEnabled()) {
                t.cancel();
                return;
            }
            tickPlaytime();
        }, 20L * 60, 20L * 60);
    }

    private YamlConfiguration cfg() {
        return plugin.settings().rewards.get();
    }

    private boolean enabled() {
        return cfg().getBoolean("enabled", true);
    }

    public void win(Player p) {
        give(p, cfg().getConfigurationSection("win"));
    }

    public void played(Player p) {
        give(p, cfg().getConfigurationSection("play"));
    }

    /** After stats were recorded: milestones reached by this change. */
    public void afterStats(UUID id, Map<StatType, Long> deltas) {
        Player p = Bukkit.getPlayer(id);
        if (p == null || !enabled()) return;
        if (deltas.containsKey(StatType.WINS)) milestone(p, "wins", plugin.stats().get(id, StatType.WINS));
        if (deltas.containsKey(StatType.GAMES_PLAYED)) milestone(p, "games", plugin.stats().get(id, StatType.GAMES_PLAYED));
    }

    private void milestone(Player p, String kind, long value) {
        ConfigurationSection s = cfg().getConfigurationSection("milestones." + kind + "." + value);
        if (s != null) give(p, s);
    }

    /** Once a minute: players in a match that started get a minute; every N minutes, the reward. */
    private void tickPlaytime() {
        if (!enabled()) return;
        int every = Math.max(1, cfg().getInt("playtime.every-minutes", 30)) * 60;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Session s = plugin.sessions().get(p.getUniqueId());
            if (s == null) continue;
            boolean playing = switch (s.state()) {
                case PLAYING, SPECTATING -> true;
                default -> false;
            };
            if (!playing) continue;
            int now = playSeconds.merge(p.getUniqueId(), 60, Integer::sum);
            if (now >= every) {
                playSeconds.put(p.getUniqueId(), now - every);
                give(p, cfg().getConfigurationSection("playtime"), "minutes", every / 60);
            }
        }
    }

    public void forget(UUID id) {
        playSeconds.remove(id);
    }

    private void give(Player p, ConfigurationSection s, Object... extra) {
        if (s == null || !enabled() || !p.isOnline()) return;
        double money = s.getDouble("money", 0);
        List<String> commands = s.getStringList("commands");
        String message = s.getString("message", "");
        Sched.global(() -> {
            var wallet = plugin.wallet();
            String shown = wallet.format(money);
            boolean paid = money <= 0;
            if (money > 0 && wallet.available()) {
                paid = wallet.deposit(p, money);
                if (!paid) plugin.getLogger().warning("Could not pay " + money + " to " + p.getName());
            }
            if (!commands.isEmpty()) Actions.run(plugin, p, commands);
            if (message != null && !message.isBlank() && (paid || !message.contains("%money%"))) {
                Object[] kv = new Object[extra.length + 2];
                kv[0] = "money";
                kv[1] = shown;
                System.arraycopy(extra, 0, kv, 2, extra.length);
                String text = io.github.obedsource.dontsplash.config.Lang.fill(message, kv)
                        .replace("%prefix%", plugin.settings().lang.raw("prefix"));
                p.sendMessage(Text.parse(plugin.placeholders().apply(p, text)));
            }
        });
    }
}
