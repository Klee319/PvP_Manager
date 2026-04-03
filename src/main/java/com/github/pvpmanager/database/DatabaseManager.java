package com.github.pvpmanager.database;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.logging.Logger;

public class DatabaseManager {
    private final Logger logger;
    private Connection connection;
    private final String dbPath;

    public DatabaseManager(File dataFolder, String dbFile, Logger logger) {
        this.logger = logger;
        this.dbPath = new File(dataFolder, dbFile).getAbsolutePath();
    }

    public void initialize() throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
        connection.setAutoCommit(true);
        createTables();
        logger.info("Database connected: " + dbPath);
    }

    private void createTables() throws SQLException {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sessions (
                    id TEXT PRIMARY KEY,
                    world_name TEXT NOT NULL DEFAULT '',
                    pvp_mode TEXT NOT NULL DEFAULT 'DEATH',
                    life_count INTEGER NOT NULL DEFAULT 1,
                    rated_mode INTEGER NOT NULL DEFAULT 1,
                    durability INTEGER NOT NULL DEFAULT 1,
                    penalty INTEGER NOT NULL DEFAULT 0,
                    bet_mode TEXT NOT NULL DEFAULT 'SHARE',
                    bet_fee INTEGER NOT NULL DEFAULT 0,
                    max_players_per_team INTEGER NOT NULL DEFAULT 0,
                    time_limit INTEGER NOT NULL DEFAULT 300,
                    region_ids TEXT NOT NULL DEFAULT '',
                    lobby_loc TEXT,
                    invincibility_ticks INTEGER NOT NULL DEFAULT 60,
                    extra_health REAL NOT NULL DEFAULT 0,
                    clear_teams_on_end INTEGER NOT NULL DEFAULT 1,
                    spectate_panel_min TEXT,
                    spectate_panel_max TEXT,
                    created_at INTEGER NOT NULL
                )
            """);
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS teams (
                    session_id TEXT NOT NULL,
                    color TEXT NOT NULL,
                    enabled INTEGER NOT NULL DEFAULT 1,
                    panel_min TEXT,
                    panel_max TEXT,
                    join_panel_min TEXT,
                    join_panel_max TEXT,
                    respawn_loc TEXT,
                    respawn_delay INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (session_id, color),
                    FOREIGN KEY (session_id) REFERENCES sessions(id) ON DELETE CASCADE
                )
            """);
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS player_stats (
                    uuid TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    kills INTEGER NOT NULL DEFAULT 0,
                    deaths INTEGER NOT NULL DEFAULT 0,
                    wins INTEGER NOT NULL DEFAULT 0,
                    losses INTEGER NOT NULL DEFAULT 0,
                    matches_played INTEGER NOT NULL DEFAULT 0,
                    rating REAL NOT NULL DEFAULT 1000.0,
                    updated_at INTEGER NOT NULL
                )
            """);
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS session_stats (
                    uuid TEXT NOT NULL,
                    session_id TEXT NOT NULL,
                    kills INTEGER NOT NULL DEFAULT 0,
                    deaths INTEGER NOT NULL DEFAULT 0,
                    wins INTEGER NOT NULL DEFAULT 0,
                    losses INTEGER NOT NULL DEFAULT 0,
                    matches_played INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (uuid, session_id),
                    FOREIGN KEY (session_id) REFERENCES sessions(id) ON DELETE CASCADE
                )
            """);
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS match_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    session_id TEXT NOT NULL,
                    started_at INTEGER NOT NULL,
                    ended_at INTEGER,
                    winning_color TEXT,
                    pvp_mode TEXT NOT NULL,
                    FOREIGN KEY (session_id) REFERENCES sessions(id)
                )
            """);
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS bet_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    match_id INTEGER NOT NULL,
                    player_uuid TEXT NOT NULL,
                    team_color TEXT NOT NULL,
                    amount REAL NOT NULL,
                    payout REAL NOT NULL DEFAULT 0,
                    FOREIGN KEY (match_id) REFERENCES match_history(id)
                )
            """);
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS plugin_state (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
            """);
            stmt.execute("INSERT OR IGNORE INTO plugin_state VALUES ('default_session', '')");

            // Migrations: add columns that may not exist in older databases
            addColumnIfNotExists(stmt, "sessions", "time_limit", "INTEGER NOT NULL DEFAULT 300");
            addColumnIfNotExists(stmt, "sessions", "invincibility_ticks", "INTEGER NOT NULL DEFAULT 60");
            addColumnIfNotExists(stmt, "sessions", "extra_health", "REAL NOT NULL DEFAULT 0");
            addColumnIfNotExists(stmt, "sessions", "clear_teams_on_end", "INTEGER NOT NULL DEFAULT 1");
            addColumnIfNotExists(stmt, "sessions", "spectate_panel_min", "TEXT");
            addColumnIfNotExists(stmt, "sessions", "spectate_panel_max", "TEXT");
            addColumnIfNotExists(stmt, "sessions", "lobby_loc", "TEXT");
            addColumnIfNotExists(stmt, "teams", "join_panel_min", "TEXT");
            addColumnIfNotExists(stmt, "teams", "join_panel_max", "TEXT");
            addColumnIfNotExists(stmt, "teams", "leave_panel_min", "TEXT");
            addColumnIfNotExists(stmt, "teams", "leave_panel_max", "TEXT");
        }
    }

    private void addColumnIfNotExists(Statement stmt, String table, String column, String type) {
        try {
            stmt.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        } catch (SQLException ignored) {
            // Column already exists
        }
    }

    public Connection getConnection() {
        return connection;
    }

    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                logger.info("Database connection closed.");
            }
        } catch (SQLException e) {
            logger.warning("Error closing database: " + e.getMessage());
        }
    }
}
