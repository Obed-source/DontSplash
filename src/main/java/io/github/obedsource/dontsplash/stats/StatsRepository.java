package io.github.obedsource.dontsplash.stats;

import io.github.obedsource.dontsplash.api.StatType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Where statistics live. Every method is blocking and is only ever called from the single
 * DontSplash database thread ({@link StatsStore}), never from a game thread.
 * <p>
 * SQLite is the only implementation today. Another backend (MySQL, MongoDB...) only needs a new
 * class implementing this interface and one more case in {@link StatsStore#createRepository};
 * nothing else in the plugin talks to the database.
 */
public interface StatsRepository {

    /** Opens the connection and creates or upgrades the schema. */
    void open() throws Exception;

    /** Stored values of a player, or null when the player has never been stored. */
    Map<StatType, Long> load(UUID id) throws Exception;

    /** Stores a new player with every value at 0. */
    void create(UUID id, String name) throws Exception;

    /** Keeps the last known name (shown in tops). */
    void rename(UUID id, String name) throws Exception;

    /** Writes the full values of several players in one go (one transaction where the backend has them). */
    void saveAll(Map<UUID, Map<StatType, Long>> values) throws Exception;

    /** Best players for a stat: name and value, best first, only non-zero values. */
    List<Map.Entry<String, Long>> top(StatType type, int limit) throws Exception;

    /** How many other players rank above someone with this value (0 = first). */
    long countBetter(StatType type, UUID id, long value) throws Exception;

    /** How many players were ever stored. */
    long countPlayers() throws Exception;

    /** {trail, projectile, glow} ids (entries may be null), or null when nothing is stored. */
    String[] loadCosmetics(UUID id) throws Exception;

    void saveCosmetics(UUID id, String[] selection) throws Exception;

    /** DontSplash coins of a player (0 when never stored). */
    double loadBalance(UUID id) throws Exception;

    void saveBalances(Map<UUID, Double> balances) throws Exception;

    /** Cosmetics bought by a player, as "category:id". */
    java.util.Set<String> loadOwned(UUID id) throws Exception;

    void addOwned(UUID id, String key) throws Exception;

    void close();
}
