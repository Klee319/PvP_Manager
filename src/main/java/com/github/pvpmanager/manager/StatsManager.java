package com.github.pvpmanager.manager;

import com.github.pvpmanager.database.StatsRepository;
import com.github.pvpmanager.model.MatchResult;
import com.github.pvpmanager.model.PlayerStats;
import com.github.pvpmanager.model.TeamColor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class StatsManager {
    private final StatsRepository repo;
    private final Map<UUID, PlayerStats> cache = new ConcurrentHashMap<>();

    private static final double K_FACTOR = 32.0;

    public StatsManager(StatsRepository repo) {
        this.repo = repo;
    }

    public PlayerStats getStats(UUID uuid, String name) {
        PlayerStats cached = cache.get(uuid);
        if (cached != null) return cached;
        PlayerStats loaded = repo.loadStats(uuid);
        if (loaded != null) {
            cache.put(uuid, loaded);
            return loaded;
        }
        return PlayerStats.empty(uuid, name);
    }

    public PlayerStats getStatsByName(String name) {
        for (PlayerStats stats : cache.values()) {
            if (stats.name().equalsIgnoreCase(name)) return stats;
        }
        return repo.loadStatsByName(name);
    }

    public PlayerStats getSessionStats(UUID uuid, String sessionId) {
        return repo.loadSessionStats(uuid, sessionId);
    }

    public List<PlayerStats> getTopRankings(int limit) {
        return repo.getTopRankings(limit);
    }

    public List<PlayerStats> getSessionRankings(String sessionId, int limit) {
        return repo.getSessionRankings(sessionId, limit);
    }

    public void recordMatchResult(MatchResult result) {
        // Calculate per-team average ratings for ELO
        Map<com.github.pvpmanager.model.TeamColor, Double> teamAvgRatings = new java.util.HashMap<>();
        for (var entry : result.teamMembers().entrySet()) {
            double avg = entry.getValue().stream()
                .mapToDouble(u -> getStats(u, "").rating())
                .average().orElse(1000.0);
            teamAvgRatings.put(entry.getKey(), avg);
        }

        // Calculate opponent average: average of all other teams' ratings
        for (var entry : result.teamMembers().entrySet()) {
            boolean isWinner = entry.getKey() == result.winningColor();
            double opponentAvg = teamAvgRatings.entrySet().stream()
                .filter(e -> e.getKey() != entry.getKey())
                .mapToDouble(java.util.Map.Entry::getValue)
                .average().orElse(1000.0);

            for (UUID uuid : entry.getValue()) {
                PlayerStats current = getStats(uuid, "");
                int kills = result.kills().getOrDefault(uuid, 0);
                int deaths = result.deaths().getOrDefault(uuid, 0);

                double expectedScore = 1.0 / (1.0 + Math.pow(10, (opponentAvg - current.rating()) / 400.0));
                double actualScore = isWinner ? 1.0 : 0.0;
                double newRating = current.rating() + K_FACTOR * (actualScore - expectedScore);

                PlayerStats updated = new PlayerStats(
                    current.uuid(), current.name(),
                    current.kills() + kills, current.deaths() + deaths,
                    current.wins() + (isWinner ? 1 : 0),
                    current.losses() + (isWinner ? 0 : 1),
                    current.matchesPlayed() + 1, newRating
                );

                cache.put(uuid, updated);
                repo.saveStats(updated);

                if (result.rated()) {
                    repo.updateSessionStats(uuid, result.sessionId(), kills, deaths, isWinner);
                }
            }
        }
    }

    public void updateName(UUID uuid, String name) {
        PlayerStats stats = getStats(uuid, name);
        if (!stats.name().equals(name)) {
            PlayerStats updated = new PlayerStats(uuid, name, stats.kills(), stats.deaths(),
                stats.wins(), stats.losses(), stats.matchesPlayed(), stats.rating());
            cache.put(uuid, updated);
            repo.saveStats(updated);
        }
    }
}
