package io.github.obedsource.dontsplash.command;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.creature.CreatureType;
import io.github.obedsource.dontsplash.game.Match;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Text;
import io.github.obedsource.nukycore.NukyCore;
import io.github.obedsource.nukycore.engine.ModelEntity;
import io.github.obedsource.nukycore.model.ModelBlueprint;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /dontsplash (alias /ds) - server owner tools.
 * <pre>
 * /ds reload | setlobby | setwaiting | build | matches | end &lt;owner&gt; | creatures
 * </pre>
 */
public final class AdminCommand implements TabExecutor {
    private final DontSplash plugin;
    /** Creatures spawned by /ds spawncreature, so they can be cleared again. */
    private final List<ModelEntity> debugCreatures = new ArrayList<>();
    /** Standalone test item-displays spawned by /ds spawncreature (the raw pack test). */
    private final List<org.bukkit.entity.Entity> debugDisplays = new ArrayList<>();

    public AdminCommand(DontSplash plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        var lang = plugin.settings().lang;
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.reload();
                plugin.settings().lang.send(sender, "admin.reloaded");
            }
            case "setlobby", "setwaiting" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "general.players-only");
                    return true;
                }
                if (sub.equals("setlobby")) plugin.settings().setLobby(p.getLocation());
                else plugin.settings().setWaitingRoom(p.getLocation());
                plugin.worldRules().apply();
                lang.send(sender, sub.equals("setlobby") ? "admin.lobby-set" : "admin.waiting-set");
            }
            case "build" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "general.players-only");
                    return true;
                }
                if (!p.hasPermission("dontsplash.bypass")) {
                    lang.send(sender, "general.no-permission");
                    return true;
                }
                Session s = plugin.sessions().get(p);
                s.bypass(!s.bypass());
                lang.send(sender, s.bypass() ? "admin.build-on" : "admin.build-off");
            }
            case "matches" -> {
                lang.send(sender, "admin.matches-header", "count", plugin.matches().all().size());
                for (Match m : plugin.matches().all()) sender.sendMessage(Text.parse("&7- &f" + m));
            }
            case "end" -> {
                Player o = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                Match m = o == null ? null : plugin.matches().of(o);
                if (m == null) lang.send(sender, "match.not-in-match");
                else {
                    plugin.matches().cancel(m);
                    lang.send(sender, "admin.ended", "match", m.name());
                }
            }
            case "hologram", "holo", "npc" -> displays(sender, sub.equals("npc"), args);
            case "spawncreature", "testcreature", "debugcreature" -> debugCreature(sender, args);
            case "coins" -> coins(sender, args);
            case "creatures" -> {
                for (Match m : plugin.matches().all()) {
                    m.creatures().forEach((lv, e) -> sender.sendMessage(Text.parse("&7" + m.name() + " &8L" + lv + " &f"
                            + plugin.creatures().getOrDefault(m.arenaData().level(lv).creatureType()).describe(e))));
                }
            }
            default -> {
                for (String line : lang.list("help.admin")) sender.sendMessage(Text.parse(line));
            }
        }
        return true;
    }

    private void displays(CommandSender sender, boolean npc, String[] args) {
        var lang = plugin.settings().lang;
        var d = plugin.displays();
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        String what = npc ? "npc" : "hologram";
        if (action.equals("list")) {
            for (String id : npc ? d.npcIds() : d.hologramIds()) {
                lang.send(sender, "admin.display-entry", "type", what, "id", id, "location", npc ? d.describeNpc(id) : d.describeHologram(id));
            }
            return;
        }
        if (args.length < 3) {
            lang.send(sender, "general.usage", "usage", "/ds " + what + " <place|remove|list> <id>");
            return;
        }
        String id = args[2];
        boolean ok;
        switch (action) {
            case "place", "move" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "general.players-only");
                    return;
                }
                ok = npc ? d.placeNpc(id, p.getLocation()) : d.placeHologram(id, p.getLocation());
                lang.send(sender, ok ? "admin.display-placed" : "admin.display-unknown", "type", what, "id", id);
                if (ok && npc) {
                    switch (d.backend()) {
                        case CITIZENS -> lang.send(sender, "admin.npc-citizens");
                        case NONE -> lang.send(sender, "admin.npc-no-backend");
                        default -> {
                        }
                    }
                }
            }
            case "remove" -> {
                ok = npc ? d.removeNpc(id) : d.removeHologram(id);
                lang.send(sender, ok ? "admin.display-removed" : "admin.display-unknown", "type", what, "id", id);
            }
            default -> lang.send(sender, "general.usage", "usage", "/ds " + what + " <place|remove|list> <id>");
        }
    }

    /**
     * /ds spawncreature [id|clear] - debug: spawns a creature PUBLIC (everyone sees it), at your
     * feet, with no arena, no match and no per-viewer filter. Isolates the visibility path from the
     * render/resource-pack path. "clear" removes the ones spawned this way.
     */
    private void debugCreature(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.settings().lang.send(sender, "general.players-only");
            return;
        }
        if (args.length > 1 && args[1].equalsIgnoreCase("clear")) {
            int n = 0;
            for (ModelEntity e : debugCreatures) {
                if (e != null && !e.isRemoved()) {
                    e.remove();
                    n++;
                }
            }
            debugCreatures.clear();
            for (org.bukkit.entity.Entity d : debugDisplays) if (d != null && d.isValid()) d.remove();
            debugDisplays.clear();
            p.sendMessage(Text.parse("&7[debug] removed &f" + n + "&7 test creature(s) and the test display"));
            return;
        }
        String id = args.length > 1 ? args[1] : "cascaron";
        CreatureType type = plugin.creatures().getOrDefault(id);
        if (type == null) {
            p.sendMessage(Text.parse("&cNo creature type is registered."));
            return;
        }
        // viewers = null -> PUBLIC: visible to everyone. If it is still invisible, the problem is the
        // render / resource pack, not the match's viewer set.
        ModelEntity e = type.spawnPreview(p.getLocation(), null);
        debugCreatures.add(e);
        // Make sure this client has the model pack, so the custom item models can actually render.
        NukyCore core = NukyCore.get();
        if (core != null) core.sendPack(p);

        ModelBlueprint bp = e.type.blueprint;
        int modelBones = 0;
        String firstKey = "-";
        for (int i = 0; i < bp.bones; i++) {
            if ((bp.flags[i] & ModelBlueprint.FLAG_MODEL) != 0) {
                if (modelBones == 0 && bp.itemModel[i] != null) firstKey = bp.itemModel[i].toString();
                modelBones++;
            }
        }
        p.sendMessage(Text.parse("&a[debug] spawned &f" + type.id() + "&a PUBLIC at your feet."));
        p.sendMessage(Text.parse("&7 carrier alive: &f" + (e.carrier() != null && e.carrier().isValid())
                + " &7| spawned: &f" + e.isSpawned()));
        p.sendMessage(Text.parse("&7 model bones: &f" + modelBones + "&7 of &f" + bp.bones
                + "&7 | item displays now: &f" + e.displayCount() + "&7 | first item_model: &f" + firstKey));

        // Raw pack test: one standalone ItemDisplay (NOT part of the model, no carrier) showing the
        // first body model, scaled up at eye level. If THIS is visible, the pack works on your client
        // and the fault is the model's rendering; if it is invisible too, the pack is not applied.
        org.bukkit.entity.ItemDisplay test = null;
        if (!"-".equals(firstKey)) {
            org.bukkit.NamespacedKey key = org.bukkit.NamespacedKey.fromString(firstKey);
            org.bukkit.Location where = p.getEyeLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(2));
            where.setPitch(0);
            final org.bukkit.NamespacedKey fkey = key;
            test = where.getWorld().spawn(where, org.bukkit.entity.ItemDisplay.class, d -> {
                org.bukkit.inventory.ItemStack st = new org.bukkit.inventory.ItemStack(org.bukkit.Material.PAPER);
                org.bukkit.inventory.meta.ItemMeta im = st.getItemMeta();
                if (fkey != null) im.setItemModel(fkey);
                st.setItemMeta(im);
                d.setItemStack(st);
                d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                d.setPersistent(false);
                d.setTransformation(new org.bukkit.util.Transformation(
                        new org.joml.Vector3f(), new org.joml.AxisAngle4f(),
                        new org.joml.Vector3f(4f, 4f, 4f), new org.joml.AxisAngle4f()));
            });
            debugDisplays.add(test);
            p.sendMessage(Text.parse("&e[debug] also spawned a BIG standalone item-display 2 blocks ahead"
                    + " using &f" + firstKey + "&e. If you see IT, the pack works."));
        }

        p.sendMessage(Text.parse("&7 Pack resent. Run &f/nukycore info&7 for live &fdisplays=&7, then tell me:"));
        p.sendMessage(Text.parse("&7 1) the standalone display ahead visible? 2) anything at your feet?"));

        // Report the body part count again a second later: 0 now AND later = never created;
        // a positive number now that drops to 0 = created then culled.
        final ModelEntity fe = e;
        p.getScheduler().runDelayed(plugin, t ->
                p.sendMessage(Text.parse("&7 [debug +1s] item displays on the model: &f" + fe.displayCount())), null, 20L);
    }

    private void coins(CommandSender sender, String[] args) {
        var lang = plugin.settings().lang;
        if (args.length < 3) {
            lang.send(sender, "general.usage", "usage", "/ds coins <give|take|set|see> <player> [amount]");
            return;
        }
        org.bukkit.OfflinePlayer t = Bukkit.getPlayerExact(args[2]);
        if (t == null) t = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (t == null) {
            lang.send(sender, "general.unknown-player", "player", args[2]);
            return;
        }
        var w = plugin.wallet();
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("see")) {
            lang.send(sender, "economy.balance-other", "player", t.getName(), "balance", w.format(w.balance(t)));
            return;
        }
        double amount;
        try {
            amount = Double.parseDouble(args.length > 3 ? args[3] : "x");
        } catch (NumberFormatException ex) {
            lang.send(sender, "general.usage", "usage", "/ds coins " + action + " <player> <amount>");
            return;
        }
        if (!Double.isFinite(amount) || amount < 0) {
            lang.send(sender, "economy.bad-amount");
            return;
        }
        boolean ok = switch (action) {
            case "give" -> w.deposit(t, amount);
            case "take" -> w.withdraw(t, amount);
            case "set" -> {
                double cur = w.balance(t);
                yield cur < amount ? w.deposit(t, amount - cur) : w.withdraw(t, cur - amount);
            }
            default -> false;
        };
        lang.send(sender, ok ? "economy.changed" : "economy.change-failed", "player", t.getName(), "balance", w.format(w.balance(t)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return GameCommand.filter(List.of("reload", "setlobby", "setwaiting", "build", "matches", "end", "creatures", "spawncreature", "hologram", "npc", "coins"), args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("spawncreature") || sub.equals("testcreature") || sub.equals("debugcreature")) {
            if (args.length == 2) {
                List<String> opts = new ArrayList<>(List.of("clear"));
                plugin.creatures().all().forEach(c -> opts.add(c.id()));
                return GameCommand.filter(opts, args[1]);
            }
            return List.of();
        }
        if (sub.equals("hologram") || sub.equals("holo") || sub.equals("npc")) {
            if (args.length == 2) return GameCommand.filter(List.of("place", "remove", "list"), args[1]);
            if (args.length == 3) return GameCommand.filter(sub.equals("npc") ? plugin.displays().npcIds() : plugin.displays().hologramIds(), args[2]);
            return List.of();
        }
        if (sub.equals("coins")) {
            if (args.length == 2) return GameCommand.filter(List.of("give", "take", "set", "see"), args[1]);
            if (args.length == 3) return GameCommand.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[2]);
            return List.of();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("end")) {
            return GameCommand.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
        }
        return List.of();
    }
}
