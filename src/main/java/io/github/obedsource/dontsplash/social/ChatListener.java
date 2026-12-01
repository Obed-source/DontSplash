package io.github.obedsource.dontsplash.social;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Locale;

/**
 * Chat formats per state and separated chats: lobby players read the lobby, match players read
 * their own match (eliminated players included, with their tag).
 */
public final class ChatListener implements Listener {
    private final DontSplash plugin;

    public ChatListener(DontSplash plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent ev) {
        if (!plugin.settings().chatFeature) return;
        YamlConfiguration c = plugin.settings().chat.get();
        if (!c.getBoolean("chat.enabled", true)) return;
        Player p = ev.getPlayer();
        Session s = plugin.sessions().get(p.getUniqueId());
        if (s == null) return;
        String ctx = s.context();
        if (c.getBoolean("chat.separate", true)) {
            ev.viewers().removeIf(a -> !sameContext(a, ctx));
        }
        String key = "chat.formats." + s.state().name().toLowerCase(Locale.ROOT);
        String format = c.getString(key, c.getString("chat.formats.lobby", "%player%: %message%"));
        String raw = PlainTextComponentSerializer.plainText().serialize(ev.message());
        String perm = c.getString("chat.color-permission", "dontsplash.chat.color");
        String msg = perm != null && !perm.isBlank() && p.hasPermission(perm) ? raw : Text.escape(raw);
        // placeholders first (they may hold colours), the message last so a player can not inject them
        String filled = plugin.placeholders().apply(p, format.replace("%message%", "\u0000"));
        int at = filled.indexOf('\u0000');
        Component line;
        if (at < 0) {
            line = Text.parse(filled);
        } else {
            String before = filled.substring(0, at), after = filled.substring(at + 1);
            line = Text.parse(before + msg + after);
        }
        Component out = line;
        ev.renderer((source, displayName, message, viewer) -> out);
    }

    private boolean sameContext(Audience a, String ctx) {
        if (!(a instanceof Player o)) return true;   // console
        Session os = plugin.sessions().get(o.getUniqueId());
        if (os == null) return true;
        if (os.state() == PlayerState.SETUP && ctx.equals("lobby")) return true;   // builders still read the lobby
        return os.context().equals(ctx);
    }
}
