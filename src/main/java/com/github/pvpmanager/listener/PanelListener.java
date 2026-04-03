package com.github.pvpmanager.listener;

import com.github.pvpmanager.manager.MatchManager;
import com.github.pvpmanager.manager.SessionManager;
import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.model.Team;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

public class PanelListener implements Listener {
    private final Plugin plugin;
    private final SessionManager sessionManager;
    private final MatchManager matchManager;

    public PanelListener(Plugin plugin, SessionManager sessionManager, MatchManager matchManager) {
        this.plugin = plugin;
        this.sessionManager = sessionManager;
        this.matchManager = matchManager;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
            && event.getFrom().getBlockY() == event.getTo().getBlockY()
            && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }

        for (PvPSession session : sessionManager.allSessions()) {
            if (session.matchState() != MatchState.IDLE) continue;

            // Must have at least 2 enabled teams with members
            int teamsWithMembers = 0;
            boolean allReady = true;

            for (Team team : session.enabledTeams()) {
                if (team.members().isEmpty()) continue;
                if (team.panelMin() == null || team.panelMax() == null) {
                    allReady = false;
                    continue;
                }
                teamsWithMembers++;

                for (UUID uuid : team.members()) {
                    Player p = Bukkit.getPlayer(uuid);
                    if (p == null || !p.isOnline() || !team.isInPanel(p.getLocation())) {
                        allReady = false;
                        break;
                    }
                }
                if (!allReady) break;
            }

            // Need at least 2 teams with members AND all on panels
            if (teamsWithMembers >= 2 && allReady) {
                matchManager.startCountdown(session);
            }
        }
    }
}
