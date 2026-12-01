package com.budgetly.db;

import com.budgetly.util.AppPaths;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

/**
 * Single entry point for database access.
 *
 * <ul>
 *   <li>Opens connections with the right pragmas (foreign keys ON, WAL, busy timeout).</li>
 *   <li>Creates and migrates the schema using SQLite's built-in PRAGMA user_version.</li>
 *   <li>Offers {@link #inTransaction} so services can make multi-step changes atomic.</li>
 * </ul>
 */
public final class DatabaseManager {

    /** Bump this when you add a migration step in {@link #migrate(Connection, int)}. */
    static final int CURRENT_SCHEMA_VERSION = 1;

    private static final DatabaseManager INSTANCE = new DatabaseManager();

    private final Path dbPath;
    private final String jdbcUrl;
    private final Properties connectionProps;
    private boolean initialized;

    private DatabaseManager() {
        this(AppPaths.databaseFile());
    }

    /** Package-private so tests can point at a temp file. */
    DatabaseManager(Path dbPath) {
        this.dbPath = dbPath;
        this.jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();

        SQLiteConfig cfg = new SQLiteConfig();
        cfg.enforceForeignKeys(true);                          // OFF by default in SQLite!
        cfg.setJournalMode(SQLiteConfig.JournalMode.WAL);      // readers don't block the writer
        cfg.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        cfg.setBusyTimeout(5_000);                             // wait up to 5s instead of failing
        this.connectionProps = cfg.toProperties();
    }

    public static DatabaseManager getInstance() {
        return INSTANCE;
    }

    public Path getDatabasePath() {
        return dbPath;
    }

    /** Opens a NEW connection. Callers must close it (use try-with-resources). */
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, connectionProps);
    }

    /** Creates the schema on first run and applies pending migrations on later runs. */
    public synchronized void initialize() {
        if (initialized) return;
        try (Connection conn = getConnection()) {
            int version = readUserVersion(conn);

            if (version == 0) {
                runInTransaction(conn, () -> {
                    runScript(conn, "/db/schema.sql");
                    runScript(conn, "/db/seed.sql");
                    setUserVersion(conn, CURRENT_SCHEMA_VERSION);
                });
            } else if (version < CURRENT_SCHEMA_VERSION) {
                final int from = version;
                runInTransaction(conn, () -> {
                    migrate(conn, from);
                    setUserVersion(conn, CURRENT_SCHEMA_VERSION);
                });
            } else if (version > CURRENT_SCHEMA_VERSION) {
                throw new IllegalStateException("Database is from a newer app version (v" + version + ").");
            }
            initialized = true;
        } catch (SQLException e) {
            throw new IllegalStateException("Database initialization failed: " + dbPath, e);
        }
    }

    public int schemaVersion() {
        try (Connection conn = getConnection()) {
            return readUserVersion(conn);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Runs {@code work} on one connection inside a transaction: commit if it returns,
     * roll back if it throws. Example: recording a partial repayment should insert the
     * settlement row AND update the entry status, or neither.
     */
    public <T> T inTransaction(SqlFunction<Connection, T> work) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.apply(conn);
                conn.commit();
                return result;
            } catch (Exception e) {
                conn.rollback();
                throw (e instanceof RuntimeException re) ? re : new IllegalStateException(e);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Transaction failed", e);
        }
    }

    @FunctionalInterface
    public interface SqlFunction<I, O> {
        O apply(I input) throws Exception;
    }

    // ------------------------------------------------------------------ internals

    /** Future schema changes go here, one "if (from < N)" block per version. */
    private void migrate(Connection conn, int from) throws SQLException {
        // Example for later:
        // if (from < 2) { try (Statement st = conn.createStatement()) { st.execute("ALTER TABLE ..."); } }
    }

    private interface SqlRunnable { void run() throws SQLException; }

    private void runInTransaction(Connection conn, SqlRunnable work) throws SQLException {
        conn.setAutoCommit(false);
        try {
            work.run();
            conn.commit();
        } catch (SQLException | RuntimeException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    private int readUserVersion(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement(); var rs = st.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private void setUserVersion(Connection conn, int version) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA user_version = " + version); // PRAGMAs can't take bind parameters
        }
    }

    /** Executes a classpath .sql file: drops "--" comment lines, splits on ';'. */
    private void runScript(Connection conn, String resource) throws SQLException {
        String sql = readResource(resource);
        StringBuilder cleaned = new StringBuilder();
        for (String line : sql.split("\\R")) {
            if (!line.strip().startsWith("--")) cleaned.append(line).append('\n');
        }
        try (Statement st = conn.createStatement()) {
            for (String stmt : cleaned.toString().split(";")) {
                if (!stmt.isBlank()) st.execute(stmt.strip());
            }
        }
    }

    private String readResource(String path) {
        try (InputStream in = DatabaseManager.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Missing resource: " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
