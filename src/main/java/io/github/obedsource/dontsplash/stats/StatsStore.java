package io.github.obedsource.dontsplash.stats;

import io.github.obedsource.dontsplash.DontSplash;
import io.github.obedsource.dontsplash.api.StatType;
import io.github.obedsource.dontsplash.util.Sched;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Statistics without touching the game threads:
 * <ul>
 *   <li>one dedicated database thread does every query, in order (no locking, no pool to tune)</li>
 *   <li>online players live in memory: gameplay and placeholders only read and write that cache</li>
 *   <li>changes are written behind in batches (one transaction every few seconds, and when a player leaves)</li>
 *   <li>tops are refreshed in the background and served from memory</li>
 * </ul>
 * The backend is a {@link StatsRepository}; only SQLite exists today.
 */
public final class StatsStore {
    private final DontSplash plugin;
    private final ExecutorService db = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DontSplash-DB");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private final Map<UUID, Map<StatType, Long>> cache = new ConcurrentHashMap<>();
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String[]> cosmetics = new ConcurrentHashMap<>();
    private final Map<StatType, List<Map.Entry<String, Long>>> tops = new ConcurrentHashMap<>();
    /** DontSplash coins of online players, and who changed since the last write. */
    private final Map<UUID, Double> balances = new ConcurrentHashMap<>();
    private final Set<UUID> dirtyBalances = ConcurrentHashMap.newKeySet();
    /** Bought cosmetics ("category:id") of online players. */
    private final Map<UUID, Set<String>> owned = new ConcurrentHashMap<>();
    private volatile long uniquePlayers;
    private StatsRepository repo;
    private int topSize;
    private volatile boolean ready, closed;

    public StatsStore(DontSplash plugin) {
        this.plugin = plugin;
    }

    /** The backend from config.yml storage.type. Only sqlite is implemented. */
    private StatsRepository createRepository(String type) {
        switch (type.toLowerCase(Locale.ROOT)) {
            case "sqlite" -> {
                return new SqliteStatsRepository(new File(plugin.getDataFolder(), "data.db"), plugin.getLogger());
            }
            default -> {
                plugin.getLogger().warning("storage.type '" + type + "' is not available yet, using sqlite");
                return createRepository("sqlite");
            }
        }
    }

    public void open() {
        YamlConfiguration c = plugin.settings().config.get();
        topSize = Math.max(10, c.getInt("storage.top-size", 100));
        repo = createRepository(c.getString("storage.type", "sqlite"));
        run(() -> {
            repo.open();
            uniquePlayers = repo.countPlayers();
            ready = true;
            refreshTopsNow();
        });
        long flush = Math.max(5, c.getInt("storage.save-every-seconds", 30)) * 20L;
        Sched.globalTimer(t -> {
            if (closed) t.cancel();
            else run(this::flushNow);
        }, flush, flush);
        long every = Math.max(10, c.getInt("storage.top-refresh-seconds", 60)) * 20L;
        Sched.globalTimer(t -> {
            if (closed) t.cancel();
            else run(this::refreshTopsNow);
        }, every, every);
    }

    private interface Task {
        void run() throws Exception;
    }

    private void run(Task task) {
        if (closed) return;
        try {
            db.execute(() -> {
                try {
                    task.run();
                } catch (Exception ex) {
                    plugin.getLogger().warning("Stats database: " + ex.getMessage());
                }
            });
        } catch (RejectedExecutionException ignored) {
            // shutting down
        }
    }

    // ---------------------------------------------------------------- players

    /** Loads a player into the cache (join). Completes with true on the very first join. */
    public CompletableFuture<Boolean> load(UUID id, String name) {
        CompletableFuture<Boolean> f = new CompletableFuture<>();
        run(() -> {
            if (!ready) throw new IllegalStateException("database not open");
            Map<StatType, Long> m = repo.load(id);
            boolean isNew = m == null;
            if (isNew) {
                repo.create(id, name);
                m = empty();
                uniquePlayers++;
            } else {
                repo.rename(id, name);
            }
            String[] cos = repo.loadCosmetics(id);
            if (cos != null) cosmetics.put(id, cos);
            double bal = isNew ? Math.max(0, plugin.settings().economy.get().getDouble("internal.starting-balance", 0)) : repo.loadBalance(id);
            balances.put(id, bal);
            if (isNew && bal > 0) dirtyBalances.add(id);
            Set<String> own = ConcurrentHashMap.newKeySet();
            own.addAll(repo.loadOwned(id));
            owned.put(id, own);
            cache.put(id, Collections.synchronizedMap(m));
            f.complete(isNew);
        });
        f.completeOnTimeout(false, 10, TimeUnit.SECONDS);
        return f;
    }

