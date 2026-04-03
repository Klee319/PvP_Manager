package com.github.pvpmanager.manager;

import com.github.pvpmanager.config.PluginConfig;
import com.github.pvpmanager.model.Match;
import com.github.pvpmanager.model.PvPMode;
import com.github.pvpmanager.model.TeamColor;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class DisplayManager {
    private final Plugin plugin;
    private final PluginConfig config;

    // Scoreboard toggle (default ON)
    private final Set<UUID> scoreboardDisabled = ConcurrentHashMap.newKeySet();
    // session -> (player UUID -> TextDisplay)
    private final Map<String, Map<UUID, TextDisplay>> sessionHpDisplays = new ConcurrentHashMap<>();
    // legacy single-player lookup for removeDisplaysForPlayer
    private final Map<UUID, TextDisplay> hpDisplays = new ConcurrentHashMap<>();
    // Per-player BossBar (shows own status)
    private final Map<UUID, BossBar> playerOwnBossBar = new ConcurrentHashMap<>();
    // Track which session a player's bossbar belongs to
    private final Map<UUID, String> playerBossBarSession = new ConcurrentHashMap<>();
    // Scoreboard mode displays
    private final Map<UUID, Scoreboard> playerScoreboards = new ConcurrentHashMap<>();
    // Track players in PvP/spectate for scoreboard priority
    private final Set<UUID> pvpScoreboardPlayers = ConcurrentHashMap.newKeySet();

    // TIME mode: shared remaining seconds reference (set by MatchManager)
    private final Map<String, int[]> sessionTimerRef = new ConcurrentHashMap<>();

    public DisplayManager(Plugin plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    public boolean isScoreboardEnabled(UUID uuid) {
        return !scoreboardDisabled.contains(uuid);
    }

    public void toggleScoreboard(UUID uuid) {
        if (scoreboardDisabled.contains(uuid)) {
            scoreboardDisabled.remove(uuid);
        } else {
            scoreboardDisabled.add(uuid);
            // Immediately restore main scoreboard
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                Scoreboard board = playerScoreboards.remove(uuid);
                pvpScoreboardPlayers.remove(uuid);
                p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
        }
    }

    public void setTimerReference(String sessionId, int[] remaining) {
        sessionTimerRef.put(sessionId, remaining);
    }

    // ──────────────── HP TextDisplay (above head) ────────────────

    public void createHpDisplays(Match match) {
        Map<UUID, TextDisplay> sessionDisplays = sessionHpDisplays
            .computeIfAbsent(match.sessionId(), k -> new ConcurrentHashMap<>());
        for (var entry : match.allTeamMembers().entrySet()) {
            for (UUID uuid : entry.getValue()) {
                Player target = Bukkit.getPlayer(uuid);
                if (target == null) continue;
                TextDisplay display = spawnHpDisplay(target, target.getHealth(), target.getMaxHealth(), entry.getKey());
                sessionDisplays.put(uuid, display);
                hpDisplays.put(uuid, display);
            }
        }
    }

    private TextDisplay spawnHpDisplay(Player target, double health, double maxHealth, TeamColor color) {
        Location loc = target.getLocation().add(0, 2.3, 0);
        TextDisplay display = target.getWorld().spawn(loc, TextDisplay.class, entity -> {
            entity.text(formatHpText(health, maxHealth, color));
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setDefaultBackground(false);
            entity.setShadowed(true);
            entity.setTextOpacity((byte) -1);
            entity.setSeeThrough(false);
        });
        return display;
    }

    public void updateHpDisplays(Match match) {
        for (var entry : match.allTeamMembers().entrySet()) {
            TeamColor color = entry.getKey();
            for (UUID uuid : entry.getValue()) {
                Player target = Bukkit.getPlayer(uuid);
                if (target == null || !target.isOnline()) continue;

                TextDisplay display = hpDisplays.get(uuid);
                if (display != null && !display.isDead()) {
                    display.text(formatHpText(target.getHealth(), target.getMaxHealth(), color));
                    display.teleport(target.getLocation().add(0, 2.3, 0));
                }
            }
        }
    }

    // ──────────────── BossBar (per-player, own status) ────────────────

    public void createPlayerBossBar(Player player, Match match, TeamColor playerTeam) {
        String sessionId = match.sessionId();
        BossBar bar = BossBar.bossBar(
            Component.empty(), 1.0f,
            playerTeam.bossBarColor(), BossBar.Overlay.PROGRESS
        );
        playerOwnBossBar.put(player.getUniqueId(), bar);
        playerBossBarSession.put(player.getUniqueId(), sessionId);
        player.showBossBar(bar);
    }

    public void createSpectatorBossBar(Player player, Match match) {
        String sessionId = match.sessionId();
        BossBar bar = BossBar.bossBar(
            Component.empty(), 1.0f,
            BossBar.Color.WHITE, BossBar.Overlay.PROGRESS
        );
        playerOwnBossBar.put(player.getUniqueId(), bar);
        playerBossBarSession.put(player.getUniqueId(), sessionId);
        player.showBossBar(bar);
    }

    public void updateAllBossBars(Match match) {
        boolean isInfinite = match.maxLives() >= 1000;

        for (var entry : match.allTeamMembers().entrySet()) {
            for (UUID uuid : entry.getValue()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p == null || !p.isOnline()) continue;
                BossBar bar = playerOwnBossBar.get(uuid);
                if (bar == null) continue;

                if (match.mode() == PvPMode.TIME) {
                    int[] remaining = sessionTimerRef.get(match.sessionId());
                    int secs = remaining != null ? remaining[0] : 0;
                    int mins = secs / 60;
                    int secsPart = secs % 60;
                    String timeStr = String.format("⏱ %d:%02d", mins, secsPart);
                    String lifeStr = "";
                    if (!isInfinite) {
                        lifeStr = "  ❤ " + match.getLivesLeft(uuid) + "/" + match.maxLives();
                    }
                    bar.name(Component.text(timeStr + lifeStr, NamedTextColor.AQUA));
                    if (remaining != null) {
                        float progress = secs > 0 ? Math.max(0f, Math.min(1f, (float) secs / getOriginalTime(match))) : 0f;
                        bar.progress(progress);
                    }
                } else {
                    // DEATH mode: own remaining lives
                    if (isInfinite) {
                        bar.name(Component.text("∞", NamedTextColor.RED));
                        bar.progress(1.0f);
                    } else {
                        int lives = match.getLivesLeft(uuid);
                        bar.name(Component.text("❤ 残りライフ: " + lives + "/" + match.maxLives(), NamedTextColor.RED));
                        float progress = match.maxLives() > 0 ? Math.max(0f, (float) lives / match.maxLives()) : 0f;
                        bar.progress(progress);
                    }
                }
            }
        }

        // Update spectator BossBars (show match overview)
        for (var entry : new HashMap<>(playerOwnBossBar).entrySet()) {
            UUID uuid = entry.getKey();
            if (match.getPlayerTeam(uuid) != null) continue; // Not a spectator
            String barSession = playerBossBarSession.get(uuid);
            if (!match.sessionId().equals(barSession)) continue;

            BossBar bar = entry.getValue();
            if (match.mode() == PvPMode.TIME) {
                int[] remaining = sessionTimerRef.get(match.sessionId());
                int secs = remaining != null ? remaining[0] : 0;
                bar.name(Component.text(String.format("⏱ %d:%02d", secs / 60, secs % 60), NamedTextColor.AQUA));
                float progress = secs > 0 ? Math.max(0f, Math.min(1f, (float) secs / getOriginalTime(match))) : 0f;
                bar.progress(progress);
            } else {
                // Show total lives for spectators
                StringBuilder sb = new StringBuilder();
                for (var teamEntry : match.allTeamMembers().entrySet()) {
                    if (!sb.isEmpty()) sb.append("  ");
                    int teamLives = teamEntry.getValue().stream()
                        .mapToInt(u -> Math.max(0, match.getLivesLeft(u))).sum();
                    int alive = (int) teamEntry.getValue().stream().filter(match::isAlive).count();
                    sb.append(teamEntry.getKey().name().charAt(0)).append(": ").append(alive).append("人");
                    if (!isInfinite) sb.append(" ❤").append(teamLives);
                }
                bar.name(Component.text(sb.toString(), NamedTextColor.WHITE));
                bar.progress(1.0f);
            }
        }
    }

    private int getOriginalTime(Match match) {
        // Approximate: we don't store original time in Match, use a reasonable default
        // The sessionTimerRef holds current remaining; we need original for progress bar
        // Store it when timer starts
        return sessionOriginalTime.getOrDefault(match.sessionId(), 300);
    }

    private final Map<String, Integer> sessionOriginalTime = new ConcurrentHashMap<>();

    public void setOriginalTime(String sessionId, int seconds) {
        sessionOriginalTime.put(sessionId, seconds);
    }

    public void showBossBarsToPlayer(Player player, String sessionId, TeamColor playerTeam) {
        // Legacy compatibility - now handled by createPlayerBossBar
    }

    public void showBossBarsToSpectator(Player player, String sessionId) {
        // Legacy compatibility - now handled by createSpectatorBossBar
    }

    public void hideBossBars(Player player) {
        BossBar bar = playerOwnBossBar.remove(player.getUniqueId());
        if (bar != null) {
            player.hideBossBar(bar);
        }
        playerBossBarSession.remove(player.getUniqueId());
    }

    // ──────────────── Scoreboard ────────────────

    public void createScoreboardDisplays(Match match) {
        boolean isInfinite = match.maxLives() >= 1000;
        int totalPlayers = match.allPlayerUuids().size();
        boolean showPerPlayer = totalPlayers <= 12;

        Scoreboard mainBoard = Bukkit.getScoreboardManager().getMainScoreboard();

        for (var entry : match.allTeamMembers().entrySet()) {
            for (UUID uuid : entry.getValue()) {
                if (!isScoreboardEnabled(uuid)) continue;
                Player player = Bukkit.getPlayer(uuid);
                if (player == null) continue;

                Scoreboard board = createPvpScoreboard(mainBoard, match, uuid, entry.getKey(), isInfinite, showPerPlayer);
                playerScoreboards.put(uuid, board);
                pvpScoreboardPlayers.add(uuid);
                player.setScoreboard(board);
            }
        }
    }

    public void createSpectatorScoreboard(Player player, Match match) {
        if (!isScoreboardEnabled(player.getUniqueId())) return;
        boolean isInfinite = match.maxLives() >= 1000;
        int totalPlayers = match.allPlayerUuids().size();
        boolean showPerPlayer = totalPlayers <= 12;

        Scoreboard mainBoard = Bukkit.getScoreboardManager().getMainScoreboard();
        Scoreboard board = createPvpScoreboard(mainBoard, match, player.getUniqueId(), null, isInfinite, showPerPlayer);
        playerScoreboards.put(player.getUniqueId(), board);
        pvpScoreboardPlayers.add(player.getUniqueId());
        player.setScoreboard(board);
    }

    private Scoreboard createPvpScoreboard(Scoreboard mainBoard, Match match, UUID viewerUuid,
                                             TeamColor viewerTeam, boolean isInfinite, boolean showPerPlayer) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        // Copy team definitions from main scoreboard so tab colors work
        for (org.bukkit.scoreboard.Team mainTeam : mainBoard.getTeams()) {
            org.bukkit.scoreboard.Team newTeam = board.registerNewTeam(mainTeam.getName());
            newTeam.color(NamedTextColor.nearestTo(mainTeam.color()));
            newTeam.prefix(mainTeam.prefix());
            for (String e : mainTeam.getEntries()) {
                newTeam.addEntry(e);
            }
        }

        String title = match.mode() == PvPMode.TIME ? "PvP スコア" : "PvP ライフ";
        Objective obj = board.registerNewObjective(
            "pvphp", Criteria.DUMMY,
            Component.text(title, NamedTextColor.RED));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        return board;
    }

    public void updateScoreboardDisplays(Match match) {
        boolean isInfinite = match.maxLives() >= 1000;
        int totalPlayers = match.allPlayerUuids().size();
        boolean showPerPlayer = totalPlayers <= 12;

        for (var entry : new HashMap<>(playerScoreboards).entrySet()) {
            UUID viewerUuid = entry.getKey();
            Player viewer = Bukkit.getPlayer(viewerUuid);
            if (viewer == null || !viewer.isOnline()) continue;

            if (!isScoreboardEnabled(viewerUuid)) {
                playerScoreboards.remove(viewerUuid);
                pvpScoreboardPlayers.remove(viewerUuid);
                viewer.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                continue;
            }

            Scoreboard board = entry.getValue();
            Objective obj = board.getObjective("pvphp");
            if (obj == null) continue;

            board.getEntries().forEach(board::resetScores);

            TeamColor viewerTeam = match.getPlayerTeam(viewerUuid);
            int score = 20;

            if (match.mode() == PvPMode.TIME) {
                // TIME mode: each team's kill count + alive count, own kill count
                for (var teamEntry : match.allTeamMembers().entrySet()) {
                    TeamColor tc = teamEntry.getKey();
                    String colorCode = getColorCode(tc);
                    int teamKills = teamEntry.getValue().stream().mapToInt(match::getKills).sum();
                    int alive = (int) teamEntry.getValue().stream().filter(match::isAlive).count();
                    int total = teamEntry.getValue().size();

                    String header = "§" + colorCode + "§l" + tc.name() + " §r§7[" + alive + "/" + total + "人] キル:" + teamKills;
                    obj.getScore(header).setScore(score--);

                    if (showPerPlayer) {
                        for (UUID memberUuid : teamEntry.getValue()) {
                            Player member = Bukkit.getPlayer(memberUuid);
                            if (member == null) continue;
                            String status = match.isAlive(memberUuid) ? "§a✓" : "§c✗";
                            int kills = match.getKills(memberUuid);
                            String label = "  §" + colorCode + member.getName() + " " + status + " §f" + kills + "K";
                            obj.getScore(label).setScore(score--);
                        }
                    }
                }
            } else {
                // DEATH mode: each team's total remaining lives + alive count, own kill count
                for (var teamEntry : match.allTeamMembers().entrySet()) {
                    TeamColor tc = teamEntry.getKey();
                    String colorCode = getColorCode(tc);
                    int alive = (int) teamEntry.getValue().stream().filter(match::isAlive).count();
                    int total = teamEntry.getValue().size();

                    String header;
                    if (isInfinite) {
                        header = "§" + colorCode + "§l" + tc.name() + " §r§7[" + alive + "/" + total + "人]";
                    } else {
                        int teamLives = teamEntry.getValue().stream()
                            .mapToInt(u -> Math.max(0, match.getLivesLeft(u))).sum();
                        header = "§" + colorCode + "§l" + tc.name() + " §r§7[" + alive + "/" + total + "人] ❤" + teamLives;
                    }
                    obj.getScore(header).setScore(score--);

                    if (showPerPlayer) {
                        for (UUID memberUuid : teamEntry.getValue()) {
                            Player member = Bukkit.getPlayer(memberUuid);
                            if (member == null) continue;
                            String label;
                            if (isInfinite) {
                                String status = match.isAlive(memberUuid) ? "§a✓" : "§c✗";
                                label = "  §" + colorCode + member.getName() + " " + status;
                            } else {
                                int lives = match.getLivesLeft(memberUuid);
                                String status = match.isAlive(memberUuid) ? "§a" : "§c";
                                label = "  §" + colorCode + member.getName() + " " + status + "❤" + lives;
                            }
                            obj.getScore(label).setScore(score--);
                        }
                    }
                }
            }

            // Own kill count at bottom
            int ownKills = match.getKills(viewerUuid);
            obj.getScore("§e自分のキル: §f" + ownKills).setScore(score--);

            viewer.setScoreboard(board);
        }
    }

    // ──────────────── Cleanup ��───────────────

    public void removeDisplaysForPlayer(UUID uuid) {
        TextDisplay display = hpDisplays.remove(uuid);
        if (display != null && !display.isDead()) {
            display.remove();
        }
    }

    public void removeAllDisplays(String sessionId) {
        // Remove TextDisplays only for this session
        Map<UUID, TextDisplay> sessionDisplays = sessionHpDisplays.remove(sessionId);
        if (sessionDisplays != null) {
            for (var entry : sessionDisplays.entrySet()) {
                TextDisplay display = entry.getValue();
                if (display != null && !display.isDead()) display.remove();
                hpDisplays.remove(entry.getKey());
            }
        }

        // Remove per-player BossBars for this session
        for (var entry : new HashMap<>(playerBossBarSession).entrySet()) {
            if (sessionId.equals(entry.getValue())) {
                UUID uuid = entry.getKey();
                BossBar bar = playerOwnBossBar.remove(uuid);
                if (bar != null) {
                    Player p = Bukkit.getPlayer(uuid);
                    if (p != null) p.hideBossBar(bar);
                }
                playerBossBarSession.remove(uuid);
            }
        }

        // Reset scoreboards to main only for players in this session
        // (identified by having had a BossBar for this session, collected above)
        Scoreboard mainBoard = Bukkit.getScoreboardManager().getMainScoreboard();
        Set<UUID> sessionPlayerUuids = new HashSet<>();
        if (sessionDisplays != null) sessionPlayerUuids.addAll(sessionDisplays.keySet());
        // Also include any players whose BossBar was in this session (spectators + participants)
        for (var entry : new HashMap<>(playerScoreboards).entrySet()) {
            UUID uuid = entry.getKey();
            // Only reset if this player was in the removed session
            if (sessionPlayerUuids.contains(uuid) || !playerBossBarSession.containsKey(uuid)) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) {
                    p.setScoreboard(mainBoard);
                }
                playerScoreboards.remove(uuid);
                pvpScoreboardPlayers.remove(uuid);
            }
        }

        // Clean up session timer
        sessionTimerRef.remove(sessionId);
        sessionOriginalTime.remove(sessionId);
    }

    public void clearActionBars(Set<UUID> playerUuids) {
        // No-op: action bars are removed from the system
    }

    public void removeAll() {
        for (TextDisplay display : hpDisplays.values()) {
            if (!display.isDead()) display.remove();
        }
        hpDisplays.clear();
        sessionHpDisplays.clear();

        for (var entry : playerOwnBossBar.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null) p.hideBossBar(entry.getValue());
        }
        playerOwnBossBar.clear();
        playerBossBarSession.clear();

        Scoreboard mainBoard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (var entry : playerScoreboards.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null) p.setScoreboard(mainBoard);
        }
        playerScoreboards.clear();
        pvpScoreboardPlayers.clear();
        sessionTimerRef.clear();
        sessionOriginalTime.clear();
    }

    // ──────────────── Utility ────────────────

    private Component formatHpText(double health, double maxHealth, TeamColor color) {
        int hearts = (int) Math.ceil(health / 2.0);
        int maxHearts = (int) Math.ceil(maxHealth / 2.0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < maxHearts; i++) {
            sb.append(i < hearts ? "\u2764" : "\u2661");
        }
        return Component.text(sb.toString(), color.textColor())
            .append(Component.text(" " + String.format("%.1f", health) + "/" + String.format("%.0f", maxHealth),
                NamedTextColor.WHITE));
    }

    private String getColorCode(TeamColor color) {
        return switch (color) {
            case RED -> "c";
            case BLUE -> "9";
            case GREEN -> "a";
            case YELLOW -> "e";
            case PURPLE -> "5";
            case WHITE -> "f";
            case AQUA -> "b";
            case ORANGE -> "6";
            case PINK -> "d";
            case BLACK -> "8";
        };
    }

}
