package me.rexsystems.rexJobs.data;

import me.rexsystems.rexJobs.booster.Booster;
import me.rexsystems.rexJobs.booster.BoosterType;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

/**
 * SQLite or MySQL/MariaDB storage. Every method blocks, and all calls come from {@link StorageExecutor}'s single
 * thread, so one connection is enough and writes for a player always land in order.
 */
public final class SqlStorage implements AutoCloseable {

    public enum Dialect {
        SQLITE,
        MYSQL
    }

    private final Dialect dialect;
    private final String url;
    private final Properties properties;
    private final String players;
    private final String progress;
    private final String boosters;
    private Connection connection;

    private SqlStorage(Dialect dialect, String url, Properties properties, String prefix) {
        this.dialect = dialect;
        this.url = url;
        this.properties = properties;
        String safe = prefix == null ? "rexjobs_" : prefix.replaceAll("[^A-Za-z0-9_]", "");
        this.players = safe + "players";
        this.progress = safe + "progress";
        this.boosters = safe + "boosters";
    }

    public static SqlStorage sqlite(java.io.File file, String prefix) {
        return new SqlStorage(Dialect.SQLITE, "jdbc:sqlite:" + file.getAbsolutePath(), new Properties(), prefix);
    }

    public static SqlStorage mysql(String host, int port, String database, String user, String password,
                                   String extraParameters, String prefix) {
        String params = extraParameters == null || extraParameters.isBlank()
                ? "useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8"
                : extraParameters;
        Properties props = new Properties();
        props.setProperty("user", user == null ? "" : user);
        props.setProperty("password", password == null ? "" : password);
        String url = "jdbc:mysql://" + host + ":" + port + "/" + database + "?" + params;
        return new SqlStorage(Dialect.MYSQL, url, props, prefix);
    }

    public Dialect dialect() {
        return dialect;
    }

    public void init() throws SQLException {
        loadDriver();
        try (Statement st = connection().createStatement()) {
            String text = dialect == Dialect.MYSQL ? "VARCHAR(36)" : "TEXT";
            String name = dialect == Dialect.MYSQL ? "VARCHAR(16)" : "TEXT";
            String job = dialect == Dialect.MYSQL ? "VARCHAR(32)" : "TEXT";
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + players + " ("
                    + "uuid " + text + " NOT NULL PRIMARY KEY,"
                    + "name " + name + " NOT NULL,"
                    + "display VARCHAR(16) NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + progress + " ("
                    + "uuid " + text + " NOT NULL,"
                    + "job " + job + " NOT NULL,"
                    + "level INT NOT NULL,"
                    + "xp DOUBLE NOT NULL,"
                    + "prestige INT NOT NULL,"
                    + "active INT NOT NULL,"
                    + "total_money DOUBLE NOT NULL,"
                    + "total_xp DOUBLE NOT NULL,"
                    + "joined_at BIGINT NOT NULL,"
                    + "left_at BIGINT NOT NULL,"
                    + "PRIMARY KEY (uuid, job))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + boosters + " ("
                    + "id VARCHAR(16) NOT NULL PRIMARY KEY,"
                    + "job " + job + " NOT NULL,"
                    + "type VARCHAR(8) NOT NULL,"
                    + "percent DOUBLE NOT NULL,"
                    + "expires_at BIGINT NOT NULL,"
                    + "target " + (dialect == Dialect.MYSQL ? "VARCHAR(36)" : "TEXT") + ","
                    + "created_by " + (dialect == Dialect.MYSQL ? "VARCHAR(64)" : "TEXT") + ")");
            // Leaderboards sort by job, then prestige, level and XP.
            String index = "CREATE INDEX " + (dialect == Dialect.SQLITE ? "IF NOT EXISTS " : "")
                    + progress + "_rank ON " + progress + " (job, prestige, level, xp)";
            try {
                st.executeUpdate(index);
            } catch (SQLException duplicate) {
                // MySQL has no IF NOT EXISTS for indexes; it already exists.
            }
        }
    }

    private void loadDriver() {
        String driver = dialect == Dialect.MYSQL ? "com.mysql.cj.jdbc.Driver" : "org.sqlite.JDBC";
        try {
            Class.forName(driver);
        } catch (ClassNotFoundException ignored) {
            // Older MySQL driver name, or the driver registers itself through the service loader.
            if (dialect == Dialect.MYSQL) {
                try {
                    Class.forName("com.mysql.jdbc.Driver");
                } catch (ClassNotFoundException ignoredToo) {
                    // DriverManager will report a clear error on connect.
                }
            }
        }
    }

    private Connection connection() throws SQLException {
        if (connection != null) {
            boolean valid;
            try {
                valid = !connection.isClosed() && (dialect == Dialect.SQLITE || connection.isValid(2));
            } catch (SQLException ex) {
                valid = false;
            }
            if (valid) {
                return connection;
            }
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
        }
        connection = DriverManager.getConnection(url, properties);
        if (dialect == Dialect.SQLITE) {
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
                st.execute("PRAGMA busy_timeout=5000");
            }
        }
        return connection;
    }

