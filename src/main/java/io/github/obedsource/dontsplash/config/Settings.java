package io.github.obedsource.dontsplash.config;

import io.github.obedsource.dontsplash.arena.ArenaManager;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.SoundSpec;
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
    public final double gameVoidY, goalRadius, goalPassRadius;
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
    /** null = no bats. */
    public final io.github.obedsource.dontsplash.game.Bats.Spec bats;
    public final PlatformSettings platforms;
    public final BatAttackSettings batAttack;
    public final FearSettings fear;
    public final io.github.obedsource.dontsplash.game.MusicLoop.Spec music;

    /**
     * game.yml platforms: how far one platform may reach from the clicked block and how many blocks
     * it may have (setup), and the lighting loop of the true ones (matches).
     */
    public record PlatformSettings(int maxRadius, int maxBlocks, long stepMillis, long darkMillis, int lightLevel,
                                   org.bukkit.potion.PotionEffectType effect, boolean glow, org.bukkit.Color glowColor,
                                   boolean lights, boolean together, long showMillis, long hideMillis,
                                   long slowOnMillis, long slowOffMillis, int slowAmplifier) {
    }

    /** game.yml creature.fear: what a runner feels when their level's creature is close or heard them. */
    public record FearSettings(boolean enabled, double radius, int heartbeatLayers, boolean redScreen, boolean breathing,
                               boolean shake) {
    }

    /** game.yml ambience.bats.attack: now and then every bat of the match dives at the runners. */
    public record BatAttackSettings(boolean enabled, long minMillis, long maxMillis, long durationMillis, double push,
                                    int extraPerRunner) {
    }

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

    public record CreatureSettings(double wanderSpeed, double runSpeed, double acceleration, boolean waterOnly,
                                   double hearingRange, double moveNoiseDistance,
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
        goalPassRadius = Math.max(0.5, Math.min(goalRadius, g.getDouble("player.goal-pass-radius", 1.5)));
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
        boolean waterOnly = !"ground".equalsIgnoreCase(cr.getString("terrain", "water"));
        double wander = Math.max(0.01, cr.getDouble("wander-speed", 0.14));
        creature = new CreatureSettings(wander, Math.max(wander, cr.getDouble("run-speed", 2.2)),
                Math.max(0.01, cr.getDouble("acceleration", 0.4)), waterOnly,
                cr.getDouble("hearing-range", 0), Math.max(0.3, cr.getDouble("move-noise-distance", 1.5)),
                cr.getBoolean("sneaking-is-silent", false), cr.getDouble("attack-range", 6.5), cr.getInt("search-ticks", 60),
                cr.getDouble("roar-darkness-radius", 20), cr.getBoolean("screamer", false));

        hazards = new io.github.obedsource.dontsplash.game.Hazards(g.getConfigurationSection("hazards"), log);
        ambience = new io.github.obedsource.dontsplash.game.Ambience.Spec(g.getBoolean("ambience.gloom", true),
                g.getString("ambience.water-biome", "warm_ocean"));
        ConfigurationSection bs = g.getConfigurationSection("ambience.bats");
        if (bs != null && bs.getBoolean("enabled", true)) {
            int min = Math.max(1, bs.getInt("min", 1));
            bats = new io.github.obedsource.dontsplash.game.Bats.Spec(Math.max(1, bs.getInt("from-level", 1)),
                    Math.max(1000L, (long) (bs.getDouble("every-seconds", 8) * 1000)), Math.max(0, Math.min(1, bs.getDouble("chance", 0.5))),
                    min, Math.max(min, bs.getInt("max", 3)), Math.max(1, bs.getInt("max-alive", 8)),
                    Math.max(2000L, (long) (bs.getDouble("lifetime-seconds", 25) * 1000)));
        } else {
            bats = null;
        }
        ConfigurationSection mu = g.getConfigurationSection("ambience.music");
        List<io.github.obedsource.dontsplash.game.MusicLoop.Track> tracks = new ArrayList<>();
        ConfigurationSection tr = mu == null ? null : mu.getConfigurationSection("tracks");
        if (tr != null) {
            for (String k : tr.getKeys(false)) {
                double sec = tr.getDouble(k, 0);
                if (sec > 1) tracks.add(new io.github.obedsource.dontsplash.game.MusicLoop.Track(k, (long) (sec * 1000)));
            }
        }
        music = new io.github.obedsource.dontsplash.game.MusicLoop.Spec(mu == null || mu.getBoolean("enabled", true),
                (float) Math.max(0, Math.min(1, mu == null ? 1 : mu.getDouble("volume", 1.0))), List.copyOf(tracks));
        ConfigurationSection pf = g.getConfigurationSection("platforms");
        if (pf == null) pf = g.createSection("platforms");
        int radius = Math.max(1, Math.min(32, pf.getInt("max-radius", 5)));
        platforms = new PlatformSettings(radius, Math.max(1, pf.getInt("max-blocks", (radius * 2 + 1) * (radius * 2 + 1))),
                Math.max(100L, (long) (pf.getDouble("light-step-seconds", 1.0) * 1000)),
                Math.max(0L, (long) (pf.getDouble("all-dark-seconds", 2.0) * 1000)),
                Math.max(1, Math.min(15, pf.getInt("light-level", 15))),
                "blindness".equalsIgnoreCase(pf.getString("effect", "darkness"))
                        ? org.bukkit.potion.PotionEffectType.BLINDNESS : org.bukkit.potion.PotionEffectType.DARKNESS,
                pf.getBoolean("glow", true), io.github.obedsource.dontsplash.util.Items.color(pf.getString("glow-color", "#FFFFFF")),
                pf.getBoolean("lights", false), !"sequence".equalsIgnoreCase(pf.getString("glow-mode", "together")),
                Math.max(500L, (long) (pf.getDouble("glow-seconds", 5) * 1000)),
                Math.max(0L, (long) (pf.getDouble("glow-off-seconds", 10) * 1000)),
                Math.max(0L, (long) (pf.getDouble("slowness-seconds", 3) * 1000)),
                Math.max(0L, (long) (pf.getDouble("slowness-off-seconds", 3) * 1000)),
                Math.max(0, Math.min(5, pf.getInt("slowness-level", 2) - 1)));
        ConfigurationSection fs = g.getConfigurationSection("creature.fear");
        if (fs == null) fs = g.createSection("creature.fear");
        fear = new FearSettings(fs.getBoolean("enabled", true), Math.max(4, fs.getDouble("radius", 22)),
                Math.max(1, Math.min(5, fs.getInt("heartbeat-layers", 3))), fs.getBoolean("red-screen", true),
                fs.getBoolean("breathing", true), fs.getBoolean("shake", true));
        ConfigurationSection ba = g.getConfigurationSection("ambience.bats.attack");
        if (ba != null && ba.getBoolean("enabled", true)) {
            long min = Math.max(5000L, (long) (ba.getDouble("min-seconds", 40) * 1000));
            batAttack = new BatAttackSettings(true, min, Math.max(min, (long) (ba.getDouble("max-seconds", 90) * 1000)),
                    Math.max(1000L, Math.min(5000L, (long) (ba.getDouble("duration-seconds", 5) * 1000))),
                    Math.max(0, Math.min(2, ba.getDouble("push", 0.45))), Math.max(0, Math.min(6, ba.getInt("extra-bats-per-runner", 3))));
        } else {
            batAttack = new BatAttackSettings(false, 0, 0, 0, 0, 0);
        }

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
