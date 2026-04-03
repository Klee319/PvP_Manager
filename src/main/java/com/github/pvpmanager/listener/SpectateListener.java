package com.github.pvpmanager.listener;

import com.github.pvpmanager.gui.SpectateGUI;
import com.github.pvpmanager.manager.RegionManager;
import com.github.pvpmanager.manager.SessionManager;
import com.github.pvpmanager.manager.SpectateManager;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.model.SpectatorData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerMoveEvent;

public class SpectateListener implements Listener {
    private final SpectateManager spectateManager;
    private final SessionManager sessionManager;
    private final RegionManager regionManager;

    public SpectateListener(SpectateManager spectateManager, SessionManager sessionManager, RegionManager regionManager) {
        this.spectateManager = spectateManager;
        this.sessionManager = sessionManager;
        this.regionManager = regionManager;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof SpectateGUI gui)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;

        int slot = event.getSlot();
        if (slot == SpectateGUI.START_SLOT) {
            player.closeInventory();
            gui.startSpectating(player);
        } else if (slot == SpectateGUI.STOP_SLOT) {
            player.closeInventory();
            gui.stopSpectating(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpectatorMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!spectateManager.isSpectating(player.getUniqueId())) return;

        // Only check on block change
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
            && event.getFrom().getBlockY() == event.getTo().getBlockY()
            && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }

        String sessionId = spectateManager.getSpectatingSession(player.getUniqueId());
        if (sessionId == null) return;

        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;

        if (!regionManager.isLocationInRegion(event.getTo(), session)) {
            // Teleport back to region center
            if (!session.regionIds().isEmpty() && session.worldName() != null) {
                World world = Bukkit.getWorld(session.worldName());
                if (world != null) {
                    Location center = regionManager.getRegionCenter(world, session.regionIds().getFirst());
                    if (center != null) {
                        player.teleport(center);
                        return;
                    }
                }
            }
            event.setCancelled(true);
        }
    }
}
