package com.github.pvpmanager.model;

import java.util.UUID;

public record PlayerStats(
    UUID uuid,
    String name,
    int kills,
    int deaths,
    int wins,
    int losses,
    int matchesPlayed,
    double rating
) {
    public static PlayerStats empty(UUID uuid, String name) {
        return new PlayerStats(uuid, name, 0, 0, 0, 0, 0, 1000.0);
    }

    public double winRate() {
        int total = wins + losses;
        if (total == 0) return 0.0;
        return (double) wins / total * 100.0;
    }

    public double kdr() {
        if (deaths == 0) return kills;
        return (double) kills / deaths;
    }

    public PlayerStats withKill() {
        return new PlayerStats(uuid, name, kills + 1, deaths, wins, losses, matchesPlayed, rating);
    }

    public PlayerStats withDeath() {
        return new PlayerStats(uuid, name, kills, deaths + 1, wins, losses, matchesPlayed, rating);
    }

    public PlayerStats withWin(double newRating) {
        return new PlayerStats(uuid, name, kills, deaths, wins + 1, losses, matchesPlayed + 1, newRating);
    }

    public PlayerStats withLoss(double newRating) {
        return new PlayerStats(uuid, name, kills, deaths, wins, losses + 1, matchesPlayed + 1, newRating);
    }
}
