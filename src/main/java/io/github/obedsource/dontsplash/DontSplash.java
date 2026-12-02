package io.github.obedsource.dontsplash;

import io.github.obedsource.dontsplash.api.DontSplashAPI;
import io.github.obedsource.dontsplash.arena.ArenaManager;
import io.github.obedsource.dontsplash.command.AdminCommand;
import io.github.obedsource.dontsplash.command.ArenaCommand;
import io.github.obedsource.dontsplash.command.GameCommand;
import io.github.obedsource.dontsplash.command.PlayerCommands;
import io.github.obedsource.dontsplash.config.Settings;
import io.github.obedsource.dontsplash.cosmetics.CosmeticService;
import io.github.obedsource.dontsplash.creature.CreatureRegistry;
import io.github.obedsource.dontsplash.creature.cascaron.CascaronType;
import io.github.obedsource.dontsplash.creature.cascaron.Cascarones;
import io.github.obedsource.dontsplash.pack.ResourcePack;
import io.github.obedsource.dontsplash.creature.cascaron.ScreamerMask;
import io.github.obedsource.dontsplash.game.GameListener;
import io.github.obedsource.dontsplash.game.MatchManager;
import io.github.obedsource.dontsplash.items.Actions;
import io.github.obedsource.dontsplash.items.HotbarItems;
import io.github.obedsource.dontsplash.lobby.ConnectionListener;
import io.github.obedsource.dontsplash.lobby.LobbyService;
import io.github.obedsource.dontsplash.lobby.ProtectionListener;
import io.github.obedsource.dontsplash.lobby.WorldRules;
import io.github.obedsource.dontsplash.menu.MenuService;
import io.github.obedsource.dontsplash.placeholder.Placeholders;
import io.github.obedsource.dontsplash.player.Groups;
import io.github.obedsource.dontsplash.player.Sessions;
import io.github.obedsource.dontsplash.player.Visibility;
import io.github.obedsource.dontsplash.setup.SetupManager;
import io.github.obedsource.dontsplash.social.ChatListener;
import io.github.obedsource.dontsplash.social.SidebarService;
import io.github.obedsource.dontsplash.social.TabService;
import io.github.obedsource.dontsplash.stats.StatsStore;
import io.github.obedsource.dontsplash.util.Fx;
import io.github.obedsource.dontsplash.util.Items;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;

/**
 * DontSplash: cross every water parkour level without a sound while a blind creature hunts the
 * splashes. Lobby, matches named after their owner, one private creature per level, stats,
 * cosmetics and an arena setup mode.
 */
public final class DontSplash extends JavaPlugin {
    private Settings settings;
    private Groups groups;
    private final Sessions sessions = new Sessions();
    private ArenaManager arenas;
    private MatchManager matches;
    private LobbyService lobby;
    private HotbarItems items;
    private Visibility visibility;
    private Placeholders placeholders;
    private StatsStore stats;
    private CosmeticService cosmetics;
    private TabService tab;
    private SidebarService sidebar;
    private SetupManager setup;
    private WorldRules worldRules;
    private MenuService menus;
    private ProtectionListener protection;
    private CreatureRegistry creatures;
    private Cascarones cascarones;
    private ResourcePack pack;
    private io.github.obedsource.dontsplash.arena.FalsePlatforms falsePlatforms;
    private ScreamerMask masks;
    private io.github.obedsource.dontsplash.game.FogBanks fogs;
    private io.github.obedsource.dontsplash.game.Ambience ambience;
    private io.github.obedsource.dontsplash.rewards.Rewards rewards;
    private boolean papi;
    private io.github.obedsource.dontsplash.economy.Wallet wallet;
    private io.github.obedsource.dontsplash.shop.ShopService shop;
    private io.github.obedsource.dontsplash.lobby.LobbyDisplays displays;
    private io.github.obedsource.dontsplash.lobby.DimensionBlocker dimensions;

