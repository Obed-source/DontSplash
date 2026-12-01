package io.github.obedsource.dontsplash.api;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;

/**
 * Everything other plugins can do with DontSplash. Get it with {@link #get()} once DontSplash is
 * enabled (add {@code depend: [DontSplash]} or {@code softdepend} to your plugin.yml).
 *
 * <pre>
 * DontSplashAPI api = DontSplashAPI.get();
 * api.joinRandom(player);
 * </pre>
 * Custom events live in {@code io.github.obedsource.dontsplash.api.event}; most can be cancelled.
 */
public interface DontSplashAPI {

    static DontSplashAPI get() {
        return Holder.api;
    }

    // ------------------------------------------------------------------ arenas

    Collection<? extends ArenaInfo> arenas();

    ArenaInfo arena(String id);

    /** Arenas a match can be created on right now. */
    List<? extends ArenaInfo> playableArenas();

    // ------------------------------------------------------------------ matches

    Collection<? extends Match> matches();

    /** The match the player is in (waiting, running or spectating), or null. */
    Match matchOf(UUID player);

    /** The match this player owns, or null. */
    Match ownedBy(UUID owner);

    CreateResult createMatch(Player owner, MatchSettings settings);

    /** Opens the creation menu, exactly like /game create. */
    void openCreateMenu(Player player);

    void openMatchList(Player player);

    JoinResult join(Player player, Match match);

    /** Joins a random public match that is still waiting and has room. */
    JoinResult joinRandom(Player player);

    /** Leaves the current match (or setup) and goes back to the lobby. */
    void leave(Player player);

    /** Ends a match and sends everybody back to the lobby. */
    void cancel(Match match);

    /** Starts the countdown now (owner force start). */
    boolean start(Match match);

    /** Accepts or denies a pending request to a private match. */
    boolean answerRequest(Match match, UUID requester, boolean accept);

    // ------------------------------------------------------------------ players

    PlayerState state(Player player);

    boolean inLobby(Player player);

    /** Sends the player to the lobby (lobby items, scoreboard and visibility). */
    void sendToLobby(Player player);

    Location lobby();

    Location waitingRoom();

    // ------------------------------------------------------------------ creature

    /** Makes a noise in a match: the creature of the level whose zone holds it runs there. */
    boolean noise(Match match, Location at, NoiseCause cause, Player source);

    // ------------------------------------------------------------------ stats and placeholders

    CompletableFuture<Map<StatType, Long>> stats(UUID player);

    /** Cached value (online players), or 0. */
    long cachedStat(UUID player, StatType type);

    /** Top players for a stat, best first: name and value. Served from a cache refreshed in the background. */
    List<Map.Entry<String, Long>> top(StatType type, int limit);

    /** Replaces every DontSplash placeholder in a text, for this player (null = only global ones). */
    String placeholders(Player player, String text);

    /**
     * Adds placeholders usable in every DontSplash text. {@code prefix} "myplugin" handles every
     * {@code %myplugin_...%}; the resolver gets the player (may be null) and the part after the prefix,
     * and returns the value, or null when it does not know it.
     */
    void registerPlaceholder(String prefix, BiFunction<Player, String, String> resolver);

    /** Internal: set by the plugin on enable. */
    final class Holder {
        static DontSplashAPI api;

        private Holder() {
        }

        public static void set(DontSplashAPI value) {
            api = value;
        }
    }
}
