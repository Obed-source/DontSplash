package io.github.obedsource.dontsplash.config;

import io.github.obedsource.dontsplash.arena.ArenaManager;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.SoundSpec;
import io.github.obedsource.nukycore.engine.ModelType;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/** Every configuration file, loaded together. Re-created on /dontsplash reload. */
public final class Settings {
    public final YamlFile config, lobby, items, game, effects, chat, tablist, scoreboards, cosmetics, menus, rewards, economy, shop, holograms, npcs;
    public final Lang lang;
    private final Logger log;

    // ---------------------------------------------------------------- config.yml
    public final String serverIp;
    public final boolean joinMessages, chatFeature, tablistFeature, scoreboardFeature, joinItemsFeature, cosmeticsFeature;
    public final boolean disableWorldSaving, disablePlayerData, lockWorldRules, blockAdvancements;
    public final boolean disableNether, disableEnd, unloadDisabledWorlds;
    public final List<String> extraWorlds;
    public final int timeLimitMinutes, countdownSeconds, maxPlayersLimit, defaultMaxPlayers, requestTimeout, endDelay;
    public final boolean allowForceStart;
    public final String bungeeLobby;

    // ---------------------------------------------------------------- lobby.yml
    public final boolean ruleNoDamage, ruleNoHunger, ruleNoBreak, ruleNoPlace, ruleNoBlockInteract, ruleNoPhysical,
            ruleNoEntityInteract, ruleNoDrop, ruleNoPickup, ruleNoInventory, ruleNoSwap, ruleVoidRescue, allowBypass, opBypass;
    public final double lobbyVoidY;
    public final GameMode lobbyGameMode, opGameMode;

    // ---------------------------------------------------------------- game.yml
    public final int hearts;
    public final double gameVoidY, goalRadius;
    public final int goalCooldownSeconds;
    public final double featherForward, featherUpward;
    public final int featherCooldown;
    public final double projectileSpeed;
    public final int pushFromLevel, pushCooldown;
    public final double pushStrength, pushUpward;
    public final float spectatorFlySpeed;
    public final String defaultDifficulty;
    public final Map<String, Difficulty> difficulties = new LinkedHashMap<>();
    public final CreatureSettings creature;
    public final io.github.obedsource.dontsplash.game.Hazards hazards;
    public final io.github.obedsource.dontsplash.game.Ambience.Spec ambience;

    // ---------------------------------------------------------------- effects.yml
    private final Map<String, SoundSpec> sounds = new HashMap<>();
    private final Map<String, int[]> titles = new HashMap<>();
    public final boolean countdownChat, playerCountMessage;
    public final List<Integer> countdownAnnounce;
    public final List<Integer> timeWarnings;

    public record Difficulty(String id, Material icon, double speedFirst, double speedLast, double hearing, double killRadius) {
        /** Creature speed multiplier on a level (1-based) of an arena with {@code total} levels. */
        public double speedFor(int level, int total) {
            if (total <= 1) return speedFirst;
            double t = (level - 1) / (double) (total - 1);
            return speedFirst + (speedLast - speedFirst) * Math.max(0, Math.min(1, t));
        }
    }

    public record CreatureSettings(double wanderSpeed, double runSpeed, double acceleration, double knockbackResistance,
                                   ModelType.LayerFilter terrain, double hearingRange, double moveNoiseDistance,
                                   boolean sneakingSilent, double attackRange, int searchTicks, double darknessRadius,
                                   boolean screamer) {
    }