    /**
     * @return the stored data, or a fresh record when the player is new
     */
    public PlayerData load(UUID uuid, String name, DisplayMode defaultMode) throws SQLException {
        PlayerData data = new PlayerData(uuid, name, defaultMode);
        Connection con = connection();
        try (PreparedStatement ps = con.prepareStatement("SELECT name, display FROM " + players + " WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    if (name == null || name.isEmpty()) {
                        data = new PlayerData(uuid, rs.getString(1), defaultMode);
                    }
                    data.setDisplayMode(DisplayMode.parse(rs.getString(2), defaultMode));
                }
            }
        }
        try (PreparedStatement ps = con.prepareStatement("SELECT job, level, xp, prestige, active, total_money, "
                + "total_xp, joined_at, left_at FROM " + progress + " WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    data.put(new JobProgress(rs.getString(1), rs.getInt(2), rs.getDouble(3), rs.getInt(4),
                            rs.getInt(5) != 0, rs.getDouble(6), rs.getDouble(7), rs.getLong(8), rs.getLong(9)));
                }
            }
        }
        data.markClean();
        return data;
    }

    public void save(UUID uuid, String name, DisplayMode mode, java.util.Collection<JobProgress> jobs,
                     java.util.Collection<String> removedJobs) throws SQLException {
        Connection con = connection();
        boolean auto = con.getAutoCommit();
        con.setAutoCommit(false);
        try {
            String upsertPlayer = dialect == Dialect.MYSQL
                    ? "INSERT INTO " + players + " (uuid, name, display) VALUES (?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE name = VALUES(name), display = VALUES(display)"
                    : "INSERT INTO " + players + " (uuid, name, display) VALUES (?, ?, ?) "
                    + "ON CONFLICT(uuid) DO UPDATE SET name = excluded.name, display = excluded.display";
            try (PreparedStatement ps = con.prepareStatement(upsertPlayer)) {
                ps.setString(1, uuid.toString());
                ps.setString(2, name == null ? "" : name);
                ps.setString(3, mode.name());
                ps.executeUpdate();
            }
            String columns = "(uuid, job, level, xp, prestige, active, total_money, total_xp, joined_at, left_at)";
            String upsert = dialect == Dialect.MYSQL
                    ? "INSERT INTO " + progress + " " + columns + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE level = VALUES(level), xp = VALUES(xp), prestige = VALUES(prestige), "
                    + "active = VALUES(active), total_money = VALUES(total_money), total_xp = VALUES(total_xp), "
                    + "joined_at = VALUES(joined_at), left_at = VALUES(left_at)"
                    : "INSERT INTO " + progress + " " + columns + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                    + "ON CONFLICT(uuid, job) DO UPDATE SET level = excluded.level, xp = excluded.xp, "
                    + "prestige = excluded.prestige, active = excluded.active, total_money = excluded.total_money, "
                    + "total_xp = excluded.total_xp, joined_at = excluded.joined_at, left_at = excluded.left_at";
            try (PreparedStatement ps = con.prepareStatement(upsert)) {
                for (JobProgress job : jobs) {
                    ps.setString(1, uuid.toString());
                    ps.setString(2, job.jobId());
                    ps.setInt(3, job.level());
                    ps.setDouble(4, job.xp());
                    ps.setInt(5, job.prestigeLevel());
                    ps.setInt(6, job.active() ? 1 : 0);
                    ps.setDouble(7, job.totalMoney());
                    ps.setDouble(8, job.totalXp());
                    ps.setLong(9, job.joinedAt());
                    ps.setLong(10, job.leftAt());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            if (removedJobs != null && !removedJobs.isEmpty()) {
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM " + progress
                        + " WHERE uuid = ? AND job = ?")) {
                    for (String job : removedJobs) {
                        ps.setString(1, uuid.toString());
                        ps.setString(2, job);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
            }
            con.commit();
        } catch (SQLException ex) {
            con.rollback();
            throw ex;
        } finally {
            con.setAutoCommit(auto);
        }
    }

    public void save(PlayerData data) throws SQLException {
        save(data.uuid(), data.name(), data.displayMode(), data.snapshot(), List.of());
    }

    /**
     * Wipes every job for one player.
     */
    public void deleteProgress(UUID uuid) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("DELETE FROM " + progress + " WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void deleteJob(UUID uuid, String job) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("DELETE FROM " + progress
                + " WHERE uuid = ? AND job = ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, job);
            ps.executeUpdate();
        }
    }

    /**
     * Best players of one job: prestige first, then level, then XP. Players who left the job still count, so
     * leaving to dodge a reset does not hide anyone.
     */
    public List<TopEntry> top(String job, int limit) throws SQLException {
        String sql = "SELECT p.uuid, pl.name, p.level, p.prestige, p.xp FROM " + progress + " p JOIN " + players
                + " pl ON pl.uuid = p.uuid WHERE p.job = ? ORDER BY p.prestige DESC, p.level DESC, p.xp DESC LIMIT ?";
        List<TopEntry> out = new ArrayList<>();
        try (PreparedStatement ps = connection().prepareStatement(sql)) {
            ps.setString(1, job);
            ps.setInt(2, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TopEntry(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getInt(3),
                            rs.getInt(4), rs.getDouble(5)));
                }
            }
        }
        return out;
    }

    /**
     * Best players over all jobs by summed level (each prestige counts as {@code prestigeWeight} levels).
     */
    public List<TopEntry> topTotal(int limit, int prestigeWeight) throws SQLException {
        String sql = "SELECT p.uuid, pl.name, SUM(p.level + p.prestige * ?) AS total, SUM(p.prestige), SUM(p.total_xp) "
                + "FROM " + progress + " p JOIN " + players + " pl ON pl.uuid = p.uuid "
                + "GROUP BY p.uuid, pl.name ORDER BY total DESC, SUM(p.total_xp) DESC LIMIT ?";
        List<TopEntry> out = new ArrayList<>();
        try (PreparedStatement ps = connection().prepareStatement(sql)) {
            ps.setInt(1, Math.max(0, prestigeWeight));
            ps.setInt(2, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TopEntry(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getInt(3),
                            rs.getInt(4), rs.getDouble(5)));
                }
            }
        }
        return out;
    }

    public List<Booster> loadBoosters() throws SQLException {
        List<Booster> out = new ArrayList<>();
        try (PreparedStatement ps = connection().prepareStatement("SELECT id, job, type, percent, expires_at, target, "
                + "created_by FROM " + boosters);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                BoosterType type = BoosterType.parse(rs.getString(3));
                if (type == null) {
                    continue;
                }
                String target = rs.getString(6);
                UUID owner = null;
                if (target != null && !target.isBlank()) {
                    try {
                        owner = UUID.fromString(target);
                    } catch (IllegalArgumentException ignored) {
                        continue;
                    }
                }
                out.add(new Booster(rs.getString(1), rs.getString(2), type, rs.getDouble(4), rs.getLong(5), owner,
                        rs.getString(7)));
            }
        }
        return out;
    }

    public void saveBooster(Booster booster) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("INSERT INTO " + boosters
                + " (id, job, type, percent, expires_at, target, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, booster.id());
            ps.setString(2, booster.job());
            ps.setString(3, booster.type().name());
            ps.setDouble(4, booster.percent());
            ps.setLong(5, booster.expiresAt());
            ps.setString(6, booster.target() == null ? null : booster.target().toString());
            ps.setString(7, booster.createdBy());
            ps.executeUpdate();
        }
    }

    public void deleteBooster(String id) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("DELETE FROM " + boosters + " WHERE id = ?")) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    public int deleteExpiredBoosters(long now) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement("DELETE FROM " + boosters
                + " WHERE expires_at <= ?")) {
            ps.setLong(1, now);
            return ps.executeUpdate();
        }
    }

    public List<UUID> allPlayers() throws SQLException {
        List<UUID> out = new ArrayList<>();
        try (PreparedStatement ps = connection().prepareStatement("SELECT uuid FROM " + players);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                try {
                    out.add(UUID.fromString(rs.getString(1)));
                } catch (IllegalArgumentException ignored) {
                    // Skip a corrupted row rather than failing the whole migration.
                }
            }
        }
        return out;
    }

    /**
     * Copies every player and booster into another storage.
     *
     * @return how many players were copied
     */
    public int copyTo(SqlStorage target, DisplayMode defaultMode) throws SQLException {
        int count = 0;
        for (UUID uuid : allPlayers()) {
            PlayerData data = load(uuid, null, defaultMode);
            target.save(data);
            count++;
        }
        for (Booster booster : loadBoosters()) {
            target.deleteBooster(booster.id());
            target.saveBooster(booster);
        }
        return count;
    }

    @Override
    public void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
            connection = null;
        }
    }
}