    /** Player left: their changes are written now and the cache entry dropped. */
    public void unload(UUID id) {
        ranks.keySet().removeIf(k -> k.endsWith(":" + id));
        cosmetics.remove(id);
        owned.remove(id);
        Double bal = balances.remove(id);
        if (bal != null && dirtyBalances.remove(id)) run(() -> repo.saveBalances(Map.of(id, bal)));
        Map<StatType, Long> m = cache.remove(id);
        if (m == null || !dirty.remove(id)) return;
        Map<StatType, Long> copy;
        synchronized (m) {
            copy = new EnumMap<>(m);
        }
        run(() -> repo.saveAll(Map.of(id, copy)));
    }

    public CompletableFuture<Map<StatType, Long>> fetch(UUID id) {
        Map<StatType, Long> c = cache.get(id);
        if (c != null) {
            synchronized (c) {
                return CompletableFuture.completedFuture(new EnumMap<>(c));
            }
        }
        CompletableFuture<Map<StatType, Long>> f = new CompletableFuture<>();
        run(() -> {
            Map<StatType, Long> m = repo.load(id);
            f.complete(m == null ? empty() : m);
        });
        return f;
    }

    private static Map<StatType, Long> empty() {
        Map<StatType, Long> m = new EnumMap<>(StatType.class);
        for (StatType t : StatType.values()) m.put(t, 0L);
        return m;
    }

    public long get(UUID id, StatType t) {
        Map<StatType, Long> m = cache.get(id);
        if (m == null) return 0;
        Long v = m.get(t);
        return v == null ? 0 : v;
    }

    public long uniquePlayers() {
        return uniquePlayers;
    }

    /**
     * Adds to counters in memory (no database access here). Record rules: BEST_TIME keeps the
     * lowest non-zero value, LAST_TIME is replaced, a negative WIN_STREAK resets it and
     * BEST_WIN_STREAK follows it.
     */
    public void record(UUID id, Map<StatType, Long> deltas) {
        if (deltas.isEmpty()) return;
        Map<StatType, Long> m = cache.get(id);
        if (m != null) {
            synchronized (m) {
                apply(m, deltas);
            }
            dirty.add(id);
            return;
        }
        // offline (left mid match): straight to the database thread
        Map<StatType, Long> copy = new EnumMap<>(deltas);
        run(() -> {
            Map<StatType, Long> cached = cache.get(id);
            if (cached != null) {      // loaded meanwhile (queued before this task)
                synchronized (cached) {
                    apply(cached, copy);
                }
                dirty.add(id);
                return;
            }
            Map<StatType, Long> cur = repo.load(id);
            if (cur == null) return;
            apply(cur, copy);
            repo.saveAll(Map.of(id, cur));
        });
    }

    private static void apply(Map<StatType, Long> m, Map<StatType, Long> d) {
        for (Map.Entry<StatType, Long> e : d.entrySet()) {
            StatType t = e.getKey();
            long v = e.getValue();
            switch (t) {
                case BEST_TIME -> {
                    long old = m.getOrDefault(t, 0L);
                    if (v > 0 && (old <= 0 || v < old)) m.put(t, v);
                }
                case LAST_TIME -> m.put(t, v);
                case WIN_STREAK -> {
                    long now = v < 0 ? 0 : m.getOrDefault(t, 0L) + v;
                    m.put(t, now);
                    if (now > m.getOrDefault(StatType.BEST_WIN_STREAK, 0L)) m.put(StatType.BEST_WIN_STREAK, now);
                }
                case BEST_WIN_STREAK -> {
                    // follows WIN_STREAK
                }
                default -> m.put(t, m.getOrDefault(t, 0L) + v);
            }
        }
    }

    /** Writes every changed online player in one transaction (database thread). */
    private void flushNow() throws Exception {
        if (!ready) return;
        if (!dirtyBalances.isEmpty()) {
            Map<UUID, Double> bal = new HashMap<>();
            for (UUID id : dirtyBalances.toArray(new UUID[0])) {
                dirtyBalances.remove(id);
                Double v = balances.get(id);
                if (v != null) bal.put(id, v);
            }
            repo.saveBalances(bal);
        }
        if (dirty.isEmpty()) return;
        Map<UUID, Map<StatType, Long>> batch = new HashMap<>();
        for (UUID id : dirty.toArray(new UUID[0])) {
            dirty.remove(id);
            Map<StatType, Long> m = cache.get(id);
            if (m == null) continue;
            synchronized (m) {
                batch.put(id, new EnumMap<>(m));
            }
        }
        repo.saveAll(batch);
    }

    // ---------------------------------------------------------------- coins

    /** Coins of a player. Offline players are read from the database (blocking up to 2 s: only Vault does that). */
    public double balance(UUID id) {
        Double v = balances.get(id);
        if (v != null) return v;
        CompletableFuture<Double> f = new CompletableFuture<>();
        run(() -> f.complete(repo.loadBalance(id)));
        try {
            return f.get(2, TimeUnit.SECONDS);
        } catch (Exception ex) {
            return 0;
        }
    }

