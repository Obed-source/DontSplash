package io.github.obedsource.dontsplash.game;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.ArenaInfo;
import io.github.obedsource.dontsplash.api.EndReason;
import io.github.obedsource.dontsplash.api.LeaveReason;
import io.github.obedsource.dontsplash.api.MatchSettings;
import io.github.obedsource.dontsplash.api.MatchState;
import io.github.obedsource.dontsplash.api.NoiseCause;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.api.event.CreatureAlertEvent;
import io.github.obedsource.dontsplash.api.event.MatchEndEvent;
import io.github.obedsource.dontsplash.api.event.MatchLeaveEvent;
import io.github.obedsource.dontsplash.api.event.MatchStartEvent;
import io.github.obedsource.dontsplash.api.event.PlayerCheckpointEvent;
import io.github.obedsource.dontsplash.api.event.PlayerEliminateEvent;
import io.github.obedsource.dontsplash.api.event.PlayerFinishEvent;
import io.github.obedsource.dontsplash.api.event.PlayerTotemUseEvent;
import io.github.obedsource.dontsplash.arena.Arena;
import io.github.obedsource.dontsplash.arena.Level;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.creature.CreatureHost;
import io.github.obedsource.dontsplash.creature.CreatureType;
import io.github.obedsource.dontsplash.player.Session;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Sched;
import io.github.obedsource.dontsplash.util.Text;
import io.github.obedsource.dontsplash.creature.cascaron.Cascaron;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One match: waiting room, countdown, the levels with one private creature each, and the end.
 * State changes are synchronised on the match; anything done to a player runs on that player's
 * thread (Folia) through {@link Sched}.
 */
public final class Match implements io.github.obedsource.dontsplash.api.Match {
    private final DontSplash plugin;
    private final UUID id = UUID.randomUUID();
    private final UUID owner;
    private final String ownerName;
    private final Arena arena;
    private final MatchSettings settings;
    private final Settings.Difficulty difficulty;
    private volatile MatchState state = MatchState.WAITING;
    private final Map<UUID, GamePlayer> players = new LinkedHashMap<>();
    private final Set<UUID> winners = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> requests = new ConcurrentHashMap<>();
    private final Set<UUID> accepted = ConcurrentHashMap.newKeySet();
    private final Map<Integer, Cascaron> creatures = new ConcurrentHashMap<>();
    private final Set<Integer> spawning = ConcurrentHashMap.newKeySet();
    private final Set<Entity> projectiles = ConcurrentHashMap.newKeySet();
    private final Set<Integer> warned = new HashSet<>();
    private volatile long startedAt;
    private int countdown = -1;
    private boolean forced;
    private volatile boolean ended;
    private ScheduledTask ticker, hazardTicker;
    /** Random hazards per level, rolled when the match starts. */
    private volatile Map<Integer, List<Hazards.Hazard>> hazards = Map.of();
    private int hazardTicks;
    /** Lingering damage clouds on the level zones (null = off). */
    private volatile ToxicClouds toxic;
    private volatile Bats bats;
    private volatile PlatformLights lights;
    private final Fear fear;
    /** Runners who got the steady darkness of a platform level (taken off when they leave it). */
    private final Set<UUID> darkened = ConcurrentHashMap.newKeySet();

    Match(DontSplash plugin, Player owner, Arena arena, MatchSettings settings) {
        this.plugin = plugin;
        this.fear = new Fear(plugin.settings().fear, pl -> plugin.ambience().gloom(pl), pl -> plugin.ambience().clear(pl));
        this.owner = owner.getUniqueId();
        this.ownerName = owner.getName();
        this.arena = arena;
        this.settings = settings;
        this.difficulty = plugin.settings().difficulty(settings.difficulty());
    }

    void open() {
        ticker = Sched.globalTimer(t -> tick(), 20L, 20L);
    }

    // ================================================================== API view

    @Override
    public UUID id() {
        return id;
    }

    @Override
    public UUID owner() {
        return owner;
    }

    @Override
    public String ownerName() {
        return ownerName;
    }

    @Override
    public String name() {
        return plugin.settings().lang.format("match.name", "owner", ownerName);
    }

    @Override
    public ArenaInfo arena() {
        return arena;
    }

    public Arena arenaData() {
        return arena;
    }

    @Override
    public MatchSettings settings() {
        return settings;
    }

    public Settings.Difficulty difficulty() {
        return difficulty;
    }

    @Override
    public MatchState state() {
        return state;
    }

    @Override
    public synchronized Set<UUID> players() {
        return Set.copyOf(players.keySet());
    }

    @Override
    public synchronized Set<UUID> alive() {
        Set<UUID> out = new HashSet<>();
        for (GamePlayer gp : players.values()) if (running(gp)) out.add(gp.id);
        return out;
    }

    @Override
    public Set<UUID> winners() {
        return Set.copyOf(winners);
    }

    @Override
    public int maxPlayers() {
        return settings.maxPlayers();
    }

    @Override
    public synchronized int level(UUID player) {
        GamePlayer gp = players.get(player);
        return gp == null || !running(gp) ? 0 : gp.level;
    }

