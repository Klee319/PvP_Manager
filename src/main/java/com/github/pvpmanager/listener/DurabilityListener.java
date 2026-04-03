package com.github.pvpmanager.listener;

import com.github.pvpmanager.manager.MatchManager;
import com.github.pvpmanager.manager.RegionManager;
import com.github.pvpmanager.manager.SessionManager;
import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemDamageEvent;

public class DurabilityListener implements Listener {
    private final SessionManager sessionManager;
    private final MatchManager matchManager;
    private final RegionManager regionManager;

    public DurabilityListener(SessionManager sessionManager, MatchManager matchManager, RegionManager regionManager) {
        this.sessionManager = sessionManager;
        this.matchManager = matchManager;
        this.regionManager = regionManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        Player player = event.getPlayer();
        String sessionId = matchManager.findPlayerMatchSession(player.getUniqueId());
        if (sessionId == null) return;

        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null || session.matchState() != MatchState.ACTIVE) return;
        if (session.isDurabilityLoss()) return;

        if (regionManager.isInRegion(player, session)) {
            event.setCancelled(true);
        }
    }
}
