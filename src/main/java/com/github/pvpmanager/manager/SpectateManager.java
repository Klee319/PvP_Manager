package com.github.pvpmanager.manager;

import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.model.SpectatorData;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SpectateManager {
    private final Plugin plugin;
    private final RegionManager regionManager;
    private final Map<UUID, SpectatorData> spectators = new ConcurrentHashMap<>();

    public SpectateManager(Plugin plugin, RegionManager regionManager) {
        this.plugin = plugin;
        this.regionManager = regionManager;
    }

    public enum SpectateResult { SUCCESS, ALREADY_SPECTATING, NO_ACTIVE_MATCH }

    public SpectateResult startSpectating(Player player, PvPSession session) {
        if (isSpectating(player.getUniqueId())) return SpectateResult.ALREADY_SPECTATING;
        if (session.matchState() != MatchState.ACTIVE) {
            return SpectateResult.NO_ACTIVE_MATCH;
        }

        SpectatorData data = new SpectatorData(
            player.getUniqueId(),
            session.id(),
            player.getGameMode(),
            player.getLocation().clone()
        );
        spectators.put(player.getUniqueId(), data);

        // Teleport to region center
        if (!session.regionIds().isEmpty() && session.worldName() != null) {
            var world = Bukkit.getWorld(session.worldName());
            if (world != null) {
                Location center = regionManager.getRegionCenter(world, session.regionIds().getFirst());
                if (center != null) {
                    player.teleport(center);
                }
            }
        }

        player.setGameMode(GameMode.SPECTATOR);
        return SpectateResult.SUCCESS;
    }

    public boolean stopSpectating(Player player) {
        SpectatorData data = spectators.remove(player.getUniqueId());
        if (data == null) return false;

        player.setGameMode(data.previousGameMode());
        // Teleport to lobby if available, otherwise to previous location
        Location lobbyLoc = getLobbyForSession(data.sessionId());
        if (lobbyLoc != null) {
            player.teleport(lobbyLoc);
        } else {
            player.teleport(data.previousLocation());
        }
        return true;
    }

    private SessionManager sessionManagerRef;

    public void setSessionManager(SessionManager sm) {
        this.sessionManagerRef = sm;
    }

    private Location getLobbyForSession(String sessionId) {
        if (sessionManagerRef == null) return null;
        var session = sessionManagerRef.getSession(sessionId);
        return session != null ? session.lobbyLocation() : null;
    }

    public boolean isSpectating(UUID uuid) {
        return spectators.containsKey(uuid);
    }

    public SpectatorData getSpectatorData(UUID uuid) {
        return spectators.get(uuid);
    }

    public String getSpectatingSession(UUID uuid) {
        SpectatorData data = spectators.get(uuid);
        return data != null ? data.sessionId() : null;
    }

    public List<UUID> getSpectators(String sessionId) {
        List<UUID> result = new ArrayList<>();
        for (var entry : spectators.entrySet()) {
            if (entry.getValue().sessionId().equals(sessionId)) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    public void removeAllSpectators() {
        for (UUID uuid : new ArrayList<>(spectators.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                stopSpectating(player);
            } else {
                spectators.remove(uuid);
            }
        }
    }

    public void removeSessionSpectators(String sessionId) {
        for (UUID uuid : getSpectators(sessionId)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                stopSpectating(player);
            } else {
                spectators.remove(uuid);
            }
        }
    }

    public void removeSessionSpectatorsToLobby(String sessionId, Location lobbyLocation) {
        for (UUID uuid : getSpectators(sessionId)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                SpectatorData data = spectators.remove(uuid);
                if (data != null) {
                    player.setGameMode(data.previousGameMode());
                    if (lobbyLocation != null) {
                        player.teleport(lobbyLocation);
                    } else {
                        player.teleport(data.previousLocation());
                    }
                }
            } else {
                spectators.remove(uuid);
            }
        }
    }
}
