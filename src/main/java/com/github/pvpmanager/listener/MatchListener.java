package com.github.pvpmanager.listener;

import com.github.pvpmanager.manager.DisplayManager;
import com.github.pvpmanager.manager.MatchManager;
import com.github.pvpmanager.manager.SessionManager;
import com.github.pvpmanager.model.Match;
import com.github.pvpmanager.model.MatchState;
import com.github.pvpmanager.model.PvPSession;
import com.github.pvpmanager.model.Team;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.UUID;

public class MatchListener implements Listener {
    private final Plugin plugin;
    private final MatchManager matchManager;
    private final SessionManager sessionManager;
    private final DisplayManager displayManager;

    public MatchListener(Plugin plugin, MatchManager matchManager, SessionManager sessionManager, DisplayManager displayManager) {
        this.plugin = plugin;
        this.matchManager = matchManager;
        this.sessionManager = sessionManager;
        this.displayManager = displayManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;

        Player attacker = resolveAttacker(event);
        if (attacker == null) return;

        String sessionId = matchManager.findPlayerMatchSession(victim.getUniqueId());
        if (sessionId == null) return;

        Match match = matchManager.getActiveMatch(sessionId);
        if (match == null) return;

        // Friendly fire check (null means player not in match, don't cancel)
        var victimTeam = match.getPlayerTeam(victim.getUniqueId());
        var attackerTeam = match.getPlayerTeam(attacker.getUniqueId());
        if (victimTeam == null || attackerTeam == null) return;
        if (victimTeam == attackerTeam) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        String sessionId = matchManager.findPlayerMatchSession(victim.getUniqueId());
        if (sessionId == null) return;

        Match match = matchManager.getActiveMatch(sessionId);
        if (match == null) return;

        // Find killer
        Player killer = victim.getKiller();
        if (killer != null) {
            matchManager.onPlayerKill(killer.getUniqueId(), victim.getUniqueId(), sessionId);
        } else {
            // Environment death - record and check
            match.recordDeath(victim.getUniqueId());
        }

        // Handle elimination (onPlayerDeath checks internally if match is still active)
        matchManager.onPlayerDeath(victim.getUniqueId(), sessionId);

        // Prevent drops and keep inventory
        event.getDrops().clear();
        event.setDroppedExp(0);
        event.setKeepInventory(true);
        event.setKeepLevel(true);

        // Force instant respawn
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (victim.isDead()) {
                victim.spigot().respawn();
            }
        }, 1L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();

        // Check if this player has a pending lobby teleport (match ended while they were dead)
        Location pendingLobby = matchManager.consumePendingLobbyTeleport(player.getUniqueId());
        if (pendingLobby != null) {
            event.setRespawnLocation(pendingLobby);
            return;
        }

        String sessionId = matchManager.findPlayerMatchSession(player.getUniqueId());
        if (sessionId == null) return;

        Match match = matchManager.getActiveMatch(sessionId);
        if (match == null) return;

        if (!match.isAlive(player.getUniqueId())) {
            // Player is eliminated - respawn at region center, then set to spectator
            PvPSession session = sessionManager.getSession(sessionId);
            if (session != null && !session.regionIds().isEmpty() && session.worldName() != null) {
                var world = Bukkit.getWorld(session.worldName());
                if (world != null) {
                    Location center = matchManager.getRespawnLocation(sessionId, player.getUniqueId());
                    if (center != null) {
                        event.setRespawnLocation(center);
                    }
                }
            }
            // Set to spectator on next tick
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.setGameMode(GameMode.SPECTATOR);
                }
            }, 1L);
            return;
        }

        Location respawn = matchManager.getRespawnLocation(sessionId, player.getUniqueId());
        if (respawn != null) {
            int delay = matchManager.getRespawnDelay(sessionId, player.getUniqueId());
            if (delay > 0) {
                event.setRespawnLocation(respawn);
                final Location finalRespawn = respawn;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!player.isOnline()) return;
                    player.setWalkSpeed(0f);
                    player.setFlySpeed(0f);
                }, 1L);
                new org.bukkit.scheduler.BukkitRunnable() {
                    int ticksLeft = delay;
                    @Override
                    public void run() {
                        if (!player.isOnline()) { cancel(); return; }
                        ticksLeft -= 20;
                        if (ticksLeft <= 0) {
                            cancel();
                            player.setWalkSpeed(0.2f);
                            player.setFlySpeed(0.1f);
                            player.teleport(finalRespawn);
                            return;
                        }
                        player.showTitle(net.kyori.adventure.title.Title.title(
                            net.kyori.adventure.text.Component.empty(),
                            net.kyori.adventure.text.Component.text(
                                "リスポーンまで " + (ticksLeft / 20) + "秒...",
                                net.kyori.adventure.text.format.NamedTextColor.YELLOW),
                            net.kyori.adventure.title.Title.Times.times(
                                java.time.Duration.ZERO, java.time.Duration.ofMillis(1500), java.time.Duration.ofMillis(200)
                            )));
                    }
                }.runTaskTimer(plugin, 20L, 20L);
            } else {
                event.setRespawnLocation(respawn);
            }
        }

        // Apply invincibility after respawn
        PvPSession session = matchManager.getSessionForMatch(sessionId);
        int invTicks = session != null ? session.invincibilityTicks() : 60;
        if (invTicks > 0) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.setInvulnerable(true);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (player.isOnline()) player.setInvulnerable(false);
                    }, invTicks);
                }
            }, 1L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        String sessionId = matchManager.findPlayerMatchSession(player.getUniqueId());
        if (sessionId != null) {
            event.setCancelled(true);
        }
    }

    private Player resolveAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p) return p;
        if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }
}
