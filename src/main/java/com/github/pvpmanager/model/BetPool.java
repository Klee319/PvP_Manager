package com.github.pvpmanager.model;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BetPool {
    private final String sessionId;
    private final Map<TeamColor, List<Bet>> betsByTeam = new ConcurrentHashMap<>();
    private volatile boolean locked = false;

    public BetPool(String sessionId) {
        this.sessionId = sessionId;
    }

    public String sessionId() {
        return sessionId;
    }

    public boolean isLocked() {
        return locked;
    }

    public synchronized void lock() {
        this.locked = true;
    }

    public synchronized boolean addBet(Bet bet) {
        if (locked) return false;
        betsByTeam.computeIfAbsent(bet.teamColor(), k -> Collections.synchronizedList(new ArrayList<>()))
            .add(bet);
        return true;
    }

    public synchronized boolean removeBet(UUID playerId) {
        if (locked) return false;
        for (List<Bet> bets : betsByTeam.values()) {
            if (bets.removeIf(b -> b.playerId().equals(playerId))) {
                return true;
            }
        }
        return false;
    }

    public synchronized Bet findBet(UUID playerId) {
        for (List<Bet> bets : betsByTeam.values()) {
            for (Bet bet : bets) {
                if (bet.playerId().equals(playerId)) return bet;
            }
        }
        return null;
    }

    public double totalPool() {
        return betsByTeam.values().stream()
            .flatMap(Collection::stream)
            .mapToDouble(Bet::amount)
            .sum();
    }

    public double totalForTeam(TeamColor color) {
        List<Bet> bets = betsByTeam.get(color);
        if (bets == null) return 0;
        return bets.stream().mapToDouble(Bet::amount).sum();
    }

    public List<Bet> betsForTeam(TeamColor color) {
        return betsByTeam.getOrDefault(color, Collections.emptyList());
    }

    public Map<UUID, Double> calculatePayouts(TeamColor winningColor, BetMode mode, int feePercent) {
        Map<UUID, Double> payouts = new HashMap<>();

        // Matched betting: equalize total bets per team, refund excess
        Map<TeamColor, Double> teamTotals = new HashMap<>();
        for (var entry : betsByTeam.entrySet()) {
            teamTotals.put(entry.getKey(), totalForTeam(entry.getKey()));
        }

        double winningTotal = teamTotals.getOrDefault(winningColor, 0.0);
        if (winningTotal <= 0) {
            // No winning bets: refund all
            for (List<Bet> teamBets : betsByTeam.values()) {
                for (Bet bet : teamBets) {
                    payouts.put(bet.playerId(), bet.amount());
                }
            }
            return payouts;
        }

        // Find the minimum total across all teams that have bets
        double minTeamTotal = teamTotals.values().stream()
            .filter(v -> v > 0)
            .min(Double::compare)
            .orElse(0.0);

        if (minTeamTotal <= 0) {
            // Only one team has bets: refund all
            for (List<Bet> teamBets : betsByTeam.values()) {
                for (Bet bet : teamBets) {
                    payouts.put(bet.playerId(), bet.amount());
                }
            }
            return payouts;
        }

        // Cap each team's effective bet total at minTeamTotal
        // Refund excess proportionally to each bettor on the over-funded team(s)
        Map<UUID, Double> effectiveBets = new HashMap<>();
        for (var entry : betsByTeam.entrySet()) {
            double teamTotal = totalForTeam(entry.getKey());
            double ratio = teamTotal > 0 ? Math.min(1.0, minTeamTotal / teamTotal) : 0;
            for (Bet bet : entry.getValue()) {
                double effectiveAmount = bet.amount() * ratio;
                double refund = bet.amount() - effectiveAmount;
                effectiveBets.put(bet.playerId(), effectiveAmount);
                if (refund > 0) {
                    payouts.merge(bet.playerId(), refund, Double::sum);
                }
            }
        }

        // Calculate matched pool and distribute to winners
        double matchedPool = minTeamTotal * teamTotals.size();
        double fee = matchedPool * feePercent / 100.0;
        double distributable = matchedPool - fee;
        double effectiveWinningTotal = Math.min(winningTotal, minTeamTotal);

        for (Bet bet : betsForTeam(winningColor)) {
            double effectiveAmount = effectiveBets.getOrDefault(bet.playerId(), 0.0);
            if (effectiveWinningTotal > 0) {
                double winnings = (effectiveAmount / effectiveWinningTotal) * distributable;
                payouts.merge(bet.playerId(), winnings, Double::sum);
            }
        }
        return payouts;
    }

    public List<Bet> allBets() {
        List<Bet> all = new ArrayList<>();
        betsByTeam.values().forEach(all::addAll);
        return all;
    }

    public void clear() {
        betsByTeam.clear();
        locked = false;
    }
}
