package com.github.pvpmanager.model;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PvPSession {
    private final String id;
    private volatile String worldName;
    private volatile PvPMode pvpMode;
    private volatile int lifeCount;
    private volatile boolean ratedMode;
    private volatile boolean durabilityLoss;
    private volatile boolean penaltyEnabled;
    private volatile BetMode betMode;
    private volatile int betFeePercent;
    private volatile int maxPlayersPerTeam;
    private volatile int timeLimitSeconds;
    private volatile MatchState matchState;
    private volatile org.bukkit.Location lobbyLocation;
    private volatile int invincibilityTicks;
    private volatile double extraHealth;
    private volatile boolean clearTeamsOnEnd;
    private volatile org.bukkit.Location spectatePanelMin;
    private volatile org.bukkit.Location spectatePanelMax;
    private final List<String> regionIds = Collections.synchronizedList(new ArrayList<>());
    private final Map<TeamColor, Team> teams = new ConcurrentHashMap<>();

    public PvPSession(String id) {
        this.id = id;
        this.pvpMode = PvPMode.DEATH;
        this.lifeCount = 1;
        this.ratedMode = true;
        this.durabilityLoss = true;
        this.penaltyEnabled = false;
        this.betMode = BetMode.SHARE;
        this.betFeePercent = 0;
        this.maxPlayersPerTeam = 0;
        this.timeLimitSeconds = 300;
        this.matchState = MatchState.IDLE;
        this.invincibilityTicks = 60;
        this.extraHealth = 0;
        this.clearTeamsOnEnd = true;
    }

    public String id() { return id; }

    public String worldName() { return worldName; }
    public void setWorldName(String worldName) { this.worldName = worldName; }

    public PvPMode pvpMode() { return pvpMode; }
    public void setPvpMode(PvPMode mode) { this.pvpMode = mode; }

    public int lifeCount() { return lifeCount; }
    public void setLifeCount(int count) { this.lifeCount = count; }

    public boolean isRatedMode() { return ratedMode; }
    public void setRatedMode(boolean rated) { this.ratedMode = rated; }

    public boolean isDurabilityLoss() { return durabilityLoss; }
    public void setDurabilityLoss(boolean loss) { this.durabilityLoss = loss; }

    public boolean isPenaltyEnabled() { return penaltyEnabled; }
    public void setPenaltyEnabled(boolean penalty) { this.penaltyEnabled = penalty; }

    public BetMode betMode() { return betMode; }
    public void setBetMode(BetMode mode) { this.betMode = mode; }

    public int betFeePercent() { return betFeePercent; }
    public void setBetFeePercent(int fee) { this.betFeePercent = Math.max(0, Math.min(100, fee)); }

    public int maxPlayersPerTeam() { return maxPlayersPerTeam; }
    public void setMaxPlayersPerTeam(int max) { this.maxPlayersPerTeam = max; }

    public int timeLimitSeconds() { return timeLimitSeconds; }
    public void setTimeLimitSeconds(int seconds) { this.timeLimitSeconds = seconds; }

    public MatchState matchState() { return matchState; }
    public void setMatchState(MatchState state) { this.matchState = state; }

    public int invincibilityTicks() { return invincibilityTicks; }
    public void setInvincibilityTicks(int ticks) { this.invincibilityTicks = ticks; }

    public double extraHealth() { return extraHealth; }

    public boolean isClearTeamsOnEnd() { return clearTeamsOnEnd; }
    public void setClearTeamsOnEnd(boolean clear) { this.clearTeamsOnEnd = clear; }
    public void setExtraHealth(double extra) { this.extraHealth = extra; }

    public org.bukkit.Location spectatePanelMin() { return spectatePanelMin; }
    public org.bukkit.Location spectatePanelMax() { return spectatePanelMax; }
    public void setSpectatePanel(org.bukkit.Location min, org.bukkit.Location max) {
        this.spectatePanelMin = min;
        this.spectatePanelMax = max;
    }

    public boolean isOnSpectatePanel(org.bukkit.Location loc) {
        if (spectatePanelMin == null || spectatePanelMax == null) return false;
        if (loc.getWorld() == null || spectatePanelMin.getWorld() == null
            || !loc.getWorld().equals(spectatePanelMin.getWorld())) return false;
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        double minX = Math.min(spectatePanelMin.getX(), spectatePanelMax.getX());
        double maxX = Math.max(spectatePanelMin.getX(), spectatePanelMax.getX()) + 1;
        double minY = Math.min(spectatePanelMin.getY(), spectatePanelMax.getY());
        double maxY = Math.max(spectatePanelMin.getY(), spectatePanelMax.getY()) + 2;
        double minZ = Math.min(spectatePanelMin.getZ(), spectatePanelMax.getZ());
        double maxZ = Math.max(spectatePanelMin.getZ(), spectatePanelMax.getZ()) + 1;
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public org.bukkit.Location lobbyLocation() { return lobbyLocation; }
    public void setLobbyLocation(org.bukkit.Location loc) { this.lobbyLocation = loc; }

    public List<String> regionIds() { return Collections.unmodifiableList(regionIds); }
    public void setRegionIds(List<String> ids) {
        regionIds.clear();
        regionIds.addAll(ids);
    }

    public Map<TeamColor, Team> teams() { return Collections.unmodifiableMap(teams); }

    public Team getTeam(TeamColor color) { return teams.get(color); }

    public Team createTeam(TeamColor color) {
        Team team = new Team(color, id);
        teams.put(color, team);
        return team;
    }

    public Team removeTeam(TeamColor color) { return teams.remove(color); }

    public List<Team> enabledTeams() {
        return teams.values().stream().filter(Team::isEnabled).toList();
    }

    public TeamColor findPlayerTeam(java.util.UUID uuid) {
        for (var entry : teams.entrySet()) {
            if (entry.getValue().isMember(uuid)) return entry.getKey();
        }
        return null;
    }
}
