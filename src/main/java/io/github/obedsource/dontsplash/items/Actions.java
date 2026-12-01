package io.github.obedsource.dontsplash.items;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.SoundSpec;
import io.github.obedsource.dontsplash.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Runs item actions:
 * {@code [player] cmd}, {@code [console] cmd}, {@code [bungee] server}, {@code [message] text},
 * {@code [sound] SOUND:vol:pitch}, {@code [close]}. A line without a prefix is a player command.
 */
public final class Actions {
    public static final String BUNGEE_CHANNEL = "BungeeCord";

    private Actions() {
    }

    public static void run(DontSplash plugin, Player p, List<String> actions) {
        for (String raw : actions) {
            if (raw == null || raw.isBlank()) continue;
            String line = plugin.placeholders().apply(p, raw.trim()).replace("%player%", p.getName());
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("[player]")) {
                String cmd = strip(line.substring(8));
                Sched.entity(p, () -> p.performCommand(cmd));
            } else if (lower.startsWith("[console]")) {
                String cmd = strip(line.substring(9));
                Sched.global(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd));
            } else if (lower.startsWith("[bungee]")) {
                String server = line.substring(8).trim();
                connect(plugin, p, server.isEmpty() ? plugin.settings().bungeeLobby : server);
            } else if (lower.startsWith("[message]")) {
                p.sendMessage(Text.parse(line.substring(9).trim()));
            } else if (lower.startsWith("[sound]")) {
                SoundSpec s = SoundSpec.parse(line.substring(7).trim(), plugin.getLogger());
                Sched.entity(p, () -> s.play(p));
            } else if (lower.startsWith("[close]")) {
                Sched.entity(p, p::closeInventory);
            } else {
                String cmd = strip(line);
                Sched.entity(p, () -> p.performCommand(cmd));
            }
        }
    }

    private static String strip(String s) {
        s = s.trim();
        return s.startsWith("/") ? s.substring(1) : s;
    }

    /** Sends the player to another server of the BungeeCord / Velocity network. */
    public static void connect(DontSplash plugin, Player p, String server) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF("Connect");
            out.writeUTF(server);
            byte[] data = bytes.toByteArray();
            Sched.entity(p, () -> p.sendPluginMessage(plugin, BUNGEE_CHANNEL, data));
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not send " + p.getName() + " to " + server + ": " + ex.getMessage());
        }
    }
}
