package com.github.pvpmanager.config;

import com.github.pvpmanager.model.DisplayMode;
import org.bukkit.configuration.file.FileConfiguration;

public class PluginConfig {
    private final String prefix;
    private final DisplayMode defaultDisplayMode;
    private final int hpUpdateInterval;
    private final int countdownSeconds;
    private final boolean terrainRestore;
    private final boolean bettingEnabled;
    private final int timeModeDuration;
    private final int defaultInvincibilitySeconds;
    private final double defaultExtraHealth;
    private final double minBet;
    private final double maxBet;
    private final String dbFile;
    private final FileConfiguration raw;

    public PluginConfig(FileConfiguration config) {
        this.raw = config;
        this.prefix = config.getString("prefix", "<dark_red>[PvP]</dark_red> ");
        DisplayMode parsedDisplayMode;
        try {
            parsedDisplayMode = DisplayMode.valueOf(
                config.getString("default-display-mode", "BOSSBAR").toUpperCase());
        } catch (IllegalArgumentException e) {
            parsedDisplayMode = DisplayMode.BOSSBAR;
        }
        this.defaultDisplayMode = parsedDisplayMode;
        this.hpUpdateInterval = config.getInt("hp-update-interval", 4);
        this.countdownSeconds = config.getInt("countdown-seconds", 5);
        this.terrainRestore = config.getBoolean("terrain-restore", true);
        this.timeModeDuration = config.getInt("time-mode-duration", 300);
        this.defaultInvincibilitySeconds = config.getInt("default-invincibility-seconds", 3);
        this.defaultExtraHealth = config.getDouble("default-extra-health", 0);
        this.bettingEnabled = config.getBoolean("betting.enabled", true);
        this.minBet = config.getDouble("betting.min-bet", 100.0);
        this.maxBet = config.getDouble("betting.max-bet", 10000.0);
        this.dbFile = config.getString("database.file", "data.db");
    }

    public String prefix() { return prefix; }
    public DisplayMode defaultDisplayMode() { return defaultDisplayMode; }
    public int hpUpdateInterval() { return hpUpdateInterval; }
    public int countdownSeconds() { return countdownSeconds; }
    public boolean terrainRestore() { return terrainRestore; }
    public int timeModeDuration() { return timeModeDuration; }
    public int defaultInvincibilitySeconds() { return defaultInvincibilitySeconds; }
    public double defaultExtraHealth() { return defaultExtraHealth; }
    public boolean bettingEnabled() { return bettingEnabled; }
    public double minBet() { return minBet; }
    public double maxBet() { return maxBet; }
    public String dbFile() { return dbFile; }

    public String message(String key) {
        return raw.getString("messages." + key, "<red>Missing message: " + key + "</red>");
    }
}
