package com.github.pvpmanager.manager;

import com.github.pvpmanager.config.PluginConfig;
import com.github.pvpmanager.database.SessionRepository;
import com.github.pvpmanager.event.TeamJoinEvent;
import com.github.pvpmanager.model.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;

import java.util.UUID;

public class TeamManager {
    private final SessionManager sessionManager;
    private final SessionRepository sessionRepo;
    private final PluginConfig config;

    public TeamManager(SessionManager sessionManager, SessionRepository sessionRepo, PluginConfig config) {
        this.sessionManager = sessionManager;
        this.sessionRepo = sessionRepo;
        this.config = config;
    }

    public void reregisterAllTabTeams() {
        for (PvPSession session : sessionManager.allSessions()) {
            for (var entry : session.teams().entrySet()) {
                ensureTabTeamExists(session, entry.getKey());
            }
        }
    }

    public Team createTeam(String sessionId, TeamColor color) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return null;
        if (session.getTeam(color) != null) return null;
        Team team = session.createTeam(color);
        sessionRepo.saveTeam(team);
        ensureTabTeamExists(session, team.color());
        return team;
    }

    public boolean deleteTeam(String sessionId, TeamColor color) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return false;
        Team team = session.removeTeam(color);
        if (team == null) return false;
        for (UUID uuid : team.members()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) removeFromTabTeam(p, session, color);
        }
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = generateTeamName(session.id(), color);
        org.bukkit.scoreboard.Team sbTeam = scoreboard.getTeam(teamName);
        if (sbTeam != null) sbTeam.unregister();

        sessionRepo.deleteTeam(sessionId, color);
        return true;
    }

    public boolean joinTeam(Player player, String sessionId, TeamColor color) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return false;
        Team team = session.getTeam(color);
        if (team == null || !team.isEnabled()) return false;

        if (session.maxPlayersPerTeam() > 0 && team.memberCount() >= session.maxPlayersPerTeam()) {
            return false;
        }

        TeamJoinEvent event = new TeamJoinEvent(player, sessionId, color);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;

        exitTeam(player, sessionId);

        team.addMember(player.getUniqueId());
        addToTabTeam(player, session, color);
        return true;
    }

    public boolean exitTeam(Player player, String sessionId) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return false;
        for (var entry : session.teams().entrySet()) {
            if (entry.getValue().removeMember(player.getUniqueId())) {
                removeFromTabTeam(player, session, entry.getKey());
                return true;
            }
        }
        return false;
    }

    public TeamColor getPlayerTeam(UUID uuid, String sessionId) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return null;
        return session.findPlayerTeam(uuid);
    }

    public void setPanel(String sessionId, TeamColor color, Location min, Location max) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;
        Team team = session.getTeam(color);
        if (team == null) return;
        team.setPanel(min, max);
        sessionRepo.saveTeam(team);
    }

    public void setJoinPanel(String sessionId, TeamColor color, Location min, Location max) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;
        Team team = session.getTeam(color);
        if (team == null) return;
        team.setJoinPanel(min, max);
        sessionRepo.saveTeam(team);
    }

    public void setLeavePanel(String sessionId, TeamColor color, Location min, Location max) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;
        Team team = session.getTeam(color);
        if (team == null) return;
        team.setLeavePanel(min, max);
        sessionRepo.saveTeam(team);
    }

    public void setRespawn(String sessionId, TeamColor color, Location loc, int delay) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;
        Team team = session.getTeam(color);
        if (team == null) return;
        team.setRespawnPoint(loc);
        team.setRespawnDelay(delay);
        sessionRepo.saveTeam(team);
    }

    public boolean areAllMembersOnPanel(PvPSession session, TeamColor color) {
        Team team = session.getTeam(color);
        if (team == null || team.members().isEmpty()) return false;
        for (UUID uuid : team.members()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline()) return false;
            if (!team.isInPanel(p.getLocation())) return false;
        }
        return true;
    }

    private void ensureTabTeamExists(PvPSession session, TeamColor color) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = generateTeamName(session.id(), color);
        org.bukkit.scoreboard.Team sbTeam = scoreboard.getTeam(teamName);
        if (sbTeam == null) {
            sbTeam = scoreboard.registerNewTeam(teamName);
        }
        // Use exact NamedTextColor mapping instead of nearestTo
        NamedTextColor namedColor = toNamedTextColor(color);
        sbTeam.color(namedColor);
        sbTeam.prefix(Component.text("[" + color.name().charAt(0) + "] ", color.textColor()));
    }

    private void addToTabTeam(Player player, PvPSession session, TeamColor color) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = generateTeamName(session.id(), color);
        org.bukkit.scoreboard.Team sbTeam = scoreboard.getTeam(teamName);
        if (sbTeam == null) {
            ensureTabTeamExists(session, color);
            sbTeam = scoreboard.getTeam(teamName);
        }
        if (sbTeam != null) {
            sbTeam.addEntry(player.getName());
        }
    }

    private void removeFromTabTeam(Player player, PvPSession session, TeamColor color) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        String teamName = generateTeamName(session.id(), color);
        org.bukkit.scoreboard.Team sbTeam = scoreboard.getTeam(teamName);
        if (sbTeam != null) {
            sbTeam.removeEntry(player.getName());
        }
    }

    private String generateTeamName(String sessionId, TeamColor color) {
        // Sort prefix (00-09) ensures tab list grouping by team
        String sortPrefix = String.format("%02d", color.ordinal());
        String raw = sortPrefix + "_" + sessionId + "_" + color.name().toLowerCase();
        if (raw.length() <= 16) return raw;
        // Hash session ID to avoid collision
        int hash = sessionId.hashCode() & 0x7FFFFFFF;
        String hashStr = Integer.toString(hash, 36);
        if (hashStr.length() > 4) hashStr = hashStr.substring(0, 4);
        return sortPrefix + hashStr + "_" + color.name().substring(0, Math.min(color.name().length(), 5)).toLowerCase();
    }

    private NamedTextColor toNamedTextColor(TeamColor color) {
        return switch (color) {
            case RED -> NamedTextColor.RED;
            case BLUE -> NamedTextColor.BLUE;
            case GREEN -> NamedTextColor.GREEN;
            case YELLOW -> NamedTextColor.YELLOW;
            case PURPLE -> NamedTextColor.DARK_PURPLE;
            case WHITE -> NamedTextColor.WHITE;
            case AQUA -> NamedTextColor.AQUA;
            case ORANGE -> NamedTextColor.GOLD;
            case PINK -> NamedTextColor.LIGHT_PURPLE;
            case BLACK -> NamedTextColor.DARK_GRAY;
        };
    }
}
