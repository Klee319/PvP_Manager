package com.github.pvpmanager.listener;

import com.github.pvpmanager.manager.MatchManager;
import com.github.pvpmanager.manager.RegionManager;
import com.github.pvpmanager.manager.SessionManager;
import com.github.pvpmanager.manager.SpectateManager;
import com.github.pvpmanager.model.Match;
import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class RegionListener implements Listener {
    private final SessionManager sessionManager;
    private final MatchManager matchManager;
    private final RegionManager regionManager;
    private final SpectateManager spectateManager;

    public RegionListener(SessionManager sessionManager, MatchManager matchManager,
                           RegionManager regionManager, SpectateManager spectateManager) {
        this.sessionManager = sessionManager;
        this.matchManager = matchManager;
        this.regionManager = regionManager;
        this.spectateManager = spectateManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
            && event.getFrom().getBlockY() == event.getTo().getBlockY()
            && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }

        Player player = event.getPlayer();

        // Skip OPs and spectators managed by SpectateManager (they have their own listener)
        if (player.isOp() || spectateManager.isSpectating(player.getUniqueId())) return;

        String sessionId = matchManager.findPlayerMatchSession(player.getUniqueId());

        if (sessionId != null) {
            // Player is a match participant
            handleParticipantMove(event, player, sessionId);
        } else {
            // Player is NOT a match participant - check if they're intruding into an active region
            handleIntruderCheck(event, player);
        }
    }

    private void handleParticipantMove(PlayerMoveEvent event, Player player, String sessionId) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null || session.matchState() != MatchState.ACTIVE) return;

        Match match = matchManager.getActiveMatch(sessionId);
        if (match == null || match.getPlayerTeam(player.getUniqueId()) == null) return;

        boolean wasInRegion = regionManager.isLocationInRegion(event.getFrom(), session);
        boolean nowInRegion = regionManager.isLocationInRegion(event.getTo(), session);
        if (!wasInRegion || nowInRegion) return;

        // Eliminated (SPECTATOR/lives=0): just teleport back
        if (player.getGameMode() == GameMode.SPECTATOR || !match.isAlive(player.getUniqueId())) {
            teleportToRegionCenter(player, session);
            event.setCancelled(true);
            return;
        }

        // Active player leaving: penalty
        matchManager.applyPenalty(player, sessionId);
        event.setCancelled(true);
    }

    private void handleIntruderCheck(PlayerMoveEvent event, Player player) {
        for (PvPSession session : sessionManager.allSessions()) {
            if (session.matchState() != MatchState.ACTIVE) continue;

            // Only check if moving INTO the region (was outside, now inside)
            boolean wasInRegion = regionManager.isLocationInRegion(event.getFrom(), session);
            boolean nowInRegion = regionManager.isLocationInRegion(event.getTo(), session);
            if (wasInRegion || !nowInRegion) continue;

            // Player is entering an active PvP region without being a participant
            // Check if they're a member of any team in this session (could be eliminated)
            Set<UUID> allMembers = new HashSet<>();
            for (var team : session.teams().values()) {
                allMembers.addAll(team.members());
            }
            if (allMembers.contains(player.getUniqueId())) continue;

            // Intruder: block entry
            event.setCancelled(true);
            MessageUtil.send(player, "<red>試合中のエリアには入れません！");
            return;
        }
    }

    private void teleportToRegionCenter(Player player, PvPSession session) {
        if (!session.regionIds().isEmpty() && session.worldName() != null) {
            World world = Bukkit.getWorld(session.worldName());
            if (world != null) {
                Location center = regionManager.getRegionCenter(world, session.regionIds().getFirst());
                if (center != null) {
                    player.teleport(center);
                }
            }
        }
    }
}
