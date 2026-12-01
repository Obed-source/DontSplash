package io.github.obedsource.dontsplash.command;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.setup.SetupSession;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /arena - building maps (permission dontsplash.setup).
 * <pre>
 * /arena create &lt;id&gt; | edit &lt;id&gt;     enter setup mode
 * /arena setspawn | setgoal          (where you stand, with your facing)
 * /arena nextlevel | undo | push [on|off] | finish | cancel | tutorial
 * /arena list | info &lt;id&gt; | tp &lt;id&gt; [level] | delete &lt;id&gt;
 * /arena name &lt;id&gt; &lt;text&gt; | description &lt;id&gt; &lt;text&gt; | icon &lt;id&gt; | toggle &lt;id&gt;
 * </pre>
 */
public final class ArenaCommand implements TabExecutor {
    private final DontSplash plugin;

    public ArenaCommand(DontSplash plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        var lang = plugin.settings().lang;
        if (sub.equals("list")) {
            lang.send(sender, "arena.list-header", "count", plugin.arenas().all().size());
            for (Arena a : plugin.arenas().all()) {
                lang.send(sender, "arena.list-entry", "arena", a.id(), "name", a.displayName(), "levels", a.levelCount(),
                        "state", lang.format(a.playable() ? "arena.playable" : "arena.not-playable"));
            }
            return true;
        }
        if (!(sender instanceof Player p)) {
            lang.send(sender, "general.players-only");
            return true;
        }
        switch (sub) {
            case "create", "edit" -> {
                if (args.length < 2) {
                    Fx.msg(p, "general.usage", "usage", "/" + label + " " + sub + " <id>");
                    return true;
                }
                plugin.setup().start(p, args[1], sub.equals("edit"));
            }
            case "setspawn" -> plugin.setup().setSpawn(p);
            case "setgoal" -> plugin.setup().setGoal(p);
            case "nextlevel", "next" -> plugin.setup().nextLevel(p);
            case "undo" -> plugin.setup().undoLevel(p);
            case "push" -> plugin.setup().push(p, args.length > 1 ? args[1].equalsIgnoreCase("on") : null);
            case "finish", "save" -> plugin.setup().finish(p);
            case "cancel" -> plugin.setup().cancel(p);
            case "tutorial" -> {
                SetupSession s = plugin.setup().of(p);
                if (s == null) Fx.msg(p, "setup.not-in-setup");
                else plugin.setup().tutorial(p, s);
            }
            case "info" -> {
                Arena a = arena(p, args);
                if (a == null) return true;
                Fx.msg(p, "arena.info-header", "arena", a.id(), "name", a.displayName(), "levels", a.levelCount());
                for (Level l : a.levels()) {
                    Fx.msg(p, "arena.info-level", "level", l.number(), "creature", l.creatureType(),
                            "push", lang.format(l.push() ? "setup.tutorial.on" : "setup.tutorial.off"),
                            "zone", (int) (l.maxX() - l.minX()) + "x" + (int) (l.maxZ() - l.minZ()));
                }
            }
            case "tp" -> {
                Arena a = arena(p, args);
                if (a == null) return true;
                int lv = args.length > 2 ? parse(args[2]) : 1;
                Level l = a.level(Math.max(1, lv));
                Location to = l == null ? a.spawn() : l.start();
                if (to == null) Fx.msg(p, "arena.no-location");
                else Sched.teleport(p, to);
            }
            case "delete" -> {
                Arena a = arena(p, args);
                if (a == null) return true;
                plugin.arenas().delete(a.id());
                Fx.msg(p, "arena.deleted", "arena", a.id());
            }
            case "name", "description" -> {
                Arena a = arena(p, args);
                if (a == null) return true;
                if (args.length < 3) {
                    Fx.msg(p, "general.usage", "usage", "/" + label + " " + sub + " <id> <text>");
                    return true;
                }
                String text = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                if (sub.equals("name")) a.displayName(text);
                else a.description(text);
                plugin.arenas().save(a);
                Fx.msg(p, "arena.updated", "arena", a.id());
            }
            case "icon" -> {
                Arena a = arena(p, args);
                if (a == null) return true;
                Material m = p.getInventory().getItemInMainHand().getType();
                if (m == Material.AIR) {
                    Fx.msg(p, "arena.icon-hold");
                    return true;
                }
                a.icon(m);
                plugin.arenas().save(a);
                Fx.msg(p, "arena.updated", "arena", a.id());
            }
            case "toggle" -> {
                Arena a = arena(p, args);
                if (a == null) return true;
                a.enabled(!a.enabled());
                plugin.arenas().save(a);
                Fx.msg(p, a.enabled() ? "arena.enabled" : "arena.disabled", "arena", a.id());
            }
            default -> {
                for (String line : lang.list("help.arena")) p.sendMessage(Text.parse(line));
            }
        }
        return true;
    }

    private Arena arena(Player p, String[] args) {
        if (args.length < 2) {
            Fx.msg(p, "general.usage", "usage", "/arena " + args[0] + " <id>");
            return null;
        }
        Arena a = plugin.arenas().get(args[1]);
        if (a == null) Fx.msg(p, "setup.unknown-arena", "arena", args[1]);
        return a;
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return 1;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return GameCommand.filter(List.of("create", "edit", "setspawn", "setgoal", "nextlevel", "undo", "push", "finish", "cancel",
                    "tutorial", "list", "info", "tp", "delete", "name", "description", "icon", "toggle"), args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            List<String> out = new ArrayList<>();
            switch (sub) {
                case "edit", "info", "tp", "delete", "name", "description", "icon", "toggle" -> plugin.arenas().all().forEach(a -> out.add(a.id()));
                case "push" -> out.addAll(List.of("on", "off"));
                default -> {
                }
            }
            return GameCommand.filter(out, args[1]);
        }
        return List.of();
    }
}
