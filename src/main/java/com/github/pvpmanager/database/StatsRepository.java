package com.github.pvpmanager.database;

import com.github.pvpmanager.model.PlayerStats;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

public class StatsRepository {
    private final DatabaseManager db;
    private final Logger logger;

    public StatsRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger;
    }

    public PlayerStats loadStats(UUID uuid) {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "SELECT * FROM player_stats WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return new PlayerStats(
                    uuid, rs.getString("name"),
                    rs.getInt("kills"), rs.getInt("deaths"),
                    rs.getInt("wins"), rs.getInt("losses"),
                    rs.getInt("matches_played"), rs.getDouble("rating")
                );
            }
        } catch (SQLException e) {
            logger.warning("Failed to load stats for " + uuid + ": " + e.getMessage());
        }
        return null;
    }

    public PlayerStats loadStatsByName(String name) {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "SELECT * FROM player_stats WHERE name = ? COLLATE NOCASE")) {
            ps.setString(1, name);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return new PlayerStats(
                    UUID.fromString(rs.getString("uuid")), rs.getString("name"),
                    rs.getInt("kills"), rs.getInt("deaths"),
                    rs.getInt("wins"), rs.getInt("losses"),
                    rs.getInt("matches_played"), rs.getDouble("rating")
                );
            }
        } catch (SQLException e) {
            logger.warning("Failed to load stats for " + name + ": " + e.getMessage());
        }
        return null;
    }

    public void saveStats(PlayerStats stats) {
        String sql = """
            INSERT OR REPLACE INTO player_stats
            (uuid, name, kills, deaths, wins, losses, matches_played, rating, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, stats.uuid().toString());
            ps.setString(2, stats.name());
            ps.setInt(3, stats.kills());
            ps.setInt(4, stats.deaths());
            ps.setInt(5, stats.wins());
            ps.setInt(6, stats.losses());
            ps.setInt(7, stats.matchesPlayed());
            ps.setDouble(8, stats.rating());
            ps.setLong(9, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to save stats: " + e.getMessage());
        }
    }

    public List<PlayerStats> getTopRankings(int limit) {
        List<PlayerStats> list = new ArrayList<>();
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "SELECT * FROM player_stats ORDER BY rating DESC LIMIT ?")) {
            ps.setInt(1, limit);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new PlayerStats(
                    UUID.fromString(rs.getString("uuid")), rs.getString("name"),
                    rs.getInt("kills"), rs.getInt("deaths"),
                    rs.getInt("wins"), rs.getInt("losses"),
                    rs.getInt("matches_played"), rs.getDouble("rating")
                ));
            }
        } catch (SQLException e) {
            logger.warning("Failed to load rankings: " + e.getMessage());
        }
        return list;
    }

    public PlayerStats loadSessionStats(UUID uuid, String sessionId) {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "SELECT ss.*, ps.name FROM session_stats ss JOIN player_stats ps ON ss.uuid = ps.uuid WHERE ss.uuid = ? AND ss.session_id = ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, sessionId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return new PlayerStats(
                    uuid, rs.getString("name"),
                    rs.getInt("kills"), rs.getInt("deaths"),
                    rs.getInt("wins"), rs.getInt("losses"),
                    rs.getInt("matches_played"), 0
                );
            }
        } catch (SQLException e) {
            logger.warning("Failed to load session stats: " + e.getMessage());
        }
        return null;
    }

    public void updateSessionStats(UUID uuid, String sessionId, int kills, int deaths, boolean won) {
        String sql = """
            INSERT INTO session_stats (uuid, session_id, kills, deaths, wins, losses, matches_played)
            VALUES (?, ?, ?, ?, ?, ?, 1)
            ON CONFLICT(uuid, session_id) DO UPDATE SET
                kills = kills + ?,
                deaths = deaths + ?,
                wins = wins + ?,
                losses = losses + ?,
                matches_played = matches_played + 1
        """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, sessionId);
            ps.setInt(3, kills);
            ps.setInt(4, deaths);
            ps.setInt(5, won ? 1 : 0);
            ps.setInt(6, won ? 0 : 1);
            ps.setInt(7, kills);
            ps.setInt(8, deaths);
            ps.setInt(9, won ? 1 : 0);
            ps.setInt(10, won ? 0 : 1);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to update session stats: " + e.getMessage());
        }
    }

    public List<PlayerStats> getSessionRankings(String sessionId, int limit) {
        List<PlayerStats> list = new ArrayList<>();
        try (PreparedStatement ps = db.getConnection().prepareStatement("""
                SELECT ss.*, ps.name, ps.rating FROM session_stats ss
                JOIN player_stats ps ON ss.uuid = ps.uuid
                WHERE ss.session_id = ?
                ORDER BY ss.wins DESC, ss.kills DESC
                LIMIT ?
            """)) {
            ps.setString(1, sessionId);
            ps.setInt(2, limit);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new PlayerStats(
                    UUID.fromString(rs.getString("uuid")), rs.getString("name"),
                    rs.getInt("kills"), rs.getInt("deaths"),
                    rs.getInt("wins"), rs.getInt("losses"),
                    rs.getInt("matches_played"), rs.getDouble("rating")
                ));
            }
        } catch (SQLException e) {
            logger.warning("Failed to load session rankings: " + e.getMessage());
        }
        return list;
    }
}