    @Override
    public int totems(UUID player) {
        Player p = Bukkit.getPlayer(player);
        if (p == null) return 0;
        int n = 0;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == Material.TOTEM_OF_UNDYING) n += it.getAmount();
        return n;
    }

    @Override
    public long elapsedSeconds() {
        return startedAt == 0 ? 0 : (System.currentTimeMillis() - startedAt) / 1000;
    }

    public long timeLeftSeconds() {
        return startedAt == 0 ? plugin.settings().timeLimitMinutes * 60L
                : Math.max(0, plugin.settings().timeLimitMinutes * 60L - elapsedSeconds());
    }

    @Override
    public boolean isPublic() {
        return settings.publicMatch();
    }

    public synchronized int size() {
        return players.size();
    }

    public synchronized boolean has(UUID id) {
        return players.containsKey(id);
    }

    public synchronized GamePlayer player(UUID id) {
        return players.get(id);
    }

    public int countdown() {
        return countdown;
    }

    public boolean joinable() {
        return state == MatchState.WAITING && size() < settings.maxPlayers() && !ended;
    }

    private static boolean running(GamePlayer gp) {
        return gp.alive && !gp.finished;
    }

    /** Online players of the match (running and spectating). */
    public synchronized List<Player> online() {
        List<Player> out = new ArrayList<>(players.size());
        for (UUID u : players.keySet()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) out.add(p);
        }
        return out;
    }

    public List<Player> onlineRunning() {
        List<Player> out = new ArrayList<>();
        synchronized (this) {
            for (GamePlayer gp : players.values()) {
                if (!running(gp)) continue;
                Player p = Bukkit.getPlayer(gp.id);
                if (p != null) out.add(p);
            }
        }
        out.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    // ================================================================== joining / leaving

    /** Adds a player (checks are done by the manager). */
    void add(Player p) {
        synchronized (this) {
            players.put(p.getUniqueId(), new GamePlayer(p.getUniqueId(), p.getName()));
            requests.remove(p.getUniqueId());
            accepted.remove(p.getUniqueId());
        }
        Session s = plugin.sessions().get(p);
        s.match(this);
        s.state(PlayerState.WAITING);
        boolean isOwner = p.getUniqueId().equals(owner);
        Sched.entity(p, () -> {
            plugin.lobby().resetPlayer(p, plugin.settings().lobbyMode(p));
            plugin.lobby().applyFlight(p);
            plugin.items().giveWaiting(p, isOwner);
            plugin.cosmetics().apply(p);
            Sched.teleport(p, plugin.settings().waitingRoom()).thenRun(() -> {
                plugin.lobby().applyFlight(p);
                plugin.visibility().refresh(p);
            });
        });
        plugin.visibility().refresh(p);
        if (isOwner) {
            Fx.title(p, "match-create", "match", name(), "map", arena.displayName());
            Fx.sound(p, "match-create");
        } else {
            Fx.title(p, "match-join", "match", name(), "map", arena.displayName(), "owner", ownerName);
            Fx.sound(p, "match-join");
        }
        announceCount("match.player-joined", p.getName(), "player-count");
        if (size() >= settings.maxPlayers()) startCountdown(false);
    }

    private void announceCount(String key, String who, String soundKey) {
        if (!plugin.settings().playerCountMessage) return;
        int n = size();
        for (Player m : online()) {
            Fx.msg(m, key, "player", who, "current", n, "max", settings.maxPlayers());
            Fx.sound(m, soundKey);
        }
    }

    /**
     * Takes a player out of the match.
     *
     * @param toLobby send them to the lobby (false when they quit the server)
     */
    public void remove(Player p, LeaveReason reason, boolean toLobby) {
        GamePlayer gp;
        MatchState st;
        synchronized (this) {
            gp = players.remove(p.getUniqueId());
            st = state;
        }
        if (gp == null) return;
        boolean leftEarly = st == MatchState.PLAYING && running(gp) && reason != LeaveReason.MATCH_END;
        if (leftEarly) {
            gp.add(StatType.LOSSES, 1);
            gp.set(StatType.WIN_STREAK, -1);
        }
        boolean played = gp.playingSince > 0 || gp.finished || !gp.alive;
        clearHazards(p);
        if (lights != null) lights.forget(p);
        fear.reset(p);
        saveStats(gp);
        if (played && !leftEarly && startedAt > 0 && p.isOnline()) plugin.rewards().played(p);
        for (Cascaron e : creatures.values()) {
            if (e.carrier() != null) Sched.entity(e.carrier(), () -> e.removeViewer(p));
            else e.removeViewer(p);
        }
        for (Entity pr : projectiles) if (pr.isValid()) Sched.entity(p, () -> p.hideEntity(plugin, pr));
        Sched.entity(p, () -> {
            if (p.getVehicle() != null) p.leaveVehicle();
            plugin.masks().take(p);
        });
        Session s = plugin.sessions().get(p.getUniqueId());
        if (s != null && s.match() == this) {
            s.match(null);
            s.state(PlayerState.LOBBY);
        }
        if (toLobby && p.isOnline()) plugin.lobby().send(p, false);
        new MatchLeaveEvent(p, this, reason).call();
        if (reason == LeaveReason.MATCH_END) return;

        if (st == MatchState.WAITING || st == MatchState.STARTING) {
            if (p.getUniqueId().equals(owner)) {
                for (Player m : online()) Fx.msg(m, "match.owner-left");
                end(EndReason.CANCELLED);
                return;
            }
            announceCount("match.player-left", p.getName(), "player-leave");
            synchronized (this) {
                if (state == MatchState.STARTING && !forced && players.size() < settings.maxPlayers()) {
                    state = MatchState.WAITING;
                    countdown = -1;
                    for (Player m : online()) Fx.msg(m, "match.countdown-stopped");
                }
            }
        } else if (st == MatchState.PLAYING) {
            for (Player m : online()) Fx.msg(m, "match.player-left-game", "player", p.getName());
        }
        if (size() == 0) end(EndReason.EMPTY);
        else checkEnd();
    }

    // ================================================================== requests (private matches)

    boolean request(Player p) {
        if (requests.containsKey(p.getUniqueId())) return false;
        requests.put(p.getUniqueId(), System.currentTimeMillis() + plugin.settings().requestTimeout * 1000L);
        Player o = Bukkit.getPlayer(owner);
        if (o != null) {
            var lang = plugin.settings().lang;
            Component accept = Text.parse(lang.format("match.request.accept-button"))
                    .clickEvent(ClickEvent.runCommand("/game accept " + p.getName()))
                    .hoverEvent(HoverEvent.showText(Text.parse(lang.format("match.request.accept-hover", "player", p.getName()))));
            Component deny = Text.parse(lang.format("match.request.deny-button"))
                    .clickEvent(ClickEvent.runCommand("/game deny " + p.getName()))
                    .hoverEvent(HoverEvent.showText(Text.parse(lang.format("match.request.deny-hover", "player", p.getName()))));
            Component line = Text.parse(lang.format("match.request.received", "player", p.getName()))
                    .append(Component.space()).append(accept).append(Component.space()).append(deny);
            Sched.entity(o, () -> o.sendMessage(line));
            Fx.sound(o, "join-request");
        }
        return true;
    }

    boolean hasRequest(UUID id) {
        Long until = requests.get(id);
        return until != null && until > System.currentTimeMillis();
    }

    void dropRequest(UUID id) {
        requests.remove(id);
        accepted.remove(id);
    }

    void accept(UUID id) {
        accepted.add(id);
    }

    boolean isAccepted(UUID id) {
        return accepted.contains(id);
    }

    /** Players waiting for the owner's answer. */
    public Set<UUID> pendingRequests() {
        return Set.copyOf(requests.keySet());
    }

    // ================================================================== ticking

    private void tick() {
        if (ended) {
            if (ticker != null) ticker.cancel();
            return;
        }
        long now = System.currentTimeMillis();
        requests.entrySet().removeIf(e -> {
            if (e.getValue() >= now) return false;
            accepted.remove(e.getKey());
            Player r = Bukkit.getPlayer(e.getKey());
            if (r != null) Fx.msg(r, "match.request.expired", "match", name());
            return true;
        });
        switch (state) {
            case STARTING -> countdownTick();
            case PLAYING -> playingTick();
            default -> {
            }
        }
    }

    public synchronized boolean startCountdown(boolean force) {
        if (state != MatchState.WAITING || ended) return false;
        forced = force;
        state = MatchState.STARTING;
        countdown = plugin.settings().countdownSeconds;
        countdownTick();
        return true;
    }

    private void countdownTick() {
        int c;
        synchronized (this) {
            c = countdown--;
        }
        if (c <= 0) {
            begin();
            return;
        }
        Settings s = plugin.settings();
        int total = s.countdownSeconds;
        float pitch = 0.8f + 1.2f * (1f - (c - 1) / (float) Math.max(1, total));
        for (Player m : online()) {
            Fx.title(m, "countdown", "seconds", c);
            Fx.sound(m, "countdown", Math.min(2f, pitch));
            if (s.countdownChat && (s.countdownAnnounce.isEmpty() || s.countdownAnnounce.contains(c))) {
                Fx.msg(m, "match.countdown", "seconds", c);
            }
        }
    }

    private void begin() {
        if (!new MatchStartEvent(this).call()) {
            synchronized (this) {
                state = MatchState.WAITING;
                countdown = -1;
            }
            return;
        }
        if (!arena.playable()) {
            for (Player m : online()) Fx.msg(m, "match.arena-broken");
            end(EndReason.CANCELLED);
            return;
        }
        List<Player> list;
        synchronized (this) {
            state = MatchState.PLAYING;
            startedAt = System.currentTimeMillis();
            for (GamePlayer gp : players.values()) {
                gp.level = 1;
                gp.playingSince = startedAt;
                gp.add(StatType.GAMES_PLAYED, 1);
            }
            list = online();
        }
        hazards = plugin.settings().hazards.roll(arena.levelCount());
        ToxicHost host = new ToxicHost();
        if (plugin.settings().hazards.toxic != null) toxic = new ToxicClouds(plugin.settings().hazards.toxic, host);
        if (plugin.settings().bats != null) bats = new Bats(plugin.settings().bats, plugin.settings().batAttack, arena, host::runners, host::audience);
        PlatformLights pl = new PlatformLights(plugin.settings().platforms, arena, host::runners);
        if (pl.any()) lights = pl;
        hazardTicker = Sched.globalTimer(t -> hazardTick(), 5L, 5L);
        plugin.ambience().paint(arena);
        Location spawn = arena.spawn();
        for (Player p : list) {
            Session s = plugin.sessions().get(p);
            s.state(PlayerState.PLAYING);
            Sched.entity(p, () -> {
                preparePlaying(p);
                Sched.teleport(p, spawn).thenRun(() -> {
                    Fx.title(p, "arena-enter", "map", arena.displayName(), "levels", arena.levelCount());
                    Fx.sound(p, "match-start");
                    plugin.visibility().refresh(p);
                });
            });
            Fx.msg(p, "match.started", "map", arena.displayName(), "levels", arena.levelCount(),
                    "minutes", plugin.settings().timeLimitMinutes);
        }
        spawnCreature(1);
    }

    /** Fog always, darkness, blindness... on the runners of each level that rolled them, toxic clouds (every 5 ticks). */
    private void hazardTick() {
        if (ended || state != MatchState.PLAYING) {
            if (hazardTicker != null && ended) hazardTicker.cancel();
            return;
        }
        Map<Integer, List<Hazards.Hazard>> hz = hazards;
        Hazards cfg = plugin.settings().hazards;
        boolean refresh = (hazardTicks++ % 4) == 0;
        List<GamePlayer> run = new ArrayList<>();
        synchronized (this) {
            for (GamePlayer gp : players.values()) if (running(gp)) run.add(gp);
        }
        long elapsed = System.currentTimeMillis() - startedAt;
        // the goal counts by passing it (walking, swimming or jumping over it); the plate is decoration
        for (GamePlayer gp : run) {
            Player p = Bukkit.getPlayer(gp.id);
            if (p != null) Sched.entity(p, () -> {
                if (passedGoal(p)) reachGoal(p);
            });
        }
        ToxicClouds tc = toxic;
        if (tc != null) tc.tick(elapsed);
        Bats bt = bats;
        if (bt != null) bt.tick(elapsed);
        PlatformLights pl = lights;
        if (pl != null) pl.tick(elapsed);
        fear.tick(new ToxicHost().runners(), creatures::get);
        for (GamePlayer gp : run) {
            int level = gp.level;
            // a level with platforms: steady darkness (the lights stand out) instead of the list hazards
            boolean dark = platformLevel(level);
            List<Hazards.Hazard> list = dark ? List.of() : hz.getOrDefault(level, List.of());
            boolean foggy = cfg.fog != null && level >= cfg.fogFromLevel;
            boolean undark = !dark && darkened.contains(gp.id);
            if (list.isEmpty() && !foggy && !dark && !undark) continue;
            Player p = Bukkit.getPlayer(gp.id);
            if (p == null) continue;
            Sched.entity(p, () -> {
                // still running that same level? (it may have changed, become a spectator or left meanwhile)
                Session s = plugin.sessions().get(p.getUniqueId());
                if (ended || !running(gp) || gp.level != level || s == null || s.state() != PlayerState.PLAYING || s.match() != this) return;
                var ps = plugin.settings().platforms;
                if (undark && darkened.remove(gp.id)) {
                    p.removePotionEffect(ps.effect());
                    removePlatformSlowness(p, ps.slowAmplifier());
                }
                if (dark) {
                    PotionEffect cur = p.getPotionEffect(ps.effect());
                    if (cur == null || cur.getDuration() < 60) {
                        p.addPotionEffect(new PotionEffect(ps.effect(), 140, 0, false, false, false));
                    }
                    // slowness that comes and goes, always (slowness-seconds on, slowness-off-seconds off)
                    long cycle = ps.slowOnMillis() + ps.slowOffMillis();
                    boolean slow = ps.slowOnMillis() > 0 && (cycle == ps.slowOnMillis() || elapsed % cycle < ps.slowOnMillis());
                    if (slow) {
                        PotionEffect sc = p.getPotionEffect(PotionEffectType.SLOWNESS);
                        if (sc == null || (sc.getAmplifier() == ps.slowAmplifier() && sc.getDuration() < 20)) {
                            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, ps.slowAmplifier(), false, false, false));
                        }
                    } else {
                        removePlatformSlowness(p, ps.slowAmplifier());
                    }
                    darkened.add(gp.id);
                }
                if (foggy) plugin.fogs().update(p, cfg.fog);
                for (Hazards.Hazard h : list) h.apply(p, refresh, elapsed);
            });
        }
    }

    /** Takes off only the platform slowness (never the grab's, which is much stronger). */
    private static void removePlatformSlowness(Player p, int amplifier) {
        PotionEffect sc = p.getPotionEffect(PotionEffectType.SLOWNESS);
        if (sc != null && sc.getAmplifier() == amplifier) p.removePotionEffect(PotionEffectType.SLOWNESS);
    }

    /** A level with true or false platforms (lit platforms mode). */
    private boolean platformLevel(int level) {
        Level l = arena.level(level);
        return l != null && l.hasPlatforms();
    }

    /** Names of the hazards of a level ("" when it has none; a platform level only has darkness). */
    public String hazardNames(int level) {
        if (platformLevel(level)) return "";
        List<Hazards.Hazard> list = hazards.getOrDefault(level, List.of());
        List<String> names = new ArrayList<>();
        for (Hazards.Hazard h : list) names.add(plugin.settings().lang.format("hazards." + h.id()));
        return String.join(plugin.settings().lang.format("hazards.separator"), names);
    }

    /** Takes every hazard effect off a player (level change, spectator, lobby). */
    public void clearHazards(Player p) {
        Map<Integer, List<Hazards.Hazard>> hz = hazards;
        boolean wasDark = darkened.remove(p.getUniqueId());
        Sched.entity(p, () -> {
            for (List<Hazards.Hazard> list : hz.values()) for (Hazards.Hazard h : list) h.clear(p);
            Hazards.heavy(p, false);
            if (wasDark) {
                p.removePotionEffect(plugin.settings().platforms.effect());
                removePlatformSlowness(p, plugin.settings().platforms.slowAmplifier());
            }
        });
    }

    private void announceHazards(Player p, int level) {
        String names = hazardNames(level);
        if (!names.isEmpty()) Fx.msg(p, "match.hazards", "hazards", names, "level", level);
    }

    /** Arena loadout: 1 heart, game items, no flight. On the player's thread. */
    private void preparePlaying(Player p) {
        plugin.lobby().resetPlayer(p, GameMode.ADVENTURE);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) max.setBaseValue(plugin.settings().hearts * 2.0);
        p.setHealth(plugin.settings().hearts * 2.0);
        plugin.items().giveGame(p);
        plugin.shop().handOut(p);
        plugin.cosmetics().apply(p);
        plugin.ambience().gloom(p);
    }

    private void playingTick() {
        long left = timeLeftSeconds();
        if (left <= 0) {
            for (Player m : online()) Fx.msg(m, "match.time-up");
            end(EndReason.TIME_LIMIT);
            return;
        }
        for (int minutes : plugin.settings().timeWarnings) {
            if (left == minutes * 60L && warned.add(minutes)) {
                for (Player m : online()) {
                    Fx.msg(m, "match.time-warning", "minutes", minutes);
                    Fx.sound(m, "time-warning");
                }
            }
        }
        // creatures removed by something else (chunk trouble, a plugin killing entities) come back
        for (Map.Entry<Integer, Cascaron> e : creatures.entrySet()) {
            if (e.getValue().isRemoved()) {
                creatures.remove(e.getKey());
                spawnCreature(e.getKey());
            }
        }
    }

    // ================================================================== levels

    /** A goal plate under the player: checks it is their level's goal, then moves them on. */
    public void reachGoal(Player p) {
        GamePlayer gp = player(p.getUniqueId());
        if (gp == null || state != MatchState.PLAYING || !running(gp)) return;
        Session s = plugin.sessions().get(p);
        long now = System.currentTimeMillis();
        if (now - s.lastGoal < plugin.settings().goalCooldownSeconds * 1000L) return;
        Level lv = arena.level(gp.level);
        if (lv == null || lv.goal() == null) return;
        Location g = lv.goal();
        if (g.getWorld() != p.getWorld() || g.distance(p.getLocation()) > plugin.settings().goalRadius) return;
        s.lastGoal = now;
        int from = gp.level;
        boolean last = from >= arena.levelCount();
        if (!new PlayerCheckpointEvent(p, this, from, last ? from : from + 1).call()) return;
        gp.add(StatType.LEVELS_COMPLETED, 1);
        if (last) {
            finish(p, gp);
            return;
        }
        gp.level = from + 1;
        Fx.title(p, "checkpoint", "level", gp.level, "levels", arena.levelCount());
        Fx.sound(p, "checkpoint");
        for (Player m : online()) {
            if (m != p) Fx.msg(m, "match.player-level", "player", p.getName(), "level", gp.level, "levels", arena.levelCount());
        }
        Fx.msg(p, "match.level-reached", "level", gp.level, "levels", arena.levelCount());
        List<Hazards.Hazard> before = hazards.getOrDefault(from, List.of());
        List<Hazards.Hazard> next = platformLevel(gp.level) ? List.of() : hazards.getOrDefault(gp.level, List.of());
        Sched.entity(p, () -> {
            for (Hazards.Hazard h : before) if (!next.contains(h)) h.clear(p);
        });
        announceHazards(p, gp.level);
        spawnCreature(gp.level);
    }

    /**
     * The player is over their level's goal: within goal-pass-radius of it sideways and at most a
     * jump above it (or a little below, wading). No plate needed.
     */
    private boolean passedGoal(Player p) {
        if (!nearGoal(p)) return false;
        GamePlayer gp = player(p.getUniqueId());
        Level lv = gp == null ? null : arena.level(gp.level);
        Location g = lv == null ? null : lv.goal();
        if (g == null) return false;
        Location at = p.getLocation();
        double dx = at.getX() - g.getX(), dz = at.getZ() - g.getZ(), dy = at.getY() - g.getY();
        double r = plugin.settings().goalPassRadius;
        return dx * dx + dz * dz <= r * r && dy >= -1.0 && dy <= 3.0;
    }

    /** True when the player stands close enough to their level's goal (cheap check before the console command). */
    public boolean nearGoal(Player p) {
        GamePlayer gp = player(p.getUniqueId());
        if (gp == null || state != MatchState.PLAYING || !running(gp)) return false;
        Level lv = arena.level(gp.level);
        Location g = lv == null ? null : lv.goal();
        if (g == null || g.getWorld() != p.getWorld()) return false;
        long now = System.currentTimeMillis();
        Session s = plugin.sessions().get(p);
        return now - s.lastGoal >= plugin.settings().goalCooldownSeconds * 1000L
                && g.distanceSquared(p.getLocation()) <= plugin.settings().goalRadius * plugin.settings().goalRadius;
    }

    /** Back to the start of the current level (void, totem, cancelled elimination). */
    public void toCheckpoint(Player p) {
        GamePlayer gp = player(p.getUniqueId());
        if (gp == null || gp.level <= 0) return;
        Level lv = arena.level(gp.level);
        if (lv == null) return;
        Sched.entity(p, () -> {
            p.setFallDistance(0);
            p.setVelocity(new org.bukkit.util.Vector());
            p.setFireTicks(0);
            Sched.teleport(p, lv.start());
        });
    }

    private void finish(Player p, GamePlayer gp) {
        long time = System.currentTimeMillis() - startedAt;
        boolean end;
        synchronized (this) {
            gp.finished = true;
            gp.finishMillis = time;
            winners.add(p.getUniqueId());
            end = !settings.multipleWinners();
        }
        gp.add(StatType.WINS, 1);
        gp.add(StatType.WIN_STREAK, 1);
        gp.set(StatType.BEST_TIME, time);
        gp.set(StatType.LAST_TIME, time);
        new PlayerFinishEvent(p, this, time).call();
        plugin.rewards().win(p);
        Fx.title(p, "win", "time", Text.millis(time));
        Fx.sound(p, "win");
        for (Player m : online()) Fx.msg(m, "match.player-finished", "player", p.getName(), "time", Text.millis(time));
        plugin.sessions().get(p).state(PlayerState.SPECTATING);
        becomeSpectator(p);
        if (end) {
            // only one winner: everybody still running loses
            synchronized (this) {
                for (GamePlayer o : players.values()) {
                    if (!running(o)) continue;
                    o.alive = false;
                    o.add(StatType.LOSSES, 1);
                    o.set(StatType.WIN_STREAK, -1);
                    Player op = Bukkit.getPlayer(o.id);
                    if (op != null) {
                        Fx.title(op, "lose", "winner", p.getName());
                        Fx.sound(op, "lose");
                    }
                }
            }
            end(EndReason.FINISHED);
        } else {
            checkEnd();
        }
    }

    // ================================================================== the creature

    /** Totem in a hand: back to the checkpoint. Otherwise out. Returns true when the player is out. */
    boolean strike(Player p) {
        GamePlayer gp = player(p.getUniqueId());
        if (gp == null || !running(gp) || state != MatchState.PLAYING) return false;
        PlayerInventory inv = p.getInventory();
        boolean main = inv.getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING;
        boolean off = inv.getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
        if ((main || off) && new PlayerTotemUseEvent(p, this, gp.level).call()) {
            ItemStack it = off ? inv.getItemInOffHand() : inv.getItemInMainHand();
            it.setAmount(it.getAmount() - 1);
            if (off) inv.setItemInOffHand(it.getAmount() <= 0 ? null : it);
            else inv.setItemInMainHand(it.getAmount() <= 0 ? null : it);
            gp.add(StatType.TOTEMS_USED, 1);
            p.removePotionEffect(PotionEffectType.DARKNESS);
            toCheckpoint(p);
            Fx.title(p, "totem", "totems", totems(p.getUniqueId()));
            Fx.sound(p, "totem");
            Fx.msg(p, "match.totem-used", "totems", totems(p.getUniqueId()));
            return false;
        }
        if (!new PlayerEliminateEvent(p, this, gp.level).call()) {
            toCheckpoint(p);
            return false;
        }
        eliminate(p, gp);
        return true;
    }

    private void eliminate(Player p, GamePlayer gp) {
        synchronized (this) {
            gp.alive = false;
        }
        gp.add(StatType.ELIMINATIONS, 1);
        gp.add(StatType.LOSSES, 1);
        gp.set(StatType.WIN_STREAK, -1);
        Fx.title(p, "lose", "level", gp.level);
        Fx.sound(p, "eliminated");
        for (Player m : online()) Fx.msg(m, "match.player-eliminated", "player", p.getName(), "level", gp.level);
        plugin.sessions().get(p).state(PlayerState.SPECTATING);
        becomeSpectator(p);
        checkEnd();
    }

    /** Spawns the creature of a level the first time somebody gets there. */
    private void spawnCreature(int level) {
        if (creatures.containsKey(level) || ended || !spawning.add(level)) return;
        Level lv = arena.level(level);
        if (lv == null || lv.creatureSpawn() == null) return;
        CreatureType type = plugin.creatures().getOrDefault(lv.creatureType());
        if (type == null) {
            spawning.remove(level);
            return;
        }
        Location at = lv.creatureSpawn();
        Set<UUID> viewers = players();
        Sched.at(at, () -> {
            spawning.remove(level);
            if (ended) return;
            Cascaron e = type.spawnHunter(at, new LevelHost(level), viewers);
            creatures.put(level, e);
            // anybody who joined the viewers set meanwhile
            for (Player p : online()) if (!e.canSee(p)) e.addViewer(p);
        });
    }

    public Cascaron creature(int level) {
        return creatures.get(level);
    }

    public Map<Integer, Cascaron> creatures() {
        return Map.copyOf(creatures);
    }

    public boolean isCreature(Entity e) {
        for (Cascaron m : creatures.values()) if (m != null && m.owns(e)) return true;
        return false;
    }

    /**
     * A noise: the creature of the level whose zone holds it runs there (projectiles), or the
     * creature of the source player's own level (splashes, swimming) when the noise is inside its zone.
     */
    public boolean noise(Location at, NoiseCause cause, Player source, boolean big) {
        if (state != MatchState.PLAYING || ended) return false;
        int level = 0;
        if (source != null && (cause == NoiseCause.SPLASH || cause == NoiseCause.SWIM)) {
            GamePlayer gp = player(source.getUniqueId());
            if (gp == null || !running(gp)) return false;
            Level lv = arena.level(gp.level);
            if (lv != null && lv.inZone(at)) level = gp.level;
        } else {
            for (Level lv : arena.levels()) {
                if (lv.inZone(at)) {
                    level = lv.number();
                    break;
                }
            }
        }
        noiseEffect(at.getBlock(), big);
        if (level == 0) return false;
        Cascaron e = creatures.get(level);
        if (e == null || e.isRemoved() || e.world() != at.getWorld()) return false;
        // hearing-range 0 (default): it hears every noise of its zone, however far
        double range = plugin.settings().creature.hearingRange() * difficulty.hearing();
        if (range > 0 && e.location().distanceSquared(at) > range * range) return false;
        if (!new CreatureAlertEvent(this, level, at, cause, source).call()) return false;
        CreatureType type = plugin.creatures().getOrDefault(arena.level(level).creatureType());
        Location copy = at.clone();
        Sched.entity(e.carrier(), () -> type.hear(e, copy));
        if (source != null) fear.alert(source);
        return true;
    }

    /** The splash (or thud) of a noise, for this match only. */
    private void noiseEffect(Block cell, boolean big) {
        List<Player> audience = online();
        Location c = cell.getLocation().add(0.5, 0.5, 0.5);
        Material t = cell.getType();
        boolean water = t == Material.WATER || cell.getRelative(0, -1, 0).getType() == Material.WATER;
        if (!water) return;
        Block top = t == Material.WATER ? cell : cell.getRelative(0, -1, 0);
        while (top.getRelative(0, 1, 0).getType() == Material.WATER && top.getY() - cell.getY() < 8) top = top.getRelative(0, 1, 0);
        Location surf = top.getLocation().add(0.5, 1.0, 0.5);
        for (Player p : audience) {
            if (p.getWorld() != c.getWorld() || p.getLocation().distanceSquared(c) > 64 * 64) continue;
            if (big) {
                p.spawnParticle(Particle.SPLASH, surf, 90, 0.45, 0.15, 0.45, 0.25);
                p.spawnParticle(Particle.BUBBLE, c, 25, 0.3, 0.3, 0.3, 0.05);
                p.playSound(surf, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.AMBIENT, 1.6f, 0.9f);
                p.playSound(surf, Sound.ENTITY_GENERIC_SPLASH, SoundCategory.AMBIENT, 1.2f, 0.7f);
            } else {
                p.spawnParticle(Particle.SPLASH, surf, 30, 0.35, 0.05, 0.35, 0.12);
                p.playSound(surf, Sound.ENTITY_GENERIC_SPLASH, SoundCategory.AMBIENT, 0.7f, 1.1f);
            }
        }
    }

    /** What the toxic clouds know about this match. */
    private final class ToxicHost implements ToxicClouds.Host {
        @Override
        public Arena arena() {
            return arena;
        }

        @Override
        public Set<Integer> busyLevels() {
            Set<Integer> out = new HashSet<>();
            synchronized (Match.this) {
                for (GamePlayer gp : players.values()) if (running(gp)) out.add(gp.level);
            }
            return out;
        }

        @Override
        public Map<Player, Integer> runners() {
            Map<Player, Integer> out = new LinkedHashMap<>();
            synchronized (Match.this) {
                for (GamePlayer gp : players.values()) {
                    if (!running(gp)) continue;
                    Player p = Bukkit.getPlayer(gp.id);
                    if (p != null) out.put(p, gp.level);
                }
            }
            return out;
        }

        @Override
        public Collection<Player> audience() {
            return online();
        }

        @Override
        public void hit(Player p) {
            if (ended || state != MatchState.PLAYING) return;
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 1f, 0.8f);
            p.playSound(p.getLocation(), Sound.ENTITY_SPLASH_POTION_BREAK, SoundCategory.PLAYERS, 1f, 0.6f);
            strike(p);
        }
    }

    /** What a level's creature knows about this match. */
    private final class LevelHost implements CreatureHost {
        private final int level;

        LevelHost(int level) {
            this.level = level;
        }

        @Override
        public Collection<Player> audience() {
            return online();
        }

        @Override
        public boolean isTarget(Player p) {
            if (state != MatchState.PLAYING) return false;
            GamePlayer gp = player(p.getUniqueId());
            return gp != null && running(gp) && gp.level == level && p.getGameMode() != GameMode.SPECTATOR
                    && p.getGameMode() != GameMode.CREATIVE;
        }

        @Override
        public double speedMultiplier() {
            return difficulty.speedFor(level, arena.levelCount());
        }

        @Override
        public double killRadius() {
            return difficulty.killRadius();
        }

        @Override
        public boolean strike(Player victim, Cascaron creature) {
            return Match.this.strike(victim);
        }

        @Override
        public void spectate(Player spectator, Cascaron creature) {
            Match.this.spectate(spectator, creature.carrier());
        }

        @Override
        public boolean screamer() {
            return plugin.settings().creature.screamer();
        }
    }

    // ================================================================== projectiles

    public void track(Entity projectile) {
        projectiles.add(projectile);
        projectiles.removeIf(e -> !e.isValid());
    }

    public boolean isOwnProjectile(Entity e) {
        return projectiles.contains(e);
    }

    // ================================================================== spectators

    /** Eliminated or finished: invisible, hidden from the runners, flying, spectator items. */
    private void becomeSpectator(Player p) {
        clearHazards(p);
        Sched.entity(p, () -> {
            if (p.getVehicle() != null) p.leaveVehicle();
            if (!p.getPassengers().isEmpty()) p.eject();
            plugin.masks().take(p);
            plugin.lobby().resetPlayer(p, GameMode.ADVENTURE);
            plugin.cosmetics().apply(p);
            p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
            p.setAllowFlight(true);
            p.setFlying(true);
            p.setFlySpeed(plugin.settings().spectatorFlySpeed);
            p.setCollidable(false);
            p.setCanPickupItems(false);
            plugin.items().giveSpectator(p);
            plugin.ambience().gloom(p);
            plugin.visibility().refresh(p);
        });
    }

    /** Watch from somebody (player or creature): ride them like spectator mode does; crouch to get off. */
    public void spectate(Player spectator, Entity target) {
        Session s = plugin.sessions().get(spectator);
        if (s.match() != this || s.state() != PlayerState.SPECTATING || target == null || !target.isValid()) return;
        if (target == spectator) return;
        Sched.entity(spectator, () -> {
            if (spectator.getVehicle() != null) spectator.leaveVehicle();
            Sched.teleport(spectator, target.getLocation()).thenRun(() -> Sched.entity(target, () -> {
                if (target.isValid() && spectator.isOnline()) {
                    target.addPassenger(spectator);
                    Fx.actionBar(spectator, "spectator.watching", "target", target instanceof Player tp ? tp.getName()
                            : plugin.settings().lang.format("spectator.creature"));
                }
            }));
        });
    }

    /** Compass: the next running player, in name order, starting over at the end. */
    public void spectateNext(Player spectator) {
        List<Player> run = onlineRunning();
        if (run.isEmpty()) {
            Fx.msg(spectator, "spectator.nobody");
            return;
        }
        Session s = plugin.sessions().get(spectator);
        int i = Math.floorMod(s.spectateIndex, run.size());
        s.spectateIndex = i + 1;
        Player target = run.get(i);
        Sched.entity(spectator, () -> {
            if (spectator.getVehicle() != null) spectator.leaveVehicle();
            Sched.teleport(spectator, target.getLocation());
        });
        Fx.actionBar(spectator, "spectator.teleported", "target", target.getName(), "position", i + 1, "total", run.size());
    }

    // ================================================================== the end

    private void checkEnd() {
        if (state != MatchState.PLAYING || ended) return;
        boolean anyRunning;
        synchronized (this) {
            anyRunning = false;
            for (GamePlayer gp : players.values()) {
                if (running(gp)) {
                    anyRunning = true;
                    break;
                }
            }
        }
        if (!anyRunning) end(winners.isEmpty() ? EndReason.ALL_ELIMINATED : EndReason.FINISHED);
    }

    /** Ends the match: results, cleanup of every entity, then everybody back to the lobby. */
    public void end(EndReason reason) {
        MatchState was;
        synchronized (this) {
            if (ended) return;
            ended = true;
            was = state;
            state = MatchState.ENDING;
        }
        plugin.matches().unregister(this);
        new MatchEndEvent(this, reason, winners()).call();
        if (was == MatchState.PLAYING && reason == EndReason.TIME_LIMIT) {
            synchronized (this) {
                for (GamePlayer gp : players.values()) {
                    if (!running(gp)) continue;
                    gp.alive = false;
                    gp.add(StatType.LOSSES, 1);
                    gp.set(StatType.WIN_STREAK, -1);
                    Player p = Bukkit.getPlayer(gp.id);
                    if (p != null) {
                        Fx.title(p, "lose", "level", gp.level);
                        Fx.sound(p, "lose");
                    }
                }
            }
        }
        cleanup();
        if (was == MatchState.PLAYING && reason != EndReason.SHUTDOWN && reason != EndReason.CANCELLED) {
            String names = String.join(", ", winnerNames());
            for (Player m : online()) {
                if (winners.isEmpty()) Fx.msg(m, "match.end-no-winner");
                else Fx.msg(m, "match.end-winners", "winners", names);
            }
        }
        if (reason == EndReason.CANCELLED && was != MatchState.PLAYING) {
            for (Player m : online()) if (!m.getUniqueId().equals(owner)) Fx.msg(m, "match.cancelled");
        }
        if (ticker != null) ticker.cancel();
        if (hazardTicker != null) hazardTicker.cancel();
        if (toxic != null) toxic.clear();
        if (bats != null) bats.clear();
        if (lights != null) lights.clear();
        fear.clear();
        if (reason == EndReason.SHUTDOWN) {
            for (Player p : online()) {
                remove(p, LeaveReason.MATCH_END, false);
                plugin.lobby().sendNow(p);
            }
            return;
        }
        long delay = was == MatchState.PLAYING ? plugin.settings().endDelay * 20L : 1L;
        Sched.globalLater(() -> {
            for (Player p : online()) remove(p, LeaveReason.MATCH_END, true);
            synchronized (this) {
                players.clear();
            }
        }, delay);
    }

    private List<String> winnerNames() {
        List<String> out = new ArrayList<>();
        for (UUID u : winners) {
            GamePlayer gp = players.get(u);
            Player p = Bukkit.getPlayer(u);
            out.add(p != null ? p.getName() : gp != null ? gp.name : u.toString().substring(0, 8));
        }
        return out;
    }

    /** Removes creatures and projectiles so nothing of this match stays on the arena. */
    private void cleanup() {
        for (Cascaron e : creatures.values()) {
            if (e.carrier() != null && e.carrier().isValid()) Sched.entity(e.carrier(), e::remove);
            else Sched.global(e::remove);
        }
        creatures.clear();
        for (Entity pr : projectiles) if (pr.isValid()) Sched.entity(pr, pr::remove);
        projectiles.clear();
    }

    private void saveStats(GamePlayer gp) {
        if (gp.playingSince > 0) {
            long until = gp.finished ? gp.playingSince + gp.finishMillis : System.currentTimeMillis();
            gp.add(StatType.TIME_PLAYED, Math.max(0, (until - gp.playingSince) / 1000));
            gp.playingSince = 0;
        }
        Map<StatType, Long> d = gp.drain();
        if (d.isEmpty()) return;
        plugin.stats().record(gp.id, d);
        plugin.rewards().afterStats(gp.id, d);
    }

    /** Stats that are not about one player's run: matches created. */
    void countCreated() {
        Map<StatType, Long> d = new EnumMap<>(StatType.class);
        d.put(StatType.MATCHES_CREATED, 1L);
        plugin.stats().record(owner, d);
    }

    @Override
    public String toString() {
        return name() + " [" + state + ", " + arena.id() + ", " + size() + "/" + settings.maxPlayers() + "]";
    }
}
