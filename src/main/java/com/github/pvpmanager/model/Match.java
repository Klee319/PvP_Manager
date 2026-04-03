package com.github.pvpmanager.model;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Match {
    private final String sessionId;
    private final long startTime;
    private final PvPMode mode;
    private final int maxLives;
    private final Map<UUID, Integer> kills = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> deaths = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> livesLeft = new ConcurrentHashMap<>();
    private final Map<TeamColor, Set<UUID>> teamMembers = new ConcurrentHashMap<>();
    private final Map<TeamColor, Set<UUID>> aliveMembers = new ConcurrentHashMap<>();
    private volatile int countdownTaskId = -1;
    private volatile int matchTimerTaskId = -1;
    private volatile int hpUpdateTaskId = -1;
    private volatile long matchDatabaseId = -1;

    public Match(String sessionId, PvPMode mode, int maxLives) {
        this.sessionId = sessionId;
        this.startTime = System.currentTimeMillis();
        this.mode = mode;
        this.maxLives = maxLives;
    }

    public String sessionId() { return sessionId; }
    public long startTime() { return startTime; }
    public PvPMode mode() { return mode; }
    public int maxLives() { return maxLives; }

    public void addPlayer(UUID uuid, TeamColor color) {
        kills.put(uuid, 0);
        deaths.put(uuid, 0);
        livesLeft.put(uuid, maxLives);
        teamMembers.computeIfAbsent(color, k -> ConcurrentHashMap.newKeySet()).add(uuid);
        aliveMembers.computeIfAbsent(color, k -> ConcurrentHashMap.newKeySet()).add(uuid);
    }

    public void recordKill(UUID killer) {
        kills.merge(killer, 1, Integer::sum);
    }

    public void recordDeath(UUID victim) {
        deaths.merge(victim, 1, Integer::sum);
        int remaining = livesLeft.merge(victim, -1, Integer::sum);
        if (remaining <= 0) {
            for (Set<UUID> alive : aliveMembers.values()) {
                alive.remove(victim);
            }
        }
    }

    public int getKills(UUID uuid) { return kills.getOrDefault(uuid, 0); }
    public int getDeaths(UUID uuid) { return deaths.getOrDefault(uuid, 0); }
    public int getLivesLeft(UUID uuid) { return livesLeft.getOrDefault(uuid, 0); }
    public boolean isAlive(UUID uuid) {
        return aliveMembers.values().stream().anyMatch(s -> s.contains(uuid));
    }

    public Map<UUID, Integer> allKills() { return Collections.unmodifiableMap(kills); }
    public Map<UUID, Integer> allDeaths() { return Collections.unmodifiableMap(deaths); }

    public Set<UUID> aliveMembers(TeamColor color) {
        return aliveMembers.getOrDefault(color, Collections.emptySet());
    }

    public Set<UUID> teamMembers(TeamColor color) {
        return teamMembers.getOrDefault(color, Collections.emptySet());
    }

    public Map<TeamColor, Set<UUID>> allTeamMembers() {
        return Collections.unmodifiableMap(teamMembers);
    }

    public List<TeamColor> aliveTeams() {
        return aliveMembers.entrySet().stream()
            .filter(e -> !e.getValue().isEmpty())
            .map(Map.Entry::getKey)
            .toList();
    }

    public TeamColor getPlayerTeam(UUID uuid) {
        for (var entry : teamMembers.entrySet()) {
            if (entry.getValue().contains(uuid)) return entry.getKey();
        }
        return null;
    }

    public int countdownTaskId() { return countdownTaskId; }
    public void setCountdownTaskId(int id) { this.countdownTaskId = id; }
    public int matchTimerTaskId() { return matchTimerTaskId; }
    public void setMatchTimerTaskId(int id) { this.matchTimerTaskId = id; }
    public int hpUpdateTaskId() { return hpUpdateTaskId; }
    public void setHpUpdateTaskId(int id) { this.hpUpdateTaskId = id; }
    public long matchDatabaseId() { return matchDatabaseId; }
    public void setMatchDatabaseId(long id) { this.matchDatabaseId = id; }

    public void rejoinPlayer(UUID uuid, TeamColor color) {
        aliveMembers.computeIfAbsent(color, k -> ConcurrentHashMap.newKeySet()).add(uuid);
        // Restore 1 life if they had 0 (from disconnect, not death)
        if (livesLeft.getOrDefault(uuid, 0) <= 0) {
            livesLeft.put(uuid, 1);
        }
    }

    public void removePlayer(UUID uuid) {
        for (Set<UUID> alive : aliveMembers.values()) {
            alive.remove(uuid);
        }
        livesLeft.put(uuid, 0);
    }

    public Set<UUID> allPlayerUuids() {
        Set<UUID> all = new java.util.HashSet<>();
        teamMembers.values().forEach(all::addAll);
        return all;
    }

    public TeamColor determineWinner() {
        if (mode == PvPMode.DEATH) {
            List<TeamColor> alive = aliveTeams();
            return alive.size() == 1 ? alive.getFirst() : null;
        }
        // TIME mode: team with most remaining total lives wins
        // If tied on lives, compare kills as tiebreaker
        TeamColor best = null;
        int bestLives = -1;
        int bestKills = -1;
        boolean tied = false;
        for (var entry : teamMembers.entrySet()) {
            int totalLives = entry.getValue().stream()
                .mapToInt(u -> Math.max(0, getLivesLeft(u))).sum();
            int totalKills = entry.getValue().stream()
                .mapToInt(this::getKills).sum();
            if (totalLives > bestLives || (totalLives == bestLives && totalKills > bestKills)) {
                bestLives = totalLives;
                bestKills = totalKills;
                best = entry.getKey();
                tied = false;
            } else if (totalLives == bestLives && totalKills == bestKills) {
                tied = true;
            }
        }
        return tied ? null : best;
    }
}
