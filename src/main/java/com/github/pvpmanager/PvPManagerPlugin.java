package com.github.pvpmanager;

import com.github.pvpmanager.command.PvPCommandRoot;
import com.github.pvpmanager.config.PluginConfig;
import com.github.pvpmanager.database.BetRepository;
import com.github.pvpmanager.database.DatabaseManager;
import com.github.pvpmanager.database.SessionRepository;
import com.github.pvpmanager.database.StatsRepository;
import com.github.pvpmanager.listener.*;
import com.github.pvpmanager.manager.*;
import com.github.pvpmanager.util.MessageUtil;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public class PvPManagerPlugin extends JavaPlugin {
    private DatabaseManager databaseManager;
    private PluginConfig pluginConfig;
    private SessionManager sessionManager;
    private TeamManager teamManager;
    private MatchManager matchManager;
    private BetManager betManager;
    private StatsManager statsManager;
    private DisplayManager displayManager;
    private RegionManager regionManager;
    private TerrainManager terrainManager;
    private SpectateManager spectateManager;
    private Economy economy;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        pluginConfig = new PluginConfig(getConfig());
        MessageUtil.setPrefix(pluginConfig.prefix());

        // Database
        databaseManager = new DatabaseManager(getDataFolder(), pluginConfig.dbFile(), getLogger());
        try {
            databaseManager.initialize();
        } catch (Exception e) {
            getLogger().severe("Failed to initialize database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // Repositories
        SessionRepository sessionRepo = new SessionRepository(databaseManager, getLogger());
        StatsRepository statsRepo = new StatsRepository(databaseManager, getLogger());
        BetRepository betRepo = new BetRepository(databaseManager, getLogger());

        // Economy (Vault)
        economy = setupEconomy();

        // Managers
        regionManager = new RegionManager(getLogger());
        terrainManager = new TerrainManager(this, getLogger());
        sessionManager = new SessionManager(sessionRepo, getLogger());
        teamManager = new TeamManager(sessionManager, sessionRepo, pluginConfig);
        statsManager = new StatsManager(statsRepo);
        betManager = new BetManager(economy, betRepo, pluginConfig);
        displayManager = new DisplayManager(this, pluginConfig);
        spectateManager = new SpectateManager(this, regionManager);
        spectateManager.setSessionManager(sessionManager);
        matchManager = new MatchManager(
            this, sessionManager, teamManager, statsManager,
            betManager, displayManager, regionManager, terrainManager,
            spectateManager, betRepo, pluginConfig
        );

        // Re-register tab teams on startup (Scoreboard teams don't persist across restarts)
        teamManager.reregisterAllTabTeams();

        // Commands (Brigadier)
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            PvPCommandRoot.register(event.registrar(), this,
                sessionManager, teamManager, matchManager, betManager,
                statsManager, displayManager, regionManager, terrainManager,
                spectateManager, pluginConfig);
        });

        // Listeners
        var pm = getServer().getPluginManager();
        pm.registerEvents(new MatchListener(this, matchManager, sessionManager, displayManager), this);
        pm.registerEvents(new PanelListener(this, sessionManager, matchManager), this);
        pm.registerEvents(new RegionListener(sessionManager, matchManager, regionManager, spectateManager), this);
        pm.registerEvents(new DurabilityListener(sessionManager, matchManager, regionManager), this);
        pm.registerEvents(new PlayerConnectionListener(sessionManager, matchManager, teamManager, betManager, displayManager, spectateManager), this);
        pm.registerEvents(new SpectateListener(spectateManager, sessionManager, regionManager), this);
        pm.registerEvents(new JoinPanelListener(this, sessionManager, teamManager, spectateManager, displayManager), this);

        getLogger().info("PvPManager enabled!");
    }

    @Override
    public void onDisable() {
        if (matchManager != null) {
            matchManager.forceEndAllMatches();
        }
        if (displayManager != null) {
            displayManager.removeAll();
        }
        if (spectateManager != null) {
            spectateManager.removeAllSpectators();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        getLogger().info("PvPManager disabled!");
    }

    private Economy setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            getLogger().warning("Vault not found. Betting will be disabled.");
            return null;
        }
        RegisteredServiceProvider<Economy> rsp =
            getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            getLogger().warning("No economy provider found. Betting will be disabled.");
            return null;
        }
        return rsp.getProvider();
    }

    public Economy getEconomy() { return economy; }
    public PluginConfig getPluginConfig() { return pluginConfig; }
}
