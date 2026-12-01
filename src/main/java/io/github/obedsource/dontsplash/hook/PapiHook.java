package io.github.obedsource.dontsplash.hook;

import io.github.obedsource.dontsplash.DontSplash;
import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/**
 * PlaceholderAPI, both ways:
 * <ul>
 *   <li>every DontSplash placeholder is exported as {@code %dontsplash_<name>%}
 *       (e.g. {@code %dontsplash_stat_wins%}, {@code %dontsplash_top_wins_1_name%})</li>
 *   <li>any PlaceholderAPI placeholder works in DontSplash texts (scoreboards, tab list, chat...)</li>
 * </ul>
 * Only loaded when PlaceholderAPI is installed.
 */
public final class PapiHook extends PlaceholderExpansion {
    private final DontSplash plugin;

    public PapiHook(DontSplash plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "dontsplash";
    }

    @Override
    public String getAuthor() {
        return "Obed-Source";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        Player online = player == null ? null : player.getPlayer();
        return plugin.placeholders().resolve(online, params.toLowerCase(java.util.Locale.ROOT));
    }

    /** Fills PlaceholderAPI placeholders of other plugins. */
    public static String apply(Player p, String text) {
        return PlaceholderAPI.setPlaceholders(p, text);
    }
}
