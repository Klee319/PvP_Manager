package com.github.pvpmanager.model;

import org.bukkit.Location;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Team {
    private final TeamColor color;
    private final String sessionId;
    private volatile boolean enabled;
    private volatile Location panelMin;
    private volatile Location panelMax;
    private volatile Location joinPanelMin;
    private volatile Location joinPanelMax;
    private volatile Location leavePanelMin;
    private volatile Location leavePanelMax;
    private volatile Location respawnPoint;
    private volatile int respawnDelay;
    private final Set<UUID> members = ConcurrentHashMap.newKeySet();

    public Team(TeamColor color, String sessionId) {
        this.color = color;
        this.sessionId = sessionId;
        this.enabled = true;
        this.respawnDelay = 0;
    }

    public TeamColor color() { return color; }
    public String sessionId() { return sessionId; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public Location panelMin() { return panelMin; }
    public Location panelMax() { return panelMax; }
    public void setPanel(Location min, Location max) {
        this.panelMin = min;
        this.panelMax = max;
    }

    public Location joinPanelMin() { return joinPanelMin; }
    public Location joinPanelMax() { return joinPanelMax; }
    public void setJoinPanel(Location min, Location max) {
        this.joinPanelMin = min;
        this.joinPanelMax = max;
    }

    public Location leavePanelMin() { return leavePanelMin; }
    public Location leavePanelMax() { return leavePanelMax; }
    public void setLeavePanel(Location min, Location max) {
        this.leavePanelMin = min;
        this.leavePanelMax = max;
    }

    public Location respawnPoint() { return respawnPoint; }
    public void setRespawnPoint(Location loc) { this.respawnPoint = loc; }
    public int respawnDelay() { return respawnDelay; }
    public void setRespawnDelay(int ticks) { this.respawnDelay = ticks; }

    public Set<UUID> members() { return Collections.unmodifiableSet(members); }
    public int memberCount() { return members.size(); }

    public boolean addMember(UUID uuid) { return members.add(uuid); }
    public boolean removeMember(UUID uuid) { return members.remove(uuid); }
    public boolean isMember(UUID uuid) { return members.contains(uuid); }

    public boolean isInPanel(Location loc) {
        if (panelMin == null || panelMax == null) return false;
        return isInBox(loc, panelMin, panelMax);
    }

    public boolean isInJoinPanel(Location loc) {
        if (joinPanelMin == null || joinPanelMax == null) return false;
        return isInBox(loc, joinPanelMin, joinPanelMax);
    }

    public boolean isInLeavePanel(Location loc) {
        if (leavePanelMin == null || leavePanelMax == null) return false;
        return isInBox(loc, leavePanelMin, leavePanelMax);
    }

    private boolean isInBox(Location loc, Location min, Location max) {
        if (loc.getWorld() == null || min.getWorld() == null || !loc.getWorld().equals(min.getWorld())) return false;
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        double minX = Math.min(min.getX(), max.getX());
        double maxX = Math.max(min.getX(), max.getX()) + 1;
        double minY = Math.min(min.getY(), max.getY());
        double maxY = Math.max(min.getY(), max.getY()) + 2; // +2 to allow jumping on panel
        double minZ = Math.min(min.getZ(), max.getZ());
        double maxZ = Math.max(min.getZ(), max.getZ()) + 1;
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }
}
