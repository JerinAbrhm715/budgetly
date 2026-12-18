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
 * Schema strategy: schema.sql is the frozen V1 baseline. Every later change lives in
 * /db/migration/V{n}.sql. A fresh install runs V1 and then all migrations, so fresh and
 * upgraded databases always end up identical.
 */
public final class DatabaseManager {

    /** Bump this and add /db/migration/V{n}.sql whenever the schema changes. */
    static final int CURRENT_SCHEMA_VERSION = 3;

    private static final DatabaseManager INSTANCE = new DatabaseManager(AppPaths.databaseFile());

    private final Path dbPath;
    private final String jdbcUrl;
    private final Properties connectionProps;
    private boolean initialized;

    private DatabaseManager(Path dbPath) {
        this.dbPath = dbPath;
        this.jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();

        SQLiteConfig cfg = new SQLiteConfig();
        cfg.enforceForeignKeys(true);                          // OFF by default in SQLite!
        cfg.setJournalMode(SQLiteConfig.JournalMode.WAL);
        cfg.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        cfg.setBusyTimeout(5_000);
        this.connectionProps = cfg.toProperties();
    }

    public static DatabaseManager getInstance() {
        return INSTANCE;
    }

    /** A separate database file (used by tests so they never touch real data). */
    public static DatabaseManager forFile(Path file) {
        return new DatabaseManager(file);
    }

    public Path getDatabasePath() {
        return dbPath;
    }

    /** Opens a NEW connection. Callers must close it. */
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, connectionProps);
    }

    public synchronized void initialize() {
        if (initialized) return;
        try (Connection conn = getConnection()) {
            int version = readUserVersion(conn);

            if (version == 0) {
                runInTransaction(conn, () -> {
                    runScript(conn, "/db/schema.sql");
                    runScript(conn, "/db/seed.sql");
                    migrate(conn, 1);
                    setUserVersion(conn, CURRENT_SCHEMA_VERSION);
                });
            } else if (version < CURRENT_SCHEMA_VERSION) {
                runInTransaction(conn, () -> {
                    migrate(conn, version);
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
        return query(this::readUserVersion);
    }

    /** Read-only (or single-statement) work on one connection. */
    public <T> T query(SqlFunction<Connection, T> work) {
        try (Connection conn = getConnection()) {
            return work.apply(conn);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Commit if {@code work} returns, roll back if it throws. */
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

    /** Applies V{from+1} ... V{CURRENT} in order. */
    private void migrate(Connection conn, int from) throws SQLException {
        for (int v = from + 1; v <= CURRENT_SCHEMA_VERSION; v++) {
            runScript(conn, "/db/migration/V" + v + ".sql");
        }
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
            st.execute("PRAGMA user_version = " + version);
        }
    }

    /**
     * Executes a classpath .sql file. Rules: "--" comment lines are skipped; a statement ends at a line
     * ending with ';'. The exception is CREATE TRIGGER, whose body contains ';' and which therefore
     * ends at a line that is exactly "END;".
     */
    private void runScript(Connection conn, String resource) throws SQLException {
        StringBuilder stmt = new StringBuilder();
        boolean trigger = false;
        try (Statement st = conn.createStatement()) {
            for (String raw : readResource(resource).split("\\R")) {
                String line = raw.strip();
                if (line.isEmpty() || line.startsWith("--")) continue;
                if (stmt.length() == 0 && line.toUpperCase().startsWith("CREATE TRIGGER")) trigger = true;
                stmt.append(raw).append('\n');

                boolean end = trigger ? line.equalsIgnoreCase("END;") : line.endsWith(";");
                if (end) {
                    execute(st, stmt.toString());
                    stmt.setLength(0);
                    trigger = false;
                }
            }
            if (!stmt.toString().isBlank()) execute(st, stmt.toString());
        }
    }

    private void execute(Statement st, String sql) throws SQLException {
        String trimmed = sql.strip();
        if (trimmed.endsWith(";")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        st.execute(trimmed);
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
