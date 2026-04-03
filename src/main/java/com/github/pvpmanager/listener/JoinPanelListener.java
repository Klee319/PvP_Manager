package com.github.pvpmanager.listener;

import com.github.pvpmanager.manager.DisplayManager;
import com.github.pvpmanager.manager.SessionManager;
import com.github.pvpmanager.manager.SpectateManager;
import com.github.pvpmanager.manager.TeamManager;
import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.model.Team;
import com.github.pvpmanager.model.TeamColor;
import com.github.pvpmanager.util.MessageUtil;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.Plugin;

public class JoinPanelListener implements Listener {
    private final Plugin plugin;
    private final SessionManager sessionManager;
    private final TeamManager teamManager;
    private final SpectateManager spectateManager;
    private final DisplayManager displayManager;

    public JoinPanelListener(Plugin plugin, SessionManager sessionManager, TeamManager teamManager,
                              SpectateManager spectateManager, DisplayManager displayManager) {
        this.plugin = plugin;
        this.sessionManager = sessionManager;
        this.teamManager = teamManager;
        this.spectateManager = spectateManager;
        this.displayManager = displayManager;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
            && event.getFrom().getBlockY() == event.getTo().getBlockY()
            && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }

        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR) return;

        for (PvPSession session : sessionManager.allSessions()) {
            // Spectate panel: works during ACTIVE matches
            if (session.matchState() == MatchState.ACTIVE) {
                if (session.isOnSpectatePanel(player.getLocation())) {
                    if (!spectateManager.isSpectating(player.getUniqueId())) {
                        var result = spectateManager.startSpectating(player, session);
                        if (result == SpectateManager.SpectateResult.SUCCESS) {
                            MessageUtil.send(player, "<green>観戦を開始しました: " + MessageUtil.escape(session.id()));
                        }
                    }
                    return;
                }
            }

            // Join/Leave panels: only when not active
            if (session.matchState() == MatchState.ACTIVE || session.matchState() == MatchState.COUNTDOWN) continue;
            for (var entry : session.teams().entrySet()) {
                Team team = entry.getValue();
                if (!team.isEnabled()) continue;

                // Leave panel check
                if (team.leavePanelMin() != null && team.leavePanelMax() != null
                    && team.isInLeavePanel(player.getLocation())) {
                    if (team.isMember(player.getUniqueId())) {
                        if (teamManager.exitTeam(player, session.id())) {
                            MessageUtil.send(player, "<yellow>チームから脱退しました: <" + entry.getKey().name().toLowerCase() + ">"
                                + MessageUtil.escape(entry.getKey().name()));
                        }
                    }
                    return;
                }

                // Join panel check
                if (team.joinPanelMin() == null || team.joinPanelMax() == null) continue;

                if (team.isInJoinPanel(player.getLocation())) {
                    if (team.isMember(player.getUniqueId())) return;

                    TeamColor currentTeam = session.findPlayerTeam(player.getUniqueId());
                    if (currentTeam == entry.getKey()) return;

                    if (teamManager.joinTeam(player, session.id(), entry.getKey())) {
                        MessageUtil.send(player, "<green>チームに参加しました: <" + entry.getKey().name().toLowerCase() + ">"
                            + MessageUtil.escape(entry.getKey().name()) + "!");
                    }
                    return;
                }
            }
        }
    }
}
