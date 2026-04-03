package com.github.pvpmanager.manager;

import com.github.pvpmanager.config.PluginConfig;
import com.github.pvpmanager.database.BetRepository;
import com.github.pvpmanager.model.*;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BetManager {
    private final Economy economy;
    private final BetRepository repo;
    private final PluginConfig config;
    private final Map<String, BetPool> pools = new ConcurrentHashMap<>();

    public BetManager(Economy economy, BetRepository repo, PluginConfig config) {
        this.economy = economy;
        this.repo = repo;
        this.config = config;
    }

    public boolean isEnabled() {
        return economy != null && config.bettingEnabled();
    }

    public BetPool getOrCreatePool(String sessionId) {
        return pools.computeIfAbsent(sessionId, BetPool::new);
    }

    public enum BetResult {
        SUCCESS,
        NO_ECONOMY,
        BETTING_DISABLED,
        ALREADY_BET,
        INSUFFICIENT_FUNDS,
        BELOW_MINIMUM,
        ABOVE_MAXIMUM,
        MATCH_IN_PROGRESS,
        POOL_LOCKED
    }

    public BetResult placeBet(Player player, String sessionId, TeamColor color, double amount) {
        if (!isEnabled()) return BetResult.NO_ECONOMY;

        if (amount < config.minBet()) return BetResult.BELOW_MINIMUM;
        if (amount > config.maxBet()) return BetResult.ABOVE_MAXIMUM;

        BetPool pool = getOrCreatePool(sessionId);
        if (pool.isLocked()) return BetResult.POOL_LOCKED;

        // Synchronized to prevent double-bet race condition: find+withdraw+add must be atomic
        synchronized (this) {
            if (pool.findBet(player.getUniqueId()) != null) return BetResult.ALREADY_BET;
            if (!economy.has(player, amount)) return BetResult.INSUFFICIENT_FUNDS;
            economy.withdrawPlayer(player, amount);
        }
        Bet bet = new Bet(player.getUniqueId(), color, amount, sessionId, System.currentTimeMillis());
        pool.addBet(bet);
        return BetResult.SUCCESS;
    }

    public Bet cancelBet(Player player) {
        if (economy == null) return null;
        for (BetPool pool : pools.values()) {
            if (pool.isLocked()) continue;
            Bet bet = pool.findBet(player.getUniqueId());
            if (bet != null) {
                pool.removeBet(player.getUniqueId());
                economy.depositPlayer(player, bet.amount());
                return bet;
            }
        }
        return null;
    }

    public void lockPool(String sessionId) {
        BetPool pool = pools.get(sessionId);
        if (pool != null) pool.lock();
    }

    public Map<UUID, Double> resolveBets(String sessionId, TeamColor winningColor,
                                          BetMode mode, int feePercent, long matchId) {
        BetPool pool = pools.get(sessionId);
        if (pool == null) return Map.of();

        Map<UUID, Double> payouts = pool.calculatePayouts(winningColor, mode, feePercent);

        // Deposit winnings (use OfflinePlayer so offline players also receive payouts)
        for (var entry : payouts.entrySet()) {
            if (economy == null) break;
            OfflinePlayer player = Bukkit.getOfflinePlayer(entry.getKey());
            economy.depositPlayer(player, entry.getValue());
        }

        // Save history
        repo.saveBetHistoryBatch(matchId, pool.allBets(), payouts);

        pool.clear();
        pools.remove(sessionId);
        return payouts;
    }

    public void cancelAllBets(String sessionId) {
        BetPool pool = pools.remove(sessionId);
        if (pool == null) return;
        for (Bet bet : pool.allBets()) {
            if (economy == null) break;
            OfflinePlayer player = Bukkit.getOfflinePlayer(bet.playerId());
            economy.depositPlayer(player, bet.amount());
        }
    }

    public BetPool getPool(String sessionId) {
        return pools.get(sessionId);
    }
}