    /** Adds (or with a negative amount takes) coins. Returns false when it would go below zero. */
    public boolean change(UUID id, double amount) {
        if (!Double.isFinite(amount)) return false;
        if (balances.containsKey(id)) {
            boolean[] ok = {false};
            balances.computeIfPresent(id, (k, cur) -> {
                double next = cur + amount;
                if (next < -1e-9) return cur;
                ok[0] = true;
                return Math.max(0, next);
            });
            if (ok[0]) dirtyBalances.add(id);
            return ok[0];
        }
        // offline: done in order on the database thread
        CompletableFuture<Boolean> f = new CompletableFuture<>();
        run(() -> {
            double cur = repo.loadBalance(id);
            if (cur + amount < -1e-9) {
                f.complete(false);
                return;
            }
            repo.saveBalances(Map.of(id, Math.max(0, cur + amount)));
            f.complete(true);
        });
        try {
            return f.get(2, TimeUnit.SECONDS);
        } catch (Exception ex) {
            return false;
        }
    }

    public void setBalance(UUID id, double amount) {
        double v = Math.max(0, amount);
        if (balances.containsKey(id)) {
            balances.put(id, v);
            dirtyBalances.add(id);
        } else {
            run(() -> repo.saveBalances(Map.of(id, v)));
        }
    }

    public boolean balanceLoaded(UUID id) {
        return balances.containsKey(id);
    }

    // ---------------------------------------------------------------- bought cosmetics

    public boolean owns(UUID id, String key) {
        Set<String> s = owned.get(id);
        return s != null && s.contains(key);
    }

    public void addOwned(UUID id, String key) {
        Set<String> s = owned.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet());
        if (s.add(key)) run(() -> repo.addOwned(id, key));
    }

    // ---------------------------------------------------------------- cosmetics

    /** {trail, projectile, glow} ids, entries may be null. */
    public String[] cosmetics(UUID id) {
        String[] c = cosmetics.get(id);
        return c == null ? new String[3] : c;
    }

    public void setCosmetic(UUID id, int slot, String value) {
        String[] c = cosmetics.computeIfAbsent(id, k -> new String[3]);
        c[slot] = value;
        String[] copy = c.clone();
        run(() -> repo.saveCosmetics(id, copy));
    }

    // ---------------------------------------------------------------- tops

    private void refreshTopsNow() throws Exception {
        if (!ready) return;
        flushNow();   // tops include the latest values of online players
        for (StatType t : StatType.values()) tops.put(t, repo.top(t, topSize));
    }

    public void refreshTops() {
        run(this::refreshTopsNow);
    }

    public List<Map.Entry<String, Long>> top(StatType t, int limit) {
        List<Map.Entry<String, Long>> l = tops.getOrDefault(t, List.of());
        return l.size() <= limit ? l : l.subList(0, limit);
    }

    private final Map<String, long[]> ranks = new ConcurrentHashMap<>();   // "stat:uuid" -> {position, checked at}

    /**
     * 1-based position of a player in a stat's ranking (0 = not ranked: value 0, or not known yet).
     * Served from memory; the database is asked again in the background when the cached answer is
     * older than 10 seconds.
     */
    public int rank(StatType t, UUID id) {
        long value = get(id, t);
        if (value <= 0) return 0;
        String key = t.id() + ":" + id;
        long[] r = ranks.get(key);
        long now = System.currentTimeMillis();
        if (r == null || now - r[1] > 10_000) {
            long[] next = r == null ? new long[]{0, now} : new long[]{r[0], now};
            ranks.put(key, next);
            run(() -> {
                long better = repo.countBetter(t, id, value);
                ranks.put(key, new long[]{better + 1, System.currentTimeMillis()});
            });
        }
        return r == null ? 0 : (int) r[0];
    }

    /** 1-based position in a top, or null. */
    public Map.Entry<String, Long> topAt(StatType t, int position) {
        List<Map.Entry<String, Long>> l = tops.getOrDefault(t, List.of());
        return position >= 1 && position <= l.size() ? l.get(position - 1) : null;
    }

    /** Disable: everything pending is written, then the connection closes. */
    public void close() {
        if (closed) return;
        for (UUID id : cache.keySet()) dirty.add(id);
        dirtyBalances.addAll(balances.keySet());
        try {
            db.execute(() -> {
                try {
                    flushNow();
                } catch (Exception ex) {
                    plugin.getLogger().warning("Saving stats at shutdown: " + ex.getMessage());
                }
            });
        } catch (RejectedExecutionException ignored) {
            // already closing
        }
        closed = true;
        db.shutdown();
        try {
            if (!db.awaitTermination(10, TimeUnit.SECONDS)) plugin.getLogger().warning("Some stats were still being saved at shutdown");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        if (repo != null) repo.close();
    }
}