    public Settings(JavaPlugin plugin) {
        this.log = plugin.getLogger();
        config = new YamlFile(plugin, "config.yml", true).load();
        lobby = new YamlFile(plugin, "lobby.yml", true).load();
        items = new YamlFile(plugin, "items.yml", true)
                .freeSections("lobby.items", "waiting.items", "spectator.items").load();
        game = new YamlFile(plugin, "game.yml", true).freeSections("difficulties", "hazards.list").load();
        effects = new YamlFile(plugin, "effects.yml", true).load();
        chat = new YamlFile(plugin, "chat.yml", true).load();
        tablist = new YamlFile(plugin, "tablist.yml", true).freeSections("groups").load();
        scoreboards = new YamlFile(plugin, "scoreboards.yml", true).load();
        cosmetics = new YamlFile(plugin, "cosmetics.yml", true).freeSections("trails", "projectiles", "glows").load();
        menus = new YamlFile(plugin, "menus.yml", true).load();
        rewards = new YamlFile(plugin, "rewards.yml", true).freeSections("milestones.wins", "milestones.games").load();
        economy = new YamlFile(plugin, "economy.yml", true).load();
        shop = new YamlFile(plugin, "shop.yml", true).freeSections("items").load();
        holograms = new YamlFile(plugin, "holograms.yml", true).freeSections("holograms").load();
        npcs = new YamlFile(plugin, "npcs.yml", true).freeSections("npcs").load();

        YamlConfiguration c = config.get();
        lang = new Lang(plugin, c.getString("language", "en"));
        serverIp = c.getString("server-ip", "");
        joinMessages = c.getBoolean("features.join-messages", true);
        chatFeature = c.getBoolean("features.chat", true);
        tablistFeature = c.getBoolean("features.tablist", true);
        scoreboardFeature = c.getBoolean("features.scoreboard", true);
        joinItemsFeature = c.getBoolean("features.join-items", true);
        cosmeticsFeature = c.getBoolean("features.cosmetics", true);
        disableWorldSaving = c.getBoolean("server.disable-world-saving", true);
        disablePlayerData = c.getBoolean("server.disable-player-data-saving", true);
        lockWorldRules = c.getBoolean("server.lock-world-rules", true);
        blockAdvancements = c.getBoolean("server.block-advancements", true);
        extraWorlds = c.getStringList("server.extra-worlds");
        disableNether = c.getBoolean("server.disable-nether", true);
        disableEnd = c.getBoolean("server.disable-end", true);
        unloadDisabledWorlds = c.getBoolean("server.unload-disabled-worlds", true);
        timeLimitMinutes = Math.max(1, c.getInt("match.time-limit-minutes", 40));
        countdownSeconds = Math.max(1, c.getInt("match.countdown-seconds", 5));
        maxPlayersLimit = Math.max(1, c.getInt("match.max-players-limit", 16));
        defaultMaxPlayers = Math.max(1, Math.min(maxPlayersLimit, c.getInt("match.default-max-players", 4)));
        allowForceStart = c.getBoolean("match.allow-force-start", true);
        requestTimeout = Math.max(5, c.getInt("match.request-timeout-seconds", 60));
        endDelay = Math.max(1, c.getInt("match.end-delay-seconds", 6));
        bungeeLobby = c.getString("bungee.lobby-server", "lobby");

        YamlConfiguration l = lobby.get();
        ruleNoDamage = l.getBoolean("rules.no-damage", true);
        ruleNoHunger = l.getBoolean("rules.no-hunger", true);
        ruleNoBreak = l.getBoolean("rules.no-block-break", true);
        ruleNoPlace = l.getBoolean("rules.no-block-place", true);
        ruleNoBlockInteract = l.getBoolean("rules.no-block-interact", true);
        ruleNoPhysical = l.getBoolean("rules.no-physical-interact", true);
        ruleNoEntityInteract = l.getBoolean("rules.no-entity-interact", true);
        ruleNoDrop = l.getBoolean("rules.no-item-drop", true);
        ruleNoPickup = l.getBoolean("rules.no-item-pickup", true);
        ruleNoInventory = l.getBoolean("rules.no-inventory-move", true);
        ruleNoSwap = l.getBoolean("rules.no-swap-hands", true);
        ruleVoidRescue = l.getBoolean("rules.void-rescue", true);
        lobbyVoidY = l.getDouble("rules.void-y", -70);
        allowBypass = l.getBoolean("rules.allow-bypass", true);
        opBypass = l.getBoolean("rules.op-bypass", true);
        GameMode gm;
        try {
            gm = GameMode.valueOf(l.getString("rules.gamemode", "ADVENTURE").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            gm = GameMode.ADVENTURE;
        }
        lobbyGameMode = gm;
        GameMode og;
        try {
            og = GameMode.valueOf(l.getString("rules.op-gamemode", "SURVIVAL").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            og = GameMode.SURVIVAL;
        }
        opGameMode = og;

        YamlConfiguration g = game.get();
        hearts = Math.max(1, g.getInt("player.hearts", 1));
        gameVoidY = g.getDouble("player.void-y", -70);
        goalRadius = Math.max(1, g.getDouble("player.goal-radius", 4));
        goalCooldownSeconds = Math.max(0, g.getInt("player.goal-cooldown-seconds", 2));
        featherForward = g.getDouble("feather.forward", 1.35);
        featherUpward = g.getDouble("feather.upward", 0.75);
        featherCooldown = Math.max(0, g.getInt("feather.cooldown-ticks", 10));
        projectileSpeed = Math.max(0.2, g.getDouble("projectile.speed", 1.5));
        pushFromLevel = g.getInt("push.default-from-level", 2);
        pushStrength = g.getDouble("push.strength", 0.9);
        pushUpward = g.getDouble("push.upward", 0.35);
        pushCooldown = Math.max(0, g.getInt("push.cooldown-ticks", 8));
        spectatorFlySpeed = (float) Math.max(0.01, Math.min(1.0, g.getDouble("spectator.fly-speed", 0.12)));
        ConfigurationSection ds = g.getConfigurationSection("difficulties");
        if (ds != null) {
            for (String id : ds.getKeys(false)) {
                ConfigurationSection d = ds.getConfigurationSection(id);
                if (d == null) continue;
                difficulties.put(id.toLowerCase(Locale.ROOT), new Difficulty(id.toLowerCase(Locale.ROOT), Items.material(d.getString("icon", "YELLOW_DYE")),
                        d.getDouble("speed-first", 0.8), d.getDouble("speed-last", 1.3), Math.max(0.1, d.getDouble("hearing", 1.0)),
                        Math.max(1, d.getDouble("kill-radius", 5.0))));
            }
        }
        if (difficulties.isEmpty()) difficulties.put("normal", new Difficulty("normal", Material.YELLOW_DYE, 0.8, 1.3, 1, 5));
        String dd = g.getString("default-difficulty", "normal").toLowerCase(Locale.ROOT);
        defaultDifficulty = difficulties.containsKey(dd) ? dd : difficulties.keySet().iterator().next();
        ConfigurationSection cr = g.getConfigurationSection("creature");
        if (cr == null) cr = g.createSection("creature");
        ModelType.LayerFilter terrain = "ground".equalsIgnoreCase(cr.getString("terrain", "water"))
                ? ModelType.LayerFilter.GROUND : ModelType.LayerFilter.WATER;
        double wander = Math.max(0.01, cr.getDouble("wander-speed", 0.14));
        creature = new CreatureSettings(wander, Math.max(wander, cr.getDouble("run-speed", 2.2)),
                Math.max(0.01, cr.getDouble("acceleration", 0.4)), cr.getDouble("knockback-resistance", 0.85), terrain,
                cr.getDouble("hearing-range", 0), Math.max(0.3, cr.getDouble("move-noise-distance", 1.5)),
                cr.getBoolean("sneaking-is-silent", false), cr.getDouble("attack-range", 6.5), cr.getInt("search-ticks", 60),
                cr.getDouble("roar-darkness-radius", 20), cr.getBoolean("screamer", false));

        hazards = new io.github.obedsource.dontsplash.game.Hazards(g.getConfigurationSection("hazards"), log);
        ambience = new io.github.obedsource.dontsplash.game.Ambience.Spec(g.getBoolean("ambience.gloom", true),
                g.getString("ambience.water-biome", "warm_ocean"));

        YamlConfiguration e = effects.get();
        ConfigurationSection snd = e.getConfigurationSection("sounds");
        if (snd != null) for (String k : snd.getKeys(false)) sounds.put(k, SoundSpec.parse(snd.getString(k), log));
        ConfigurationSection tt = e.getConfigurationSection("titles");
        if (tt != null) {
            for (String k : tt.getKeys(false)) {
                ConfigurationSection t = tt.getConfigurationSection(k);
                if (t == null || !t.getBoolean("enabled", true)) continue;
                titles.put(k, new int[]{t.getInt("fade-in", 10), t.getInt("stay", 50), t.getInt("fade-out", 15)});
            }
        }
        countdownChat = e.getBoolean("countdown.chat", true);
        countdownAnnounce = e.getIntegerList("countdown.announce");
        playerCountMessage = e.getBoolean("player-count-message", true);
        timeWarnings = new ArrayList<>(e.getIntegerList("time-warnings-minutes"));
    }

    public SoundSpec sound(String key) {
        return sounds.getOrDefault(key, SoundSpec.NONE);
    }

    /** Title timings {fadeIn, stay, fadeOut} or null when that title is off. */
    public int[] title(String key) {
        return titles.get(key);
    }

    /** Lobby / waiting room gamemode for this player (OPs with bypass get their own). */
    public GameMode lobbyMode(org.bukkit.entity.Player p) {
        return opBypass && p.isOp() ? opGameMode : lobbyGameMode;
    }

    public Difficulty difficulty(String id) {
        Difficulty d = id == null ? null : difficulties.get(id.toLowerCase(Locale.ROOT));
        return d != null ? d : difficulties.get(defaultDifficulty);
    }

    // ---------------------------------------------------------------- lobby locations

    public Location lobbySpawn() {
        return ArenaManager.full(lobby.get().getString("lobby", ""));
    }

    public Location waitingRoom() {
        return ArenaManager.full(lobby.get().getString("waiting-room", ""));
    }

    public void setLobby(Location l) {
        lobby.get().set("lobby", ArenaManager.full(l));
        lobby.save();
    }

    public void setWaitingRoom(Location l) {
        lobby.get().set("waiting-room", ArenaManager.full(l));
        lobby.save();
    }

    public Logger log() {
        return log;
    }
}
