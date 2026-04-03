package com.github.pvpmanager.database;

import com.github.pvpmanager.model.Bet;
import com.github.pvpmanager.model.TeamColor;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

public class BetRepository {
    private final DatabaseManager db;
    private final Logger logger;

    public BetRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger;
    }

    public long createMatchRecord(String sessionId, String pvpMode) {
        String sql = "INSERT INTO match_history (session_id, started_at, pvp_mode) VALUES (?, ?, ?)";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql,
                PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, sessionId);
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, pvpMode);
            ps.executeUpdate();
            ResultSet keys = ps.getGeneratedKeys();
            if (keys.next()) return keys.getLong(1);
        } catch (SQLException e) {
            logger.warning("Failed to create match record: " + e.getMessage());
        }
        return -1;
    }

    public void finishMatch(long matchId, String winningColor) {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "UPDATE match_history SET ended_at = ?, winning_color = ? WHERE id = ?")) {
            ps.setLong(1, System.currentTimeMillis());
            ps.setString(2, winningColor);
            ps.setLong(3, matchId);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to finish match record: " + e.getMessage());
        }
    }

    public void saveBetHistory(long matchId, Bet bet, double payout) {
        String sql = "INSERT INTO bet_history (match_id, player_uuid, team_color, amount, payout) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setLong(1, matchId);
            ps.setString(2, bet.playerId().toString());
            ps.setString(3, bet.teamColor().name());
            ps.setDouble(4, bet.amount());
            ps.setDouble(5, payout);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to save bet history: " + e.getMessage());
        }
    }

    public void saveBetHistoryBatch(long matchId, java.util.List<Bet> bets, Map<UUID, Double> payouts) {
        String sql = "INSERT INTO bet_history (match_id, player_uuid, team_color, amount, payout) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            for (Bet bet : bets) {
                ps.setLong(1, matchId);
                ps.setString(2, bet.playerId().toString());
                ps.setString(3, bet.teamColor().name());
                ps.setDouble(4, bet.amount());
                ps.setDouble(5, payouts.getOrDefault(bet.playerId(), 0.0));
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException e) {
            logger.warning("Failed to save bet history batch: " + e.getMessage());
        }
    }
}
