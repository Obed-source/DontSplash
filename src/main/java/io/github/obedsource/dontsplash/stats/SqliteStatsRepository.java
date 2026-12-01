package io.github.obedsource.dontsplash.stats;

import io.github.obedsource.dontsplash.api.StatType;

import java.io.File;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * SQLite storage (plugins/DontSplash/data.db). The driver ships with Paper; nothing is shaded.
 * <p>
 * Injection safety: every value (uuids, names, numbers, cosmetic ids) goes through
 * {@link PreparedStatement} parameters, never into the SQL text. The only identifiers built into
 * SQL are column names, and those come from the {@link StatType} enum and are checked against a
 * strict pattern before use; nothing a player types can reach them.
 */
final class SqliteStatsRepository implements StatsRepository {
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z][a-z0-9_]{0,40}");
    private static final StatType[] STATS = StatType.values();

    private final File file;
    private final Logger log;
    private Connection connection;
    private String saveSql;

    SqliteStatsRepository(File file, Logger log) {
        this.file = file;
        this.log = log;
    }

    private static String column(StatType t) {
        String c = t.id();
        if (!IDENTIFIER.matcher(c).matches()) throw new IllegalStateException("Unsafe column name " + c);
        return c;
    }

    @Override
    public void open() throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException ignored) {
            // DriverManager finds it through the service loader when present
        }
        file.getParentFile().mkdirs();
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            // WAL: readers never block the writer; NORMAL sync is safe with WAL and much faster
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA synchronous=NORMAL");
            st.execute("PRAGMA busy_timeout=5000");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ds_stats (uuid TEXT PRIMARY KEY, name TEXT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ds_cosmetics (uuid TEXT PRIMARY KEY, trail TEXT, projectile TEXT, glow TEXT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ds_wallet (uuid TEXT PRIMARY KEY, balance REAL NOT NULL DEFAULT 0)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS ds_owned (uuid TEXT NOT NULL, item TEXT NOT NULL, PRIMARY KEY (uuid, item))");
        }
        // add the columns of stats introduced after the table was made
        Set<String> have = new HashSet<>();
        DatabaseMetaData md = connection.getMetaData();
        try (ResultSet rs = md.getColumns(null, null, "ds_stats", null)) {
            while (rs.next()) have.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
        }
        for (StatType t : STATS) {
            String c = column(t);
            if (have.contains(c)) continue;
            try (Statement st = connection.createStatement()) {
                st.executeUpdate("ALTER TABLE ds_stats ADD COLUMN " + c + " INTEGER NOT NULL DEFAULT 0");
            }
        }
        // indexes for the tops
        for (StatType t : STATS) {
            String c = column(t);
            try (Statement st = connection.createStatement()) {
                st.executeUpdate("CREATE INDEX IF NOT EXISTS ds_stats_" + c + " ON ds_stats(" + c + ")");
            }
        }
        StringBuilder sql = new StringBuilder("UPDATE ds_stats SET ");
        for (int i = 0; i < STATS.length; i++) {
            if (i > 0) sql.append(", ");
            sql.append(column(STATS[i])).append(" = ?");
        }
        saveSql = sql.append(" WHERE uuid = ?").toString();
    }

    @Override
    public Map<StatType, Long> load(UUID id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM ds_stats WHERE uuid = ?")) {
            ps.setString(1, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<StatType, Long> m = new EnumMap<>(StatType.class);
                for (StatType t : STATS) m.put(t, rs.getLong(column(t)));
                return m;
            }
        }
    }

    @Override
    public void create(UUID id, String name) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("INSERT OR IGNORE INTO ds_stats (uuid, name) VALUES (?, ?)")) {
            ps.setString(1, id.toString());
            ps.setString(2, name);
            ps.executeUpdate();
        }
    }

    @Override
    public void rename(UUID id, String name) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE ds_stats SET name = ? WHERE uuid = ?")) {
            ps.setString(1, name);
            ps.setString(2, id.toString());
            ps.executeUpdate();
        }
    }

    @Override
    public void saveAll(Map<UUID, Map<StatType, Long>> values) throws SQLException {
        if (values.isEmpty()) return;
        boolean auto = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try (PreparedStatement ps = connection.prepareStatement(saveSql)) {
            for (Map.Entry<UUID, Map<StatType, Long>> e : values.entrySet()) {
                for (int i = 0; i < STATS.length; i++) ps.setLong(i + 1, e.getValue().getOrDefault(STATS[i], 0L));
                ps.setString(STATS.length + 1, e.getKey().toString());
                ps.addBatch();
            }
            ps.executeBatch();
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(auto);
        }
    }

    @Override
    public List<Map.Entry<String, Long>> top(StatType type, int limit) throws SQLException {
        String c = column(type);
        String sql = "SELECT name, " + c + " FROM ds_stats WHERE " + c + " > 0 ORDER BY " + c + (type.ascending() ? " ASC" : " DESC") + " LIMIT ?";
        List<Map.Entry<String, Long>> out = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new AbstractMap.SimpleImmutableEntry<>(rs.getString(1), rs.getLong(2)));
            }
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public long countBetter(StatType type, UUID id, long value) throws SQLException {
        String c = column(type);
        String sql = type.ascending()
                ? "SELECT COUNT(*) FROM ds_stats WHERE " + c + " > 0 AND " + c + " < ? AND uuid <> ?"
                : "SELECT COUNT(*) FROM ds_stats WHERE " + c + " > ? AND uuid <> ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, value);
            ps.setString(2, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    @Override
    public long countPlayers() throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM ds_stats"); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    @Override
    public String[] loadCosmetics(UUID id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT trail, projectile, glow FROM ds_cosmetics WHERE uuid = ?")) {
            ps.setString(1, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new String[]{rs.getString(1), rs.getString(2), rs.getString(3)} : null;
            }
        }
    }

    @Override
    public void saveCosmetics(UUID id, String[] s) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO ds_cosmetics (uuid, trail, projectile, glow) VALUES (?, ?, ?, ?) "
                        + "ON CONFLICT(uuid) DO UPDATE SET trail = excluded.trail, projectile = excluded.projectile, glow = excluded.glow")) {
            ps.setString(1, id.toString());
            ps.setString(2, s[0]);
            ps.setString(3, s[1]);
            ps.setString(4, s[2]);
            ps.executeUpdate();
        }
    }

    @Override
    public double loadBalance(UUID id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT balance FROM ds_wallet WHERE uuid = ?")) {
            ps.setString(1, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0;
            }
        }
    }

    @Override
    public void saveBalances(Map<UUID, Double> balances) throws SQLException {
        if (balances.isEmpty()) return;
        boolean auto = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO ds_wallet (uuid, balance) VALUES (?, ?) ON CONFLICT(uuid) DO UPDATE SET balance = excluded.balance")) {
            for (Map.Entry<UUID, Double> e : balances.entrySet()) {
                ps.setString(1, e.getKey().toString());
                ps.setDouble(2, e.getValue());
                ps.addBatch();
            }
            ps.executeBatch();
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(auto);
        }
    }

    @Override
    public Set<String> loadOwned(UUID id) throws SQLException {
        Set<String> out = new HashSet<>();
        try (PreparedStatement ps = connection.prepareStatement("SELECT item FROM ds_owned WHERE uuid = ?")) {
            ps.setString(1, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(rs.getString(1));
            }
        }
        return out;
    }

    @Override
    public void addOwned(UUID id, String key) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("INSERT OR IGNORE INTO ds_owned (uuid, item) VALUES (?, ?)")) {
            ps.setString(1, id.toString());
            ps.setString(2, key);
            ps.executeUpdate();
        }
    }

    @Override
    public void close() {
        try {
            if (connection != null) connection.close();
        } catch (SQLException ex) {
            log.warning("Closing the database: " + ex.getMessage());
        }
    }
}
