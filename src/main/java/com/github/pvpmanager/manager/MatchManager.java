package com.github.pvpmanager.manager;

import com.github.pvpmanager.config.PluginConfig;
import com.github.pvpmanager.database.BetRepository;
import com.github.pvpmanager.event.MatchEndEvent;
import com.github.pvpmanager.event.MatchStartEvent;
import com.github.pvpmanager.model.*;
import com.github.pvpmanager.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class MatchManager {
    private final Plugin plugin;
    private final SessionManager sessionManager;
    private final TeamManager teamManager;
    private final StatsManager statsManager;
    private final BetManager betManager;
    private final DisplayManager displayManager;
    private final RegionManager regionManager;
    private final TerrainManager terrainManager;
    private final SpectateManager spectateManager;
    private final BetRepository betRepo;
    private final PluginConfig config;

    private record ReconnectData(String sessionId, TeamColor teamColor) {}
    private final Map<String, Match> activeMatches = new ConcurrentHashMap<>();
    private final Map<UUID, String> playerSessionIndex = new ConcurrentHashMap<>();
    private final Map<UUID, GameMode> eliminatedGameModes = new ConcurrentHashMap<>();
    private final Map<UUID, Location> eliminatedLocations = new ConcurrentHashMap<>();
    private final Map<UUID, ReconnectData> reconnectGrace = new ConcurrentHashMap<>();
    // Pending lobby teleport for players who die on the final kill
    private final Map<UUID, Location> pendingLobbyTeleport = new ConcurrentHashMap<>();

    public MatchManager(Plugin plugin, SessionManager sessionManager, TeamManager teamManager,
                        StatsManager statsManager, BetManager betManager, DisplayManager displayManager,
                        RegionManager regionManager, TerrainManager terrainManager,
                        SpectateManager spectateManager, BetRepository betRepo, PluginConfig config) {
        this.plugin = plugin;
        this.sessionManager = sessionManager;
        this.teamManager = teamManager;
        this.statsManager = statsManager;
        this.betManager = betManager;
        this.displayManager = displayManager;
        this.regionManager = regionManager;
        this.terrainManager = terrainManager;
        this.spectateManager = spectateManager;
        this.betRepo = betRepo;
        this.config = config;
    }

    public Match getActiveMatch(String sessionId) {
        return activeMatches.get(sessionId);
    }

    public boolean isMatchActive(String sessionId) {
        return activeMatches.containsKey(sessionId);
    }

    public PvPSession getSessionForMatch(String sessionId) {
        return sessionManager.getSession(sessionId);
    }

    public synchronized void startCountdown(PvPSession session) {
        if (session.matchState() != MatchState.IDLE && session.matchState() != MatchState.WAITING) return;
        if (activeMatches.containsKey(session.id())) return;

        // Validate region clear
        List<Player> nonMembers = regionManager.getNonMembers(session);
        if (!nonMembers.isEmpty()) {
            broadcastSession(session, config.message("non-members-in-region"));
            return;
        }

        session.setMatchState(MatchState.COUNTDOWN);

        // TIME mode defaults to 100 lives (practically unlimited) unless explicitly set
        int effectiveLives = session.lifeCount();
        if (session.pvpMode() == PvPMode.TIME && effectiveLives <= 1) {
            effectiveLives = 100;
        }
        Match match = new Match(session.id(), session.pvpMode(), effectiveLives);
        activeMatches.put(session.id(), match);

        int countdownSec = config.countdownSeconds();

        // Broadcast initial countdown immediately
        broadcastSession(session, config.message("countdown")
            .replace("<seconds>", String.valueOf(countdownSec)));

        int taskId = new BukkitRunnable() {
            int remaining = countdownSec - 1;

            @Override
            public void run() {
                // Check all panels (skip teams with no members)
                for (Team team : session.enabledTeams()) {
                    if (team.members().isEmpty()) continue;
                    if (!teamManager.areAllMembersOnPanel(session, team.color())) {
                        cancel();
                        cancelCountdown(session);
                        return;
                    }
                }
                if (remaining <= 0) {
                    cancel();
                    // Start match immediately on this tick (no extra delay)
                    startMatch(session, match);
                    return;
                }
                broadcastSession(session, config.message("countdown")
                    .replace("<seconds>", String.valueOf(remaining)));
                remaining--;
            }
        }.runTaskTimer(plugin, 10L, 20L).getTaskId(); // 10L initial delay instead of 20L for faster start

        match.setCountdownTaskId(taskId);
    }

    public void cancelCountdown(PvPSession session) {
        Match match = activeMatches.remove(session.id());
        if (match != null && match.countdownTaskId() != -1) {
            Bukkit.getScheduler().cancelTask(match.countdownTaskId());
        }
        session.setMatchState(MatchState.IDLE);
        broadcastSession(session, config.message("countdown-cancel"));
    }

    private void startMatch(PvPSession session, Match match) {
        session.setMatchState(MatchState.ACTIVE);

        // Restore terrain
        if (config.terrainRestore() && terrainManager.hasSchematic(session.id())) {
            terrainManager.restoreRegion(session);
        }

        // Register players and populate session index for O(1) lookup
        for (Team team : session.enabledTeams()) {
            for (UUID uuid : team.members()) {
                match.addPlayer(uuid, team.color());
                playerSessionIndex.put(uuid, session.id());
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && team.respawnPoint() != null) {
                    p.teleport(team.respawnPoint());
                }
                // Apply extra health if configured
                if (p != null && session.extraHealth() > 0) {
                    var attr = p.getAttribute(Attribute.MAX_HEALTH);
                    if (attr != null) attr.setBaseValue(20.0 + session.extraHealth());
                    p.setHealth(20.0 + session.extraHealth());
                }
            }
        }

        // Lock bets
        betManager.lockPool(session.id());

        // Create match DB record
        long matchId = betRepo.createMatchRecord(session.id(), session.pvpMode().name());
        match.setMatchDatabaseId(matchId);

        // Setup displays
        displayManager.createHpDisplays(match);

        // Create per-player BossBars
        for (var entry : match.allTeamMembers().entrySet()) {
            for (UUID uuid : entry.getValue()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) {
                    displayManager.createPlayerBossBar(p, match, entry.getKey());
                }
            }
        }

        // Create spectator BossBars
        for (UUID uuid : spectateManager.getSpectators(session.id())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                displayManager.createSpectatorBossBar(p, match);
            }
        }

        // TIME mode: set timer reference for BossBar display
        if (match.mode() == PvPMode.TIME) {
            displayManager.setOriginalTime(session.id(), session.timeLimitSeconds());
        }

        // HP update task (no action bars)
        int hpTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            displayManager.updateHpDisplays(match);
            displayManager.updateAllBossBars(match);
            displayManager.updateScoreboardDisplays(match);
        }, 0L, config.hpUpdateInterval()).getTaskId();
        match.setHpUpdateTaskId(hpTask);

        // TIME mode: countdown timer
        if (match.mode() == PvPMode.TIME) {
            int[] remaining = {session.timeLimitSeconds()};
            displayManager.setTimerReference(session.id(), remaining);
            int timerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                remaining[0]--;
                if (remaining[0] <= 0) {
                    Bukkit.getScheduler().cancelTask(match.matchTimerTaskId());
                    TeamColor w = match.determineWinner();
                    endMatch(session, w);
                }
            }, 20L, 20L).getTaskId();
            match.setMatchTimerTaskId(timerTask);
        }

        // Scoreboard displays
        displayManager.createScoreboardDisplays(match);

        // Fire event
        Bukkit.getPluginManager().callEvent(new MatchStartEvent(session));

        // Title announcement
        String modeInfo = session.pvpMode() == PvPMode.TIME
            ? "タイムモード - " + session.timeLimitSeconds() + "秒"
            : "デスモード - ライフ" + session.lifeCount() + "回";
        Title title = Title.title(
            Component.text("開戦！", NamedTextColor.RED),
            Component.text(modeInfo, NamedTextColor.GOLD),
            Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(1), Duration.ofMillis(500))
        );
        broadcastTitle(session, title);

        broadcastSession(session, config.message("match-start"));
    }

    public void onPlayerKill(UUID killer, UUID victim, String sessionId) {
        Match match = activeMatches.get(sessionId);
        if (match == null) return;

        match.recordKill(killer);
        match.recordDeath(victim);

        // Check if team eliminated (both DEATH and TIME modes have lives)
        List<TeamColor> aliveTeams = match.aliveTeams();
        if (aliveTeams.size() <= 1) {
            PvPSession session = sessionManager.getSession(sessionId);
            if (session != null) {
                TeamColor winner = aliveTeams.isEmpty() ? null : aliveTeams.getFirst();
                endMatch(session, winner);
            }
        }
    }

    public void onPlayerDisconnect(UUID uuid, String sessionId) {
        Match match = activeMatches.get(sessionId);
        if (match == null) return;

        TeamColor team = match.getPlayerTeam(uuid);
        if (team != null) {
            reconnectGrace.put(uuid, new ReconnectData(sessionId, team));
            Bukkit.getScheduler().runTaskLater(plugin, () -> reconnectGrace.remove(uuid), 60 * 20L);
        }

        match.removePlayer(uuid);
        playerSessionIndex.remove(uuid);
        displayManager.removeDisplaysForPlayer(uuid);

        // Check if team eliminated
        List<TeamColor> aliveTeams = match.aliveTeams();
        if (aliveTeams.size() <= 1) {
            PvPSession session = sessionManager.getSession(sessionId);
            if (session != null) {
                TeamColor winner = aliveTeams.isEmpty() ? null : aliveTeams.getFirst();
                endMatch(session, winner);
            }
        }
    }

    public void onPlayerDeath(UUID victim, String sessionId) {
        Match match = activeMatches.get(sessionId);
        if (match == null) return;
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;

        // Both DEATH and TIME modes: eliminate player when lives reach 0
        if (match.getLivesLeft(victim) <= 0) {
            displayManager.removeDisplaysForPlayer(victim);
            Player player = Bukkit.getPlayer(victim);
            if (player != null) {
                eliminatedGameModes.put(victim, player.getGameMode());
                eliminatedLocations.put(victim, player.getLocation().clone());
                MessageUtil.send(player, "<red>脱落しました！観戦モードに移行します...");
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline() && activeMatches.containsKey(sessionId)) {
                        player.setGameMode(GameMode.SPECTATOR);
                        // BossBar already exists for this player - it will update to show spectator info
                    }
                }, 2L);
            }

            // Check if team eliminated
            Bukkit.getScheduler().runTask(plugin, () -> {
                Match m = activeMatches.get(sessionId);
                if (m == null) return;
                List<TeamColor> aliveTeams = m.aliveTeams();
                if (aliveTeams.size() <= 1) {
                    TeamColor winner = aliveTeams.isEmpty() ? null : aliveTeams.getFirst();
                    endMatch(session, winner);
                }
            });
        }
    }

    public int getRespawnDelay(String sessionId, UUID playerUuid) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return 0;
        TeamColor color = session.findPlayerTeam(playerUuid);
        if (color == null) return 0;
        Team team = session.getTeam(color);
        return team != null ? team.respawnDelay() : 0;
    }

    public org.bukkit.Location getRespawnLocation(String sessionId, UUID playerUuid) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return null;
        TeamColor color = session.findPlayerTeam(playerUuid);
        if (color == null) return null;
        Team team = session.getTeam(color);
        return team != null ? team.respawnPoint() : null;
    }

    public void endMatch(PvPSession session, TeamColor winner) {
        Match match = activeMatches.remove(session.id());
        if (match == null) return;

        // Clear player session index IMMEDIATELY to prevent further damage processing
        for (var members : match.allTeamMembers().values()) {
            for (UUID uuid : members) {
                playerSessionIndex.remove(uuid);
            }
        }

        session.setMatchState(MatchState.IDLE);

        // Make ALL participants invulnerable immediately to prevent post-match kills
        for (UUID uuid : match.allPlayerUuids()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) {
                p.setInvulnerable(true);
            }
        }

        // Cancel tasks
        if (match.hpUpdateTaskId() != -1) Bukkit.getScheduler().cancelTask(match.hpUpdateTaskId());
        if (match.matchTimerTaskId() != -1) Bukkit.getScheduler().cancelTask(match.matchTimerTaskId());

        // Cleanup displays + scoreboards
        displayManager.removeAllDisplays(session.id());

        // Announce winner immediately (before heavy operations)
        if (winner != null) {
            String colorHex = winner.textColor().asHexString();
            broadcastSession(session, "<" + colorHex + "><bold>Team " + winner.name() + " wins!</bold></" + colorHex + ">");
            Title winTitle = Title.title(
                Component.text("勝利！", NamedTextColor.GOLD),
                Component.text("チーム " + winner.name() + " の勝利！", winner.textColor()),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))
            );
            broadcastTitle(session, winTitle);
        } else {
            broadcastSession(session, config.message("match-draw"));
        }

        // Record stats
        if (session.isRatedMode() && winner != null) {
            MatchResult result = new MatchResult(
                session.id(), winner,
                match.allTeamMembers(), match.allKills(), match.allDeaths(),
                System.currentTimeMillis() - match.startTime(),
                match.mode(), true
            );
            statsManager.recordMatchResult(result);
            Bukkit.getPluginManager().callEvent(new MatchEndEvent(result));
        }

        // Resolve bets
        if (winner != null) {
            betManager.resolveBets(session.id(), winner, session.betMode(),
                session.betFeePercent(), match.matchDatabaseId());
        } else {
            betManager.cancelAllBets(session.id());
        }

        // Finish match DB record
        if (match.matchDatabaseId() != -1) {
            betRepo.finishMatch(match.matchDatabaseId(), winner != null ? winner.name() : "DRAW");
        }

        // Terrain restore (before teleporting players)
        if (config.terrainRestore() && terrainManager.hasSchematic(session.id())) {
            terrainManager.restoreRegion(session);
        }

        // Restore eliminated players' GameMode and reset max health
        for (UUID uuid : match.allPlayerUuids()) {
            GameMode prevMode = eliminatedGameModes.remove(uuid);
            Location prevLoc = eliminatedLocations.remove(uuid);
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                if (prevMode != null) {
                    p.setGameMode(prevMode);
                }
                // Reset max health to default
                var attr = p.getAttribute(Attribute.MAX_HEALTH);
                if (attr != null) {
                    attr.setBaseValue(20.0);
                    p.setHealth(Math.min(p.getHealth(), 20.0));
                }
            }
        }

        // End spectating (to lobby, not previous location)
        Location lobbyLoc = session.lobbyLocation();
        spectateManager.removeSessionSpectatorsToLobby(session.id(), lobbyLoc);

        // Teleport all participants back (delayed to ensure dead players have respawned)
        Set<UUID> allPlayers = match.allPlayerUuids();
        for (UUID uuid : allPlayers) {
            Location dest = lobbyLoc;
            if (dest == null) {
                Location respawn = getRespawnLocation(session.id(), uuid);
                if (respawn != null) dest = respawn;
            }
            if (dest != null) {
                pendingLobbyTeleport.put(uuid, dest);
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (UUID uuid : allPlayers) {
                Location dest = pendingLobbyTeleport.remove(uuid);
                Player p = Bukkit.getPlayer(uuid);
                if (p == null || !p.isOnline()) continue;
                // Force respawn if still dead
                if (p.isDead()) {
                    p.spigot().respawn();
                }
                if (dest != null) {
                    p.teleport(dest);
                }
                // Remove invulnerability after teleport (3 second grace)
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline()) p.setInvulnerable(false);
                }, 60L);
            }
        }, 5L);

        // Clear team members if setting is enabled
        if (session.isClearTeamsOnEnd()) {
            for (Team team : session.enabledTeams()) {
                for (UUID uuid : new java.util.ArrayList<>(team.members())) {
                    Player p = Bukkit.getPlayer(uuid);
                    if (p != null) {
                        teamManager.exitTeam(p, session.id());
                    } else {
                        team.removeMember(uuid);
                    }
                }
            }
        }

    }

    public void forceEnd(String sessionId) {
        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;

        if (session.matchState() == MatchState.COUNTDOWN) {
            cancelCountdown(session);
        } else if (session.matchState() == MatchState.ACTIVE) {
            Match match = activeMatches.get(sessionId);
            TeamColor winner = match != null ? match.determineWinner() : null;
            endMatch(session, winner);
        }
    }

    public void forceEndAllMatches() {
        for (String sessionId : new ArrayList<>(activeMatches.keySet())) {
            forceEnd(sessionId);
        }
    }

    public void applyPenalty(Player player, String sessionId) {
        Match match = activeMatches.get(sessionId);
        if (match == null) return;

        PvPSession session = sessionManager.getSession(sessionId);
        if (session == null) return;

        // Always teleport to team respawn point
        org.bukkit.Location respawn = getRespawnLocation(sessionId, player.getUniqueId());
        if (respawn != null) {
            player.teleport(respawn);
        }

        // Only deduct life if penalty is enabled
        if (session.isPenaltyEnabled()) {
            match.recordDeath(player.getUniqueId());
            MessageUtil.send(player, config.message("penalty-applied"));

            // Check elimination
            if (match.getLivesLeft(player.getUniqueId()) <= 0) {
                onPlayerDeath(player.getUniqueId(), sessionId);
            } else {
                List<TeamColor> aliveTeams = match.aliveTeams();
                if (aliveTeams.size() <= 1) {
                    TeamColor winner = aliveTeams.isEmpty() ? null : aliveTeams.getFirst();
                    endMatch(session, winner);
                }
            }
        } else {
            MessageUtil.send(player, "<yellow>エリア外のためリスポーン地点に戻されました。");
        }
    }

    public Location consumePendingLobbyTeleport(UUID uuid) {
        return pendingLobbyTeleport.remove(uuid);
    }

    public String findPlayerMatchSession(UUID uuid) {
        // O(1) lookup using playerSessionIndex
        String sessionId = playerSessionIndex.get(uuid);
        if (sessionId != null && activeMatches.containsKey(sessionId)) {
            Match match = activeMatches.get(sessionId);
            if (match != null && match.getPlayerTeam(uuid) != null) {
                return sessionId;
            }
        }
        // Fallback: index may be stale, clean up
        playerSessionIndex.remove(uuid);
        return null;
    }

    public boolean rejoinMatch(Player player) {
        ReconnectData data = reconnectGrace.remove(player.getUniqueId());
        if (data == null) return false;
        Match match = activeMatches.get(data.sessionId());
        if (match == null) return false;
        match.rejoinPlayer(player.getUniqueId(), data.teamColor());
        playerSessionIndex.put(player.getUniqueId(), data.sessionId());
        Location respawn = getRespawnLocation(data.sessionId(), player.getUniqueId());
        if (respawn != null) player.teleport(respawn);
        displayManager.createHpDisplays(match);
        displayManager.createPlayerBossBar(player, match, data.teamColor());
        if (displayManager.isScoreboardEnabled(player.getUniqueId())) {
            displayManager.createScoreboardDisplays(match);
        }
        MessageUtil.send(player, "<green>試合に再接続しました！");
        return true;
    }

    private void broadcastSession(PvPSession session, String miniMessage) {
        for (Team team : session.enabledTeams()) {
            for (UUID uuid : team.members()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) MessageUtil.send(p, miniMessage);
            }
        }
    }

    private void broadcastTitle(PvPSession session, Title title) {
        for (Team team : session.enabledTeams()) {
            for (UUID uuid : team.members()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) p.showTitle(title);
            }
        }
    }
}