    @Override
    public void onEnable() {
        Sched.init(this);
        Items.init(this);
        Fx.init(this);
        settings = new Settings(this);
        groups = new Groups(settings.tablist.section("groups"));
        placeholders = new Placeholders(this);
        visibility = new Visibility(this);
        arenas = new ArenaManager(this);
        falsePlatforms = new io.github.obedsource.dontsplash.arena.FalsePlatforms(this);
        matches = new MatchManager(this);
        lobby = new LobbyService(this);
        items = new HotbarItems(this);
        stats = new StatsStore(this);
        cosmetics = new CosmeticService(this);
        tab = new TabService(this);
        sidebar = new SidebarService(this);
        setup = new SetupManager(this);
        worldRules = new WorldRules(this);
        menus = new MenuService();
        protection = new ProtectionListener(this);
        creatures = new CreatureRegistry();
        masks = new ScreamerMask(this);
        fogs = new io.github.obedsource.dontsplash.game.FogBanks();
        ambience = new io.github.obedsource.dontsplash.game.Ambience(this, () -> settings.ambience);
        rewards = new io.github.obedsource.dontsplash.rewards.Rewards(this);
        wallet = new io.github.obedsource.dontsplash.economy.Wallet(this);
        shop = new io.github.obedsource.dontsplash.shop.ShopService(this);
        displays = new io.github.obedsource.dontsplash.lobby.LobbyDisplays(this);
        dimensions = new io.github.obedsource.dontsplash.lobby.DimensionBlocker(this);

        try {
            cascarones = new Cascarones(this);
            pack = new ResourcePack(this, () -> {
                var section = settings.config.get().getConfigurationSection("resource-pack");
                return section != null ? section : new org.bukkit.configuration.MemoryConfiguration();
            });
            pack.start();
        } catch (IOException | RuntimeException ex) {
            getLogger().severe("Could not load El Cascaron: " + ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        creatures.register(new CascaronType(cascarones, () -> settings, masks));

        stats.open();
        arenas.load();
        items.load();
        cosmetics.load();
        tab.load();
        sidebar.load();
        rewards.load();
        wallet.load();
        shop.load();
        hookPlaceholderApi();
        Sched.globalLater(() -> {
            dimensions.unloadWorlds();
            displays.load();
        }, 2L);
        // worlds load after plugins on a fresh start: apply the world rules once everything is up
        Sched.globalLater(worldRules::apply, 1L);
        // false platforms: emptied blocks and their displays (the arena worlds are loaded by then)
        Sched.globalLater(falsePlatforms::applyAll, 2L);

        getServer().getMessenger().registerOutgoingPluginChannel(this, Actions.BUNGEE_CHANNEL);
        for (Listener l : new Listener[]{new ConnectionListener(this), pack, new io.github.obedsource.dontsplash.game.MusicLoop(() -> settings.music, this::inMatch), protection, new GameListener(this), new ChatListener(this),
                setup, worldRules, menus, cosmetics, masks, ambience, displays, dimensions, falsePlatforms}) {
            getServer().getPluginManager().registerEvents(l, this);
        }
        command("game", new GameCommand(this));
        command("arena", new ArenaCommand(this));
        command("dontsplash", new AdminCommand(this));
        PlayerCommands pc = new PlayerCommands(this);
        command("lobby", pc);
        command("profile", pc);
        command("cosmetics", pc);
        command("shop", pc);
        command("coins", pc);

        DontSplashAPI.Holder.set(new ApiImpl(this));

        // a reload with players online: everybody starts again in the lobby
        for (Player p : Bukkit.getOnlinePlayers()) {
            stats.load(p.getUniqueId(), p.getName());
            sidebar.create(p);
            lobby.send(p, false);
        }
        if (settings.lobbySpawn() == null) getLogger().warning("No lobby set yet: stand in it and run /dontsplash setlobby");
        if (settings.waitingRoom() == null) getLogger().warning("No waiting room set yet: run /dontsplash setwaiting");
        getLogger().info("DontSplash ready: " + arenas.playable().size() + " playable arena(s), " + creatures.all().size()
                + " creature type(s)" + (Sched.folia() ? ", Folia mode" : ""));
    }

    /** PlaceholderAPI: export %dontsplash_...% and read other plugins' placeholders. */
    private void hookPlaceholderApi() {
        if (!getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) return;
        try {
            new io.github.obedsource.dontsplash.hook.PapiHook(this).register();
            papi = true;
            getLogger().info("PlaceholderAPI hooked: %dontsplash_<placeholder>%");
        } catch (NoClassDefFoundError | RuntimeException ex) {
            getLogger().warning("Could not hook PlaceholderAPI: " + ex);
        }
    }

    /** True when PlaceholderAPI placeholders can be used in texts. */
    public boolean papi() {
        return papi;
    }

    public io.github.obedsource.dontsplash.economy.Wallet wallet() {
        return wallet;
    }

    public io.github.obedsource.dontsplash.shop.ShopService shop() {
        return shop;
    }

    public io.github.obedsource.dontsplash.lobby.LobbyDisplays displays() {
        return displays;
    }

    public io.github.obedsource.dontsplash.rewards.Rewards rewards() {
        return rewards;
    }

    private void command(String name, TabExecutor ex) {
        PluginCommand c = getCommand(name);
        if (c == null) return;
        c.setExecutor(ex);
        c.setTabCompleter(ex);
    }

    @Override
    public void onDisable() {
        DontSplashAPI.Holder.set(null);
        if (matches != null) matches.shutdown();
        if (setup != null) setup.shutdown();
        if (menus != null) menus.closeAll();
        if (masks != null) masks.takeAll();
        if (fogs != null) fogs.removeAll();
        if (displays != null) displays.shutdown();
        if (wallet != null) wallet.unload();
        if (visibility != null) visibility.showAll();
        if (sidebar != null) for (Player p : Bukkit.getOnlinePlayers()) sidebar.remove(p);
        if (stats != null) stats.close();
        if (cascarones != null) cascarones.shutdown();
        if (falsePlatforms != null) falsePlatforms.shutdown();
        if (pack != null) pack.stop();
    }

    /** /dontsplash reload: every file again. Running matches keep their settings. */
    public void reload() {
        settings = new Settings(this);
        groups = new Groups(settings.tablist.section("groups"));
        arenas.load();
        // arenas open in setup stay locked (and keep their real blocks) after being read again
        for (io.github.obedsource.dontsplash.setup.SetupSession s : setup.all()) {
            io.github.obedsource.dontsplash.arena.Arena a = arenas.get(s.arena().id());
            if (a != null) a.editing(true);
        }
        falsePlatforms.applyAll();
        items.load();
        cosmetics.load();
        tab.load();
        sidebar.load();
        rewards.load();
        wallet.load();
        shop.load();
        displays.load();
        worldRules.apply();
    }

    // ------------------------------------------------------------------ services

    public Settings settings() {
        return settings;
    }

    public Groups groups() {
        return groups;
    }

    public Sessions sessions() {
        return sessions;
    }

    public ArenaManager arenas() {
        return arenas;
    }

    public MatchManager matches() {
        return matches;
    }

    public LobbyService lobby() {
        return lobby;
    }

    public HotbarItems items() {
        return items;
    }

    public Visibility visibility() {
        return visibility;
    }

    public Placeholders placeholders() {
        return placeholders;
    }

    public StatsStore stats() {
        return stats;
    }

    public CosmeticService cosmetics() {
        return cosmetics;
    }

    public TabService tab() {
        return tab;
    }

    public SidebarService sidebar() {
        return sidebar;
    }

    public SetupManager setup() {
        return setup;
    }

    public WorldRules worldRules() {
        return worldRules;
    }

    public MenuService menus() {
        return menus;
    }

    public ProtectionListener protection() {
        return protection;
    }

    public CreatureRegistry creatures() {
        return creatures;
    }

    public Cascarones cascarones() {
        return cascarones;
    }

    public ResourcePack pack() {
        return pack;
    }

    public io.github.obedsource.dontsplash.arena.FalsePlatforms falsePlatforms() {
        return falsePlatforms;
    }

    /** Inside a started match (running or spectating): where the horror music plays. */
    private boolean inMatch(Player p) {
        var s = sessions == null ? null : sessions.get(p.getUniqueId());
        if (s == null) return false;
        var st = s.state();
        return st == io.github.obedsource.dontsplash.api.PlayerState.PLAYING
                || st == io.github.obedsource.dontsplash.api.PlayerState.SPECTATING;
    }

    public io.github.obedsource.dontsplash.game.FogBanks fogs() {
        return fogs;
    }

    public io.github.obedsource.dontsplash.game.Ambience ambience() {
        return ambience;
    }

    public ScreamerMask masks() {
        return masks;
    }
}
