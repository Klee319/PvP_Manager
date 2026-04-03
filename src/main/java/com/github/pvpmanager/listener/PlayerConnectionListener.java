package com.github.pvpmanager.listener;

import com.github.pvpmanager.manager.*;
import com.github.pvpmanager.model.Match;
import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.model.TeamColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class PlayerConnectionListener implements Listener {
    private final SessionManager sessionManager;
    private final MatchManager matchManager;
    private final TeamManager teamManager;
    private final BetManager betManager;
    private final DisplayManager displayManager;
    private final SpectateManager spectateManager;

    public PlayerConnectionListener(SessionManager sessionManager, MatchManager matchManager,
                                     TeamManager teamManager, BetManager betManager,
                                     DisplayManager displayManager, SpectateManager spectateManager) {
        this.sessionManager = sessionManager;
        this.matchManager = matchManager;
        this.teamManager = teamManager;
        this.betManager = betManager;
        this.displayManager = displayManager;
        this.spectateManager = spectateManager;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // Stop spectating
        if (spectateManager.isSpectating(uuid)) {
            spectateManager.stopSpectating(player);
        }

        // Handle active match - remove from Match.aliveMembers and check win
        String matchSession = matchManager.findPlayerMatchSession(uuid);
        if (matchSession != null) {
            matchManager.onPlayerDisconnect(uuid, matchSession);
        }

        // If countdown is active, cancel it
        for (PvPSession session : sessionManager.allSessions()) {
            if (session.matchState() == MatchState.COUNTDOWN || session.matchState() == MatchState.WAITING) {
                if (session.findPlayerTeam(uuid) != null) {
                    matchManager.cancelCountdown(session);
                }
            }
        }

        // Remove from teams using TeamManager (properly cleans tab list)
        // Only if not in an active match, to preserve reconnect grace
        if (matchSession == null) {
            for (PvPSession session : sessionManager.allSessions()) {
                teamManager.exitTeam(player, session.id());
            }
        }

        // Cleanup displays
        displayManager.removeDisplaysForPlayer(uuid);
        displayManager.hideBossBars(player);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // Attempt reconnect to active match
        matchManager.rejoinMatch(event.getPlayer());
        // Refund pending offline bets if any (handled by BetManager on next bet resolution)
    }
}
