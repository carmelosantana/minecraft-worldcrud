package org.xpfarm.worldcrud;

import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.logging.Logger;

public class WorldCRUDPlugin extends JavaPlugin {
    
    private static WorldCRUDPlugin instance;
    private Logger logger;
    private FileConfiguration config;
    private WorldManager worldManager;
    private PlayerDataManager playerDataManager;
    private PlayerEventListener playerEventListener;
    private CreativeWorldService creativeWorldService;
    private WorldInventoryService worldInventoryService;
    private boolean debugMode = false;
    
    @Override
    public void onEnable() {
        instance = this;
        logger = getLogger();
        
        // Save default config
        saveDefaultConfig();
        config = getConfig();
        debugMode = config.getBoolean("debug-mode", false);
        
        // Initialize components
        worldManager = new WorldManager(this);
        initializeWorldRegistry();

        // Creative world (M4): ensure the shared superflat world exists, is registered, opts out of
        // sticky-logout, and carries the calm-builder environment — after the registry startup so a
        // previously-created creative world is already loaded.
        creativeWorldService = new CreativeWorldService(this, worldManager);
        creativeWorldService.ensureWorld();
        worldInventoryService = new WorldInventoryService(this);

        playerDataManager = new PlayerDataManager(this);

        // Register event listeners
        playerEventListener = new PlayerEventListener(this, playerDataManager, creativeWorldService, worldInventoryService);
        getServer().getPluginManager().registerEvents(playerEventListener, this);
        getServer().getPluginManager().registerEvents(new CreativeWorldListener(creativeWorldService), this);

        // Register command
        WorldCRUDCommand commandExecutor = new WorldCRUDCommand(this);
        getCommand("worldcrud").setExecutor(commandExecutor);
        getCommand("worldcrud").setTabCompleter(commandExecutor);

        logger.info("WorldCRUD plugin enabled successfully!");
        logDebug("Debug mode is enabled");
    }

    /**
     * Run the persistent-registry startup sequence synchronously, before onEnable returns:
     * load worlds.yml, adopt on-disk worlds on first boot, always adopt loaded-but-unregistered
     * (core) worlds, auto-load registered worlds, and persist. A missing folder or I/O error is
     * caught and logged — it must never fail enable.
     */
    private void initializeWorldRegistry() {
        try {
            WorldRegistry registry = worldManager.getRegistry();
            registry.load();
            int adopted = 0;
            if (registry.isEmpty()) {
                adopted = registry.adoptOnDiskWorlds(); // first boot
            }
            adopted += registry.adoptLoadedWorlds();    // always: core worlds Paper pre-loaded
            WorldRegistry.AutoLoadResult result = registry.autoLoadWorlds();
            registry.save();
            logger.info("World registry ready: " + registry.all().size() + " registered, "
                    + adopted + " adopted, " + result.loaded + " auto-loaded, "
                    + result.missing + " missing (skipped).");
        } catch (Exception e) {
            logger.severe("World registry startup failed (continuing without it): " + e.getMessage());
        }
    }

    @Override
    public void onDisable() {
        if (worldManager != null) {
            worldManager.saveAllWorlds();
            // Safety save so any in-memory registry change is flushed even if a mutation missed it.
            worldManager.getRegistry().save();
        }

        if (playerDataManager != null) {
            playerDataManager.savePlayerData();
        }

        logger.info("WorldCRUD plugin disabled");

        // Audit #04 (LOW): clear the static instance so it does not leak across reloads.
        instance = null;
    }
    
    public static WorldCRUDPlugin getInstance() {
        return instance;
    }
    
    public WorldManager getWorldManager() {
        return worldManager;
    }
    
    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public CreativeWorldService getCreativeWorldService() {
        return creativeWorldService;
    }

    public WorldInventoryService getWorldInventoryService() {
        return worldInventoryService;
    }
    
    public boolean isDebugMode() {
        return debugMode;
    }
    
    public void setDebugMode(boolean debugMode) {
        this.debugMode = debugMode;
        config.set("debug-mode", debugMode);
        saveConfig();
    }
    
    public void logDebug(String message) {
        if (debugMode) {
            logger.info("[DEBUG] " + message);
        }
    }
    
    public void sendMessage(CommandSender sender, String message, NamedTextColor color) {
        sender.sendMessage(Component.text(message, color));
    }
    
    public void sendMessage(CommandSender sender, Component message) {
        sender.sendMessage(message);
    }
    
    public void reloadPluginConfig() {
        reloadConfig();
        config = getConfig();
        debugMode = config.getBoolean("debug-mode", false);
        worldManager.reloadConfig();
        logDebug("Configuration reloaded");
    }
}
