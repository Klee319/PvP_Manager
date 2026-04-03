package com.github.pvpmanager.database;

import com.github.pvpmanager.model.*;
import com.github.pvpmanager.util.LocationUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

public class SessionRepository {
    private final DatabaseManager db;
    private final Logger logger;

    public SessionRepository(DatabaseManager db, Logger logger) {
        this.db = db;
        this.logger = logger;
    }

    public void saveSession(PvPSession session) {
        String sql = """
            INSERT OR REPLACE INTO sessions
            (id, world_name, pvp_mode, life_count, rated_mode, durability, penalty, bet_mode, bet_fee, max_players_per_team, time_limit, region_ids, lobby_loc, invincibility_ticks, extra_health, clear_teams_on_end, spectate_panel_min, spectate_panel_max, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, session.id());
            ps.setString(2, session.worldName() != null ? session.worldName() : "");
            ps.setString(3, session.pvpMode().name());
            ps.setInt(4, session.lifeCount());
            ps.setInt(5, session.isRatedMode() ? 1 : 0);
            ps.setInt(6, session.isDurabilityLoss() ? 1 : 0);
            ps.setInt(7, session.isPenaltyEnabled() ? 1 : 0);
            ps.setString(8, session.betMode().name());
            ps.setInt(9, session.betFeePercent());
            ps.setInt(10, session.maxPlayersPerTeam());
            ps.setInt(11, session.timeLimitSeconds());
            ps.setString(12, String.join(",", session.regionIds()));
            ps.setString(13, LocationUtil.serialize(session.lobbyLocation()));
            ps.setInt(14, session.invincibilityTicks());
            ps.setDouble(15, session.extraHealth());
            ps.setInt(16, session.isClearTeamsOnEnd() ? 1 : 0);
            ps.setString(17, LocationUtil.serializeBlock(session.spectatePanelMin()));
            ps.setString(18, LocationUtil.serializeBlock(session.spectatePanelMax()));
            ps.setLong(19, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to save session " + session.id() + ": " + e.getMessage());
        }
    }

    public void deleteSession(String id) {
        try (PreparedStatement ps = db.getConnection().prepareStatement("DELETE FROM sessions WHERE id = ?")) {
            ps.setString(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to delete session " + id + ": " + e.getMessage());
        }
    }

    public List<PvPSession> loadAllSessions() {
        List<PvPSession> sessions = new ArrayList<>();
        try (Statement stmt = db.getConnection().createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM sessions")) {
            while (rs.next()) {
                PvPSession s = new PvPSession(rs.getString("id"));
                s.setWorldName(rs.getString("world_name"));
                s.setPvpMode(PvPMode.valueOf(rs.getString("pvp_mode")));
                s.setLifeCount(rs.getInt("life_count"));
                s.setRatedMode(rs.getInt("rated_mode") == 1);
                s.setDurabilityLoss(rs.getInt("durability") == 1);
                s.setPenaltyEnabled(rs.getInt("penalty") == 1);
                s.setBetMode(BetMode.valueOf(rs.getString("bet_mode")));
                s.setBetFeePercent(rs.getInt("bet_fee"));
                s.setMaxPlayersPerTeam(rs.getInt("max_players_per_team"));
                try { s.setTimeLimitSeconds(rs.getInt("time_limit")); } catch (SQLException ignored) {}
                try { s.setInvincibilityTicks(rs.getInt("invincibility_ticks")); } catch (SQLException ignored) {}
                try { s.setExtraHealth(rs.getDouble("extra_health")); } catch (SQLException ignored) {}
                try { s.setClearTeamsOnEnd(rs.getInt("clear_teams_on_end") == 1); } catch (SQLException ignored) {}
                try {
                    s.setSpectatePanel(
                        LocationUtil.deserializeBlock(rs.getString("spectate_panel_min")),
                        LocationUtil.deserializeBlock(rs.getString("spectate_panel_max")));
                } catch (SQLException ignored) {}
                String regions = rs.getString("region_ids");
                if (!regions.isEmpty()) {
                    s.setRegionIds(List.of(regions.split(",")));
                }
                try {
                    String lobbyLoc = rs.getString("lobby_loc");
                    s.setLobbyLocation(LocationUtil.deserialize(lobbyLoc));
                } catch (SQLException ignored) {
                    // Column may not exist in older databases
                }
                sessions.add(s);
            }
        } catch (SQLException e) {
            logger.warning("Failed to load sessions: " + e.getMessage());
        }
        return sessions;
    }

    public void saveTeam(Team team) {
        String sql = """
            INSERT OR REPLACE INTO teams
            (session_id, color, enabled, panel_min, panel_max, join_panel_min, join_panel_max, leave_panel_min, leave_panel_max, respawn_loc, respawn_delay)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
            ps.setString(1, team.sessionId());
            ps.setString(2, team.color().name());
            ps.setInt(3, team.isEnabled() ? 1 : 0);
            ps.setString(4, LocationUtil.serializeBlock(team.panelMin()));
            ps.setString(5, LocationUtil.serializeBlock(team.panelMax()));
            ps.setString(6, LocationUtil.serializeBlock(team.joinPanelMin()));
            ps.setString(7, LocationUtil.serializeBlock(team.joinPanelMax()));
            ps.setString(8, LocationUtil.serializeBlock(team.leavePanelMin()));
            ps.setString(9, LocationUtil.serializeBlock(team.leavePanelMax()));
            ps.setString(10, LocationUtil.serialize(team.respawnPoint()));
            ps.setInt(11, team.respawnDelay());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to save team: " + e.getMessage());
        }
    }

    public void deleteTeam(String sessionId, TeamColor color) {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "DELETE FROM teams WHERE session_id = ? AND color = ?")) {
            ps.setString(1, sessionId);
            ps.setString(2, color.name());
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to delete team: " + e.getMessage());
        }
    }

    public void loadTeams(PvPSession session) {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "SELECT * FROM teams WHERE session_id = ?")) {
            ps.setString(1, session.id());
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                TeamColor color = TeamColor.valueOf(rs.getString("color"));
                Team team = session.createTeam(color);
                team.setEnabled(rs.getInt("enabled") == 1);
                team.setPanel(
                    LocationUtil.deserializeBlock(rs.getString("panel_min")),
                    LocationUtil.deserializeBlock(rs.getString("panel_max"))
                );
                team.setJoinPanel(
                    LocationUtil.deserializeBlock(rs.getString("join_panel_min")),
                    LocationUtil.deserializeBlock(rs.getString("join_panel_max"))
                );
                try {
                    team.setLeavePanel(
                        LocationUtil.deserializeBlock(rs.getString("leave_panel_min")),
                        LocationUtil.deserializeBlock(rs.getString("leave_panel_max"))
                    );
                } catch (SQLException ignored) {}
                team.setRespawnPoint(LocationUtil.deserialize(rs.getString("respawn_loc")));
                team.setRespawnDelay(rs.getInt("respawn_delay"));
            }
        } catch (SQLException e) {
            logger.warning("Failed to load teams for session " + session.id() + ": " + e.getMessage());
        }
    }

    public String getDefaultSessionId() {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "SELECT value FROM plugin_state WHERE key = 'default_session'")) {
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return rs.getString("value");
        } catch (SQLException e) {
            logger.warning("Failed to get default session: " + e.getMessage());
        }
        return "";
    }

    public void setDefaultSessionId(String id) {
        try (PreparedStatement ps = db.getConnection().prepareStatement(
                "INSERT OR REPLACE INTO plugin_state VALUES ('default_session', ?)")) {
            ps.setString(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            logger.warning("Failed to set default session: " + e.getMessage());
        }
    }
}
