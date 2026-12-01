package io.github.obedsource.dontsplash;

import io.github.obedsource.dontsplash.api.ArenaInfo;
import io.github.obedsource.dontsplash.api.CreateResult;
import io.github.obedsource.dontsplash.api.DontSplashAPI;
import io.github.obedsource.dontsplash.api.JoinResult;
import io.github.obedsource.dontsplash.api.LeaveReason;
import io.github.obedsource.dontsplash.api.Match;
import io.github.obedsource.dontsplash.api.MatchSettings;
import io.github.obedsource.dontsplash.api.NoiseCause;
import io.github.obedsource.dontsplash.api.PlayerState;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.menu.CreateMenu;
import io.github.obedsource.dontsplash.menu.MatchListMenu;
import io.github.obedsource.dontsplash.player.Session;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;

/** {@link DontSplashAPI} backed by the plugin's services. */
final class ApiImpl implements DontSplashAPI {
    private final DontSplash plugin;

    ApiImpl(DontSplash plugin) {
        this.plugin = plugin;
    }

    private io.github.obedsource.dontsplash.game.Match real(Match m) {
        return m == null ? null : plugin.matches().get(m.id());
    }

    @Override
    public Collection<? extends ArenaInfo> arenas() {
        return plugin.arenas().all();
    }

    @Override
    public ArenaInfo arena(String id) {
        return plugin.arenas().get(id);
    }

    @Override
    public List<? extends ArenaInfo> playableArenas() {
        return plugin.arenas().playable();
    }

    @Override
    public Collection<? extends Match> matches() {
        return plugin.matches().all();
    }

    @Override
    public Match matchOf(UUID player) {
        return plugin.matches().of(player);
    }

    @Override
    public Match ownedBy(UUID owner) {
        return plugin.matches().ownedBy(owner);
    }

    @Override
    public CreateResult createMatch(Player owner, MatchSettings settings) {
        return plugin.matches().create(owner, settings);
    }

    @Override
    public void openCreateMenu(Player player) {
        new CreateMenu(plugin, player).open();
    }

    @Override
    public void openMatchList(Player player) {
        new MatchListMenu(plugin, player).open();
    }

    @Override
    public JoinResult join(Player player, Match match) {
        return plugin.matches().join(player, real(match));
    }

    @Override
    public JoinResult joinRandom(Player player) {
        return plugin.matches().joinRandom(player);
    }

    @Override
    public void leave(Player player) {
        Session s = plugin.sessions().get(player);
        if (s.state() == PlayerState.SETUP) plugin.setup().cancel(player);
        else plugin.matches().leave(player, LeaveReason.KICKED);
    }

    @Override
    public void cancel(Match match) {
        plugin.matches().cancel(real(match));
    }

    @Override
    public boolean start(Match match) {
        var m = real(match);
        return m != null && m.startCountdown(true);
    }

    @Override
    public boolean answerRequest(Match match, UUID requester, boolean accept) {
        return plugin.matches().answer(real(match), requester, accept);
    }

    @Override
    public PlayerState state(Player player) {
        return plugin.sessions().get(player).state();
    }

    @Override
    public boolean inLobby(Player player) {
        return state(player) == PlayerState.LOBBY;
    }

    @Override
    public void sendToLobby(Player player) {
        Session s = plugin.sessions().get(player);
        if (s.inMatch()) plugin.matches().leave(player, LeaveReason.KICKED);
        else if (s.state() == PlayerState.SETUP) plugin.setup().cancel(player);
        else plugin.lobby().send(player, false);
    }

    @Override
    public Location lobby() {
        return plugin.settings().lobbySpawn();
    }

    @Override
    public Location waitingRoom() {
        return plugin.settings().waitingRoom();
    }

    @Override
    public boolean noise(Match match, Location at, NoiseCause cause, Player source) {
        var m = real(match);
        return m != null && m.noise(at, cause == null ? NoiseCause.CUSTOM : cause, source, true);
    }

    @Override
    public CompletableFuture<Map<StatType, Long>> stats(UUID player) {
        return plugin.stats().fetch(player);
    }

    @Override
    public long cachedStat(UUID player, StatType type) {
        return plugin.stats().get(player, type);
    }

    @Override
    public List<Map.Entry<String, Long>> top(StatType type, int limit) {
        return plugin.stats().top(type, limit);
    }

    @Override
    public String placeholders(Player player, String text) {
        return plugin.placeholders().apply(player, text);
    }

    @Override
    public void registerPlaceholder(String prefix, BiFunction<Player, String, String> resolver) {
        plugin.placeholders().register(prefix, resolver);
    }
}
